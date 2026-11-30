package com.couplefit.ui.auth

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.couplefit.data.model.PairingFeedback
import com.couplefit.data.pairing.QrCodes
import com.couplefit.ui.theme.CoupleFitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Phase 81 pairing visuals on a real device: the Veri NFC panel and the success / failure
 * overlays, stepped on a paused clock so each saved frame is exact. Frames land in
 * <external files>/phase81/ for the frame-by-frame review in .reanimate/nfc-sensor.
 */
class PairingVisualsComposeUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val canvas = Color(0xFF141414)

    private fun frame(name: String): Bitmap {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "phase81")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    /** Red and green of a corner pixel, where only the canvas and the overlay can be. */
    private fun cornerRed(): Pair<Float, Float> {
        val c = rule.onRoot().captureToImage().toPixelMap()[4, 4]
        return c.red to c.green
    }

    @Test
    fun nfcTapPanel_searching_hasHeadingLiveStatusAndMovingSweep() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme {
                Box(Modifier.fillMaxSize().background(canvas).padding(24.dp)) {
                    NfcTapPanel(
                        title = "Hold your phones\nback to back",
                        status = "Searching for your partner's phone…",
                        state = NfcDialState.Searching,
                        reduceMotion = false
                    )
                }
            }
        }
        rule.onNode(isHeading()).assertExists()
        rule.onNodeWithText("Searching for your partner's phone…")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))

        rule.mainClock.advanceTimeBy(16)
        val first = frame("nfc-searching-0000")
        rule.mainClock.advanceTimeBy(1_000)
        val second = frame("nfc-searching-1000")
        assertTrue("radar sweep should move between frames", !first.sameAs(second))
    }

    @Test
    fun nfcTapPanel_connecting_frames() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme {
                Box(Modifier.fillMaxSize().background(canvas).padding(24.dp)) {
                    NfcTapPanel(
                        title = "Hold your phones\nback to back",
                        status = "Connecting…",
                        state = NfcDialState.Connecting,
                        reduceMotion = false
                    )
                }
            }
        }
        for (t in listOf(16L, 600L, 1_200L, 2_400L)) {
            rule.mainClock.advanceTimeBy(if (t == 16L) 16 else 600)
            frame("nfc-connecting-%04d".format(t))
        }
    }

    @Test
    fun failureOverlay_flashesUnderLimit_thenFinishes() {
        var finished: PairingFeedback? = null
        val feedback = PairingFeedback.Failure("Your partner's phone couldn't connect. Try again.")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme {
                Box(Modifier.fillMaxSize().background(canvas)) {
                    PairingFeedbackOverlay(feedback, reduceMotion = false) { finished = it }
                }
            }
        }
        var peak = 0f
        var elapsed = 0L
        for (t in listOf(16L, 75L, 150L, 225L, 300L, 375L, 450L, 600L, 900L)) {
            rule.mainClock.advanceTimeBy(t - elapsed)
            elapsed = t
            if (t in setOf(16L, 150L, 300L, 450L, 600L, 900L)) frame("fail-%04d".format(t))
            val (r, g) = cornerRed()
            if (r - g > peak) peak = r - g
        }
        // 0.45 of #C62828 over the canvas: visibly red, never a full-strength flash.
        assertTrue("flash should be visibly red, was $peak", peak > 0.2f)
        assertTrue("flash must stay at or under 0.45 alpha, was $peak", peak < 0.45f)
        rule.mainClock.advanceTimeBy(400)
        assertEquals(feedback, finished)
    }

    @Test
    fun failureOverlay_reduceMotion_isOneSoftTint() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme {
                Box(Modifier.fillMaxSize().background(canvas)) {
                    PairingFeedbackOverlay(PairingFeedback.Failure("No QR code found in that image."), reduceMotion = true) {}
                }
            }
        }
        var peak = 0f
        repeat(12) {
            rule.mainClock.advanceTimeBy(75)
            val (r, g) = cornerRed()
            if (r - g > peak) peak = r - g
        }
        assertTrue("reduce-motion tint stays soft, was $peak", peak < 0.25f)
    }

    @Test
    fun successOverlay_revealsAnnouncesAndFinishes() {
        var finished: PairingFeedback? = null
        val feedback = PairingFeedback.Success(viaNfc = true)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme {
                Box(Modifier.fillMaxSize().background(canvas)) {
                    PairingFeedbackOverlay(feedback, reduceMotion = false) { finished = it }
                }
            }
        }
        var elapsed = 0L
        for (t in listOf(16L, 260L, 520L, 760L, 1_200L, 2_000L)) {
            rule.mainClock.advanceTimeBy(t - elapsed)
            elapsed = t
            frame("success-%04d".format(t))
        }
        rule.onNodeWithContentDescription("Connected with your partner").assertExists()
        rule.mainClock.advanceTimeBy(800)
        assertEquals(feedback, finished)
    }

    @Test
    fun displayedQr_decodesBackToInviteLink() {
        val url = "https://couplefit.app/invite/482913"
        // Same call the invite card makes: one pixel per module, scaled up without smoothing.
        val small = QrCodes.bitmap(url, 0)
        val shown = Bitmap.createScaledBitmap(small, small.width * 8, small.height * 8, false)
        val argb = IntArray(shown.width * shown.height)
        shown.getPixels(argb, 0, shown.width, 0, 0, shown.width, shown.height)
        assertEquals(url, QrCodes.decode(argb, shown.width, shown.height))
    }
}
