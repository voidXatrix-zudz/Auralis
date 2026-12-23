package com.auralis.ui.nowplaying.lyrics

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Edge masks for long lyric lines; fade amounts are read at draw time. */
fun Modifier.fadingEdges(width: Dp, start: () -> Float = { 0f }, end: () -> Float = { 0f }): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val fade = width.toPx().coerceAtMost(size.width / 2f)
            val stops = Array(FADE_CURVE_STOPS + 1) { index ->
                val t = index / FADE_CURVE_STOPS.toFloat()
                t to Color.Black.copy(alpha = 1f - smootherStep(t))
            }
            val leftMask = Brush.horizontalGradient(*stops, startX = 0f, endX = fade)
            val rightMask = Brush.horizontalGradient(*stops, startX = size.width, endX = size.width - fade)
            val rtl = layoutDirection == LayoutDirection.Rtl
            onDrawWithContent {
                drawContent()
                val leftAmount = (if (rtl) end() else start()).coerceIn(0f, 1f)
                val rightAmount = (if (rtl) start() else end()).coerceIn(0f, 1f)
                if (fade > 0f && leftAmount > 0f) {
                    drawRect(leftMask, Offset.Zero, Size(fade, size.height), alpha = leftAmount, blendMode = BlendMode.DstOut)
                }
                if (fade > 0f && rightAmount > 0f) {
                    drawRect(rightMask, Offset(size.width - fade, 0f), Size(fade, size.height), alpha = rightAmount, blendMode = BlendMode.DstOut)
                }
            }
        }

/**
 * Smooth vertical top + bottom viewport mask using offscreen DstIn blending so scrolling lyrics
 * dissolve gently instead of clipping sharply at the viewport edges.
 */
fun Modifier.fadingVerticalEdges(
    topFade: Dp = 48.dp,
    bottomFade: Dp = 72.dp,
): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val topPx = topFade.toPx().coerceIn(0f, size.height * 0.45f)
        val bottomPx = bottomFade.toPx().coerceIn(0f, size.height * 0.45f)
        val topStops = Array(FADE_CURVE_STOPS + 1) { index ->
            val t = index / FADE_CURVE_STOPS.toFloat()
            t to Color.Black.copy(alpha = smootherStep(t))
        }
        val bottomStops = Array(FADE_CURVE_STOPS + 1) { index ->
            val t = index / FADE_CURVE_STOPS.toFloat()
            t to Color.Black.copy(alpha = 1f - smootherStep(t))
        }
        val topMask = if (topPx > 0f) Brush.verticalGradient(*topStops, startY = 0f, endY = topPx) else null
        val bottomMask = if (bottomPx > 0f) Brush.verticalGradient(*bottomStops, startY = size.height - bottomPx, endY = size.height) else null
        onDrawWithContent {
            drawContent()
            if (topMask != null && topPx > 0f) {
                drawRect(topMask, Offset.Zero, Size(size.width, topPx), blendMode = BlendMode.DstIn)
            }
            if (bottomMask != null && bottomPx > 0f) {
                drawRect(bottomMask, Offset(0f, size.height - bottomPx), Size(size.width, bottomPx), blendMode = BlendMode.DstIn)
            }
        }
    }

private const val FADE_CURVE_STOPS = 16

private fun smootherStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}
