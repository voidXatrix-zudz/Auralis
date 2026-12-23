package com.auralis.ui.nowplaying.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.toSize
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.style.ResolvedTextDirection
import com.auralis.ui.nowplaying.LyricPlayhead
import com.auralis.ui.nowplaying.LyricsUiSettings
import com.auralis.app.ui.theme.LyricsTypography
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private const val PANEL_ALPHA_UNSYNCED = 0.45f
private const val GLOW_ALPHA = 0.62f
private const val ACTIVE_GLOW_BLUR_DP = 6f
private const val GLOW_ROOM_DP = 10f
private const val WORD_RISE_DP = 2f
private const val WIPE_FEATHER_DP = 30f
private const val LINE_SETTLE_MS = 400
private const val TRANSLATION_MOTION_MS = 540
private const val PARTICLES_PER_VOICE = 18
private const val SAME_CLOCK_NANOS = 250_000_000L
private const val STRIP_FONT_SIZE_SP = 16
private const val STRIP_LINE_HEIGHT_SP = 20
private const val STRIP_DIM_ALPHA = 0.42f
private const val STRIP_LIT_ALPHA = 0.96f
private const val STRIP_EDGE_DP = 12f
private const val STRIP_FOLLOW_FRACTION = 0.6f
private const val STRIP_MS_PER_CHAR = 100L
private const val STRIP_MIN_SUNG_MS = 600L
private const val STRIP_MAX_SUNG_MS = 6_000L
private const val STRIP_TINY_SUNG_MS = 300L
private const val STRIP_SUNG_SHARE_OF_GAP = 0.92f
private val LYRIC_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)
private val WIDE_ALPHA_FALLOFF = listOf(1f, 0.8f, 0.7f, 0.58f, 0.46f)
private val PHONE_ALPHA_FALLOFF = listOf(1f, 0.74f, 0.6f, 0.48f, 0.4f, 0.34f)
private val BLUR_FALLOFF_DP = listOf(0f, 0.7f, 0.7f, 1.1f, 1.5f)

private fun normalizeSubLine(text: String): String =
    text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

