package com.couplefit.data.pairing

/**
 * The one gate every invite payload (deep link, QR, gallery image, NFC) passes through.
 * Strict on purpose: free text that merely contains six digits must never auto-redeem.
 */
object InviteCodes {

    private val bare = Regex("""\d{6}""")
    private val link = Regex("""(?:https://couplefit\.app/invite|couplefit://invite)(?:/(\d{6})/?|/?\?code=(\d{6}))""")

    fun parse(raw: String?): String? {
        val text = raw?.trim() ?: return null
        if (bare.matches(text)) return text
        val match = link.matchEntire(text) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2] }
    }
}
