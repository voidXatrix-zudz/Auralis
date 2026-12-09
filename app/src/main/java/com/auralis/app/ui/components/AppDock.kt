package com.auralis.app.ui.components

import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as dpLerp
import androidx.compose.ui.unit.sp
import com.auralis.app.BuildConfig
import com.auralis.app.domain.model.Track
import com.auralis.app.ui.metadata.displayTitle
import com.auralis.app.ui.glass.DockGlassStyle
import com.auralis.app.ui.glass.LocalDockGlassStyle
import com.auralis.app.ui.glass.LocalDockTransparencyScale
import com.auralis.app.ui.glass.dockGlassMaterial
import com.auralis.app.ui.glass.glassBubble
import com.auralis.app.ui.glass.rememberReduceMotion
import com.auralis.app.ui.motion.PlayerSheetState
import com.auralis.app.ui.motion.playerDockMiniArt
import com.auralis.app.ui.nav.Tab
import com.auralis.app.ui.theme.AuralisMotion
import com.auralis.app.ui.theme.GlassTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The ONE dock, shared by BOTH themes. Look is injected through [DockStyle] and the glass
 * sliders; layout, icons, morph behaviour and every animation are shared so the themes
 * cannot drift apart.
 */
enum class DockStyle { SOLID, GLASS }

/** Public dock geometry, also used by the root screen to reserve the scrolling list's bottom space. */
object DockMetrics {
    val SideMargin: Dp = 12.dp
    val BottomMargin: Dp = 12.dp
    /** Glass-only floating geometry: 16dp gutters and a 12dp bottom margin like the reference dock. */
    val GlassSideMargin: Dp = DockDimens.SideMargin
    val GlassBottomMargin: Dp = DockDimens.BottomMargin
    val ExpandedHeight: Dp = 114.dp      // 48dp mini pill + 8dp gap + 58dp nav pill (Normal)
    val ExpandedNavOnlyHeight: Dp = 58.dp // no track: the nav pill alone
    val CollapsedHeight: Dp = 56.dp
    /** Glass-only geometry: 60dp mini pill + 10dp gap + 74dp nav pill/circles. */
    val GlassExpandedHeight: Dp = DockDimens.MiniHeight + DockDimens.ItemGap + DockDimens.NavHeight
    val GlassExpandedNavOnlyHeight: Dp = DockDimens.NavHeight
    val GlassCollapsedHeight: Dp = DockDimens.NavHeight

    /** Visible dock height for the current morph progress. */
    fun height(hasTrack: Boolean, progress: Float): Dp =
        dpLerp(if (hasTrack) ExpandedHeight else ExpandedNavOnlyHeight, CollapsedHeight, progress.coerceIn(0f, 1f))

    fun glassHeight(hasTrack: Boolean, progress: Float): Dp =
        dpLerp(
            if (hasTrack) GlassExpandedHeight else GlassExpandedNavOnlyHeight,
            GlassCollapsedHeight,
            progress.coerceIn(0f, 1f),
        )
}

/**
 * Every Glass dock dimension in one place so the reference sizes are easy to tweak. The Normal
 * dock keeps its own constants above and never reads this object.
 */
object DockDimens {
    // Bottom row scaled down ~13.5% (74 -> 64) so the glass dock reads lighter; mini pill,
    // gaps, icons, labels, widths and animations are unchanged.
    val NavHeight = 64.dp
    val CircleSize = 64.dp
    val MiniHeight = 60.dp
    /** Sliding selected-tab lens: nav height minus an inset on all sides. */
    val LensHeight = 50.dp
    val LensInset = 7.dp
    /** Gap between the nav pill, the circles and (vertically) the mini pill. */
    val ItemGap = 10.dp
    val SideMargin = 16.dp
    val BottomMargin = 12.dp
    /** Glass rim: 1.5dp light-to-transparent gradient border on every pill. */
    val RimWidth = 1.5.dp
    val NavIconSize = 28.dp
    val NavLabelSize = 12.sp
    val MiniArtSize = 48.dp
    /** Decode request for the mini art: small on purpose, it is only ever a 48dp tile. */
    const val MiniArtRequestPx = 96
    val MiniPadding = 8.dp
    val MiniTitleSize = 16.sp
    val MiniArtistSize = 14.sp
    val MiniButtonSize = 28.dp
    val MiniButtonIconSize = 16.dp
}

/**
 * Extra bottom space glass screens must reserve inside their scrolling lists so the last item can
 * scroll clear of the floating dock. The dock overlays the content edge-to-edge, so this padding
 * lives in the list's contentPadding (not on the list container).
 */
val LocalDockBottomInset = compositionLocalOf { 0.dp }

// Shared dock spring: dampingRatio ~0.83, medium-low stiffness for the ~300-350ms morph.
private val DockSpring = spring<Float>(dampingRatio = 0.83f, stiffness = 300f)

private val MiniHeightExpanded = 48.dp
private val MiniHeightCollapsed = 56.dp
private val NavHeight = 58.dp
private val RowHeight = 56.dp
private val CircleSize = 56.dp
// Glass dock: dimensions live in [DockDimens]; the Normal dock above keeps its original values.
private val GlassMiniHeight = DockDimens.MiniHeight
private val GlassNavHeight = DockDimens.NavHeight
private val GlassCircleSize = DockDimens.CircleSize
private val GlassGap = DockDimens.ItemGap
// Normal (solid) dock gap; glass uses DockDimens.ItemGap.
private val EdgeGap = 8.dp

