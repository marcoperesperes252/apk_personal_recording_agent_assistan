package com.localstudy.assistant.ui.screen.documents

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun DocumentsScreen() {
    AppScaffold(title = "Documentos") {
        MilestonePlaceholder(
            title = "Documentos PDF",
            milestone = "6",
            description = "Importación mediante Storage Access Framework y extracción de texto " +
                "con PDFBox-Android. Los archivos se copian al almacenamiento privado de la app.",
            icon = Icons.Rounded.Description,
        )
    }
}
