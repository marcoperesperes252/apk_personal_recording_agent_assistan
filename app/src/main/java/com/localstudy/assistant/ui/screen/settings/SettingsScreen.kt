package com.localstudy.assistant.ui.screen.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun SettingsScreen() {
    AppScaffold(title = "Ajustes") {
        MilestonePlaceholder(
            title = "Ajustes y modelos",
            milestone = "3",
            description = "Selección y descarga reanudable de modelos STT, LLM y TTS con " +
                "verificación SHA-256, más las preferencias de grabación y almacenamiento.",
            icon = Icons.Rounded.Settings,
        )
    }
}