private fun lerpF(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction

/**
 * Scroll-driven dock morph. Attach the state itself to an ancestor of every scrolling screen
 * via Modifier.nestedScroll. ONE continuous progress value [progress] (0f expanded -> 1f
 * collapsed) is driven by a single spring Animatable; the dock never state-swaps or jumps.
 * Triggers: collapse after ~12dp of downward scroll; expand on the first ~10dp of upward
 * scroll (hysteresis prevents flicker).
 *
 * @param animationScope MUST be a composition-bound scope (rememberCoroutineScope) so
 * `animateTo` runs on the composition's MonotonicFrameClock.
 */
class DockScrollState(density: Density, animationScope: CoroutineScope, private val reduceMotion: Boolean = false) : NestedScrollConnection, Density by density {

    private val animationScope: CoroutineScope = animationScope
    private val morph = Animatable(0f)

    /** 0f = fully expanded, 1f = fully collapsed. Spring-animated; safe to read in composition. */
    val progress: Float get() = morph.value

    /** Kept part of the public API; callers may disable scrolling triggers. */
    var canCollapse: Boolean = true

    val collapsed: Boolean get() = morph.targetValue >= 0.5f

    /** Force expansion (for example when a pushed screen replaces the tab content). */
    fun expand() {
        if (morph.targetValue != 0f) animateTo(0f)
    }

    private fun setTarget(target: Float) {
        if (morph.targetValue != target) animateTo(target)
    }

    private fun animateTo(target: Float) {
        animationScope.launch {
            // Respect the system "reduce animations" setting: snap instead of springing.
            if (reduceMotion) morph.snapTo(target) else morph.animateTo(target, DockSpring)
        }
    }

    private var downAccumulator = 0f
    private var upAccumulator = 0f

    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
        // Compose reports negative y while the user scrolls the content down (finger moves up).
        val dy = consumed.y
        if (dy < 0f) {
            upAccumulator = 0f
            if (canCollapse && morph.targetValue < 0.5f) {
                downAccumulator += -dy
                if (downAccumulator >= 12.dp.toPx()) {
                    downAccumulator = 0f
                    setTarget(1f)
                }
            } else {
                downAccumulator = 0f
            }
        } else if (dy > 0f) {
            downAccumulator = 0f
            if (morph.targetValue > 0.5f) {
                upAccumulator += dy
                if (upAccumulator >= 10.dp.toPx()) {
                    upAccumulator = 0f
                    setTarget(0f)
                }
            } else {
                upAccumulator = 0f
            }
        }
        return androidx.compose.ui.geometry.Offset.Zero
    }
}

@Composable
fun rememberDockScrollState(): DockScrollState {
    val density = LocalDensity.current
    // Composition-bound scope: the morph spring needs the composition's MonotonicFrameClock.
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    return remember(density, reduceMotion) { DockScrollState(density, scope, reduceMotion) }
}

private data class DockNavItem(val tab: Tab, val label: String, val icon: ImageVector)

/**
 * Both themes show the same three-tab pill, in this order. Search keeps its own circle beside the
 * pill and Settings has its own entry points (Home/Library avatar), so neither lives in here.
 */
private val DockNavItems = listOf(
    DockNavItem(Tab.HOME, "Home", Icons.Rounded.Home),
    DockNavItem(Tab.EXPLORE, "Explore", Icons.Rounded.Explore),
    DockNavItem(Tab.LIBRARY, "Library", Icons.Rounded.LibraryMusic),
)

/**
 * Floating dock with two continuous states:
 *  - p = 0: mini-player pill above the three-slot navigation pill, with the Search circle alongside.
 *  - p = 1: one row with a Home circle, the mini pill and a Search circle.
 *
 * Geometry lives in ONE custom [Layout] with exactly four children: navPill, homeCircle,
 * searchCircle and miniPill. Every position/size is derived from p and from the real width
 * supplied by the parent constraints, so the dock works from 360dp phones to tablets and in
 * landscape. No child swaps in or out; all four are always present and the invisible layer is
 * disabled for clicks.
 *
 * @param progress lambda returning the 0f..1f morph value, already spring-animated by
 *   [DockScrollState]; read inside the dock so only the dock recomposes per frame.
 * @param glass resolved tint/blur/performance style from [LocalDockGlassStyle]; ignored on SOLID.
 */
