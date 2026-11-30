package com.couplefit.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

/** PAIR-BH-01: an unlink on the server must beat the locally cached link. */
class FirebaseAuthManagerLinkResolverTest {

    private fun resolve(couple: String?, partner: String?, status: String?, fromCache: Boolean) =
        FirebaseAuthManager.resolveLinkFields(couple, partner, status, fromCache, "cached_couple", "cached_partner")

    @Test
    fun `unlinked server snapshot clears the link`() {
        assertEquals(null to null, resolve(null, null, "UNLINKED", fromCache = false))
        assertEquals(null to null, resolve(null, null, null, fromCache = false))
    }

    @Test
    fun `server snapshot with values wins`() {
        assertEquals("couple_1" to "uid_partner", resolve("couple_1", "uid_partner", "LINKED", fromCache = false))
    }

    @Test
    fun `cache snapshot with missing fields falls back to cached ids`() {
        assertEquals("cached_couple" to "cached_partner", resolve(null, "", null, fromCache = true))
    }

    @Test
    fun `cache snapshot with non-blank values wins over cached ids`() {
        assertEquals("couple_2" to "uid_new", resolve("couple_2", "uid_new", "LINKED", fromCache = true))
    }

    @Test
    fun `UNLINKED status from cache still clears the link`() {
        assertEquals(null to null, resolve(null, null, "UNLINKED", fromCache = true))
    }
}
