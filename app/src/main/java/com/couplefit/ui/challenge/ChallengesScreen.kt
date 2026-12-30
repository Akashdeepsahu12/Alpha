package com.couplefit.ui.challenge

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.domain.model.ChallengeScoring
import com.couplefit.domain.model.firstNameOf
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.theme.readableMeasure
import com.couplefit.ui.veri.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal enum class DuelFormat(
    val title: String,
    val icon: ImageVector,
    val stepsK: Int,
    val days: Long
) {
    RACE("50k Steps Race", Icons.AutoMirrored.Filled.DirectionsRun, 50, 7),
    STREAK("Active Streak", Icons.Filled.LocalFireDepartment, 0, 7),
    SPRINT("Weekend Sprint", Icons.Filled.Bolt, 30, 2),
    CENTURY("Century Duel", Icons.AutoMirrored.Filled.TrendingUp, 100, 14)
}

@Composable
fun ChallengesScreen(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    viewModel: ChallengeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(state.startSucceeded) {
        val success = state.startSucceeded ?: return@LaunchedEffect
        if (success) CoupleFitHaptics.performCelebration(context)
        val message = if (success) "Challenge started" else "Could not start challenge. Please try again."
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearMessage()
    }
    ChallengesContent(state, reduceMotion, modifier) { type, goal, days ->
        viewModel.createChallenge(type = type, goal = goal, durationDays = days)
    }
}

@Composable
internal fun ChallengesContent(
    state: ChallengeUiState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onStart: (String, Long, Long) -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var preset by rememberSaveable(state.coupleId) { mutableStateOf<DuelFormat?>(null) }
    val partner = firstNameOf(state.partnerName)
    val active = state.challenges.filter { it.status == "ACTIVE" }
    val finished = state.challenges.filter { it.status == "COMPLETED" || it.status == "EXPIRED" }
    val scheme = MaterialTheme.colorScheme
    val largeText = LocalDensity.current.fontScale >= 1.6f
    Column(
        modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.readableMeasure().fillMaxWidth().padding(horizontal = AppSpacing.md)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Challenges", Modifier.weight(1f).semantics { heading() },
                    style = if (largeText) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                    color = scheme.onBackground
                )
                if (state.isLoading) {
                    Text("Starting…", color = scheme.onBackground)
                } else {
                    Row(
                        Modifier.background(scheme.primary, CircleShape)
                            .veriPress("New challenge", reduceMotion) { preset = DuelFormat.RACE }
                            .heightIn(min = 48.dp).padding(horizontal = AppSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Add, if (largeText) "New challenge" else null, tint = scheme.onPrimary)
                        if (!largeText) Text("New", color = scheme.onPrimary)
                    }
                }
            }
            VeriSegmented(
                options = listOf(if (active.isEmpty() || largeText) "Active" else "Active · ${active.size}", "Trophies"),
                selected = tab, onSelect = { tab = it }, reduceMotion = reduceMotion
            )
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
                    else {
                        val direction = if (targetState > initialState) 1 else -1
                        val slide = tween<androidx.compose.ui.unit.IntOffset>(
                            VeriMotion.WAVE_DRAW_IN_MS, easing = VeriMotion.RevealEasing
                        )
                        (fadeIn() + slideInHorizontally(slide) { direction * it / 5 }) togetherWith
                            (fadeOut() + slideOutHorizontally(slide) { -direction * it / 5 })
                    }
                },
                label = "Duel tabs"
            ) { page ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    // Keep the last format and result clear of the floating dock.
                    contentPadding = PaddingValues(top = AppSpacing.md, bottom = 96.dp)
                ) {
                    if (page == 0) {
                        if (active.isEmpty()) {
                            item {
                                VeriRise(0, reduceMotion) {
                                    RaceInvite(partner, reduceMotion, state.isLoading) { preset = DuelFormat.RACE }
                                }
                            }
                        } else {
                            items(active, key = { it.id }) { duel ->
                                VeriRise(0, reduceMotion) {
                                    SideBySideChallengeCard(duel, partnerName = partner, reduceMotion = reduceMotion)
                                }
                            }
                        }
                        item {
                            SectionTitle("Quick starts")
                            VeriRise(1, reduceMotion) {
                                Surface(shape = MaterialTheme.shapes.large, color = scheme.surfaceContainer) {
                                    Column {
                                        DuelFormat.entries.forEach { format ->
                                            if (format != DuelFormat.RACE) {
                                                HorizontalDivider(Modifier.padding(horizontal = AppSpacing.md), color = scheme.outlineVariant)
                                            }
                                            FormatRow(format, reduceMotion, state.isLoading) { preset = format }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            VeriRise(0, reduceMotion) {
                                RacePanel(reduceMotion) {
                                    Icon(Icons.Filled.EmojiEvents, null, Modifier.size(44.dp), tint = VeriPalette.Lime)
                                    Spacer(Modifier.height(AppSpacing.sm))
                                    Text("No trophies yet", style = MaterialTheme.typography.headlineLarge)
                                    Text("You can review your scores here while awards are unavailable.", color = VeriPalette.Muted)
                                }
                            }
                            SectionTitle("Past duels")
                        }
                        if (finished.isEmpty()) {
                            item {
                                Text("No finished duels yet", color = scheme.onSurfaceVariant)
                            }
                        }
                        items(finished, key = { it.id }) { duel ->
                            VeriRise(1, reduceMotion) { FinishedDuelRow(duel, state.partnerUid, partner) }
                        }
                    }
                }
            }
        }
    }
    preset?.let {
        StartChallengeDialog(
            onDismiss = { preset = null },
            onStartChallenge = { type, goal, days ->
                tab = 0
                onStart(type, goal, days)
            },
            preset = it,
            reduceMotion = reduceMotion
        )
    }
}

