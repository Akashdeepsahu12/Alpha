package com.couplefit.ui.veri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotMatrixGlyphTest {

    @Test
    fun `every digit is a 5x7 bitmap`() {
        for (c in '0'..'9') {
            val bits = glyphBits(c)
            assertEquals("digit $c", 35, bits.length)
            assertTrue("digit $c", bits.all { it == '0' || it == '1' })
        }
    }

    @Test
    fun `all ten digits are distinct`() {
        assertEquals(10, ('0'..'9').map(::glyphBits).toSet().size)
    }
}
