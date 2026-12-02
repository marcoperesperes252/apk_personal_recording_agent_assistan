package com.localstudy.assistant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.max

/**
 * Forma de onda en vivo: dibuja una ventana deslizante de niveles de audio.
 *
 * Cada barra corresponde a un fragmento de la grabación y su altura es la amplitud
 * normalizada (0..1) de ese fragmento.
 */
@Composable
fun WaveformVisualizer(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Canvas(modifier = modifier) {
        if (amplitudes.isEmpty()) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, size.height / 2f - 1f),
                size = Size(size.width, 2f),
                cornerRadius = CornerRadius(1f, 1f),
            )
            return@Canvas
        }

        val slotWidth = size.width / amplitudes.size
        val barWidth = max(slotWidth * 0.55f, 1.5f)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        amplitudes.forEachIndexed { index, amplitude ->
            val normalized = amplitude.coerceIn(0f, 1f)
            // Un mínimo visible para que el silencio no oculte por completo la barra.
            val barHeight = max(size.height * normalized, barWidth)
            val left = index * slotWidth + (slotWidth - barWidth) / 2f
            val top = (size.height - barHeight) / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = radius,
            )
        }
    }
}
