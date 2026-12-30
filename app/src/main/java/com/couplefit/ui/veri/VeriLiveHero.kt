package com.couplefit.ui.veri

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
                color = MaterialTheme.colorScheme.onBackground,
                contentDescription = "${person.label}: ${person.steps} steps today",
                reduceMotion = reduceMotion
            )
        }
        Spacer(Modifier.height(8.dp))
        Text("steps today", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val fg by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
        if (reduceMotion) snap() else tween(220), label = "chipFg"
    )
    val scale by animateFloatAsState(
        if (isSelected) 1f else 0.92f,
        if (reduceMotion) snap() else spring(dampingRatio = 0.55f, stiffness = 380f), label = "chipScale"
    )
    Box(
        modifier = Modifier
            .size(52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .glassBubble(isSelected, CircleShape)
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
