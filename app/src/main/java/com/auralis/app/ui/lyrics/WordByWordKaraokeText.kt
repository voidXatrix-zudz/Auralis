package com.auralis.app.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.auralis.app.ui.glass.rememberReduceMotion
import com.auralis.app.ui.performance.LocalPerformanceProfile
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.domain.model.LrcLine
import com.auralis.app.domain.model.LrcWord
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Binary-search upper-bound lookup matching `lines.indexOfLast { it.timeMs <= positionMs }`
 * in O(log N) for sorted LRC lines.
 */
fun findActiveLyricIndex(lines: List<LrcLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var low = 0
    var high = lines.size - 1
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].timeMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

private fun TextLayoutResult.xOn(offset: Int, visualLine: Int, inset: Float = 0f): Float {
    val lineStart = getLineStart(visualLine)
    val lineEndVisible = getLineEnd(visualLine, visibleEnd = true)
    val lineLeft = getLineLeft(visualLine) + inset
    val lineRight = getLineRight(visualLine) + inset

    val rtl = getParagraphDirection(lineStart.coerceIn(0, (layoutInput.text.length - 1).coerceAtLeast(0))) ==
        ResolvedTextDirection.Rtl

    return when {
        offset <= lineStart -> if (rtl) lineRight else lineLeft
        offset >= lineEndVisible -> if (rtl) lineLeft else lineRight
        else -> (getHorizontalPosition(offset, usePrimaryDirection = true) + inset)
            .coerceIn(lineLeft, lineRight)
    }
}

private fun horizontalAt(
    layout: TextLayoutResult,
    chars: Float,
    visualLine: Int,
    spans: List<IntRange>,
): Float {
    val lineStart = layout.getLineStart(visualLine)
    val lineEndVisible = layout.getLineEnd(visualLine, visibleEnd = true)
    val lineEndAll = layout.getLineEnd(visualLine, visibleEnd = false)
    val word = spans.firstOrNull { chars >= it.first && chars < it.last + 1 }
    if (word != null && word.first >= lineStart && word.last + 1 <= lineEndVisible) {
        val from = layout.xOn(word.first, visualLine, 0f)
        val to = layout.xOn(word.last + 1, visualLine, 0f)
        return from + (to - from) * (chars - word.first) / (word.last + 1 - word.first)
    }
    val index = chars.toInt().coerceIn(lineStart, lineEndAll)
    val here = layout.xOn(index, visualLine, 0f)
    val rawNext = index + 1
    val textLen = layout.layoutInput.text.length
    val spills: Boolean = layout.getLineForOffset(rawNext.coerceIn(0, textLen)) != visualLine
    val next: Float = if (spills) {
        if (rawNext > lineEndVisible) {
            val rtl = layout.getParagraphDirection(
                visualLine.coerceAtMost(lineEndAll).coerceIn(0, (textLen - 1).coerceAtLeast(0)),
            ) == ResolvedTextDirection.Rtl
            val farLeft = layout.getLineLeft(visualLine)
            val farRight = layout.getLineRight(visualLine)
            if (rtl) farLeft else farRight
        } else {
            layout.xOn(rawNext.coerceAtMost(lineEndVisible), visualLine, 0f)
        }
    } else {
        layout.xOn(rawNext, visualLine, 0f)
    }
    return here + (next - here) * (chars - index)
}

private const val KARAOKE_SWEEP_FEATHER_DP = 28f

