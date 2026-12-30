package com.couplefit.ui.trends

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.couplefit.ui.theme.AnimationTokens
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.VeriMotion
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal fun Long?.stepLabel(): String = this?.let { "%,d".format(it) } ?: "—"

@Composable
internal fun StepHistoryChart(
    data: TimeHorizonData,
    perspective: TelemetryPerspective,
    partner: String,
    reduceMotion: Boolean
) {
    val points = data.points
    val mine = perspective != TelemetryPerspective.PARTNER
    val theirs = perspective != TelemetryPerspective.YOU
    val paired = mine && theirs
    val context = LocalContext.current
    val monthly = data.horizon == "Year"
    val date = remember(monthly) { DateTimeFormatter.ofPattern(if (monthly) "MMM yyyy" else "MMM d") }
    val peak = points.maxOf { maxOf(if (mine) it.you ?: 0L else 0L, if (theirs) it.partner ?: 0L else 0L) }
    val latest = points.indexOfLast { (mine && it.you != null) || (theirs && it.partner != null) }
    var selected by remember(data.horizon, points.first().date, perspective) { mutableIntStateOf(-1) }
    val index = if (selected in points.indices) selected else latest.coerceAtLeast(0)
    val point = points[index]
    val label = point.date.format(date)
    val values = buildList {
        if (mine) add("You ${point.you.stepLabel()}")
        if (theirs) add("$partner ${point.partner.stepLabel()}")
    }.joinToString("  ·  ")
    val choose by rememberUpdatedState<(Int) -> Boolean> { next ->
        val current = if (selected in points.indices) selected else latest
        if (next == current || next !in points.indices) false else {
            selected = next
            CoupleFitHaptics.performSubtleTick(context)
            true
        }
    }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(data.horizon, perspective, reduceMotion) {
        if (!reduceMotion) {
            reveal.snapTo(0f)
            reveal.animateTo(1f, VeriMotion.reveal())
        }
    }
    val marker by animateFloatAsState(
        (index + 0.5f) / points.size,
        if (reduceMotion) snap() else AnimationTokens.SpringPhysical,
        label = "Selected date"
    )
    fun at(x: Float, width: Int) = (x * points.size / width).toInt().coerceIn(points.indices)

    Canvas(
        Modifier.fillMaxWidth().height(138.dp)
            .semantics {
                contentDescription = if (monthly) "Monthly steps" else "Daily steps"
                stateDescription = "$label, $values".replace("—", "no data")
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..points.lastIndex.toFloat(), points.size - 2)
                setProgress { choose(it.roundToInt().coerceIn(points.indices)) }
            }
            .pointerInput(points.size) { detectTapGestures { choose(at(it.x, size.width)) } }
            .pointerInput(points.size) {
                detectHorizontalDragGestures { change, _ -> choose(at(change.position.x, size.width)) }
            }
            .onKeyEvent { event ->
                event.type == KeyEventType.KeyDown && when (event.key) {
                    Key.DirectionLeft -> choose(index - 1)
                    Key.DirectionRight -> choose(index + 1)
                    else -> false
                }
            }
            .focusable()
    ) {
        val slot = size.width / points.size
        val width = minOf(if (paired) slot * 0.28f else slot * 0.55f, 24.dp.toPx())
        val floor = size.height - width / 2f - AppSpacing.sm.toPx()
        val travel = floor - width / 2f
        val progress = if (reduceMotion) 1f else reveal.value
        val x = marker * size.width
        repeat(4) { line ->
            val y = floor - travel * line / 3
            drawLine(VeriPalette.Hairline, Offset(0f, y), Offset(size.width, y))
        }
        drawRoundRect(
            VeriPalette.Paper.copy(alpha = 0.11f), Offset(x - slot / 2, 0f),
            Size(slot, size.height), CornerRadius(slot / 2)
        )
        drawCircle(VeriPalette.Lime, 3.dp.toPx(), Offset(x, size.height - 6.dp.toPx()))
        points.forEachIndexed { i, sample ->
            val center = (i + 0.5f) * slot
            val shift = if (paired) width * 0.62f else 0f
            val grow = ((progress - 0.22f * i / points.size) / 0.78f).coerceIn(0f, 1f)
            if (mine && sample.you != null) {
                val start = Offset(center - shift, floor)
                drawLine(VeriPalette.Jade, start, start.copy(y = floor - travel * (sample.you.toFloat() / peak.coerceAtLeast(1)) * grow), width, StrokeCap.Round)
            }
            if (theirs && sample.partner != null) {
                val start = Offset(center + shift, floor)
                drawLine(VeriPalette.Magenta, start, start.copy(y = floor - travel * (sample.partner.toFloat() / peak.coerceAtLeast(1)) * grow), width, StrokeCap.Round)
            }
        }
    }
    val week = points.size == 7 && LocalDensity.current.fontScale < 1.5f
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
        if (week) {
            val weekday = remember { DateTimeFormatter.ofPattern("EEEEE") }
            points.forEachIndexed { i, day ->
                Text(day.date.format(weekday), Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, color = if (i == index) VeriPalette.Lime else VeriPalette.Muted)
            }
        } else {
            Text(points.first().date.format(date), style = MaterialTheme.typography.labelMedium, color = VeriPalette.Muted)
            Text(points.last().date.format(date), style = MaterialTheme.typography.labelMedium, color = VeriPalette.Muted)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = AppSpacing.sm), horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = VeriPalette.Lime)
        Text(values, Modifier.weight(1f), textAlign = TextAlign.End, color = VeriPalette.Paper, style = MaterialTheme.typography.bodyMedium)
    }
}
