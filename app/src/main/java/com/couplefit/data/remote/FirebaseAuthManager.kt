package com.couplefit.data.remote

import android.content.Context
import android.content.pm.PackageManager
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.couplefit.BuildConfig
import com.couplefit.data.model.UserSession
import com.couplefit.domain.model.PLACEHOLDER_PARTNER_ID
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import com.couplefit.data.local.CoupleFitPreferencesDataStore
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val preferencesDataStore: CoupleFitPreferencesDataStore
) {
    private val authScope = CoroutineScope(Dispatchers.IO)
    private val credentialManager by lazy { CredentialManager.create(context) }
    private val sessionPrefs by lazy { context.getSharedPreferences("couplefit_session_cache", Context.MODE_PRIVATE) }

    companion object {
        // Default Web Client ID for Credential Manager Google Sign-In (Firebase project couplefit-6053a)
        const val DEFAULT_WEB_CLIENT_ID = "574898513514-3p2kef3mqbr6qmcgefb4dfmtfsd8ce0o.apps.googleusercontent.com"

        /**
         * Decodes and extracts date of birth / birthday claim from Google ID Token JWT payload.
         */
        fun extractBirthdayFromIdToken(idToken: String): String? {
            return try {
                val parts = idToken.split(".")
                if (parts.size >= 2) {
                    val tokenPayload = parts[1]
                    val decodedBytes = try {
                        java.util.Base64.getUrlDecoder().decode(tokenPayload)
                    } catch (_: Exception) {
                        try {
                            java.util.Base64.getDecoder().decode(tokenPayload)
                        } catch (_: Exception) {
                            android.util.Base64.decode(tokenPayload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)
                        }
                    }
                    val payloadString = String(decodedBytes, Charsets.UTF_8)
                    // Use regex claim matcher first for seamless JVM testing and Android runtime parsing
                    val regexMatch = Regex(""""(?:birthdate|birthday|dob|birth_date|birthDate|dateOfBirth)"\s*:\s*"([^"]+)"""")
                        .find(payloadString)?.groupValues?.get(1)
                    val raw = if (!regexMatch.isNullOrBlank()) {
                        regexMatch
                    } else {
                        try {
                            val json = org.json.JSONObject(payloadString)
                            when {
                                json.has("birthdate") -> json.optString("birthdate")
                                json.has("birthday") -> json.optString("birthday")
                                json.has("dob") -> json.optString("dob")
                                json.has("birth_date") -> json.optString("birth_date")
                                json.has("birthDate") -> json.optString("birthDate")
                                json.has("dateOfBirth") -> json.optString("dateOfBirth")
                                else -> null
                            }
                        } catch (_: Throwable) {
                            null
                        }
                    }

                    if (!raw.isNullOrBlank()) {
                        formatBirthday(raw)
                    } else null
                } else null
            } catch (e: Exception) {
                Timber.w(e, "Could not extract birthday from Google ID token JWT payload")
                null
            }
        }

        /**
         * Formats raw birthdate into standardized human-readable format (e.g., "June 14").
         */
        fun formatBirthday(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return trimmed
            return try {
                // Check month names like "June 14", "14 June", "September 28, 1998", "14th June 1995"
                val monthRegex = Regex("""(?i)\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b""")
                val mMatch = monthRegex.find(trimmed)
                if (mMatch != null) {
                    val monthStr = mMatch.value.lowercase()
                    val monthNum = when {
                        monthStr.startsWith("jan") -> 1
                        monthStr.startsWith("feb") -> 2
                        monthStr.startsWith("mar") -> 3
                        monthStr.startsWith("apr") -> 4
                        monthStr.startsWith("may") -> 5
                        monthStr.startsWith("jun") -> 6
                        monthStr.startsWith("jul") -> 7
                        monthStr.startsWith("aug") -> 8
                        monthStr.startsWith("sep") -> 9
                        monthStr.startsWith("oct") -> 10
                        monthStr.startsWith("nov") -> 11
                        monthStr.startsWith("dec") -> 12
                        else -> null
                    }
                    val dayMatch = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?\b""").find(trimmed)
                    val dayNum = dayMatch?.groupValues?.get(1)?.toIntOrNull()
                    if (monthNum != null && dayNum != null && dayNum in 1..31) {
                        val monthName = java.time.Month.of(monthNum).name.lowercase().replaceFirstChar { it.uppercase() }
                        return "$monthName $dayNum"
                    }
                }

                val normalized = trimmed.removePrefix("--")
                val parts = normalized.split("-", "/")
                when (parts.size) {
                    3 -> {
                        val (month, day) = if (parts[0].length == 4) {
                            // YYYY-MM-DD or YYYY-DD-MM
                            val p1 = parts[1].toInt()
                            val p2 = parts[2].toInt()
                            if (p1 in 1..12 && p2 in 1..31) Pair(p1, p2)
                            else if (p2 in 1..12 && p1 in 1..31) Pair(p2, p1)
                            else Pair(p1, p2)
                        } else if (parts[2].length == 4) {
                            // MM/DD/YYYY or DD-MM-YYYY
                            val p0 = parts[0].toInt()
                            val p1 = parts[1].toInt()
                            if (p0 > 12 && p1 in 1..12) Pair(p1, p0)
                            else if (p1 > 12 && p0 in 1..12) Pair(p0, p1)
                            else Pair(p0, p1)
                        } else {
                            val p0 = parts[0].toInt()
                            val p1 = parts[1].toInt()
                            Pair(p0, p1)
                        }
                        val monthName = java.time.Month.of(month).name.lowercase().replaceFirstChar { it.uppercase() }
                        "$monthName $day"
                    }
                    2 -> {
                        val p0 = parts[0].toInt()
                        val p1 = parts[1].toInt()
                        val (month, day) = if (p0 > 12 && p1 in 1..12) Pair(p1, p0)
                        else Pair(p0, p1)
                        val monthName = java.time.Month.of(month).name.lowercase().replaceFirstChar { it.uppercase() }
                        "$monthName $day"
                    }
                    else -> trimmed
                }
            } catch (e: Exception) {
                trimmed
            }
        }

        /**
         * Google answers an APK whose signing SHA-1 isn't registered for this package with
         * "[16] Account reauth failed" (raised as a cancellation) or "[28444] Developer console
         * is not set up correctly". Neither is the user backing out, so this returns what the
         * sign-in screen should say; null means a real cancel or an unrelated error. A bare
         * "[16]" is Play services' generic CANCELED code, so only the reauth text counts.
         */
        fun signingKeyRejectionMessage(errorMessage: String?, debugSigningSha1: String? = null): String? {
            val error = errorMessage ?: return null
            val rejected = error.contains("Account reauth failed", ignoreCase = true) ||
                error.contains("[28444]") ||
                error.contains("Developer console is not set up correctly", ignoreCase = true)
            if (!rejected) return null
            val message = "Google couldn't finish signing you in. Try again, or start as guest for now."
            return if (debugSigningSha1 == null) message
            else "$message\n\nDebug build: if this repeats, register signing SHA-1 $debugSigningSha1 " +
                "for com.couplefit in Firebase."
        }

        /**
         * Picks the couple and partner ids for a users/{uid} snapshot. A server snapshot or an
         * UNLINKED status is the truth, nulls included; cached ids only fill gaps in a
         * cache-sourced snapshot (cold start offline).
         */
        fun resolveLinkFields(
            remoteCouple: String?,
            remotePartner: String?,
            remoteStatus: String?,
            fromCache: Boolean,
            cachedCouple: String?,
            cachedPartner: String?
        ): Pair<String?, String?> {
            val couple = remoteCouple?.takeIf { it.isNotBlank() }
            val partner = remotePartner?.takeIf { it.isNotBlank() }
            if (remoteStatus == "UNLINKED" || !fromCache) return couple to partner
            return (couple ?: cachedCouple) to (partner ?: cachedPartner)
        }
    }

    fun extractBirthdayFromIdToken(idToken: String): String? = Companion.extractBirthdayFromIdToken(idToken)
    fun formatBirthday(raw: String): String = Companion.formatBirthday(raw)

    /**
     * Resolves the Web Client ID dynamically:
     * 1. Checks R.string.default_web_client_id (from strings.xml or google-services.json)
     * 2. Falls back to DEFAULT_WEB_CLIENT_ID
     */
    fun getEffectiveWebClientId(): String {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId != 0) {
            val resClientId = context.getString(resId).trim()
            if (resClientId.isNotBlank() && !resClientId.contains("couplefit-android")) {
                return resClientId
            }
        }
        return DEFAULT_WEB_CLIENT_ID
    }

    /**
     * Signs in with Google using modern Android Credential Manager and connects to Firebase Auth.
     * Uses GetSignInWithGoogleOption for explicit button clicks, and falls back gracefully with
     * clear diagnostic advice if credentials are unavailable.
     */
    suspend fun signInWithGoogle(
        activityContext: Context,
        webClientId: String? = null
    ): Result<UserSession> {
        val effectiveWebClientId = webClientId?.takeIf { it.isNotBlank() } ?: getEffectiveWebClientId()

        return try {
            // Android Credential Manager requires GetSignInWithGoogleOption to be the SOLE option in the request.
            // We first try GetSignInWithGoogleOption (the standard explicit button sign-in option).
            // If that fails on the device or older Play Services, we fall back to GetGoogleIdOption alone.
            val credential = try {
                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = effectiveWebClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val response = credentialManager.getCredential(activityContext, request)
                response.credential
            } catch (e: GetCredentialCancellationException) {
                throw e
            } catch (e: Exception) {
                // A rejected signing key fails every option alike; falling back would only hide why.
                if (signingKeyRejectionMessage(e.message) != null) throw e
                Timber.w(e, "GetSignInWithGoogleOption failed, falling back to GetGoogleIdOption")
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(effectiveWebClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val response = credentialManager.getCredential(activityContext, fallbackRequest)
                response.credential
            }

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken

                // Authenticate with Firebase Auth
                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = firebaseAuth.signInWithCredential(authCredential).await()
                val firebaseUser = authResult.user
                    ?: return Result.failure(IllegalStateException("Firebase user is null after sign in"))

                // Sync or retrieve user profile in Firestore with a timeout so network delays never block sign-in
                var coupleId: String? = null
                var partnerId: String? = null

                val extractedBirthday = extractBirthdayFromIdToken(idToken)
                    ?: credential.data.getString("birthdate")
                    ?: credential.data.getString("birthday")
                    ?: credential.data.getString("dob")
                    ?: credential.data.getString("birthDate")
                    ?: credential.data.getString("dateOfBirth")

                try {
                    withTimeoutOrNull(4000L) {
                        val userRef = firestore.collection("users").document(firebaseUser.uid)
                        val userDoc = userRef.get().await()

                        coupleId = userDoc.getString("coupleId")
                        partnerId = userDoc.getString("partnerId")

                        val profilePayload = mutableMapOf<String, Any>(
                            "uid" to firebaseUser.uid,
                            "displayName" to (firebaseUser.displayName ?: ""),
                            "email" to (firebaseUser.email ?: ""),
                            "photoUrl" to (firebaseUser.photoUrl?.toString() ?: ""),
                            "lastLoginAt" to System.currentTimeMillis()
                        )

                        if (!extractedBirthday.isNullOrBlank()) {
                            val formattedBday = formatBirthday(extractedBirthday)
                            profilePayload["birthday"] = formattedBday
                            profilePayload["birthdate"] = formattedBday
                            profilePayload["dob"] = formattedBday
                            preferencesDataStore.saveUserBirthday(formattedBday)
                            sessionPrefs.edit().putString("cached_user_birthday", formattedBday).apply()
                        } else {
                            val existingBday = userDoc.getString("birthday")
                                ?: userDoc.getString("birthdate")
                                ?: userDoc.getString("birthDate")
                                ?: userDoc.getString("dob")
                                ?: userDoc.getString("dateOfBirth")
                                ?: sessionPrefs.getString("cached_user_birthday", null)
                            if (!existingBday.isNullOrBlank()) {
                                val formatted = formatBirthday(existingBday)
                                preferencesDataStore.saveUserBirthday(formatted)
                                sessionPrefs.edit().putString("cached_user_birthday", formatted).apply()
                            }
                        }

                        userRef.set(profilePayload, SetOptions.merge()).await()
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Firestore user profile sync timed out or offline; proceeding with Firebase Auth session")
                }

                val session = UserSession(
                    uid = firebaseUser.uid,
                    displayName = firebaseUser.displayName ?: "",
                    email = firebaseUser.email ?: "",
                    photoUrl = firebaseUser.photoUrl?.toString(),
                    coupleId = coupleId,
                    partnerId = partnerId
                )

                Timber.d("Successfully signed in with Google: ${session.email}")
                Result.success(session)
            } else {
                Result.failure(IllegalArgumentException("Unsupported credential type: ${credential.type}"))
            }
        } catch (e: GetCredentialCancellationException) {
            val rejection = signingKeyRejectionMessage(e.message, debugSigningSha1())
            if (rejection != null) {
                Timber.e(e, "Google rejected sign-in; is this build's signing key registered in Firebase?")
                Result.failure(IllegalStateException(rejection, e))
            } else {
                Timber.i("Google Sign-In was cancelled by user")
                Result.failure(e)
            }
        } catch (e: NoCredentialException) {
            Timber.w(e, "No credentials available on device")
            Result.failure(
                IllegalStateException(
                    "No Google credentials available on this device. Ensure a Google account is logged into device Settings > Accounts and that Google Sign-in is enabled in Firebase Console. You can also tap 'Continue as Demo'.",
                    e
                )
            )
        } catch (e: GetCredentialException) {
            Timber.e(e, "CredentialManager exception during sign in")
            val msg = signingKeyRejectionMessage(e.message, debugSigningSha1())
                ?: if (e.message?.contains("no credential", ignoreCase = true) == true) {
                    "No Google credentials available on this device. Ensure a Google account is added to your device/emulator in Settings > Accounts, or tap 'Continue as Demo'."
                } else {
                    e.localizedMessage ?: "Google Sign-In failed. Please try again."
                }
            Result.failure(IllegalStateException(msg, e))
        } catch (e: Exception) {
            Timber.e(e, "General exception during sign in with Google")
            Result.failure(e)
        }
    }

    /** The APK's signing SHA-1, in debug builds only, so a rejection names the key to register. */
    private fun debugSigningSha1(): String? {
        if (!BuildConfig.DEBUG) return null
        return try {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()
                ?.let { cert ->
                    MessageDigest.getInstance("SHA-1").digest(cert.toByteArray())
                        .joinToString(":") { "%02X".format(it) }
                }
        } catch (e: Exception) {
            Timber.w(e, "Could not read the signing certificate")
            null
        }
    }

    /**
     * Development and testing sign-in bypassing Google Play Services OAuth setup.
     * Uses Firebase Anonymous Auth or mock UID so all features (pairing, syncing,
     * challenges, widgets) work seamlessly out of the box.
     */
    suspend fun signInAsGuestOrDemo(
        displayName: String = "Test User"
    ): Result<UserSession> {
        return try {
            val authResult = try {
                withTimeoutOrNull(4000L) {
                    firebaseAuth.signInAnonymously().await()
                }
            } catch (e: Exception) {
                Timber.w(e, "Firebase anonymous auth failed, falling back to local guest session")
                null
            }

            val uid = authResult?.user?.uid ?: "demo_user_${System.currentTimeMillis().toString().takeLast(6)}"
            val email = authResult?.user?.email ?: "demo@couplefit.app"

            var coupleId: String? = null
            var partnerId: String? = null
            var resolvedName = displayName

            try {
                withTimeoutOrNull(4000L) {
                    val userRef = firestore.collection("users").document(uid)
                    val userDoc = userRef.get().await()

                    coupleId = userDoc.getString("coupleId")
                    partnerId = userDoc.getString("partnerId")
                    resolvedName = userDoc.getString("displayName") ?: displayName

                    val profilePayload = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "displayName" to resolvedName,
                        "email" to (userDoc.getString("email") ?: email),
                        "photoUrl" to "",
                        "isDemo" to true,
                        "lastLoginAt" to System.currentTimeMillis()
                    )

                    userRef.set(profilePayload, SetOptions.merge()).await()
                }
            } catch (e: Exception) {
                Timber.w(e, "Firestore sync skipped for demo user")
            }

            val session = UserSession(
                uid = uid,
                displayName = resolvedName,
                email = email,
                photoUrl = null,
                coupleId = coupleId,
                partnerId = partnerId
            )

            Timber.d("Signed in as Demo User: $uid")
            Result.success(session)
        } catch (e: Exception) {
            Timber.e(e, "Error during guest/demo sign in")
            Result.failure(e)
        }
    }

    /**
     * Observes real-time authentication and user session state changes.
     */
    fun observeUserSession(): Flow<UserSession?> = callbackFlow {
        var firestoreListener: com.google.firebase.firestore.ListenerRegistration? = null
        val sessionPrefs = context.getSharedPreferences("couplefit_session_cache", Context.MODE_PRIVATE)

        val authListener = FirebaseAuth.AuthStateListener { auth ->
            val firebaseUser = auth.currentUser
            firestoreListener?.remove()
            firestoreListener = null

            if (firebaseUser == null) {
                trySend(null)
            } else {
                // Immediately emit base session pre-populated with locally cached couple linking state
                // to eliminate split-second routing flashes (CPX-01).
                val cachedCoupleId = sessionPrefs.getString("cached_couple_id", null)
                val cachedPartnerId = sessionPrefs.getString("cached_partner_id", null)
                val cachedDisplayName = sessionPrefs.getString("cached_display_name", null)
                val effectiveDisplayName = (firebaseUser.displayName ?: cachedDisplayName).orEmpty()

                trySend(
                    UserSession(
                        uid = firebaseUser.uid,
                        displayName = effectiveDisplayName,
                        email = firebaseUser.email ?: "",
                        photoUrl = firebaseUser.photoUrl?.toString(),
                        coupleId = cachedCoupleId,
                        partnerId = cachedPartnerId
                    )
                )

                // Then attach snapshot listener to get live coupleId and partnerId from Firestore
                firestoreListener = firestore.collection("users").document(firebaseUser.uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Timber.w(error, "Error listening to user doc in Firestore")
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            val remoteCoupleId = snapshot.getString("coupleId")
                            val remotePartnerId = snapshot.getString("partnerId")
                            val (effectiveCoupleId, effectivePartnerId) = resolveLinkFields(
                                remoteCouple = remoteCoupleId,
                                remotePartner = remotePartnerId,
                                remoteStatus = snapshot.getString("status"),
                                fromCache = snapshot.metadata.isFromCache,
                                cachedCouple = sessionPrefs.getString("cached_couple_id", null),
                                cachedPartner = sessionPrefs.getString("cached_partner_id", null)
                            )
                            val displayName = snapshot.getString("displayName") ?: firebaseUser.displayName ?: ""
                            val partnerName = snapshot.getString("partnerName")
                            val userBday = snapshot.getString("birthday")
                                ?: snapshot.getString("birthdate")
                                ?: snapshot.getString("birthDate")
                                ?: snapshot.getString("dob")
                                ?: snapshot.getString("dateOfBirth")
                                ?: snapshot.getString("bday")
                                ?: sessionPrefs.getString("cached_user_birthday", null)

                            // Persist latest state into local cache
                            sessionPrefs.edit().apply {
                                if (effectiveCoupleId == null) remove("cached_couple_id") else putString("cached_couple_id", effectiveCoupleId)
                                if (effectivePartnerId == null) remove("cached_partner_id") else putString("cached_partner_id", effectivePartnerId)
                                putString("cached_display_name", displayName)
                                if (!partnerName.isNullOrBlank()) putString("cached_partner_name", partnerName)
                                if (!userBday.isNullOrBlank()) putString("cached_user_birthday", userBday)
                                apply()
                            }

                            if (displayName.isNotBlank()) {
                                authScope.launch {
                                    preferencesDataStore.saveUserName(displayName)
                                }
                                if (snapshot.getString("displayName").isNullOrBlank()) {
                                    try {
                                        firestore.collection("users").document(firebaseUser.uid)
                                            .set(mapOf("displayName" to displayName), SetOptions.merge())
                                        if (!effectiveCoupleId.isNullOrBlank()) {
                                            firestore.collection("couples").document(effectiveCoupleId)
                                              .set(mapOf("memberNames" to mapOf(firebaseUser.uid to displayName)), SetOptions.merge())
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                            if (!userBday.isNullOrBlank()) {
                                val formattedUserBday = formatBirthday(userBday)
                                authScope.launch {
                                    preferencesDataStore.saveUserBirthday(formattedUserBday)
                                }
                                if (snapshot.getString("birthday").isNullOrBlank()) {
                                    try {
                                        firestore.collection("users").document(firebaseUser.uid)
                                            .set(
                                                mapOf(
                                                    "birthday" to formattedUserBday,
                                                    "birthdate" to formattedUserBday,
                                                    "dob" to formattedUserBday
                                                ),
                                                SetOptions.merge()
                                            )
                                        if (!effectiveCoupleId.isNullOrBlank()) {
                                            firestore.collection("couples").document(effectiveCoupleId)
                                                .set(mapOf("memberBirthdays" to mapOf(firebaseUser.uid to formattedUserBday)), SetOptions.merge())
                                        }
                                    } catch (_: Exception) {}
                                }
                            }

                            // If partnerId exists, resolve partner's authenticated profile, displayName and birthday
                            if (!effectivePartnerId.isNullOrBlank() && effectivePartnerId != PLACEHOLDER_PARTNER_ID) {
                                fun applyResolvedPartnerName(resolvedName: String) {
                                    if (resolvedName.isNotBlank() && resolvedName != "Partner") {
                                        sessionPrefs.edit().putString("cached_partner_name", resolvedName).apply()
                                        authScope.launch {
                                            preferencesDataStore.savePartnerName(resolvedName)
                                        }
                                        try {
                                            firestore.collection("users").document(firebaseUser.uid)
                                                .set(mapOf("partnerName" to resolvedName), SetOptions.merge())
                                            if (!effectiveCoupleId.isNullOrBlank()) {
                                                firestore.collection("couples").document(effectiveCoupleId)
                                                    .set(mapOf("memberNames" to mapOf(effectivePartnerId to resolvedName)), SetOptions.merge())
                                            }
                                        } catch (_: Exception) {}
                                    }
                                }

                                fun applyResolvedPartnerBirthday(rawBday: String) {
                                    val formatted = formatBirthday(rawBday)
                                    if (formatted.isNotBlank()) {
                                        sessionPrefs.edit().putString("cached_partner_birthday", formatted).apply()
                                        authScope.launch {
                                            preferencesDataStore.savePartnerBirthday(formatted)
                                        }
                                        try {
                                            if (!effectiveCoupleId.isNullOrBlank()) {
                                                firestore.collection("couples").document(effectiveCoupleId)
                                                    .set(mapOf("memberBirthdays" to mapOf(effectivePartnerId to formatted)), SetOptions.merge())
                                            }
                                        } catch (_: Exception) {}
                                    }
                                }

                                if (!partnerName.isNullOrBlank() && partnerName != "Partner") {
                                    applyResolvedPartnerName(partnerName)
                                }

                                firestore.collection("users").document(effectivePartnerId).get()
                                    .addOnSuccessListener { pDoc ->
                                        val pDisplayName = if (pDoc != null && pDoc.exists()) {
                                            pDoc.getString("displayName")
                                                ?: pDoc.getString("name")
                                                ?: pDoc.getString("userName")
                                                ?: pDoc.getString("email")?.substringBefore("@")?.replace(".", " ")?.replaceFirstChar { it.uppercase() }
                                        } else null

                                        if (!pDisplayName.isNullOrBlank() && pDisplayName != "Partner") {
                                            applyResolvedPartnerName(pDisplayName)
                                        } else if (!effectiveCoupleId.isNullOrBlank()) {
                                            firestore.collection("couples").document(effectiveCoupleId).get()
                                                .addOnSuccessListener { cDoc ->
                                                    val memberNames = cDoc?.get("memberNames") as? Map<*, *>
                                                    val fromCouple = memberNames?.get(effectivePartnerId) as? String
                                                    val finalName = fromCouple?.takeIf { it.isNotBlank() && it != "Partner" }
                                                        ?: partnerName?.takeIf { it.isNotBlank() && it != "Partner" }
                                                        ?: sessionPrefs.getString("cached_partner_name", null)?.takeIf { it.isNotBlank() && it != "Partner" }
                                                    if (finalName != null) {
                                                        applyResolvedPartnerName(finalName)
                                                    }
                                                }.addOnFailureListener {
                                                    val finalName = partnerName?.takeIf { it.isNotBlank() && it != "Partner" }
                                                        ?: sessionPrefs.getString("cached_partner_name", null)?.takeIf { it.isNotBlank() && it != "Partner" }
                                                    if (finalName != null) {
                                                        applyResolvedPartnerName(finalName)
                                                    }
                                                }
                                        } else {
                                            val finalName = partnerName?.takeIf { it.isNotBlank() && it != "Partner" }
                                                ?: sessionPrefs.getString("cached_partner_name", null)?.takeIf { it.isNotBlank() && it != "Partner" }
                                            if (finalName != null) {
                                                applyResolvedPartnerName(finalName)
                                            }
                                        }

                                        val pBday = if (pDoc != null && pDoc.exists()) {
                                            pDoc.getString("birthday")
                                                ?: pDoc.getString("birthdate")
                                                ?: pDoc.getString("birthDate")
                                                ?: pDoc.getString("dob")
                                                ?: pDoc.getString("dateOfBirth")
                                                ?: pDoc.getString("bday")
                                        } else null

                                        if (!pBday.isNullOrBlank()) {
                                            applyResolvedPartnerBirthday(pBday)
                                        } else if (!effectiveCoupleId.isNullOrBlank()) {
                                            firestore.collection("couples").document(effectiveCoupleId).get()
                                                .addOnSuccessListener { cDoc ->
                                                    val memberBirthdays = cDoc?.get("memberBirthdays") as? Map<*, *>
                                                    val fromCouple = memberBirthdays?.get(effectivePartnerId) as? String
                                                    val finalBday = fromCouple?.takeIf { it.isNotBlank() }
                                                        ?: snapshot.getString("partnerBirthday")?.takeIf { it.isNotBlank() }
                                                        ?: sessionPrefs.getString("cached_partner_birthday", null)?.takeIf { it.isNotBlank() }
                                                    if (finalBday != null) {
                                                        applyResolvedPartnerBirthday(finalBday)
                                                    }
                                                }.addOnFailureListener {
                                                    val fallbackBday = snapshot.getString("partnerBirthday")?.takeIf { it.isNotBlank() }
                                                        ?: sessionPrefs.getString("cached_partner_birthday", null)?.takeIf { it.isNotBlank() }
                                                    if (fallbackBday != null) {
                                                        applyResolvedPartnerBirthday(fallbackBday)
                                                    }
                                                }
                                        } else {
                                            val fallbackBday = snapshot.getString("partnerBirthday")?.takeIf { it.isNotBlank() }
                                                ?: sessionPrefs.getString("cached_partner_birthday", null)?.takeIf { it.isNotBlank() }
                                            if (fallbackBday != null) {
                                                applyResolvedPartnerBirthday(fallbackBday)
                                            }
                                        }
                                    }.addOnFailureListener {
                                        val finalName = partnerName?.takeIf { it.isNotBlank() && it != "Partner" }
                                            ?: sessionPrefs.getString("cached_partner_name", null)?.takeIf { it.isNotBlank() && it != "Partner" }
                                        if (finalName != null) {
                                            applyResolvedPartnerName(finalName)
                                        }
                                        val fallbackBday = snapshot.getString("partnerBirthday")?.takeIf { it.isNotBlank() }
                                            ?: sessionPrefs.getString("cached_partner_birthday", null)?.takeIf { it.isNotBlank() }
                                        if (fallbackBday != null) {
                                            applyResolvedPartnerBirthday(fallbackBday)
                                        }
                                    }
                            }

                            trySend(
                                UserSession(
                                    uid = firebaseUser.uid,
                                    displayName = displayName,
                                    email = snapshot.getString("email") ?: firebaseUser.email ?: "",
                                    photoUrl = snapshot.getString("photoUrl") ?: firebaseUser.photoUrl?.toString(),
                                    coupleId = effectiveCoupleId,
                                    partnerId = effectivePartnerId
                                )
                            )
                        }
                    }
            }
        }

        firebaseAuth.addAuthStateListener(authListener)
        awaitClose {
            firestoreListener?.remove()
            firebaseAuth.removeAuthStateListener(authListener)
        }
    }

    fun getCurrentSession(): UserSession? {
        val firebaseUser = firebaseAuth.currentUser ?: return null
        val sessionPrefs = context.getSharedPreferences("couplefit_session_cache", Context.MODE_PRIVATE)
        return UserSession(
            uid = firebaseUser.uid,
            displayName = firebaseUser.displayName ?: sessionPrefs.getString("cached_display_name", "") ?: "",
            email = firebaseUser.email ?: "",
            photoUrl = firebaseUser.photoUrl?.toString(),
            coupleId = sessionPrefs.getString("cached_couple_id", null),
            partnerId = sessionPrefs.getString("cached_partner_id", null)
        )
    }

    /** Drops the cached link so getCurrentSession() reads unlinked before the snapshot lands. */
    fun clearCachedLink() {
        // The ex-partner's name and birthday go too, so they never show on the next link.
        sessionPrefs.edit()
            .remove("cached_couple_id").remove("cached_partner_id")
            .remove("cached_partner_name").remove("cached_partner_birthday")
            .apply()
    }

    fun signOut() {
        try {
            val sessionPrefs = context.getSharedPreferences("couplefit_session_cache", Context.MODE_PRIVATE)
            sessionPrefs.edit().clear().apply()
            firebaseAuth.signOut()
            Timber.d("User signed out and session cache cleared")
        } catch (e: Exception) {
            Timber.e(e, "Error signing out")
        }
    }
}
