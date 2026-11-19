package com.couplefit.ui.veri

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.VeriPalette

/**
 * The Veri "live graph" head of the Today screen, rebuilt for two people.
 *
 * Veri's round day chips become a You / Us / Partner selector; the dot-matrix number re-forms
 * when the selection changes and the converging wave drifts under the lime "now" marker.
 * Entrance follows the measured Sugar-reel order: label, then number, then the wave drawing in.
 */
@Composable
fun VeriLiveHero(
    userName: String,
    partnerName: String,
    userSteps: Long,
    partnerSteps: Long,
    pulseKey: Any?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val people = listOf(
        HeroPerson(initialOf(userName, "Y"), "You", userSteps),
        HeroPerson("2", "Together", userSteps + partnerSteps),
        HeroPerson(initialOf(partnerName, "P"), partnerName.ifBlank { "Partner" }, partnerSteps)
    )
    var selected by rememberSaveable { mutableIntStateOf(1) }
    val person = people[selected]

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        VeriRise(0, reduceMotion) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                people.forEachIndexed { i, p ->
                    HeroChip(
                        text = p.chip,
                        label = p.label,
                        isSelected = i == selected,
                        reduceMotion = reduceMotion,
                        onClick = { selected = i }
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        VeriRise(1, reduceMotion) {
            Text(
                person.label,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
        }
        Spacer(Modifier.height(10.dp))
        VeriRise(2, reduceMotion) {
            val digits = person.steps.coerceAtLeast(0).toString()
            DotMatrixNumber(
                value = digits,
                dotSize = if (digits.length <= 4) 7.dp else if (digits.length == 5) 6.dp else 5.dp,
                color = VeriPalette.Paper,
                contentDescription = "${person.label}: ${person.steps} steps today",
                reduceMotion = reduceMotion
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("steps today", fontSize = 13.sp, color = VeriPalette.Muted)
        Spacer(Modifier.height(6.dp))
        ConvergingWave(pulseKey = pulseKey ?: Unit, reduceMotion = reduceMotion)
    }
}

private data class HeroPerson(val chip: String, val label: String, val steps: Long)

private fun initialOf(name: String, fallback: String): String =
    name.trim().firstOrNull { it.isLetter() }?.uppercaseChar()?.toString() ?: fallback

@Composable
private fun HeroChip(
    text: String,
    label: String,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        if (isSelected) VeriPalette.Paper else Color.Transparent,
        if (reduceMotion) snap() else tween(220), label = "chipBg"
    )
    val fg by animateColorAsState(
        if (isSelected) VeriPalette.Ink else VeriPalette.Paper,
        if (reduceMotion) snap() else tween(220), label = "chipFg"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (isSelected) Color.Transparent else VeriPalette.Paper.copy(alpha = 0.28f), CircleShape)
            .veriPress(onClickLabel = "Show $label", reduceMotion = reduceMotion, onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = isSelected
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 15.sp)
    }
}
