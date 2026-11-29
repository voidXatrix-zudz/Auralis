package com.auralis.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.theme.AuralisMotion
import com.auralis.app.ui.theme.GlassTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/**
 * Open / close motion for the full-screen player (the BitChord way).
 *
 * ONE progress value (1 = fully open, 0 = docked on the mini-player) drives everything: a tap,
 * the back button, a drag on the handle and a pull up from the mini-player all move it, and it
 * always settles on the same critically damped spring (no bounce) that inherits the finger's
 * speed.
 *
 *  - The album art is not part of the sliding card. It flies from the mini-player's cover to its
 *    place in the player (and back), changing size and corner radius as it goes; see [PlayerDock].
 *  - The rest of the player is a card that slides with the art and fades in a beat behind it
 *    ([DOCK_FADE_LEAD]), so the cover lands on the bar rather than on a ghost of the player.
 *  - The pages behind stay exactly where they are; a light scrim fades in over them.
 *  - If the artwork cannot fly (no mini cover yet, art scrolled off screen, lyrics mode) the card
 *    falls back to a plain slide + fade. It never jumps.
 *
 * Every per-frame read happens in a draw/layer block, so nothing recomposes while it moves.
 * "Remove animations" snaps the progress instead of animating it.
 */
@Stable
class PlayerSheetState internal constructor(
    internal val progress: Animatable<Float, AnimationVector1D>,
    private val scope: CoroutineScope,
    val dock: PlayerDock,
) {
    init {
        dock.progress = { progress.value }
    }

    /** True from the first frame of opening until the last frame of closing. */
    val isVisible: Boolean by derivedStateOf { progress.value > 0.002f }

    /** True once the player covers the page completely, so the page behind need not be drawn. */
    val coversPage: Boolean by derivedStateOf { progress.value >= 0.999f }

    /** The logical target, from the caller. */
    internal var open by mutableStateOf(false)

    /** A finger is moving the sheet right now (handle drag or pull up from the mini-player). */
    internal var dragging by mutableStateOf(false)

    /** How far the sheet travels from open to docked, in px. Set from the real size once laid out. */
    internal var travelPx: Float = 1f
    internal var travelMeasured = false

    internal var reduceMotion: Boolean = false

    /** The finger's speed as it lifted, in progress units per second, taken by the next animation. */
    private var releaseVelocity = 0f
    private var pulling = false

    internal fun takeVelocity(): Float {
        val v = releaseVelocity
        releaseVelocity = 0f
        // No release speed (a tap, the back button): carry on at whatever speed the sheet already
        // has, so reversing a close that is half way is one continuous movement.
        return if (v != 0f) v else progress.velocity
    }

    private fun snapTo(value: Float) {
        // Undispatched, so a burst of drag deltas inside one frame applies in order.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { progress.snapTo(value) }
    }

    // ---- Handle drag (player open or on its way) -------------------------------------------------

    internal fun dragBy(deltaPx: Float) {
        dragging = true
        snapTo((progress.value - deltaPx / travelPx).coerceIn(0f, 1f))
    }

    internal fun dragEnd(velocityPx: Float, flingPx: Float, onDismiss: () -> Unit) {
        dragging = false
        val flick = abs(velocityPx) >= flingPx
        val dismiss = if (flick) velocityPx > 0f else progress.value < 0.5f
        val velocity = -velocityPx / travelPx
        if (dismiss) {
            releaseVelocity = velocity
            if (open) onDismiss() else settle(0f, velocity)
        } else {
            settle(1f, velocity)
        }
    }

    // ---- Pull up from the mini-player ---------------------------------------------------------------

    internal fun pullBy(deltaPx: Float) {
        if (open && !pulling) return
        if (!pulling) {
            // Only upwards starts a pull, and only from a docked player.
            if (deltaPx >= 0f) return
            pulling = true
        }
        dragging = true
        snapTo((progress.value - deltaPx / travelPx).coerceIn(0f, 1f))
    }

    internal fun pullEnd(velocityPx: Float, flingPx: Float, onOpen: () -> Unit) {
        if (!pulling) return
        pulling = false
        dragging = false
        val flick = abs(velocityPx) >= flingPx
        val doOpen = if (flick) velocityPx < 0f else progress.value > 0.5f
        val velocity = -velocityPx / travelPx
        if (doOpen && !open) {
            releaseVelocity = velocity
            onOpen()
        } else {
            settle(if (doOpen) 1f else 0f, velocity)
        }
    }

    private fun settle(target: Float, velocity: Float) {
        scope.launch {
            if (reduceMotion) progress.snapTo(target) else progress.animateTo(target, PlayerSheetSpring, velocity)
        }
    }

    /** What the card's alpha is at progress [p]. */
    internal fun cardAlpha(p: Float): Float {
        if (p >= 0.999f) return 1f
        return if (dock.flightReady) {
            // The rest of the player gets out of the way a little ahead of the artwork. Never
            // exactly 0: a layer at alpha 0 is skipped, and the artwork copy must keep recording.
            max(((p - DOCK_FADE_LEAD) / (1f - DOCK_FADE_LEAD)).coerceIn(0f, 1f), 1f / 255f)
        } else {
            val t = (p / 0.12f).coerceIn(0f, 1f)
            t * t * (3f - 2f * t)
        }
    }
}

