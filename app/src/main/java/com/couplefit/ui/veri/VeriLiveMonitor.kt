package com.couplefit.ui.veri

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.components.ChartDataPoint
import com.couplefit.ui.theme.sharedAccent
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow

private const val TICKS = 41

/**
 * Card 02 "Live monitoring" from the Veri website: a strip of ticks whose heights follow today's
 * heart-rate samples, with the newest sample as the lime tick in the middle and the strip fading
 * toward both edges. Ticks grow in on the measured reveal curve, a scan highlight then sweeps
 * across every few seconds and the lime tick pulses. Without samples it says so and stays flat.
 */
@Composable
fun VeriLiveMonitorCard(
    heartRatePoints: List<ChartDataPoint>,
    partnerHeartRate: Int,
    reduceMotion: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val samples = heartRatePoints.map { it.value }.filter { it > 0f }
    val latest = samples.lastOrNull()?.toInt()

    val grow = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (grow.value < 1f) {
            delay(VeriMotion.REVEAL_STAGGER_MS)
            grow.animateTo(1f, tween(VeriMotion.REVEAL_DURATION_MS, easing = VeriMotion.RevealEasing))
        }
    }
    val t = rememberInfiniteTransition(label = "monitor")
    val scan by if (reduceMotion) remember { mutableFloatStateOf(-1f) } else
        t.animateFloat(-0.3f, 1.3f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "scan")
    val pulse by if (reduceMotion) remember { mutableFloatStateOf(1f) } else
        t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse")

    // The newest sample sits at the centre tick; older samples run off to the left.
    val center = TICKS / 2
    val heights = FloatArray(TICKS) { 0.12f }
    if (samples.isNotEmpty()) {
        val lo = samples.min()
        val hi = samples.max()
        val span = (hi - lo).coerceAtLeast(8f)
        for (k in 0..center) {
            val s = samples.getOrNull(samples.lastIndex - (center - k)) ?: continue
            heights[k] = 0.22f + 0.78f * ((s - lo) / span).coerceIn(0f, 1f)
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
            .veriPress(onClickLabel = "Open heart rate", reduceMotion = reduceMotion, onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .clearAndSetSemantics {
                contentDescription = if (latest != null) {
                    "Live monitoring. Latest heart rate $latest bpm from ${samples.size} samples today." +
                        if (partnerHeartRate > 0) " Partner average $partnerHeartRate bpm." else ""
                } else "Live monitoring. No heart-rate samples yet today."
            }
    ) {
        Text("02.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(18.dp))
        val signal = MaterialTheme.colorScheme.sharedAccent
        val tick = MaterialTheme.colorScheme.onSurface
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val gap = size.width / (TICKS - 1)
            val mid = size.height / 2f
            for (k in 0 until TICKS) {
                val x = k * gap
                val edge = (1f - abs(k - center) / center.toFloat()).coerceIn(0f, 1f).pow(0.7f)
                // left-to-right growth on the reveal curve
                val local = ((grow.value * 1.4f) - k / TICKS.toFloat() * 0.4f).coerceIn(0f, 1f)
                val scanBoost = exp(-((k / (TICKS - 1f) - scan) * 9f).pow(2))
                val isNow = k == center && samples.isNotEmpty()
                val h = size.height * (if (isNow) 0.95f else heights[k]) * local
                val color = when {
                    isNow -> signal.copy(alpha = pulse)
                    k > center -> tick.copy(alpha = 0.12f * edge)
                    else -> tick.copy(alpha = (0.28f + 0.5f * scanBoost) * edge)
                }
                drawLine(
                    color,
                    Offset(x, mid - h / 2f),
                    Offset(x, mid + h / 2f),
                    strokeWidth = (if (isNow) 2.5f else 1.6f).dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (latest != null) "Heart rate renders as it lands. Now $latest bpm" +
                (if (partnerHeartRate > 0) " · partner avg $partnerHeartRate bpm." else ".")
            else "No heart-rate samples yet today. Connect a watch to Health Connect to see your rhythm here.",
            fontSize = 14.sp,
            lineHeight = 19.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("LIVE MONITORING", fontSize = 11.sp, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Open →", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
