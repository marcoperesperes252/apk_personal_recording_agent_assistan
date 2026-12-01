package com.localstudy.assistant.ui.screen.voice

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun VoiceAssistantScreen(onBack: () -> Unit) {
    AppScaffold(title = "Asistente de voz", onBack = onBack) {
        MilestonePlaceholder(
            title = "Asistente de voz",
            milestone = "7",
            description = "Conversación por turnos: Silero VAD detecta el silencio, Whisper " +
                "transcribe, el LLM responde y Piper lee la respuesta. Sin streaming y sin nube.",
            icon = Icons.Rounded.Hearing,
        )
    }
}
