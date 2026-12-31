package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.example.ui.SynthesisPhase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformVisualizer(
    phase: SynthesisPhase,
    isPlayingSavedClip: Boolean,
    modifier: Modifier = Modifier
) {
    val active = phase != SynthesisPhase.IDLE || isPlayingSavedClip
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val idleColor = MaterialTheme.colorScheme.outline

    val infiniteTransition = rememberInfiniteTransition(label = "waveform")
    val animPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (phase == SynthesisPhase.SYNTHESIZING) 950 else if (active) 1100 else 3200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        val barCount = 34
        val totalWidth = size.width
        val maxHeight = size.height
        val slotWidth = totalWidth / barCount
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(3f)
        val centerY = maxHeight / 2f

        val activeBrush = Brush.horizontalGradient(
            colors = listOf(primary, secondary, primary)
        )

        for (i in 0 until barCount) {
            val normalizedPos = i.toFloat() / (barCount - 1)
            // Taper edges gently like a studio oscilloscope window
            val window = sin(normalizedPos * PI).toFloat().coerceAtLeast(0.18f)

            val rawWave = when {
                phase == SynthesisPhase.SYNTHESIZING -> {
                    val scan = abs(sin((normalizedPos * 3.5f - animPhase / (2f * PI).toFloat()) * PI)).toFloat()
                    0.22f + scan * 0.72f
                }
                active -> {
                    val wave1 = abs(sin(animPhase * 2f + i * 0.48f))
                    val wave2 = abs(sin(animPhase * 1.1f - i * 0.27f))
                    0.18f + (wave1 * 0.58f + wave2 * 0.24f)
                }
                else -> {
                    val gentle = abs(sin(animPhase + i * 0.33f))
                    0.12f + gentle * 0.14f
                }
            }

            val barHeight = (maxHeight * rawWave * window).coerceIn(6f, maxHeight - 4f)
            val left = i * slotWidth + (slotWidth - barWidth) / 2f
            val top = centerY - barHeight / 2f

            if (active) {
                drawRoundRect(
                    brush = activeBrush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            } else {
                drawRoundRect(
                    color = idleColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
    }
}