@Composable
fun AppDock(
    style: DockStyle,
    progress: () -> Float,
    hasTrack: Boolean,
    selected: Tab?,
    track: Track?,
    playing: Boolean,
    onSelectTab: (Tab) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit = {},
    /** Draws a small accent dot on the Settings slot while a release update is available. */
    showSettingsBadge: Boolean = false,
    artworkUri: Any? = null,
    onMiniArtBounds: (Rect) -> Unit = {},
    /** The player sheet: the mini cover docks the player's artwork, and the pill can be pulled up. */
    sheet: PlayerSheetState? = null,
) {
    val glass = LocalDockGlassStyle.current
    if (style == DockStyle.GLASS) {
        GlassDock(
            progress = progress,
            hasTrack = hasTrack,
            selected = selected,
            track = track,
            playing = playing,
            onSelectTab = onSelectTab,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onOpenNowPlaying = onOpenNowPlaying,
            modifier = modifier,
            onExpand = onExpand,
            glass = glass,
            artworkUri = artworkUri,
            onMiniArtBounds = onMiniArtBounds,
            sheet = sheet,
        )
        return
    }
    // Reading the spring here keeps the per-frame morph work inside the dock instead of
    // recomposing the whole app shell.
    val p = progress().coerceIn(0f, 1f)
    // Debug-only proof of exactly what the dock received (tint, effective blur, caps).
    LaunchedEffect(glass) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "AuralisDock",
                "fill=${glass.fillAlpha} opacity=${glass.opacity} blur=${glass.blurDp}dp enabled=${glass.blurEnabled} " +
                    "refraction=${glass.refractionEnabled} downsample=${glass.downsample} " +
                    "reason=${glass.limitedReason}",
            )
        }
    }

    // Phase values are pure functions of p, so expanding is the exact mirror of collapsing.
    val navProgress = (p / 0.5f).coerceIn(0f, 1f)
    val navAlpha = 1f - navProgress
    val navScale = 1f - 0.1f * navProgress
    val labelAlpha = (1f - p / 0.35f).coerceIn(0f, 1f)
    val circleIn = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
    val circleScale = 0.6f + 0.4f * circleIn
    val nextAlpha = (1f - p * 2f).coerceIn(0f, 1f)

    val dockHeight = DockMetrics.height(hasTrack, p)
    val showsMini = hasTrack && track != null
    // Glass floats with wider gutters; the Normal dock keeps its original 12dp geometry.
    val sideMargin = if (style == DockStyle.GLASS) DockMetrics.GlassSideMargin else DockMetrics.SideMargin

    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .padding(horizontal = sideMargin),
        content = {
            // Order matters for z-order: the mini pill is drawn last so it travels over the
            // nav pill during the morph. Exactly four children.
            DockNavPill(
                style = style,
                glass = glass,
                selected = selected,
                labelAlpha = labelAlpha,
                clickable = p < 0.5f,
                onSelectTab = onSelectTab,
                showSettingsBadge = showSettingsBadge,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = navAlpha
                        scaleX = navScale
                        scaleY = navScale
                    },
            )
            DockEdgeCircle(
                style = style,
                glass = glass,
                icon = Icons.Rounded.Home,
                description = "Home",
                tint = if (style == DockStyle.GLASS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                alpha = circleIn,
                scale = circleScale,
                // Inclusive so there is never a frame where both the nav pill and the circles
                // are non-interactive while the dock is settling.
                enabled = p >= 0.5f,
                onClick = { onSelectTab(Tab.HOME); onExpand() },
            )
            DockEdgeCircle(
                style = style,
                glass = glass,
                icon = Icons.Rounded.Search,
                description = "Search",
                tint = if (style == DockStyle.GLASS) GlassTokens.Cream else MaterialTheme.colorScheme.onSurfaceVariant,
                // The Search circle is permanent: it sits beside the pill in both dock states.
                alpha = 1f,
                scale = 1f,
                enabled = true,
                onClick = { onSelectTab(Tab.SEARCH); onExpand() },
            )
            DockMiniPill(
                style = style,
                glass = glass,
                track = track,
                playing = playing,
                onTogglePlay = onTogglePlay,
                onNext = onNext,
                onOpen = onOpenNowPlaying,
                nextAlpha = nextAlpha,
                nextProgress = (p * 2f).coerceIn(0f, 1f),
                artworkUri = artworkUri,
                onArtBounds = onMiniArtBounds,
                sheet = sheet,
            )
        },
    ) { measurables, constraints ->
        val fullWidth = constraints.maxWidth
        val height = constraints.maxHeight.takeIf { it != Constraints.Infinity }
            ?: DockMetrics.ExpandedHeight.roundToPx()
        val circlePx = CircleSize.roundToPx()
        val gapPx = EdgeGap.roundToPx()

        // Collapsed row: [Home circle] gap [mini pill] gap [Search circle].
        val miniCollapsedWidth = (fullWidth - 2 * (circlePx + gapPx)).coerceAtLeast(0)
        val miniWidth = if (showsMini) {
            lerpF(fullWidth.toFloat(), miniCollapsedWidth.toFloat(), p).roundToInt().coerceIn(0, fullWidth)
        } else 0
        val miniHeight = if (showsMini) {
            lerpF(MiniHeightExpanded.toPx(), MiniHeightCollapsed.toPx(), p).roundToInt().coerceAtLeast(0)
        } else 0
        val miniX = lerpF(0f, (circlePx + gapPx).toFloat(), p).roundToInt()
        // The dock's own height shrinks toward the bottom row, so placing the mini pill at the
        // top of the shrinking layout is what makes it visibly travel down into the row.
        val miniY = 0

        val navWidth = if (showsMini) {
            // Expanded, the pill shares its row with the permanent Search circle on the right.
            val navExpandedWidth = (fullWidth - circlePx - gapPx).coerceAtLeast(0)
            lerpF(navExpandedWidth.toFloat(), circlePx.toFloat(), p).roundToInt().coerceIn(0, fullWidth)
        } else {
            (fullWidth - circlePx - gapPx).coerceAtLeast(0)
        }
        val navPxHeight = lerpF(NavHeight.toPx(), RowHeight.toPx(), p).roundToInt()
        val navX = if (showsMini) miniX else 0
        // The nav pill stays anchored to the bottom while the mini pill slides over it.
        val navY = height - navPxHeight
        val circleY = height - circlePx

        val navPlaceable = measurables[0].measure(Constraints.fixed(navWidth.coerceAtLeast(0), navPxHeight.coerceAtLeast(0)))
        val homePlaceable = measurables[1].measure(Constraints.fixed(circlePx, circlePx))
        val searchPlaceable = measurables[2].measure(Constraints.fixed(circlePx, circlePx))
        val miniPlaceable = measurables[3].measure(Constraints.fixed(miniWidth, miniHeight))

        layout(fullWidth, height) {
            navPlaceable.placeRelative(navX, navY)
            homePlaceable.placeRelative(0, circleY)
            searchPlaceable.placeRelative(fullWidth - circlePx, circleY)
            miniPlaceable.placeRelative(miniX, miniY)
        }
    }
}

