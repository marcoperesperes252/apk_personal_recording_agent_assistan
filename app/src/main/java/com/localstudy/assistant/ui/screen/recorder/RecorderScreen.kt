package com.localstudy.assistant.ui.screen.recorder

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun RecorderScreen() {
    AppScaffold(title = "Grabadora") {
        MilestonePlaceholder(
            title = "Grabación de clases",
            milestone = "2",
            description = "Servicio en primer plano que captura audio a 16 kHz mono y lo guarda " +
                "en WAV para Whisper. Incluirá forma de onda en vivo, límite configurable y " +
                "manejo de interrupciones.",
            icon = Icons.Rounded.Mic,
        )
    }
}
