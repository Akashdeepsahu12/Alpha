package com.couplefit.ui.veri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VeriGlassTest {

    @Test
    fun `no baseline gives no percent`() {
        assertNull(percentChange(0, 500))
    }

    @Test
    fun `percent change is signed and rounded`() {
        assertEquals(25, percentChange(1000, 1250))
        assertEquals(-10, percentChange(1000, 900))
        assertEquals(33, percentChange(3, 4))
    }

    @Test
    fun `counts below 10k are grouped, above are compact`() {
        // "%,d" and "%.1f" follow the default locale, so compare against the same formatting.
        assertEquals(String.format("%,d", 8240L), compactCount(8240))
        assertEquals(String.format("%.1fk", 12.4), compactCount(12_400))
    }
}