/** Critically damped: leaves briskly and settles slower and slower, without ever bouncing. */
internal val PlayerSheetSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = AuralisMotion.PlayerSheetStiffness,
    visibilityThreshold = 0.0005f,
)

/** The rest of the player is gone this far (of the trip) before the artwork has landed. */
private const val DOCK_FADE_LEAD = 0.15f

/** How dark the page behind goes with the player fully up, as BitChord. */
private const val SCRIM_ALPHA = 0.32f

/** A release faster than this (dp per second) decides open/close on its own. */
private val FLING_VELOCITY = 400.dp

@Composable
fun rememberPlayerSheetState(open: Boolean, reduceMotion: Boolean): PlayerSheetState {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (open) 1f else 0f).apply { updateBounds(0f, 1f) } }
    val dock = remember { PlayerDock() }
    val state = remember(progress) { PlayerSheetState(progress, scope, dock) }
    // Until the sheet has been laid out, the screen's height is a good enough travel for a pull.
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    if (!state.travelMeasured) {
        state.travelPx = with(density) { configuration.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    }
    SideEffect {
        state.open = open
        state.reduceMotion = reduceMotion
    }
    LaunchedEffect(open, reduceMotion) {
        val target = if (open) 1f else 0f
        // A finger is moving it: its release decides, and starts the animation itself.
        if (state.dragging) return@LaunchedEffect
        if (reduceMotion) {
            progress.snapTo(target)
        } else {
            progress.animateTo(target, PlayerSheetSpring, state.takeVelocity())
        }
    }
    return state
}

/**
 * Pages behind the sheet. They do not move; they are only skipped (not drawn at all) once the
 * player covers them completely.
 */
fun Modifier.recedeBehindPlayer(state: PlayerSheetState): Modifier = graphicsLayer {
    alpha = if (state.coversPage) 0f else 1f
}

@Composable
fun PlayerSheet(
    state: PlayerSheetState,
    onDragDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dock = state.dock
    val flingPx = with(LocalDensity.current) { FLING_VELOCITY.toPx() }
    val dragState = rememberDraggableState { delta -> state.dragBy(delta) }
    // Swallows touches no child handled while the player is up; lets them through while it is
    // on its way down, so the mini-player (and the page) can be touched during a close.
    val swallowTouches = state.open || state.dragging

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged {
                state.travelPx = it.height.toFloat().coerceAtLeast(1f)
                state.travelMeasured = true
            }
            .onGloballyPositioned { dock.setHost(it) },
    ) {
        // The dim over the page behind: as deep as the player is open, gone when it covers all.
        Box(
            Modifier.fillMaxSize().drawBehind {
                val p = state.progress.value
                if (p > 0f && p < 0.999f) drawRect(Color.Black.copy(alpha = SCRIM_ALPHA * p))
            },
        )

        // The card: everything of the player except the flying artwork.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = state.progress.value.coerceIn(0f, 1f)
                    translationY = (1f - p) * size.height
                    alpha = state.cardAlpha(p)
                    shape = RoundedCornerShape((1f - p) * 40.dp.toPx())
                    clip = true
                }
                .background(GlassTokens.Canvas)
                .then(
                    if (swallowTouches) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier,
                ),
        ) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { dock.setContent(it) }) {
                CompositionLocalProvider(LocalPlayerDock provides dock) { content() }
            }
        }

        // The artwork in flight, over the fading card. Draws nothing unless it is mid-trip.
        Spacer(Modifier.fillMaxSize().drawBehind { drawArtworkFlight(state) })

        // The only part of the player that closes it by hand.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(160.dp)
                .height(36.dp)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> state.dragEnd(velocity, flingPx, onDragDismiss) },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(GlassTokens.Cream.copy(alpha = 0.35f)),
            )
        }
    }
}

/** Draws the artwork at its place between the mini cover (t = 0) and its seat in the player (t = 1). */
private fun DrawScope.drawArtworkFlight(state: PlayerSheetState) {
    val dock = state.dock
    val t = state.progress.value.coerceIn(0f, 1f)
    if (t >= 1f || !dock.flightReady) return
    val layer = dock.artLayer ?: return
    val mini = dock.miniBounds() ?: return
    val rest = dock.artRest
    val layerWidth = layer.size.width.toFloat()
    val layerHeight = layer.size.height.toFloat()
    if (layerWidth <= 0f || layerHeight <= 0f) return

    val origin = dock.hostOrigin()
    val left = lerp(mini.left, rest.left, t) - origin.x
    val top = lerp(mini.top, rest.top, t) - origin.y
    val width = lerp(mini.width, rest.width, t)
    val height = lerp(mini.height, rest.height, t)

    // The corner moves from the cover's to the player art's. Near the end the clip opens up so
    // the artwork's own shadow is not cut off just before the real one takes over.
    val corner = lerp(dock.miniCorner.toPx(), dock.artCorner.toPx(), t)
    val grow = 48.dp.toPx() * t * t * t
    val clipRect = Rect(left, top, left + width, top + height).inflate(grow)
    val path = Path().apply {
        addRoundRect(RoundRect(clipRect, CornerRadius(corner + grow)))
    }
    clipPath(path) {
        translate(left, top) {
            scale(width / layerWidth, height / layerHeight, pivot = Offset.Zero) {
                drawLayer(layer)
            }
        }
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction
