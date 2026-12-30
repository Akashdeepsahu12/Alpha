package com.couplefit.ui.trends

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.couplefit.domain.model.firstNameOf
import com.couplefit.ui.healthconnect.HealthConnectViewModel
import com.couplefit.ui.healthconnect.HealthDashboardUiState
import com.couplefit.ui.theme.*
import com.couplefit.ui.veri.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class TelemetryPerspective(val label: String) {
    COMBINED("Both"), YOU("You"), PARTNER("Partner")
}

@Composable
fun HealthTrendsScreen(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    trendsViewModel: HealthTrendsViewModel = hiltViewModel(),
    healthConnectViewModel: HealthConnectViewModel = hiltViewModel()
) {
    val state by trendsViewModel.uiState.collectAsStateWithLifecycle()
    val health by healthConnectViewModel.dashboardState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        healthConnectViewModel.checkStatusAndFetchData(force = false)
    }
    var openedSettings by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        trendsViewModel.refreshDate()
        if (openedSettings) {
            openedSettings = false
            healthConnectViewModel.checkStatusAndFetchData(force = false)
        }
    }
    TrendsContent(state, health, reduceMotion, modifier) {
        if (health.isHealthConnectAvailable && !health.hasPermissions) {
            permission.launch(healthConnectViewModel.permissions)
        } else {
            openedSettings = true
            healthConnectViewModel.openHealthConnect(context)
        }
    }
}

