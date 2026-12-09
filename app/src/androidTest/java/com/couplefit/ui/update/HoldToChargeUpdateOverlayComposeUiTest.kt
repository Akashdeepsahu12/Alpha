package com.couplefit.ui.update

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.couplefit.data.update.AppUpdateInfo
import com.couplefit.ui.theme.CoupleFitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * The hold-to-charge update overlay on a device: a full hold, an early release, a quick tap, TalkBack's
 * action, each state's copy and the mandatory variant. Frames land in <external files>/update-overlay/.
 */
class HoldToChargeUpdateOverlayComposeUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val info = AppUpdateInfo(
        versionName = "v2.0.4",
        highlights = listOf("Faster partner sync", "Hold-to-charge updates", "Calmer widget"),
        releaseNotesUrl = "https://github.com/Akashdeepsahu12/Alpha/releases/tag/v2.0.4",
        isMandatory = false,
        apkUrl = "https://github.com/Akashdeepsahu12/Alpha/releases/download/v2.0.4/Alpha-v2.0.4.apk",
        apkSizeBytes = 1L,
        apkSha256 = null
    )
    private var starts = 0
    private var installs = 0
    private var dismissals = 0

    private fun show(state: UpdateUiState = UpdateUiState.Idle, update: AppUpdateInfo = info) {
        rule.setContent {
            CoupleFitTheme(darkTheme = true) {
                HoldToChargeUpdateOverlay(
                    updateInfo = update,
                    uiState = state,
                    onStartUpdate = { starts++ },
                    onInstallUpdate = { installs++ },
                    onViewReleaseNotes = {},
                    onDismiss = { dismissals++ },
                    reduceMotion = false
                )
            }
        }
    }

    private fun badge() = rule.onNodeWithContentDescription("Update to v2.0.4")

    private fun frame(name: String) {
        val bitmap = rule.onNode(isDialog()).captureToImage().asAndroidBitmap()
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "update-overlay")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun idle_showsVersionHighlightsAndBothActions() {
        show()
        rule.onNodeWithText("Hold to power up v2.0.4").assert(isHeading())
        rule.onNodeWithText("Press & hold the badge to install").assertExists()
        rule.onNodeWithText("Faster partner sync").assertExists()
        rule.onNodeWithText("Tap to view release notes").assertHasClickAction()
        badge().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        frame("1-idle")

        rule.onNodeWithText("Remind me later").performClick()
        assertEquals(1, dismissals)
    }

    @Test
    fun fullHold_chargesThenStartsTheUpdateOnce() {
        show()
        val resting = badge().getBoundsInRoot()
        rule.mainClock.autoAdvance = false
        badge().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(900)
        rule.onNodeWithText("% Charged", substring = true).assertExists()
        frame("2-charging")
        assertEquals(0, starts)
        assertEquals("the badge must not move under the finger", resting, badge().getBoundsInRoot())

        rule.mainClock.advanceTimeBy(HoldToCharge.CHARGE_MS.toLong())
        badge().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(1, starts)
    }

    @Test
    fun earlyRelease_springsBackWithoutStarting() {
        show()
        rule.mainClock.autoAdvance = false
        badge().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(700)
        badge().performTouchInput { up() }
        rule.mainClock.advanceTimeBy(2_000)

        assertEquals(0, starts)
        rule.onNodeWithText("Press & hold the badge to install").assertExists()
    }

    @Test
    fun quickTap_highlightsTheHintInsteadOfStarting() {
        show()
        rule.mainClock.autoAdvance = false
        badge().performClick()
        rule.mainClock.advanceTimeBy(400)

        val subtitle = rule.onNodeWithText("Press & hold the badge to install").captureToImage().toPixelMap()
        var lime = false
        for (x in 0 until subtitle.width) for (y in 0 until subtitle.height) {
            val c = subtitle[x, y]
            if (c.red > 0.7f && c.green > 0.8f && c.blue < 0.5f) lime = true
        }
        assertTrue("a quick tap turns the subtitle Lime", lime)
        assertEquals(0, starts)
    }

    @Test
    fun afterAnError_anotherChargeStartsAgain() {
        var state by mutableStateOf<UpdateUiState>(UpdateUiState.Idle)
        rule.setContent {
            CoupleFitTheme(darkTheme = true) {
                HoldToChargeUpdateOverlay(
                    updateInfo = info,
                    uiState = state,
                    onStartUpdate = { starts++; state = UpdateUiState.Charged },
                    onInstallUpdate = {},
                    onViewReleaseNotes = {},
                    onDismiss = {},
                    reduceMotion = false
                )
            }
        }
        badge().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        state = UpdateUiState.Downloading(0.3f)
        rule.waitForIdle()
        state = UpdateUiState.Error("The download stopped. Check your connection, then hold to try again.")
        rule.waitForIdle()

        badge().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(2, starts)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keyboard_enterStartsTheUpdateWithoutAHold() {
        show()
        badge().requestFocus()
        badge().performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()

        assertEquals(1, starts)
    }

    @Test
    fun talkBack_installsWithoutAHold() {
        show()
        badge().assert(SemanticsMatcher("has the Install update action") {
            it.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label == "Install update"
        })
        badge().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()

        assertEquals(1, starts)
    }

    @Test
    fun downloading_turnsTheSameRingIntoAPercentMeter() {
        show(UpdateUiState.Downloading(0.42f))
        rule.onNodeWithText("Powering up v2.0.4").assertExists()
        rule.onNodeWithText("Downloading update…").assertExists()
        badge().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Downloading, 40 percent"))
        frame("3-downloading")

        badge().performClick()
        assertEquals(0, starts)
        assertEquals(0, installs)
    }

    @Test
    fun readyToInstall_tapGoesStraightToTheInstaller() {
        show(UpdateUiState.ReadyToInstall)
        rule.onNodeWithText("v2.0.4 is ready").assertExists()
        rule.onNodeWithText("Tap the badge to install").assertExists()
        frame("4-ready")

        val ready = rule.onNodeWithContentDescription("Install v2.0.4")
        ready.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ready to install"))
        ready.performClick()
        rule.waitForIdle()
        assertEquals(1, installs)
        assertEquals(0, starts)
    }

    @Test
    fun error_explainsItselfAndAnotherChargeRetries() {
        val message = "The download stopped. Check your connection, then hold to try again."
        show(UpdateUiState.Error(message))
        rule.onNodeWithText(message).assertExists()
        frame("5-error")
        assertTrue(contrast(rule.onNodeWithText(message), "error subtitle") >= 4.5)

        badge().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, starts)
    }

    /**
     * Contrast of the text in [node] as drawn: the median pixel is the background (text covers far less than
     * half the box), and the extreme farthest from it is the text's core.
     */
    private fun contrast(node: SemanticsNodeInteraction, label: String): Double {
        val px = node.captureToImage().toPixelMap()
        val lum = ArrayList<Double>(px.width * px.height)
        for (x in 0 until px.width) for (y in 0 until px.height) {
            val c = px[x, y]
            fun lin(v: Float): Double = if (v <= 0.04045f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
            lum += 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
        }
        lum.sort()
        val bg = lum[lum.size / 2]
        val fg = if (bg - lum.first() > lum.last() - bg) lum.first() else lum.last()
        val ratio = (maxOf(fg, bg) + 0.05) / (minOf(fg, bg) + 0.05)
        Log.i("UpdateContrast", "$label: %.2f:1".format(ratio))
        return ratio
    }

    @Test
    fun textContrast_meetsWcagWhereTheGlassAndFieldsAreBrightest() {
        show()
        val measured = mapOf(
            "pill" to contrast(rule.onNodeWithText("VERSION UPDATE"), "pill"),
            "subtitle" to contrast(rule.onNodeWithText("Press & hold the badge to install"), "subtitle"),
            "remind me later" to contrast(rule.onNodeWithText("Remind me later"), "remind me later"),
            "release notes" to contrast(rule.onNodeWithText("Tap to view release notes"), "release notes"),
            "chip" to contrast(rule.onNodeWithText("Faster partner sync", useUnmergedTree = true), "chip")
        )
        val low = measured.filterValues { it < 4.5 }
        assertTrue("Below 4.5:1: $low", low.isEmpty())
    }

    @Test
    fun badgeContrast_holdsAtFullCharge() {
        // Charged: the ring is full and the Jade and Lime fields are at their brightest. 20 dp bold is large text.
        show(UpdateUiState.Charged)
        assertTrue(contrast(rule.onNodeWithText("v2.0.4", useUnmergedTree = true), "badge at full charge") >= 3.0)
    }

    @Test
    fun badgeContrast_installOnLime() {
        show(UpdateUiState.ReadyToInstall)
        rule.mainClock.advanceTimeBy(1_000)
        assertTrue(contrast(rule.onNodeWithText("Install", useUnmergedTree = true), "install on lime") >= 3.0)
    }

    @Test
    fun mandatory_hasNoRemindMeLater() {
        show(update = info.copy(isMandatory = true))
        rule.onNodeWithText("Remind me later").assertDoesNotExist()
        rule.onNodeWithText("Tap to view release notes").assertExists()
        frame("6-mandatory")
    }
}
