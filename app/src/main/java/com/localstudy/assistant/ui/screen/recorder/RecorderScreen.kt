package com.localstudy.assistant.ui.screen.recorder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localstudy.assistant.domain.model.Recording
import com.localstudy.assistant.domain.model.RecordingState
import com.localstudy.assistant.service.RecordingService
import com.localstudy.assistant.ui.components.AppScaffold
import com.localstudy.assistant.ui.components.WaveformVisualizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val WAVEFORM_BARS = 48

@Composable
fun RecorderScreen(
    viewModel: RecorderViewModel = hiltViewModel(),
) {
    val state by viewModel.recordingState.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val maxMinutes by viewModel.maxRecordingMinutes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val context = LocalContext.current
    var hasAudioPermission by remember { mutableStateOf(context.hasAudioPermission()) }
    var hasNotificationPermission by remember { mutableStateOf(context.hasNotificationPermission()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        hasAudioPermission = result[Manifest.permission.RECORD_AUDIO] == true
        hasNotificationPermission = result[Manifest.permission.POST_NOTIFICATIONS] == true
    }

    val amplitudes = remember { mutableStateListOf<Float>() }

    LaunchedEffect(Unit) {
        viewModel.recordingState.collect { current ->
            when (current) {
                is RecordingState.Recording -> {
                    amplitudes.add(current.amplitude)
                    while (amplitudes.size > WAVEFORM_BARS) amplitudes.removeAt(0)
                }

                is RecordingState.Idle -> amplitudes.clear()
                else -> Unit
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is RecorderEvent.Saved -> snackbarHostState.showSnackbar(
                    "Grabación guardada (${RecordingService.formatElapsed(event.durationMs)})",
                )

                is RecorderEvent.Failed -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    val isRecording = state is RecordingState.Recording
    val elapsed = (state as? RecordingState.Recording)?.elapsedMs ?: 0L

    AppScaffold(title = "Grabadora", snackbarHostState = snackbarHostState) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RecordingTimer(elapsedMs = elapsed, isRecording = isRecording)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isRecording) {
                            "Grabando en WAV 16 kHz mono · máx. $maxMinutes min"
                        } else {
                            "Toca el micrófono para grabar una clase"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                WaveformVisualizer(
                    amplitudes = amplitudes,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp),
                    barColor = if (isRecording) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                )
            }

            item {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    RecordButton(
                        isRecording = isRecording,
                        enabled = hasAudioPermission,
                        onClick = {
                            if (isRecording) {
                                viewModel.stopRecording()
                            } else {
                                viewModel.startRecording()
                            }
                        },
                    )
                }
            }

            item {
                AnimatedVisibility(visible = !hasAudioPermission) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "La app necesita permiso de micrófono para grabar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.RECORD_AUDIO,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ),
                            )
                        }) {
                            Text("Conceder permisos")
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = hasAudioPermission && !hasNotificationPermission) {
                    Text(
                        text = "Sin permiso de notificaciones no verás el aviso de grabación " +
                            "en la barra de estado, pero la captura funciona igual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                Text(
                    text = "Grabaciones",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (recordings.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Todavía no hay grabaciones. Las que guardes aparecerán aquí " +
                                "y se transcribirán con Whisper en el Milestone 4.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(recordings, key = { it.id }) { recording ->
                    RecordingRow(
                        recording = recording,
                        onDelete = { viewModel.deleteRecording(recording.id) },
                    )
                }
            }
        }
    }
}

/**
 * Reloj de grabación que reduce su tamaño cuando la pantalla es estrecha o la
 * persona usuaria tiene una escala de fuente grande, para que nunca se recorte.
 */
@Composable
private fun RecordingTimer(elapsedMs: Long, isRecording: Boolean) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val fontSize = (maxWidth.value / (0.62f * 8f) / fontScale).coerceIn(18f, 45f)
        Text(
            text = RecordingService.formatElapsed(elapsedMs),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = fontSize.sp),
            fontFamily = FontFamily.Monospace,
            color = if (isRecording) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RecordButton(
    isRecording: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val background = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant
        isRecording -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isRecording -> MaterialTheme.colorScheme.onError
        else -> MaterialTheme.colorScheme.onPrimary
    }

    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(88.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = background,
            contentColor = content,
        ),
    ) {
        Icon(
            imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
            contentDescription = if (isRecording) "Detener grabación" else "Iniciar grabación",
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun RecordingRow(
    recording: Recording,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.title,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = buildString {
                        append(RecordingService.formatElapsed(recording.durationMs))
                        append(" · ")
                        append(formatTimestamp(recording.createdAt))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Eliminar grabación",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))

private fun Context.hasAudioPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.hasNotificationPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
