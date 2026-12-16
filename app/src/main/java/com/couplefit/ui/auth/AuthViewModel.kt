package com.couplefit.ui.auth

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.model.AuthFlowStep
import com.couplefit.data.model.InviteResult
import com.couplefit.data.model.PairingFeedback
import com.couplefit.data.model.UserSession
import com.couplefit.data.pairing.NfcInvite
import com.couplefit.data.remote.CoupleLinkManager
import com.couplefit.data.remote.FirebaseAuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class AuthUiState(
    val isLoading: Boolean = false,
    val currentStep: AuthFlowStep = AuthFlowStep.SignIn,
    val userSession: UserSession? = null,
    val activeInvite: InviteResult? = null,
    val enteredCode: String = "",
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val pairingFeedback: PairingFeedback? = null,
    /** The code came from a deep link and waits for the person's tap before it is redeemed. */
    val codeNeedsConfirmation: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authManager: FirebaseAuthManager,
    private val coupleLinkManager: CoupleLinkManager,
    private val preferencesDataStore: com.couplefit.data.local.CoupleFitPreferencesDataStore,
    private val partnerRepository: com.couplefit.domain.repository.PartnerRepository
) : ViewModel() {

    private val initialSession = authManager.getCurrentSession()
    private val _uiState = MutableStateFlow(
        AuthUiState(
            userSession = initialSession,
            currentStep = when {
                initialSession == null -> AuthFlowStep.SignIn
                initialSession.isLinked && initialSession.partnerId != null && initialSession.coupleId != null -> AuthFlowStep.Dashboard
                else -> AuthFlowStep.InvitePartner
            }
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    // Declared before init: on Main.immediate the session collector can complete a link inside init.
    private val nfcRedeemInFlight = AtomicBoolean(false)
    private val redeemInFlight = AtomicBoolean(false)
    // A failed code must not be retried on every later session emission.
    @Volatile private var lastRedeemAttemptCode: String? = null

    val userSession: StateFlow<UserSession?> = authManager.observeUserSession()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = initialSession
        )

    val customProfilePhotoUri: StateFlow<String?> = preferencesDataStore.customProfilePhotoUriFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val isSamsungConnected: StateFlow<Boolean> = preferencesDataStore.samsungHealthBridgeEnabledFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    fun updateProfilePhoto(uriString: String) {
        viewModelScope.launch {
            preferencesDataStore.saveCustomProfilePhotoUri(uriString)
            val uid = _uiState.value.userSession?.uid
            if (!uid.isNullOrBlank()) {
                try {
                    val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    firestore.collection("users").document(uid)
                        .set(mapOf("photoUrl" to uriString), com.google.firebase.firestore.SetOptions.merge())
                } catch (e: Exception) {
                    Timber.w(e, "Could not mirror custom photoUrl to Firestore")
                }
            }
        }
    }

    fun setSamsungHealthBridge(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setSamsungHealthBridgeEnabled(enabled)
        }
    }

    init {
        // Observe user session to automatically update flow step
        viewModelScope.launch {
            userSession.collect { session ->
                _uiState.value = _uiState.value.copy(userSession = session)
                if (session == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        currentStep = AuthFlowStep.SignIn
                    )
                } else if (session.isLinked && session.partnerId != null && session.coupleId != null) {
                    viewModelScope.launch {
                        preferencesDataStore.setLinkedConfirmationShown(true)
                    }
                    completeLink(session.coupleId, session.partnerId, viaNfc = linkedOverNfc())
                } else {
                    // Authenticated, but not yet linked to partner.
                    val pendingCode = _uiState.value.enteredCode
                    if (pendingCode.length == 6 && pendingCode.all { it.isDigit() }) {
                        val state = _uiState.value
                        if (!state.codeNeedsConfirmation && pendingCode != lastRedeemAttemptCode) {
                            redeemCode(pendingCode)
                        } else if (state.currentStep !is AuthFlowStep.EnterCode) {
                            // A code waiting on a tap (or one that already failed) needs the code screen, not a dead end.
                            _uiState.update { it.copy(isLoading = false, currentStep = AuthFlowStep.EnterCode) }
                        }
                    } else if (_uiState.value.currentStep is AuthFlowStep.SignIn) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            currentStep = AuthFlowStep.InvitePartner
                        )
                    }
                }
            }
        }
    }

    /**
     * Triggers Google Sign-In with Android Credential Manager.
     */
    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val result = authManager.signInWithGoogle(activity)
                result.onSuccess { session ->
                    Timber.d("Signed in as ${session.email}")
                    val pendingCode = _uiState.value.enteredCode
                    if (pendingCode.length == 6 && pendingCode.all { it.isDigit() } && !session.isLinked) {
                        // The session collector redeems the pending code; a second trigger here raced it.
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            userSession = session
                        )
                    } else {
                        val nextStep = if (session.isLinked) {
                            AuthFlowStep.Dashboard
                        } else {
                            AuthFlowStep.InvitePartner
                        }
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            userSession = session,
                            currentStep = nextStep
                        )
                    }
                }.onFailure { error ->
                    Timber.e(error, "Sign in failed")
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "Sign in failed. Please try again."
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception during signInWithGoogle")
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.localizedMessage ?: "Sign in failed. Please try again."
                )
            } finally {
                if (_uiState.value.isLoading && _uiState.value.userSession != null) {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    /**
     * Signs in as a Demo/Guest user for rapid testing without requiring
     * Google Cloud OAuth Web Client ID registration.
     */
    fun signInAsGuest(displayName: String = "Test User") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val result = authManager.signInAsGuestOrDemo(displayName)
                result.onSuccess { session ->
                    Timber.d("Signed in as Guest/Demo: ${session.uid}")
                    val pendingCode = _uiState.value.enteredCode
                    if (pendingCode.length == 6 && pendingCode.all { it.isDigit() } && !session.isLinked) {
                        // The session collector redeems the pending code.
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            userSession = session
                        )
                    } else {
                        // For Guest/Demo mode, automatically link a demo partner so the user lands
                        // directly on the Dashboard and can immediately explore steps, charts, and rings.
                        val activeSession = if (!session.isLinked) {
                            session.copy(
                                coupleId = "couple_demo",
                                partnerId = "partner_demo"
                            )
                        } else {
                            session
                        }
                        // Seed demo partner telemetry in Room for immediate visibility (PTR-01)
                        viewModelScope.launch {
                            val dateStr = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
                            partnerRepository.seedDemoPartnerDaily(activeSession.partnerId ?: "partner_demo", dateStr)
                        }
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            userSession = activeSession,
                            currentStep = AuthFlowStep.Dashboard
                        )
                    }
                }.onFailure { error ->
                    Timber.e(error, "Guest sign-in failed")
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage ?: "Guest sign-in failed."
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "Exception during signInAsGuest")
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.localizedMessage ?: "Guest sign-in failed."
                )
            } finally {
                if (_uiState.value.isLoading && _uiState.value.userSession != null) {
                    _uiState.value = _uiState.value.copy(isLoading = false)
                }
            }
        }
    }

    /**
     * Immediately transitions into the dashboard with a demo couple session,
     * bypassing the pairing screen. Useful for single-device testing and exploration.
     */
    fun enterDemoDashboard() {
        val current = _uiState.value.userSession ?: com.couplefit.data.model.UserSession(
            uid = "demo_user_${System.currentTimeMillis().toString().takeLast(4)}",
            displayName = "Demo User",
            email = "demo@couplefit.app",
            coupleId = "couple_demo",
            partnerId = "partner_demo"
        )
        val linked = current.copy(
            coupleId = current.coupleId ?: "couple_demo",
            partnerId = current.partnerId ?: "partner_demo"
        )
        // Seed demo partner telemetry in Room for immediate visibility (PTR-01)
        viewModelScope.launch {
            val dateStr = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
            partnerRepository.seedDemoPartnerDaily(linked.partnerId ?: "partner_demo", dateStr)
        }
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            userSession = linked,
            currentStep = AuthFlowStep.Dashboard
        )
    }

    private var partnerLinkJob: Job? = null

    /**
     * Generates a 6-character partner invite code with 24-hour expiration.
     */
    fun generateInviteCode() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                errorMessage = null
            )
            val result = coupleLinkManager.createInvite()
            result.onSuccess { inviteResult ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    activeInvite = inviteResult,
                    currentStep = AuthFlowStep.InvitePartner,
                    successMessage = "Invite code generated!"
                )
                startListeningForPartnerLinking(inviteResult.coupleId, inviteResult.inviteCode)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = error.localizedMessage ?: "Failed to generate invite code"
                )
            }
        }
    }

    /**
     * Forces generation of a brand new 6-digit invite pairing code.
     */
    fun regenerateInviteCode() {
        // Set before launching: a second tap on the card's refresh icon must not mint an orphan invite.
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val result = coupleLinkManager.createInvite()
            result.onSuccess { inviteResult ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    activeInvite = inviteResult,
                    currentStep = AuthFlowStep.InvitePartner,
                    successMessage = "New invite code generated!"
                )
                startListeningForPartnerLinking(inviteResult.coupleId, inviteResult.inviteCode)
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = error.localizedMessage ?: "Failed to generate invite code"
                )
            }
        }
    }

    /**
     * Actively listens in real-time across Firestore couples/{coupleId}, invites/{code},
     * and users/{uid} collections to immediately detect when the partner enters and redeems the code.
     */
    fun startListeningForPartnerLinking(coupleId: String, inviteCode: String) {
        if (coupleId.isBlank() && inviteCode.isBlank()) return

        partnerLinkJob?.cancel()
        partnerLinkJob = viewModelScope.launch {
            val currentUid = _uiState.value.userSession?.uid
                ?: authManager.getCurrentSession()?.uid
                ?: ""

            Timber.i("Starting real-time partner linking observation for couple: $coupleId, uid: $currentUid")

            // Immediate one-shot check in case partner redeemed before listener was attached
            checkManualPartnerLinkStatus(coupleId, inviteCode)

            coupleLinkManager.observePartnerLink(
                coupleId = coupleId,
                inviteCode = inviteCode,
                currentUid = currentUid
            ).collect { linkPair ->
                if (linkPair != null) {
                    val (resolvedCoupleId, partnerId) = linkPair
                    handlePartnerLinked(resolvedCoupleId, partnerId)
                }
            }
        }
    }

    /**
     * Completes partner link transition for both creator (Device A) and redeemer (Device B).
     */
    fun handlePartnerLinked(coupleId: String, partnerId: String) {
        Timber.i("Partner successfully linked: partnerId=$partnerId, coupleId=$coupleId")
        val updatedSession = completeLink(coupleId, partnerId, viaNfc = linkedOverNfc()) ?: return

        // Self-persist link bidirectionally in users collection
        viewModelScope.launch {
            coupleLinkManager.persistPartnerLinkLocallyAndRemote(
                myUid = updatedSession.uid,
                coupleId = coupleId,
                partnerId = partnerId
            )
        }
    }

    /**
     * The one place a link completes: step and feedback change in a single atomic write. The
     * success animation plays only when the person was on a pairing screen, so app-start
     * restores and repeat listener events stay silent.
     */
    private fun completeLink(coupleId: String, partnerId: String, viaNfc: Boolean): UserSession? {
        // Without a signed-in user there is no uid to own the link; never invent one.
        val known = _uiState.value.userSession ?: authManager.getCurrentSession() ?: run {
            Timber.w("Link event without a session ignored")
            return null
        }
        partnerLinkJob?.cancel()
        partnerLinkJob = null

        val linked = _uiState.updateAndGet { current ->
            val session = (current.userSession ?: known).copy(coupleId = coupleId, partnerId = partnerId)
            val pairing = current.currentStep is AuthFlowStep.InvitePartner || current.currentStep is AuthFlowStep.EnterCode
            current.copy(
                isLoading = false,
                userSession = session,
                activeInvite = null,
                enteredCode = "",
                codeNeedsConfirmation = false,
                currentStep = AuthFlowStep.Dashboard,
                errorMessage = null,
                successMessage = if (pairing) "Partner connected successfully!" else current.successMessage,
                pairingFeedback = if (pairing && current.pairingFeedback !is PairingFeedback.Success) {
                    PairingFeedback.Success(viaNfc)
                } else {
                    current.pairingFeedback
                }
            )
        }
        return checkNotNull(linked.userSession)
    }

    /** True when this inviter served its code over NFC in the last minute, or this joiner is mid NFC redeem. */
    private fun linkedOverNfc(): Boolean = NfcInvite.servedRecently() || nfcRedeemInFlight.get()

    /**
     * Performs a one-shot query to check if partner has linked,
     * used both by the heartbeat timer and user manual retry button.
     */
    fun checkManualPartnerLinkStatus(
        cplId: String? = _uiState.value.activeInvite?.coupleId,
        code: String? = _uiState.value.activeInvite?.inviteCode
    ) {
        val targetCoupleId = cplId ?: _uiState.value.activeInvite?.coupleId
        val targetCode = code ?: _uiState.value.activeInvite?.inviteCode
        if (targetCoupleId.isNullOrBlank() && targetCode.isNullOrBlank()) return

        val currentUid = _uiState.value.userSession?.uid
            ?: authManager.getCurrentSession()?.uid
            ?: ""

        viewModelScope.launch {
            val result = coupleLinkManager.checkPartnerLinkStatus(
                coupleId = targetCoupleId,
                inviteCode = targetCode,
                currentUid = currentUid
            )
            result.onSuccess { linkPair ->
                if (linkPair != null) {
                    val (resolvedCoupleId, partnerId) = linkPair
                    handlePartnerLinked(resolvedCoupleId, partnerId)
                }
            }
        }
    }

    /**
     * Redeems a 6-digit invite pairing code. Couples are only joined through the server-side
     * `redeemInvite` function; raw couple IDs are not accepted.
     */
    fun redeemCode(code: String) {
        val cleanCode = code.trim().filter { it.isDigit() }.take(6)
        if (cleanCode.length != 6) {
            _uiState.value = _uiState.value.copy(errorMessage = "Pairing code must be 6 digits")
            return
        }

        // Session emissions and typing can both fire while a redeem runs; the losing call would flash a failure.
        if (!redeemInFlight.compareAndSet(false, true)) return
        lastRedeemAttemptCode = cleanCode
        viewModelScope.launch {
            try {
                redeem(cleanCode, viaNfc = false)
            } finally {
                redeemInFlight.set(false)
            }
        }
    }

    /**
     * Redeems a code read over NFC. Safe to call from the reader's binder thread; a second read
     * while one redeem is running is dropped and returns false, so the caller closes that tag itself.
     * [ack] runs on the main thread once an accepted redeem settles.
     */
    fun redeemFromNfc(code: String, ack: (Boolean) -> Unit): Boolean {
        if (!nfcRedeemInFlight.compareAndSet(false, true)) return false
        viewModelScope.launch {
            var ok = false
            try {
                ok = redeem(code, viaNfc = true)
            } finally {
                nfcRedeemInFlight.set(false)
                ack(ok)
            }
        }
        return true
    }

    private suspend fun redeem(code: String, viaNfc: Boolean): Boolean {
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        val result = coupleLinkManager.redeemInvite(code)
        result.onSuccess { redeemResult ->
            val updatedSession = completeLink(redeemResult.coupleId, redeemResult.partnerId, viaNfc)
                ?: return@onSuccess _uiState.update { it.copy(isLoading = false) }

            // Self-persist link bidirectionally in users collection
            viewModelScope.launch {
                coupleLinkManager.persistPartnerLinkLocallyAndRemote(
                    myUid = updatedSession.uid,
                    coupleId = redeemResult.coupleId,
                    partnerId = redeemResult.partnerId
                )
            }
        }.onFailure { error ->
            val message = error.localizedMessage ?: "Invalid or expired invite code."
            _uiState.update {
                it.copy(isLoading = false, errorMessage = message, pairingFeedback = it.pairingFeedback ?: PairingFeedback.Failure(message))
            }
        }
        return result.isSuccess
    }

    /**
     * A pairing attempt failed outside the redeem call (unreadable QR, NFC partner error). The
     * flash is skipped while another feedback is still playing so flashes never stack.
     */
    fun reportPairingFailure(message: String) {
        _uiState.update {
            it.copy(errorMessage = message, pairingFeedback = it.pairingFeedback ?: PairingFeedback.Failure(message))
        }
    }

    /** Clears the feedback only if it is still the exact instance the overlay finished showing. */
    fun consumePairingFeedback(shown: PairingFeedback) {
        _uiState.update { if (it.pairingFeedback === shown) it.copy(pairingFeedback = null) else it }
    }

    /**
     * Handles App Link / Custom Scheme input:
     * - https://couplefit.app/invite/{code}
     * - couplefit://invite/{code}
     */
    fun onDeepLinkInviteCodeReceived(code: String) {
        val cleanCode = code.trim().filter { it.isDigit() }.take(6)
        if (cleanCode.length != 6) return
        // A replayed or foreign link must never touch a linked session.
        if (_uiState.value.userSession?.isLinked == true) return
        // Any app or web page can fire this link, so it only prefills; the person confirms (CWE-939).
        _uiState.update {
            it.copy(enteredCode = cleanCode, currentStep = AuthFlowStep.EnterCode, codeNeedsConfirmation = true)
        }
    }

    /** The person tapped "Pair with code" for a linked, pasted or scanned code. Before sign-in, the session collector redeems it. */
    fun confirmDeepLinkCode() {
        val code = _uiState.value.enteredCode
        if (userSession.value == null) {
            // Signed out: keep the confirmed code and send the person to sign in; the session collector redeems it.
            _uiState.update { it.copy(codeNeedsConfirmation = false, currentStep = AuthFlowStep.SignIn) }
            return
        }
        _uiState.update { it.copy(codeNeedsConfirmation = false) }
        if (code.length == 6) redeemCode(code)
    }

    /**
     * Settings' "Pair with partner" for an account with no real link (SET-PAIR-01). The pairing page
     * needs a signed-in account, so a local demo (no Firebase user) goes to sign-in first. A signed-in
     * demo drops its in-memory demo couple, which would otherwise make pairing and deep links treat
     * it as already linked.
     */
    fun openPairing() {
        val account = authManager.getCurrentSession()
        if (account == null) {
            _uiState.value = AuthUiState(currentStep = AuthFlowStep.SignIn)
            return
        }
        _uiState.update { it.copy(userSession = account) }
        navigateToStep(AuthFlowStep.InvitePartner)
    }

    fun navigateToStep(step: AuthFlowStep) {
        _uiState.update {
            // Leaving for Invite/Dashboard abandons an unconfirmed code; SignIn keeps it so it can be confirmed after sign-in.
            if (it.codeNeedsConfirmation && step !is AuthFlowStep.EnterCode && step !is AuthFlowStep.SignIn) {
                it.copy(currentStep = step, errorMessage = null, enteredCode = "", codeNeedsConfirmation = false)
            } else {
                it.copy(currentStep = step, errorMessage = null)
            }
        }
        if (step is AuthFlowStep.Dashboard) {
            viewModelScope.launch {
                preferencesDataStore.setLinkedConfirmationShown(true)
            }
        }
        if (step is AuthFlowStep.InvitePartner) {
            val invite = _uiState.value.activeInvite
            if (invite == null) {
                generateInviteCode()
            } else {
                startListeningForPartnerLinking(invite.coupleId, invite.inviteCode)
            }
        }
    }

    /** [requireConfirm] marks digits that did not come from typing (paste, QR), which wait for a tap (CWE-939). */
    fun updateEnteredCode(code: String, requireConfirm: Boolean = false) {
        val cleanCode = code.filter { it.isDigit() }.take(6)
        // Editing an outside code keeps the confirm step; only emptying the field starts a fresh typed entry.
        val state = _uiState.updateAndGet {
            it.copy(enteredCode = cleanCode, codeNeedsConfirmation = cleanCode.isNotEmpty() && (requireConfirm || it.codeNeedsConfirmation))
        }
        // Automatically attempt pairing when all 6 digits are typed and user is authenticated
        if (cleanCode.length == 6 && userSession.value != null && !state.isLoading && !state.codeNeedsConfirmation) {
            redeemCode(cleanCode)
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, successMessage = null)
    }

    fun signOut() {
        authManager.signOut()
        viewModelScope.launch {
            preferencesDataStore.setLinkedConfirmationShown(false)
        }
        _uiState.value = AuthUiState(currentStep = AuthFlowStep.SignIn)
    }

    /**
     * Unlinks current partner and resets to Invite flow.
     */
    fun unlinkPartner(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            preferencesDataStore.setLinkedConfirmationShown(false)
            val result = coupleLinkManager.unlinkCouple()
            result.onSuccess {
                authManager.clearCachedLink()
                // The old invite and couple belong to the ex-partner; InvitePartner must mint a new one.
                partnerLinkJob?.cancel()
                partnerLinkJob = null
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    userSession = _uiState.value.userSession?.copy(coupleId = null, partnerId = null),
                    activeInvite = null,
                    // A leftover code would auto-redeem on the next session emission.
                    enteredCode = "",
                    codeNeedsConfirmation = false,
                    currentStep = AuthFlowStep.InvitePartner,
                    successMessage = "Successfully unlinked from partner."
                )
                onComplete()
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = error.localizedMessage ?: "Failed to unlink partner."
                )
            }
        }
    }

    /**
     * Complete GDPR/CCPA user data deletion: removes all cloud data, signs out,
     * and resets state back to Sign In.
     */
    fun deleteUserData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            preferencesDataStore.setLinkedConfirmationShown(false)
            val result = coupleLinkManager.deleteUserData()
            result.onSuccess {
                authManager.signOut()
                _uiState.value = AuthUiState(
                    currentStep = AuthFlowStep.SignIn,
                    successMessage = "All account and fitness data permanently erased."
                )
                onComplete()
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = error.localizedMessage ?: "Failed to delete account data."
                )
            }
        }
    }
}