/** Lyrics panel and its clock. The frame loop exists only while playing in the foreground. */
@Composable
fun PlayerLyrics(
    lines: List<LyricLine>,
    playhead: LyricPlayhead,
    trackKey: Any,
    modifier: Modifier = Modifier,
    settings: LyricsUiSettings = LyricsUiSettings(),
    clockPosition: State<Long>? = null,
    onToggleControls: () -> Unit = {},
    onSeek: (Long) -> Unit = {},
    focusAnchorFraction: Float = 0.5f,
    topFade: androidx.compose.ui.unit.Dp = 44.dp,
    bottomFade: androidx.compose.ui.unit.Dp = 72.dp,
) {
    val clockMs = clockPosition ?: rememberLyricClock(trackKey, playhead, settings.offsetMs)
    val listState = rememberLazyListState()
    val growth = remember { CharGrowth() }
    val configuration = LocalConfiguration.current
    val isPhone = configuration.screenWidthDp < 600
    val hasDuet = remember(lines) { lines.any { it.alignment == LyricAlignment.End } }
    val activeRows by remember(lines, clockMs) {
        derivedStateOf { activeLyricRows(lines, clockMs.value) }
    }
    val focusIndex by remember(lines, clockMs) {
        derivedStateOf {
            activeLyricRows(lines, clockMs.value).firstOrNull() ?: scrollLead(lines, clockMs.value)
        }
    }

    LaunchedEffect(lines, focusIndex, focusAnchorFraction) {
        if (focusIndex !in lines.indices) return@LaunchedEffect
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusIndex }
        val centered = if (visible == null) {
            listState.animateScrollToItem(focusIndex)
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusIndex }
            }.first { it != null }
        } else {
            visible
        } ?: return@LaunchedEffect
        // The requested anchor is the lyric row's top, not its center.
        val anchorTop = (listState.layoutInfo.viewportSize.height * focusAnchorFraction).toInt()
        val delta = centered.offset - anchorTop
        if (abs(delta) > 1) {
            listState.animateScrollBy(delta.toFloat(), tween(LINE_SETTLE_MS, easing = LYRIC_EASING))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val focusAnchor = maxHeight * focusAnchorFraction.coerceIn(0f, 1f)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .fadingVerticalEdges(topFade = topFade, bottomFade = bottomFade)
                .padding(horizontal = 22.dp)
                .onUnclaimedLyricsTap(enabled = true, onTap = onToggleControls),
            contentPadding = PaddingValues(
                top = focusAnchor,
                bottom = (maxHeight - focusAnchor).coerceAtLeast(0.dp),
            ),
            verticalArrangement = Arrangement.Top,
        ) {
            itemsIndexed(
                lines,
                key = { _, line -> "${line.timeMs}:${line.alignment}:${line.text.hashCode()}:${line.words.hashCode()}" },
            ) { index, line ->
                val depth = abs(index - focusIndex)
                val alphas = if (isPhone) PHONE_ALPHA_FALLOFF else WIDE_ALPHA_FALLOFF
                val falloffAlpha = alphas.getOrElse(depth) { alphas.last() }
                val blurRadius = if (settings.lyricsBlur && !settings.reduceDynamicBlur) {
                    BLUR_FALLOFF_DP.getOrElse(depth) { BLUR_FALLOFF_DP.last() }
                } else 0f
                when {
                    line.isGap -> GapIndicator(
                        startMs = line.timeMs,
                        endMs = lines.getOrNull(index + 1)?.timeMs,
                        positionState = clockMs,
                        active = index in activeRows,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    else -> LyricPanelRow(
                        line = line,
                        active = index in activeRows,
                        positionState = clockMs,
                        settings = settings,
                        duet = hasDuet,
                        alpha = falloffAlpha,
                        blurRadius = blurRadius,
                        growth = growth,
                        onSeek = {
                            onSeek(line.timeMs)
                            onToggleControls()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricPanelRow(
    line: LyricLine,
    active: Boolean,
    positionState: State<Long>,
    settings: LyricsUiSettings,
    duet: Boolean,
    alpha: Float,
    blurRadius: Float,
    growth: CharGrowth,
    onSeek: () -> Unit,
) {
    // Only active vocal rows subscribe to the 60 fps clock; surrounding rows remain draw-static.
    val position = if (active) positionState.value else line.timeMs
    val synced = line.isWordSynced
    val size = if (synced) 34.sp else 30.sp
    val style = TextStyle(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (synced) 1f else PANEL_ALPHA_UNSYNCED),
        fontSize = size,
        lineHeight = if (synced) 41.sp else 38.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = LyricsTypography.familyFor(line.text),
        fontSynthesis = FontSynthesis.None,
        textAlign = if (line.alignment == LyricAlignment.End) TextAlign.End else TextAlign.Start,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(alpha)
            .then(if (blurRadius > 0f) Modifier.blur(blurRadius.dp) else Modifier)
            .clickable(onClick = onSeek)
            .padding(
                horizontal = if (duet) 44.dp else GLOW_ROOM_DP.dp,
                vertical = GLOW_ROOM_DP.dp,
            ),
        horizontalAlignment = if (line.alignment == LyricAlignment.End) Alignment.End else Alignment.Start,
    ) {
        if (synced) {
            SweptLyricLine(
                line = line,
                positionMs = position,
                style = style,
                active = active,
                reducedMotion = settings.reduceAnimation,
                growth = growth,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(line.text, Modifier.fillMaxWidth(), style = style, maxLines = 3, overflow = TextOverflow.Clip)
        }
        val normMain = normalizeSubLine(line.text)
        val cleanRoman = line.romanization?.takeIf { candidate ->
            candidate.isNotBlank() &&
                com.auralis.app.ui.lyrics.LyricsPresentation.containsNonLatin(line.text) &&
                normalizeSubLine(candidate) != normMain
        }
        val cleanTranslation = line.translation?.takeIf { candidate ->
            val normTrans = normalizeSubLine(candidate)
            candidate.isNotBlank() &&
                normTrans != normMain &&
                normTrans != cleanRoman?.let(::normalizeSubLine)
        }
        cleanTranslation?.let { SubLyricText(it, position, line, style, settings.reduceAnimation) }
        cleanRoman?.let { SubLyricText(it, position, line, style, settings.reduceAnimation) }
        line.background?.let { backing ->
            BackingLyric(backing, line, position, style, active, settings.reduceAnimation, growth)
        }
    }
}

/**
 * Compact lyric line for the scrubber area. The line fills in as it is sung, word by word, and the
 * strip draws on the player background directly: no pill, no glass, nothing behind the text.
 */
@Composable
fun CurrentLyricStrip(
    lines: List<LyricLine>,
    positionMs: Long,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    positionState: State<Long>? = null,
    onOpenLyrics: () -> Unit = {},
) {
    val stripHeight = with(LocalDensity.current) { STRIP_LINE_HEIGHT_SP.sp.toDp() }
    val clock: State<Long> = positionState ?: rememberUpdatedState(positionMs)
    // Only the line index is read during composition, so the strip recomposes once per line. The
    // per-frame position is read in the draw phase by [SweepingStripLine].
    val index by remember(lines, clock) {
        derivedStateOf {
            val now = clock.value
            lines.indexOfLast { it.timeMs <= now }
        }
    }
    val line = lines.getOrNull(index)?.takeUnless { it.isGap }
    if (line == null) {
        Spacer(modifier.fillMaxWidth().height(stripHeight).clickable(onClick = onOpenLyrics))
        return
    }
    AnimatedContent(
        targetState = line,
        modifier = modifier
            .fillMaxWidth()
            .height(stripHeight)
            .clickable(onClick = onOpenLyrics),
        transitionSpec = {
            if (reducedMotion) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
            } else {
                slideInVertically(tween(340)) { (it * 0.35f).toInt() } + fadeIn(tween(340)) togetherWith
                    slideOutVertically(tween(340)) { -(it * 0.35f).toInt() } + fadeOut(tween(340))
            }
        },
        label = "current lyric",
    ) { shown ->
        val nextLineMs = remember(lines, shown) { lines.getOrNull(lines.indexOf(shown) + 1)?.timeMs }
        SweepingStripLine(line = shown, nextLineMs = nextLineMs, clock = clock, reducedMotion = reducedMotion)
    }
}

/** One lyric line, dim until sung and bright behind a soft leading edge that follows the singer. */
@Composable
private fun SweepingStripLine(
    line: LyricLine,
    nextLineMs: Long?,
    clock: State<Long>,
    reducedMotion: Boolean,
) {
    val timed = remember(line, nextLineMs) { line.withEstimatedWordTiming(nextLineMs) }
    val ink = MaterialTheme.colorScheme.onSurface
    val style = remember(line.text) {
        TextStyle(
            fontFamily = LyricsTypography.familyFor(line.text),
            fontSize = STRIP_FONT_SIZE_SP.sp,
            lineHeight = STRIP_LINE_HEIGHT_SP.sp,
            fontWeight = FontWeight.SemiBold,
            fontSynthesis = FontSynthesis.None,
        )
    }
    var layout by remember(timed) { mutableStateOf<TextLayoutResult?>(null) }
    var viewportPx by remember { mutableIntStateOf(0) }
    val revealX: () -> Float = {
        val result = layout
        if (result == null) {
            0f
        } else {
            val chars = if (reducedMotion) timed.text.length.toFloat() else timed.revealedChars(clock.value)
            revealOffsetPx(result, chars, timed.text.length)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                // Lines with a known sung-until time (word-timed sources) fade out as they finish.
                alpha = if (line.hasKnownEnd) {
                    val fadeMs = ((line.endMs - line.timeMs) * 0.28f).coerceIn(160f, 700f)
                    ((line.endMs - clock.value) / fadeMs).coerceIn(0f, 1f)
                } else {
                    1f
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .clipToBounds()
                .onSizeChanged { viewportPx = it.width },
        ) {
            Box(
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        // A line wider than the strip scrolls so the lit edge stays in view.
                        val result = layout
                        val overflow = (result?.getLineRight(0) ?: 0f) - viewportPx
                        translationX = if (result == null || overflow <= 0f) {
                            0f
                        } else {
                            -(revealX() - viewportPx * STRIP_FOLLOW_FRACTION).coerceIn(0f, overflow)
                        }
                    },
            ) {
                Text(
                    text = timed.text,
                    color = ink.copy(alpha = STRIP_DIM_ALPHA),
                    style = style,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
                Text(
                    text = timed.text,
                    color = ink.copy(alpha = STRIP_LIT_ALPHA),
                    style = style,
                    softWrap = false,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { layout = it },
                    modifier = Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val x = revealX()
                            val width = size.width
                            if (x >= width) return@drawWithContent
                            if (x <= 0f) {
                                drawRect(color = Color.Transparent, blendMode = BlendMode.DstIn)
                                return@drawWithContent
                            }
                            val edge = STRIP_EDGE_DP.dp.toPx()
                            val solid = ((x - edge) / width).coerceIn(0f, 1f)
                            val faded = (x / width).coerceIn(solid, 1f)
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0f to Color.Black,
                                        solid to Color.Black,
                                        faded to Color.Transparent,
                                        1f to Color.Transparent,
                                    ),
                                    startX = 0f,
                                    endX = width,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = ink.copy(alpha = 0.5f),
            modifier = Modifier.size(14.dp),
        )
    }
}

/** Horizontal pixel offset of the sweep edge for a fractional character count. */
private fun revealOffsetPx(result: TextLayoutResult, chars: Float, length: Int): Float {
    if (length <= 0 || chars <= 0f) return 0f
    if (chars >= length) return result.getLineRight(0)
    val whole = floor(chars).toInt()
    val a = result.getCursorRect(whole).left
    val b = result.getCursorRect(whole + 1).left
    return a + (b - a) * (chars - whole)
}

/**
 * Line-synced sources (plain LRC) only stamp when a line starts. For the strip the line is split into
 * words that share the sung time in proportion to their length, so the fill moves smoothly instead of
 * the whole line lighting at once. Word-timed sources already carry real timing and are left alone.
 */
internal fun LyricLine.withEstimatedWordTiming(nextLineMs: Long?): LyricLine {
    if (words.isNotEmpty() || text.isBlank()) return this
    val tokens = Regex("\\S+").findAll(text).map { it.value }.toList()
    if (tokens.isEmpty()) return this
    val letters = tokens.sumOf { it.length }
    var sungMs = (letters * STRIP_MS_PER_CHAR).coerceIn(STRIP_MIN_SUNG_MS, STRIP_MAX_SUNG_MS)
    if (nextLineMs != null) {
        val room = ((nextLineMs - timeMs) * STRIP_SUNG_SHARE_OF_GAP).toLong().coerceAtLeast(STRIP_TINY_SUNG_MS)
        sungMs = minOf(sungMs, room)
    }
    var consumed = 0
    val timedWords = tokens.map { token ->
        val start = timeMs + sungMs * consumed / letters
        consumed += token.length
        val end = timeMs + sungMs * consumed / letters
        LyricWord(startMs = start, endMs = end, text = token)
    }
    return copy(words = timedWords)
}

@Composable
fun rememberLyricClock(trackKey: Any, playhead: LyricPlayhead, offsetMs: Int = 0): State<Long> {
    val clock = remember(trackKey) { LyricClock(playhead.positionMs + offsetMs) }
    val displayed = remember(trackKey) { mutableLongStateOf(playhead.positionMs + offsetMs) }
    val latestPlayhead by rememberUpdatedState(playhead)
    val latestOffset by rememberUpdatedState(offsetMs)
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            foreground = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(clock, trackKey, foreground) {
        if (!foreground) {
            clock.restart()
            return@LaunchedEffect
        }
        snapshotFlow {
            val source = latestPlayhead
            LyricClockSample(
                positionMs = source.positionMs + latestOffset,
                sampledAtNanos = source.sampledAtNanos,
                discontinuity = (source.seeks shl 32) or (latestOffset.toLong() and 0xFFFF_FFFFL),
                isPlaying = source.isPlaying,
            )
        }.distinctUntilChanged().collect { sample ->
            if (!sample.isPlaying) {
                displayed.longValue = clock.hold(sample, System.nanoTime(), preserveDisplay = true)
            }
        }
    }

    LaunchedEffect(clock, trackKey, foreground, playhead.isPlaying) {
        if (!foreground || !playhead.isPlaying) {
            if (!playhead.isPlaying) clock.restart()
            return@LaunchedEffect
        }
        while (true) {
            withFrameNanos { frameNanos ->
                val source = latestPlayhead
                val sample = LyricClockSample(
                    positionMs = source.positionMs + latestOffset,
                    sampledAtNanos = source.sampledAtNanos,
                    discontinuity = (source.seeks shl 32) or (latestOffset.toLong() and 0xFFFF_FFFFL),
                    isPlaying = source.isPlaying,
                )
                val systemNow = System.nanoTime()
                val lyricNow = if (abs(frameNanos - systemNow) <= SAME_CLOCK_NANOS) frameNanos else systemNow
                displayed.longValue = clock.frame(lyricNow, sample)
            }
        }
    }
    return displayed
}

@Composable
private fun SweptLyricLine(
    line: LyricLine,
    positionMs: Long,
    style: TextStyle,
    active: Boolean,
    reducedMotion: Boolean,
    growth: CharGrowth,
    modifier: Modifier = Modifier,
) {
    val animatedText = remember(line, positionMs, style.fontSize, growth) {
        buildLyricText(line, positionMs, style.fontSize, growth, glowOnly = false)
    }
    val glowText = remember(line, positionMs, style.fontSize, growth) {
        buildLyricText(line, positionMs, style.fontSize, growth, glowOnly = true)
    }
    val reveal = if (reducedMotion) line.text.length.toFloat() else line.revealedChars(positionMs)
    Box(modifier = modifier) {
        Text(
            text = animatedText,
            modifier = Modifier.fillMaxWidth(),
            style = style.copy(color = style.color.copy(alpha = PANEL_ALPHA_UNSYNCED)),
            maxLines = 4,
            overflow = TextOverflow.Clip,
        )
        if (!reducedMotion && line.isGrowing(positionMs)) {
            Text(
                text = glowText,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(GLOW_ALPHA)
                    .blur(ACTIVE_GLOW_BLUR_DP.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                style = style.copy(color = Color.Transparent),
                maxLines = 4,
                overflow = TextOverflow.Clip,
            )
        }
        var layout by remember(line, animatedText) { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            text = animatedText,
            modifier = Modifier.fillMaxWidth().drawWithContent {
                val result = layout
                if (result == null || reveal <= 0f) return@drawWithContent
                if (reveal >= line.text.length) {
                    drawContent()
                    return@drawWithContent
                }
                val lastVisibleOffset = floor(reveal).toInt().coerceIn(0, line.text.length)
                val currentLine = if (lastVisibleOffset >= line.text.length) result.lineCount - 1
                else result.getLineForOffset(lastVisibleOffset)
                for (row in 0 until result.lineCount) {
                    val rowStart = result.getLineStart(row)
                    val rowEnd = result.getLineEnd(row, visibleEnd = true)
                    val top = result.getLineTop(row)
                    val bottom = result.getLineBottom(row)
                    if (row < currentLine || reveal >= rowEnd) {
                        clipRect(left = 0f, top = top, right = size.width, bottom = bottom) { this@drawWithContent.drawContent() }
                        continue
                    }
                    if (row > currentLine || reveal <= rowStart) continue
                    val localOffset = lastVisibleOffset.coerceIn(rowStart, rowEnd)
                    val a = result.getCursorRect(localOffset).left
                    val b = result.getCursorRect((localOffset + 1).coerceAtMost(rowEnd)).left
                    val within = reveal - lastVisibleOffset
                    val x = a + (b - a) * within
                    val rtl = result.getParagraphDirection(rowStart) == ResolvedTextDirection.Rtl
                    val feather = if (active && !reducedMotion) WIPE_FEATHER_DP.dp.toPx() else 0f
                    val lineLeft = result.getLineLeft(row)
                    val lineRight = result.getLineRight(row)
                    val cut = x.coerceIn(lineLeft, lineRight)
                    if (rtl) {
                        clipRect(left = cut, top = top, right = lineRight, bottom = bottom) { this@drawWithContent.drawContent() }
                    } else {
                        clipRect(left = lineLeft, top = top, right = cut, bottom = bottom) { this@drawWithContent.drawContent() }
                    }
                    if (feather > 0f) {
                        val from = if (rtl) (cut - feather).coerceAtLeast(lineLeft) else cut
                        val to = if (rtl) cut else (cut + feather).coerceAtMost(lineRight)
                        if (to > from) {
                            val layer = Rect(from, top, to, bottom)
                            drawContext.canvas.saveLayer(layer, Paint())
                            clipRect(left = from, top = top, right = to, bottom = bottom) { this@drawWithContent.drawContent() }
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
            },
            style = style,
            maxLines = 4,
            overflow = TextOverflow.Clip,
            onTextLayout = { layout = it },
        )
    }
}

private fun buildLyricText(
    line: LyricLine,
    positionMs: Long,
    fontSize: androidx.compose.ui.unit.TextUnit,
    growth: CharGrowth,
    glowOnly: Boolean,
): AnnotatedString = buildAnnotatedString {
    append(line.text)
    line.words.forEachIndexed { wordIndex, word ->
        val range = line.wordSpans.getOrNull(wordIndex) ?: return@forEachIndexed
        if (range.isEmpty()) return@forEachIndexed
        val held = line.growingAt(wordIndex)?.takeIf { positionMs in it.startMs..it.restsAtMs }
        val lift = line.wordLift(wordIndex, positionMs)
        for (charOffset in range) {
            var scale = 1f
            var rise = lift
            var bloom = 0f
            if (held != null) {
                held.sampleInto(charOffset - range.first, positionMs, growth)
                scale = growth.scale
                rise = growth.rise * line.wordFall(wordIndex, positionMs)
                bloom = growth.bloom
            }
            val baseline = (rise * WORD_RISE_DP / fontSize.value).coerceIn(-1f, 1f)
            val style = if (glowOnly) {
                SpanStyle(color = Color.White.copy(alpha = bloom), fontSize = fontSize * scale, baselineShift = BaselineShift(baseline))
            } else {
                SpanStyle(fontSize = fontSize * scale, baselineShift = BaselineShift(baseline))
            }
            addStyle(style, charOffset, charOffset + 1)
        }
    }
}

@Composable
private fun BackingLyric(
    line: LyricLine,
    lead: LyricLine,
    positionMs: Long,
    style: TextStyle,
    active: Boolean,
    reducedMotion: Boolean,
    growth: CharGrowth,
) {
    val start = line.words.firstOrNull()?.startMs?.minus(250L) ?: lead.timeMs
    val end = if (line.words.isEmpty()) lead.endMs else line.endMs
    val visible = positionMs in start..end
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(animationSpec = tween(if (reducedMotion) 0 else 400)) + fadeIn(tween(if (reducedMotion) 0 else 400)),
        exit = shrinkVertically(animationSpec = tween(if (reducedMotion) 0 else 450)) + fadeOut(tween(if (reducedMotion) 0 else 450)),
    ) {
        val alpha by animateFloatAsState(if (visible) 0.72f else 0f, tween(if (reducedMotion) 0 else 400), label = "backing alpha")
        val size = 23.sp
        val backingStyle = style.copy(fontSize = size, lineHeight = 29.sp, color = style.color.copy(alpha = alpha), fontWeight = FontWeight.Bold)
        if (line.isWordSynced) {
            SweptLyricLine(
                line,
                if (line.words.isEmpty()) positionMs else positionMs,
                backingStyle,
                active,
                reducedMotion,
                growth,
                Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                line.text,
                Modifier.fillMaxWidth().graphicsLayer {
                    val progress = ((positionMs - start).toFloat() / 400f).coerceIn(0f, 1f)
                    this.alpha = 0.72f * progress
                    translationY = (1f - progress) * 6.dp.toPx()
                    scaleX = 0.94f + 0.06f * progress
                    scaleY = 0.94f + 0.06f * progress
                },
                style = backingStyle,
                maxLines = 2,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun SubLyricText(text: String, positionMs: Long, line: LyricLine, style: TextStyle, reducedMotion: Boolean) {
    val visible = positionMs >= line.timeMs && (!line.hasKnownEnd || positionMs <= line.endMs)
    val motion = remember(text) { Animatable(1f) }
    var textLayout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    LaunchedEffect(text) {
        if (reducedMotion) {
            motion.snapTo(1f)
        } else {
            motion.snapTo(0f)
            motion.animateTo(1f, tween(TRANSLATION_MOTION_MS, easing = LinearEasing))
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) androidx.compose.animation.EnterTransition.None else
            expandVertically(animationSpec = tween(460)) + fadeIn(tween(460)),
        exit = if (reducedMotion) androidx.compose.animation.ExitTransition.None else
            shrinkVertically(animationSpec = tween(260)) + fadeOut(tween(260)),
    ) {
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).drawWithCache {
                val layout = textLayout
                val particles = if (layout == null) emptyList() else {
                    val candidates = text.indices.filter { text[it].isLetterOrDigit() }
                    if (candidates.isEmpty()) emptyList() else {
                        val random = Random(text.hashCode())
                        List(PARTICLES_PER_VOICE) { index ->
                            val char = candidates[random.nextInt(candidates.size)]
                            val box = layout.getBoundingBox(char)
                            LyricParticle(
                                x = box.center.x,
                                y = box.center.y,
                                drift = random.nextFloat(),
                                delay = 0.16f * index / text.length.coerceAtLeast(1),
                            )
                        }
                    }
                }
                onDrawWithContent {
                    drawContent()
                    val phase = motion.value
                    particles.forEach { particle ->
                        val t = ((phase - particle.delay) / 0.84f).coerceIn(0f, 1f)
                        val envelope = sin(PI * t).toFloat()
                        val ease = 1f - (1f - t) * (1f - t)
                        val dxDp = (particle.drift - 0.5f) * 12f
                        val dyDp = -(5f + particle.drift * 11f)
                        val radius = (0.65f + particle.drift * 0.65f).dp.toPx()
                        val center = Offset(
                            particle.x + dxDp.dp.toPx() * ease,
                            particle.y + dyDp.dp.toPx() * ease,
                        )
                        drawCircle(Color.White.copy(alpha = envelope * 0.07f), radius * 2.7f, center)
                        drawCircle(Color.White.copy(alpha = envelope * 0.58f), radius, center)
                    }
                }
            },
            style = style.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold),
            color = style.color.copy(alpha = 0.85f),
            maxLines = 2,
            overflow = TextOverflow.Clip,
            onTextLayout = { textLayout = it },
        )
    }
}

private data class LyricParticle(val x: Float, val y: Float, val drift: Float, val delay: Float)

@Composable
private fun GapIndicator(startMs: Long, endMs: Long?, positionState: State<Long>, active: Boolean, modifier: Modifier) {
    val positionMs = if (active) positionState.value else startMs
    val running = endMs?.takeIf { it > startMs }?.let { (positionMs - startMs).toFloat() / (it - startMs) }
        ?.coerceIn(0f, 1f) ?: -1f
    val dots = if (running < 0f) 0 else (running * 3f).toInt().coerceIn(0, 3)
    Row(
        modifier = modifier.height(40.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            val active = index < dots
            val alpha by animateFloatAsState(if (active) 1f else 0.25f, tween(if (active) 400 else 350), label = "instrumental dot")
            Spacer(
                Modifier
                    .size(13.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), CircleShape)
                    .then(if (active) Modifier else Modifier.graphicsLayer(scaleX = 0.76f, scaleY = 0.76f)),
            )
            if (index < 2) Spacer(Modifier.width(5.dp))
        }
    }
}
