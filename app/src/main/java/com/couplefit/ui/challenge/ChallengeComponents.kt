package com.couplefit.ui.challenge

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.theme.dialogMeasure
import com.couplefit.ui.veri.*
import java.time.LocalDate

@Composable
internal fun RacePanel(reduceMotion: Boolean, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides VeriPalette.Paper) {
        AuraCard(
            fill = Brush.linearGradient(listOf(VeriPalette.CobaltMid, VeriPalette.CobaltBright)),
            coreBounds = floatArrayOf(-0.55f, -0.4f, 1.05f, 1.4f),
            drift = true, reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxWidth(), content = content
        )
    }
}

@Composable
internal fun RaceInvite(partner: String, reduceMotion: Boolean, busy: Boolean, onClick: () -> Unit) {
    RacePanel(reduceMotion) {
        Text("No active duels", color = VeriPalette.Muted, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().padding(vertical = AppSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("You vs $partner", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(AppSpacing.sm))
                BoxWithConstraints {
                    DotMatrixNumber("50000", minOf(4.dp, maxWidth / 42), VeriPalette.Paper, "50,000", reduceMotion = reduceMotion)
                }
                Text("steps in 7 days", color = VeriPalette.Muted)
            }
            if (LocalDensity.current.fontScale < 1.6f) {
                RaceTracks(Modifier.fillMaxWidth(0.4f).aspectRatio(1f), reduceMotion)
            }
        }
        if (!busy) {
            Row(
                Modifier.fillMaxWidth().background(VeriPalette.Lime, CircleShape)
                    .veriPress("Set up 50k Steps Race", reduceMotion, onClick)
                    .heightIn(min = 52.dp).padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Start a race", Modifier.weight(1f), color = VeriPalette.Ink, style = MaterialTheme.typography.titleMedium)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = VeriPalette.Ink)
            }
        }
    }
}

/** Two runners orbit the flag on the invitation. Actual duels use the same lanes for goal progress. */
@Composable
private fun RaceTracks(modifier: Modifier, reduceMotion: Boolean, duel: CoupleChallengeEntity? = null) {
    val turn = if (duel == null && !reduceMotion) {
        rememberInfiniteTransition(label = "Invitation").animateFloat(
            0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "Lap"
        )
    } else null
    val goal = duel?.goal?.coerceAtLeast(1L) ?: 1L
    var ready by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { ready = true }
    @Composable
    fun sweep(progress: Long?): State<Float> = animateFloatAsState(
        if (!ready) 0f else if (progress == null) 235f else 360f * (progress.toFloat() / goal).coerceIn(0f, 1f),
        if (reduceMotion) snap() else VeriMotion.reveal(), label = "Goal arc"
    )
    val mine = sweep(duel?.myProgress)
    val theirs = sweep(duel?.partnerProgress)
    Box(modifier.drawWithCache {
        val side = size.minDimension
        val stroke = Stroke(side * 0.073f, cap = StrokeCap.Round)
        val outer = Offset(side * 0.11f, side * 0.11f)
        val inner = Offset(side * 0.215f, side * 0.215f)
        val outerSize = Size(side * 0.78f, side * 0.78f)
        val innerSize = Size(side * 0.57f, side * 0.57f)
        val tick = Offset(side / 2f, side * 0.015f)
        val tickEnd = Offset(side / 2f, side * 0.05f)
        onDrawBehind {
            repeat(60) { index ->
                rotate(index * 6f) {
                    drawLine(if (index % 5 == 0) VeriPalette.Paper else VeriPalette.Hairline, tick, tickEnd, side * 0.009f)
                }
            }
            val phase = turn?.value ?: 0f
            drawCircle(VeriPalette.Hairline, side * 0.39f, style = stroke)
            drawCircle(VeriPalette.Hairline, side * 0.285f, style = stroke)
            drawArc(VeriPalette.Jade, phase - 90f, mine.value, false, outer, outerSize, style = stroke)
            drawArc(VeriPalette.Magenta, if (duel == null) phase + 90f else -90f, theirs.value, false, inner, innerSize, style = stroke)
        }
    }, contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Flag, null, Modifier.fillMaxSize(0.31f), tint = VeriPalette.Lime)
    }
}

