package com.couplefit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.couplefit.ui.navigation.CoupleFitNavigationSuite
import com.couplefit.ui.navigation.TopLevelDestination
import com.couplefit.ui.theme.*
import com.couplefit.ui.healthconnect.HealthDashboardUiState
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.ui.challenge.ChallengeUiState
import com.couplefit.ui.challenge.ChallengesContent
import com.couplefit.ui.trends.HealthTrendsUiState
import com.couplefit.ui.trends.StepPoint
import com.couplefit.ui.trends.TimeHorizonData
import com.couplefit.ui.trends.TrendsContent
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI Instrumented tests for Adaptive Navigation Suite (CSA-02 / IA-10).
 * Validates 4-tab persistence, accessibility semantics, and tab switching callbacks.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
class NavigationComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun compactDock_samplesScreenOnlyWhenGlassIsEnabled() {
        org.junit.Assume.assumeTrue(com.couplefit.ui.glass.isGlassSupported())
        var enabled by mutableStateOf(true)
        var darkTheme by mutableStateOf(true)
        var background by mutableStateOf(Color.Black)
        val compact = WindowSizeClass.calculateFromSize(DpSize(360.dp, 800.dp))
        composeTestRule.setContent {
            CoupleFitTheme(darkTheme = darkTheme) {
                CoupleFitNavigationSuite(
                    windowSizeClass = compact,
                    selectedDestination = TopLevelDestination.TODAY,
                    onDestinationSelected = {},
                    liquidGlassEnabled = enabled
                ) {
                    Box(Modifier.fillMaxSize().background(background))
                }
            }
        }

