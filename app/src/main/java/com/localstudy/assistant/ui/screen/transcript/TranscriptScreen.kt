package com.localstudy.assistant.ui.screen.transcript

import android.content.ClipData
import android.content.Intent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localstudy.assistant.domain.model.PlaybackState
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingStatus
import com.localstudy.assistant.domain.model.Transcript
import com.localstudy.assistant.service.RecordingService
import com.localstudy.assistant.ui.components.AppScaffold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun TranscriptScreen(
    recordingId: String?,
    onBack: () -> Unit,
    onOpenRecording: (String) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: TranscriptViewModel = hiltViewModel(),
) {
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(playback.error) {
        val message = playback.error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearPlaybackError()
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is TranscriptEvent.ShareDocument -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = WORD_MIME_TYPE
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        putExtra(
                            Intent.EXTRA_SUBJECT,
                            recording?.title ?: "Resumen de la reunión",
                        )
                        clipData = ClipData.newRawUri("resumen", event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = Intent.createChooser(send, "Compartir resumen en Word")
                    val launched = runCatching {
                        context.startActivity(chooser)
                        true
                    }.getOrDefault(false)
                    if (!launched) {
                        snackbarHostState.showSnackbar(
                            "No hay una app disponible para compartir el archivo.",
                        )
                    }
                }

                is TranscriptEvent.Message -> {
                    snackbarHostState.showSnackbar(event.text)
                }
            }
        }
    }

    AppScaffold(
        title = "Transcripción",
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) {
        when {
            recordingId == null -> RecordingsPicker(
                recordings = recordings,
                onOpenRecording = onOpenRecording,
            )

            recording == null -> Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
            }

            else -> TranscriptDetail(
                recording = recording!!,
                transcript = transcript,
                playback = playback,
                uiState = uiState,
                onTranscribe = viewModel::transcribe,
                onGenerateSummary = viewModel::generateSummary,
                onExportWord = viewModel::exportWord,
                onOpenSettings = onOpenSettings,
                onClearError = viewModel::clearError,
                onToggleSegment = viewModel::toggleSegmentPlayback,
                onUpdateSegment = viewModel::updateSegmentText,
            )
        }
    }
}

@Composable
private fun RecordingsPicker(
    recordings: List<Recording>,
    onOpenRecording: (String) -> Unit,
) {
    if (recordings.isEmpty()) {
        EmptyState(
            title = "No hay grabaciones",
            message = "Graba o importa un audio desde la pestaña Grabar para transcribirlo aquí.",
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Elige una grabación para convertirla en texto. " +
                    "Todo el procesamiento ocurre en el teléfono.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(recordings, key = { it.id }) { recording ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenRecording(recording.id) },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = recording.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(RecordingService.formatElapsed(recording.durationMs))
                                append(" · ")
                                append(statusLabel(recording.status))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptDetail(
    recording: Recording,
    transcript: Transcript?,
    playback: PlaybackState,
    uiState: TranscriptionUiState,
    onTranscribe: () -> Unit,
    onGenerateSummary: () -> Unit,
    onExportWord: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearError: () -> Unit,
    onToggleSegment: (Long, Long) -> Unit,
    onUpdateSegment: (Int, String) -> Unit,
) {
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = recording.title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append(RecordingService.formatElapsed(recording.durationMs))
                            append(" · ")
                            append(formatDate(recording.createdAt))
                            append(" · ")
                            append(statusLabel(recording.status))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (uiState.isTranscribing) {
            item {
                var elapsedSeconds by remember { mutableLongStateOf(0L) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(1_000)
                        elapsedSeconds += 1
                    }
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (uiState.progress > 0.01f) {
                        LinearProgressIndicator(
                            progress = { uiState.progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = buildString {
                            append("Estamos procesando el audio en el tel\u00e9fono (")
                            append(elapsedSeconds)
                            append(" s")
                            if (uiState.progress > 0.01f) {
                                append(", ")
                                append((uiState.progress * 100).toInt())
                                append("%")
                            }
                            append("). El tiempo depende de la duraci\u00f3n del audio.")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        uiState.error?.let { error ->
            item {
                ErrorCard(
                    message = error,
                    onRetry = onTranscribe,
                    onOpenSettings = onOpenSettings,
                    onDismiss = onClearError,
                )
            }
        }

        if (transcript == null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Este audio a\u00fan no tiene transcripci\u00f3n.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onTranscribe,
                        enabled = !uiState.isTranscribing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (uiState.isTranscribing) {
                                "Transcribiendo\u2026"
                            } else {
                                "Transcribir y resumir"
                            },
                        )
                    }
                }
            }
        } else {
            item {
                SummaryCard(
                    summary = transcript.summary,
                    isSummarizing = uiState.isSummarizing,
                    onGenerate = onGenerateSummary,
                )
            }

            item {
                Button(
                    onClick = onExportWord,
                    enabled = !uiState.isExporting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (uiState.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (uiState.isExporting) {
                            "Generando Word…"
                        } else {
                            "Compartir resumen en Word"
                        },
                    )
                }
            }

            item {
                Column {
                    Text(
                        text = "Transcripción",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = transcript.fullText.ifBlank { "(sin texto reconocido)" },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Segmentos (${transcript.segments.size})",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            itemsIndexed(transcript.segments) { index, segment ->
                val isSegmentActive = playback.isActiveFor(recording.id) &&
                    playback.positionMs >= segment.startMs &&
                    playback.positionMs < segment.endMs
                val isSegmentPlaying = isSegmentActive && playback.isPlaying
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onToggleSegment(segment.startMs, segment.endMs) }) {
                        Icon(
                            imageVector = if (isSegmentPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isSegmentPlaying) {
                                "Pausar este segmento"
                            } else {
                                "Escuchar desde este segmento"
                            },
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = RecordingService.formatElapsed(segment.startMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(56.dp),
                    )
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSegmentActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            editingIndex = index
                            editingText = segment.text
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Corregir este segmento",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onTranscribe,
                    enabled = !uiState.isTranscribing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Volver a transcribir")
                }
            }
        }
    }

    editingIndex?.let { index ->
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Corregir segmento") },
            text = {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = { editingText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    label = { Text("Texto del segmento") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateSegment(index, editingText)
                        editingIndex = null
                    },
                    enabled = editingText.isNotBlank(),
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun SummaryCard(
    summary: String,
    isSummarizing: Boolean,
    onGenerate: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Resumen de la reunión",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(8.dp))
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Text(
                    text = "Todavía no hay resumen para esta transcripción.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onGenerate,
                    enabled = !isSummarizing,
                ) {
                    if (isSummarizing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isSummarizing) "Resumiendo…" else "Generar resumen")
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onRetry) { Text("Reintentar") }
                TextButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Abrir Ajustes")
                }
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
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
    }
}

private fun statusLabel(status: RecordingStatus): String = when (status) {
    RecordingStatus.RECORDED -> "sin transcribir"
    RecordingStatus.TRANSCRIBING -> "transcribiendo…"
    RecordingStatus.TRANSCRIBED -> "transcrita"
    RecordingStatus.SUMMARIZED -> "resumida"
    RecordingStatus.ERROR -> "error"
}

private fun formatDate(timestamp: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))

private const val WORD_MIME_TYPE =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
