package com.couplefit.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.couplefit.BuildConfig
import com.couplefit.data.local.MetricSharingPreferences
import com.couplefit.ui.auth.AuthUiState
import com.couplefit.ui.auth.AuthViewModel
import com.couplefit.ui.components.AnimatedCheckIcon
import com.couplefit.ui.healthconnect.HealthConnectViewModel
import com.couplefit.ui.theme.*
import com.couplefit.ui.veri.AlphaMark
import com.couplefit.ui.veri.VeriBackChip
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriRhythmDots
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriSegmented
import com.couplefit.ui.veri.veriHaptic
import com.couplefit.ui.veri.veriPress
import com.couplefit.util.HealthSyncIntentHelper
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Settings in the Veri language (Phase 84): a couple hero, four sliding tabs of plates, and an entrance that
// rises once. State, callbacks and the five dialogs are the same as before the redesign.

/** "Saved" stays this long after the last change. */
private const val SAVED_NOTICE_MS = 1200L

/** The last stagger step: blocks later in reading order rise with it. */
private const val LAST_RISE_INDEX = 6

/** Wide screens keep the page at a readable measure. */
private val PageMaxWidth = 640.dp

/** VeriSegmented's inner padding on each side: the four labels share the width inside it. */
private val SegmentInset = 4.dp

private val AccountAvatarSize = 40.dp

private const val PRIVACY_POLICY_URL = "https://couplefit.app/privacy"

/** Sharing rows keep each metric's colour (DESIGN §2): steps and calories Magenta, workouts Lime, vitals Jade. */
private val ShareAccents = listOf(StepsAccent, ExerciseAccent, StepsAccent, VitalsAccent, VitalsAccent)

/**
 * Where a block sits in the page's entrance. [base] offsets a hub's own indices so its plates follow the tabs;
 * [animate] goes false after the first tab switch, when only the tab slide should move.
 */
internal data class SettingsRiseState(val base: Int, val animate: Boolean, val reduceMotion: Boolean)

internal val LocalSettingsRise = staticCompositionLocalOf { SettingsRiseState(0, animate = false, reduceMotion = true) }

