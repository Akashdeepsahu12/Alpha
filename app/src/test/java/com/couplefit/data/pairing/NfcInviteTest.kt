package com.couplefit.data.pairing

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** AC-3: the HCE protocol, which cannot be exercised on the emulator. */
class NfcInviteTest {

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private val swOk = bytes(0x90, 0x00)
    private val swNotFound = bytes(0x6A, 0x82)
    private val swUnsupported = bytes(0x6D, 0x00)

    @Before
    @After
    fun resetProcessState() {
        NfcInvite.activeCode = null
        NfcInvite.servedAt = 0L
    }

    @Test
    fun `APDUs match the wire format`() {
        val aid = bytes(0xF0, 0x43, 0x4F, 0x55, 0x50, 0x4C, 0x45, 0x46, 0x49, 0x54)
        assertArrayEquals(aid, NfcInvite.AID)
        assertArrayEquals(bytes(0x00, 0xA4, 0x04, 0x00, 0x0A) + aid + bytes(0x00), NfcInvite.selectApdu())
        assertArrayEquals(bytes(0x80, 0x10, 0x00, 0x00, 0x01, 0x00), NfcInvite.resultApdu(true))
        assertArrayEquals(bytes(0x80, 0x10, 0x00, 0x00, 0x01, 0x01), NfcInvite.resultApdu(false))
    }

    @Test
    fun `SELECT with an active code serves the digits`() {
        val (response, event) = NfcInvite.respond(NfcInvite.selectApdu(), "123456")

        assertArrayEquals("123456".toByteArray(Charsets.US_ASCII) + swOk, response)
        assertEquals(NfcInviteEvent.Served, event)
        assertEquals("123456", NfcInvite.parseCodeResponse(response))
    }

    @Test
    fun `SELECT without Le is still a SELECT`() {
        val noLe = NfcInvite.selectApdu().copyOf(NfcInvite.selectApdu().size - 1)

        assertEquals(NfcInviteEvent.Served, NfcInvite.respond(noLe, "123456").second)
    }

    @Test
    fun `SELECT without a valid code answers file not found`() {
        for (code in listOf(null, "", "12345", "1234567", "12a456")) {
            val (response, event) = NfcInvite.respond(NfcInvite.selectApdu(), code)
            assertArrayEquals(swNotFound, response)
            assertNull(event)
        }
    }

    @Test
    fun `result APDU is acknowledged and reported`() {
        val ok = NfcInvite.respond(NfcInvite.resultApdu(true), null)
        val failed = NfcInvite.respond(NfcInvite.resultApdu(false), null)

        assertArrayEquals(swOk, ok.first)
        assertEquals(NfcInviteEvent.Result(ok = true), ok.second)
        assertArrayEquals(swOk, failed.first)
        assertEquals(NfcInviteEvent.Result(ok = false), failed.second)
    }

    @Test
    fun `garbage and short APDUs answer 6D00 without throwing`() {
        val wrongAid = NfcInvite.selectApdu().also { it[6] = 0x00 }
        val garbage = listOf(
            ByteArray(0),
            bytes(0x00),
            bytes(0x00, 0xA4),
            bytes(0x00, 0xA4, 0x04, 0x00, 0x0A),
            bytes(0x00, 0xA4, 0x04, 0x00, 0x0A, 0xF0, 0x43),
            wrongAid,
            NfcInvite.selectApdu() + bytes(0x00),
            bytes(0x80, 0x10, 0x00, 0x00, 0x01),
            bytes(0x80, 0x10, 0x00, 0x00, 0x01, 0x02),
            bytes(0x80, 0x10, 0x00, 0x00, 0x01, 0x00, 0x00),
            ByteArray(300) { it.toByte() }
        )
        for (apdu in garbage) {
            val (response, event) = NfcInvite.respond(apdu, "123456")
            assertArrayEquals(swUnsupported, response)
            assertNull(event)
        }
    }

    @Test
    fun `parseCodeResponse rejects malformed responses`() {
        val digits = "123456".toByteArray(Charsets.US_ASCII)
        assertEquals("123456", NfcInvite.parseCodeResponse(digits + swOk))
        assertNull(NfcInvite.parseCodeResponse(ByteArray(0)))
        assertNull(NfcInvite.parseCodeResponse(swNotFound))
        assertNull(NfcInvite.parseCodeResponse(swOk))
        assertNull(NfcInvite.parseCodeResponse(digits + swNotFound))
        assertNull(NfcInvite.parseCodeResponse("12345".toByteArray(Charsets.US_ASCII) + swOk))
        assertNull(NfcInvite.parseCodeResponse("1234567".toByteArray(Charsets.US_ASCII) + swOk))
        assertNull(NfcInvite.parseCodeResponse("12a456".toByteArray(Charsets.US_ASCII) + swOk))
        assertNull(NfcInvite.parseCodeResponse(digits))
    }

    @Test
    fun `served window is 60 seconds`() {
        assertFalse(NfcInvite.servedRecently(now = 1_000L))

        NfcInvite.servedAt = 1_000L

        assertTrue(NfcInvite.servedRecently(now = 1_000L))
        assertTrue(NfcInvite.servedRecently(now = 61_000L))
        assertFalse(NfcInvite.servedRecently(now = 61_001L))
    }

    @Test
    fun `forgetServe closes the window so a later QR link is not treated as a tap`() {
        NfcInvite.servedAt = 1_000L

        NfcInvite.forgetServe()

        assertFalse(NfcInvite.servedRecently(now = 1_000L))
    }

    @Test
    fun `handle serves the active code and emits Served then Result`() = runTest {
        NfcInvite.activeCode = "246810"
        NfcInvite.events.test {
            val response = NfcInvite.handle(NfcInvite.selectApdu())
            assertEquals("246810", NfcInvite.parseCodeResponse(response))
            assertEquals(NfcInviteEvent.Served, awaitItem())
            assertTrue(NfcInvite.servedRecently())

            assertArrayEquals(swOk, NfcInvite.handle(NfcInvite.resultApdu(true)))
            assertEquals(NfcInviteEvent.Result(ok = true), awaitItem())
        }
    }

    @Test
    fun `handle drops a Result when nothing was served recently`() = runTest {
        NfcInvite.events.test {
            assertArrayEquals(swOk, NfcInvite.handle(NfcInvite.resultApdu(false)))
            expectNoEvents()

            NfcInvite.servedAt = System.currentTimeMillis() - 61_000L
            NfcInvite.handle(NfcInvite.resultApdu(true))
            expectNoEvents()
        }
    }

    @Test
    fun `handle without an active code answers file not found and emits nothing`() = runTest {
        NfcInvite.events.test {
            assertArrayEquals(swNotFound, NfcInvite.handle(NfcInvite.selectApdu()))
            expectNoEvents()
            assertFalse(NfcInvite.servedRecently())
        }
    }
}
