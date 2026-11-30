package com.couplefit.domain.model

// Ids used before a real couple is linked (fresh install, demo data). They never exist in
// Firestore, so anything that reads or writes remote data must skip them.
const val PLACEHOLDER_COUPLE_ID = "couple_1"
const val PLACEHOLDER_PARTNER_ID = "partner_1"