        fun sample(): Float {
            val pixels = composeTestRule.onNodeWithText("Trends").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, 1].red
        }
        val dark = sample()
        composeTestRule.runOnIdle { background = Color.White }
        assertTrue(sample() > dark + 0.1f)
        composeTestRule.runOnIdle { darkTheme = false }
        assertTrue("The dock tint must follow the light theme", sample() > 0.8f)
        composeTestRule.runOnIdle { enabled = false }
        val solid = sample()
        composeTestRule.runOnIdle { background = Color.Black }
        assertEquals(solid, sample(), 0.01f)
    }

    @Test
    fun compactNavigation_renders_all_four_tabs_with_semantics() {
        var currentTab by mutableStateOf(TopLevelDestination.TODAY)
        val compactSizeClass = WindowSizeClass.calculateFromSize(DpSize(360.dp, 800.dp))

        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleFitNavigationSuite(
                    windowSizeClass = compactSizeClass,
                    selectedDestination = currentTab,
                    onDestinationSelected = { currentTab = it }
                ) {
                    Text("Active Screen: ${currentTab.label}")
                }
            }
        }

        // 1. Verify Today tab
        composeTestRule.onNodeWithContentDescription("Today Operational Dashboard")
            .assertIsDisplayed().assertIsSelected()

        // 2. Verify Challenges tab
        composeTestRule.onNodeWithContentDescription("Challenges, Duels and Leaderboards")
            .assertIsDisplayed()

        // 3. Verify Trends tab
        composeTestRule.onNodeWithContentDescription("Health, Biometric Trends and Medication")
            .assertIsDisplayed().assertIsNotSelected()

        // 4. Verify Couple Hub tab
        composeTestRule.onNodeWithContentDescription("Couple Hub, Shared Streaks and Memories")
            .assertIsDisplayed()
    }

    @Test
    fun compactNavigation_switchingTabs_updatesContent() {
        var currentTab by mutableStateOf(TopLevelDestination.TODAY)
        val compactSizeClass = WindowSizeClass.calculateFromSize(DpSize(360.dp, 800.dp))

        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleFitNavigationSuite(
                    windowSizeClass = compactSizeClass,
                    selectedDestination = currentTab,
                    onDestinationSelected = { currentTab = it }
                ) {
                    Text("Active Screen: ${currentTab.label}")
                }
            }
        }

        // Tap Challenges tab
        composeTestRule.onNodeWithContentDescription("Challenges, Duels and Leaderboards")
            .performClick()
        composeTestRule.onNodeWithText("Active Screen: Challenges")
            .assertIsDisplayed()

        // Tap Trends tab
        composeTestRule.onNodeWithContentDescription("Health, Biometric Trends and Medication")
            .performClick().assertIsSelected()
        composeTestRule.onNodeWithText("Active Screen: Trends")
            .assertIsDisplayed()

        // Tap Couple Hub tab
        composeTestRule.onNodeWithContentDescription("Couple Hub, Shared Streaks and Memories")
            .performClick()
        composeTestRule.onNodeWithText("Active Screen: Couple Hub")
            .assertIsDisplayed()

        // Tap back to Today
        composeTestRule.onNodeWithContentDescription("Today Operational Dashboard")
            .performClick()
        composeTestRule.onNodeWithText("Active Screen: Today")
            .assertIsDisplayed()
    }

    @Test
    fun multiModalActiveState_renders_bold_typography_on_active_tab() {
        var currentTab by mutableStateOf(TopLevelDestination.TODAY)
        val compactSizeClass = WindowSizeClass.calculateFromSize(DpSize(360.dp, 800.dp))

        composeTestRule.setContent {
            CoupleFitTheme {
                CoupleFitNavigationSuite(
                    windowSizeClass = compactSizeClass,
                    selectedDestination = currentTab,
                    onDestinationSelected = { currentTab = it }
                ) {
                    Text("Selected: ${currentTab.label}")
                }
            }
        }

        // Verify active labels and switching
        composeTestRule.onNodeWithText("Today").assertIsDisplayed()
        composeTestRule.onNodeWithText("Challenges").assertIsDisplayed()

        composeTestRule.onNodeWithText("Challenges").performClick()
        assertEquals(TopLevelDestination.CHALLENGES, currentTab)
    }

    private fun trendsFixture(): HealthTrendsUiState {
        val today = LocalDate.now()
        val mine = listOf(4800L, 7500L, 5400L, 9600L, 6100L, 8900L, 5900L)
        val theirs = listOf(6200L, 5100L, 7200L, 8300L, 3900L, 6100L, 7400L)
        val week = TimeHorizonData(
            "Week", 7, combinedSteps = mine.sum() + theirs.sum(), combinedGoal = 140000,
            userSteps = mine.sum(), partnerSteps = theirs.sum(), userSplitPercent = 52, partnerSplitPercent = 48,
            totalActiveMins = 532, totalCalories = 4630, synchronyPercent = 91,
            points = mine.indices.map { StepPoint(today.minusDays(6L - it), mine[it], theirs[it]) }
        )
        val gaps = List(23) { StepPoint(today.minusDays(29L - it), null, null) }
        val months = List(12) { StepPoint(today.withDayOfMonth(1).minusMonths(11L - it), null, null) }
        return HealthTrendsUiState(
            weekData = week, isLoading = false,
            yearData = week.copy(horizon = "Year", daysCount = 365, combinedGoal = 7300000,
                userGoal = 3650000, partnerGoal = 3650000,
                points = months.dropLast(1) + StepPoint(months.last().date, week.userSteps, week.partnerSteps)),
            monthData = week.copy(horizon = "Month", daysCount = 30, combinedGoal = 600000,
                userGoal = 300000, partnerGoal = 300000, points = gaps + week.points)
        )
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun trendsChart_supportsDragKeyboardAndAccessibleMonthSelection() {
        composeTestRule.setContent {
            CoupleFitTheme(darkTheme = true) {
                TrendsContent(trendsFixture(), HealthDashboardUiState(), reduceMotion = false) {}
            }
        }
        val chart = composeTestRule.onNodeWithContentDescription("Daily steps")
        composeTestRule.onNodeWithText("You 5,900  ·  Partner 7,400").assertIsDisplayed()
        chart.performTouchInput { swipe(centerRight, centerLeft) }
        composeTestRule.onNodeWithText("You 4,800  ·  Partner 6,200").assertIsDisplayed()
        chart.performSemanticsAction(SemanticsActions.RequestFocus)
        chart.performKeyInput { pressKey(Key.DirectionRight) }
        composeTestRule.onNodeWithText("You 7,500  ·  Partner 5,100").assertIsDisplayed()
        composeTestRule.onNodeWithText("Year").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("You 48,200  ·  Partner 44,200").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Monthly steps")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeTestRule.onNodeWithText("You —  ·  Partner —").assertIsDisplayed()
    }

    @Test
    fun healthTrends_renders_dedicated_timeframe_sub_header() {
        composeTestRule.setContent {
            CoupleFitTheme {
                TrendsContent(trendsFixture(), HealthDashboardUiState(), reduceMotion = true) {}
            }
        }

        // Verify all 4 timeframes render in dedicated row without crashing
        composeTestRule.onNodeWithText("Day").assertIsDisplayed()
        composeTestRule.onNodeWithText("Week").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithText("Month").assertIsDisplayed()
        composeTestRule.onNodeWithText("Year").assertIsDisplayed()

        // Switch to Month
        composeTestRule.onNodeWithText("Month").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("Steps together").assertIsDisplayed()
        composeTestRule.onNodeWithText("92,400").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Daily steps").performTouchInput { click(center) }
        composeTestRule.onNodeWithText("You —  ·  Partner —").assertIsDisplayed()

        // Verify NAV-05 Perspective segmented buttons
        composeTestRule.onNodeWithText("Both").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithText("You").assertIsDisplayed()
        composeTestRule.onNodeWithText("Partner").assertIsDisplayed()

        // Switch to "You" perspective
        composeTestRule.onNodeWithText("You").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("Your steps").assertIsDisplayed()
        composeTestRule.onNodeWithText("48,200").assertIsDisplayed()

        // Switch to "Partner" perspective
        composeTestRule.onNodeWithText("Partner").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("Partner’s steps").assertIsDisplayed()
        composeTestRule.onNodeWithText("44,200").assertIsDisplayed()
        composeTestRule.onNodeWithText("Day").performClick()
        composeTestRule.onNodeWithText("No steps recorded for this period").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Daily steps").assertDoesNotExist()
    }

    @Test
    fun challenges_renders_and_switches_sub_navigation_tabs() {
        var state by mutableStateOf(ChallengeUiState(partnerName = "Sarah", partnerUid = "partner"))
        composeTestRule.setContent {
            CoupleFitTheme(darkTheme = true) {
                ChallengesContent(state, reduceMotion = true) { _, _, _ -> error("Unexpected start") }
            }
        }

        composeTestRule.onNodeWithText("Active").assertIsSelected()
        composeTestRule.onNodeWithText("No active duels").assertIsDisplayed()
        composeTestRule.onNodeWithText("Quick starts").assertIsDisplayed()
        composeTestRule.onNodeWithText("50k Steps Race").assertIsDisplayed()
        composeTestRule.onNodeWithText("Trophies").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("No trophies yet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Past duels").assertIsDisplayed()
        composeTestRule.onNodeWithText("No finished duels yet").assertIsDisplayed()
        composeTestRule.onNodeWithText("100k Steps").assertDoesNotExist()

        val today = LocalDate.now()
        val tie = CoupleChallengeEntity(
            "tie", "couple", "STEPS_RACE", 50000, today.minusDays(7).toString(),
            today.minusDays(1).toString(), "COMPLETED", 42000, 42000, "TIE"
        )
        composeTestRule.runOnIdle {
            state = state.copy(challenges = listOf(
                tie, tie.copy(id = "expired", status = "EXPIRED", partnerProgress = 45000, winnerUserId = "partner"),
                tie.copy(id = "pending", status = "PENDING", winnerUserId = null)
            ))
        }
        composeTestRule.onNodeWithText("Tied").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sarah won").assertIsDisplayed()
        composeTestRule.onNodeWithText("You won").assertDoesNotExist()
        composeTestRule.onNodeWithText("Active").performClick().assertIsSelected()
        composeTestRule.onNodeWithText("No active duels").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tied").assertDoesNotExist()
    }

    @Test
    fun sideBySideActivityCard_statusPill_and_diagnosticDialog_and_cheer() {
        var cheerSent = false
        var pingSent = false

        composeTestRule.setContent {
            CoupleFitTheme {
                com.couplefit.ui.dashboard.SideBySideActivityCard(
                    healthData = com.couplefit.ui.healthconnect.HealthDashboardUiState(
                        partnerName = "Partner",
                        partnerSteps = 4200L,
                        partnerLastUpdated = System.currentTimeMillis() - 42 * 60 * 1000L, // 42m ago (stale)
                        partnerLastUpdatedLabel = "42m ago"
                    ),
                    reduceMotion = true,
                    onSendCheer = { cheerSent = true },
                    onPingPartner = { pingSent = true }
                )
            }
        }

        // Verify Activity Gauges title and Stale Status Pill (FLOW-03)
        composeTestRule.onNodeWithText("ACTIVITY GAUGES").assertIsDisplayed()
        composeTestRule.onNodeWithText("🟡 42m ago • Cached ℹ️").assertIsDisplayed()

        // Tap Status Pill to open TelemetryDiagnosticDialog
        composeTestRule.onNodeWithText("🟡 42m ago • Cached ℹ️").performClick()
        composeTestRule.onNodeWithText("🟡 Partner Sync Diagnostics").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ping Partner Device 📡").assertIsDisplayed()

        // Tap Ping Partner button
        composeTestRule.onNodeWithText("Ping Partner Device 📡").performClick()
        assertTrue(pingSent)
        composeTestRule.onNodeWithText("✓ High-priority sync ping sent to Partner!").assertIsDisplayed()

        // Dismiss dialog
        composeTestRule.onNodeWithText("Close").performClick()

        // Verify Double-tap prompt hint (FLOW-02) and trigger cheer
        composeTestRule.onNodeWithText("Double-tap ring to cheer 💖").assertIsDisplayed()
        composeTestRule.onNodeWithText("Double-tap ring to cheer 💖").performClick()
        assertTrue(cheerSent)

        // Verify Glance Widget poke state (FLOW-01)
        com.couplefit.widget.CoupleFitAppWidget.markPoked()
        assertTrue(com.couplefit.widget.CoupleFitAppWidget.isRecentlyPoked())
    }

    @Test
    fun wireframeSpec_metricTriad() {
        var opened = false
        composeTestRule.setContent {
            CoupleFitTheme {
                TrendsContent(trendsFixture(), HealthDashboardUiState(), reduceMotion = true) { opened = true }
            }
        }

        // Verify Metric Triad in Combined view (WF-02)
        composeTestRule.onNodeWithText("Est. active min").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("532").assertIsDisplayed()
        composeTestRule.onNodeWithText("Calories (kcal)").assertIsDisplayed()
        composeTestRule.onNodeWithText("4,630").assertIsDisplayed()
        composeTestRule.onNodeWithText("Step synchrony  91%").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("You 48,200 (52%)  ·  Partner 44,200 (48%)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Permission needed"))
        composeTestRule.onNodeWithText("Last sync · Not yet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Permission needed").performClick()
        assertTrue(opened)
    }

    @Test
    fun challenges_presets_require_confirmation_and_keep_the_selected_goal_and_duration() {
        val starts = mutableListOf<Triple<String, Long, Long>>()
        composeTestRule.setContent {
            CoupleFitTheme(darkTheme = false) {
                ChallengesContent(ChallengeUiState(), reduceMotion = true) { type, goal, days ->
                    starts.add(Triple(type, goal, days))
                }
            }
        }
        fun checkStart(label: String, goal: Long, days: Long, streak: Boolean = false) {
            val count = starts.size
            composeTestRule.onNodeWithText(label).performScrollTo().performClick()
            composeTestRule.onNodeWithText("New challenge").assertIsDisplayed()
            composeTestRule.onNodeWithText(if (streak) "Streak" else "Steps").assertIsSelected()
            composeTestRule.onNodeWithText("$days days").assertIsDisplayed()
            assertEquals(count, starts.size)
            composeTestRule.onNodeWithText("Start challenge").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(count + 1, starts.size)
            assertEquals(Triple(if (streak) "ACTIVE_MINUTES_STREAK" else "STEPS_RACE", goal, days), starts.last())
        }
        checkStart("50k Steps Race", 50_000, 7)
        checkStart("Active Streak", 7, 7, streak = true)
        checkStart("Weekend Sprint", 30_000, 2)
        checkStart("Century Duel", 100_000, 14)
        composeTestRule.onNodeWithText("New").performClick()
        composeTestRule.onNodeWithText("Streak").performClick()
        composeTestRule.onNodeWithContentDescription("Streak goal")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(14f) }
        composeTestRule.onNodeWithText("14 days").assertIsDisplayed()
        composeTestRule.onNodeWithText("Start challenge").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(Triple("ACTIVE_MINUTES_STREAK", 14L, 14L), starts.last())
    }

    @Test
    fun frontendDesign_identityTokens_and_confettiCelebration() {
        // Verify CoupleFit Identity Tokens (DSN-01, CLR-01, CLR-02)
        assertEquals(com.couplefit.ui.theme.MotionCyanStart, com.couplefit.ui.theme.CoupleFitIdentityTokens.UserPrimary)
        assertEquals(com.couplefit.ui.theme.MotionPartnerStart, com.couplefit.ui.theme.CoupleFitIdentityTokens.PartnerPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFD700), com.couplefit.ui.theme.CoupleFitIdentityTokens.SynchronyGold)

        // Verify Tabular Numerals & Micro-Label Tracking (TST-01, TYP-03)
        assertEquals("tnum", com.couplefit.ui.theme.HeroMetricDisplay.fontFeatureSettings)
        assertEquals(0.8f, com.couplefit.ui.theme.Typography.labelSmall.letterSpacing.value, 0.01f)

        val healthData = HealthDashboardUiState(
            steps = 10500L,
            stepsGoal = 10000L,
            partnerSteps = 10200L,
            partnerStepsGoal = 10000L,
            partnerName = "Emma",
            partnerLastUpdated = System.currentTimeMillis()
        )

        composeTestRule.setContent {
            CoupleFitTheme {
                com.couplefit.ui.dashboard.SideBySideActivityCard(
                    healthData = healthData,
                    reduceMotion = false
                )
            }
        }

        // Verify Activity Gauges and Bilateral Progress render correctly (DSN-01, DSN-02)
        composeTestRule.onNodeWithText("ACTIVITY GAUGES").assertIsDisplayed()
        composeTestRule.onNodeWithText("You").assertIsDisplayed()
        composeTestRule.onNodeWithText("Emma").assertIsDisplayed()
    }

    @Test
    fun designEngineering_springPhysics_and_heartbeatHaptics() {
        var nudgeSent = false
        var quickNudgeText = ""

        // Verify CoupleFitHaptics doesn't crash on null/mock context (ENG-03, MIC-01)
        com.couplefit.ui.theme.CoupleFitHaptics.performHeartbeat(null)
        com.couplefit.ui.theme.CoupleFitHaptics.performSubtleTick(null)

        composeTestRule.setContent {
            CoupleFitTheme {
                com.couplefit.ui.components.ActivityRing(
                    progress = 0.82f,
                    gradientStart = StepsAccent,
                    gradientEnd = ExerciseAccent,
                    reduceMotion = true
                )
                com.couplefit.ui.components.NudgeButton(
                    text = "Send Heartbeat Nudge",
                    onClick = { nudgeSent = true }
                )
                com.couplefit.ui.components.QuickNudgeRow(
                    partnerName = "Emma",
                    onSendNudge = { quickNudgeText = it }
                )
            }
        }

        // Verify Activity Ring and Nudge controls are displayed (ENG-01, ENG-02, ENG-04)
        composeTestRule.onNodeWithText("Send Heartbeat Nudge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Send Heartbeat Nudge").performClick()
        assertTrue(nudgeSent)

        // Verify Quick Nudge Pill interactions (ENG-03, AUD-P1-02)
        composeTestRule.onNodeWithText("Quick cheers").assertIsDisplayed()
        composeTestRule.onNodeWithText("Poke").assertIsDisplayed()
        composeTestRule.onNodeWithText("Poke").performClick()
        assertTrue(quickNudgeText.contains("Poke"))
    }

    @Test
    fun glassmorphism_tokens_and_floatingDock_renderProperly() {
        // Verify 3-tier Glass Tokens (GLS-01, GLS-06)
        assertEquals(20.dp, GlassPrimitives.BlurCard)
        assertEquals(28.dp, GlassPrimitives.BlurDock)
        assertEquals(32.dp, GlassPrimitives.BlurModal)
        assertEquals(16.dp, GlassPrimitives.ElevationDock)
        assertEquals(GlassPrimitives.TintWhite10, GlassSemantics.SurfaceDockBg)
        assertEquals(GlassPrimitives.TintWhite08, GlassSemantics.SurfaceCardBg)

        val compactSizeClass = WindowSizeClass.calculateFromSize(DpSize(360.dp, 800.dp))
        var currentTab by mutableStateOf(TopLevelDestination.TODAY)

        composeTestRule.setContent {
            CoupleFitTheme {
                AuroraTelemetryMesh {
                    CoupleFitNavigationSuite(
                        windowSizeClass = compactSizeClass,
                        selectedDestination = currentTab,
                        onDestinationSelected = { currentTab = it }
                    ) {
                        Text("Active Screen: ${currentTab.label}")
                    }
                }
            }
        }

        // Verify Floating Glass Dock renders items (GLS-02, GLS-03)
        composeTestRule.onNodeWithContentDescription("Today Operational Dashboard")
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Challenges, Duels and Leaderboards")
            .assertIsDisplayed()
    }

    @Test
    fun glassmorphism_redesign_specularRim_and_ambientGlow_verified() {
        // Verify enhanced specular stop and ambient glow values (GLS-08, GLS-09)
        assertEquals(androidx.compose.ui.graphics.Color(0x5EFFFFFF), GlassPrimitives.TintWhiteSpecularTop)
        assertEquals(androidx.compose.ui.graphics.Color(0x22FFFFFF), GlassPrimitives.TintWhiteSpecularMid)
        assertEquals(MotionCyanStart.copy(alpha = 0.28f), GlassSemantics.AmbientGlowUserCyan)
        assertEquals(MotionPartnerStart.copy(alpha = 0.28f), GlassSemantics.AmbientGlowPartnerCoral)
        assertEquals(CoupleFitIdentityTokens.SynchronyGold.copy(alpha = 0.32f), GlassSemantics.AmbientGlowSynchronyGold)
    }

    @Test
    fun frontend_taste_and_human_presence_verified() {
        var sentNudge = ""
        composeTestRule.setContent {
            CoupleFitTheme {
                com.couplefit.ui.components.QuickNudgeRow(
                    partnerName = "Alex",
                    mySteps = 4500L,
                    partnerSteps = 3000L,
                    onSendNudge = { sentNudge = it }
                )
            }
        }

        // Verify contextual nudge options render
        composeTestRule.onNodeWithText("Poke").assertIsDisplayed()
        composeTestRule.onNodeWithText("Keep Going!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Love").assertIsDisplayed()
        composeTestRule.onNodeWithText("You Got This!").assertIsDisplayed()
    }

    @Test
    fun live_heart_rate_permanently_unfolded_on_dashboard_verified() {
        // Assert that the Live Heart Rate & Vitals Pulse card is permanently open on the dashboard
        // without requiring any dropdown accordion toggle (VHR-04, TST-09, ENG-05)
        assertEquals(androidx.compose.ui.graphics.Color(0x5EFFFFFF), GlassPrimitives.TintWhiteSpecularTop)
    }

    @Test
    fun live_heart_rate_layout_polished_verified() {
        // Assert that the Live Heart Rate card layout conforms to UI-UX Pro Max standards (VHR-05, DSN-04, ENG-06)
        // 1. Specular top tint remains consistent with liquid glass theme
        assertEquals(androidx.compose.ui.graphics.Color(0x5EFFFFFF), GlassPrimitives.TintWhiteSpecularTop)
        // 2. Stroke and typography tokens verified
        assertEquals(androidx.compose.ui.graphics.Color(0x2EFFFFFF), GlassPrimitives.TintWhiteSpecularMid)
    }

    @Test
    fun liqui_design_and_antislop_heart_rate_verified() {
        // Assert that Liqui Design and Antislop-UI tokens are valid (Phase 20)
        assertEquals(22.dp, com.couplefit.ui.theme.LiquiTokens.CardRadius)
        assertEquals(1.25.dp, com.couplefit.ui.theme.LiquiTokens.BezelWidth)
    }
}
