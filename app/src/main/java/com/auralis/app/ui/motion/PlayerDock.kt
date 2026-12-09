package com.auralis.app.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * The meeting point between the two ends of the open/close movement:
 *
 *  - the mini-player's cover (reports where it is, and steps aside while the player's artwork
 *    is on its way to / from it), and
 *  - the full player's artwork (reports where it sits when the player is fully open, and hands
 *    over a recorded copy of its pixels so the sheet can draw it flying, on top of the fading
 *    player).
 *
 * Nothing in here is worth a recomposition per frame. Positions are plain fields read in
 * draw/layout; only the few flags that flip once per trip are Compose state.
 *
 * Idea ported from BitChord's `PlayerDock` / `PlayerSheetMotion`, adapted to Auralis, where the
 * player lives in the same window as the pages (no dialog window to bridge).
 */
@Stable
class PlayerDock {
    // ---- Mini-player cover -------------------------------------------------------------------
    private var miniCoords: LayoutCoordinates? = null

    /** Corner radius of the mini cover, so the flying artwork can end on exactly that shape. */
    var miniCorner: Dp = 12.dp
        private set

    fun reportMini(coordinates: LayoutCoordinates, corner: Dp) {
        miniCoords = coordinates
        miniCorner = corner
    }

    fun releaseMini(coordinates: LayoutCoordinates) {
        if (miniCoords === coordinates) miniCoords = null
    }

    /** The mini cover as it is on screen right now, with every parent transform applied. */
    internal fun miniBounds(): Rect? = miniCoords?.takeIf { it.isAttached }?.boundsInRoot()

    private fun hasMini(): Boolean = miniCoords?.isAttached == true

    // ---- Player artwork ----------------------------------------------------------------------
    private var host: LayoutCoordinates? = null
    private var content: LayoutCoordinates? = null
    private var lastArt: LayoutCoordinates? = null
    private var lastArtCorner: Dp = 12.dp

    /** A recording of the player's artwork, drawn flying by the sheet. Null while no art is up. */
    internal var artLayer: GraphicsLayer? = null

    /** Where the artwork sits with the player fully open, in root coordinates. */
    internal var artRest: Rect = Rect.Zero
        private set
    internal var artCorner: Dp = 12.dp
        private set

    private var artPlaced by mutableStateOf(false)

    /** Set by the artwork while it can take part (the glass player turns it off in lyrics mode). */
    internal var artEnabled by mutableStateOf(true)

    /**
     * Whether the artwork can really fly this trip. When false the sheet falls back to the plain
     * slide + fade, so there is never a jump: no mini cover, no art on screen, art scrolled off.
     */
    internal val flightReady: Boolean get() = artPlaced && artEnabled

    /** 1 = player fully open, 0 = docked on the mini player. Set by the sheet state. */
    internal var progress: () -> Float = { 0f }

    // Derived, so readers hear about it when it flips, not on every frame of the trip. The
    // threshold sits above the sheet's own "visible" threshold: the cover must never be hidden
    // while the sheet (and the artwork that replaces it) is not composed.
    private val coversMiniState = derivedStateOf { flightReady && progress() > 0.003f }

    /** Whether the mini cover should stand aside because the player's artwork covers it. */
    val coversMini: Boolean get() = coversMiniState.value

    internal fun setHost(coordinates: LayoutCoordinates) {
        host = coordinates
        lastArt?.let { reportArt(it, lastArtCorner) }
    }

    internal fun setContent(coordinates: LayoutCoordinates) {
        content = coordinates
        lastArt?.let { reportArt(it, lastArtCorner) }
    }

    internal fun hostOrigin(): Offset = host?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero

    internal fun reportArt(art: LayoutCoordinates, corner: Dp) {
        lastArt = art
        lastArtCorner = corner
        val hostCoords = host?.takeIf { it.isAttached }
        val contentCoords = content?.takeIf { it.isAttached }
        if (hostCoords == null || contentCoords == null || !art.isAttached) {
            setPlaced(false)
            return
        }
        // Relative to the player's own content, so the sheet's slide (a layer transform above
        // the content) never leaks into where the artwork "rests".
        val local = contentCoords.localPositionOf(art, Offset.Zero)
        val size = art.size.toSize()
        val rect = Rect(hostCoords.positionInRoot() + local, size)
        artRest = rect
        artCorner = corner
        val rootHeight = art.findRootCoordinates().size.height.toFloat()
        val visible = size.width > 0f && rect.top >= -1f && rect.bottom <= rootHeight + 1f
        setPlaced(visible && hasMini())
    }

    private fun setPlaced(value: Boolean) {
        if (artPlaced != value) artPlaced = value
    }

    internal fun artLeft(layer: GraphicsLayer) {
        if (artLayer === layer) {
            artLayer = null
            lastArt = null
            setPlaced(false)
        }
    }
}

/** The [PlayerDock] around the player, if its host has a mini player to dock into. */
val LocalPlayerDock = staticCompositionLocalOf<PlayerDock?> { null }

/**
 * Put on the mini-player's cover. Reports where it is and fades it out (alpha 0, never removed
 * from layout) while the player's artwork is covering it.
 */
@Composable
fun Modifier.playerDockMiniArt(dock: PlayerDock?, corner: Dp): Modifier {
    if (dock == null) return this
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose { placed[0]?.let(dock::releaseMini) }
    }
    return this
        .onGloballyPositioned { coordinates ->
            placed[0] = coordinates
            dock.reportMini(coordinates, corner)
        }
        .graphicsLayer { alpha = if (dock.coversMini) 0f else 1f }
}

/**
 * Put on the player's main artwork (sized, before any scaling/shadow modifiers). Records its
 * pixels into a layer so the sheet can draw them flying between the player and the mini
 * cover, and stops drawing the original while that copy is in flight.
 *
 * [enabled] is read outside composition; return false while the artwork is not at its resting
 * place (for example when it has shrunk into the lyrics header).
 */
@Composable
fun Modifier.playerArtworkDock(corner: Dp, enabled: () -> Boolean = { true }): Modifier {
    val dock = LocalPlayerDock.current ?: return this
    val layer = rememberGraphicsLayer()
    DisposableEffect(dock, layer) {
        dock.artLayer = layer
        onDispose { dock.artLeft(layer) }
    }
    val latestEnabled by androidx.compose.runtime.rememberUpdatedState(enabled)
    LaunchedEffect(dock) {
        snapshotFlow { latestEnabled() }.collect { dock.artEnabled = it }
    }
    return this
        .onGloballyPositioned { dock.reportArt(it, corner) }
        .drawWithContent {
            // Always recorded, so the copy is current the moment a trip starts.
            layer.record { this@drawWithContent.drawContent() }
            val flying = dock.flightReady && dock.progress() < 1f
            if (!flying) drawLayer(layer)
        }
}
