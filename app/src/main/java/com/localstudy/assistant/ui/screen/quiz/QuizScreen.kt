package com.localstudy.assistant.ui.screen.quiz

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.runtime.Composable
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.MilestonePlaceholder

@Composable
fun QuizScreen(
    documentId: String?,
    onBack: () -> Unit,
) {
    AppScaffold(
        title = if (documentId == null) "Examen" else "Examen del documento",
        onBack = onBack,
    ) {
        MilestonePlaceholder(
            title = "Exámenes de autoevaluación",
            milestone = "6",
            description = "El documento se divide en fragmentos y el LLM genera preguntas de " +
                "opción múltiple con gramática GBNF, que garantiza JSON válido. Cada examen se " +
                "guarda asociado a su documento.",
            icon = Icons.Rounded.Quiz,
        )
    }
}