@Composable
private fun SectionTitle(label: String) {
    Text(
        label, Modifier.padding(vertical = AppSpacing.sm).semantics { heading() },
        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground
    )
}

@Composable
private fun FormatRow(format: DuelFormat, reduceMotion: Boolean, busy: Boolean, onClick: () -> Unit) {
    val accent = when (format) {
        DuelFormat.RACE -> VeriPalette.Jade
        DuelFormat.STREAK -> VeriPalette.Magenta
        DuelFormat.SPRINT -> VeriPalette.Lime
        DuelFormat.CENTURY -> VeriPalette.Lavender
    }
    val goal = if (format == DuelFormat.STREAK) "30 min per day" else "${format.stepsK},000 steps"
    Row(
        Modifier.fillMaxWidth()
            .then(if (busy) Modifier.semantics { disabled() } else Modifier.veriPress("Set up ${format.title}", reduceMotion, 0.98f, onClick))
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(accent, CircleShape), contentAlignment = Alignment.Center) {
            Icon(format.icon, null, tint = VeriPalette.Ink)
        }
        Column(Modifier.weight(1f)) {
            Text(format.title, style = MaterialTheme.typography.titleMedium)
            Text("$goal · ${format.days} days", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!busy) Icon(Icons.Filled.NorthEast, null)
    }
}

internal fun duelDate(value: String): String = runCatching {
    LocalDate.parse(value.take(10)).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
}.getOrDefault("—")

@Composable
private fun FinishedDuelRow(duel: CoupleChallengeEntity, partnerUid: String, partner: String) {
    val streak = duel.type == "ACTIVE_MINUTES_STREAK"
    val title = if (streak) "Active Streak" else "Steps Race"
    val winner = duel.winnerUserId?.takeIf { it.isNotBlank() }
    val outcome = when {
        winner == ChallengeScoring.TIE || (winner == null && duel.myProgress == duel.partnerProgress) -> "Tied"
        winner == null -> if (duel.status == "EXPIRED") "Expired" else "No winner"
        winner == partnerUid -> "$partner won"
        else -> "You won"
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.md), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
            Text("$title · ${duelDate(duel.end)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(outcome, style = MaterialTheme.typography.headlineMedium)
            Text("You ${"%,d".format(duel.myProgress)}  ·  $partner ${"%,d".format(duel.partnerProgress)} ${if (streak) "days" else "steps"}")
        }
    }
}
