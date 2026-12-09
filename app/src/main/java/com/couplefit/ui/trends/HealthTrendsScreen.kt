package com.couplefit.ui.trends

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.couplefit.ui.theme.*

enum class TelemetryPerspective(val label: String, val icon: String) {
    COMBINED("Both", "●"),
    YOU("You", "●"),
    PARTNER("Partner", "♥︎")
}

private fun formatThousands(value: Long): String = "%,d".format(value)

/**
 * Health & Trends Screen (Tab 3).
 * Designed according to the card-sort analysis §7.2 (Wireframe 3; retired, see git `f438170`).
 * Upgraded with NAV-04 (tactile haptic feedback) and NAV-05 (bilateral telemetry perspective).
 *
 * Enhanced with ANM-11: Fluid Timeframe Switcher with spring-driven gliding capsule indicator
 * (`dampingRatio = 0.75f, stiffness = 400f`) and smooth ratio interpolation in telemetry cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthTrendsScreen(
    modifier: Modifier = Modifier,
    trendsViewModel: HealthTrendsViewModel = hiltViewModel(),
    // Activity-scoped, shared with Today: the real Health Connect status and last sync time.
    healthConnectViewModel: com.couplefit.ui.healthconnect.HealthConnectViewModel = hiltViewModel()
) {
    val uiState by trendsViewModel.uiState.collectAsState()
    val healthStatus by healthConnectViewModel.dashboardState.collectAsState()
    val partnerName = uiState.partnerName.ifBlank { "Partner" }

    var selectedTimeHorizon by remember { mutableStateOf("Week") }
    var selectedPerspective by remember { mutableStateOf(TelemetryPerspective.COMBINED) }

    val timeHorizons = remember { listOf("Day", "Week", "Month", "Year") }
    val currentHorizonData = when (selectedTimeHorizon) {
        "Day" -> uiState.dayData
        "Week" -> uiState.weekData
        "Month" -> uiState.monthData
        else -> uiState.yearData
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Health & Trends",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // ANM-11: Fluid Spring-Driven Timeframe Switcher
            FluidSegmentedSwitcher(
                items = timeHorizons,
                selectedItem = selectedTimeHorizon,
                onItemSelected = { selectedTimeHorizon = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
            ) { horizon, isSelected ->
                Text(
                    text = horizon,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    style = MaterialTheme.typography.labelMedium
                )
            }

            // NAV-05 & ANM-11: Fluid Perspective Switcher (Both, You, Partner)
            FluidSegmentedSwitcher(
                items = TelemetryPerspective.entries,
                selectedItem = selectedPerspective,
                onItemSelected = { selectedPerspective = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
            ) { perspective, isSelected ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(perspective.icon, fontSize = 13.sp)
                    Text(
                        text = if (perspective == TelemetryPerspective.PARTNER) partnerName else perspective.label,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
                contentPadding = PaddingValues(vertical = AppSpacing.sm)
            ) {
                item {
                    val perspectiveTitle = when (selectedPerspective) {
                        TelemetryPerspective.COMBINED -> "Steps & activity · $selectedTimeHorizon · You & $partnerName"
                        TelemetryPerspective.YOU -> "Your telemetry · $selectedTimeHorizon"
                        TelemetryPerspective.PARTNER -> "$partnerName's telemetry · $selectedTimeHorizon"
                    }
                    Text(
                        text = perspectiveTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = AppSpacing.xs)
                    )
                }

                // Dynamic Perspective Telemetry Card (NAV-05)
                item {
                    AnimatedContent(
                        targetState = selectedPerspective,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "PerspectiveCardTransition"
                    ) { perspective ->
                        when (perspective) {
                            TelemetryPerspective.COMBINED -> {
                                CombinedTelemetryCard(
                                    selectedTimeHorizon = selectedTimeHorizon,
                                    partnerName = partnerName,
                                    data = currentHorizonData
                                )
                            }
                            TelemetryPerspective.YOU -> {
                                SoloTelemetryCard(
                                    ownerName = "You",
                                    timeHorizon = selectedTimeHorizon,
                                    steps = formatThousands(currentHorizonData.userSteps),
                                    goal = formatThousands(currentHorizonData.userGoal),
                                    targetRatio = currentHorizonData.userRatio,
                                    dailyAvg = formatThousands(currentHorizonData.userDailyAvg),
                                    activeMins = formatThousands(currentHorizonData.userActiveMins),
                                    calories = formatThousands(currentHorizonData.userCalories),
                                    accentColor = CoupleFitIdentityTokens.UserPrimary // Electric Cyan (DSN-01)
                                )
                            }
                            TelemetryPerspective.PARTNER -> {
                                SoloTelemetryCard(
                                    ownerName = partnerName,
                                    timeHorizon = selectedTimeHorizon,
                                    steps = formatThousands(currentHorizonData.partnerSteps),
                                    goal = formatThousands(currentHorizonData.partnerGoal),
                                    targetRatio = currentHorizonData.partnerRatio,
                                    dailyAvg = formatThousands(currentHorizonData.partnerDailyAvg),
                                    activeMins = formatThousands(currentHorizonData.partnerActiveMins),
                                    calories = formatThousands(currentHorizonData.partnerCalories),
                                    accentColor = CoupleFitIdentityTokens.PartnerPrimary // Vibrant Coral (DSN-01)
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Medication & supplement tracker",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .iosGlass(shape = MaterialTheme.shapes.large),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = Color.Transparent
                        ),
                        border = null
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                        ) {
                            // There is no medication data model or backend yet. The previous rows
                            // ("Vitamin D3 · Taken" …) were hard-coded and shown to every user as
                            // if recorded, so the card states plainly that nothing is tracked.
                            Text(
                                text = "No medications tracked yet",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Medication logging isn't connected in this version, so Alpha shows no doses here rather than made-up ones.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Sensor diagnostics & sync status",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .iosGlass(shape = MaterialTheme.shapes.large),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = Color.Transparent
                        ),
                        border = null
                    ) {
                        Column(
                            modifier = Modifier.padding(AppSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Both rows used to be fixed text ("Connected", "2 min ago") whatever the real state.
                            val (hcStatus, hcOk) = when {
                                !healthStatus.isHealthConnectAvailable -> "Not installed" to false
                                !healthStatus.hasPermissions -> "Permission needed" to false
                                else -> "Connected" to true
                            }
                            // Absolute (time today, date otherwise): a relative "2 min ago" would go stale on screen.
                            val lastSync = healthStatus.lastSyncedAt?.let {
                                android.text.format.DateUtils.formatSameDayTime(
                                    it.toEpochMilli(),
                                    System.currentTimeMillis(),
                                    java.text.DateFormat.MEDIUM,
                                    java.text.DateFormat.SHORT
                                ).toString()
                            } ?: "Not yet"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Health Connect Integration", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    hcStatus,
                                    // The scheme's error colour keeps AA contrast in light and dark themes.
                                    color = if (hcOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Last sync", style = MaterialTheme.typography.bodyMedium)
                                Text(lastSync, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Dock scroll clearance (GLS-10, APL-03)
                item {
                    Spacer(modifier = Modifier.height(96.dp))
                }
            }
        }
    }
}

/**
 * ANM-11: Fluid Spring-Driven Gliding Segmented Switcher.
 * Replaces rigid segmented borders with an Apple-style gliding capsule pill
 * with calibrated spring physics (`dampingRatio = 0.75f, stiffness = 400f`).
 */