private fun ContentDrawScope.sweepText(
    layout: TextLayoutResult,
    revealedChars: Float,
    spans: List<IntRange>,
) {
    if (revealedChars <= 0f) return
    val textLen = layout.layoutInput.text.length
    if (revealedChars >= textLen) {
        drawContent()
        return
    }

    val rtl = layout.getParagraphDirection(0) == ResolvedTextDirection.Rtl
    val featherPx = KARAOKE_SWEEP_FEATHER_DP.dp.toPx()

    for (visualLine in 0 until layout.lineCount) {
        val lineStart = layout.getLineStart(visualLine)
        val lineEndAll = layout.getLineEnd(visualLine, visibleEnd = false)

        if (revealedChars <= lineStart) return

        val top = layout.getLineTop(visualLine)
        val bottom = layout.getLineBottom(visualLine)
        val lineLeft = layout.getLineLeft(visualLine)
        val lineRight = layout.getLineRight(visualLine)

        if (revealedChars >= lineEndAll) {
            clipRect(left = lineLeft, top = top, right = lineRight, bottom = bottom) {
                this@sweepText.drawContent()
            }
        } else {
            val charPos = horizontalAt(layout, revealedChars, visualLine, spans)
            val safeCut = charPos.coerceIn(lineLeft, lineRight)
            val (clipLeft, clipRight) = if (rtl) safeCut to lineRight else lineLeft to safeCut

            if (clipLeft < clipRight) {
                clipRect(left = clipLeft, top = top, right = clipRight, bottom = bottom) {
                    this@sweepText.drawContent()
                }
            }
            if (featherPx > 0f) {
                val from = if (rtl) (safeCut - featherPx).coerceAtLeast(lineLeft) else safeCut
                val to = if (rtl) safeCut else (safeCut + featherPx).coerceAtMost(lineRight)
                if (to > from) {
                    val layer = Rect(from, top, to, bottom)
                    drawContext.canvas.saveLayer(layer, Paint())
                    clipRect(left = from, top = top, right = to, bottom = bottom) {
                        this@sweepText.drawContent()
                    }
                    val brush = if (rtl) {
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.White), startX = from, endX = to)
                    } else {
                        Brush.horizontalGradient(listOf(Color.White, Color.Transparent), startX = from, endX = to)
                    }
                    drawRect(brush, Offset(from, top), Size(to - from, bottom - top), blendMode = BlendMode.DstIn)
                    drawContext.canvas.restore()
                }
            }
        }
    }
}

object KaraokeProgressMath {
    fun alphaForDistance(distance: Int): Float = when (distance) {
        0 -> 1.0f
        1 -> 0.58f
        2 -> 0.40f
        else -> 0.28f
    }

    fun scaleForDistance(distance: Int): Float = when (distance) {
        0 -> 1.0f
        1 -> 0.94f
        2 -> 0.90f
        else -> 0.88f
    }
}

private val LrcLine.sweepSpans: List<IntRange>
    get() {
        if (words.isEmpty()) return emptyList()
        val spans = ArrayList<IntRange>(words.size)
        var offset = 0
        for (word in words) {
            val length = word.text.length
            if (length > 0) spans += offset until (offset + length)
            offset += length + if (word.joinsNext) 0 else 1
        }
        return spans
    }

private fun LrcWord.effectiveEndMs(nextWordStartMs: Long?, lineEndMs: Long?): Long {
    return endMs?.takeIf { it > timeMs }
        ?: nextWordStartMs?.takeIf { it > timeMs }
        ?: lineEndMs?.takeIf { it > timeMs }
        ?: (timeMs + 420L)
}

private fun LrcLine.revealedChars(positionMs: Long): Float {
    if (positionMs < timeMs) return 0f
    if (words.isEmpty()) {
        val end = endMs?.takeIf { it > timeMs } ?: (timeMs + 3500L)
        if (positionMs >= end) return text.length.toFloat()
        val fraction = (positionMs - timeMs).toFloat() / (end - timeMs).toFloat()
        return text.length * fraction.coerceIn(0f, 1f)
    }
    var offset = 0
    for (idx in words.indices) {
        val word = words[idx]
        val wordEnd = word.effectiveEndMs(words.getOrNull(idx + 1)?.timeMs, endMs)
        val length = word.text.length
        if (positionMs <= word.timeMs) return offset.toFloat()
        if (positionMs < wordEnd) {
            val duration = (wordEnd - word.timeMs).coerceAtLeast(1L).toFloat()
            val revealedInWord = length * ((positionMs - word.timeMs) / duration).coerceIn(0f, 1f)
            return offset + revealedInWord.coerceIn(0f, length.toFloat())
        }
        offset += length + if (word.joinsNext) 0 else 1
    }
    return text.length.toFloat()
}

/**
 * Indivisible word unit composed of 1 or more consecutive [LrcWord] syllable tokens where
 * preceding tokens have [LrcWord.joinsNext] == true.
 */
internal data class WordCluster(
    val startIndex: Int,
    val tokens: List<LrcWord>,
)

