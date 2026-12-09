package com.couplefit.ui.challenge

import com.couplefit.ui.theme.duelCardPress
import com.couplefit.ui.theme.iosGlass
import com.couplefit.ui.theme.iosClickable
import com.couplefit.ui.theme.CoupleFitHaptics

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.SystemGreen
import com.couplefit.ui.theme.SystemRed
import com.couplefit.ui.veri.veriHaptic

enum class ChallengeSubTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int
) {
    ACTIVE_DUELS(
        label = "Active Duels",
        selectedIcon = Icons.Filled.Bolt,
        unselectedIcon = Icons.Outlined.Bolt,
        badgeCount = 1
    ),
    TROPHIES(
        label = "Trophies & Vault",
        selectedIcon = Icons.Filled.EmojiEvents,
        unselectedIcon = Icons.Outlined.EmojiEvents,
        badgeCount = 6
    )
}

data class QuickDuelFormat(
    val title: String,
    val description: String,
    val icon: String,
    val type: String,
    val goal: Long,
    val durationText: String
)

/** Room under the floating tab dock so the last card can scroll fully clear of it (GLS-10). */
private val DockClearance = 96.dp

/**
 * Challenges & Duels Screen (Tab 2).
 * Designed according to the card-sort analysis §7.2 (Wireframe 2; retired, see git `f438170`)
 * with dedicated, accessible Material 3 sub-navigation (LOC-NAV-02).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChallengesScreen(
    modifier: Modifier = Modifier,
    viewModel: ChallengeViewModel = hiltViewModel()
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsState()
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(ChallengeSubTab.ACTIVE_DUELS) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Challenges",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Normal)
                    )
                },
                actions = {
                    FilledTonalButton(
                        onClick = veriHaptic { showCreateDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "New Challenge",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New")
                    }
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
            // Veri segmented control in place of the Material tab row (cream capsule, haptic tick).
            val activeCount = uiState.challenges.count { it.status == "ACTIVE" }
            com.couplefit.ui.veri.VeriSegmented(
                options = listOf(
                    if (activeCount > 0) "Active · $activeCount" else "Active",
                    "Trophies"
                ),
                selected = selectedTab.ordinal,
                onSelect = { selectedTab = ChallengeSubTab.entries[it] },
                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm)
            )

            // Smooth animated content transition between sub-navigation surfaces
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally(animationSpec = tween(220)) { width -> width } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(animationSpec = tween(180)) { width -> -width } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally(animationSpec = tween(220)) { width -> -width } + fadeIn(tween(220)))
                            .togetherWith(slideOutHorizontally(animationSpec = tween(180)) { width -> width } + fadeOut(tween(180)))
                    }
                },
                label = "ChallengesSubNavTransition",
                modifier = Modifier.fillMaxSize()
            ) { targetSubTab ->
                when (targetSubTab) {
                    ChallengeSubTab.ACTIVE_DUELS -> {
                        ActiveDuelsSection(
                            challenges = uiState.challenges,
                            partnerName = uiState.partnerName,
                            onStartFormat = { _, _ ->
                                showCreateDialog = true
                            }
                        )
                    }
                    ChallengeSubTab.TROPHIES -> {
                        TrophiesVaultSection(
                            // Only statuses that mean "over"; anything else (pending, cancelled) is not a finished duel.
                            finishedDuels = uiState.challenges.filter { it.status == "COMPLETED" || it.status == "EXPIRED" },
                            partnerUid = uiState.partnerUid,
                            partnerName = uiState.partnerName
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        StartChallengeDialog(
            onDismiss = { showCreateDialog = false },
            onStartChallenge = { type, goal ->
                viewModel.createChallenge(type = type, goal = goal)
            }
        )
    }
}

@Composable
private fun ActiveDuelsSection(
    challenges: List<CoupleChallengeEntity>,
    partnerName: String = "Partner",
    onStartFormat: (type: String, goal: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val quickFormats = remember {
        listOf(
            QuickDuelFormat("50k Steps Race", "7-Day showdown", "↗", "STEPS_RACE", 50_000L, "7 Days"),
            QuickDuelFormat("Active Streak", "30 mins/day consistency", "▲", "ACTIVE_MINUTES_STREAK", 7L, "7 Days"),
            QuickDuelFormat("Weekend Sprint", "Fast 48-hour challenge", "▲", "STEPS_RACE", 30_000L, "2 Days"),
            QuickDuelFormat("Century Duel", "100k ultimate endurance", "★︎", "STEPS_RACE", 100_000L, "14 Days")
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        // Without the dock clearance the fourth format (Century Duel) sat under the dock, unreachable.
        contentPadding = PaddingValues(top = AppSpacing.md, bottom = DockClearance)
    ) {
        item {
            Text(
                text = "Active head-to-head duels",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (challenges.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .iosGlass(shape = MaterialTheme.shapes.large),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = null
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                    ) {
                        Text(text = "●", fontSize = 36.sp)
                        Text(
                            text = "No Active Duels Yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Start a 50k Steps Race or Active Streak below to challenge $partnerName!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = veriHaptic {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                onStartFormat("STEPS_RACE", 50_000L)
                            },
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text("Start 50k Steps Race")
                        }
                    }
                }
            }
        } else {
            items(challenges) { challenge ->
                SideBySideChallengeCard(
                    challenge = challenge,
                    partnerName = partnerName
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = "Available duel formats",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(quickFormats) { format ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .duelCardPress(onClickLabel = "Start ${format.title}") {
                        onStartFormat(format.type, format.goal)
                    }
                    .iosGlass(shape = RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.Transparent
                ),
                border = null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(format.icon, fontSize = 22.sp)
                            }
                        }
                        Column {
                            Text(
                                text = format.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${format.description} • ${format.durationText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = veriHaptic {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onStartFormat(format.type, format.goal)
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Start", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Trophy vault and duel archive (UI-HONEST-02). There is no trophy system yet, so the vault says
 * so instead of the invented "8 Wins", badges and October 2026 duels it used to show every user.
 * The archive lists the couple's real finished challenges.
 */
