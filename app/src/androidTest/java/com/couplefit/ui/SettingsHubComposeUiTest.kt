package com.couplefit.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
 * Instrumented UI tests for IA-03, IA-04, IA-10 and SET-PAIR-01 / SET-FAKE-01:
 * - 4-Hub segmented navigation bar renders all pills and switches active hub.
 * - Hub 1: Partnership. Paired: "Re-link / Switch Partner", unlink and sign out reach their callbacks.
 *   Not paired: "Pair with partner" reaches the pairing callback and there is nothing to unlink.
 * - Hub 2: Health Sync & Sharing renders the real sharing switches; the unwired sync schedule is gone.
 * - Hub 3: App Experience renders appearance; the unwired notification and units switches are gone.
 * - Hub 4: Privacy & Safety opens transparency and delete; the unwired lock and export rows are gone.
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

        // Verify all 4 tabs exist
        composeTestRule.onNodeWithText("Partnership").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sync & Sharing").assertIsDisplayed()
        composeTestRule.onNodeWithText("Experience").assertIsDisplayed()
        composeTestRule.onNodeWithText("Privacy & Safety").performScrollTo().assertIsDisplayed()

        // Switch to Sync & Sharing
        composeTestRule.onNodeWithText("Sync & Sharing").performScrollTo().performClick()
        assertEquals(SettingsHub.HEALTH_SYNC, selectedHub)

        // Switch to Experience
        composeTestRule.onNodeWithText("Experience").performScrollTo().performClick()
        assertEquals(SettingsHub.EXPERIENCE, selectedHub)

        // Switch to Privacy & Safety
        composeTestRule.onNodeWithText("Privacy & Safety").performScrollTo().performClick()
        assertEquals(SettingsHub.PRIVACY, selectedHub)

        // Switch back to Partnership
        composeTestRule.onNodeWithText("Partnership").performScrollTo().performClick()
        assertEquals(SettingsHub.PARTNERSHIP, selectedHub)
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

        // Verify user profile info
        composeTestRule.onNodeWithText("Alex Morgan").assertIsDisplayed()
        composeTestRule.onNodeWithText("alex@couplefit.app").assertIsDisplayed()

        // Verify partner connection status
        composeTestRule.onNodeWithText("Linked with Taylor Jordan").assertIsDisplayed()

        // Switching partner goes through the caller (unlink confirmation), never a code dialog
        composeTestRule.onNodeWithText("Re-link / Switch Partner").performScrollTo().performClick()
        assertTrue(pairingClicked)
        composeTestRule.onNodeWithText("Invite code").assertDoesNotExist()

        // Verify sign out trigger
        composeTestRule.onNodeWithText("Sign Out").performScrollTo().performClick()
        assertTrue(signOutClicked)

        // Verify unlinking trigger
        composeTestRule.onNodeWithText("Unlink Taylor Jordan").performScrollTo().performClick()
        assertTrue(unlinkClicked)
    }

    @Test
    fun partnershipHub_not_paired_offers_pairing_and_hides_unlink() {
        var pairingClicked = false

        composeTestRule.setContent {
            CoupleFitTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PartnershipHubContent(
                        authUiState = AuthUiState(
                            userSession = UserSession(uid = "test_user_2", displayName = "Sam Lee", email = "sam@couplefit.app")
                        ),
                        partnerName = "Partner",
                        isPartnerLinked = false,
                        onPairingClicked = { pairingClicked = true },
                        onUnlinkClicked = {},
                        onSignOutClicked = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("Not paired yet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pair with partner").performScrollTo().performClick()
        assertTrue(pairingClicked)
        composeTestRule.onNodeWithText("Danger zone").assertDoesNotExist()
        composeTestRule.onNodeWithText("Unlink partner").assertDoesNotExist()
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
                        onToggleSpo2 = {}
                    )
                }
            }
        }

        // Verify section titles
        composeTestRule.onNodeWithText("Google Health Connect").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected").assertIsDisplayed()
        composeTestRule.onNodeWithText("Wearable bridges").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Granular partner metric sharing").performScrollTo().assertIsDisplayed()

        // Verify sharing metric items
        composeTestRule.onNodeWithText("Share Daily Step Count").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Share Active Workouts").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Share Caloric Burn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Share Resting Heart Rate").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Share Blood Oxygen (SpO2)").performScrollTo().assertIsDisplayed()

        // The sync schedule chips changed nothing (real sync is every 6 hours plus app open)
        composeTestRule.onNodeWithText("Background Sync Schedule").assertDoesNotExist()
        composeTestRule.onNodeWithText("Every 15 min").assertDoesNotExist()

        // A real (DataStore-backed) switch still reports its new value
        composeTestRule.onNodeWithText("Share Daily Step Count").performScrollTo().performClick()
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
        composeTestRule.onNodeWithText("Dark Theme").assertIsDisplayed()
        composeTestRule.onNodeWithText("Reduce Motion").assertIsDisplayed()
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

        composeTestRule.onNodeWithText("Partner Data Transparency & Shared Payloads [Inspect →]").performClick()
        assertTrue(openedTransparency)

        composeTestRule.onNodeWithText("Delete My Account & Telemetry").performScrollTo().performClick()
        assertTrue(deleteAccountClicked)
    }
}
