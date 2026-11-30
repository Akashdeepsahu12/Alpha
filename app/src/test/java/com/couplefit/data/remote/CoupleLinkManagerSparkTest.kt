package com.couplefit.data.remote

import com.google.firebase.functions.FirebaseFunctionsException
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Spark-plan detection and pairing error copy. A bare 404 from a callable means the function is
 * not deployed and the in-app pairing path takes over; any server-side HttpsError (a deployed
 * function rejecting the request) must surface its own message and never trigger the fallback.
 */
class CoupleLinkManagerSparkTest {

    private fun fx(code: FirebaseFunctionsException.Code, message: String?): FirebaseFunctionsException =
        mockk {
            every { this@mockk.code } returns code
            every { this@mockk.message } returns message
            every { cause } returns null
            every { localizedMessage } returns message
        }

    @Test
    fun `bare NOT_FOUND means the function is not deployed`() {
        assertTrue(CoupleLinkManager.isUndeployed(fx(FirebaseFunctionsException.Code.NOT_FOUND, "NOT_FOUND")))
        assertTrue(CoupleLinkManager.isUndeployed(fx(FirebaseFunctionsException.Code.NOT_FOUND, null)))
        assertTrue(CoupleLinkManager.isUndeployed(fx(FirebaseFunctionsException.Code.NOT_FOUND, "<html>404</html>")))
    }

    @Test
    fun `server errors never trigger the in-app fallback`() {
        assertFalse(CoupleLinkManager.isUndeployed(fx(FirebaseFunctionsException.Code.NOT_FOUND, "Invalid invite code.")))
        assertFalse(CoupleLinkManager.isUndeployed(fx(FirebaseFunctionsException.Code.UNAVAILABLE, "UNAVAILABLE")))
        assertFalse(CoupleLinkManager.isUndeployed(IllegalStateException("boom")))
    }

    @Test
    fun `server messages pass through verbatim`() {
        val expired = fx(FirebaseFunctionsException.Code.FAILED_PRECONDITION, "This invite code has expired. Please ask your partner to generate a new invite.")
        assertEquals(
            "This invite code has expired. Please ask your partner to generate a new invite.",
            CoupleLinkManager.describePairingFailure(expired)
        )
    }

    @Test
    fun `an UNLINKED couple with 2 members is not reported as linked`() {
        val members = listOf("uid_me", "uid_partner")
        assertEquals(null, CoupleLinkManager.linkedPartner("UNLINKED", members, "uid_me"))
        assertEquals(null, CoupleLinkManager.linkedPartner(null, members, "uid_me"))
        assertEquals("uid_partner", CoupleLinkManager.linkedPartner("LINKED", members, "uid_me"))
    }

    @Test
    fun `in-app refusals surface their own message even when wrapped`() {
        val refused = CoupleLinkManager.PairingRefused("This code has expired. Ask your partner for a new one.")
        assertEquals(refused.message, CoupleLinkManager.describePairingFailure(refused))
        assertEquals(refused.message, CoupleLinkManager.describePairingFailure(RuntimeException("tx failed", refused)))
    }
}
