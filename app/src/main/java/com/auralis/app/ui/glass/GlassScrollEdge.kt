package com.auralis.app.ui.glass

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Softly dissolves content under the top edge without adding a color layer of its own.
 */
fun Modifier.fadeTopEdge(
    height: Dp = 20.dp,
    strength: () -> Float = { 1f },
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val s = strength().coerceIn(0f, 1f)
        if (s > 0f) {
            val h = height.toPx().coerceAtMost(size.height)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 1f - s), Color.Black),
                    startY = 0f,
                    endY = h,
                ),
                size = Size(size.width, h),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * Softly dissolves content at the bottom edge without adding a color layer of its own.
 */
fun Modifier.fadeBottomEdge(
    height: Dp = 36.dp,
    strength: () -> Float = { 1f },
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val s = strength().coerceIn(0f, 1f)
        if (s > 0f) {
            val h = height.toPx().coerceAtMost(size.height)
            val startY = size.height - h
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Black.copy(alpha = 1f - s)),
                    startY = startY,
                    endY = size.height,
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, startY),
                size = Size(size.width, h),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** Combined top + bottom edge dissolve for scrollable glass and lyrics containers. */
fun Modifier.fadeVerticalEdges(
    topHeight: Dp = 44.dp,
    bottomHeight: Dp = 72.dp,
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val topH = topHeight.toPx().coerceIn(0f, size.height * 0.45f)
        val bottomH = bottomHeight.toPx().coerceIn(0f, size.height * 0.45f)
        if (topH > 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = 0f,
                    endY = topH,
                ),
                size = Size(size.width, topH),
                blendMode = BlendMode.DstIn,
            )
        }
        if (bottomH > 0f) {
            val startY = size.height - bottomH
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startY = startY,
                    endY = size.height,
                ),
                topLeft = androidx.compose.ui.geometry.Offset(0f, startY),
                size = Size(size.width, bottomH),
                blendMode = BlendMode.DstIn,
            )
        }
    }
