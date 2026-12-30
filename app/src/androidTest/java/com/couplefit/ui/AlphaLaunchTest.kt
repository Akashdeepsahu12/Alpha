package com.couplefit.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.couplefit.ui.auth.AuthUiState
import com.couplefit.ui.auth.SignInContent
import com.couplefit.ui.theme.CoupleFitTheme
import com.couplefit.ui.veri.AlphaLaunch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AlphaLaunchTest {
    @get:Rule val rule = createComposeRule()
    private val intro get() = rule.onNodeWithContentDescription("Alpha")

    @Test fun trackerReachesCenterThenHandsOffToSignIn() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CoupleFitTheme(darkTheme = true) {
                AlphaLaunch(enabled = true, reduceMotion = false) {
                    SignInContent(AuthUiState(), reduceMotion = false, onGoogle = {}, onGuest = {})
                }
            }
        }
        intro.assertHasClickAction()
        rule.onNodeWithText("Continue with Google").assertDoesNotExist()
        rule.mainClock.advanceTimeBy(1700)
        val frame = rule.onRoot().captureToImage().toPixelMap()
        val tracker = frame[frame.width / 2, (frame.height * 0.6f).toInt()]
        assertTrue(tracker.red > 0.9f && tracker.green > 0.9f && tracker.blue > 0.85f)
        rule.mainClock.advanceTimeBy(1300)
        intro.assertDoesNotExist()
        rule.onNodeWithText("Continue with Google").assertHasClickAction()
        rule.onNodeWithText("Start as guest").assertHasClickAction()
    }

    @Test fun skipOpensDestinationImmediately() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AlphaLaunch(true, false) { Text("Home") } }
        intro.performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("Home").assertExists()
        intro.assertDoesNotExist()
    }

    @Test fun interruptedLaunchDoesNotReplay() {
        val enabled = mutableStateOf(true)
        rule.mainClock.autoAdvance = false
        rule.setContent { AlphaLaunch(enabled.value, false) { Text("Invite") } }
        rule.mainClock.advanceTimeBy(400)
        enabled.value = false
        rule.mainClock.advanceTimeBy(64)
        rule.onNodeWithText("Invite").assertExists()
        enabled.value = true
        rule.mainClock.advanceTimeBy(64)
        intro.assertDoesNotExist()
    }

    @Test fun reducedMotionFadesWithoutTheTrackerSequence() {
        rule.mainClock.autoAdvance = false
        rule.setContent { AlphaLaunch(true, true) { Text("Home") } }
        rule.mainClock.advanceTimeBy(80)
        intro.assertExists()
        rule.mainClock.advanceTimeBy(144)
        intro.assertDoesNotExist()
        rule.onNodeWithText("Home").assertExists()
    }
}
