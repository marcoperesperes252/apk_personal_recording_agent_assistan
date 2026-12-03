package com.localstudy.assistant.ui.screen.quiz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localstudy.assistant.domain.model.Document
import com.localstudy.assistant.domain.model.Quiz
import com.localstudy.assistant.ui.components.AppScaffold

@Composable
fun QuizScreen(
    documentId: String?,
    documentIds: List<String>,
    onBack: () -> Unit,
    onOpenDocuments: () -> Unit,
    onStartQuiz: (List<String>) -> Unit,
    viewModel: QuizViewModel = hiltViewModel(),
) {
    val selectedIds = documentIds.ifEmpty { documentId?.let(::listOf).orEmpty() }
    val sourceLabel = if (selectedIds.size > 1) {
        "${selectedIds.size} documentos seleccionados"
    } else {
        documentId?.let { "el documento seleccionado" } ?: "los documentos"
    }
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val document by viewModel.document.collectAsStateWithLifecycle()
    val quiz by viewModel.quiz.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val answers by viewModel.answers.collectAsStateWithLifecycle()
    val submitted by viewModel.submitted.collectAsStateWithLifecycle()

    AppScaffold(
        title = when {
            selectedIds.size > 1 -> "Cuestionario combinado"
            documentId == null -> "Cuestionarios"
            else -> "Cuestionario"
        },
        onBack = onBack,
    ) {
        when {
            documentId == null && documentIds.isEmpty() -> QuizPicker(
                documents = documents,
                onOpenDocuments = onOpenDocuments,
                onStartQuiz = onStartQuiz,
            )

            document == null -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
            }

            isGenerating -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Generando preguntas usando solo el texto de $sourceLabel.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            quiz == null -> NoQuiz(
                document = document!!,
                sourceLabel = sourceLabel,
                error = error,
                onGenerate = viewModel::generate,
                onOpenDocuments = onOpenDocuments,
            )

            else -> QuizContent(
                document = document!!,
                quiz = quiz!!,
                answers = answers,
                submitted = submitted,
                error = error,
                onSelect = viewModel::selectAnswer,
                onSubmit = viewModel::submit,
                onRestart = viewModel::restart,
                onNewQuiz = viewModel::newQuiz,
                onClearError = viewModel::clearError,
            )
        }
    }
}

@Composable
private fun QuizPicker(
    documents: List<Document>,
    onOpenDocuments: () -> Unit,
    onStartQuiz: (List<String>) -> Unit,
) {
    var selectedIds by remember { mutableStateOf(listOf<String>()) }

    if (documents.isEmpty()) {
        EmptyState(
            title = "No hay documentos disponibles",
            message = "Importa un PDF en Documentos y vuelve para generar preguntas sobre su contenido.",
            actionLabel = "Abrir Documentos",
            onAction = onOpenDocuments,
        )
        return
    }

    fun toggle(documentId: String) {
        selectedIds = if (documentId in selectedIds) {
            selectedIds - documentId
        } else {
            selectedIds + documentId
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Selecciona uno o varios PDFs. El cuestionario usará únicamente " +
                    "frases y palabras que aparezcan literalmente en esos documentos: " +
                    "no se inventan datos ni opciones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(documents, key = { it.id }) { document ->
            val selected = document.id in selectedIds
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { toggle(document.id) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = document.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${document.pageCount} páginas · ${document.text.length} caracteres",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { toggle(document.id) },
                    )
                }
            }
        }
        item {
            Button(
                onClick = { onStartQuiz(selectedIds) },
                enabled = selectedIds.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (selectedIds.isEmpty()) {
                        "Selecciona un documento"
                    } else {
                        "Generar cuestionario (${selectedIds.size})"
                    },
                )
            }
        }
    }
}

@Composable
private fun NoQuiz(
    document: Document,
    sourceLabel: String,
    error: String?,
    onGenerate: () -> Unit,
    onOpenDocuments: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Quiz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = sourceLabel,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = error ?: "Genera un cuestionario usando solo frases y palabras que " +
                "aparecen literalmente en el texto de los PDFs seleccionados.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (error == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onGenerate, modifier = Modifier.fillMaxWidth()) {
            Text("Generar cuestionario")
        }
        if (document.text.isBlank()) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onOpenDocuments) {
                Text("Importar otro PDF")
            }
        }
    }
}

@Composable
private fun QuizContent(
    document: Document,
    quiz: Quiz,
    answers: Map<Int, Int>,
    submitted: Boolean,
    error: String?,
    onSelect: (Int, Int) -> Unit,
    onSubmit: () -> Unit,
    onRestart: () -> Unit,
    onNewQuiz: () -> Unit,
    onClearError: () -> Unit,
) {
    val score = quiz.questions.indices.count { index ->
        answers[index] == quiz.questions[index].correctIndex
    }
    val sourceLabel = if (quiz.documentIds.size > 1) {
        "${quiz.documentIds.size} documentos"
    } else {
        document.title
    }
    val sourceDetail = if (quiz.documentIds.size > 1) {
        "${quiz.questions.size} preguntas · ${quiz.documentIds.size} PDFs"
    } else {
        "${quiz.questions.size} preguntas · ${document.pageCount} páginas"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = sourceDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        error?.let { message ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        TextButton(onClick = onClearError) { Text("Cerrar") }
                    }
                }
            }
        }

        itemsIndexed(quiz.questions) { index, question ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "${index + 1}. ${question.question}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(8.dp))
                    question.options.forEachIndexed { optionIndex, option ->
                        val selected = answers[index] == optionIndex
                        val isCorrect = question.correctIndex == optionIndex
                        val container = when {
                            submitted && isCorrect -> MaterialTheme.colorScheme.primaryContainer
                            submitted && selected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                            selected -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !submitted) {
                                    onSelect(index, optionIndex)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { if (!submitted) onSelect(index, optionIndex) },
                                enabled = !submitted,
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = container,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = option,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    if (submitted) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Respuesta correcta: " +
                                question.options[question.correctIndex],
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Fuente textual de los PDFs:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "«${question.explanation}»",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            if (submitted) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Resultado: $score de ${quiz.questions.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onRestart) { Text("Repetir") }
                            Button(onClick = onNewQuiz) { Text("Nuevo cuestionario") }
                        }
                    }
                }
            } else {
                Column {
                    LinearProgressIndicator(
                        progress = {
                            answers.size.toFloat() / quiz.questions.size.coerceAtLeast(1)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onSubmit,
                        enabled = answers.size == quiz.questions.size,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Comprobar respuestas")
                    }
                    if (answers.size < quiz.questions.size) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Responde las ${quiz.questions.size} preguntas para corregir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAction) { Text(actionLabel) }
    }
}
