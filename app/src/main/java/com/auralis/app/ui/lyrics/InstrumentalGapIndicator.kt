package com.auralis.app.ui.lyrics

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.glass.rememberReduceMotion
import kotlin.math.PI
import kotlin.math.sin

/** Minimum instrumental gap duration (strictly > 3000 ms) to display the 3-dot indicator. */
const val INSTRUMENTAL_GAP_THRESHOLD_MS = 3_000L

/** True when [gapDurationMs] is strictly longer than [INSTRUMENTAL_GAP_THRESHOLD_MS] (> 3s). */
fun isInstrumentalGap(gapDurationMs: Long): Boolean = gapDurationMs > INSTRUMENTAL_GAP_THRESHOLD_MS

/**
 * Apple Music-style 3 floating dots (`• • •`) rendered during instrumental intros and interludes
 * (> 3 seconds). When [progress] (`0f..1f`) is provided, the dots fill progressively across the
 * break and smoothly fade/collapse right before the next lyric line begins.
 */
@Composable
fun InstrumentalGapIndicator(
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val reduceMotion = rememberReduceMotion()

    val enterScale: Float
    val enterAlpha: Float
    if (progress != null) {
        val p = progress.coerceIn(0f, 1f)
        val fadeIn = (p / 0.12f).coerceIn(0f, 1f)
        val fadeOut = ((1f - p) / 0.08f).coerceIn(0f, 1f)
        val envelope = minOf(fadeIn, fadeOut)
        enterAlpha = envelope
        enterScale = 0.85f + 0.15f * envelope
    } else {
        enterAlpha = 1f
        enterScale = 1f
    }

    val phase = if (reduceMotion) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "InstrumentalGapFloat")
        val animated by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "dotPhase",
        )
        animated
    }

    Row(
        modifier = modifier
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .graphicsLayer {
                alpha = enterAlpha
                scaleX = enterScale
                scaleY = enterScale
            },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (dotIndex in 0 until 3) {
            val dotAlpha = if (progress != null) {
                val p = progress.coerceIn(0f, 1f)
                val segStart = dotIndex * 0.30f
                val localFill = ((p - segStart) / 0.34f).coerceIn(0f, 1f)
                0.26f + 0.72f * localFill
            } else if (reduceMotion) {
                0.65f
            } else {
                val wave = 0.5f + 0.5f * sin(phase - dotIndex * 0.85f)
                0.28f + 0.68f * wave
            }

            val floatY = if (reduceMotion) {
                0f
            } else {
                sin(phase - dotIndex * 0.85f) * 2.5f
            }

            val dotScale = if (reduceMotion) {
                1f
            } else {
                0.92f + 0.14f * dotAlpha
            }

            Box(
                modifier = Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        translationY = floatY
                        scaleX = dotScale
                        scaleY = dotScale
                        alpha = dotAlpha
                    }
                    .background(color, shape = CircleShape),
            )
        }
    }
}