@Composable
internal fun TrendsContent(
    state: HealthTrendsUiState,
    health: HealthDashboardUiState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onHealthConnect: () -> Unit
) {
    var period by rememberSaveable { mutableIntStateOf(1) }
    var perspective by rememberSaveable { mutableStateOf(TelemetryPerspective.COMBINED) }
    val horizons = listOf(state.dayData, state.weekData, state.monthData, state.yearData)
    val data = horizons[period]
    val partner = firstNameOf(state.partnerName)
    val large = LocalDensity.current.fontScale >= 1.5f
    val scheme = MaterialTheme.colorScheme
    val date = remember { DateTimeFormatter.ofPattern("MMM d") }
    val today = state.dayData.points.lastOrNull()?.date ?: LocalDate.now()
    val range = if (period == 0) today.format(date) else
        "${today.minusDays(data.daysCount - 1L).format(date)} – ${today.format(date)}"

    Box(modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.readableMeasure().fillMaxWidth().padding(horizontal = AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
            contentPadding = PaddingValues(top = AppSpacing.md, bottom = 96.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Trends", Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.displayMedium, color = scheme.onBackground)
                    if (!large) Text(range, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (large) Text(range, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(AppSpacing.md))
                VeriSegmented(
                    options = if (large) listOf("1d", "7d", "30d", "365d") else horizons.map { it.horizon },
                    selected = period, onSelect = { period = it }, reduceMotion = reduceMotion
                )
            }
            if (state.isLoading) {
                item { Text("Loading activity…", color = scheme.onBackground) }
            } else {
                item {
                    VeriRise(0, reduceMotion) {
                        StepsPanel(data, partner, perspective, reduceMotion) { perspective = it }
                    }
                }
                item {
                    VeriRise(1, reduceMotion) {
                        ActivitySummary(data, partner, perspective, large)
                    }
                }
            }
            item {
                HealthStatus(health, reduceMotion, onHealthConnect)
                Text("Medication logging is unavailable.", Modifier.padding(top = AppSpacing.sm),
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StepsPanel(
    data: TimeHorizonData,
    partner: String,
    perspective: TelemetryPerspective,
    reduceMotion: Boolean,
    onSelect: (TelemetryPerspective) -> Unit
) {
    val both = perspective == TelemetryPerspective.COMBINED
    val you = perspective == TelemetryPerspective.YOU
    val total = data.stepsFor(perspective)
    val goal = if (both) data.combinedGoal else if (you) data.userGoal else data.partnerGoal
    val tint = if (both) VeriPalette.Lime else if (you) VeriPalette.Jade else VeriPalette.Magenta
    val owner = if (both) "Steps together" else if (you) "Your steps" else "$partner’s steps"
    val ratio = if (goal > 0) (total ?: 0L).toFloat() / goal else 0f
    val percent = if (total == null || goal == 0L) "—" else "${(ratio * 100).toInt()}%"
    AuraCard(
        fill = Brush.linearGradient(listOf(VeriPalette.CobaltMid, VeriPalette.CobaltBright)),
        coreBounds = floatArrayOf(-0.5f, -0.3f, 1.35f, 1.3f),
        drift = true, reduceMotion = reduceMotion, modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.fillMaxWidth().background(VeriPalette.Ink, CircleShape).padding(AppSpacing.xxs)) {
            TelemetryPerspective.entries.forEach { option ->
                val selected = option == perspective
                val label = if (option == TelemetryPerspective.PARTNER) partner else option.label
                val dot = when (option) {
                    TelemetryPerspective.COMBINED -> VeriPalette.Lime
                    TelemetryPerspective.YOU -> VeriPalette.Jade
                    TelemetryPerspective.PARTNER -> VeriPalette.Magenta
                }
                Row(
                    Modifier.weight(1f).heightIn(min = 44.dp)
                        .background(if (selected) VeriPalette.SurfaceHigh else Color.Transparent, CircleShape)
                        .then(if (selected) Modifier.border(1.dp, dot, CircleShape) else Modifier)
                        .semantics { this.selected = selected; role = Role.Tab }
                        .veriPress("Show $label", reduceMotion) { onSelect(option) }
                        .padding(horizontal = AppSpacing.xxs),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.size(AppSpacing.xs).background(dot, CircleShape))
                    Spacer(Modifier.width(AppSpacing.xxs))
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (selected) VeriPalette.Paper else VeriPalette.Muted, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(AppSpacing.md))
        Text(owner, color = VeriPalette.Muted, style = MaterialTheme.typography.bodyMedium)
        Text(total.stepLabel(), color = VeriPalette.Paper, style = MaterialTheme.typography.displayLarge)
        Text("$percent of ${goal.stepLabel()} goal", color = tint, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(AppSpacing.md))
        when {
            total == null -> Text("No steps recorded for this period", color = VeriPalette.Muted)
            data.daysCount == 1 -> {
                if (both || you) DayGoal("You", data.stepsFor(TelemetryPerspective.YOU), data.userGoal, VeriPalette.Jade, reduceMotion)
                if (both || !you) DayGoal(partner, data.stepsFor(TelemetryPerspective.PARTNER), data.partnerGoal, VeriPalette.Magenta, reduceMotion)
            }
            else -> StepHistoryChart(data, perspective, partner, reduceMotion)
        }
    }
}

private fun TimeHorizonData.stepsFor(perspective: TelemetryPerspective): Long? = when (perspective) {
    TelemetryPerspective.COMBINED -> combinedSteps.takeIf { points.any { it.you != null || it.partner != null } }
    TelemetryPerspective.YOU -> userSteps.takeIf { points.any { it.you != null } }
    TelemetryPerspective.PARTNER -> partnerSteps.takeIf { points.any { it.partner != null } }
}

@Composable
private fun DayGoal(name: String, steps: Long?, goal: Long, color: Color, reduceMotion: Boolean) {
    val fill by animateFloatAsState(
        ((steps ?: 0L).toFloat() / goal.coerceAtLeast(1L)).coerceIn(0f, 1f),
        if (reduceMotion) snap() else AnimationTokens.SpringPhysical, label = "Daily goal"
    )
    Text("$name  ·  ${steps.stepLabel()} / ${goal.stepLabel()}", color = VeriPalette.Paper)
    Box(Modifier.padding(vertical = AppSpacing.xs).height(AppSpacing.xs).fillMaxWidth().background(VeriPalette.Hairline, CircleShape)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(color, CircleShape))
    }
}

@Composable
private fun ActivitySummary(data: TimeHorizonData, partner: String, perspective: TelemetryPerspective, large: Boolean) {
    val both = perspective == TelemetryPerspective.COMBINED
    val you = perspective == TelemetryPerspective.YOU
    val recorded = data.stepsFor(perspective) != null
    val minutes = if (both) data.totalActiveMins else if (you) data.userActiveMins else data.partnerActiveMins
    val calories = if (both) data.totalCalories else if (you) data.userCalories else data.partnerCalories
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text("Activity", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = scheme.onBackground)
        val tiles: @Composable (Modifier) -> Unit = { modifier ->
            StatTile("Est. active min", minutes.takeIf { recorded }, Icons.Filled.Bolt, VeriPalette.Jade, modifier)
            StatTile("Calories (kcal)", calories.takeIf { recorded }, Icons.Filled.LocalFireDepartment, VeriPalette.Magenta, modifier)
        }
        if (large) tiles(Modifier.fillMaxWidth())
        else Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)) { tiles(Modifier.weight(1f)) }
        Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                if (both) {
                    val mine = data.stepsFor(TelemetryPerspective.YOU)
                    val theirs = data.stepsFor(TelemetryPerspective.PARTNER)
                    val paired = mine != null && theirs != null && data.combinedSteps > 0L
                    Text("Step synchrony  ${if (paired) "${data.synchronyPercent}%" else "—"}", style = MaterialTheme.typography.titleMedium)
                    val myShare = if (paired) " (${data.userSplitPercent}%)" else ""
                    val theirShare = if (paired) " (${data.partnerSplitPercent}%)" else ""
                    Text("You ${mine.stepLabel()}$myShare  ·  $partner ${theirs.stepLabel()}$theirShare", color = scheme.onSurfaceVariant)
                } else {
                    val average = if (you) data.userDailyAvg else data.partnerDailyAvg
                    Text("Average per recorded day", color = scheme.onSurfaceVariant)
                    Text("${average.takeIf { recorded }.stepLabel()} steps", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: Long?, icon: ImageVector, color: Color, modifier: Modifier) {
    Column(modifier.background(color, MaterialTheme.shapes.large).padding(AppSpacing.md)) {
        Icon(icon, null, tint = VeriPalette.Ink)
        Spacer(Modifier.height(AppSpacing.sm))
        Text(value.stepLabel(), style = MaterialTheme.typography.headlineLarge, color = VeriPalette.Ink)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = VeriPalette.Ink)
    }
}

@Composable
private fun HealthStatus(health: HealthDashboardUiState, reduceMotion: Boolean, onClick: () -> Unit) {
    val status = when {
        !health.isHealthConnectAvailable -> "Unavailable"
        !health.hasPermissions -> "Permission needed"
        health.isSyncing -> "Syncing…"
        !health.hasAllPermissions -> "Partial access"
        else -> "Connected"
    }
    val sync = health.lastSyncedAt?.let {
        android.text.format.DateUtils.formatSameDayTime(it.toEpochMilli(), System.currentTimeMillis(),
            java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).toString()
    } ?: "Not yet"
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(scheme.surfaceContainer, MaterialTheme.shapes.large)
            .veriPress("Open Health Connect", reduceMotion, onClick).padding(AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        Column(Modifier.weight(1f)) {
            Text("Health Connect", color = scheme.onSurface, style = MaterialTheme.typography.titleMedium)
            Text(status, color = if (health.hasPermissions && health.isHealthConnectAvailable) scheme.onSurface else scheme.error)
            Text("Last sync · $sync", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Filled.NorthEast, null, tint = scheme.onSurface)
    }
}
