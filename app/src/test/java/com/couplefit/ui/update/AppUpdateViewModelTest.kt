package com.couplefit.ui.update

import android.content.Intent
import com.couplefit.data.update.AppUpdateInfo
import com.couplefit.data.update.AppUpdateRepository
import com.couplefit.data.update.UpdateVerificationException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

/** The update flow: offer once per launch, charge, download, install, and "Remind me later". */
@OptIn(ExperimentalCoroutinesApi::class)
class AppUpdateViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository: AppUpdateRepository = mockk(relaxed = true)
    private val apk: File = File.createTempFile("alpha-update", ".apk")
    private val info = AppUpdateInfo(
        versionName = "v2.0.4",
        highlights = listOf("Faster sync"),
        releaseNotesUrl = "https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.0.4",
        isMandatory = false,
        apkUrl = "https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.0.4/Alpha-v2.0.4.apk",
        apkSizeBytes = 10L,
        apkSha256 = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { repository.checkForUpdate() } returns info
        coEvery { repository.isSnoozed(any(), any()) } returns false
        coEvery { repository.download(any(), any()) } returns apk
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        apk.delete()
    }

    private fun kotlinx.coroutines.test.TestScope.launched(): AppUpdateViewModel =
        AppUpdateViewModel(repository).also { advanceUntilIdle() }

    @Test
    fun `offers a newer release found at launch`() = runTest(dispatcher) {
        assertEquals(info, launched().update.value)
    }

    @Test
    fun `a snoozed release stays hidden`() = runTest(dispatcher) {
        coEvery { repository.isSnoozed("v2.0.4", any()) } returns true
        assertNull(launched().update.value)
    }

    @Test
    fun `a mandatory release ignores the snooze`() = runTest(dispatcher) {
        val mandatory = info.copy(isMandatory = true)
        coEvery { repository.checkForUpdate() } returns mandatory
        coEvery { repository.isSnoozed(any(), any()) } returns true
        assertEquals(mandatory, launched().update.value)
    }

    @Test
    fun `a failed check offers nothing`() = runTest(dispatcher) {
        coEvery { repository.checkForUpdate() } throws IOException("offline")
        assertNull(launched().update.value)
    }

    @Test
    fun `full charge celebrates, downloads with progress, then is ready to install`() = runTest(dispatcher) {
        val finish = CompletableDeferred<Unit>()
        coEvery { repository.download(info, any()) } coAnswers {
            secondArg<(Float) -> Unit>().invoke(0.42f)
            finish.await()
            apk
        }
        val vm = launched()

        vm.startUpdate()
        runCurrent()
        assertEquals(UpdateUiState.Charged, vm.uiState.value)

        advanceTimeBy(HoldToCharge.CELEBRATION_MS)
        runCurrent()
        assertEquals(UpdateUiState.Downloading(0.42f), vm.uiState.value)

        finish.complete(Unit)
        advanceUntilIdle()
        assertEquals(UpdateUiState.ReadyToInstall, vm.uiState.value)
    }

    @Test
    fun `a second start while downloading is ignored`() = runTest(dispatcher) {
        coEvery { repository.download(any(), any()) } coAnswers { awaitCancellation() }
        val vm = launched()
        vm.startUpdate()
        advanceTimeBy(HoldToCharge.CELEBRATION_MS + 1)
        vm.startUpdate()
        runCurrent()
        coVerify(exactly = 1) { repository.download(any(), any()) }
    }

    @Test
    fun `a failed download asks for another hold`() = runTest(dispatcher) {
        coEvery { repository.download(any(), any()) } throws IOException("reset")
        val vm = launched()
        vm.startUpdate()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state is UpdateUiState.Error && state.message.startsWith("The download stopped"))
    }

    @Test
    fun `a download that is not genuine Alpha says it was deleted`() = runTest(dispatcher) {
        coEvery { repository.download(any(), any()) } throws UpdateVerificationException("Different signing key")
        val vm = launched()
        vm.startUpdate()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state is UpdateUiState.Error && state.message.contains("deleted"))
    }

    @Test
    fun `install hands the installer intent to the activity`() = runTest(dispatcher) {
        val intent = mockk<Intent>()
        every { repository.installIntent(apk) } returns intent
        val vm = launched()
        var launchedIntent: Intent? = null

        vm.install { launchedIntent = it }
        assertNull("nothing to install before a download", launchedIntent)

        vm.startUpdate()
        advanceUntilIdle()
        vm.install { launchedIntent = it }
        assertSame(intent, launchedIntent)
    }

    @Test
    fun `a download the system cleared asks for another hold instead of opening the installer`() = runTest(dispatcher) {
        val vm = launched()
        vm.startUpdate()
        advanceUntilIdle()
        apk.delete()
        var launchedIntent: Intent? = null

        vm.install { launchedIntent = it }

        assertNull(launchedIntent)
        val state = vm.uiState.value
        assertTrue(state is UpdateUiState.Error && state.message.contains("cleared"))
    }

    @Test
    fun `ready to install never downloads again`() = runTest(dispatcher) {
        val vm = launched()
        vm.startUpdate()
        advanceUntilIdle()

        vm.startUpdate()
        advanceUntilIdle()

        assertEquals(UpdateUiState.ReadyToInstall, vm.uiState.value)
        coVerify(exactly = 1) { repository.download(any(), any()) }
    }

    @Test
    fun `a progress tick that lands after remind me later does not bring the download back`() = runTest(dispatcher) {
        val late = CompletableDeferred<Unit>()
        coEvery { repository.download(any(), any()) } coAnswers {
            // The download thread is past its cancellation check when "Remind me later" lands.
            withContext(NonCancellable) {
                late.await()
                secondArg<(Float) -> Unit>().invoke(0.5f)
            }
            throw IOException("Socket closed")
        }
        val vm = launched()
        vm.startUpdate()
        advanceTimeBy(HoldToCharge.CELEBRATION_MS + 1)
        runCurrent()

        vm.dismiss()
        late.complete(Unit)
        advanceUntilIdle()

        assertEquals(UpdateUiState.Idle, vm.uiState.value)
    }

    @Test
    fun `remind me later stops the download, hides the update and snoozes it`() = runTest(dispatcher) {
        coEvery { repository.download(any(), any()) } coAnswers { awaitCancellation() }
        val vm = launched()
        vm.startUpdate()
        advanceTimeBy(HoldToCharge.CELEBRATION_MS + 1)

        vm.dismiss()
        advanceUntilIdle()

        assertNull(vm.update.value)
        assertEquals(UpdateUiState.Idle, vm.uiState.value)
        coVerify { repository.snooze("v2.0.4", any()) }
    }

    @Test
    fun `a mandatory update cannot be dismissed`() = runTest(dispatcher) {
        val mandatory = info.copy(isMandatory = true)
        coEvery { repository.checkForUpdate() } returns mandatory
        val vm = launched()

        vm.dismiss()
        advanceUntilIdle()

        assertEquals(mandatory, vm.update.value)
        coVerify(exactly = 0) { repository.snooze(any(), any()) }
    }
}
