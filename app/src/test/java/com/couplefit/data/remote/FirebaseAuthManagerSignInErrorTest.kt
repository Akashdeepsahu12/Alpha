package com.couplefit.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** AUTH-SHA-01: Google rejecting the app's signing key must not read as the user cancelling. */
class FirebaseAuthManagerSignInErrorTest {

    private fun message(error: String?, sha1: String? = null) =
        FirebaseAuthManager.signingKeyRejectionMessage(error, sha1)

    @Test
    fun `16 account reauth failure is a signing key rejection`() {
        assertNotNull(message("[16] Account reauth failed."))
    }

    @Test
    fun `28444 developer console error is a signing key rejection`() {
        assertNotNull(message("[28444] Developer console is not set up correctly."))
    }

    @Test
    fun `developer console text without the code is still a rejection`() {
        assertNotNull(message("developer console is NOT set up correctly"))
    }

    @Test
    fun `user dismissing the sheet stays a cancel`() {
        assertNull(message("activity is cancelled by the user."))
        assertNull(message(null))
    }

    @Test
    fun `a bare status 16 cancel without the reauth text stays a cancel`() {
        // 16 is Play services' generic CANCELED code; only the reauth failure points at the key.
        assertNull(message("[16] Cancelled by user."))
    }

    @Test
    fun `debug builds name the SHA-1 to register`() {
        val text = message("[16] Account reauth failed.", "20:8A:B7:7F")!!
        assertTrue(text.contains("20:8A:B7:7F"))
    }

    @Test
    fun `release builds never show a fingerprint`() {
        val text = message("[16] Account reauth failed.")!!
        assertFalse(text.contains("SHA-1"))
        assertFalse(text.contains("Debug build"))
    }
}
