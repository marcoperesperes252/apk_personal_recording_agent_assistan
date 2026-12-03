package com.localstudy.assistant.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import com.localstudy.assistant.domain.model.PlaybackState
import com.localstudy.assistant.domain.model.Recording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Reproductor de las grabaciones WAV guardadas en disco.
 *
 * Usa [MediaPlayer] porque el formato ya es PCM local y no necesita decodificación
 * adicional. Expone un [PlaybackState] observable para que la pantalla pinte el botón
 * play/pausa y la barra de progreso sin bloquear el hilo principal.
 */
class AudioPlayer(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackState())

    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var focusRequest: AudioFocusRequest? = null
    private var stopAtMs: Long? = null

    /**
     * Reproduce [recording], o reanuda si ya era la grabaci�n cargada y est� en pausa.
     * Si [startPositionMs] no es null, empieza exactamente en esa posici�n. Si
     * [endPositionMs] no es null, se detiene autom�ticamente al llegar a ese punto.
     */
    fun play(
        recording: Recording,
        startPositionMs: Long? = null,
        endPositionMs: Long? = null,
    ) {
        val startAt = startPositionMs?.coerceAtLeast(0L)
        val stopAt = endPositionMs?.takeIf { end -> startAt == null || end > startAt }
        val current = _state.value
        if (current.recordingId == recording.id) {
            val existing = player
            if (existing != null) {
                if (existing.isPlaying && startAt == null && stopAt == null) return
                val duration = existing.duration
                val target = when {
                    startAt != null -> startAt
                    duration <= 0 || existing.currentPosition >= duration - REPLAY_THRESHOLD_MS -> 0L
                    else -> null
                }
                stopAtMs = stopAt
                if (target != null) {
                    val clamped = target.coerceIn(
                        0L,
                        _state.value.durationMs.coerceAtLeast(0L),
                    )
                    runCatching { existing.seekTo(clamped.toInt()) }
                    _state.update { it.copy(positionMs = clamped) }
                }
                existing.start()
                _state.update { it.copy(isPlaying = true, error = null) }
                requestAudioFocus()
                startTicker()
                return
            }
        }

        stop()

        val file = File(recording.audioPath)
        if (!file.exists()) {
            _state.value = PlaybackState(
                recordingId = recording.id,
                durationMs = recording.durationMs,
                error = "El archivo de audio ya no está disponible",
            )
            return
        }

        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()

            val duration = mp.duration.toLong().takeIf { it > 0 } ?: recording.durationMs
            mp.setOnCompletionListener { completed ->
                runCatching { completed.seekTo(0) }
                stopAtMs = null
                _state.update { it.copy(isPlaying = false, positionMs = 0L) }
                stopTicker()
                abandonAudioFocus()
            }
            mp.setOnErrorListener { _, what, extra ->
                _state.value = PlaybackState(
                    recordingId = recording.id,
                    durationMs = recording.durationMs,
                    error = "No se pudo reproducir el audio ($what/$extra)",
                )
                stopTicker()
                releasePlayer()
                abandonAudioFocus()
                true
            }

            val startPosition = startAt?.coerceIn(0L, duration) ?: 0L
            stopAtMs = stopAt?.coerceIn(0L, duration)
            if (startPosition > 0L) {
                runCatching { mp.seekTo(startPosition.toInt()) }
            }
            player = mp
            _state.value = PlaybackState(
                recordingId = recording.id,
                isPlaying = true,
                positionMs = startPosition,
                durationMs = duration,
            )
            requestAudioFocus()
            mp.start()
            startTicker()
        } catch (error: Exception) {
            releasePlayer()
            _state.value = PlaybackState(
                recordingId = recording.id,
                durationMs = recording.durationMs,
                error = error.message ?: "No se pudo reproducir el audio",
            )
        }
    }

    /** Reproduce exactamente el tramo [startPositionMs]..[endPositionMs] de [recording]. */
    fun playFrom(recording: Recording, startPositionMs: Long, endPositionMs: Long? = null) {
        play(
            recording = recording,
            startPositionMs = startPositionMs,
            endPositionMs = endPositionMs,
        )
    }

    /** Pausa la reproducción actual, conservando la posición. */
    fun pause() {
        val mp = player ?: return
        if (mp.isPlaying) {
            mp.pause()
            _state.update {
                it.copy(isPlaying = false, positionMs = mp.currentPosition.toLong())
            }
            stopTicker()
        }
    }

    /** Alterna entre reproducir y pausar la grabación indicada. */
    fun toggle(recording: Recording) {
        val current = _state.value
        if (current.recordingId == recording.id && current.isPlaying) {
            pause()
        } else {
            play(recording)
        }
    }

    /** Mueve el cursor de reproducción a [positionMs]. */
    fun seekTo(positionMs: Long) {
        val mp = player ?: return
        stopAtMs = null
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching { mp.seekTo(clamped.toInt()) }
        _state.update { it.copy(positionMs = clamped) }
    }

    /** Detiene la reproducción y libera el reproductor. */
    fun stop() {
        stopTicker()
        stopAtMs = null
        releasePlayer()
        abandonAudioFocus()
        _state.value = PlaybackState()
    }

    /** Libera todos los recursos; la instancia no debe reutilizarse después. */
    fun release() {
        stop()
        scope.cancel()
    }

    /** Limpia el error para que la pantalla no repita el aviso. */
    fun clearError() {
        _state.update { if (it.error == null) it else it.copy(error = null) }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val mp = player ?: break
                if (mp.isPlaying) {
                    val position = mp.currentPosition.toLong()
                    val limit = stopAtMs
                    if (limit != null && position >= limit) {
                        runCatching { mp.pause() }
                        runCatching { mp.seekTo(limit.toInt()) }
                        stopAtMs = null
                        _state.update { it.copy(isPlaying = false, positionMs = limit) }
                        abandonAudioFocus()
                        ticker = null
                        break
                    }
                    _state.update { it.copy(positionMs = position) }
                }
                delay(TICKER_INTERVAL_MS)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun releasePlayer() {
        player?.let { mp ->
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    pause()
                }
            }
            .build()
            .also { focusRequest = it }
        runCatching { manager.requestAudioFocus(request) }
    }

    private fun abandonAudioFocus() {
        val request = focusRequest ?: return
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }

    private companion object {
        const val TICKER_INTERVAL_MS = 200L

        /** Si quedan menos de 250 ms se considera que la pista terminó y se reinicia. */
        const val REPLAY_THRESHOLD_MS = 250
    }
}
