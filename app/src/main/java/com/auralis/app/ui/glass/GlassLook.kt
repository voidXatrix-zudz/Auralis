package com.auralis.app.ui.glass

import androidx.compose.runtime.Immutable

/**
 * The five liquid-glass controls from Settings > Appearance, in one immutable value.
 *
 * They mirror the controls of "real" liquid glass (as opposed to a plain CSS blur):
 *  - [blur]       how much the backdrop is softened; 50 = the built-in strength;
 *  - [refraction] how strongly the glass edge bends the light; 50 = the built-in lens;
 *  - [rainbow]    colour split (chromatic dispersion) along the bent edge; 0 = off;
 *  - [frost]      milky glass: extra blur, less colour, a white veil; 0 = clear;
 *  - [light]      turns the bright rim light around the glass; 0 = the built-in angle.
 *
 * Every default reproduces the look the app had before these controls existed (apart from the
 * Now Playing controls' old always-on rainbow edge, which is now the Rainbow slider).
 * All values are 0..100 and clamped wherever they are read.
 */
@Immutable
data class GlassLook(
    val blur: Int = DEFAULT_BLUR,
    val refraction: Int = DEFAULT_REFRACTION,
    val rainbow: Int = DEFAULT_RAINBOW,
    val frost: Int = DEFAULT_FROST,
    val light: Int = DEFAULT_LIGHT,
) {
    /** Multiplier on the tier's blur radius: 0 = sharp, 1 = built-in, 2 = double. */
    val blurScale: Float get() = blur.coerceIn(0, 100) / 50f

    /** Multiplier on the lens height and amount: 0 = no bending, 1 = built-in, 2 = double. */
    val refractionScale: Float get() = refraction.coerceIn(0, 100) / 50f

    /** Strength of the colour split in the shader; 0 switches the dispersion shader off. */
    val dispersion: Float get() = rainbow.coerceIn(0, 100) / 100f * MAX_DISPERSION

    /** 0..1 amount of frost. */
    val frostAmount: Float get() = frost.coerceIn(0, 100) / 100f

    /** Rim-light direction in degrees: the built-in 45 degrees plus up to one full turn. */
    val lightAngleDegrees: Float get() = BASE_LIGHT_ANGLE + light.coerceIn(0, 100) * 3.6f

    fun coerced(): GlassLook = GlassLook(
        blur = blur.coerceIn(0, 100),
        refraction = refraction.coerceIn(0, 100),
        rainbow = rainbow.coerceIn(0, 100),
        frost = frost.coerceIn(0, 100),
        light = light.coerceIn(0, 100),
    )

    companion object {
        const val DEFAULT_BLUR = 50
        const val DEFAULT_REFRACTION = 50
        const val DEFAULT_RAINBOW = 0
        const val DEFAULT_FROST = 0
        const val DEFAULT_LIGHT = 0

        /** Upper bound for any blur radius: the platform blur gets very costly beyond this. */
        const val MAX_BLUR_DP = 48f

        /** Dispersion shader strength at Rainbow = 100 (the library's own full strength is 1). */
        const val MAX_DISPERSION = 3f

        const val BASE_LIGHT_ANGLE = 45f

        /** At Frost = 100 the blur grows by this fraction. */
        const val FROST_EXTRA_BLUR = 0.6f

        /** At Frost = 100: brightness lift, contrast drop, colour drop, and the white veil's alpha. */
        const val FROST_BRIGHTNESS = 0.05f
        const val FROST_CONTRAST_DROP = 0.15f
        const val FROST_DESATURATION = 0.35f
        const val FROST_MILK_ALPHA = 0.26f
    }
}
