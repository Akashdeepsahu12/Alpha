package com.couplefit.ui.dashboard

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.couplefit.ui.components.NotificationPermissionRationaleDialog
import com.couplefit.ui.challenge.ChallengeViewModel
import com.couplefit.ui.challenge.SideBySideChallengeCard
import com.couplefit.ui.challenge.StartChallengeDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import com.couplefit.ui.components.AstryxRefreshIndicator
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.couplefit.ui.components.NumberPopInCounter
import com.couplefit.ui.components.NumberPopInText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import com.couplefit.ui.components.ActivityRing
import com.couplefit.ui.components.MotionArcProgressGauge
import com.couplefit.ui.components.MotionPillChip
import com.couplefit.ui.components.WeeklyStreakRow
import com.couplefit.ui.components.ChartDataPoint
import com.couplefit.ui.challenge.ActiveChallengePreviewCard
import com.couplefit.ui.components.InteractiveChart
import com.couplefit.ui.components.ConfettiParticleExplosion
import com.couplefit.ui.components.FloatingHeartCheerCluster
import com.couplefit.ui.components.MedicationDuePill
import com.couplefit.ui.components.QuickNudgeRow
import com.couplefit.ui.components.AnimatedSettingsIcon
import com.couplefit.ui.components.AnimatedHeartIcon
import com.couplefit.ui.components.AnimatedFootstepsIcon
import com.couplefit.ui.components.AnimatedActivityIcon
import com.couplefit.ui.components.NudgeButton
import com.couplefit.ui.components.LiveHeartRateEmptyWaveform
import androidx.compose.ui.text.style.TextOverflow
import com.couplefit.ui.healthconnect.HealthConnectViewModel
import com.couplefit.ui.healthconnect.HealthDashboardUiState
import com.couplefit.ui.theme.*
import com.couplefit.ui.theme.LiquiTokens
import com.couplefit.ui.theme.liquiGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import com.couplefit.ui.veri.veriHaptic