@Composable
fun SideBySideChallengeCard(
    challenge: CoupleChallengeEntity,
    modifier: Modifier = Modifier,
    partnerName: String = "Partner",
    reduceMotion: Boolean = false
) {
    val streak = challenge.type == "ACTIVE_MINUTES_STREAK"
    val unit = if (streak) "days" else "steps"
    val diff = challenge.myProgress - challenge.partnerProgress
    val distance = kotlin.math.abs(diff)
    val gap = "%,d".format(distance) + " " + if (distance == 1L) unit.dropLast(1) else unit
    val lead = when {
        diff > 0 -> "You lead by $gap"
        diff < 0 -> "$partnerName leads by $gap"
        else -> "Tied"
    }
    Box(modifier) {
        RacePanel(reduceMotion) {
            Text(if (streak) "Active Streak" else "Steps Race", style = MaterialTheme.typography.titleLarge)
            Text("${duelDate(challenge.start)} – ${duelDate(challenge.end)}", color = VeriPalette.Muted)
            Spacer(Modifier.height(AppSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpacing.xxs)) {
                    Text("You", color = VeriPalette.Jade)
                    Text("%,d / %,d %s".format(challenge.myProgress, challenge.goal, unit))
                    Spacer(Modifier.height(AppSpacing.xs))
                    Text(partnerName, color = VeriPalette.Magenta)
                    Text("%,d / %,d %s".format(challenge.partnerProgress, challenge.goal, unit))
                }
                if (LocalDensity.current.fontScale < 1.6f) {
                    RaceTracks(Modifier.fillMaxWidth(0.38f).aspectRatio(1f), reduceMotion, challenge)
                }
            }
            Spacer(Modifier.height(AppSpacing.md))
            Text(lead, style = MaterialTheme.typography.titleMedium, color = VeriPalette.Lime)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StartChallengeDialog(
    onDismiss: () -> Unit,
    onStartChallenge: (type: String, goal: Long, durationDays: Long) -> Unit,
    preset: DuelFormat = DuelFormat.RACE,
    reduceMotion: Boolean = false
) {
    var steps by rememberSaveable { mutableStateOf(preset != DuelFormat.STREAK) }
    var stepsK by rememberSaveable { mutableIntStateOf(if (preset == DuelFormat.STREAK) 50 else preset.stepsK) }
    var days by rememberSaveable { mutableIntStateOf(7) }
    val duration = if (steps) preset.days else maxOf(7L, days.toLong())
    val today = LocalDate.now()
    val end = today.duelEnd(duration)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = VeriPalette.CobaltMid, contentColor = VeriPalette.Paper
    ) {
        AuraCard(
            fill = Brush.verticalGradient(listOf(VeriPalette.CobaltMid, VeriPalette.Surface)),
            core = VeriPalette.Ink, shape = RectangleShape, reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        ) {
            Column(
                Modifier.align(Alignment.CenterHorizontally).dialogMeasure().fillMaxWidth().navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                Text("New challenge", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                VeriSegmented(
                    listOf("Steps", "Streak"), if (steps) 0 else 1,
                    onSelect = { steps = it == 0 }, reduceMotion = reduceMotion
                )
                DotMatrixNumber(
                    value = (if (steps) stepsK else days).toString(),
                    dotSize = 8.dp, color = if (steps) VeriPalette.Jade else VeriPalette.Magenta,
                    contentDescription = if (steps) "Goal $stepsK thousand steps" else "Goal $days days",
                    reduceMotion = reduceMotion
                )
                Text(if (steps) "thousand steps" else "active days · 30 min per day")
                key(steps) {
                    VeriRuler(
                        value = if (steps) stepsK / 5 else days,
                        range = if (steps) 2..30 else 3..30,
                        onValueChange = { if (steps) stepsK = it * 5 else days = it },
                        contentDescription = if (steps) "Steps goal" else "Streak goal",
                        valueLabel = { if (steps) "${it * 5} thousand steps" else "$it days" },
                        reduceMotion = reduceMotion
                    )
                }
                Text("$duration days", style = MaterialTheme.typography.titleLarge)
                Text("${duelDate(today.toString())} – ${duelDate(end.toString())}", color = VeriPalette.Muted)
                VeriPillButton(
                    text = "Start challenge", modifier = Modifier.fillMaxWidth(),
                    filled = true, reduceMotion = reduceMotion,
                    onClick = {
                        val type = if (steps) "STEPS_RACE" else "ACTIVE_MINUTES_STREAK"
                        onStartChallenge(type, if (steps) stepsK * 1000L else days.toLong(), duration)
                        onDismiss()
                    }
                )
            }
        }
    }
}
