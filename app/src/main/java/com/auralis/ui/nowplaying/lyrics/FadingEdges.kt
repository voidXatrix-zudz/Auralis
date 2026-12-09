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

private const val FADE_CURVE_STOPS = 16

private fun smootherStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * t * (t * (t * 6f - 15f) + 10f)
}