@OptIn(
    ExperimentalMaterialApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalFoundationApi::class
)
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = false,
    onToggleDarkTheme: () -> Unit = {},
    reduceMotion: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onViewAllChallenges: () -> Unit = {},
    healthConnectViewModel: HealthConnectViewModel = hiltViewModel(),
    challengeViewModel: ChallengeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val healthData by healthConnectViewModel.dashboardState.collectAsState()
    val challengeState by challengeViewModel.uiState.collectAsState()
    // Metric opened full screen from a Today card (null = closed).
    var openMetric by remember { mutableStateOf<com.couplefit.ui.veri.VeriMetric?>(null) }
    var showStartChallengeDialog by remember { mutableStateOf(false) }
    var showSyncSheet by remember { mutableStateOf(false) }

    LaunchedEffect(healthData.coupleId, healthData.partnerId) {
        challengeViewModel.observeChallenges(
            coupleId = healthData.coupleId,
            partnerUid = healthData.partnerId
        )
    }

    if (showStartChallengeDialog) {
        StartChallengeDialog(
            onDismiss = { showStartChallengeDialog = false },
            onStartChallenge = { type, goal ->
                challengeViewModel.createChallenge(
                    coupleId = healthData.coupleId,
                    type = type,
                    goal = goal
                )
            }
        )
    }

    var showNotificationRationale by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            } else {
                false
            }
        )
    }

    if (showNotificationRationale) {
        NotificationPermissionRationaleDialog(
            onDismiss = { showNotificationRationale = false },
            onPermissionResult = { _ ->
                showNotificationRationale = false
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        healthConnectViewModel.checkStatusAndFetchData()
    }

    // Unified app-open & resume trigger for transitions.dev Number Pop-In animation (POP-01)
    var popInTrigger by rememberSaveable { mutableIntStateOf(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                healthConnectViewModel.onAppForeground()
                healthConnectViewModel.onDashboardResumed()
                popInTrigger++ // Triggers pop-in animation every time the app opens or resumes
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val visibleState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }
    
    var syncTrigger by remember { mutableStateOf(0) }
    var isExplicitRefresh by remember { mutableStateOf(true) } // True on initial load and pull-to-refresh

    // Reset explicit refresh after animations finish (approximate)
    LaunchedEffect(syncTrigger, visibleState.isIdle) {
        if (visibleState.isIdle && isExplicitRefresh) {
            delay(1500) // Wait for animations to finish
            isExplicitRefresh = false
        }
    }

    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pullRefreshState = rememberPullRefreshState(
        refreshing = healthData.isSyncing,
        onRefresh = {
            isExplicitRefresh = true
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            // User-driven immediate forced sync with Firebase backend and Health Connect (USR-01)
            healthConnectViewModel.checkStatusAndFetchData(force = true)
            syncTrigger++
        }
    )

    if (showSyncSheet) {
        com.couplefit.ui.veri.VeriSyncSheet(
            partnerName = healthData.partnerName,
            reduceMotion = reduceMotion,
            onSync = {
                isExplicitRefresh = true
                healthConnectViewModel.checkStatusAndFetchData(force = true)
                syncTrigger++
            },
            onDismiss = { showSyncSheet = false }
        )
    }

    val todayFormatted = remember {
        try {
            LocalDate.now().format(
                DateTimeFormatter.ofPattern("EEEE, MMMM d").withLocale(Locale.getDefault())
            )
        } catch (e: Exception) {
            "TODAY"
        }
    }

    Box(modifier = modifier.fillMaxSize().pullRefresh(pullRefreshState)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
        ) {
            // Header with Date Overline, Title & Settings Icon
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md)
                    .padding(bottom = AppSpacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = todayFormatted,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )

                    // Settings Gear Icon (Emancipated Floating Glyph - TST-04)
                    IconButton(
                        onClick = veriHaptic(onOpenSettings),
                        modifier = Modifier
                            .size(44.dp)
                            .semantics { contentDescription = "Open Settings" }
                    ) {
                        AnimatedSettingsIcon(
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface,
                            isSpinning = isExplicitRefresh,
                            reduceMotion = reduceMotion
                        )
                    }
                }

                Spacer(modifier = Modifier.height(AppSpacing.xxs))

                Text(
                    text = "Today's Pulse",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Phase 74 1-Tap Sync Diagnostic Banner (DIAG-01)
            com.couplefit.ui.dashboard.components.SyncDiagnosticBanner(
                diagnostic = healthData.syncDiagnostic,
                onPrimaryActionClick = { blockerType ->
                    when (blockerType) {
                        com.couplefit.ui.dashboard.components.SyncBlockerType.SDK_UPDATE_REQUIRED -> {
                            com.couplefit.util.HealthSyncIntentHelper.openHealthConnectSettingsOrStore(context)
                        }
                        com.couplefit.ui.dashboard.components.SyncBlockerType.PERMISSION_REVOKED -> {
                            permissionLauncher.launch(healthConnectViewModel.permissions)
                        }
                        com.couplefit.ui.dashboard.components.SyncBlockerType.SHARING_DISABLED -> {
                            healthConnectViewModel.enableAllTelemetrySharing()
                        }
                        com.couplefit.ui.dashboard.components.SyncBlockerType.EMPTY_HUB_FEEDER_UNLINKED -> {
                            val opened = com.couplefit.util.HealthSyncIntentHelper.openPrimaryFeederApp(context)
                            if (!opened) {
                                com.couplefit.util.HealthSyncIntentHelper.openHealthConnectSettingsOrStore(context)
                            }
                        }
                        com.couplefit.ui.dashboard.components.SyncBlockerType.BATTERY_OPTIMIZED -> {
                            com.couplefit.util.HealthSyncIntentHelper.requestIgnoreBatteryOptimizations(context)
                        }
                        com.couplefit.ui.dashboard.components.SyncBlockerType.NONE -> Unit
                    }
                }
            )

            // Contextual "Medication Due" Pill (CSA-03 / Tree Test TS-04)
            // Gated strictly to +/- 1 hour around scheduled dose time (CPX-02)
            var isMedicationDismissed by remember { mutableStateOf(false) }
            val isWithinMedicationWindow = remember {
                com.couplefit.ui.components.isWithinDoseWindow("08:00 AM", 60)
            }
            // Disabled until medication schedules are real data: it showed every user a
            // "Vitamin D3 due" prompt at 8 AM whose Log button saved nothing.
            val medicationTrackingConnected = false
            if (medicationTrackingConnected && !isMedicationDismissed && isWithinMedicationWindow) {
                MedicationDuePill(
                    medicationName = "Vitamin D3",
                    scheduledTime = "08:00 AM",
                    enforceTimeWindow = true,
                    onLogDose = {
                        // In production, persists to medication log
                    },
                    onDismiss = {
                        isMedicationDismissed = true
                    }
                )
            }

            // Nudge Confirmation Banner
            AnimatedVisibility(
                visible = healthData.nudgeSentMessage != null,
                enter = fadeIn() + slideInVertically(),
                exit = androidx.compose.animation.fadeOut()
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md)
                        .padding(bottom = AppSpacing.sm),
                    shape = RoundedCornerShape(AppSpacing.md),
                    colors = CardDefaults.cardColors(containerColor = SystemGreen.copy(alpha = 0.15f)),
                    border = BorderStroke(1.dp, SystemGreen.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedHeartIcon(
                            modifier = Modifier.size(20.dp),
                            tint = SystemGreen,
                            isPulsing = true,
                            reduceMotion = reduceMotion
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = healthData.nudgeSentMessage ?: "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = SystemGreen
                        )
                    }
                }
            }


            // The diagnostic banner above already covers these two blockers when it has detected
            // them; the notices below stand in only when it hasn't, so each problem shows one card.
            val bannerBlocker = healthData.syncDiagnostic.blockerType

            // 1. Health Connect missing or outdated
            if (!healthData.isHealthConnectAvailable &&
                bannerBlocker != com.couplefit.ui.dashboard.components.SyncBlockerType.SDK_UPDATE_REQUIRED
            ) {
                com.couplefit.ui.veri.VeriNoticeCard(
                    title = "Health Connect needed",
                    body = "Install or update Health Connect so Alpha can read your steps and heart rate.",
                    actionLabel = "Get app",
                    onAction = { healthConnectViewModel.openHealthConnect(context) },
                    accent = VeriPalette.Spike,
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.md)
                        .padding(bottom = AppSpacing.sm)
                )
            }

            // 2. Health Connect present but read permissions not granted yet
            if (healthData.isHealthConnectAvailable && !healthData.hasPermissions &&
                bannerBlocker != com.couplefit.ui.dashboard.components.SyncBlockerType.PERMISSION_REVOKED
            ) {
                com.couplefit.ui.veri.VeriNoticeCard(
                    title = "Connect your health data",
                    body = "Allow read access to steps and heart rate. Alpha never writes to Health Connect.",
                    actionLabel = "Allow",
                    onAction = {
                        try {
                            permissionLauncher.launch(healthConnectViewModel.permissions)
                        } catch (e: Exception) {
                            healthConnectViewModel.openHealthConnect(context)
                        }
                    },
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.md)
                        .padding(bottom = AppSpacing.sm)
                )
            }

            // Veri couple bento: combined, you, partner, heart rate, active minutes.
            // The live pill opens the hold-to-sync sheet (forced Health Connect + Firebase sync).
            val shortSync = if (healthData.isSyncing) {
                "Syncing…"
            } else healthData.lastSyncedAt?.let {
                "Synced " + DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(it)
            } ?: "Tap to sync"
            // Veri live graph head: You / Us / Partner chips, dot-matrix steps, drifting wave.
            com.couplefit.ui.veri.VeriLiveHero(
                userName = healthData.userName,
                partnerName = healthData.partnerName,
                userSteps = healthData.steps,
                partnerSteps = healthData.partnerSteps,
                pulseKey = healthData.lastSyncedAt,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .padding(horizontal = AppSpacing.md)
                    .padding(top = AppSpacing.sm, bottom = AppSpacing.lg)
            )
            com.couplefit.ui.veri.CouplePulseGrid(
                userSteps = healthData.steps,
                userProgress = healthData.stepsProgress,
                partnerName = healthData.partnerName,
                partnerSteps = healthData.partnerSteps,
                partnerProgress = healthData.partnerStepsProgress,
                heartRate = healthData.averageHeartRate.toInt(),
                activeMinutes = healthData.activeMinutes + healthData.partnerActiveMinutes,
                syncLabel = shortSync,
                isSyncing = healthData.isSyncing,
                onOpenSync = { showSyncSheet = true },
                reduceMotion = reduceMotion,
                partnerSyncNote = healthData.partnerSyncNote,
                modifier = Modifier
                    .padding(horizontal = AppSpacing.md)
                    .padding(bottom = AppSpacing.md),
                onOpen = { card ->
                    openMetric = when (card) {
                        com.couplefit.ui.veri.PulseCard.Together -> com.couplefit.ui.veri.VeriMetric.Together
                        com.couplefit.ui.veri.PulseCard.You, com.couplefit.ui.veri.PulseCard.Partner -> com.couplefit.ui.veri.VeriMetric.Steps
                        com.couplefit.ui.veri.PulseCard.Heart -> com.couplefit.ui.veri.VeriMetric.HeartRate
                        com.couplefit.ui.veri.PulseCard.Active -> com.couplefit.ui.veri.VeriMetric.ActiveMinutes
                    }
                }
            )

            // Couple pace: yesterday vs today on one track; the slide pill cheers the partner.
            val paceToday = healthData.steps + healthData.partnerSteps
            val pacePrevious = healthData.yesterdaySteps + healthData.yesterdayPartnerSteps
            // First name keeps "Slide to cheer …" from truncating on a phone-width pill.
            val pacePartner = com.couplefit.domain.model.firstNameOf(healthData.partnerName)
            com.couplefit.ui.veri.GlassCompareCard(
                title = "Couple pace",
                subtitle = shortSync,
                previous = pacePrevious,
                today = paceToday,
                unit = "steps",
                actionLabel = "Slide to cheer $pacePartner",
                onAction = {
                    healthConnectViewModel.sendNudgeToPartner(
                        if (paceToday >= pacePrevious) "We're ahead of yesterday — keep going!"
                        else "Let's catch yesterday's pace together"
                    )
                },
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .padding(horizontal = AppSpacing.md)
                    .padding(bottom = AppSpacing.md)
            )

            // Veri website card 02: live heart-rate tick strip; opens the heart-rate view.
            com.couplefit.ui.veri.VeriLiveMonitorCard(
                heartRatePoints = healthData.heartRatePoints,
                partnerHeartRate = healthData.partnerAverageHeartRate.toInt(),
                reduceMotion = reduceMotion,
                onOpen = { openMetric = com.couplefit.ui.veri.VeriMetric.HeartRate },
                modifier = Modifier
                    .padding(horizontal = AppSpacing.md)
                    .padding(bottom = AppSpacing.md)
            )

            // Warm Day-1 Onboarding / Cold-Start Guidance Card (WF-06, GLS-07, LAY-01)
            if (healthData.steps == 0L) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md)
                        .padding(bottom = AppSpacing.sm)
                        .iosGlass(shape = RoundedCornerShape(AppSpacing.md)),
                    shape = RoundedCornerShape(AppSpacing.md),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(VeriPalette.Lime))
                            Column {
                                val pName = healthData.partnerName.ifBlank { "Partner" }
                                val morningSubtitle = if (healthData.steps == 0L && healthData.partnerSteps == 0L && (healthData.yesterdaySteps > 0L || healthData.yesterdayPartnerSteps > 0L)) {
                                    "Yesterday: You ${"%,d".format(healthData.yesterdaySteps)} steps • $pName ${"%,d".format(healthData.yesterdayPartnerSteps)} steps."
                                } else {
                                    "Take your first morning steps with your partner."
                                }
                                Text(
                                    text = "A fresh day together",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = morningSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        // Writes synthetic Health Connect records: a developer aid, never shipped to users.
                        if (com.couplefit.BuildConfig.DEBUG) Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = veriHaptic { healthConnectViewModel.writeMockData(1000L) },
                                shape = RoundedCornerShape(AppSpacing.sm)
                            ) {
                                Text("+1k Steps", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = veriHaptic { healthConnectViewModel.addSamplePartnerSteps(1000L) },
                                shape = RoundedCornerShape(AppSpacing.sm)
                            ) {
                                val pName = healthData.partnerName.ifBlank { "Partner" }
                                Text("+1k $pName", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Veri lower half: who is ahead, cheers, active challenge. Replaces the old three-page
            // pager (side-by-side / my stats / partner stats) and its horseshoe dials.
            com.couplefit.ui.veri.VeriTodayDetails(
                userName = healthData.userName,
                partnerName = healthData.partnerName,
                mySteps = healthData.steps,
                partnerSteps = healthData.partnerSteps,
                partnerHasTodayData = healthData.partnerSyncNote == null,
                challenge = challengeState.activeChallenge,
                onSendCheer = { cheer -> healthConnectViewModel.sendNudgeToPartner(cheer) },
                onOpenChallenges = onViewAllChallenges,
                onOpenTogether = { openMetric = com.couplefit.ui.veri.VeriMetric.Together },
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .padding(horizontal = AppSpacing.md)
                    .padding(top = AppSpacing.sm)
            )

            
            // Dock scroll clearance (GLS-10, APL-03). The dock sits above the gesture bar, so the
            // clearance must too; without the inset the last card ended under the dock.
            Spacer(modifier = Modifier.navigationBarsPadding().height(96.dp))
        }
        
        // Custom Astryx Animated Refresh Indicator (AST-01)
        AstryxRefreshIndicator(
            refreshing = healthData.isSyncing,
            state = pullRefreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        )

        com.couplefit.ui.veri.VeriMetricDetailHost(
            metric = openMetric,
            userName = healthData.userName,
            partnerName = healthData.partnerName,
            reduceMotion = reduceMotion,
            onDismiss = { openMetric = null }
        )
    }
}

// =========================================================================
// Backward-compatible delegates for package com.couplefit.ui.dashboard
// Underlying implementations modularized in com.couplefit.ui.dashboard.components.* (KRP-02)
// =========================================================================

@Composable
fun StatCard(
    title: String,
    subtitle: String = "",
    stepsProgress: Float,
    exerciseProgress: Float,
    stepsCount: Long? = null,
    activeMinutesCount: Long? = null,
    caloriesCount: Long? = null,
    onSyncClick: (() -> Unit)? = null,
    onAddSampleStepsClick: (() -> Unit)? = null,
    animTrigger: Any? = null,
    isExplicitRefresh: Boolean = true,
    reduceMotion: Boolean = false,
    staggerIndex: Int = 0,
    isPartner: Boolean = false,
    modifier: Modifier = Modifier
) = com.couplefit.ui.dashboard.components.StatCard(
    title = title,
    subtitle = subtitle,
    stepsProgress = stepsProgress,
    exerciseProgress = exerciseProgress,
    stepsCount = stepsCount,
    activeMinutesCount = activeMinutesCount,
    caloriesCount = caloriesCount,
    onSyncClick = onSyncClick,
    onAddSampleStepsClick = onAddSampleStepsClick,
    animTrigger = animTrigger,
    isExplicitRefresh = isExplicitRefresh,
    reduceMotion = reduceMotion,
    staggerIndex = staggerIndex,
    isPartner = isPartner,
    modifier = modifier
)

@Composable
fun SideBySideActivityCard(
    healthData: HealthDashboardUiState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    animTrigger: Any? = null,
    onSendCheer: (String) -> Unit = {},
    onPingPartner: () -> Unit = {}
) = com.couplefit.ui.dashboard.components.SideBySideActivityCard(
    healthData = healthData,
    reduceMotion = reduceMotion,
    modifier = modifier,
    animTrigger = animTrigger,
    onSendCheer = onSendCheer,
    onPingPartner = onPingPartner
)

@Composable
fun TelemetryDiagnosticDialog(
    partnerName: String,
    lastUpdatedLabel: String,
    isStale: Boolean,
    onDismiss: () -> Unit,
    onPingPartner: () -> Unit
) = com.couplefit.ui.dashboard.components.TelemetryDiagnosticDialog(
    partnerName = partnerName,
    lastUpdatedLabel = lastUpdatedLabel,
    isStale = isStale,
    onDismiss = onDismiss,
    onPingPartner = onPingPartner
)

@Composable
fun PartnerOfflineCard(
    partnerName: String,
    partnerSteps: Long,
    partnerActiveMinutes: Long,
    partnerCalories: Long,
    partnerAvgHr: Double,
    lastUpdatedLabel: String,
    animTrigger: Any? = null,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) = com.couplefit.ui.dashboard.components.PartnerOfflineCard(
    partnerName = partnerName,
    partnerSteps = partnerSteps,
    partnerActiveMinutes = partnerActiveMinutes,
    partnerCalories = partnerCalories,
    partnerAvgHr = partnerAvgHr,
    lastUpdatedLabel = lastUpdatedLabel,
    animTrigger = animTrigger,
    reduceMotion = reduceMotion,
    modifier = modifier
)

@Composable
fun MetricPill(
    label: String,
    value: String,
    color: Color,
    animTrigger: Any? = null,
    reduceMotion: Boolean = false,
    glyph: String? = null
) = com.couplefit.ui.dashboard.components.MetricPill(
    label = label,
    value = value,
    color = color,
    animTrigger = animTrigger,
    reduceMotion = reduceMotion,
    glyph = glyph
)

@Composable
fun OrbitalSyncPulse(
    isSyncing: Boolean,
    modifier: Modifier = Modifier
) = com.couplefit.ui.dashboard.components.OrbitalSyncPulse(
    isSyncing = isSyncing,
    modifier = modifier
)
