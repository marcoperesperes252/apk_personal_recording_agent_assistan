package com.localstudy.assistant.ui.screen.recorder

import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.data.transcription.TranscriptionScheduler
import com.localstudy.assistant.domain.model.PlaybackState
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingState
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.engine.AudioImporter
import com.localstudy.assistant.engine.AudioPlayer
import com.localstudy.assistant.service.RecordingService
import com.localstudy.assistant.service.RecordingSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** Avisos de una sola vez para la pantalla de grabaci��n. */
sealed interface RecorderEvent {
    data class Saved(val durationMs: Long) : RecorderEvent
    data class Imported(val title: String) : RecorderEvent
    data class Deleted(val title: String) : RecorderEvent
    data class Failed(val message: String) : RecorderEvent
}

@HiltViewModel
class RecorderViewModel @Inject constructor(
    private val session: RecordingSession,
    private val audioRepository: AudioRepository,
    private val audioImporter: AudioImporter,
    private val transcriptionScheduler: TranscriptionScheduler,
    appPreferences: AppPreferences,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Estado en vivo de la grabación, publicado por el servicio en primer plano. */
    val recordingState: StateFlow<RecordingState> = session.state

    private val audioPlayer = AudioPlayer(context)

    /** Estado del reproductor de grabaciones. */
    val playbackState: StateFlow<PlaybackState> = audioPlayer.state

    /** Grabaciones ya terminadas, ordenadas de más reciente a más antigua. */
    val recordings: StateFlow<List<Recording>> = audioRepository.observeRecordings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    /** Duración máxima configurada, en minutos. */
    val maxRecordingMinutes: StateFlow<Int> = appPreferences.maxRecordingMinutes
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = 120,
        )

    private val _events = Channel<RecorderEvent>(Channel.BUFFERED)
    val events: Flow<RecorderEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            session.state.collect { state ->
                when (state) {
                    is RecordingState.Completed -> {
                        _events.send(RecorderEvent.Saved(state.durationMs))
                        session.reset()
                    }

                    is RecordingState.Error -> {
                        _events.send(RecorderEvent.Failed(state.message))
                        session.reset()
                    }

                    else -> Unit
                }
            }
        }
    }

    fun startRecording() {
        // El servicio es la única fuente de verdad: si ya está grabando, se ignora.
        if (recordingState.value is RecordingState.Recording) return
        // Evita realimentación del altavoz al micrófono mientras se graba.
        audioPlayer.stop()
        ContextCompat.startForegroundService(context, RecordingService.startIntent(context))
    }

    fun stopRecording() {
        if (recordingState.value !is RecordingState.Recording) return
        context.startService(RecordingService.stopIntent(context))
    }

    fun togglePlayback(recording: Recording) {
        audioPlayer.toggle(recording)
    }

    fun seekPlayback(positionMs: Long) {
        audioPlayer.seekTo(positionMs)
    }

    fun clearPlaybackError() {
        audioPlayer.clearError()
    }

    private val _isImporting = MutableStateFlow(false)

    /** `true` mientras se decodifica y normaliza un archivo externo. */
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    /**
     * Copia un audio externo al almacenamiento interno, lo normaliza a WAV 16 kHz
     * mono y lo registra como una grabación más para que se pueda transcribir.
     */
    fun importAudio(uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                val imported = audioImporter.import(uri)
                val recording = Recording(
                    id = UUID.randomUUID().toString(),
                    title = imported.displayName,
                    createdAt = System.currentTimeMillis(),
                    durationMs = imported.durationMs,
                    audioPath = imported.file.absolutePath,
                    status = RecordingStatus.RECORDED,
                )
                audioRepository.saveRecording(recording)
                transcriptionScheduler.enqueue(recording.id)
                _events.send(RecorderEvent.Imported(imported.displayName))
            } catch (error: Exception) {
                _events.send(
                    RecorderEvent.Failed(
                        error.message ?: "No se pudo importar el audio",
                    ),
                )
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun deleteRecording(recordingId: String) {
        val target = recordings.value.firstOrNull { it.id == recordingId }
        if (playbackState.value.recordingId == recordingId) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            audioRepository.deleteRecording(recordingId)
            target?.audioPath?.let { path ->
                runCatching { File(path).delete() }
            }
            _events.send(RecorderEvent.Deleted(target?.title ?: "Grabaci\u00f3n"))
        }
    }

    override fun onCleared() {
        audioPlayer.release()
        super.onCleared()
    }
}
