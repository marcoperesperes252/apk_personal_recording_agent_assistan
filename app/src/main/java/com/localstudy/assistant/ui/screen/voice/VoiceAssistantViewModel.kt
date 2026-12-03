package com.localstudy.assistant.ui.screen.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.local.model.ModelCatalog
import com.localstudy.assistant.data.local.model.ModelManager
import com.localstudy.assistant.data.local.model.ModelType
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.engine.WavWriter
import com.localstudy.assistant.engine.WhisperEngine
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.sqrt

data class VoiceAssistantUiState(
    val isListening: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val question: String? = null,
    val answer: String? = null,
    val error: String? = null,
    val hasSpeechEngine: Boolean = true,
)

@HiltViewModel
class VoiceAssistantViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRepository: AudioRepository,
    private val documentRepository: DocumentRepository,
    private val modelManager: ModelManager,
    private val appPreferences: AppPreferences,
    private val whisperEngine: WhisperEngine,
) : ViewModel(), TextToSpeech.OnInitListener {

    private val _state = MutableStateFlow(VoiceAssistantUiState())
    val state: StateFlow<VoiceAssistantUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    @Volatile
    private var stopRequested = false

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status == TextToSpeech.SUCCESS) {
            val result = engine.setLanguage(Locale("es", "MX"))
            val available = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            _state.update { it.copy(hasSpeechEngine = available) }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _state.update { it.copy(isSpeaking = true) }
                }

                override fun onDone(utteranceId: String?) {
                    _state.update { it.copy(isSpeaking = false) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.update { it.copy(isSpeaking = false) }
                }
            })
        } else {
            _state.update { it.copy(hasSpeechEngine = false) }
        }
    }

    fun ask() {
        val current = _state.value
        if (current.isListening || current.isThinking) return
        stopRequested = false
        _state.value = VoiceAssistantUiState(
            isListening = true,
            hasSpeechEngine = current.hasSpeechEngine,
        )
        viewModelScope.launch {
            try {
                val file = record()
                _state.update { it.copy(isListening = false, isThinking = true) }
                val question = transcribe(file)
                file.delete()
                _state.update { it.copy(question = question) }
                val answer = buildAnswer(question)
                _state.update { it.copy(isThinking = false, answer = answer) }
                speak(answer)
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        isListening = false,
                        isThinking = false,
                        error = error.message ?: "No se pudo procesar la pregunta",
                    )
                }
            }
        }
    }

    fun askText(question: String) {
        val text = question.trim()
        if (text.isEmpty()) return
        val current = _state.value
        if (current.isListening || current.isThinking) return
        _state.value = VoiceAssistantUiState(
            isThinking = true,
            question = text,
            hasSpeechEngine = current.hasSpeechEngine,
        )
        viewModelScope.launch {
            try {
                val answer = buildAnswer(text)
                _state.update { it.copy(isThinking = false, answer = answer) }
                speak(answer)
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        isThinking = false,
                        error = error.message ?: "No se pudo responder la pregunta",
                    )
                }
            }
        }
    }

    fun stopListening() {
        stopRequested = true
    }

    fun stopSpeaking() {
        tts?.stop()
        _state.update { it.copy(isSpeaking = false) }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private suspend fun transcribe(file: File): String {
        val modelId = appPreferences.selectedSttModelId.first()
            ?: ModelCatalog.WHISPER_TINY.id
        val spec = ModelCatalog.byId(modelId)
            ?.takeIf { it.type == ModelType.STT }
            ?: ModelCatalog.WHISPER_TINY
        val modelPath = modelManager.installedPath(spec)
            ?: throw IllegalStateException(
                "Descarga los recursos de voz en Ajustes para usar el asistente.",
            )
        whisperEngine.loadModel(modelPath, language = "es")
        val result = whisperEngine.transcribe(file.absolutePath)
        if (result.text.isBlank()) {
            throw IllegalStateException("No se reconoció voz. Inténtalo de nuevo.")
        }
        return result.text.trim()
    }

    private suspend fun record(): File = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Falta el permiso de micrófono")
        }
        val output = File(context.cacheDir, "voice-${UUID.randomUUID()}.wav")
        val sampleRate = 16_000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferSize = max(minBuffer, sampleRate * 2)
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize,
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            throw IllegalStateException("No se pudo abrir el micrófono")
        }

        val writer = WavWriter(output, sampleRate)
        val buffer = ShortArray(bufferSize / 2)
        var speechStarted = false
        var silenceMs = 0L
        var totalMs = 0L
        try {
            audioRecord.startRecording()
            while (!stopRequested && totalMs < MAX_RECORD_MS) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                var sum = 0.0
                for (index in 0 until read) {
                    val value = buffer[index].toInt()
                    sum += value.toDouble() * value
                }
                val rms = sqrt(sum / read)
                val frameMs = read * 1000L / sampleRate
                totalMs += frameMs

                if (rms > SPEECH_THRESHOLD) {
                    speechStarted = true
                    silenceMs = 0
                } else if (speechStarted) {
                    silenceMs += frameMs
                }

                writer.write(buffer.toLittleEndian(read), read * 2)

                if (speechStarted && silenceMs >= SILENCE_MS) break
                if (!speechStarted && totalMs >= NO_SPEECH_MS) break
            }
        } finally {
            runCatching { audioRecord.stop() }
            audioRecord.release()
            writer.finalize()
            stopRequested = false
        }

        if (!speechStarted || writer.writtenBytes < sampleRate / 2L) {
            output.delete()
            throw IllegalStateException(
                "No se detectó voz. Acércate al micrófono y vuelve a intentarlo.",
            )
        }
        output
    }

    private suspend fun buildAnswer(question: String): String = withContext(Dispatchers.IO) {
        val queryTerms = terms(question)
        val recordings = audioRepository.observeRecordings().first()
        val transcripts = recordings.mapNotNull { recording ->
            audioRepository.observeTranscript(recording.id).first()?.let { recording.title to it }
        }
        val documents = documentRepository.observeDocuments().first()

        if (question.contains("resumen", ignoreCase = true)) {
            transcripts.firstOrNull { it.second.summary.isNotBlank() }?.let { (title, transcript) ->
                return@withContext "Resumen de $title:\n${transcript.summary}"
            }
        }
        if (queryTerms.isEmpty()) {
            return@withContext "Puedo responder con tus grabaciones y documentos. " +
                "Pregúntame, por ejemplo: ¿de qué trata la última reunión?"
        }

        val candidates = mutableListOf<ScoredSentence>()
        documents.forEach { document ->
            collectMatches(document.title, document.text, queryTerms, candidates)
        }
        transcripts.forEach { (title, transcript) ->
            collectMatches(title, transcript.fullText, queryTerms, candidates)
            if (transcript.summary.isNotBlank()) {
                collectMatches(title, transcript.summary, queryTerms, candidates)
            }
        }

        val top = candidates.sortedByDescending { it.score }.take(3)
        if (top.isEmpty()) {
            return@withContext "No encontré una respuesta en tus grabaciones ni documentos. " +
                "Graba o importa el material relacionado y vuelve a preguntar."
        }

        buildString {
            append("Según tus grabaciones y documentos:")
            top.forEach { match ->
                append("\n• ")
                append(match.sentence)
                append(" (")
                append(match.source)
                append(")")
            }
        }
    }

    private fun collectMatches(
        source: String,
        text: String,
        queryTerms: Set<String>,
        output: MutableList<ScoredSentence>,
    ) {
        if (text.isBlank()) return
        text.split(Regex("(?<=[.!?…])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length in 30..320 }
            .forEach { sentence ->
                val sentenceTerms = terms(sentence)
                val score = queryTerms.count { it in sentenceTerms }
                if (score > 0) {
                    output += ScoredSentence(source, sentence, score)
                }
            }
    }

    private fun terms(text: String): Set<String> =
        TOKEN_REGEX.findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .toSet()

    private fun speak(text: String) {
        val engine = tts ?: return
        if (!_state.value.hasSpeechEngine) return
        _state.update { it.copy(isSpeaking = true) }
        val result = engine.speak(
            text.replace("•", "-"),
            TextToSpeech.QUEUE_FLUSH,
            null,
            "study-answer",
        )
        if (result != TextToSpeech.SUCCESS) {
            _state.update { it.copy(isSpeaking = false) }
        }
    }

    override fun onCleared() {
        stopRequested = true
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onCleared()
    }

    private fun ShortArray.toLittleEndian(count: Int): ByteArray {
        val bytes = ByteArray(count * 2)
        for (index in 0 until count) {
            val value = this[index].toInt()
            bytes[index * 2] = (value and 0xFF).toByte()
            bytes[index * 2 + 1] = ((value shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    private data class ScoredSentence(
        val source: String,
        val sentence: String,
        val score: Int,
    )

    private companion object {
        const val MAX_RECORD_MS = 15_000L
        const val NO_SPEECH_MS = 8_000L
        const val SILENCE_MS = 1_200L
        const val SPEECH_THRESHOLD = 900.0
        val TOKEN_REGEX = Regex("[a-záéíóúüñ]{3,}")
        val STOPWORDS = setOf(
            "que", "los", "las", "del", "para", "por", "con", "una", "uno", "unos",
            "unas", "como", "más", "pero", "sus", "este", "esta", "estos", "estas",
            "son", "fue", "han", "hay", "ser", "está", "están", "entre", "desde",
            "hasta", "sobre", "también", "puede", "pueden", "todo", "toda", "todos",
            "todas", "otra", "otro", "cada", "cuando", "donde", "porque", "muy",
            "sin", "nos", "les", "ese", "esa", "eso", "aquí", "allí", "así", "solo",
            "sólo", "además", "entonces", "mismo", "misma", "hace", "hacer", "tiene",
            "tienen", "dime", "cuéntame", "explica", "sobre", "cuál", "cual",
        )
    }
}

private data class VoiceDocument(
    val title: String,
    val text: String,
)

private fun Document.asVoiceDocument(): VoiceDocument = VoiceDocument(title, text)

private fun Transcript.asVoiceDocument(title: String): VoiceDocument =
    VoiceDocument(title, fullText)
