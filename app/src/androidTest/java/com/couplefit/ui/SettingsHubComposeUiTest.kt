package com.couplefit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.couplefit.data.local.MetricSharingPreferences
import com.couplefit.data.model.UserSession
import com.couplefit.ui.auth.AuthUiState
import com.couplefit.ui.settings.*
import com.couplefit.ui.theme.CoupleFitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Instrumented UI tests for IA-03, IA-04, IA-10, SET-PAIR-01 / SET-FAKE-01 and the Phase 84 redesign:
 * - The Veri tab bar shows all four tabs and switches the active tab; at large text it wraps to two rows.
 * - Couple: paired, "Switch partner", unlink and sign out reach their callbacks. Not paired, there is nothing
 *   to unlink or switch (the couple hero offers pairing; SettingsComponentsUiTest covers it).
 * - Sync: the real sharing switches, one toggleable row each; the unwired sync schedule is gone.
 * - Display: appearance and motion; the unwired notification and units switches are gone.
 * - Privacy: transparency and delete; the unwired lock and export rows are gone.
 */
class SettingsHubComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun settingsHubBar_renders_all_four_pills_and_handles_selection() {
        var selectedHub by mutableStateOf(SettingsHub.PARTNERSHIP)

        composeTestRule.setContent {
            CoupleFitTheme {
                SettingsHubBar(
                    activeHub = selectedHub,
                    onHubSelected = { selectedHub = it }
                )
            }
        }

        // All four tabs fit on screen, with no scrolling.
        composeTestRule.onNodeWithText("Couple").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sync").assertIsDisplayed()
        composeTestRule.onNodeWithText("Display").assertIsDisplayed()
        composeTestRule.onNodeWithText("Privacy").assertIsDisplayed()

        composeTestRule.onNodeWithText("Sync").performClick()
        assertEquals(SettingsHub.HEALTH_SYNC, selectedHub)

        composeTestRule.onNodeWithText("Display").performClick()
        assertEquals(SettingsHub.EXPERIENCE, selectedHub)

        composeTestRule.onNodeWithText("Privacy").performClick()
        assertEquals(SettingsHub.PRIVACY, selectedHub)