/** Groups syllable-split [LrcWord]s into indivisible word clusters for non-breaking FlowRow layout. */
internal fun groupWordClusters(words: List<LrcWord>): List<WordCluster> {
    if (words.isEmpty()) return emptyList()
    val clusters = mutableListOf<WordCluster>()
    var currentStart = 0
    val current = mutableListOf<LrcWord>()
    words.forEachIndexed { index, word ->
        if (current.isEmpty()) currentStart = index
        current += word
        if (!word.joinsNext || index == words.lastIndex) {
            clusters += WordCluster(currentStart, current.toList())
            current.clear()
        }
    }
    return clusters
}

private fun LrcWord.revealedCharsInWord(positionMs: Long, effectiveEnd: Long): Float {
    if (positionMs <= timeMs) return 0f
    if (positionMs >= effectiveEnd) return text.length.toFloat()
    val duration = (effectiveEnd - timeMs).coerceAtLeast(1L).toFloat()
    return text.length * ((positionMs - timeMs) / duration).coerceIn(0f, 1f)
}

private class Spline(private val xs: FloatArray, private val ys: FloatArray) {
    private val m = FloatArray(xs.size)

    init {
        val n = xs.size
        val cp = FloatArray(n)
        val dp = FloatArray(n)
        for (i in 1 until n - 1) {
            val h0 = xs[i] - xs[i - 1]
            val h1 = xs[i + 1] - xs[i]
            val b = 2f * (h0 + h1)
            val d = 6f * ((ys[i + 1] - ys[i]) / h1 - (ys[i] - ys[i - 1]) / h0)
            val den = if (i == 1) b else b - h0 * cp[i - 1]
            cp[i] = h1 / den
            dp[i] = if (i == 1) d / den else (d - h0 * dp[i - 1]) / den
        }
        if (n > 2) {
            m[n - 2] = dp[n - 2]
            for (i in n - 3 downTo 1) m[i] = dp[i] - cp[i] * m[i + 1]
        }
    }

    fun at(x0: Float): Float {
        val n = xs.size
        val x = x0.coerceIn(xs.first(), xs.last())
        var i = 0
        while (i < n - 2 && x > xs[i + 1]) i++
        val h = xs[i + 1] - xs[i]
        val a = (xs[i + 1] - x) / h
        val b = (x - xs[i]) / h
        return a * ys[i] + b * ys[i + 1] +
            ((a * a * a - a) * m[i] + (b * b * b - b) * m[i + 1]) * h * h / 6f
    }
}

private class Spr(var pos: Float, private val freq: Float, private val damping: Float) {
    var vel = 0f

    fun step(goal: Float, dt: Float) {
        val f = freq * 2f * Math.PI.toFloat()
        val q = exp(-damping * f * dt)
        val c = sqrt(1f - damping * damping)
        val i = cos(dt * f * c)
        val j = sin(dt * f * c)
        val z = j / c
        val y = j / (f * c)
        val o = pos - goal
        val newPos = (o * (i + z * damping) + vel * y) * q + goal
        val newVel = (vel * (i - z * damping) - o * (z * f)) * q
        pos = newPos
        vel = newVel
    }
}

private val BounceScale = Spline(floatArrayOf(0f, 0.7f, 1f), floatArrayOf(0.95f, 1.0505f, 1f))
private val BounceLift = Spline(floatArrayOf(0f, 0.9f, 1f), floatArrayOf(0.01f, -1f / 60f, 0f))

private const val BOUNCE_SCALE_GAIN = 1.6f
private const val BOUNCE_LIFT_GAIN = 6f

private val StartCenterOrigin = TransformOrigin(0f, 0.5f)
private val WordCenterOrigin = TransformOrigin(0.5f, 0.5f)

