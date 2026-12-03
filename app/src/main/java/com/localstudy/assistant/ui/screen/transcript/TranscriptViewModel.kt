package com.localstudy.assistant.ui.screen.transcript

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.export.WordTranscriptExporter
import com.localstudy.assistant.data.local.model.ModelCatalog
import com.localstudy.assistant.data.local.model.ModelManager
import com.localstudy.assistant.data.local.model.ModelType
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.domain.model.PlaybackState
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.domain.model.TranscriptSegment
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.engine.AudioPlayer
import com.localstudy.assistant.engine.SummaryEngine
import com.localstudy.assistant.engine.WhisperEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class TranscriptionUiState(
    val isTranscribing: Boolean = false,
    val isSummarizing: Boolean = false,
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
)

/** Avisos de una sola vez de la pantalla de transcripción. */
sealed interface TranscriptEvent {
    data class ShareDocument(val uri: Uri) : TranscriptEvent
    data class Message(val text: String) : TranscriptEvent
}

@HiltViewModel
class TranscriptViewModel @Inject constructor(
    private val repository: AudioRepository,
    private val modelManager: ModelManager,
    private val appPreferences: AppPreferences,
    private val whisperEngine: WhisperEngine,
    private val summaryEngine: SummaryEngine,
    private val wordExporter: WordTranscriptExporter,
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val audioPlayer = AudioPlayer(context)

    val playbackState: StateFlow<PlaybackState> = audioPlayer.state

    val recordingId: String? = savedStateHandle.get<String>("recordingId")

    val recording: StateFlow<Recording?> = recordingId
        ?.let { id ->
            repository.observeRecording(id)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        }
        ?: MutableStateFlow<Recording?>(null)

    val transcript: StateFlow<Transcript?> = recordingId
        ?.let { id ->
            repository.observeTranscript(id)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        }
        ?: MutableStateFlow<Transcript?>(null)

    /** Todas las grabaciones, para elegir una cuando no llega un id por navegación. */
    val recordings: StateFlow<List<Recording>> = repository.observeRecordings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(TranscriptionUiState())
    val uiState: StateFlow<TranscriptionUiState> = _uiState.asStateFlow()

    private val _events = Channel<TranscriptEvent>(Channel.BUFFERED)
    val events: Flow<TranscriptEvent> = _events.receiveAsFlow()

    fun transcribe() {
        val id = recordingId ?: return
        val current = recording.value ?: return
        if (_uiState.value.isTranscribing) return

        viewModelScope.launch {
            if (!repository.tryMarkTranscribing(id)) {
                _uiState.value = TranscriptionUiState(
                    error = "Esta grabación ya se está transcribiendo. Espera a que termine.",
                )
                return@launch
            }
            _uiState.value = TranscriptionUiState(isTranscribing = true)
            try {
                val modelId = appPreferences.selectedSttModelId.first()
                    ?: ModelCatalog.WHISPER_TINY.id
                val spec = ModelCatalog.byId(modelId)
                    ?.takeIf { it.type == ModelType.STT }
                    ?: ModelCatalog.WHISPER_TINY
                val modelPath = modelManager.installedPath(spec)
                    ?: throw IllegalStateException(
                        "Descarga los recursos de voz en Ajustes antes de transcribir",
                    )

                whisperEngine.loadModel(modelPath, language = "es")
                val result = whisperEngine.transcribe(current.audioPath) { progress ->
                    _uiState.value = _uiState.value.copy(progress = progress)
                }
                if (result.text.isBlank()) {
                    repository.updateStatus(id, RecordingStatus.ERROR)
                    _uiState.value = TranscriptionUiState(
                        error = "No se reconoci\u00f3 voz en el audio. Comprueba que se " +
                            "escuche bien y vuelve a intentarlo.",
                    )
                    return@launch
                }
                val summary = runCatching {
                    summaryEngine.summarize(result.text).text
                }.getOrDefault("")
                repository.saveTranscript(
                    Transcript(
                        id = transcriptId(id),
                        recordingId = id,
                        language = result.language,
                        fullText = result.text,
                        segments = result.segments.map {
                            TranscriptSegment(it.startMs, it.endMs, it.text)
                        },
                        summary = summary,
                    ),
                )
                repository.updateStatus(
                    id,
                    if (summary.isBlank()) {
                        RecordingStatus.TRANSCRIBED
                    } else {
                        RecordingStatus.SUMMARIZED
                    },
                )
                _uiState.value = TranscriptionUiState()
            } catch (error: CancellationException) {
                withContext(NonCancellable) {
                    repository.updateStatus(id, RecordingStatus.RECORDED)
                }
                throw error
            } catch (error: Exception) {
                repository.updateStatus(id, RecordingStatus.ERROR)
                _uiState.value = TranscriptionUiState(
                    error = error.message ?: "No se pudo transcribir el audio",
                )
            }
        }
    }

    fun generateSummary() {
        val id = recordingId ?: return
        val current = transcript.value ?: return
        if (current.summary.isNotBlank() || _uiState.value.isSummarizing) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSummarizing = true, error = null)
            try {
                val summary = withContext(kotlinx.coroutines.Dispatchers.Default) {
                    summaryEngine.summarize(current.fullText).text
                }
                if (summary.isBlank()) {
                    _uiState.value = _uiState.value.copy(
                        isSummarizing = false,
                        error = "No hay texto suficiente para generar un resumen.",
                    )
                    return@launch
                }
                repository.saveTranscript(current.copy(summary = summary))
                repository.updateStatus(id, RecordingStatus.SUMMARIZED)
                _uiState.value = _uiState.value.copy(isSummarizing = false)
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSummarizing = false,
                    error = error.message ?: "No se pudo generar el resumen",
                )
            }
        }
    }

    /** Genera un .docx y lo entrega a la hoja de compartir de Android. */
    fun exportWord() {
        val currentRecording = recording.value ?: return
        val currentTranscript = transcript.value ?: return
        if (_uiState.value.isExporting) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true)
            try {
                val uri = wordExporter.export(currentRecording, currentTranscript)
                _events.send(TranscriptEvent.ShareDocument(uri))
            } catch (error: Exception) {
                _events.send(
                    TranscriptEvent.Message(
                        error.message ?: "No se pudo generar el archivo de Word",
                    ),
                )
            } finally {
                _uiState.value = _uiState.value.copy(isExporting = false)
            }
        }
    }

    fun toggleSegmentPlayback(startMs: Long, endMs: Long) {
        val current = recording.value ?: return
        val playback = playbackState.value
        val isCurrentSegment = playback.isActiveFor(current.id) &&
            playback.positionMs >= startMs &&
            playback.positionMs < endMs
        if (isCurrentSegment && playback.isPlaying) {
            audioPlayer.pause()
        } else {
            audioPlayer.playFrom(
                recording = current,
                startPositionMs = startMs,
                endPositionMs = endMs.takeIf { it > startMs },
            )
        }
    }

    fun clearPlaybackError() {
        audioPlayer.clearError()
    }

    fun updateSegmentText(index: Int, newText: String) {
        val current = transcript.value ?: return
        if (index !in current.segments.indices) return
        val cleaned = newText.trim()
        if (cleaned == current.segments[index].text) return
        val segments = current.segments.toMutableList().apply {
            set(index, get(index).copy(text = cleaned))
        }
        val fullText = segments.joinToString(" ") { it.text.trim() }.trim()
        viewModelScope.launch {
            val summary = if (current.summary.isBlank()) {
                current.summary
            } else {
                runCatching {
                    withContext(kotlinx.coroutines.Dispatchers.Default) {
                        summaryEngine.summarize(fullText).text
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: current.summary
            }
            repository.saveTranscript(
                current.copy(
                    segments = segments,
                    fullText = fullText,
                    summary = summary,
                ),
            )
            _events.send(
                TranscriptEvent.Message(
                    if (current.summary.isBlank()) {
                        "Segmento actualizado"
                    } else {
                        "Segmento y resumen actualizados"
                    },
                ),
            )
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        audioPlayer.release()
        super.onCleared()
    }

    private fun transcriptId(recordingId: String): String = "transcript-$recordingId"
}
