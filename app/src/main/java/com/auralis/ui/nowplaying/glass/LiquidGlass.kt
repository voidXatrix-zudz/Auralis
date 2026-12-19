package com.auralis.ui.nowplaying.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.auralis.app.ui.glass.GlassLook
import com.auralis.app.ui.glass.LocalGlassConfig
import com.auralis.app.ui.glass.LocalGlassDrag
import com.auralis.ui.nowplaying.glass.backdrop.BackdropEffectScope
import com.auralis.ui.nowplaying.glass.backdrop.backdrops.LayerBackdrop
import com.auralis.ui.nowplaying.glass.backdrop.backdrops.layerBackdrop
import com.auralis.ui.nowplaying.glass.backdrop.backdrops.rememberLayerBackdrop
import com.auralis.ui.nowplaying.glass.backdrop.drawBackdrop
import com.auralis.ui.nowplaying.glass.backdrop.effects.blur
import com.auralis.ui.nowplaying.glass.backdrop.effects.colorControls
import com.auralis.ui.nowplaying.glass.backdrop.effects.lens

/** Capability tiers documented in the port report. */
enum class LiquidGlassMode { SolidFallback, Frosted, Refractive }

/** Pure policy so API fallback boundaries can be verified without an Android device. */
fun liquidGlassModeForSdk(sdkInt: Int): LiquidGlassMode = when {
    sdkInt < 31 -> LiquidGlassMode.SolidFallback
    sdkInt < 33 -> LiquidGlassMode.Frosted
    else -> LiquidGlassMode.Refractive
}

/** Backdrop recorder for the scene underneath liquid-glass surfaces. */
@Composable
fun rememberLiquidBackdrop(): LayerBackdrop = rememberLayerBackdrop()

/** Record the decorated scene behind one or more glass surfaces. */
fun Modifier.recordLiquidBackdrop(backdrop: LayerBackdrop): Modifier = layerBackdrop(backdrop)

/**
 * Clean-room glass material based on REPORT §5.2, §5.5, and §5.6. This function does not use the
 * GPL-3.0 BitChord modifier. The copied Apache-2.0 backdrop engine provides the rendering API.
 */
@Composable
fun Modifier.liquidGlass(
    backdrop: LayerBackdrop,
    shape: CornerBasedShape,
): Modifier {
    val mode = liquidGlassModeForSdk(Build.VERSION.SDK_INT)
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val tint = if (lightSurface) Color(0xFFFAFAFA) else Color(0xFF121212)
    val edgeColor = Color.White.copy(alpha = EDGE_ALPHA)
    val shapeProvider = remember(shape) { { shape } }

    if (mode == LiquidGlassMode.SolidFallback) {
        // API 26–30 has no platform RenderEffect support; keep the glass surface visibly legible.
        return clip(shape)
            .background(tint, shape)
            .border(EDGE_WIDTH_DP.dp, edgeColor, shape)
    }

    val density = LocalDensity.current
    // The same five Settings > Appearance sliders drive this engine as the rest of the app's glass.
    val look = (LocalGlassDrag.current.value ?: LocalGlassConfig.current).look
    val frost = look.frostAmount
    val blurPx = with(density) {
        (BLUR_RADIUS_DP * look.blurScale * (1f + GlassLook.FROST_EXTRA_BLUR * frost))
            .coerceAtMost(GlassLook.MAX_BLUR_DP).dp.toPx() * RESOLUTION_SCALE
    }
    val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP * look.refractionScale).dp.toPx() * RESOLUTION_SCALE }
    val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP * look.refractionScale).dp.toPx() * RESOLUTION_SCALE }
    val effects: BackdropEffectScope.() -> Unit = {
        // BackdropEffectScope prepends each subsequent RenderEffect. This declaration order
        // therefore applies lens → blur → saturation, as specified in the report.
        colorControls(
            brightness = GlassLook.FROST_BRIGHTNESS * frost,
            contrast = 1f - GlassLook.FROST_CONTRAST_DROP * frost,
            saturation = SATURATION * (1f - GlassLook.FROST_DESATURATION * frost),
        )
        blur(blurPx)
        if (mode == LiquidGlassMode.Refractive) {
            lens(
                refractionHeight = lensHeightPx,
                refractionAmount = lensAmountPx,
                depthEffect = true,
                chromaticAberration = look.dispersion > 0f,
                dispersion = look.dispersion,
            )
        }
    }
    val surfaceTint = tint.copy(alpha = SURFACE_OPACITY)
    return drawBackdrop(
        backdrop = backdrop,
        shape = shapeProvider,
        effects = effects,
        highlight = null,
        shadow = null,
        onDrawSurface = {
            drawRect(surfaceTint)
            if (frost > 0f) drawRect(Color.White.copy(alpha = GlassLook.FROST_MILK_ALPHA * frost))
        },
        backdropScale = RESOLUTION_SCALE,
    ).border(EDGE_WIDTH_DP.dp, edgeColor, shape)
}

private const val BLUR_RADIUS_DP = 8f
private const val LENS_HEIGHT = 0.5f
private const val LENS_AMOUNT = 0.5f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.4f
private const val RESOLUTION_SCALE = 0.33f
private const val EDGE_WIDTH_DP = 0.5f
private const val EDGE_ALPHA = 0.10f
private const val SATURATION = 1.5f
