package com.couplefit.ui.auth

import com.couplefit.data.local.CoupleFitPreferencesDataStore
import com.couplefit.data.model.AuthFlowStep
import com.couplefit.data.model.InviteResult
import com.couplefit.data.model.PairingFeedback
import com.couplefit.data.model.RedeemResult
import com.couplefit.data.model.UserSession
import com.couplefit.data.pairing.NfcInvite
import com.couplefit.data.remote.CoupleLinkManager
import com.couplefit.data.remote.FirebaseAuthManager
import com.couplefit.domain.repository.PartnerRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

/** AC-4: the pairing feedback overlay fires once per real pairing and never on restore. */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelPairingTest {

    private val dispatcher = StandardTestDispatcher()
    private val sessionFlow = MutableStateFlow<UserSession?>(null)
    private val authManager: FirebaseAuthManager = mockk(relaxed = true)
    private val coupleLinkManager: CoupleLinkManager = mockk(relaxed = true)
    private val preferences: CoupleFitPreferencesDataStore = mockk(relaxed = true)
    private val partnerRepository: PartnerRepository = mockk(relaxed = true)

    private val me = UserSession(uid = "uid_me", displayName = "Me", email = "me@example.com")
    private val linkedMe = me.copy(coupleId = "couple_1", partnerId = "uid_partner")
    private val redeemed = RedeemResult(success = true, coupleId = "couple_1", partnerId = "uid_partner", message = "ok")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        NfcInvite.servedAt = 0L
        every { authManager.observeUserSession() } returns sessionFlow
        every { authManager.getCurrentSession() } answers { sessionFlow.value }
        every { preferences.customProfilePhotoUriFlow } returns flowOf(null)
        every { preferences.samsungHealthBridgeEnabledFlow } returns flowOf(false)
        coEvery { coupleLinkManager.redeemInvite(any()) } returns Result.success(redeemed)
        coEvery { coupleLinkManager.checkPartnerLinkStatus(any(), any(), any()) } returns Result.success(null)
        every { coupleLinkManager.observePartnerLink(any(), any(), any()) } returns emptyFlow()
        coEvery { coupleLinkManager.unlinkCouple() } returns Result.success(Unit)
    }

    private fun invite(code: String) = InviteResult(coupleId = "couple_$code", inviteCode = code, expiresAt = 0L, inviteUrl = "")

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        NfcInvite.servedAt = 0L
    }

    /** Signed in but unlinked, so the view model starts on InvitePartner; optionally moves to [step]. */
    private fun signedInViewModel(step: AuthFlowStep = AuthFlowStep.InvitePartner): AuthViewModel {
        sessionFlow.value = me
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        if (step != AuthFlowStep.InvitePartner) viewModel.navigateToStep(step)
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel
    }

    private val AuthViewModel.feedback get() = uiState.value.pairingFeedback

    @Test
    fun redeemSuccess_setsSuccessOnce_andLaterLinkEventsDoNotReEmit() = runTest(dispatcher) {
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)

        viewModel.redeemCode("123456")
        advanceUntilIdle()
        val shown = viewModel.feedback
        assertEquals(PairingFeedback.Success(viaNfc = false), shown)
        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)

        // The Firestore listener and the session collector both report the same link afterwards.
        viewModel.handlePartnerLinked("couple_1", "uid_partner")
        sessionFlow.value = linkedMe
        advanceUntilIdle()

        assertSame(shown, viewModel.feedback)
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
    }

    @Test
    fun linkEventAfterConsume_staysSilent() = runTest(dispatcher) {
        val viewModel = signedInViewModel()

        viewModel.handlePartnerLinked("couple_1", "uid_partner")
        val shown = checkNotNull(viewModel.feedback)
        viewModel.consumePairingFeedback(shown)
        assertNull(viewModel.feedback)

        viewModel.handlePartnerLinked("couple_1", "uid_partner")
        assertNull(viewModel.feedback)
        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)
    }

    @Test
    fun failure_isIgnoredWhileFeedbackIsShowing_butErrorMessageStillUpdates() = runTest(dispatcher) {
        coEvery { coupleLinkManager.redeemInvite(any()) } returns Result.failure(IllegalStateException("Invalid or expired invite code."))
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)

        viewModel.redeemCode("111111")
        advanceUntilIdle()
        val first = viewModel.feedback
        assertEquals(PairingFeedback.Failure("Invalid or expired invite code."), first)
        assertEquals(false, viewModel.uiState.value.isLoading)

        viewModel.reportPairingFailure("No QR code found in that image.")
        assertSame(first, viewModel.feedback)
        assertEquals("No QR code found in that image.", viewModel.uiState.value.errorMessage)

        viewModel.redeemCode("222222")
        advanceUntilIdle()
        assertSame(first, viewModel.feedback)
        assertEquals("Invalid or expired invite code.", viewModel.uiState.value.errorMessage)
    }

    @Test
    fun consume_clearsOnlyTheIdenticalInstance() = runTest(dispatcher) {
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)
        viewModel.reportPairingFailure("That QR isn't an Alpha invite.")
        val shown = checkNotNull(viewModel.feedback)

        // Equal by value but not the instance the overlay showed: must not clear.
        viewModel.consumePairingFeedback(PairingFeedback.Failure("That QR isn't an Alpha invite."))
        assertSame(shown, viewModel.feedback)

        viewModel.consumePairingFeedback(shown)
        assertNull(viewModel.feedback)
    }

    @Test
    fun restoreAtAppStart_fromSignInToLinked_doesNotAnimate() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()
        assertEquals(AuthFlowStep.SignIn, viewModel.uiState.value.currentStep)

        sessionFlow.value = linkedMe
        advanceUntilIdle()

        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)
        assertNull(viewModel.feedback)
    }

    @Test
    fun nfcRedeem_marksSuccessViaNfc_acksOnce_andDropsReadsWhileInFlight() = runTest(dispatcher) {
        val gate = CompletableDeferred<Result<RedeemResult>>()
        coEvery { coupleLinkManager.redeemInvite(any()) } coAnswers { gate.await() }
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)
        val acks = mutableListOf<Boolean>()

        viewModel.redeemFromNfc("123456") { acks += it }
        viewModel.redeemFromNfc("123456") { acks += it }
        advanceUntilIdle()
        gate.complete(Result.success(redeemed))
        advanceUntilIdle()

        assertEquals(listOf(true), acks)
        assertEquals(PairingFeedback.Success(viaNfc = true), viewModel.feedback)
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
    }

    @Test
    fun afterUnlink_navigatingToInvitePartner_generatesFreshInvite() = runTest(dispatcher) {
        coEvery { coupleLinkManager.createInvite() } returns Result.success(invite("111111"))
        val viewModel = signedInViewModel()
        viewModel.generateInviteCode()
        advanceUntilIdle()
        assertEquals("111111", viewModel.uiState.value.activeInvite?.inviteCode)

        viewModel.unlinkPartner()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.activeInvite)
        coVerify { authManager.clearCachedLink() }

        coEvery { coupleLinkManager.createInvite() } returns Result.success(invite("222222"))
        viewModel.navigateToStep(AuthFlowStep.InvitePartner)
        advanceUntilIdle()

        assertEquals("222222", viewModel.uiState.value.activeInvite?.inviteCode)
        coVerify(exactly = 2) { coupleLinkManager.createInvite() }
    }

    /** The card's refresh icon: a second tap while a new code is minting must not leave an orphan invite. */
    @Test
    fun regenerateInviteCode_doubleTap_createsOneInvite() = runTest(dispatcher) {
        val gate = CompletableDeferred<Result<InviteResult>>()
        coEvery { coupleLinkManager.createInvite() } coAnswers { gate.await() }
        val viewModel = signedInViewModel()

        viewModel.regenerateInviteCode()
        viewModel.regenerateInviteCode()
        advanceUntilIdle()
        gate.complete(Result.success(invite("444444")))
        advanceUntilIdle()

        assertEquals("444444", viewModel.uiState.value.activeInvite?.inviteCode)
        coVerify(exactly = 1) { coupleLinkManager.createInvite() }
    }

    /** SET-PAIR-01: a local demo has no account to pair, so "Pair with partner" asks for sign-in and mints nothing. */
    @Test
    fun openPairing_withoutAccount_goesToSignIn() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle() // start-up session collection settles first, as it does long before a tap in the app
        viewModel.enterDemoDashboard()
        advanceUntilIdle()
        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)

        viewModel.openPairing()
        advanceUntilIdle()

        assertEquals(AuthFlowStep.SignIn, viewModel.uiState.value.currentStep)
        assertNull(viewModel.uiState.value.userSession)
        coVerify(exactly = 0) { coupleLinkManager.createInvite() }
    }

    /** SET-PAIR-01: a signed-in demo leaves its fake couple behind and lands on the pairing page with a real code. */
    @Test
    fun openPairing_signedInDemo_dropsDemoCoupleAndOpensPairing() = runTest(dispatcher) {
        coEvery { coupleLinkManager.createInvite() } returns Result.success(invite("333333"))
        val viewModel = signedInViewModel()
        viewModel.enterDemoDashboard()
        advanceUntilIdle()
        assertEquals("couple_demo", viewModel.uiState.value.userSession?.coupleId)

        viewModel.openPairing()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(AuthFlowStep.InvitePartner, state.currentStep)
        assertNull(state.userSession?.coupleId)
        assertNull(state.userSession?.partnerId)
        assertEquals("333333", state.activeInvite?.inviteCode)
    }

    @Test
    fun codeEnteredBeforeSignIn_isRedeemedExactlyOnce() = runTest(dispatcher) {
        sessionFlow.value = null
        coEvery { authManager.signInWithGoogle(any(), any()) } coAnswers {
            sessionFlow.value = me // the auth listener fires as sign-in completes
            Result.success(me)
        }
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()
        viewModel.navigateToStep(AuthFlowStep.EnterCode)
        viewModel.updateEnteredCode("123456")
        advanceUntilIdle()
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }

        viewModel.signInWithGoogle(mockk(relaxed = true))
        advanceUntilIdle()
        sessionFlow.value = me.copy(displayName = "Me (profile snapshot)")
        advanceUntilIdle()

        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
        assertEquals(PairingFeedback.Success(viaNfc = false), viewModel.feedback)
        assertEquals("", viewModel.uiState.value.enteredCode)
    }

    @Test
    fun concurrentRedeemCode_whileOneIsInFlight_isDropped() = runTest(dispatcher) {
        val gate = CompletableDeferred<Result<RedeemResult>>()
        coEvery { coupleLinkManager.redeemInvite(any()) } coAnswers { gate.await() }
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)

        viewModel.redeemCode("123456")
        advanceUntilIdle()
        viewModel.redeemCode("123456")
        advanceUntilIdle()
        gate.complete(Result.success(redeemed))
        advanceUntilIdle()

        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
        assertEquals(PairingFeedback.Success(viaNfc = false), viewModel.feedback)
    }

    @Test
    fun deepLinkWithSession_onlyPrefills_andConfirmRedeems() = runTest(dispatcher) {
        val viewModel = signedInViewModel()

        viewModel.onDeepLinkInviteCodeReceived("123456")
        advanceUntilIdle()
        assertEquals("123456", viewModel.uiState.value.enteredCode)
        assertEquals(AuthFlowStep.EnterCode, viewModel.uiState.value.currentStep)
        assertEquals(true, viewModel.uiState.value.codeNeedsConfirmation)
        // Re-delivering the same digits (QR, paste) is not a confirmation either.
        viewModel.updateEnteredCode("123456")
        advanceUntilIdle()
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }

        viewModel.confirmDeepLinkCode()
        advanceUntilIdle()

        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
        assertEquals(false, viewModel.uiState.value.codeNeedsConfirmation)
        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)
    }

    @Test
    fun deepLinkBeforeSignIn_isNotRedeemedWhenSessionAppears() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()

        viewModel.onDeepLinkInviteCodeReceived("couplefit://invite/123456")
        sessionFlow.value = me
        advanceUntilIdle()

        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
        assertEquals(AuthFlowStep.EnterCode, viewModel.uiState.value.currentStep)
        assertEquals(true, viewModel.uiState.value.codeNeedsConfirmation)
    }

    // Contract changed: editing an outside code keeps the confirm step; only clearing the field restarts typed entry.
    @Test
    fun editingDeepLinkCode_staysUnconfirmed_untilFieldIsEmptied() = runTest(dispatcher) {
        val viewModel = signedInViewModel()
        viewModel.onDeepLinkInviteCodeReceived("123456")
        viewModel.updateEnteredCode("12345")
        viewModel.updateEnteredCode("123457")
        advanceUntilIdle()
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
        assertEquals(true, viewModel.uiState.value.codeNeedsConfirmation)

        viewModel.updateEnteredCode("")
        assertEquals(false, viewModel.uiState.value.codeNeedsConfirmation)
        viewModel.updateEnteredCode("123457")
        advanceUntilIdle()

        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123457") }
    }

    @Test
    fun pastedOrScannedCode_needsConfirm_beforeRedeem() = runTest(dispatcher) {
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)

        viewModel.updateEnteredCode("123456", requireConfirm = true)
        advanceUntilIdle()
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
        assertEquals(true, viewModel.uiState.value.codeNeedsConfirmation)

        viewModel.confirmDeepLinkCode()
        advanceUntilIdle()
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
    }

    @Test
    fun unlink_clearsEnteredCodeAndConfirmFlag() = runTest(dispatcher) {
        val viewModel = signedInViewModel()
        viewModel.onDeepLinkInviteCodeReceived("123456")

        viewModel.unlinkPartner()
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.enteredCode)
        assertEquals(false, viewModel.uiState.value.codeNeedsConfirmation)
        sessionFlow.value = me.copy(displayName = "Me again")
        advanceUntilIdle()
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
    }

    @Test
    fun failedRedeem_isNotRetriedOnNextSessionEmission() = runTest(dispatcher) {
        coEvery { coupleLinkManager.redeemInvite(any()) } returns Result.failure(IllegalStateException("Invalid or expired invite code."))
        val viewModel = signedInViewModel(AuthFlowStep.EnterCode)
        viewModel.updateEnteredCode("123456")
        advanceUntilIdle()
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }

        sessionFlow.value = me.copy(displayName = "Me (profile snapshot)")
        advanceUntilIdle()
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }

        // A new code typed by the person still redeems.
        viewModel.updateEnteredCode("654321")
        advanceUntilIdle()
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("654321") }
    }

    @Test
    fun confirmPendingCodeBeforeSignIn_landsOnEnterCode_whenSessionAppears() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        // The link lands before the first (null) session emission, which then shows SignIn.
        viewModel.onDeepLinkInviteCodeReceived("123456")
        advanceUntilIdle()
        assertEquals(AuthFlowStep.SignIn, viewModel.uiState.value.currentStep)

        sessionFlow.value = me
        advanceUntilIdle()

        assertEquals(AuthFlowStep.EnterCode, viewModel.uiState.value.currentStep)
        assertEquals(true, viewModel.uiState.value.codeNeedsConfirmation)
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
    }

    @Test
    fun confirmWhileSignedOut_goesToSignIn_thenRedeemsOnceAfterSignIn() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()
        viewModel.onDeepLinkInviteCodeReceived("123456")

        viewModel.confirmDeepLinkCode()
        advanceUntilIdle()
        assertEquals(AuthFlowStep.SignIn, viewModel.uiState.value.currentStep)
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }

        sessionFlow.value = me
        advanceUntilIdle()
        coVerify(exactly = 1) { coupleLinkManager.redeemInvite("123456") }
    }

    @Test
    fun completeLinkWithoutSession_doesNothing() = runTest(dispatcher) {
        sessionFlow.value = null
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()

        viewModel.handlePartnerLinked("couple_1", "uid_partner")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.userSession)
        assertEquals(AuthFlowStep.SignIn, viewModel.uiState.value.currentStep)
        assertNull(viewModel.feedback)
        coVerify(exactly = 0) { coupleLinkManager.persistPartnerLinkLocallyAndRemote(any(), any(), any()) }
    }

    @Test
    fun deepLinkWhileLinked_isIgnored() = runTest(dispatcher) {
        sessionFlow.value = linkedMe
        val viewModel = AuthViewModel(authManager, coupleLinkManager, preferences, partnerRepository)
        advanceUntilIdle()
        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)

        viewModel.onDeepLinkInviteCodeReceived("123456")
        viewModel.confirmDeepLinkCode()
        advanceUntilIdle()

        assertEquals(AuthFlowStep.Dashboard, viewModel.uiState.value.currentStep)
        assertEquals("", viewModel.uiState.value.enteredCode)
        assertNull(viewModel.feedback)
        coVerify(exactly = 0) { coupleLinkManager.redeemInvite(any()) }
    }

    @Test
    fun inviterLink_afterServingOverNfc_isMarkedViaNfc() = runTest(dispatcher) {
        val viewModel = signedInViewModel()
        NfcInvite.servedAt = System.currentTimeMillis()

        viewModel.handlePartnerLinked("couple_1", "uid_partner")

        assertEquals(PairingFeedback.Success(viaNfc = true), viewModel.feedback)
    }
}
