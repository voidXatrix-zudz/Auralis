package com.auralis.app.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.app.domain.model.Lyrics
import com.auralis.app.domain.model.LyricsSettings
import com.auralis.app.ui.glass.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

// Critically damped spring: glides to the active line without overshoot or bounce.
private val ClassicScrollSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = 150f,
)

/**
 * Ported Node Player Classic Full-Screen synchronized lyrics list.
 * Supports O(log N) binary search active line lookup, word-by-word karaoke sweep,
 * 3-dot rhythmic instrumental gap indicator, tap-to-seek, auto-scroll with manual
 * scroll pause + "Jump to current" button, and 14 custom fonts via [LocalLyricsFontResolver].
 */
@Composable
fun ClassicLyricsView(
    lyrics: Lyrics?,
    loading: Boolean,
    playing: Boolean,
    positionMs: Long,
    lyricsOffsetMs: Int,
    autoScroll: Boolean,
    lyricSizeSp: Int,
    lyricsSettings: LyricsSettings,
    accent: Color,
    onSeek: (Long) -> Unit,
    onTryAnotherSource: () -> Unit,
    onRetry: () -> Unit,
    onPaste: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    onUserScroll: () -> Unit = {},
    onUserScrollUp: () -> Unit = {},
    onBackgroundTap: () -> Unit = {},
) {
    val fontResolver = LocalLyricsFontResolver.current
    val activeFontFamily = remember(lyricsSettings.fontChoice, fontResolver) {
        fontResolver(lyricsSettings.fontChoice)
    }
    val displayMode = remember(lyricsSettings.lyricsDisplayMode, lyricsSettings.romanizeForeignLyrics) {
        LyricsPresentation.effectiveMode(lyricsSettings)
    }

    CompositionLocalProvider(LocalLyricsFontFamily provides activeFontFamily) {
        val synced = lyrics?.synced
        val plainLyrics = lyrics?.plain
        when {
            loading && synced.isNullOrEmpty() && lyrics?.plain.isNullOrBlank() -> {
                Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Looking for lyrics…", color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
                    }
                }
            }
            !synced.isNullOrEmpty() -> {
                val presented = remember(synced, displayMode) {
                    LyricsPresentation.present(synced, displayMode)
                }
                val firstLine = presented.firstOrNull()?.line
                val hasIntroGap = firstLine != null && isInstrumentalGap(firstLine.timeMs)
                val listState = rememberLazyListState()
                val coroutineScope = rememberCoroutineScope()
                val livePositionState = rememberLyricsPosition(
                    positionMs = positionMs,
                    playing = playing,
                    offsetMs = lyricsOffsetMs,
                )
                val livePosition by livePositionState
                val activeIndex by remember(synced) {
                    derivedStateOf { findActiveLyricIndex(synced, livePositionState.value).coerceAtLeast(0) }
                }
                val reduceMotion = rememberReduceMotion()
                val density = LocalDensity.current
                val scrollAnchorPx = with(density) { 24.dp.toPx() }
                val scrollAnim = remember { Animatable(0f) }
                // Carried across retargets so a line change that arrives mid-glide keeps its momentum.
                val carriedVelocity = remember { floatArrayOf(0f) }
                // One-time initial placement: open directly on the current line without a long scroll.
                val hasPositioned = remember(synced, displayMode) { booleanArrayOf(false) }

                var userScrolledManually by remember { mutableStateOf(false) }
                // Programmatic auto-scroll also reports isScrollInProgress; ignore those emissions so the
                // follow animation is never mistaken for a manual drag and cancelled by its own listener.
                // Depth handles overlapping requests (line change mid-animation or "Jump to current").
                val programmaticScrollDepth = remember { intArrayOf(0) }

                val dragged by listState.interactionSource.collectIsDraggedAsState()
                LaunchedEffect(dragged) {
                    if (dragged) {
                        userScrolledManually = true
                        carriedVelocity[0] = 0f
                        scrollAnim.stop()
                    }
                }

                LaunchedEffect(listState) {
                    var prevIdx = listState.firstVisibleItemIndex
                    var prevOffset = listState.firstVisibleItemScrollOffset
                    snapshotFlow {
                        Triple(
                            listState.isScrollInProgress,
                            listState.firstVisibleItemIndex,
                            listState.firstVisibleItemScrollOffset,
                        )
                    }.collect { (inProgress, idx, offset) ->
                        if (inProgress && programmaticScrollDepth[0] == 0) {
                            userScrolledManually = true
                            val scrollingDown = idx > prevIdx || (idx == prevIdx && offset > prevOffset + 4)
                            val scrollingUp = idx < prevIdx || (idx == prevIdx && offset < prevOffset - 4)
                            if (scrollingDown) {
                                onUserScroll()
                            } else if (scrollingUp) {
                                onUserScrollUp()
                            }
                        }
                        prevIdx = idx
                        prevOffset = offset
                    }
                }

                LaunchedEffect(userScrolledManually) {
                    if (userScrolledManually) {
                        delay(5_000L)
                        userScrolledManually = false
                    }
                }

                fun currentTargetIndex(): Int {
                    val firstLineStartMs = firstLine?.timeMs ?: Long.MAX_VALUE
                    val introGapVisible = hasIntroGap && livePositionState.value < firstLineStartMs
                    // With a visible intro gap row, item 0 is that gap; otherwise keep the active line
                    // one row below the top so the previous line stays visible above it.
                    return if (introGapVisible) 0 else (activeIndex - 1).coerceAtLeast(0)
                }

                val scrollToTarget: suspend (Int, Boolean) -> Unit = scrollToTarget@{ targetIndex, instant ->
                    // Wait for the first real layout before measuring the target row.
                    snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                    programmaticScrollDepth[0]++
                    try {
                        when {
                            instant -> {
                                scrollAnim.stop()
                                carriedVelocity[0] = 0f
                                if (info == null) {
                                    listState.scrollToItem(targetIndex, -scrollAnchorPx.toInt())
                                } else {
                                    val delta = info.offset - scrollAnchorPx
                                    if (delta != 0f) listState.dispatchRawDelta(delta)
                                }
                                scrollAnim.snapTo(0f)
                            }
                            info == null -> {
                                scrollAnim.stop()
                                carriedVelocity[0] = 0f
                                if (reduceMotion) {
                                    listState.scrollToItem(targetIndex, -scrollAnchorPx.toInt())
                                } else {
                                    listState.animateScrollToItem(targetIndex, -scrollAnchorPx.toInt())
                                }
                                scrollAnim.snapTo(0f)
                            }
                            else -> {
                                val delta = info.offset - scrollAnchorPx
                                if (reduceMotion) {
                                    if (delta != 0f) listState.dispatchRawDelta(delta)
                                    carriedVelocity[0] = 0f
                                    scrollAnim.snapTo(0f)
                                } else if (abs(delta) > 0.5f) {
                                    // Persistent Animatable + critically damped spring keeps velocity across
                                    // retargets and settles without overshoot, so line changes glide cleanly.
                                    val target = scrollAnim.value + delta
                                    var last = scrollAnim.value
                                    scrollAnim.animateTo(
                                        targetValue = target,
                                        animationSpec = ClassicScrollSpring,
                                        initialVelocity = carriedVelocity[0],
                                    ) {
                                        carriedVelocity[0] = this.velocity
                                        val step = value - last
                                        last = value
                                        if (step != 0f) listState.dispatchRawDelta(step)
                                    }
                                    carriedVelocity[0] = 0f
                                    scrollAnim.snapTo(0f)
                                } else {
                                    carriedVelocity[0] = 0f
                                    scrollAnim.snapTo(0f)
                                }
                            }
                        }
                    } finally {
                        programmaticScrollDepth[0]--
                    }
                }

                LaunchedEffect(activeIndex, autoScroll, userScrolledManually, hasIntroGap, presented, reduceMotion) {
                    if (!autoScroll || userScrolledManually || activeIndex !in synced.indices) return@LaunchedEffect
                    val firstAnchor = !hasPositioned[0]
                    scrollToTarget(currentTargetIndex(), firstAnchor)
                    hasPositioned[0] = true
                }

                val baseColor = Color(lyricsSettings.baseColor.colorArgb)
                val inactiveColor = baseColor.copy(alpha = lyricsSettings.inactiveOpacity)
                val glowColor = Color(lyricsSettings.palette.glowColorArgb)
                val effectiveFontSize = (lyricSizeSp * lyricsSettings.commonZoom * lyricsSettings.fontSizeScale)
                    .coerceIn(14f, 64f).sp

                val bgInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .clickable(interactionSource = bgInteraction, indication = null) { onBackgroundTap() },
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(top = 24.dp, bottom = 140.dp, start = 24.dp, end = 24.dp),
                            verticalArrangement = Arrangement.spacedBy((16f * lyricsSettings.verticalSpacing).dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            val firstLine = presented.firstOrNull()?.line
                            if (firstLine != null && isInstrumentalGap(firstLine.timeMs) && livePosition < firstLine.timeMs) {
                                item(key = "intro_gap") {
                                    val introProgress = (livePosition.toFloat() / firstLine.timeMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                                    InstrumentalGapIndicator(color = accent, progress = introProgress)
                                }
                            }
                            itemsIndexed(
                                items = presented,
                                key = { index, item -> "${item.line.timeMs}_$index" },
                            ) { index, item ->
                                val line = item.line
                                WordByWordKaraokeText(
                                    line = line,
                                    index = index,
                                    activeIndex = activeIndex,
                                    currentPositionMs = livePosition,
                                    positionProvider = { livePosition },
                                    onSeek = { ts -> onSeek((ts - lyricsOffsetMs).coerceAtLeast(0L)) },
                                    activeColor = baseColor,
                                    inactiveColor = inactiveColor,
                                    accentSweepColor = Color(lyricsSettings.palette.litColorArgb),
                                    fontSize = effectiveFontSize,
                                    glowIntensity = lyricsSettings.glowIntensity,
                                    glowColor = glowColor,
                                    isBold = lyricsSettings.isBold,
                                    bounceFactor = lyricsSettings.bounce,
                                    secondaryText = item.secondaryText,
                                )

                                val nextLine = presented.getOrNull(index + 1)?.line
                                val lineEnd = line.words.lastOrNull()?.endMs ?: line.endMs ?: nextLine?.timeMs
                                val gapDuration = if (nextLine != null && lineEnd != null) {
                                    nextLine.timeMs - lineEnd
                                } else {
                                    0L
                                }
                                if (nextLine != null && lineEnd != null && isInstrumentalGap(gapDuration) && livePosition in lineEnd..nextLine.timeMs) {
                                    val gapProgress = ((livePosition - lineEnd).toFloat() / gapDuration.coerceAtLeast(1L)).coerceIn(0f, 1f)
                                    InstrumentalGapIndicator(color = accent, progress = gapProgress)
                                }
                            }
                        }
                    }

                    if (userScrolledManually && activeIndex in synced.indices) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 20.dp, bottom = 16.dp)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable {
                                    userScrolledManually = false
                                    if (!autoScroll) {
                                        coroutineScope.launch {
                                            scrollToTarget(currentTargetIndex(), false)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Jump to current",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            !plainLyrics.isNullOrBlank() -> {
                val baseColor = Color(lyricsSettings.baseColor.colorArgb)
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                ) {
                    Text(
                        text = LyricsPresentation.presentPlain(plainLyrics, displayMode),
                        fontFamily = activeFontFamily,
                        fontSize = (lyricSizeSp * lyricsSettings.fontSizeScale * 0.78f).coerceIn(14f, 44f).sp,
                        fontWeight = if (lyricsSettings.isBold) FontWeight.Bold else FontWeight.Medium,
                        lineHeight = (lyricSizeSp * lyricsSettings.fontSizeScale * 1.15f).coerceIn(20f, 56f).sp,
                        color = baseColor.copy(alpha = 0.90f),
                    )
                }
            }
            else -> {
                Column(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No lyrics found",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Try another lyrics source, import an .lrc file, or paste lyrics manually.",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onTryAnotherSource) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Try another")
                        }
                        OutlinedButton(onClick = onImport) {
                            Icon(Icons.Rounded.FileOpen, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Import")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onPaste) {
                            Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text("Paste lyrics")
                        }
                        TextButton(onClick = onRetry) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}
