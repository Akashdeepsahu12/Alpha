package com.couplefit.domain.model

/**
 * Neutral label shown when a linked partner has not shared a name.
 * It is a display fallback only and is never saved as the partner's name.
 */
const val PARTNER_FALLBACK_NAME = "Partner"

/**
 * The first word of a display name, for short labels ("Waiting for Sam", "Slide to cheer Sam").
 * Trims first so a name with leading spaces never yields an empty label.
 */
fun firstNameOf(name: String, fallback: String = PARTNER_FALLBACK_NAME): String =
    name.trim().ifBlank { fallback }.substringBefore(' ')

/**
 * Picks the partner's display name from their profile document fields, or null when they have
 * not shared one. The email local part is used as a last resort because the partner chose it.
 */
fun resolvePartnerDisplayName(profile: Map<String, Any?>): String? {
    val explicit = listOf("displayName", "name", "userName").firstNotNullOfOrNull { key ->
        (profile[key] as? String)?.trim()?.takeIf { it.isNotEmpty() && it != PARTNER_FALLBACK_NAME }
    }
    if (explicit != null) return explicit
    return (profile["email"] as? String)
        ?.substringBefore("@")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.replace(".", " ")
        ?.replaceFirstChar { it.uppercase() }
}
