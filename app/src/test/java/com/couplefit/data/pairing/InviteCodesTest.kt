package com.couplefit.data.pairing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** AC-1: every pairing path funnels through this parser, so anything loose here auto-redeems junk. */
class InviteCodesTest {

    @Test
    fun `bare six digits are accepted after trimming`() {
        assertEquals("123456", InviteCodes.parse("123456"))
        assertEquals("042042", InviteCodes.parse("  042042\n"))
    }

    @Test
    fun `app link path form is accepted with or without trailing slash`() {
        assertEquals("123456", InviteCodes.parse("https://couplefit.app/invite/123456"))
        assertEquals("123456", InviteCodes.parse("https://couplefit.app/invite/123456/"))
    }

    @Test
    fun `custom scheme path form is accepted with or without trailing slash`() {
        assertEquals("654321", InviteCodes.parse("couplefit://invite/654321"))
        assertEquals("654321", InviteCodes.parse("couplefit://invite/654321/"))
    }

    @Test
    fun `query form is accepted on both link shapes`() {
        assertEquals("111222", InviteCodes.parse("https://couplefit.app/invite?code=111222"))
        assertEquals("111222", InviteCodes.parse("couplefit://invite?code=111222"))
    }

    @Test
    fun `wrong digit counts are rejected`() {
        assertNull(InviteCodes.parse("12345"))
        assertNull(InviteCodes.parse("1234567"))
        assertNull(InviteCodes.parse("https://couplefit.app/invite/12345"))
        assertNull(InviteCodes.parse("https://couplefit.app/invite/1234567"))
        assertNull(InviteCodes.parse("couplefit://invite?code=1234567"))
    }

    @Test
    fun `other hosts and schemes are rejected`() {
        assertNull(InviteCodes.parse("https://evil.example/invite/123456"))
        assertNull(InviteCodes.parse("https://couplefit.app.evil.example/invite/123456"))
        assertNull(InviteCodes.parse("http://couplefit.app/invite/123456"))
        assertNull(InviteCodes.parse("https://couplefit.app/other/123456"))
        assertNull(InviteCodes.parse("otherapp://invite/123456"))
    }

    @Test
    fun `free text that merely contains digits is rejected`() {
        assertNull(InviteCodes.parse("Your code is 123456"))
        assertNull(InviteCodes.parse("123456 call me"))
        assertNull(InviteCodes.parse("12 34 56"))
        assertNull(InviteCodes.parse("https://couplefit.app/invite/123456?code=654321"))
        assertNull(InviteCodes.parse("https://couplefit.app/invite?code=123456&next=evil"))
    }

    @Test
    fun `null and blank are rejected`() {
        assertNull(InviteCodes.parse(null))
        assertNull(InviteCodes.parse(""))
        assertNull(InviteCodes.parse("   "))
    }
}
