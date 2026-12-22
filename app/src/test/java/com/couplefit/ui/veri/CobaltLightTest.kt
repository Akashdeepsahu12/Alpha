package com.couplefit.ui.veri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CobaltLightTest {
    @Test
    fun loopHasNoJumpAtTheSeam() {
        for (row in 0..12) for (column in 0..8) {
            val x = column / 8f
            val y = row / 12f
            val start = cobaltLight(x, y, 0f)
            assertEquals(start, cobaltLight(x, y, 8f), 0.00001f)
            val incoming = start - cobaltLight(x, y, 7.99f)
            val outgoing = cobaltLight(x, y, 0.01f) - start
            assertEquals(incoming, outgoing, 0.002f)
        }
    }

    @Test
    fun openingWashAndTravellingHighlightFollowThePortraitReference() {
        assertTrue(cobaltLight(0f, 0.75f, 0f) > 0.7f)
        assertTrue(cobaltLight(1f, 0f, 0f) < 0.1f)
        assertTrue(cobaltLight(1f, 0.72f, 3.35f) > 0.75f)
        assertTrue(cobaltLight(1f, 0.72f, 4.7f) < 0.1f)
    }
}
