package com.couplefit.ui.veri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VeriMotionBlurTest {
    private val density = 2.625f // 420 dpi emulator

    @Test
    fun `blur is sized to the element within the 4 to 16 dp band`() {
        // 48dp chip: 12% is 5.76dp
        assertEquals(5.76f * density, VeriMotion.revealBlurPx(0f, 48f * density, density), 0.01f)
        // 20dp label: floor of 4dp
        assertEquals(4f * density, VeriMotion.revealBlurPx(0f, 20f * density, density), 0.01f)
        // 300dp card: cap of 16dp
        assertEquals(16f * density, VeriMotion.revealBlurPx(0f, 300f * density, density), 0.01f)
    }

    @Test
    fun `element is sharp by the time it is opaque`() {
        // Opacity completes at progress 0.625 (alpha = v * 1.6); blur must be under half a pixel there.
        assertTrue(VeriMotion.revealBlurPx(0.625f, 300f * density, density) < 0.5f)
        assertEquals(0f, VeriMotion.revealBlurPx(VeriMotion.REVEAL_SHARP_AT, 300f * density, density), 0f)
        assertNull(VeriMotion.revealBlurEffect(VeriMotion.revealBlurPx(0.69f, 48f * density, density)))
    }

    @Test
    fun `blur only ever decreases as the reveal progresses`() {
        var last = Float.MAX_VALUE
        for (i in 0..100) {
            val r = VeriMotion.revealBlurPx(i / 100f, 146f * density, density)
            assertTrue("blur rose at ${i}%", r <= last)
            last = r
        }
    }
}