@Composable
private fun ActiveKaraokeCluster(
    cluster: WordCluster,
    allWords: List<LrcWord>,
    lineEndMs: Long?,
    textStyle: TextStyle,
    glowTextStyle: TextStyle,
    baseColor: Color,
    sweepColor: Color,
    liftPx: Float,
    positionProvider: () -> Long,
) {
    val clusterStartMs = cluster.tokens.first().timeMs
    val lastIdx = cluster.startIndex + cluster.tokens.lastIndex
    val clusterEndMs = cluster.tokens.last().effectiveEndMs(allWords.getOrNull(lastIdx + 1)?.timeMs, lineEndMs)

    var currentLiftPx by remember(cluster, liftPx) { mutableFloatStateOf(0f) }
    var framePlayPositionMs by remember(cluster) { mutableLongStateOf(positionProvider()) }
    val provider by rememberUpdatedState(positionProvider)

    LaunchedEffect(cluster, liftPx) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            last = now
            val pos = provider()
            framePlayPositionMs = pos

            val targetLift = if (liftPx == 0f || pos < clusterStartMs) {
                0f
            } else if (pos < clusterEndMs) {
                val dur = (clusterEndMs - clusterStartMs).coerceAtLeast(1L).toFloat()
                val t = ((pos - clusterStartMs) / dur).coerceIn(0f, 1f)
                // Smooth monotonic ease-out lift (no bounce/rebound).
                val eased = 1f - (1f - t) * (1f - t)
                liftPx * eased
            } else {
                // Already sung on the active line: hold at lifted offset (zero mid-line drop).
                liftPx
            }
            val alpha = 1f - exp(-18f * dt)
            currentLiftPx += (targetLift - currentLiftPx) * alpha
        }
    }

    androidx.compose.foundation.layout.Row(
        modifier = Modifier.graphicsLayer {
            translationY = currentLiftPx
        },
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cluster.tokens.forEachIndexed { tokenOffset, word ->
            val globalIdx = cluster.startIndex + tokenOffset
            val nextStart = allWords.getOrNull(globalIdx + 1)?.timeMs
            val wordEnd = word.effectiveEndMs(nextStart, lineEndMs)
            key("${word.timeMs}_$globalIdx") {
                var wordLayout by remember(word.text) { mutableStateOf<TextLayoutResult?>(null) }
                Box {
                    Text(
                        text = word.text,
                        style = textStyle,
                        color = baseColor,
                        onTextLayout = { wordLayout = it },
                    )
                    Text(
                        text = word.text,
                        style = glowTextStyle,
                        color = sweepColor,
                        modifier = Modifier.drawWithContent {
                            val layout = wordLayout
                            val pos = framePlayPositionMs
                            val revealed = word.revealedCharsInWord(pos, wordEnd)
                            if (layout != null && revealed > 0f) {
                                sweepText(layout, revealed, emptyList())
                            } else if (revealed >= word.text.length) {
                                drawContent()
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * Ported Node Player karaoke line item with ExtraBold typography, active-line
 * word-by-word spring lift/bounce + syllable clip sweep fill.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordByWordKaraokeText(
    line: LrcLine,
    index: Int,
    activeIndex: Int,
    currentPositionMs: Long = 0L,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color(0xFFC0C0C0),
    accentSweepColor: Color = activeColor,
    fontSize: TextUnit = 32.sp,
    positionProvider: () -> Long = { currentPositionMs },
    glowIntensity: Float = 1.0f,
    glowColor: Color = Color.White,
    isBold: Boolean = true,
    bounceFactor: Float = 1.0f,
    selectedForCard: Boolean = false,
    selectionMode: Boolean = false,
    /** Romanized/translated line drawn under the original in [com.auralis.app.domain.model.LyricsDisplayMode.DUAL_LINE]. */
    secondaryText: String? = null,
) {
    val distance = abs(index - activeIndex)
    val isActive = distance == 0

    val targetAlpha = when {
        selectionMode && selectedForCard -> 1.0f
        selectionMode -> 0.42f
        else -> KaraokeProgressMath.alphaForDistance(distance)
    }
    val targetScale = if (selectionMode) 1.0f else KaraokeProgressMath.scaleForDistance(distance)

    val animatedAlpha = remember { Animatable(targetAlpha) }
    val animatedScale = remember { Animatable(targetScale) }

    LaunchedEffect(targetAlpha) {
        animatedAlpha.animateTo(targetAlpha, animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(targetScale) {
        animatedScale.animateTo(
            targetScale,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 240f),
        )
    }

    val interactionSource = remember { MutableInteractionSource() }
    val currentPositionProvider by rememberUpdatedState(positionProvider)
    val density = LocalDensity.current
    val reduceMotion = rememberReduceMotion()
    val perfProfile = LocalPerformanceProfile.current
    val liftPx = remember(density, reduceMotion, perfProfile.isLow, bounceFactor) {
        if (reduceMotion || perfProfile.isLow || bounceFactor <= 0f) {
            0f
        } else {
            with(density) { (-2.2).dp.toPx() }
        }
    }
    val wordSpacing = with(density) { (fontSize * 0.26f).toDp() }

    val lyricsFontFamily = LocalLyricsFontFamily.current

    val subtleGlowShadow = remember(glowIntensity, glowColor) {
        if (glowIntensity > 0.02f) {
            Shadow(
                color = glowColor.copy(alpha = (0.55f * glowIntensity).coerceIn(0f, 1f)),
                offset = Offset.Zero,
                blurRadius = (18f * glowIntensity),
            )
        } else {
            null
        }
    }

    val textStyle = remember(fontSize, isActive, lyricsFontFamily, isBold) {
        TextStyle(
            fontFamily = lyricsFontFamily,
            fontSize = fontSize,
            fontWeight = if (isActive) (if (isBold) FontWeight.Black else FontWeight.Bold) else (if (isBold) FontWeight.Bold else FontWeight.Medium),
            fontSynthesis = FontSynthesis.All,
            lineHeight = (fontSize.value * 1.22f).sp,
            letterSpacing = (-0.65).sp,
            textAlign = TextAlign.Start,
        )
    }

    val activeGlowTextStyle = remember(textStyle, subtleGlowShadow, isBold) {
        textStyle.copy(
            fontWeight = if (isBold) FontWeight.Black else FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            shadow = subtleGlowShadow,
        )
    }

    val activeBaseColor = remember(activeColor) { activeColor.copy(alpha = 0.45f) }
    val sweepResolvedColor = if (accentSweepColor != Color.Unspecified) accentSweepColor else activeColor

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = animatedScale.value
                scaleY = animatedScale.value
                this.alpha = animatedAlpha.value
                this.transformOrigin = StartCenterOrigin
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                onSeek(line.timeMs)
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!selectionMode && isActive && line.words.isNotEmpty()) {
                val clusters = remember(line.words) { groupWordClusters(line.words) }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(wordSpacing, Alignment.Start),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    clusters.forEach { cluster ->
                        key("${cluster.startIndex}_${cluster.tokens.first().timeMs}") {
                            ActiveKaraokeCluster(
                                cluster = cluster,
                                allWords = line.words,
                                lineEndMs = line.endMs,
                                textStyle = textStyle,
                                glowTextStyle = activeGlowTextStyle,
                                baseColor = activeBaseColor,
                                sweepColor = sweepResolvedColor,
                                liftPx = liftPx,
                                positionProvider = currentPositionProvider,
                            )
                        }
                    }
                }
            } else if (!selectionMode && isActive) {
                var textLayout by remember(line.text) { mutableStateOf<TextLayoutResult?>(null) }
                var linePlayPosMs by remember(line) { mutableLongStateOf(currentPositionProvider()) }

                LaunchedEffect(line) {
                    while (true) {
                        withFrameNanos { it }
                        linePlayPosMs = currentPositionProvider()
                    }
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = line.text,
                        style = textStyle,
                        color = activeBaseColor,
                        onTextLayout = { textLayout = it },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = line.text,
                        style = activeGlowTextStyle,
                        color = sweepResolvedColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawWithContent {
                                val layout = textLayout
                                val pos = linePlayPosMs
                                val revealed = line.revealedChars(pos)
                                if (layout != null && revealed > 0f) {
                                    sweepText(layout, revealed, line.sweepSpans)
                                } else if (revealed >= line.text.length) {
                                    drawContent()
                                }
                            },
                    )
                }
            } else {
                Text(
                    text = line.text,
                    style = textStyle,
                    color = if (selectionMode && selectedForCard) activeColor else inactiveColor,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!selectionMode && !secondaryText.isNullOrBlank()) {
            Text(
                text = secondaryText,
                fontFamily = lyricsFontFamily,
                fontSize = (fontSize.value * 0.56f).sp,
                fontWeight = if (isBold) FontWeight.SemiBold else FontWeight.Normal,
                color = inactiveColor.copy(alpha = 0.85f),
                lineHeight = (fontSize.value * 0.70f).sp,
                letterSpacing = 0.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            )
        }
    }
}
