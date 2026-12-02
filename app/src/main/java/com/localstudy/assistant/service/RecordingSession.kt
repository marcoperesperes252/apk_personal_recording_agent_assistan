package com.localstudy.assistant.service

import com.localstudy.assistant.domain.model.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Estado de grabación compartido entre el [RecordingService] y la capa de UI.
 *
 * Es un singleton de Hilt: el servicio publica los cambios y el ViewModel los observa.
 * Evita depender de un binder y mantiene el temporizador vivo aunque la actividad
 * se destruya y se vuelva a crear.
 */
@Singleton
class RecordingSession @Inject constructor() {

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    internal fun publish(value: RecordingState) {
        _state.value = value
    }

    internal fun reset() {
        _state.value = RecordingState.Idle
    }
}
