package com.localstudy.assistant.ui.screen.recorder

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localstudy.assistant.data.local.prefs.AppPreferences
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingState
import com.localstudy.assistant.domain.repository.AudioRepository
import com.localstudy.assistant.service.RecordingService
import com.localstudy.assistant.service.RecordingSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Avisos de una sola vez para la pantalla de grabación. */
sealed interface RecorderEvent {
    data class Saved(val durationMs: Long) : RecorderEvent
    data class Failed(val message: String) : RecorderEvent
}

@HiltViewModel
class RecorderViewModel @Inject constructor(
    private val session: RecordingSession,
    private val audioRepository: AudioRepository,
    appPreferences: AppPreferences,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    /** Estado en vivo de la grabación, publicado por el servicio en primer plano. */
    val recordingState: StateFlow<RecordingState> = session.state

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
        ContextCompat.startForegroundService(context, RecordingService.startIntent(context))
    }

    fun stopRecording() {
        if (recordingState.value !is RecordingState.Recording) return
        context.startService(RecordingService.stopIntent(context))
    }

    fun deleteRecording(recordingId: String) {
        viewModelScope.launch {
            audioRepository.deleteRecording(recordingId)
        }
    }
}
