package com.auralis.ui.nowplaying.glass

import org.junit.Assert.assertEquals
import org.junit.Test

class LiquidGlassPolicyTest {
    @Test
    fun api30UsesSolidTintFallback() {
        assertEquals(LiquidGlassMode.SolidFallback, liquidGlassModeForSdk(30))
    }

    @Test
    fun api31And32UseBlurredGlassWithoutAgsl() {
        assertEquals(LiquidGlassMode.Frosted, liquidGlassModeForSdk(31))
        assertEquals(LiquidGlassMode.Frosted, liquidGlassModeForSdk(32))
    }

    @Test
    fun api33AndNewerUseRefractiveGlass() {
        assertEquals(LiquidGlassMode.Refractive, liquidGlassModeForSdk(33))
        assertEquals(LiquidGlassMode.Refractive, liquidGlassModeForSdk(35))
    }
}
