package com.localstudy.assistant.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localstudy.assistant.data.local.model.DeviceCapabilities
import com.localstudy.assistant.data.local.model.ModelAssessment
import com.localstudy.assistant.data.local.model.ModelSpec
import com.localstudy.assistant.data.local.model.ModelState
import com.localstudy.assistant.data.local.model.ModelType
import com.localstudy.assistant.ui.components.AppScaffold
import java.util.Locale

private val RECORDING_LIMIT_OPTIONS = listOf(30, 60, 120, 180)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val maxMinutes by viewModel.maxRecordingMinutes.collectAsStateWithLifecycle()
    val selectedStt by viewModel.selectedSttModelId.collectAsStateWithLifecycle()
    val selectedLlm by viewModel.selectedLlmModelId.collectAsStateWithLifecycle()
    val selectedTts by viewModel.selectedTtsModelId.collectAsStateWithLifecycle()
    val selectedVad by viewModel.selectedVadModelId.collectAsStateWithLifecycle()
    val autoTranscribe by viewModel.autoTranscribe.collectAsStateWithLifecycle()
    val autoSummary by viewModel.autoSummary.collectAsStateWithLifecycle()
    val errorMessage by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        val message = errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    val sttModels = viewModel.catalog.filter { it.type == ModelType.STT }
    val llmModels = viewModel.catalog.filter { it.type == ModelType.LLM }
    val voiceModels = viewModel.catalog.filter {
        it.type == ModelType.TTS_VOICE || it.type == ModelType.VAD
    }

    AppScaffold(title = "Ajustes", snackbarHostState = snackbarHostState) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionTitle("Recursos de voz y texto")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Se descargan solo cuando los necesitas y se comprueban antes de " +
                        "usarlos. Ninguna llamada sale del dispositivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                DeviceRecommendationCard(
                    device = viewModel.device,
                    recommendedStt = viewModel.recommendedStt,
                    recommendedLlm = viewModel.recommendedLlm,
                )
            }

            item { ModelGroupHeader("Transcripción de voz") }

            items(sttModels, key = { it.id }) { spec ->
                ModelCard(
                    spec = spec,
                    state = modelStates[spec.id] ?: ModelState.NotDownloaded,
                    assessment = viewModel.assessmentOf(spec),
                    isRecommended = viewModel.recommendedStt?.id == spec.id,
                    isSelected = selectedStt == spec.id,
                    onDownload = { viewModel.download(spec) },
                    onPause = { viewModel.pause(spec) },
                    onDelete = { viewModel.delete(spec) },
                    onSelect = { viewModel.selectSttModel(spec.id) },
                )
            }

            item { ModelGroupHeader("Resúmenes y cuestionarios") }

            items(llmModels, key = { it.id }) { spec ->
                ModelCard(
                    spec = spec,
                    state = modelStates[spec.id] ?: ModelState.NotDownloaded,
                    assessment = viewModel.assessmentOf(spec),
                    isRecommended = viewModel.recommendedLlm?.id == spec.id,
                    isSelected = selectedLlm == spec.id,
                    onDownload = { viewModel.download(spec) },
                    onPause = { viewModel.pause(spec) },
                    onDelete = { viewModel.delete(spec) },
                    onSelect = { viewModel.selectLlmModel(spec.id) },
                )
            }

            item { ModelGroupHeader("Voz y detección") }

            items(voiceModels, key = { it.id }) { spec ->
                ModelCard(
                    spec = spec,
                    state = modelStates[spec.id] ?: ModelState.NotDownloaded,
                    assessment = viewModel.assessmentOf(spec),
                    isRecommended = false,
                    isSelected = when (spec.type) {
                        ModelType.TTS_VOICE -> selectedTts == spec.id
                        ModelType.VAD -> selectedVad == spec.id
                        else -> false
                    },
                    canSelect = !spec.fileName.endsWith(".json"),
                    onDownload = { viewModel.download(spec) },
                    onPause = { viewModel.pause(spec) },
                    onDelete = { viewModel.delete(spec) },
                    onSelect = {
                        when (spec.type) {
                            ModelType.TTS_VOICE -> viewModel.selectTtsModel(spec.id)
                            ModelType.VAD -> viewModel.selectVadModel(spec.id)
                            else -> Unit
                        }
                    },
                )
            }

            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Grabación")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Duración máxima por grabación",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RECORDING_LIMIT_OPTIONS.forEach { minutes ->
                        FilterChip(
                            selected = maxMinutes == minutes,
                            onClick = { viewModel.setMaxRecordingMinutes(minutes) },
                            label = { Text("$minutes min") },
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Procesamiento automático")
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Transcribir al guardar",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "La transcripción se procesa en segundo plano al terminar " +
                                "una grabación o importar un archivo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoTranscribe,
                        onCheckedChange = viewModel::setAutoTranscribe,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Generar resumen",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Destaca las ideas clave y las tareas de la transcripción.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = autoSummary,
                        onCheckedChange = viewModel::setAutoSummary,
                    )
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Privacidad")
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "El audio, los documentos y las transcripciones se guardan solo en " +
                            "este dispositivo. La copia de seguridad de Android está desactivada y " +
                            "no se envía ninguna telemetría. La red únicamente se usa para " +
                            "descargar los recursos que elijas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun DeviceRecommendationCard(
    device: DeviceCapabilities,
    recommendedStt: ModelSpec?,
    recommendedLlm: ModelSpec?,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Recomendado para tu dispositivo",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${device.deviceName} · ${formatRam(device.totalRamGb)} de RAM · " +
                    "${device.cpuCores} núcleos · ${formatSize(device.availableStorageBytes)} " +
                    "libres · Android API ${device.androidSdk}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Transcripción: ${recommendedStt?.name ?: "Ninguno disponible"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = "Texto: " + (
                    recommendedLlm?.name
                        ?: "no recomendado; el resumen funciona sin este recurso"
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Los recursos que no caben o consumirían demasiada batería se " +
                    "bloquean automáticamente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun ModelGroupHeader(text: String) {
    Spacer(Modifier.height(6.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ModelCard(
    spec: ModelSpec,
    state: ModelState,
    assessment: ModelAssessment,
    isRecommended: Boolean,
    isSelected: Boolean,
    canSelect: Boolean = true,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    onSelect: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (isRecommended) {
                        Text(
                            text = "Recomendado para este dispositivo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = "${formatSize(spec.sizeBytes)} · ${spec.license} · " +
                            "${spec.minRamGb} GB de RAM",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Seleccionado",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (spec.description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            assessment.reason?.let { reason ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (assessment.canDownload) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }

            Spacer(Modifier.height(10.dp))
            ModelStateRow(
                state = state,
                canDownload = assessment.canDownload,
                onDownload = onDownload,
                onPause = onPause,
                onDelete = onDelete,
                onSelect = onSelect,
                showSelect = isSelected,
                canSelect = canSelect,
            )
        }
    }
}

@Composable
private fun ModelStateRow(
    state: ModelState,
    canDownload: Boolean,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onDelete: () -> Unit,
    onSelect: () -> Unit,
    showSelect: Boolean,
    canSelect: Boolean,
) {
    when (state) {
        is ModelState.NotDownloaded -> {
            if (canDownload) {
                Button(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Descargar")
                }
            } else {
                OutlinedButton(onClick = {}, enabled = false) {
                    Text("No disponible para este dispositivo")
                }
            }
        }

        is ModelState.Downloading -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatSize(state.bytesDownloaded)} de " +
                            "${formatSize(state.totalBytes)} (${(state.progress * 100).toInt()} %)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onPause) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Pausar")
                    }
                }
            }
        }

        is ModelState.Paused -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pausada con ${formatSize(state.bytesDownloaded)} descargados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onDownload,
                    enabled = canDownload,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reanudar")
                }
            }
        }

        is ModelState.Verifying -> {
            Text(
                text = "Comprobando archivo…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        is ModelState.Downloaded -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Instalado · ${formatSize(state.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canSelect && !showSelect) {
                        TextButton(onClick = onSelect) { Text("Usar") }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Eliminar recurso",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        is ModelState.Failed -> {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = state.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(4.dp))
                TextButton(
                    onClick = onDownload,
                    enabled = canDownload,
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Reintentar") }
            }
        }
    }
}

/** Formatea un tamaño en bytes como `74 MB` o `1.04 GB`. */
private fun formatRam(gigabytes: Double): String =
    String.format(Locale.getDefault(), "%.2f GB", gigabytes)

private fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) {
        String.format(Locale.getDefault(), "%.2f GB", mb / 1024)
    } else {
        String.format(Locale.getDefault(), "%.0f MB", mb)
    }
}
