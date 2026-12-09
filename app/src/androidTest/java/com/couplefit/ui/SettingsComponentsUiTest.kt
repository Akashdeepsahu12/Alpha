package com.couplefit.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsToggleable
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.couplefit.ui.settings.CopyChip
import com.couplefit.ui.settings.CoupleHeroCard
import com.couplefit.ui.settings.SettingsPage
import com.couplefit.ui.settings.SettingsSwitchRow
import com.couplefit.ui.settings.ShareMeter
import com.couplefit.ui.theme.CoupleFitTheme
import com.couplefit.ui.theme.VeriPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Phase 84 Settings pieces: a switch row is one TalkBack stop, the sharing meter says what is shared,
 * and the couple-ID chip confirms the copy.
 */
class SettingsComponentsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun switchRow_is_one_toggleable_node() {
        var got: Boolean? = null
        composeTestRule.setContent {
            CoupleFitTheme {
                SettingsSwitchRow("Steps", checked = true, subtitle = "Shows on your partner's activity ring") { got = it }
            }
        }

        composeTestRule.onNodeWithText("Steps").assertIsToggleable().assertIsOn()
        // The inner AppleSwitch must not be a second focus stop, so its semantics are cleared: none of it (its "On"
        // state description) reaches the row. Counting toggleable nodes could never see it (AppleSwitch sets no
        // ToggleableState), and the unmerged tree keeps cleared children, so the check reads the merged row.
        composeTestRule.onNodeWithText("Steps").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        composeTestRule.onNodeWithText("Steps").performClick()
        assertEquals(false, got)
    }

    @Test
    fun settingsPage_keeps_saved_on_screen_when_scrolled() {
        composeTestRule.setContent {
            CoupleFitTheme {
                SettingsPage(email = "", savedVisible = true, onNavigateBack = {}, reduceMotion = true) {
                    Spacer(Modifier.size(1.dp, 2000.dp))
                    Text("Steps")
                }
            }
        }

        // The sharing switches sit far below the header; a change there must still show "Saved".
        composeTestRule.onNodeWithText("Steps").performScrollTo()
        composeTestRule.onNodeWithContentDescription("Saved").assertIsDisplayed()
    }

    @Test
    fun shareMeter_counts_shared_metrics() {
        composeTestRule.setContent {
            CoupleFitTheme {
                ShareMeter(
                    flags = listOf(true, false, true, true, false),
                    accents = List(5) { VeriPalette.Jade },
                    partnerName = "Taylor"
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("3 of 5 metrics shared with Taylor").assertExists()
    }

    @Test
    fun copyChip_confirms() {
        var copied = false
        composeTestRule.setContent {
            CoupleFitTheme { CopyChip(onCopy = { copied = true }) }
        }

        // Hold the clock so the 1.6 s confirmation cannot time out before the assertion.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithText("Copy").performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        assertTrue(copied)
        composeTestRule.onNodeWithText("Copied").assertExists()
    }

    @Test
    fun hero_linked_shows_partner_and_sync() {
        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleHeroCard(
                    userName = "TaleOrbit", userPhotoUrl = null, partnerName = "Taylor Jordan", isLinked = true,
                    syncLabel = "Synced 9:41 AM", onChangePhoto = {}, onPair = {}, reduceMotion = true
                )
            }
        }

        composeTestRule.onNodeWithText("Linked with Taylor Jordan", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Synced 9:41 AM", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Pair with partner").assertDoesNotExist()
    }

    @Test
    fun hero_not_linked_offers_pairing() {
        var paired = false
        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleHeroCard(
                    userName = "TaleOrbit", userPhotoUrl = null, partnerName = "", isLinked = false,
                    syncLabel = "Not synced yet", onChangePhoto = {}, onPair = { paired = true }, reduceMotion = false
                )
            }
        }

        composeTestRule.onNodeWithText("Not paired yet", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Pair with partner").performClick()
        assertTrue(paired)
    }

    @Test
    fun hero_avatar_opens_photo_picker() {
        var opened = false
        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleHeroCard(
                    userName = "TaleOrbit", userPhotoUrl = null, partnerName = "Taylor", isLinked = true,
                    syncLabel = "Synced 9:41 AM", onChangePhoto = { opened = true }, onPair = {}, reduceMotion = true
                )
            }
        }

        composeTestRule.onNode(
            SemanticsMatcher("opens the photo picker") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == "Change profile photo"
            }
        ).performClick()
        assertTrue(opened)
    }

    @Test
    fun hero_title_is_capped_at_two_lines() {
        val longName = "A".repeat(200)
        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleHeroCard(
                    userName = "TaleOrbit", userPhotoUrl = null, partnerName = longName, isLinked = true,
                    syncLabel = "Synced 9:41 AM", onChangePhoto = {}, onPair = {}, reduceMotion = true
                )
            }
        }

        val height = composeTestRule.onNodeWithText("Linked with $longName", useUnmergedTree = true)
            .getUnclippedBoundsInRoot().height
        assertTrue("title is $height tall", height <= 64.dp)
    }
}
