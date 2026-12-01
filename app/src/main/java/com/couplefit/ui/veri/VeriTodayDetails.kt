package com.couplefit.ui.veri

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.data.local.CoupleChallengeEntity
import com.couplefit.ui.theme.VeriPalette
import kotlin.math.abs

private val Label = 14.sp

/**
 * The lower half of Today, built only from Veri parts: a "who's ahead" card drawn like Veri's
 * *Time in range* card, a cheer row of Veri pills, and the active challenge as a colour-field card
 * with dot-matrix progress and a tick ruler. Replaces the old three-page pager and its
 * horseshoe dials.
 */
@Composable
fun VeriTodayDetails(
    userName: String,
    partnerName: String,
    mySteps: Long,
    partnerSteps: Long,
    challenge: CoupleChallengeEntity?,
    onSendCheer: (String) -> Unit,
    onOpenChallenges: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onOpenTogether: () -> Unit = {},
    /** False until the partner syncs today; the lead card then waits instead of comparing against 0. */
    partnerHasTodayData: Boolean = true
) {
    val pName = partnerName.ifBlank { "Partner" }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VeriRise(0, reduceMotion) {
            Text(
                "Together",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontSize = 22.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
        VeriRise(1, reduceMotion) { LeadCard(pName, mySteps, partnerSteps, partnerHasTodayData, reduceMotion, onOpenTogether) }
        VeriRise(2, reduceMotion) { CheerRow(pName, onSendCheer, reduceMotion) }
        VeriRise(3, reduceMotion) { ChallengeCard(challenge, pName, onOpenChallenges, reduceMotion) }
    }
}

/** Veri "Time in range": jade field, salmon-to-red bar, lime marker at your share of the steps. */
@Composable
private fun LeadCard(
    partnerName: String,
    mySteps: Long,
    partnerSteps: Long,
    partnerHasTodayData: Boolean,
    reduceMotion: Boolean,
    onOpen: () -> Unit
) {
    val total = mySteps + partnerSteps
    val share = if (total > 0 && partnerHasTodayData) mySteps.toFloat() / total else 0.5f
    val diff = mySteps - partnerSteps
    // First name: "AkashDeep Sahu +5,928" wrapped to two lines at 30 sp.
    val partnerFirst = com.couplefit.domain.model.firstNameOf(partnerName)
    val headline = when {
        !partnerHasTodayData -> "Waiting for $partnerFirst"
        total == 0L -> "Even"
        diff > 0 -> "You +${"%,d".format(diff)}"
        diff < 0 -> "$partnerFirst +${"%,d".format(abs(diff))}"
        else -> "Tied"
    }
    val showStepsUnit = partnerHasTodayData && total > 0L
    AuraCard(
        fill = Brush.linearGradient(listOf(VeriPalette.Jade, VeriPalette.Jade)),
        reduceMotion = reduceMotion,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 146.dp)
            .veriPress(onClickLabel = "Open together steps", reduceMotion = reduceMotion, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = "Who's ahead today: $headline. You ${"%,d".format(mySteps)} steps, $partnerName ${"%,d".format(partnerSteps)} steps."
            }
    ) {
        Text("Who's ahead", color = Color.White.copy(alpha = 0.92f), fontSize = Label)
        Spacer(Modifier.height(18.dp))
        MarkerBar(share, replayKey = 0, reduceMotion = reduceMotion)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            // An explicit line height: the inherited one is smaller than 30 sp, so a wrapped headline overlapped itself.
            Text(headline, color = Color.White, fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
            if (showStepsUnit) Text("steps", color = Color.White, fontSize = Label, modifier = Modifier.padding(bottom = 5.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row {
            Text("[ You ]", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("[ $partnerName ]", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
    }
}

/** Preset cheers as outlined Veri chips plus the cream "Send (+)" pill. */
@Composable
private fun CheerRow(partnerName: String, onSendCheer: (String) -> Unit, reduceMotion: Boolean) {
    val cheers = listOf("Let's walk", "You've got this", "Close your rings", "Sync your steps")
    var picked by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            cheers.forEachIndexed { i, text ->
                val on = i == picked
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (on) VeriPalette.Paper.copy(alpha = 0.14f) else Color.Transparent)
                        .border(1.dp, VeriPalette.Paper.copy(alpha = if (on) 0.6f else 0.25f), RoundedCornerShape(percent = 50))
                        .veriPress(onClickLabel = "Pick \"$text\"", reduceMotion = reduceMotion) { picked = i }
                        .semantics { role = Role.RadioButton; selected = on }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text, color = VeriPalette.Paper, fontSize = 14.sp)
                }
            }
        }
        VeriPillButton(
            text = "Cheer $partnerName",
            onClick = { onSendCheer(cheers[picked]) },
            filled = true,
            reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Veri "Reminder" field: magenta colour field, dot-matrix progress, tick ruler with lime needle. */
@Composable
private fun ChallengeCard(
    challenge: CoupleChallengeEntity?,
    partnerName: String,
    onOpenChallenges: () -> Unit,
    reduceMotion: Boolean
) {
    AuraCard(
        fill = Brush.linearGradient(listOf(VeriPalette.Lavender, VeriPalette.Magenta)),
        core = Color(0xFF5A0B36),
        coreBounds = floatArrayOf(0.15f, 0.05f, 0.85f, 0.95f),
        reduceMotion = reduceMotion,
        modifier = Modifier
            .fillMaxWidth()
            .veriPress(onClickLabel = "Open challenges", reduceMotion = reduceMotion, onClick = onOpenChallenges)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Challenge", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
            StatusPill(if (challenge != null) "On" else "Off", on = challenge != null)
        }
        Spacer(Modifier.height(18.dp))
        if (challenge == null) {
            Text(
                "No race running. Start a 7-day steps race with $partnerName.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 15.sp
            )
            Spacer(Modifier.height(16.dp))
            VeriPillButton(text = "Start a race", onClick = onOpenChallenges, reduceMotion = reduceMotion)
        } else {
            val isStreak = challenge.type == "ACTIVE_MINUTES_STREAK"
            val unit = if (isStreak) "day streak" else "steps"
            val fraction = if (challenge.goal > 0) (challenge.myProgress.toFloat() / challenge.goal).coerceIn(0f, 1f) else 0f
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val digits = challenge.myProgress.coerceAtLeast(0).toString()
                DotMatrixNumber(
                    value = digits,
                    dotSize = if (digits.length <= 4) 6.dp else 5.dp,
                    color = Color.White,
                    contentDescription = "You: ${challenge.myProgress} $unit of ${challenge.goal}",
                    reduceMotion = reduceMotion
                )
                Spacer(Modifier.height(8.dp))
                Text(unit, color = Color.White, fontSize = Label)
                Spacer(Modifier.height(14.dp))
                MiniRuler(fraction, replayKey = 0, reduceMotion = reduceMotion)
                Spacer(Modifier.height(14.dp))
                Text(
                    "$partnerName ${"%,d".format(challenge.partnerProgress)} · goal ${"%,d".format(challenge.goal)}",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )
            }
        }
    }
}

/** The small "On (●)" pill from Veri's Reminder card. */
@Composable
private fun StatusPill(text: String, on: Boolean) {
    Row(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.Black.copy(alpha = 0.28f))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = Color.White, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .padding(2.dp)
                .width(20.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(if (on) Color.White else Color.White.copy(alpha = 0.35f))
        )
    }
}
