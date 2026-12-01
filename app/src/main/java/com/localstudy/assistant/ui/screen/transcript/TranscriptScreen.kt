package com.localstudy.assistant.ui.screen.transcript

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun TranscriptScreen(
    recordingId: String?,
    onBack: () -> Unit,
) {
    AppScaffold(
        title = if (recordingId == null) "Transcripción" else "Transcripción de la grabación",
        onBack = onBack,
    ) {
        MilestonePlaceholder(
            title = "Transcripción y resumen",
            milestone = "4-5",
            description = "Whisper transcribirá el audio con marcas de tiempo por segmento y el " +
                "LLM local generará un resumen con tareas y notas. Todo el texto permanece en el dispositivo.",
            icon = Icons.Rounded.GraphicEq,
        )
    }
}