/** Rises [content] in at [index] in the page's reading order, capped at the last stagger step. */
@Composable
internal fun SettingsRise(index: Int, content: @Composable () -> Unit) {
    val rise = LocalSettingsRise.current
    VeriRise(
        index = min(rise.base + index, LAST_RISE_INDEX),
        reduceMotion = rise.reduceMotion || !rise.animate,
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleDarkThemeWithOrigin: ((Boolean, Offset) -> Unit)? = null,
    reduceMotion: Boolean = false,
    onToggleReduceMotion: (Boolean) -> Unit = {},
    liquidGlassEnabled: Boolean = true,
    onToggleLiquidGlass: (Boolean) -> Unit = {},
    meshGradientEnabled: Boolean = false,
    onToggleMeshGradient: (Boolean) -> Unit = {},
    healthConnectViewModel: HealthConnectViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val healthData by healthConnectViewModel.dashboardState.collectAsState()
    val sharingPrefs by healthConnectViewModel.sharingPreferences.collectAsState(initial = MetricSharingPreferences())
    val authUiState by authViewModel.uiState.collectAsState()
    // A guest or "Explore the demo" couple is not a real link: there is nothing to unlink, so the
    // hero offers pairing instead (unlinking it could only fail). Only a real link reaches the dialog.
    val isDemoCouple = authUiState.userSession?.let { it.coupleId == "couple_demo" || it.partnerId == "partner_demo" } == true
    val hasRealLink = healthData.isPartnerLinked && !isDemoCouple

    var activeHub by remember { mutableStateOf(SettingsHub.PARTNERSHIP) }
    // The page rises in once; after the first tab switch only the tab slide moves.
    var riseOnEntry by remember { mutableStateOf(true) }
    var showPrivacyDetailScreen by remember { mutableStateOf(false) }
    var showUnlinkPartnerDialog by remember { mutableStateOf(false) }
    // True when the unlink was started from "Switch partner": same unlink, wording about what comes next.
    var unlinkToSwitchPartner by remember { mutableStateOf(false) }
    var unlinkConfirmationText by remember { mutableStateOf("") }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showSamsungBridgeDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    // Persistent & local UI toggles (rememberSaveable for rotation & process resilience - AUD-P1-03)
    val isSamsungConnected by authViewModel.isSamsungConnected.collectAsState()
    val customPhotoUri by authViewModel.customProfilePhotoUri.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                healthConnectViewModel.checkStatusAndFetchData(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Sync schedule, notification, units, biometric-lock and export controls are hidden until they are
    // wired to real behavior: they used to be screen-only state that reset on every visit.
    var savedBannerVisible by remember { mutableStateOf(false) }
    val savedBannerJob = remember { mutableStateOf<Job?>(null) }

    // Each change restarts the timer, so "Saved" stays until SAVED_NOTICE_MS after the last change.
    fun triggerAutoSaveNotice() {
        savedBannerJob.value?.cancel()
        savedBannerVisible = true
        savedBannerJob.value = coroutineScope.launch {
            delay(SAVED_NOTICE_MS)
            savedBannerVisible = false
        }
    }

    if (showPrivacyDetailScreen) {
        PrivacyTransparencyScreen(
            onNavigateBack = { showPrivacyDetailScreen = false },
            sharingPrefs = sharingPrefs,
            partnerName = healthData.partnerName,
            onUnlinkPartner = {
                authViewModel.unlinkPartner {
                    showPrivacyDetailScreen = false
                    onNavigateBack()
                }
            },
            onDeleteMyData = {
                authViewModel.deleteUserData {
                    showPrivacyDetailScreen = false
                    onNavigateBack()
                }
            },
            isUnlinking = authUiState.isLoading,
            isDeleting = authUiState.isLoading
        )
        return
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        healthConnectViewModel.checkStatusAndFetchData()
    }

    // The hero avatar and the account row share one photo picker.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            authViewModel.updateProfilePhoto(uri.toString())
            triggerAutoSaveNotice()
        }
    }
    val changePhoto: () -> Unit = {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val session = authUiState.userSession
    val syncTimeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()) }
    // Name the partner only for a real link: "Partner" is the placeholder before pairing.
    val sharingPartner = healthData.partnerName.takeIf { hasRealLink && it.isNotBlank() && it != "Partner" } ?: "your partner"

    CompositionLocalProvider(
        LocalSettingsRise provides SettingsRiseState(base = 0, animate = riseOnEntry, reduceMotion = reduceMotion)
    ) {
        SettingsPage(
            email = session?.email.orEmpty(),
            savedVisible = savedBannerVisible,
            onNavigateBack = onNavigateBack,
            reduceMotion = reduceMotion
        ) {
            SettingsRise(1) {
                CoupleHeroCard(
                    userName = session?.displayName.orEmpty(),
                    userPhotoUrl = customPhotoUri ?: session?.photoUrl,
                    partnerName = healthData.partnerName,
                    isLinked = hasRealLink,
                    syncLabel = settingsSyncLabel(healthData.isSyncing, healthData.lastSyncedAt, syncTimeFormatter),
                    onChangePhoto = changePhoto,
                    onPair = {
                        authViewModel.openPairing()
                        onNavigateBack()
                    },
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            SettingsRise(2) {
                SettingsHubBar(
                    activeHub = activeHub,
                    onHubSelected = {
                        riseOnEntry = false
                        activeHub = it
                    },
                    reduceMotion = reduceMotion
                )
            }
            AnimatedContent(
                targetState = activeHub,
                transitionSpec = { hubTransition(reduceMotion) },
                label = "SettingsHubTransition"
            ) { hub ->
                // On entry, a hub's plates rise right after the tabs (reading order 3 and on).
                CompositionLocalProvider(
                    LocalSettingsRise provides SettingsRiseState(base = 3, animate = riseOnEntry, reduceMotion = reduceMotion)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        when (hub) {
                            SettingsHub.PARTNERSHIP -> PartnershipHubContent(
                                authUiState = authUiState,
                                partnerName = healthData.partnerName,
                                isPartnerLinked = hasRealLink,
                                customPhotoUri = customPhotoUri,
                                onChangePhoto = changePhoto,
                                onPairingClicked = {
                                    unlinkToSwitchPartner = true
                                    showUnlinkPartnerDialog = true
                                },
                                onUnlinkClicked = {
                                    unlinkToSwitchPartner = false
                                    showUnlinkPartnerDialog = true
                                },
                                onSignOutClicked = { showSignOutDialog = true },
                                reduceMotion = reduceMotion
                            )
                            SettingsHub.HEALTH_SYNC -> HealthSyncHubContent(
                                hasPermissions = healthData.hasPermissions,
                                onManagePermissions = { permissionLauncher.launch(healthConnectViewModel.permissions) },
                                isSamsungConnected = isSamsungConnected,
                                onToggleSamsung = {
                                    authViewModel.setSamsungHealthBridge(it)
                                    if (it) showSamsungBridgeDialog = true
                                    triggerAutoSaveNotice()
                                },
                                sharingPrefs = sharingPrefs,
                                onToggleSteps = {
                                    healthConnectViewModel.updateShareSteps(it)
                                    triggerAutoSaveNotice()
                                },
                                onToggleWorkouts = {
                                    healthConnectViewModel.updateShareWorkouts(it)
                                    triggerAutoSaveNotice()
                                },
                                onToggleCalories = {
                                    healthConnectViewModel.updateShareCalories(it)
                                    triggerAutoSaveNotice()
                                },
                                onToggleHr = {
                                    healthConnectViewModel.updateShareHr(it)
                                    triggerAutoSaveNotice()
                                },
                                onToggleSpo2 = {
                                    healthConnectViewModel.updateShareSpo2(it)
                                    triggerAutoSaveNotice()
                                },
                                partnerName = sharingPartner,
                                reduceMotion = reduceMotion
                            )
                            SettingsHub.EXPERIENCE -> ExperienceHubContent(
                                isDarkTheme = isDarkTheme,
                                onToggleDarkTheme = onToggleDarkTheme,
                                onToggleDarkThemeWithOrigin = onToggleDarkThemeWithOrigin,
                                reduceMotion = reduceMotion,
                                onToggleReduceMotion = {
                                    onToggleReduceMotion(it)
                                    triggerAutoSaveNotice()
                                },
                                liquidGlassEnabled = liquidGlassEnabled,
                                onToggleLiquidGlass = {
                                    onToggleLiquidGlass(it)
                                    triggerAutoSaveNotice()
                                },
                                meshGradientEnabled = meshGradientEnabled,
                                onToggleMeshGradient = {
                                    onToggleMeshGradient(it)
                                    triggerAutoSaveNotice()
                                }
                            )
                            SettingsHub.PRIVACY -> PrivacyHubContent(
                                onOpenTransparency = { showPrivacyDetailScreen = true },
                                onDeleteAccountClicked = { showDeleteAccountDialog = true },
                                reduceMotion = reduceMotion
                            )
                        }
                    }
                }
            }
            SettingsRise(LAST_RISE_INDEX) {
                AboutAndSupportFooter(
                    context = context,
                    onOpenLicenses = { showLicensesDialog = true },
                    reduceMotion = reduceMotion
                )
            }
            Spacer(modifier = Modifier.height(AppSpacing.lg))
        }
    }

    // --- Modal Dialogs ---

    // 2-Step Strict Unlink Partner Dialog (CSA-07)
    if (showUnlinkPartnerDialog) {
        AlertDialog(
            modifier = Modifier.dialogMeasure(),
            onDismissRequest = {
                showUnlinkPartnerDialog = false
                unlinkConfirmationText = ""
            },
            title = {
                val pName = healthData.partnerName.ifBlank { "Partner" }
                Text(
                    if (unlinkToSwitchPartner) "Switch from $pName?" else "Unlink $pName?",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                val pName = healthData.partnerName.ifBlank { "your partner" }
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                    if (unlinkToSwitchPartner) {
                        Text(
                            "To pair again, Alpha first unlinks you from $pName.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text(
                        "Unlinking stops real-time telemetry sharing with $pName, closes all active duels, and freezes your couple streak.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (unlinkToSwitchPartner) {
                        Text(
                            "Then the pairing page opens, where you can invite a partner or enter their code.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Text(
                        "To confirm this permanent action, type \"UNLINK\" below:",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = unlinkConfirmationText,
                        onValueChange = { unlinkConfirmationText = it },
                        // A label, not a placeholder: it stays visible and names the field for TalkBack.
                        label = { Text("Type UNLINK to confirm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.error,
                            focusedLabelColor = MaterialTheme.colorScheme.error
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = veriHaptic {
                        showUnlinkPartnerDialog = false
                        val text = unlinkConfirmationText
                        unlinkConfirmationText = ""
                        if (text.trim().uppercase() == "UNLINK") {
                            authViewModel.unlinkPartner {
                                onNavigateBack()
                            }
                        }
                    },
                    enabled = unlinkConfirmationText.trim().uppercase() == "UNLINK",
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        disabledContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
                    )
                ) {
                    Text(if (unlinkToSwitchPartner) "Unlink and pair again" else "Permanently Unlink", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = veriHaptic {
                        showUnlinkPartnerDialog = false
                        unlinkConfirmationText = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Sign Out Dialog
    if (showSignOutDialog) {
        AlertDialog(
            modifier = Modifier.dialogMeasure(),
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out of Alpha") },
            text = { Text("Are you sure you want to sign out? Your local health telemetry will remain stored on this device.") },
            confirmButton = {
                Button(
                    onClick = veriHaptic {
                        showSignOutDialog = false
                        authViewModel.signOut()
                        onNavigateBack()
                    }
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = veriHaptic { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Permanent Data & Account Deletion Dialog
    if (showDeleteAccountDialog) {
        AlertDialog(
            modifier = Modifier.dialogMeasure(),
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Delete Account & Cloud Telemetry") },
            text = { Text("This will permanently purge your health aggregates, cloud connection, and couple streaks from Firestore. This action cannot be reversed.") },
            confirmButton = {
                Button(
                    onClick = veriHaptic {
                        showDeleteAccountDialog = false
                        authViewModel.deleteUserData {
                            onNavigateBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SystemRed)
                ) {
                    Text("Delete Forever", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = veriHaptic { showDeleteAccountDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Samsung Health Bridge Confirmation Dialog
    if (showSamsungBridgeDialog) {
        AlertDialog(
            modifier = Modifier.dialogMeasure(),
            onDismissRequest = { showSamsungBridgeDialog = false },
            icon = {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SystemGreen.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedCheckIcon(
                        modifier = Modifier.size(24.dp),
                        tint = SystemGreen,
                        reduceMotion = reduceMotion
                    )
                }
            },
            title = {
                Text("Samsung Bridge Active", fontWeight = FontWeight.Bold)
            },
            text = {
                Text("Samsung Health and Health Connect telemetry are bridged with Alpha.")
            },
            confirmButton = {
                Button(onClick = veriHaptic { showSamsungBridgeDialog = false }) {
                    Text("Done")
                }
            }
        )
    }

    // Open Source Licenses Dialog
    if (showLicensesDialog) {
        AlertDialog(
            modifier = Modifier.dialogMeasure(minWidth = 340.dp, maxWidth = 580.dp),
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source Acknowledgments") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("• AndroidX Jetpack Compose (Apache 2.0)")
                    Text("• Health Connect Client SDK (Apache 2.0)")
                    Text("• Google Firebase SDKs (Apache 2.0)")
                    Text("• Kotlin Coroutines & Flow (Apache 2.0)")
                    Text("• Hilt Dependency Injection (Apache 2.0)")
                }
            },
            confirmButton = {
                TextButton(onClick = veriHaptic { showLicensesDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

/**
 * The spring the tab container resizes on: SpringPhysical, which settles with under 1 % overshoot. The navigation
 * spring's ~16 % slid the footer over a shorter tab's last row on every switch.
 */
internal fun <T> hubResizeSpring(visibilityThreshold: T? = null): SpringSpec<T> = physicalSpring(visibilityThreshold)

/** Tabs slide a sixth of their width toward the newer tab's side and cross-fade; reduce motion swaps at once. */
private fun androidx.compose.animation.AnimatedContentTransitionScope<SettingsHub>.hubTransition(
    reduceMotion: Boolean
): ContentTransform {
    if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None using null
    val dir = hubSlideDirection(initialState, targetState)
    val slide = navigationSpring(IntOffset.VisibilityThreshold)
    return (slideInHorizontally(slide) { it / 6 * dir } + fadeIn(navigationSpring())) togetherWith
        (slideOutHorizontally(slide) { -it / 6 * dir } + fadeOut(navigationSpring())) using
        SizeTransform(clip = false) { _, _ -> hubResizeSpring(IntSize.VisibilityThreshold) }
}

/** The header row's height: the back chip's 48 dp, the line "Saved" is centred on. */
private val HeaderRowHeight = 48.dp

/**
 * The page frame: one scroll column at a readable width with the header (back chip, title) first, then [content].
 * "Saved" is pinned over the header row's end instead of scrolling with it, so a change far down the page, such as
 * a sharing switch, still shows it.
 */
@Composable
internal fun SettingsPage(
    email: String,
    savedVisible: Boolean,
    onNavigateBack: () -> Unit,
    reduceMotion: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.systemBars,
        containerColor = Color.Transparent
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .readableMeasure(PageMaxWidth)
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    SettingsRise(0) { SettingsHeader(email = email, onNavigateBack = onNavigateBack) }
                    content()
                }
            }
            // The header's width, inset and row height, so at the top of the page the pill sits where the row ends.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .readableMeasure(PageMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
                    .height(HeaderRowHeight),
                contentAlignment = Alignment.CenterEnd
            ) {
                SavedPill(visible = savedVisible, reduceMotion = reduceMotion)
            }
        }
    }
}

/** The back chip, then the signed-in email over "Your settings". [SettingsPage] pins "Saved" beside the chip. */
@Composable
private fun SettingsHeader(email: String, onNavigateBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        VeriBackChip(onClick = onNavigateBack)
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
            if (email.isNotBlank()) {
                Text(
                    text = email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            VeriLeadTitle(lead = "Your", main = "settings", modifier = Modifier.semantics { heading() }, size = 34)
        }
    }
}

// ==========================================
// 4 COMPOSABLE HUBS IMPLEMENTATION (IA-03)
// ==========================================

/**
 * The four hub tabs as one Veri segmented bar. When a label at the current text size can't fit a quarter
 * of the bar, the bar becomes two rows of two tabs, so no label is ever clipped.
 */
@Composable
internal fun SettingsHubBar(
    activeHub: SettingsHub,
    onHubSelected: (SettingsHub) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false
) {
    val labels = remember { SettingsHub.entries.map { it.label } }
    val measurer = rememberTextMeasurer()
    // VeriSegmented draws its labels at 14 sp in the ambient text style.
    val labelStyle = LocalTextStyle.current.copy(fontSize = 14.sp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val rows = remember(maxWidth, labelStyle, density) {
            with(density) {
                hubBarRowCount(
                    availableWidth = (maxWidth - SegmentInset * 2).toPx(),
                    labelWidths = labels.map { measurer.measure(it, labelStyle).size.width.toFloat() },
                    segmentPadding = AppSpacing.sm.toPx()
                )
            }
        }
        if (rows == 1) {
            VeriSegmented(
                options = labels,
                selected = activeHub.ordinal,
                onSelect = { onHubSelected(SettingsHub.entries[it]) },
                reduceMotion = reduceMotion
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                labels.chunked(2).forEachIndexed { row, pair ->
                    val first = row * 2
                    VeriSegmented(
                        options = pair,
                        // Only the row holding the active tab shows a selection.
                        selected = (activeHub.ordinal - first).takeIf { it in pair.indices } ?: -1,
                        onSelect = { onHubSelected(SettingsHub.entries[first + it]) },
                        reduceMotion = reduceMotion
                    )
                }
            }
        }
    }
}

@Composable
internal fun PartnershipHubContent(
    authUiState: AuthUiState,
    partnerName: String,
    isPartnerLinked: Boolean,
    customPhotoUri: String? = null,
    onChangePhoto: () -> Unit = {},
    /** "Switch partner", shown only for a real link: the caller confirms an unlink first, then opens pairing. */
    onPairingClicked: () -> Unit = {},
    onUnlinkClicked: () -> Unit,
    onSignOutClicked: () -> Unit,
    reduceMotion: Boolean = false
) {
    val context = LocalContext.current
    val session = authUiState.userSession
    val coupleId = session?.coupleId

    SettingsRise(0) {
        SettingsPlate(label = "Account") {
            SettingsRow(
                title = session?.displayName?.ifBlank { null } ?: "Alpha user",
                subtitle = session?.email?.ifBlank { null },
                leading = { AccountAvatar(photoUrl = customPhotoUri ?: session?.photoUrl, name = session?.displayName) },
                trailing = { SettingsChevron(reduceMotion) },
                onClick = onChangePhoto,
                onClickLabel = "Change profile photo",
                reduceMotion = reduceMotion
            )
            if (!coupleId.isNullOrBlank()) {
                SettingsDivider()
                SettingsRow(
                    title = "Couple ID",
                    icon = Icons.Filled.Tag,
                    accent = VeriPalette.Lavender,
                    subtitle = coupleId,
                    subtitleFontFamily = FontFamily.Monospace,
                    trailing = { CopyChip(onCopy = { copyCoupleId(context, coupleId) }, reduceMotion = reduceMotion) },
                    reduceMotion = reduceMotion
                )
            }
            // A paired account can't redeem or mint a code, so this leads to the pairing page
            // through an unlink confirmation.
            if (isPartnerLinked) {
                SettingsDivider()
                SettingsRow(
                    title = "Switch partner",
                    icon = Icons.Filled.SwapHoriz,
                    accent = VeriPalette.Magenta,
                    subtitle = "Unlinks first, then opens pairing",
                    trailing = { SettingsChevron(reduceMotion) },
                    onClick = onPairingClicked,
                    reduceMotion = reduceMotion
                )
            }
            SettingsDivider()
            SettingsRow(
                title = "Sign out",
                icon = Icons.AutoMirrored.Filled.Logout,
                accent = VeriPalette.Coral,
                subtitle = "Your health data stays on this phone",
                trailing = { SettingsChevron(reduceMotion) },
                onClick = onSignOutClicked,
                reduceMotion = reduceMotion
            )
        }
    }

    // Danger zone: a plate like every other; red stays on the dot and the action. Only a real link can be unlinked.
    if (isPartnerLinked) {
        SettingsRise(1) {
            val danger = dangerContentColor(MaterialTheme.colorScheme)
            SettingsPlate(label = "Danger zone", labelDot = danger) {
                PlateBody {
                    Text(
                        "Disconnecting unlinks your accounts and halts all shared metrics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = veriHaptic(onUnlinkClicked),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = danger),
                        border = BorderStroke(1.dp, danger.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = CircleShape
                    ) {
                        val unlinkLabel = if (partnerName.isNotBlank() && partnerName != "Partner") "Unlink $partnerName" else "Unlink partner"
                        Text(unlinkLabel)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HealthSyncHubContent(
    hasPermissions: Boolean,
    onManagePermissions: () -> Unit,
    isSamsungConnected: Boolean,
    onToggleSamsung: (Boolean) -> Unit,
    sharingPrefs: MetricSharingPreferences,
    onToggleSteps: (Boolean) -> Unit,
    onToggleWorkouts: (Boolean) -> Unit,
    onToggleCalories: (Boolean) -> Unit,
    onToggleHr: (Boolean) -> Unit,
    onToggleSpo2: (Boolean) -> Unit,
    partnerName: String = "your partner",
    reduceMotion: Boolean = false
) {
    val context = LocalContext.current
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    fun batteryExempt(): Boolean = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    var isIgnoringBattery by remember { mutableStateOf(batteryExempt()) }
    // Read again on every resume, so coming back from the system prompt updates the row.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) isIgnoringBattery = batteryExempt()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val detectedFeeder = remember { HealthSyncIntentHelper.detectInstalledFeederAppName(context) }

    SettingsRise(0) {
        SettingsPlate(label = "Health Connect") {
            SettingsRow(
                title = "Google Health Connect",
                icon = Icons.Filled.Sync,
                accent = VeriPalette.Ocean,
                subtitle = if (hasPermissions) "Read access on" else "Needs your permission",
                trailing = {
                    if (hasPermissions) StatusPill("Connected", VeriPalette.Jade) else StatusPill("Action needed", SystemOrange)
                },
                reduceMotion = reduceMotion
            )
            SettingsDivider()
            SettingsRow(
                title = "Manage permissions",
                icon = Icons.Filled.Tune,
                accent = VeriPalette.Ocean,
                subtitle = "Choose what Alpha can read",
                trailing = { SettingsChevron(reduceMotion) },
                onClick = onManagePermissions,
                reduceMotion = reduceMotion
            )
            if (detectedFeeder != null) {
                SettingsDivider()
                SettingsRow(
                    title = "Open $detectedFeeder",
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    accent = VeriPalette.Jade,
                    subtitle = "Sync its steps into Health Connect",
                    trailing = { SettingsChevron(reduceMotion) },
                    onClick = { HealthSyncIntentHelper.openPrimaryFeederApp(context) },
                    reduceMotion = reduceMotion
                )
            }
            SettingsDivider()
            SettingsRow(
                title = "Background sync",
                icon = Icons.Filled.BatteryChargingFull,
                accent = VeriPalette.Lime,
                subtitle = if (isIgnoringBattery) "Unrestricted background sync active" else "Allow background telemetry sync when app is closed",
                trailing = {
                    if (isIgnoringBattery) {
                        StatusPill("Granted", VeriPalette.Jade)
                    } else {
                        AllowPill(onClick = { requestBatteryExemption(context) }, reduceMotion = reduceMotion)
                    }
                },
                reduceMotion = reduceMotion
            )
        }
    }

    SettingsRise(1) {
        SettingsPlate(label = "Wearables") {
            SettingsSwitchRow(
                title = "Samsung Health bridge",
                checked = isSamsungConnected,
                icon = Icons.Filled.Watch,
                accent = VeriPalette.Lavender,
                subtitle = "Galaxy Watch data through Samsung Health",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleSamsung
            )
        }
    }

    // Granular metric sharing (DataStore-backed)
    SettingsRise(2) {
        SettingsPlate(label = "Shared with $partnerName") {
            ShareMeter(
                flags = sharingPrefs.sharedFlags(),
                accents = ShareAccents,
                partnerName = partnerName,
                reduceMotion = reduceMotion
            )
            SettingsSwitchRow(
                title = "Steps",
                checked = sharingPrefs.shareSteps,
                icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                accent = StepsAccent,
                subtitle = "Shows on your partner's activity ring",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleSteps
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Workouts",
                checked = sharingPrefs.shareWorkouts,
                icon = Icons.Filled.FitnessCenter,
                accent = ExerciseAccent,
                subtitle = "Duration and exercise progress",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleWorkouts
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Calories",
                checked = sharingPrefs.shareCalories,
                icon = Icons.Filled.LocalFireDepartment,
                accent = StepsAccent,
                subtitle = "Active energy burned",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleCalories
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Resting heart rate",
                checked = sharingPrefs.shareHr,
                icon = Icons.Filled.MonitorHeart,
                accent = VitalsAccent,
                subtitle = "Average pulse and daily trend",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleHr
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Blood oxygen",
                checked = sharingPrefs.shareSpo2,
                icon = Icons.Filled.WaterDrop,
                accent = VitalsAccent,
                subtitle = "Oxygen saturation (SpO2)",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleSpo2
            )
        }
    }
}

@Composable
internal fun ExperienceHubContent(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleDarkThemeWithOrigin: ((Boolean, Offset) -> Unit)?,
    reduceMotion: Boolean,
    onToggleReduceMotion: (Boolean) -> Unit,
    liquidGlassEnabled: Boolean = true,
    onToggleLiquidGlass: (Boolean) -> Unit = {},
    meshGradientEnabled: Boolean = false,
    onToggleMeshGradient: (Boolean) -> Unit = {}
) {
    SettingsRise(0) {
        SettingsPlate(label = "Appearance & motion") {
            SettingsSwitchRow(
                title = "Dark theme",
                checked = isDarkTheme,
                icon = Icons.Filled.DarkMode,
                accent = VeriPalette.Lavender,
                subtitle = "Veri charcoal canvas",
                reduceMotion = reduceMotion,
                onCheckedChangeWithOrigin = onToggleDarkThemeWithOrigin,
                onCheckedChange = onToggleDarkTheme
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Reduce motion",
                checked = reduceMotion,
                icon = Icons.Filled.Animation,
                accent = VeriPalette.Lime,
                subtitle = "Turns off springs, pulses and reveals",
                reduceMotion = reduceMotion,
                onCheckedChange = onToggleReduceMotion
            )
            MotionSample(reduceMotion = reduceMotion)
        }
    }
    // Notification and measurement-unit switches return here once something reads them.
}

/** The motion setting, shown working: the rhythm dots pulse, or hold still when motion is reduced. */
@Composable
private fun MotionSample(reduceMotion: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(start = AppSpacing.md, end = AppSpacing.md, bottom = AppSpacing.xs)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        VeriRhythmDots(reduceMotion = reduceMotion)
        Text(
            text = if (reduceMotion) "Motion reduced" else "Motion on",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun PrivacyHubContent(
    onOpenTransparency: () -> Unit,
    onDeleteAccountClicked: () -> Unit,
    reduceMotion: Boolean = false
) {
    SettingsRise(0) {
        SettingsPlate(label = "Data rights & transparency") {
            SettingsRow(
                title = "Partner data transparency",
                icon = Icons.Filled.Visibility,
                accent = VeriPalette.Jade,
                subtitle = "See exactly what you share",
                trailing = { SettingsChevron(reduceMotion) },
                onClick = onOpenTransparency,
                reduceMotion = reduceMotion
            )
            // Biometric App Lock and data export return here once they exist; the lock switch
            // protected nothing and export only flashed "Saved".
        }
    }

    SettingsRise(1) {
        SettingsPlate(label = "Delete account", labelDot = dangerContentColor(MaterialTheme.colorScheme)) {
            PlateBody {
                Text(
                    "Erases your cloud data and signs you out. This can't be undone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = veriHaptic(onDeleteAccountClicked),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = dangerFillColor(MaterialTheme.colorScheme),
                        contentColor = onDangerFillColor(MaterialTheme.colorScheme)
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = CircleShape
                ) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(AppSpacing.xs))
                    Text("Delete my account", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutAndSupportFooter(
    context: Context,
    onOpenLicenses: () -> Unit,
    reduceMotion: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
    ) {
        AlphaMark(size = 40.dp)
        Text(
            "Alpha v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = AppSpacing.xs)
        )
        Text(
            "Offline-First Dual Telemetry Platform",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs, Alignment.CenterHorizontally)) {
            FooterLink("Privacy policy", reduceMotion) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
            }
            FooterLink("Open-source licences", reduceMotion, onClick = onOpenLicenses)
        }
    }
}

// ==========================================
// SMALL PIECES
// ==========================================

/** Body text and actions inside a plate, inset like row text. */
@Composable
private fun PlateBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.xxs, bottom = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        content = content
    )
}

/** The account row's avatar: the photo, or the first letter in Jade on ink, as on the hero. Decorative. */
@Composable
private fun AccountAvatar(photoUrl: String?, name: String?) {
    Box(
        modifier = Modifier
            .size(AccountAvatarSize)
            .clip(CircleShape)
            .background(VeriPalette.Ink)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(avatarInitial(name), style = MaterialTheme.typography.titleMedium, color = VeriPalette.Jade)
        }
    }
}

/** The battery-exemption ask: a light pill at least 44 dp tall that presses like every Veri control. */
@Composable
private fun AllowPill(onClick: () -> Unit, reduceMotion: Boolean) {
    Box(
        modifier = Modifier
            .veriPress("Allow background sync", reduceMotion, onClick = onClick)
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        Text("Allow", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.surface)
    }
}

/** A footer link with a 48 dp target. */
@Composable
private fun FooterLink(text: String, reduceMotion: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .veriPress(text, reduceMotion, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = AppSpacing.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

private fun copyCoupleId(context: Context, coupleId: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Couple ID", coupleId))
}

/** Asks for the battery-optimisation exemption, or opens the system list where the direct ask is missing. */
private fun requestBatteryExemption(context: Context) {
    try {
        val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {}
    }
}
