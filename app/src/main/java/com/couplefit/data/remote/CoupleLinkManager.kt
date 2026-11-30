package com.couplefit.data.remote

import com.couplefit.data.model.InviteResult
import com.couplefit.data.model.RedeemResult
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoupleLinkManager @Inject constructor(
    private val functions: FirebaseFunctions,
    private val firestore: FirebaseFirestore? = null,
    private val firebaseAuth: FirebaseAuth? = null
) {
    private val effectiveFirestore: FirebaseFirestore
        get() = firestore ?: FirebaseFirestore.getInstance()

    private val effectiveAuth: FirebaseAuth
        get() = firebaseAuth ?: FirebaseAuth.getInstance()

    companion object {
        @Volatile
        var cachedInvite: InviteResult? = null

        /** Cold starts can take several seconds; the SDK default (70 s) is too long to hold a spinner. */
        internal const val PAIRING_CALL_TIMEOUT_MS = 30_000L

        private const val INVITE_TTL_MS = 24 * 60 * 60 * 1000L
        private const val MAX_CODE_ATTEMPTS = 5

        /**
         * Set after a callable answers with a bare 404: this Firebase project runs on the Spark
         * plan without Cloud Functions, so pairing runs in-app for the rest of the process.
         */
        @Volatile
        internal var functionsUndeployed = false

        private val secureRandom = java.security.SecureRandom()

        /**
         * The partner in a couple doc, only while it is LINKED: an UNLINKED couple keeps both
         * members. Both redeem paths write status and members in the same write.
         */
        internal fun linkedPartner(status: String?, members: Any?, myUid: String): String? {
            if (status != "LINKED") return null
            return (members as? List<*>)?.filterIsInstance<String>()?.firstOrNull { it != myUid && it.isNotBlank() }
        }

        /** A bare NOT_FOUND (no server message) means the function itself is not deployed. */
        internal fun isUndeployed(error: Throwable): Boolean {
            val fx = error as? FirebaseFunctionsException ?: return false
            if (fx.code != FirebaseFunctionsException.Code.NOT_FOUND) return false
            val msg = fx.message?.trim().orEmpty()
            return msg.isEmpty() || msg.equals("NOT_FOUND", ignoreCase = true) ||
                msg.equals("Not Found", ignoreCase = true) || msg.startsWith("<")
        }

        /**
         * Turns a pairing failure into words the person can act on. Server-side HttpsErrors carry
         * their own message ("This invite code has expired…"), which is passed through verbatim.
         */
        internal fun describePairingFailure(error: Throwable): String {
            if (error is TimeoutCancellationException) {
                return "The pairing service is taking too long to answer. Check your connection and try again."
            }
            pairingRefusal(error)?.let { return it.message ?: "Pairing failed." }
            (error as? FirebaseFirestoreException ?: error.cause as? FirebaseFirestoreException)?.let { fe ->
                return when (fe.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                        "That code can't be used: it may have expired or been used, or one of you is already paired."
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        "You're offline. Connect to the internet and try again."
                    else -> fe.localizedMessage ?: "Pairing failed. Please try again."
                }
            }
            val fx = error as? FirebaseFunctionsException
                ?: return error.localizedMessage ?: "Pairing failed. Please try again."
            val serverMessage = fx.message?.takeIf { it.isNotBlank() && it != fx.code.name }
            return when (fx.code) {
                FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Please sign in again before pairing."
                FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED ->
                    serverMessage ?: "Too many attempts. Wait a while before trying another code."
                FirebaseFunctionsException.Code.UNAVAILABLE,
                FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                    "We couldn't reach the pairing service. Check your connection and try again."
                FirebaseFunctionsException.Code.INTERNAL ->
                    "The pairing service hit an error. Please try again in a moment."
                else -> serverMessage ?: "Pairing failed. Please try again."
            }
        }

        private fun pairingRefusal(error: Throwable?): PairingRefused? {
            var e = error
            repeat(4) {
                val current = e ?: return null
                if (current is PairingRefused) return current
                e = current.cause
            }
            return null
        }
    }

    /** A precondition the person can fix (wrong code, expired code, already paired, …). */
    class PairingRefused(message: String) : IllegalStateException(message)

    /**
     * Creates a 6-digit invite. Uses the `createInvite` Cloud Function when it is deployed and
     * otherwise (Spark plan) the in-app transaction that firestore.rules validates write by write.
     */
    suspend fun createInvite(): Result<InviteResult> {
        if (!functionsUndeployed) {
            try {
                val callResult = withTimeout(PAIRING_CALL_TIMEOUT_MS) {
                    functions.getHttpsCallable("createInvite").call().await()
                }
                val data = callResult.data as? Map<*, *>
                    ?: return Result.failure(IllegalStateException("The pairing service returned an empty response."))
                val inviteCode = (data["inviteCode"] as? String)?.filter { it.isDigit() }?.take(6).orEmpty()
                val coupleId = data["coupleId"] as? String ?: ""
                if (inviteCode.length != 6 || coupleId.isBlank()) {
                    return Result.failure(IllegalStateException("The pairing service returned an invalid invite."))
                }
                val inviteResult = InviteResult(
                    coupleId = coupleId,
                    inviteCode = inviteCode,
                    expiresAt = (data["expiresAt"] as? Number)?.toLong() ?: (System.currentTimeMillis() + INVITE_TTL_MS),
                    inviteUrl = data["inviteUrl"] as? String ?: "https://couplefit.app/invite/$inviteCode"
                )
                cachedInvite = inviteResult
                return Result.success(inviteResult)
            } catch (e: Exception) {
                if (!isUndeployed(e)) {
                    Timber.w(e, "createInvite failed")
                    return Result.failure(Exception(describePairingFailure(e), e))
                }
                functionsUndeployed = true
                Timber.i("createInvite is not deployed; pairing in-app (Spark plan)")
            }
        }
        return createInviteDirect()
    }

    /**
     * Spark-plan invite: one transaction writes the invite, an empty INVITING couple for the
     * caller and the caller's profile pointer, and retires the caller's older pending invites.
     */
    private suspend fun createInviteDirect(): Result<InviteResult> = try {
        val uid = effectiveAuth.currentUser?.uid
            ?: throw PairingRefused("Sign in before creating an invite.")
        val db = effectiveFirestore
        val stale = db.collection("invites")
            .whereEqualTo("createdBy", uid)
            .whereEqualTo("status", "PENDING")
            .get().await().documents

        var created: InviteResult? = null
        var attempts = 0
        while (created == null && attempts < MAX_CODE_ATTEMPTS) {
            attempts++
            val code = (100_000 + secureRandom.nextInt(900_000)).toString()
            val coupleId = "cpl_${System.currentTimeMillis()}_${uid.take(5)}"
            val expiresAt = System.currentTimeMillis() + INVITE_TTL_MS
            created = db.runTransaction<InviteResult?> { tx ->
                val inviteRef = db.collection("invites").document(code)
                if (tx.get(inviteRef).exists()) return@runTransaction null // code taken; draw another
                val staleCouples = stale.mapNotNull { it.getString("coupleId") }
                    .map { db.collection("couples").document(it) }
                    .filter { ref ->
                        val c = tx.get(ref)
                        c.exists() && c.getString("status") == "INVITING" && c.getString("createdBy") == uid
                    }
                stale.forEach {
                    tx.update(it.reference, mapOf("status" to "REPLACED", "replacedAt" to FieldValue.serverTimestamp()))
                }
                staleCouples.forEach {
                    tx.update(it, mapOf("status" to "CANCELLED", "updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.set(inviteRef, mapOf(
                    "code" to code,
                    "coupleId" to coupleId,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to Timestamp(java.util.Date(expiresAt)),
                    "status" to "PENDING"
                ))
                tx.set(db.collection("couples").document(coupleId), mapOf(
                    "id" to coupleId,
                    "members" to listOf(uid),
                    "status" to "INVITING",
                    "inviteCode" to code,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
                tx.set(db.collection("users").document(uid), mapOf(
                    "uid" to uid,
                    "coupleId" to coupleId,
                    "status" to "INVITING",
                    "updatedAt" to FieldValue.serverTimestamp()
                ), SetOptions.merge())
                InviteResult(
                    coupleId = coupleId,
                    inviteCode = code,
                    expiresAt = expiresAt,
                    inviteUrl = "https://couplefit.app/invite/$code"
                )
            }.await()
        }
        val invite = created ?: throw PairingRefused("Couldn't reserve a free code. Please try again.")
        cachedInvite = invite
        Timber.d("Created in-app invite for couple ${invite.coupleId}")
        Result.success(invite)
    } catch (e: Exception) {
        Timber.w(e, "createInviteDirect failed")
        val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        val message = if (denied) {
            "You're already paired. Unlink in Settings before creating a new invite."
        } else describePairingFailure(e)
        Result.failure(Exception(message, e))
    }

    /**
     * Redeems a 6-digit invite through the `redeemInvite` Cloud Function, or in-app on Spark.
     *
     * If the callable times out the server may still have linked the pair, so the caller's own
     * profile is checked before reporting failure.
     */
    suspend fun redeemInvite(code: String): Result<RedeemResult> {
        val sanitizedCode = code.filter { it.isDigit() }.take(6)
        if (sanitizedCode.length != 6) {
            return Result.failure(IllegalArgumentException("Invite code must be 6 digits."))
        }

        if (!functionsUndeployed) {
            try {
                val callResult = withTimeout(PAIRING_CALL_TIMEOUT_MS) {
                    functions.getHttpsCallable("redeemInvite").call(mapOf("code" to sanitizedCode)).await()
                }
                val data = callResult.data as? Map<*, *>
                    ?: return Result.failure(IllegalStateException("The pairing service returned an empty response."))
                val coupleId = data["coupleId"] as? String ?: ""
                val partnerId = data["partnerId"] as? String ?: ""
                if (coupleId.isBlank() || partnerId.isBlank()) {
                    return Result.failure(IllegalStateException("The pairing service returned an incomplete link."))
                }
                return Result.success(
                    RedeemResult(
                        success = data["success"] as? Boolean ?: true,
                        coupleId = coupleId,
                        partnerId = partnerId,
                        message = data["message"] as? String ?: "Successfully linked with your partner!"
                    )
                )
            } catch (e: Exception) {
                if (!isUndeployed(e)) {
                    Timber.w(e, "redeemInvite failed")
                    val transient = e is TimeoutCancellationException ||
                        (e as? FirebaseFunctionsException)?.code in setOf(
                            FirebaseFunctionsException.Code.UNAVAILABLE,
                            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED
                        )
                    if (transient) {
                        checkPartnerLinkStatus(coupleId = null, inviteCode = null).getOrNull()?.let { linked ->
                            return Result.success(
                                RedeemResult(success = true, coupleId = linked.first, partnerId = linked.second, message = "Successfully linked with your partner!")
                            )
                        }
                    }
                    return Result.failure(Exception(describePairingFailure(e), e))
                }
                functionsUndeployed = true
                Timber.i("redeemInvite is not deployed; pairing in-app (Spark plan)")
            }
        }
        return redeemInviteDirect(sanitizedCode)
    }

    /**
     * Spark-plan redemption. One transaction marks the invite REDEEMED, links the couple as
     * exactly [creator, me], points both profiles at each other and retires my own pending
     * invites. firestore.rules accept each of those writes only as part of this whole.
     */
    private suspend fun redeemInviteDirect(code: String): Result<RedeemResult> = try {
        val uid = effectiveAuth.currentUser?.uid
            ?: throw PairingRefused("Please sign in before connecting with your partner.")
        val db = effectiveFirestore
        val myPending = db.collection("invites")
            .whereEqualTo("createdBy", uid)
            .whereEqualTo("status", "PENDING")
            .get().await().documents
            .filter { it.id != code }

        val result = db.runTransaction<RedeemResult> { tx ->
            val inviteRef = db.collection("invites").document(code)
            val invite = tx.get(inviteRef)
            if (!invite.exists()) throw PairingRefused("That code doesn't match an invite. Check the 6 digits with your partner.")
            if (invite.getString("status") != "PENDING") throw PairingRefused("This code has already been used. Ask your partner for a new one.")
            val creator = invite.getString("createdBy")?.takeIf { it.isNotBlank() }
                ?: throw PairingRefused("This invite is incomplete. Ask your partner for a new one.")
            if (creator == uid) throw PairingRefused("That's your own code. Your partner enters it on their phone.")
            val expiresAt = invite.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
            if (expiresAt <= System.currentTimeMillis()) throw PairingRefused("This code has expired. Ask your partner for a new one.")
            val coupleId = invite.getString("coupleId")?.takeIf { it.isNotBlank() }
                ?: throw PairingRefused("This invite is incomplete. Ask your partner for a new one.")
            val meRef = db.collection("users").document(uid)
            if (!tx.get(meRef).getString("partnerId").isNullOrBlank()) {
                throw PairingRefused("You're already paired. Unlink in Settings first.")
            }
            val myStaleCouples = myPending.mapNotNull { it.getString("coupleId") }
                .map { db.collection("couples").document(it) }
                .filter { ref ->
                    val c = tx.get(ref)
                    c.exists() && c.getString("status") == "INVITING" && c.getString("createdBy") == uid
                }

            myPending.forEach {
                tx.update(it.reference, mapOf("status" to "REPLACED", "replacedAt" to FieldValue.serverTimestamp()))
            }
            myStaleCouples.forEach {
                tx.update(it, mapOf("status" to "CANCELLED", "updatedAt" to FieldValue.serverTimestamp()))
            }
            tx.update(inviteRef, mapOf(
                "status" to "REDEEMED",
                "redeemedBy" to uid,
                "redeemedAt" to FieldValue.serverTimestamp()
            ))
            tx.update(db.collection("couples").document(coupleId), mapOf(
                "members" to listOf(creator, uid),
                "status" to "LINKED",
                "linkedAt" to FieldValue.serverTimestamp()
            ))
            tx.set(meRef, mapOf(
                "uid" to uid,
                "coupleId" to coupleId,
                "partnerId" to creator,
                "status" to "LINKED",
                "updatedAt" to FieldValue.serverTimestamp()
            ), SetOptions.merge())
            tx.update(db.collection("users").document(creator), mapOf(
                "partnerId" to uid,
                "coupleId" to coupleId,
                "status" to "LINKED",
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            RedeemResult(success = true, coupleId = coupleId, partnerId = creator, message = "Linked with your partner.")
        }.await()
        Timber.d("Redeemed invite in-app; linked to couple ${result.coupleId}")
        Result.success(result)
    } catch (e: Exception) {
        Timber.w(e, "redeemInviteDirect failed")
        Result.failure(Exception(describePairingFailure(e), e))
    }

    /** Ends the couple link: the `unlinkCouple` Cloud Function, or in-app on Spark. */
    suspend fun unlinkCouple(): Result<Unit> {
        if (!functionsUndeployed) {
            try {
                functions.getHttpsCallable("unlinkCouple").call().await()
                Timber.d("Successfully unlinked couple")
                return Result.success(Unit)
            } catch (e: Exception) {
                if (!isUndeployed(e)) {
                    Timber.e(e, "Error unlinking couple")
                    return Result.failure(e)
                }
                functionsUndeployed = true
            }
        }
        return try {
            unlinkDirect()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "In-app unlink failed")
            Result.failure(e)
        }
    }

    /**
     * Spark-plan unlink in one batch: clear my pointers, clear my partner's pointer back to me,
     * close the couple (LINKED -> UNLINKED, or my unredeemed INVITING couple -> CANCELLED) and
     * retire my pending invites.
     */
    private suspend fun unlinkDirect() {
        val uid = effectiveAuth.currentUser?.uid ?: throw PairingRefused("Sign in to unlink.")
        val db = effectiveFirestore
        val meRef = db.collection("users").document(uid)
        val me = meRef.get().await()
        val coupleId = me.getString("coupleId")
        val partnerId = me.getString("partnerId")
        val coupleDoc = coupleId?.let {
            try { db.collection("couples").document(it).get().await() } catch (_: Exception) { null }
        }
        // Readable only while both profiles still point at each other.
        val partnerPointsBack = partnerId != null && try {
            db.collection("users").document(partnerId).get().await().getString("partnerId") == uid
        } catch (_: Exception) { false }
        val myPending = db.collection("invites")
            .whereEqualTo("createdBy", uid)
            .whereEqualTo("status", "PENDING")
            .get().await().documents

        val cleared = mapOf(
            "coupleId" to null,
            "partnerId" to null,
            "status" to "UNLINKED",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val batch = db.batch()
        batch.set(meRef, cleared, SetOptions.merge())
        if (partnerPointsBack && partnerId != null) batch.update(db.collection("users").document(partnerId), cleared)
        if (coupleDoc != null && coupleDoc.exists()) {
            val members = (coupleDoc.get("members") as? List<*>)?.filterIsInstance<String>().orEmpty()
            when {
                uid in members && coupleDoc.getString("status") == "LINKED" ->
                    batch.update(coupleDoc.reference, mapOf("status" to "UNLINKED", "unlinkedAt" to FieldValue.serverTimestamp()))
                coupleDoc.getString("createdBy") == uid && coupleDoc.getString("status") == "INVITING" ->
                    batch.update(coupleDoc.reference, mapOf("status" to "CANCELLED", "updatedAt" to FieldValue.serverTimestamp()))
            }
        }
        myPending.forEach {
            batch.update(it.reference, mapOf("status" to "REPLACED", "replacedAt" to FieldValue.serverTimestamp()))
        }
        batch.commit().await()
        cachedInvite = null
        Timber.d("Unlinked in-app (couple=$coupleId, partnerCleared=$partnerPointsBack)")
    }

    /**
     * Permanently erases the caller's Alpha data: the `deleteUserData` Cloud Function, or the
     * in-app equivalent on Spark.
     */
    suspend fun deleteUserData(): Result<Unit> {
        if (!functionsUndeployed) {
            try {
                functions.getHttpsCallable("deleteUserData").call().await()
                Timber.d("Successfully deleted user data from Firestore")
                return Result.success(Unit)
            } catch (e: Exception) {
                if (!isUndeployed(e)) {
                    Timber.e(e, "Error deleting user data")
                    return Result.failure(e)
                }
                functionsUndeployed = true
            }
        }
        return try {
            deleteUserDataDirect()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "In-app data deletion failed")
            Result.failure(e)
        }
    }

    /**
     * Spark-plan deletion. Shared health aggregates and nudges are removed first, while the
     * caller is still a linked member and allowed to query them; then the link is ended and the
     * invites, shared views and profile go.
     */
    private suspend fun deleteUserDataDirect() {
        val uid = effectiveAuth.currentUser?.uid ?: throw PairingRefused("Sign in to delete your data.")
        val db = effectiveFirestore
        val coupleId = db.collection("users").document(uid).get().await().getString("coupleId")
        if (!coupleId.isNullOrBlank()) {
            val couple = db.collection("couples").document(coupleId)
            try {
                deleteAll(couple.collection("daily").whereEqualTo("userId", uid).get().await().documents.map { it.reference })
            } catch (e: Exception) { Timber.w(e, "Could not remove shared daily docs") }
            try {
                deleteAll(couple.collection("nudges").whereEqualTo("senderUid", uid).get().await().documents.map { it.reference })
            } catch (e: Exception) { Timber.w(e, "Could not remove sent nudges") }
        }
        try { unlinkDirect() } catch (e: Exception) { Timber.w(e, "Unlink during deletion failed") }
        val userRef = db.collection("users").document(uid)
        deleteAll(db.collection("invites").whereEqualTo("createdBy", uid).get().await().documents.map { it.reference })
        deleteAll(userRef.collection("sharedView").get().await().documents.map { it.reference })
        userRef.delete().await()
        Timber.d("Deleted user data in-app")
    }

    private suspend fun deleteAll(refs: List<DocumentReference>) {
        refs.chunked(400).forEach { chunk ->
            val batch = effectiveFirestore.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    /**
     * Real-time multi-source listener observing partner pairing status.
     * Continuously monitors:
     * 1. couples/{coupleId}: status == "LINKED"
     * 2. invites/{inviteCode}: status == "REDEEMED" and redeemedBy
     * 3. users/{myUid}: partnerId != null
     */
    fun observePartnerLink(
        coupleId: String,
        inviteCode: String,
        currentUid: String? = null
    ): Flow<Pair<String, String>?> = callbackFlow {
        val myUid = currentUid?.takeIf { it.isNotBlank() } ?: effectiveAuth.currentUser?.uid ?: ""
        var inviteListener: ListenerRegistration? = null
        var coupleListener: ListenerRegistration? = null
        var userListener: ListenerRegistration? = null

        // 1. Observe couples/{coupleId}
        if (coupleId.isNotBlank()) {
            val coupleRef = effectiveFirestore.collection("couples").document(coupleId)
            coupleListener = coupleRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.w(error, "Error listening to couple doc $coupleId")
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val partnerId = linkedPartner(snapshot.getString("status"), snapshot.get("members"), myUid)
                    if (partnerId != null) {
                        Timber.d("Partner linked detected via couples/$coupleId: $partnerId")
                        trySend(Pair(coupleId, partnerId))
                    }
                }
            }
        }

        // 2. Observe invites/{inviteCode}
        if (inviteCode.isNotBlank()) {
            val inviteRef = effectiveFirestore.collection("invites").document(inviteCode)
            inviteListener = inviteRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.w(error, "Error listening to invite doc $inviteCode")
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val status = snapshot.getString("status")
                    val redeemedBy = snapshot.getString("redeemedBy")
                    val resolvedCoupleId = snapshot.getString("coupleId") ?: coupleId
                    if (status == "REDEEMED" && !redeemedBy.isNullOrBlank() && redeemedBy != myUid) {
                        Timber.d("Partner redeemed invite detected via invites/$inviteCode: $redeemedBy")
                        trySend(Pair(resolvedCoupleId, redeemedBy))
                    }
                }
            }
        }

        // 3. Observe users/{myUid}
        if (myUid.isNotBlank()) {
            val userRef = effectiveFirestore.collection("users").document(myUid)
            userListener = userRef.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.w(error, "Error listening to user doc $myUid")
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val partnerId = snapshot.getString("partnerId")
                    val resolvedCoupleId = snapshot.getString("coupleId") ?: coupleId
                    if (!partnerId.isNullOrBlank() && partnerId != myUid && !resolvedCoupleId.isNullOrBlank()) {
                        Timber.d("Partner linked detected via users/$myUid: $partnerId")
                        trySend(Pair(resolvedCoupleId, partnerId))
                    }
                }
            }
        }

        awaitClose {
            inviteListener?.remove()
            coupleListener?.remove()
            userListener?.remove()
        }
    }

    /**
     * Immediate one-shot query to check if partner has already redeemed the code.
     */
    suspend fun checkPartnerLinkStatus(
        coupleId: String?,
        inviteCode: String?,
        currentUid: String? = null
    ): Result<Pair<String, String>?> {
        return try {
            val myUid = currentUid?.takeIf { it.isNotBlank() } ?: effectiveAuth.currentUser?.uid ?: ""

            // 1. Check users/{myUid}
            if (myUid.isNotBlank()) {
                val userDoc = effectiveFirestore.collection("users").document(myUid).get().await()
                if (userDoc.exists()) {
                    val partnerId = userDoc.getString("partnerId")
                    val cplId = userDoc.getString("coupleId") ?: coupleId
                    if (!partnerId.isNullOrBlank() && partnerId != myUid && !cplId.isNullOrBlank()) {
                        return Result.success(Pair(cplId, partnerId))
                    }
                }
            }

            // 2. Check couples/{coupleId}
            if (!coupleId.isNullOrBlank()) {
                val coupleDoc = effectiveFirestore.collection("couples").document(coupleId).get().await()
                if (coupleDoc.exists()) {
                    val partnerId = linkedPartner(coupleDoc.getString("status"), coupleDoc.get("members"), myUid)
                    if (partnerId != null) {
                        return Result.success(Pair(coupleId, partnerId))
                    }
                }
            }

            // 3. Check invites/{inviteCode}
            if (!inviteCode.isNullOrBlank()) {
                val inviteDoc = effectiveFirestore.collection("invites").document(inviteCode).get().await()
                if (inviteDoc.exists()) {
                    val status = inviteDoc.getString("status")
                    val redeemedBy = inviteDoc.getString("redeemedBy")
                    val cplId = inviteDoc.getString("coupleId") ?: coupleId
                    if (status == "REDEEMED" && !redeemedBy.isNullOrBlank() && redeemedBy != myUid && !cplId.isNullOrBlank()) {
                        return Result.success(Pair(cplId, redeemedBy))
                    }
                }
            }

            Result.success(null)
        } catch (e: Exception) {
            Timber.w(e, "Error during checkPartnerLinkStatus")
            Result.failure(e)
        }
    }

    /**
     * Persists the linked coupleId and partnerId to users/{myUid} so both devices
     * are persistently and bidirectionally linked.
     */
    suspend fun persistPartnerLinkLocallyAndRemote(myUid: String, coupleId: String, partnerId: String) {
        if (myUid.isBlank() || coupleId.isBlank() || partnerId.isBlank()) return
        try {
            val userRef = effectiveFirestore.collection("users").document(myUid)
            userRef.set(
                mapOf(
                    "uid" to myUid,
                    "coupleId" to coupleId,
                    "partnerId" to partnerId,
                    "status" to "LINKED",
                    "updatedAt" to Timestamp.now()
                ),
                SetOptions.merge()
            ).await()
            Timber.d("Successfully persisted partner link to users/$myUid (coupleId: $coupleId, partnerId: $partnerId)")
        } catch (e: Exception) {
            Timber.w(e, "Failed to persist partner link to users/$myUid")
        }
    }
}