/** Three equal-width tab slots with 11sp labels and one sliding spring capsule behind the selection. */
@Composable
private fun DockNavPill(
    style: DockStyle,
    glass: DockGlassStyle,
    selected: Tab?,
    labelAlpha: Float,
    clickable: Boolean,
    onSelectTab: (Tab) -> Unit,
    showSettingsBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.primary
    val isGlassDock = style == DockStyle.GLASS
    val unselected = if (isGlassDock) GlassTokens.Cream55 else colors.onSurfaceVariant
    // Selected slots invert on glass: cream capsule, indigo icon and label.
    val activeTint = if (isGlassDock) GlassTokens.Indigo else accent
    val capsuleColor = if (isGlassDock) {
        GlassTokens.Cream
    } else {
        colors.primary.copy(alpha = 0.16f)
    }
    val pillShape = RoundedCornerShape(50)
    val items = DockNavItems
    val reduceMotion = rememberReduceMotion()
    val slideSpec: androidx.compose.animation.core.AnimationSpec<Float> =
        if (reduceMotion) snap() else AuralisMotion.springSlide
    val tintSpec: androidx.compose.animation.core.AnimationSpec<Color> =
        if (reduceMotion) snap() else AuralisMotion.springColor

    Box(
        modifier
            .dockSurface(
                style = style,
                glass = glass,
                shape = pillShape,
                cornerRadius = 32.dp,
            )
            .padding(5.dp),
    ) {
        if (style == DockStyle.SOLID) {
            // Normal theme: the three Home/Explore/Library slots with the per-slot fading capsule.
            Row(Modifier.fillMaxSize()) {
                items.forEach { item ->
                    val active = item.tab == selected
                    val interaction = remember { MutableInteractionSource() }
                    val tint by animateColorAsState(
                        targetValue = if (active) activeTint else unselected,
                        animationSpec = AuralisMotion.tweenCreamy(AuralisMotion.Fast),
                        label = "dockSlotTint",
                    )
                    val capsule by animateFloatAsState(
                        targetValue = if (active) 1f else 0f,
                        animationSpec = AuralisMotion.tweenCreamy(AuralisMotion.Fast),
                        label = "dockCapsule",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .then(
                                if (clickable) {
                                    Modifier.clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = { onSelectTab(item.tab) },
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(3.dp)
                                .graphicsLayer { alpha = capsule }
                                .clip(CircleShape)
                                .background(capsuleColor),
                        )
                        DockSlotContent(item, active, tint, labelAlpha, showSettingsBadge && item.tab == Tab.SETTINGS)
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val slotWidth = maxWidth / items.size
                val slotWidthPx = with(LocalDensity.current) { slotWidth.toPx() }.coerceAtLeast(1f)
                val selectedIndex = items.indexOfFirst { it.tab == selected }
                var dragFraction by remember { mutableStateOf<Float?>(null) }
                val isSwiping = dragFraction != null
                val haptic = LocalHapticFeedback.current
                val popScale by animateFloatAsState(
                    targetValue = if (isSwiping && !reduceMotion) 1.12f else 1f,
                    animationSpec = if (reduceMotion) snap() else AuralisMotion.springMedium,
                    label = "dockCapsulePop",
                )
                val popLiftPx by animateFloatAsState(
                    targetValue = if (isSwiping && !reduceMotion) with(LocalDensity.current) { (-2.5).dp.toPx() } else 0f,
                    animationSpec = if (reduceMotion) snap() else AuralisMotion.springMedium,
                    label = "dockCapsuleLift",
                )
                val targetIndex = dragFraction ?: if (selectedIndex >= 0) selectedIndex.toFloat() else 0f
                val slide by animateFloatAsState(
                    targetValue = targetIndex,
                    animationSpec = if (isSwiping) spring(dampingRatio = 0.78f, stiffness = 520f) else spring(dampingRatio = 0.72f, stiffness = 260f),
                    label = "dockCapsuleSlide",
                )
                val capsuleAlpha by animateFloatAsState(
                    targetValue = if (selectedIndex >= 0 || isSwiping) 1f else 0f,
                    animationSpec = slideSpec,
                    label = "dockCapsuleAlpha",
                )
                val activeDisplayIndex = dragFraction?.roundToInt()?.coerceIn(0, items.lastIndex) ?: selectedIndex
                if (capsuleAlpha > 0.01f) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(slotWidth)
                            .offset(x = slotWidth * slide)
                            .graphicsLayer {
                                alpha = capsuleAlpha
                                scaleX = popScale
                                scaleY = popScale
                                translationY = popLiftPx
                            }
                            .padding(3.dp)
                            .shadow(
                                elevation = if (isSwiping) 14.dp else 10.dp,
                                shape = CircleShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.38f),
                            )
                            .clip(CircleShape)
                            .background(capsuleColor)
                            .border(
                                1.dp,
                                if (isGlassDock) Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)) else Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.34f), accent.copy(alpha = 0.16f)),
                                ),
                                CircleShape,
                            ),
                    )
                }
                Row(
                    Modifier
                        .fillMaxSize()
                        .dockPillSwipeGesture(
                            enabled = clickable,
                            itemCount = items.size,
                            slotWidthPx = slotWidthPx,
                            onDragStart = { fraction ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragFraction = fraction
                            },
                            onDrag = { fraction -> dragFraction = fraction },
                            onDragEnd = { targetIdx ->
                                dragFraction = null
                                items.getOrNull(targetIdx)?.let { onSelectTab(it.tab) }
                            },
                            onDragCancel = { dragFraction = null },
                        ),
                ) {
                    items.forEachIndexed { index, item ->
                        val active = index == activeDisplayIndex
                        val interaction = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (active) activeTint else unselected,
                            animationSpec = tintSpec,
                            label = "dockSlotTint",
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                // Only the live layer owns a pointer handler. A disabled clickable
                                // still occupies the hit-test path, which can swallow taps from the
                                // layer below while the dock is morphing.
                                .then(
                                    if (clickable) {
                                        Modifier.clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            role = Role.Tab,
                                            onClick = { onSelectTab(item.tab) },
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            DockSlotContent(item, active, tint, labelAlpha, showSettingsBadge && item.tab == Tab.SETTINGS)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockSlotContent(item: DockNavItem, active: Boolean, tint: Color, labelAlpha: Float, showBadge: Boolean = false) {
    val isEdgeItem = item.tab == Tab.HOME || item.tab == Tab.SEARCH
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Box {
            Icon(
                imageVector = item.icon,
                contentDescription = if (active) "${item.label} (selected)" else item.label,
                tint = tint,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { alpha = if (isEdgeItem) 1f else labelAlpha },
            )
            if (showBadge) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(7.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                )
            }
        }
        Text(
            text = item.label,
            color = tint,
            fontSize = 11.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.graphicsLayer { alpha = labelAlpha },
        )
    }
}

/** Circular Home/Search target used by the collapsed row. */
@Composable
private fun DockEdgeCircle(
    style: DockStyle,
    glass: DockGlassStyle,
    icon: ImageVector,
    description: String,
    tint: Color,
    alpha: Float,
    scale: Float,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // While the circle is faded out (expanded dock) it must not sit on top of the Home/Search
    // slots as a transparent hit layer, so the pointer handler is only attached when visible.
    val interactive = enabled && alpha > 0.01f
    Box(
        Modifier
            .size(CircleSize)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .dockControlCircle(
                style = style,
                glass = glass,
                solidFill = MaterialTheme.colorScheme.surface,
            )
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/**
 * Mini-player pill. It is always composed (one of the four layout children) so the layout never
 * changes its child count; with no loaded track it measures to 0x0 and accepts no clicks.
 */
@Composable
private fun DockMiniPill(
    style: DockStyle,
    glass: DockGlassStyle,
    track: Track?,
    playing: Boolean,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    nextAlpha: Float,
    nextProgress: Float,
    artworkUri: Any? = null,
    onArtBounds: (Rect) -> Unit = {},
    sheet: PlayerSheetState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val isGlass = style == DockStyle.GLASS
    val nextWidth = dpLerp(40.dp, 0.dp, nextProgress)
    // Pulling the pill up pulls the player up with it, following the finger.
    val flingPx = with(LocalDensity.current) { 400.dp.toPx() }
    val pullState = rememberDraggableState { delta -> sheet?.pullBy(delta) }

    Box(
        Modifier
            .fillMaxSize()
            .dockSurface(
                style = style,
                glass = glass,
                shape = shape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = track != null,
                role = Role.Button,
                onClick = onOpen,
            )
            .then(
                if (sheet != null && track != null) {
                    Modifier.draggable(
                        state = pullState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> sheet.pullEnd(velocity, flingPx, onOpen) },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        if (track == null) return@Box

        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = if (isGlass) DockDimens.MiniPadding else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkImage(
                track = track,
                modifier = Modifier
                    .size(if (isGlass) DockDimens.MiniArtSize else 44.dp)
                    .onGloballyPositioned { coords -> onArtBounds(coords.boundsInRoot()) }
                    .playerDockMiniArt(sheet?.dock, 12.dp),
                shape = RoundedCornerShape(12.dp),
                artUri = artworkUri,
                neutralPlaceholder = true,
                requestSizePx = DockDimens.MiniArtRequestPx,
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 4.dp),
            ) {
                Text(
                    text = track.displayTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = if (isGlass) DockDimens.MiniTitleSize else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isGlass) GlassTokens.Cream else colors.onSurface,
                )
                Text(
                    text = track.artist.ifBlank { "Unknown artist" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = if (isGlass) DockDimens.MiniArtistSize else 12.sp,
                    color = if (isGlass) DockArtist else colors.onSurfaceVariant,
                )
            }
            DockPlayButton(
                style = style,
                glass = glass,
                playing = playing,
                onToggle = onTogglePlay,
            )
            Box(
                Modifier
                    .width(nextWidth)
                    // Match the row height so the skip button keeps a tall, forgiving hit area
                    // while its circle stays 40dp and its width collapses with the morph.
                    .fillMaxHeight()
                    .clipToBounds()
                    .graphicsLayer { alpha = nextAlpha },
                contentAlignment = Alignment.Center,
            ) {
                if (nextAlpha > 0.01f) {
                    DockNextButton(
                        style = style,
                        glass = glass,
                        onClick = onNext,
                    )
                }
            }
        }
    }
}

/** Play/pause: small glass circle in GLASS, accent-filled circle in SOLID. */
@Composable
private fun DockPlayButton(
    style: DockStyle,
    glass: DockGlassStyle,
    playing: Boolean,
    onToggle: () -> Unit,
) {
    // The visual circle stays 40dp, but the hit area fills the mini pill's height. Taps that
    // land just above/below the icon then toggle playback instead of falling through to the
    // pill's "open now playing" action.
    Box(
        Modifier
            .width(40.dp)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (style == DockStyle.GLASS) DockDimens.MiniButtonSize else 40.dp)
                .dockControlCircle(
                    style = style,
                    glass = glass,
                    solidFill = MaterialTheme.colorScheme.primary,
                    blurBackdrop = false,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = if (style == DockStyle.GLASS) GlassTokens.Cream else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(if (style == DockStyle.GLASS) DockDimens.MiniButtonIconSize else 20.dp),
            )
        }
    }
}

/** Next: visible only in the expanded dock (alpha 1 -> 0, width 40dp -> 0dp as p grows). */
@Composable
private fun DockNextButton(
    style: DockStyle,
    glass: DockGlassStyle,
    onClick: () -> Unit,
) {
    // Same treatment as the play button: keep the 40dp circle but use the pill's full height
    // as the touch target so the skip action is easy to hit.
    Box(
        Modifier
            .width(40.dp)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (style == DockStyle.GLASS) DockDimens.MiniButtonSize else 40.dp)
                .dockControlCircle(
                    style = style,
                    glass = glass,
                    solidFill = MaterialTheme.colorScheme.primary,
                    blurBackdrop = false,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                tint = if (style == DockStyle.GLASS) GlassTokens.Cream else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(if (style == DockStyle.GLASS) DockDimens.MiniButtonIconSize else 20.dp),
            )
        }
    }
}