@Composable
private fun TrophiesVaultSection(
    finishedDuels: List<CoupleChallengeEntity>,
    partnerUid: String,
    partnerName: String,
    modifier: Modifier = Modifier
) {
    val partnerFirst = com.couplefit.domain.model.firstNameOf(partnerName)
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        contentPadding = PaddingValues(top = AppSpacing.md, bottom = DockClearance)
    ) {
        item {
            Text(
                text = "Trophy & milestone vault",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            HonestEmptyCard(
                title = "No trophies yet",
                body = "Trophies aren't awarded in this version yet, so Alpha shows none here rather than made-up ones."
            )
        }

        item {
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            Text(
                text = "Past duel archive",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (finishedDuels.isEmpty()) {
            item {
                HonestEmptyCard(
                    title = "No finished duels yet",
                    body = "When a duel with $partnerFirst ends, it's listed here with the final score."
                )
            }
        } else {
            items(finishedDuels, key = { it.id }) { duel ->
                FinishedDuelRow(duel = duel, partnerUid = partnerUid, partnerFirst = partnerFirst)
            }
        }
    }
}

@Composable
private fun HonestEmptyCard(title: String, body: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .iosGlass(shape = MaterialTheme.shapes.large),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = null
    ) {
        Column(
            modifier = Modifier.padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(text = body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One real finished duel: what it was, when it ended, both totals and who won. */
@Composable
private fun FinishedDuelRow(duel: CoupleChallengeEntity, partnerUid: String, partnerFirst: String) {
    val title = if (duel.type == "ACTIVE_MINUTES_STREAK") "Active streak" else "Steps race"
    val ended = runCatching {
        java.time.LocalDate.parse(duel.end.take(10))
            .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.getDefault()))
    }.getOrDefault(duel.end)
    val winner = duel.winnerUserId?.takeIf { it.isNotBlank() }
    val (outcome, won) = when {
        winner == null && duel.myProgress == duel.partnerProgress -> "Tied" to null
        winner == null -> (if (duel.status == "EXPIRED") "Expired" else "No winner") to null
        winner == partnerUid -> "$partnerFirst won" to false
        else -> "You won" to true
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "$ended • You ${"%,d".format(duel.myProgress)} · $partnerFirst ${"%,d".format(duel.partnerProgress)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (won) {
                    true -> SystemGreen.copy(alpha = 0.14f)
                    false -> SystemRed.copy(alpha = 0.14f)
                    null -> MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                Text(
                    text = outcome,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = when (won) {
                        true -> SystemGreen
                        false -> SystemRed
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