@Composable
fun <T> FluidSegmentedSwitcher(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemContent: @Composable (item: T, isSelected: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                RoundedCornerShape(22.dp)
            )
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / items.size
        val animatedIndicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.75f,
                stiffness = 400f
            ),
            label = "fluidSwitcherIndicatorOffset"
        )

        // Gliding indicator capsule
        Box(
            modifier = Modifier
                .offset(x = animatedIndicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(19.dp))
                // Veri: the cream capsule from the dock marks the selected segment.
                .background(com.couplefit.ui.theme.VeriPalette.Paper)
        )

        // Clickable interactive segments
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onItemSelected(item)
                            }
                        }
                        .semantics {
                            role = Role.Tab
                            selected = isSelected
                        },
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.material3.LocalContentColor provides
                            if (isSelected) com.couplefit.ui.theme.VeriPalette.Ink else MaterialTheme.colorScheme.onSurface
                    ) {
                        itemContent(item, isSelected)
                    }
                }
            }
        }
    }
}

@Composable
private fun CombinedTelemetryCard(
    selectedTimeHorizon: String,
    partnerName: String = "Partner",
    data: TimeHorizonData
) {
    val animatedRatio by animateFloatAsState(
        targetValue = data.combinedRatio,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 450f),
        label = "combinedRatioAnimation"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .iosGlass(shape = MaterialTheme.shapes.large),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        border = null
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$selectedTimeHorizon Combined Steps",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "${formatThousands(data.combinedSteps)} / ${formatThousands(data.combinedGoal)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Bilateral Two-Tone Split Indicator (DSN-01) with smooth ratio spring
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                // No steps yet: an empty track, not a 1 % sliver split 50/50.
                if (data.combinedSteps > 0L) {
                    Row(modifier = Modifier.fillMaxWidth(animatedRatio.coerceIn(0.01f, 1f)).fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight((data.userSplitPercent / 100f).coerceIn(0.01f, 0.99f))
                                .background(CoupleFitIdentityTokens.UserPrimary)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight((data.partnerSplitPercent / 100f).coerceIn(0.01f, 0.99f))
                                .background(CoupleFitIdentityTokens.PartnerPrimary)
                        )
                    }
                }
            }

            // Shares and synchrony mean nothing at zero steps (they read "50 %" each and "100 %" in sync).
            val hasSteps = data.combinedSteps > 0L
            Text(
                text = if (hasSteps) {
                    "You: ${formatThousands(data.userSteps)} steps (${data.userSplitPercent}%) • $partnerName: ${formatThousands(data.partnerSteps)} steps (${data.partnerSplitPercent}%)"
                } else {
                    "You: 0 steps • $partnerName: 0 steps"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatThousands(data.totalActiveMins)} active mins",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${formatThousands(data.totalCalories)} kcal burned",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasSteps) "Synchrony: ${data.synchronyPercent}%" else "Synchrony: —",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (hasSteps) SystemGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SoloTelemetryCard(
    ownerName: String,
    timeHorizon: String,
    steps: String,
    goal: String,
    targetRatio: Float,
    dailyAvg: String,
    activeMins: String,
    calories: String,
    accentColor: Color
) {
    val animatedRatio by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 450f),
        label = "soloRatioAnimation"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .iosGlass(
                shape = MaterialTheme.shapes.large,
                borderBrush = Brush.verticalGradient(listOf(accentColor.copy(alpha = 0.5f), accentColor.copy(alpha = 0.15f)))
            ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        ),
        border = null
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$ownerName's $timeHorizon Steps",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = "$steps / $goal",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
            }

            LinearProgressIndicator(
                progress = { animatedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Avg: $dailyAvg steps/day",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(targetRatio * 100).toInt()}% of Goal",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$activeMins Active Mins",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$calories kcal Burned",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MedicationRow(
    name: String,
    time: String,
    taken: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = "Scheduled: $time",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Badge(
            containerColor = if (taken) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = if (taken) "Taken" else "Pending",
                color = if (taken) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