/**
 * Dock surface adapter: the tab pill and the mini-player pill both want the full dock material.
 * All the logic lives in [dockGlassMaterial]; this only fixes the SOLID fill and the defaults.
 */
@Composable
private fun Modifier.dockSurface(
    style: DockStyle,
    glass: DockGlassStyle,
    shape: Shape,
    solidFill: Color? = null,
    cornerRadius: Dp = 32.dp,
): Modifier = dockGlassMaterial(
    style = style,
    shape = shape,
    solidFill = solidFill,
    cornerRadius = cornerRadius,
)

/** Small circular dock control. Dock opacity drives its fill; never Glass clarity. */
@Composable
@Suppress("UNUSED_PARAMETER")
private fun Modifier.dockControlCircle(
    style: DockStyle,
    glass: DockGlassStyle,
    solidFill: Color,
    /**
     * False for controls nested inside an already-blurred pill (mini-player play/next). Sampling
     * the backdrop a second time for a 28dp bubble would be pure overdraw.
     */
    blurBackdrop: Boolean = true,
): Modifier = dockGlassMaterial(
    style = style,
    shape = CircleShape,
    solidFill = solidFill,
    cornerRadius = 40.dp,
    blurBackdrop = blurBackdrop,
)

// ---------------------------------------------------------------------------------------------
// Glassmorphic  dock. Normal theme keeps the shared legacy layout above untouched.
// ---------------------------------------------------------------------------------------------

