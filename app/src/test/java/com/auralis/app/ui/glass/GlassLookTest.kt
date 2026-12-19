package com.auralis.app.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassLookTest {
    @Test
    fun `defaults keep the built-in glass look`() {
        val look = GlassLook()
        assertEquals(1f, look.blurScale, 0f)
        assertEquals(1f, look.refractionScale, 0f)
        assertEquals(0f, look.dispersion, 0f)
        assertEquals(0f, look.frostAmount, 0f)
        assertEquals(45f, look.lightAngleDegrees, 0f)
    }

    @Test
    fun `sliders reach both ends`() {
        assertEquals(0f, GlassLook(blur = 0).blurScale, 0f)
        assertEquals(2f, GlassLook(blur = 100).blurScale, 0f)
        assertEquals(0f, GlassLook(refraction = 0).refractionScale, 0f)
        assertEquals(GlassLook.MAX_DISPERSION, GlassLook(rainbow = 100).dispersion, 0.0001f)
        assertEquals(1f, GlassLook(frost = 100).frostAmount, 0f)
        assertEquals(405f, GlassLook(light = 100).lightAngleDegrees, 0.01f)
    }

    @Test
    fun `out of range values are clamped and never reach the renderer`() {
        val wild = GlassLook(blur = -20, refraction = 900, rainbow = 400, frost = -1, light = 1000)
        assertEquals(0f, wild.blurScale, 0f)
        assertEquals(2f, wild.refractionScale, 0f)
        assertEquals(GlassLook.MAX_DISPERSION, wild.dispersion, 0.0001f)
        assertEquals(0f, wild.frostAmount, 0f)
        assertEquals(GlassLook(0, 100, 100, 0, 100), wild.coerced())
        assertTrue(wild.lightAngleDegrees <= 405.01f)
    }
}
