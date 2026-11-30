package com.couplefit.data.pairing

import com.google.zxing.common.BitMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AC-2: ZXing round trip on the JVM. android.graphics is stubbed in unit tests, so pixels go via BitMatrix. */
class QrCodesTest {

    private val inviteUrl = "https://couplefit.app/invite/482913"

    private fun BitMatrix.toArgb(ink: Int, paper: Int): IntArray =
        IntArray(width * height) { i -> if (get(i % width, i / width)) ink else paper }

    @Test
    fun `encoded invite link decodes back to the same link`() {
        val matrix = QrCodes.encode(inviteUrl, 512)
        val argb = matrix.toArgb(ink = 0xFF08080E.toInt(), paper = 0xFFFFFFFF.toInt())

        val decoded = QrCodes.decode(argb, matrix.width, matrix.height)

        assertEquals(inviteUrl, decoded)
        assertEquals("482913", InviteCodes.parse(decoded))
    }

    @Test
    fun `inverted QR still decodes`() {
        val matrix = QrCodes.encode(inviteUrl, 400)
        val argb = matrix.toArgb(ink = 0xFFFFFFFF.toInt(), paper = 0xFF08080E.toInt())

        assertEquals(inviteUrl, QrCodes.decode(argb, matrix.width, matrix.height))
    }

    @Test
    fun `encode keeps the requested size`() {
        val matrix = QrCodes.encode(inviteUrl, 1024)

        assertEquals(1024, matrix.width)
        assertEquals(1024, matrix.height)
    }

    @Test
    fun `blank image yields null`() {
        val size = 300
        val blank = IntArray(size * size) { 0xFFFFFFFF.toInt() }

        assertNull(QrCodes.decode(blank, size, size))
    }
}