private val DockPink = GlassTokens.Cream
private val DockArtist = GlassTokens.Cream65

private val GlassDockItems = DockNavItems

private fun Tab.dockIcon(): ImageVector = when (this) {
    Tab.HOME -> Icons.Rounded.Home
    Tab.EXPLORE -> Icons.Rounded.Explore
    Tab.LIBRARY -> Icons.Rounded.LibraryMusic
    Tab.SEARCH -> Icons.Rounded.Search
    Tab.EQUALIZER -> Icons.Rounded.Equalizer
    Tab.SETTINGS -> Icons.Rounded.Settings
}

@Composable
private fun pressScale(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = AuralisMotion.springPress,
        label = "dockPress",
    )
    return scale
}

/** Floating liquid-glass dock: mini-player pill on top, Home/Explore/Library pill + Search circle below. */
@Composable
private fun GlassDock(
    progress: () -> Float,
    hasTrack: Boolean,
    selected: Tab?,
    track: Track?,
    playing: Boolean,
    onSelectTab: (Tab) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier,
    onExpand: () -> Unit,
    glass: DockGlassStyle,
    artworkUri: Any? = null,
    onMiniArtBounds: (Rect) -> Unit = {},
    sheet: PlayerSheetState? = null,
) {
    val p = progress().coerceIn(0f, 1f)
    val dockHeight = DockMetrics.glassHeight(hasTrack, p)
    // Every glass part shares the one resolved style; the settings slider values pass straight
    // through so transparency/clarity/blur stay live instead of being clamped away.
    val surfaceGlass = glass
    val navAlpha = (1f - p / 0.55f).coerceIn(0f, 1f)
    val navScale = 1f - 0.08f * (1f - navAlpha)
    val circleIn = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val activeTab = selected ?: Tab.HOME
    val showsMini = hasTrack && track != null

    CompositionLocalProvider(LocalDockTransparencyScale provides p) {
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .padding(horizontal = DockMetrics.GlassSideMargin),
        content = {
            // Places/draws in this order: nav pill, search, active circle, then mini pill last so
            // it slides over the fading circles.
            GlassNavPill(
                glass = surfaceGlass,
                selected = selected,
                enabled = p < 0.5f,
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = navAlpha
                        scaleX = navScale
                        scaleY = navScale
                    },
            )
            GlassCircleButton(
                icon = Icons.Rounded.Search,
                description = "Search",
                tint = GlassTokens.Cream,
                alpha = 1f,
                enabled = true,
                onClick = { onSelectTab(Tab.SEARCH) },
                glass = surfaceGlass,
            )
            GlassCircleButton(
                icon = activeTab.dockIcon(),
                description = "Expand dock",
                tint = DockPink,
                alpha = circleIn,
                enabled = p >= 0.5f,
                onClick = onExpand,
                glass = surfaceGlass,
                blurBackdrop = circleIn > 0.01f,
            )
            DockMiniPill(
                style = DockStyle.GLASS,
                glass = surfaceGlass,
                track = track,
                playing = playing,
                onTogglePlay = onTogglePlay,
                onNext = onNext,
                onOpen = onOpenNowPlaying,
                nextAlpha = (1f - p * 1.6f).coerceIn(0f, 1f),
                nextProgress = (p * 2f).coerceIn(0f, 1f),
                artworkUri = artworkUri,
                onArtBounds = onMiniArtBounds,
                sheet = sheet,
            )
        },
    ) { measurables, constraints ->
        val fullWidth = constraints.maxWidth
        val height = constraints.maxHeight.takeIf { it != Constraints.Infinity }
            ?: DockMetrics.GlassExpandedHeight.roundToPx()
        val circlePx = GlassCircleSize.roundToPx()
        val gapPx = GlassGap.roundToPx()
        val miniExpanded = GlassMiniHeight.toPx()
        val miniCollapsed = GlassMiniHeight.toPx()

        val miniWidth = if (showsMini) {
            lerpF(fullWidth.toFloat(), (fullWidth - 2 * (circlePx + gapPx)).toFloat(), p).roundToInt().coerceIn(0, fullWidth)
        } else 0
        val miniHeight = if (showsMini) {
            lerpF(miniExpanded, miniCollapsed, p).roundToInt().coerceAtLeast(0)
        } else 0
        val miniX = if (showsMini) lerpF(0f, (circlePx + gapPx).toFloat(), p).roundToInt() else 0
        // Expanded: top of the dock. Collapsed: centred in the 74dp row so the 60dp pill lines
        // up with the 74dp circles instead of hugging the top edge.
        val miniY = if (showsMini) lerpF(0f, ((GlassNavHeight - GlassMiniHeight).toPx() / 2f), p).roundToInt() else 0

        val navWidth = lerpF((fullWidth - circlePx - gapPx).toFloat(), circlePx.toFloat(), p).roundToInt().coerceAtLeast(0)
        val navHeight = GlassNavHeight.roundToPx()
        val navY = height - navHeight
        val circleY = navY + (navHeight - circlePx) / 2
        val searchX = fullWidth - circlePx
        val activeX = 0

        val navPlaceable = measurables[0].measure(Constraints.fixed(navWidth, navHeight))
        val searchPlaceable = measurables[1].measure(Constraints.fixed(circlePx, circlePx))
        val activePlaceable = measurables[2].measure(Constraints.fixed(circlePx, circlePx))
        val miniPlaceable = measurables[3].measure(Constraints.fixed(miniWidth, miniHeight))

        layout(fullWidth, height) {
            navPlaceable.placeRelative(0, navY)
            searchPlaceable.placeRelative(searchX, circleY)
            activePlaceable.placeRelative(activeX, circleY)
            miniPlaceable.placeRelative(miniX, miniY)
        }
    }
    }
}