        composeTestRule.onNodeWithText("Couple").performClick()
        assertEquals(SettingsHub.PARTNERSHIP, selectedHub)
    }

    @Test
    fun settingsHubBar_wraps_to_two_rows_at_large_text() {
        var selectedHub by mutableStateOf(SettingsHub.PARTNERSHIP)

        composeTestRule.setContent {
            CoupleFitTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                    Box(Modifier.width(360.dp)) {
                        SettingsHubBar(activeHub = selectedHub, onHubSelected = { selectedHub = it })
                    }
                }
            }
        }

        // Four labels at 200% cannot share one row of a 360dp bar, so Display and Privacy drop to a second row.
        val couple = composeTestRule.onNodeWithText("Couple").getUnclippedBoundsInRoot()
        val display = composeTestRule.onNodeWithText("Display").getUnclippedBoundsInRoot()
        assertTrue("Display (top ${display.top}) sits below Couple (bottom ${couple.bottom})", display.top >= couple.bottom)
        composeTestRule.onAllNodes(isSelected()).assertCountEquals(1)

        // Moving to the other row still leaves exactly one selected tab.
        composeTestRule.onNodeWithText("Privacy").performClick()
        assertEquals(SettingsHub.PRIVACY, selectedHub)
        composeTestRule.onAllNodes(isSelected()).assertCountEquals(1)
    }

    @Test
    fun partnershipHub_paired_routes_switch_unlink_and_sign_out() {
        var pairingClicked = false
        var unlinkClicked = false
        var signOutClicked = false

        val testUiState = AuthUiState(
            userSession = UserSession(
                uid = "test_user_1",
                displayName = "Alex Morgan",
                email = "alex@couplefit.app",
                coupleId = "couple_101",
                partnerId = "partner_202"
            )
        )

        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PartnershipHubContent(
                        authUiState = testUiState,
                        partnerName = "Taylor Jordan",
                        isPartnerLinked = true,
                        onPairingClicked = { pairingClicked = true },
                        onUnlinkClicked = { unlinkClicked = true },
                        onSignOutClicked = { signOutClicked = true }
                    )
                }
            }
        }

        // Account row
        composeTestRule.onNodeWithText("Alex Morgan").assertIsDisplayed()
        composeTestRule.onNodeWithText("alex@couplefit.app").assertIsDisplayed()

        // Switching partner goes through the caller (unlink confirmation), never a code dialog
        composeTestRule.onNodeWithText("Switch partner").performScrollTo().performClick()
        assertTrue(pairingClicked)
        composeTestRule.onNodeWithText("Invite code").assertDoesNotExist()

        // Sign out
        composeTestRule.onNodeWithText("Sign out").performScrollTo().performClick()
        assertTrue(signOutClicked)

        // Unlink, from the danger zone
        composeTestRule.onNodeWithText("Unlink Taylor Jordan").performScrollTo().performClick()
        assertTrue(unlinkClicked)
    }

    @Test
    fun partnershipHub_not_paired_hides_unlink_and_switch() {
        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PartnershipHubContent(
                        authUiState = AuthUiState(
                            userSession = UserSession(uid = "test_user_2", displayName = "Sam Lee", email = "sam@couplefit.app")
                        ),
                        partnerName = "Partner",
                        isPartnerLinked = false,
                        onUnlinkClicked = {},
                        onSignOutClicked = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Danger zone").assertDoesNotExist()
        composeTestRule.onNodeWithText("Unlink partner").assertDoesNotExist()
        composeTestRule.onNodeWithText("Switch partner").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sign out").assertExists()
    }

    @Test
    fun healthSyncHub_renders_sharing_preferences_without_fake_schedule() {
        var toggledStepsValue: Boolean? = null

        val testSharingPrefs = MetricSharingPreferences(
            shareSteps = true,
            shareWorkouts = false,
            shareCalories = true,
            shareHr = true,
            shareSpo2 = false
        )

        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    HealthSyncHubContent(
                        hasPermissions = true,
                        onManagePermissions = {},
                        isSamsungConnected = false,
                        onToggleSamsung = {},
                        sharingPrefs = testSharingPrefs,
                        onToggleSteps = { toggledStepsValue = it },
                        onToggleWorkouts = {},
                        onToggleCalories = {},
                        onToggleHr = {},
                        onToggleSpo2 = {},
                        partnerName = "Taylor Jordan"
                    )
                }
            }
        }

        // Plates
        composeTestRule.onNodeWithText("Google Health Connect").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected").assertIsDisplayed()
        composeTestRule.onNodeWithText("Wearables").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Shared with Taylor Jordan").performScrollTo().assertIsDisplayed()

        // Sharing switches
        composeTestRule.onNodeWithText("Steps").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Workouts").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Calories").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Resting heart rate").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Blood oxygen").performScrollTo().assertIsDisplayed()

        // The sync schedule chips changed nothing (real sync is every 6 hours plus app open)
        composeTestRule.onNodeWithText("Background Sync Schedule").assertDoesNotExist()
        composeTestRule.onNodeWithText("Every 15 min").assertDoesNotExist()

        // A real (DataStore-backed) switch reports its state and its new value
        composeTestRule.onNodeWithText("Steps").performScrollTo().assertIsOn().performClick()
        assertEquals(false, toggledStepsValue)
    }

    @Test
    fun experienceHub_renders_appearance_without_unwired_switches() {
        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ExperienceHubContent(
                        isDarkTheme = true,
                        onToggleDarkTheme = {},
                        onToggleDarkThemeWithOrigin = null,
                        reduceMotion = false,
                        onToggleReduceMotion = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Appearance & motion").assertIsDisplayed()
        composeTestRule.onNodeWithText("Dark theme").assertIsDisplayed()
        composeTestRule.onNodeWithText("Reduce motion").assertIsDisplayed()
        composeTestRule.onNodeWithText("Notifications & alerts").assertDoesNotExist()
        composeTestRule.onNodeWithText("Metric System (km, kg)").assertDoesNotExist()
    }

    @Test
    fun privacyHub_opens_transparency_and_delete_without_fake_lock_or_export() {
        var openedTransparency = false
        var deleteAccountClicked = false

        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PrivacyHubContent(
                        onOpenTransparency = { openedTransparency = true },
                        onDeleteAccountClicked = { deleteAccountClicked = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Data rights & transparency").assertIsDisplayed()
        composeTestRule.onNodeWithText("Biometric App Lock").assertDoesNotExist()
        composeTestRule.onNodeWithText("Export My Telemetry Data (GDPR/CCPA JSON)").assertDoesNotExist()

        composeTestRule.onNodeWithText("Partner data transparency").performClick()
        assertTrue(openedTransparency)

        // The note says what deleting does: deleteUserData() clears the cloud and signs out; this phone keeps its data.
        composeTestRule.onNodeWithText("Erases your cloud data and signs you out. This can't be undone.").assertExists()
        composeTestRule.onNodeWithText("Delete my account").performScrollTo().performClick()
        assertTrue(deleteAccountClicked)
    }
}
