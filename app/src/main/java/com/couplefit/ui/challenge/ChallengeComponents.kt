package com.couplefit.ui.challenge

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.ui.theme.*
import com.couplefit.ui.veri.veriPress
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

@Composable
fun SideBySideChallengeCard(
    challenge: CoupleChallengeEntity,
    partnerName: String = "Partner",
    modifier: Modifier = Modifier
) {
    val isStepsRace = challenge.type == "STEPS_RACE" || challenge.type == "TOTAL_STEPS"
    val unitLabel = if (isStepsRace) "steps" else "days"
    val title = if (isStepsRace) "Steps Race" else "Active Minutes Streak"

    val goal = challenge.goal.coerceAtLeast(1L)
    val myRatio = (challenge.myProgress.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
    val partnerRatio = (challenge.partnerProgress.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

    val animatedMyProgress by animateFloatAsState(
        targetValue = myRatio,
        animationSpec = tween(durationMillis = 1000),
        label = "myProgress"
    )
    val animatedPartnerProgress by animateFloatAsState(
        targetValue = partnerRatio,
        animationSpec = tween(durationMillis = 1000),
        label = "partnerProgress"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .duelCardPress(onClickLabel = "View $title details")
            .iosGlass(shape = RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = null
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Title & Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Goal: ${challenge.goal} $unitLabel • ${challenge.start} to ${challenge.end}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (challenge.status == "ACTIVE") Color(0x3332D74B) else Color(0x33FFD60A)
                ) {
                    Text(
                        text = if (challenge.status == "ACTIVE") "ACTIVE" else "COMPLETED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (challenge.status == "ACTIVE") SystemGreen else Color(0xFFFFD60A),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Side-by-Side Progress Bars
            // 1. You
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "You",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = VitalsAccent
                    )
                    Text(
                        text = "${challenge.myProgress} / ${challenge.goal} $unitLabel (${(myRatio * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedMyProgress)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(VitalsAccent, Color(0xFF00E5FF))
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 2. Partner
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = StepsAccent
                    )
                    Text(
                        text = "${challenge.partnerProgress} / ${challenge.goal} $unitLabel (${(partnerRatio * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(animatedPartnerProgress)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(StepsAccent, SystemRed)
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Standing / Winner Banner
            if (challenge.status == "COMPLETED") {
                val winnerText = when (challenge.winnerUserId) {
                    "me" -> "You won the challenge!"
                    "TIE" -> "It's a tie! Incredible teamwork!"
                    null -> "Challenge finished!"
                    else -> "$partnerName won the challenge!"
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x22FFD60A),
                    border = BorderStroke(1.dp, Color(0x66FFD60A))
                ) {
                    Text(
                        text = winnerText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = Color(0xFFFFD60A),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                val diff = challenge.myProgress - challenge.partnerProgress
                val leaderText = when {
                    diff > 0 -> "You're leading by $diff $unitLabel!"
                    diff < 0 -> "$partnerName is leading by ${-diff} $unitLabel! Keep pushing!"
                    else -> "Tied neck-and-neck at ${challenge.myProgress} $unitLabel!"
                }
                Text(
                    text = leaderText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (diff >= 0) SystemGreen else StepsAccent
                )
            }
        }
    }
}

/**
 * Veri "rhythm setup" sheet: magenta aura, dot-matrix goal, ruler with a haptic tick per step,
 * start/end dates in dot-matrix and a pill CTA. Same contract as before: (type, goal).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartChallengeDialog(
    onDismiss: () -> Unit,
    onStartChallenge: (type: String, goal: Long) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedType by remember { mutableStateOf("STEPS_RACE") }
    val isSteps = selectedType == "STEPS_RACE"
    // Steps race goal is picked in thousands (10k..150k), streaks in days (3..30).
    var stepsK by remember { mutableIntStateOf(50) }
    var days by remember { mutableIntStateOf(7) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { java.time.LocalDate.now() }
    val end = remember { today.plusDays(7) }
    val dow = { d: java.time.LocalDate -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()).lowercase() }
    val jog by androidx.compose.animation.core.animateFloatAsState(
        targetValue = (if (isSteps) stepsK else days * 5) * 22.5f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 200f),
        label = "jog"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = VeriPalette.Lavender,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    ) {
        com.couplefit.ui.veri.AuraCard(
            fill = Brush.verticalGradient(listOf(VeriPalette.Lavender, VeriPalette.Lavender)),
            core = VeriPalette.Magenta,
            coreBounds = floatArrayOf(-0.34f, -0.06f, 1.34f, 0.8f),
            shape = androidx.compose.ui.graphics.RectangleShape,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dialogMeasure(minWidth = 320.dp, maxWidth = 520.dp)
                    .padding(top = 18.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "New challenge",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontSize = 22.sp),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    VeriSegment(
                        options = listOf("Steps", "Streak"),
                        selected = if (isSteps) 0 else 1,
                        onSelect = {
                            com.couplefit.ui.theme.CoupleFitHaptics.performSubtleTick(context)
                            selectedType = if (it == 0) "STEPS_RACE" else "ACTIVE_MINUTES_STREAK"
                        }
                    )
                }

                Spacer(Modifier.height(36.dp))
                com.couplefit.ui.veri.DotMatrixNumber(
                    value = (if (isSteps) stepsK else days).toString(),
                    dotSize = 11.dp,
                    color = Color(0xFFF3DBE9),
                    contentDescription = if (isSteps) "Goal ${stepsK} thousand steps" else "Goal $days days"
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (isSteps) "thousand steps" else "active days",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal, fontSize = 20.sp),
                    color = Color.White
                )
                Spacer(Modifier.height(14.dp))
                if (isSteps) {
                    com.couplefit.ui.veri.VeriRuler(
                        value = stepsK / 5, range = 2..30,
                        onValueChange = { stepsK = it * 5 },
                        contentDescription = "Steps goal",
                        valueLabel = { "${it * 5} thousand steps" }
                    )
                } else {
                    com.couplefit.ui.veri.VeriRuler(
                        value = days, range = 3..30,
                        onValueChange = { days = it },
                        contentDescription = "Streak goal",
                        valueLabel = { "$it days" }
                    )
                }

                Spacer(Modifier.height(40.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DateStamp("starts ${dow(today)}", today.dayOfMonth, Modifier.weight(1f))
                    DateStamp("ends ${dow(end)}", end.dayOfMonth, Modifier.weight(1f))
                    // decorative jog dial that turns with the goal
                    androidx.compose.foundation.Canvas(Modifier.size(78.dp)) {
                        val c = center
                        val r = size.minDimension / 2f
                        for (i in 0 until 30) {
                            val a = Math.toRadians((i * 12f + jog).toDouble())
                            val o = Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat())
                            val inner = Offset(c.x + (r * 0.84f * kotlin.math.cos(a)).toFloat(), c.y + (r * 0.84f * kotlin.math.sin(a)).toFloat())
                            drawLine(Color.White, inner, o, 1.5.dp.toPx())
                        }
                        drawCircle(Color.White, r * 0.56f, c)
                        drawCircle(Color(0xFFAAAAAA), 3.dp.toPx(), c)
                    }
                }

                Spacer(Modifier.height(36.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.18f))
                        .veriPress("Start challenge") {
                            com.couplefit.ui.theme.CoupleFitHaptics.performCelebration(context)
                            onStartChallenge(selectedType, if (isSteps) stepsK * 1000L else days.toLong())
                            onDismiss()
                        }
                        .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Text("Start challenge", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = Color.White)
                    Spacer(Modifier.width(22.dp))
                    Box(
                        Modifier.size(38.dp).background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = Color(0xFF111111))
                    }
                }
            }
        }
    }
}

@Composable
private fun DateStamp(label: String, day: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White)
        Spacer(Modifier.height(8.dp))
        com.couplefit.ui.veri.DotMatrixNumber(
            value = "%02d".format(day),
            dotSize = 3.5.dp,
            color = Color.White.copy(alpha = 0.7f),
            contentDescription = "$label $day"
        )
    }
}

/** Veri capsule toggle: a white thumb slides between two labels with a spring. */
@Composable
private fun VeriSegment(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val thumb by androidx.compose.animation.core.animateDpAsState(
        targetValue = 72.dp * selected,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "segment"
    )
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color(0x553A0A30))
            .padding(4.dp)
    ) {
        Box(
            Modifier
                .offset(x = thumb)
                .size(width = 72.dp, height = 36.dp)
                .background(Color.White, CircleShape)
        )
        Row {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .size(width = 72.dp, height = 36.dp)
                        .clip(CircleShape)
                        .veriPress("Choose $label") { onSelect(i) }
                        .semantics { this.selected = i == selected },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (i == selected) Color(0xFF111111) else Color.White
                    )
                }
            }
        }
    }
}