/** Three glass tab slots and one sliding lens capsule painted in the dock accent. */
@Composable
private fun GlassNavPill(
    glass: DockGlassStyle,
    selected: Tab?,
    enabled: Boolean,
    onSelectTab: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(50)
    val selectedIndex = GlassDockItems.indexOfFirst { it.tab == selected }
    val reduceMotion = rememberReduceMotion()
    val slideSpec: androidx.compose.animation.core.AnimationSpec<Float> =
        if (reduceMotion) snap() else AuralisMotion.springSlide

    Box(
        modifier
            .dockSurface(
                style = DockStyle.GLASS,
                glass = glass,
                shape = pillShape,
                cornerRadius = 32.dp,
            )
            .padding(DockDimens.LensInset),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val slot = maxWidth / GlassDockItems.size
            val slotPx = with(LocalDensity.current) { slot.toPx() }.coerceAtLeast(1f)
            var dragFraction by remember { mutableStateOf<Float?>(null) }
            val isSwiping = dragFraction != null
            val haptic = LocalHapticFeedback.current
            val popScale by animateFloatAsState(
                targetValue = if (isSwiping && !reduceMotion) 1.14f else 1f,
                animationSpec = if (reduceMotion) snap() else AuralisMotion.springMedium,
                label = "glassLensPop",
            )
            val popLiftPx by animateFloatAsState(
                targetValue = if (isSwiping && !reduceMotion) with(LocalDensity.current) { (-3).dp.toPx() } else 0f,
                animationSpec = if (reduceMotion) snap() else AuralisMotion.springMedium,
                label = "glassLensLift",
            )
            val targetIndex = dragFraction ?: if (selectedIndex >= 0) selectedIndex.toFloat() else 0f
            val slide by animateFloatAsState(
                targetValue = targetIndex,
                animationSpec = if (isSwiping) spring(dampingRatio = 0.78f, stiffness = 520f) else spring(dampingRatio = 0.72f, stiffness = 260f),
                label = "glassLensSlide",
            )
            // Silky liquid stretch in the direction of travel, decaying smoothly as the lens settles.
            val stretch = 1f + 0.14f * abs(slide - targetIndex).coerceIn(0f, 1.2f)
            val activeDisplayIndex = dragFraction?.roundToInt()?.coerceIn(0, GlassDockItems.lastIndex) ?: selectedIndex
            if (selectedIndex >= 0 || isSwiping) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(slot)
                        .offset(x = slot * slide)
                        .graphicsLayer {
                            scaleX = stretch * popScale
                            scaleY = popScale
                            translationY = popLiftPx
                        }
                        .shadow(
                            elevation = if (isSwiping) 14.dp else 8.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.16f),
                            spotColor = Color.Black.copy(alpha = 0.22f),
                        )
                        // Clear glass bubble: a faint cream lens (not a solid capsule) with the same
                        // gradient rim and inner sheen as the pill it sits on. No second blur.
                        .glassBubble(CircleShape),
                )
            }
            Row(
                Modifier
                    .fillMaxSize()
                    .dockPillSwipeGesture(
                        enabled = enabled,
                        itemCount = GlassDockItems.size,
                        slotWidthPx = slotPx,
                        onDragStart = { fraction ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dragFraction = fraction
                        },
                        onDrag = { fraction -> dragFraction = fraction },
                        onDragEnd = { targetIdx ->
                            dragFraction = null
                            GlassDockItems.getOrNull(targetIdx)?.let { onSelectTab(it.tab) }
                        },
                        onDragCancel = { dragFraction = null },
                    ),
            ) {
                GlassDockItems.forEachIndexed { index, item ->
                    val active = index == activeDisplayIndex
                    val interaction = remember { MutableInteractionSource() }
                    val press = pressScale(interaction)
                    val tint by animateColorAsState(
                        targetValue = if (active) GlassTokens.Cream else GlassTokens.Cream.copy(alpha = 0.70f),
                        animationSpec = AuralisMotion.springColor,
                        label = "glassSlotTint",
                    )
                    val contentScale by animateFloatAsState(
                        targetValue = if (active) 1f else 0.90f,
                        animationSpec = AuralisMotion.springMedium,
                        label = "glassSlotScale",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .then(
                                if (enabled) {
                                    Modifier.clickable(
                                        interactionSource = interaction,
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = { onSelectTab(item.tab) },
                                    )
                                } else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            modifier = Modifier.graphicsLayer {
                                scaleX = press * contentScale
                                scaleY = press * contentScale
                            },
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = if (active) "${item.label} (selected)" else item.label,
                                tint = tint,
                                modifier = Modifier.size(DockDimens.NavIconSize),
                            )
                            Text(
                                text = item.label,
                                color = tint,
                                fontSize = DockDimens.NavLabelSize,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Circular glass button with press spring and a bubble-like inner highlight. */
@Composable
private fun GlassCircleButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    alpha: Float,
    enabled: Boolean,
    onClick: () -> Unit,
    glass: DockGlassStyle,
    /** False while the circle is invisible/fading: no point sampling the backdrop for 0 alpha. */
    blurBackdrop: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = pressScale(interaction)
    val interactive = enabled && alpha > 0.01f
    Box(
        Modifier
            .size(GlassCircleSize)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = press
                scaleY = press
            }
            .dockControlCircle(
                style = DockStyle.GLASS,
                glass = glass,
                solidFill = MaterialTheme.colorScheme.surface,
                blurBackdrop = blurBackdrop,
            )
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else Modifier,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/**
 * Enables smooth hold-and-swipe or horizontal-drag selection across the dock pill.
 * Tapping quickly (< 150ms without exceeding touch slop) leaves events unconsumed so normal
 * per-slot [clickable] handlers work as expected. Holding or dragging horizontally pops up the
 * liquid pill and tracks the finger smoothly across slots until release.
 */
@Composable
private fun Modifier.dockPillSwipeGesture(
    enabled: Boolean,
    itemCount: Int,
    slotWidthPx: Float,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Int) -> Unit,
    onDragCancel: () -> Unit,
): Modifier {
    if (!enabled || itemCount <= 1 || slotWidthPx <= 0f) return this
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    return pointerInput(enabled, itemCount, slotWidthPx) {
            val maxIdx = (itemCount - 1).toFloat()
            fun fractionFor(x: Float): Float = ((x / slotWidthPx) - 0.5f).coerceIn(0f, maxIdx)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slop = viewConfiguration.touchSlop
                var lastX = down.position.x
                var swiping = false
                val holdDeadline = System.currentTimeMillis() + 140L

                while (true) {
                    val timeoutMs = (holdDeadline - System.currentTimeMillis()).coerceAtLeast(1L)
                    val event = withTimeoutOrNull(timeoutMs) {
                        awaitPointerEvent(PointerEventPass.Initial)
                    }
                    if (event == null) {
                        // Hold threshold elapsed while finger is still down: pop up the liquid lens!
                        swiping = true
                        currentOnDragStart(fractionFor(lastX))
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        // Quick tap released before hold/drag: let child clickable handle it.
                        return@awaitEachGesture
                    }
                    lastX = change.position.x
                    if (abs(lastX - down.position.x) > slop) {
                        change.consume()
                        swiping = true
                        currentOnDragStart(fractionFor(lastX))
                        break
                    }
                }

                if (swiping) {
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                change?.consume()
                                val targetIdx = fractionFor(lastX).roundToInt().coerceIn(0, itemCount - 1)
                                currentOnDragEnd(targetIdx)
                                break
                            }
                            change.consume()
                            lastX = change.position.x
                            currentOnDrag(fractionFor(lastX))
                        }
                    } catch (_: Throwable) {
                        currentOnDragCancel()
                    }
                }
            }
    }
}


