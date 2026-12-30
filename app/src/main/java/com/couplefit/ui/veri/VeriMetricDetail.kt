package com.couplefit.ui.veri

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.sharedAccent
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale

/**
 * Full-screen view of one metric for both partners, opened from any Today card. It expands out
 * of the card (scale, corner radius and defocus on the measured Veri curve) and lays out like
 * Veri's live-graph screen: back chip and day chips, dot-matrix values, then the two-line graph.
 */
@Composable
fun VeriMetricDetailHost(
    metric: VeriMetric?,
    userName: String,
    partnerName: String,
    reduceMotion: Boolean,
    onDismiss: () -> Unit,
    viewModel: MetricHistoryViewModel = hiltViewModel()
) {
    val week by viewModel.week.collectAsState()
    var shown by remember { mutableStateOf<VeriMetric?>(null) }
    LaunchedEffect(metric) { if (metric != null) shown = metric }
    val current = shown ?: return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = remember(current) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(current) { if (!reduceMotion) open.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 240f)) }
    val dismiss by rememberUpdatedState(onDismiss)
    fun close() {
        scope.launch {
            CoupleFitHaptics.performSubtleTick(context)
            if (!reduceMotion) open.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
            shown = null
            dismiss()
        }
    }

    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // A Compose dialog window stops at the status bar; stretch it edge to edge so the view
        // is truly full screen (the content pads itself for the system bars).
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                w.setDimAmount(0f)
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    w.attributes = w.attributes.apply {
                        layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            }
        }
        val density = LocalDensity.current
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = open.value
                    alpha = (p * 1.4f).coerceIn(0f, 1f)
                    val s = 0.9f + 0.1f * p
                    scaleX = s; scaleY = s
                    translationY = (1f - p) * with(density) { 48.dp.toPx() }
                    // The open spring overshoots past 1; a negative radius crashes the layer outline.
                    shape = RoundedCornerShape((30f * (1f - p)).coerceAtLeast(0f).dp)
                    clip = true
                }
        ) {
            VeriAmbientBackground(reduceMotion = reduceMotion, modifier = Modifier.fillMaxSize())
            MetricDetailContent(
                metric = current,
                days = week,
                userName = userName,
                partnerName = partnerName.ifBlank { "Partner" },
                reduceMotion = reduceMotion,
                onClose = { close() }
            )
        }
    }
}

@Composable
private fun MetricDetailContent(
    metric: VeriMetric,
    days: List<VeriDay>,
    userName: String,
    partnerName: String,
    reduceMotion: Boolean,
    onClose: () -> Unit
) {
    var selected by rememberSaveable(metric) { mutableIntStateOf(6) }
    val day = days.getOrNull(selected)
    val mine = day?.let { metric.valueOf(it.me) }
    val theirs = day?.let { metric.valueOf(it.partner) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        VeriRise(0, reduceMotion) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VeriBackChip(onClick = onClose)
                days.forEachIndexed { i, d ->
                    DayChip(
                        letter = d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        label = d.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                        isSelected = i == selected,
                        reduceMotion = reduceMotion,
                        onClick = { selected = i },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Spacer(Modifier.height(30.dp))
        VeriRise(1, reduceMotion, Modifier.fillMaxWidth()) {
            Text(
                metric.title,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() }
            )
        }
        Spacer(Modifier.height(14.dp))
        VeriRise(2, reduceMotion, Modifier.fillMaxWidth()) {
            if (metric == VeriMetric.Together) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val total = (mine ?: 0L) + (theirs ?: 0L)
                    DotMatrixNumber(
                        value = total.toString(),
                        dotSize = if (total < 100_000) 6.dp else 5.dp,
                        color = MaterialTheme.colorScheme.onBackground,
                        contentDescription = "Together ${"%,d".format(total)} ${metric.unit}",
                        reduceMotion = reduceMotion
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("${metric.unit} together", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    PersonValue(userName.ifBlank { "You" }, mine, metric, MaterialTheme.colorScheme.onBackground, reduceMotion)
                    PersonValue(partnerName, theirs, metric, MaterialTheme.colorScheme.secondary, reduceMotion)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        CoupleLineGraph(
            days = days,
            metric = metric,
            selected = selected,
            onSelect = { selected = it },
            reduceMotion = reduceMotion,
            partnerName = partnerName
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Legend("You", MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.width(20.dp))
            Legend(partnerName, MaterialTheme.colorScheme.secondary)
        }
        Spacer(Modifier.height(26.dp))
        VeriRise(3, reduceMotion) { WeekSummary(days, metric, partnerName) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PersonValue(name: String, value: Long?, metric: VeriMetric, tint: Color, reduceMotion: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(8.dp))
            Text(name, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        val v = value ?: 0L
        DotMatrixNumber(
            value = v.toString(),
            dotSize = if (v < 10_000) 4.dp else 3.4.dp,
            color = tint,
            contentDescription = if (value == null) "$name: no data" else "$name: ${"%,d".format(v)} ${metric.unit}",
            reduceMotion = reduceMotion
        )
        Spacer(Modifier.height(6.dp))
        Text(if (value == null) "no data" else metric.unit, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Legend(label: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(16.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(tint))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DayChip(
    letter: String,
    label: String,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fg by animateColorAsState(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground, if (reduceMotion) snap() else tween(200), label = "dayFg")
    val scale by animateFloatAsState(
        if (isSelected) 1f else 0.9f,
        if (reduceMotion) snap() else spring(dampingRatio = 0.55f, stiffness = 380f),
        label = "dayScale"
    )
    Box(modifier.sizeIn(maxWidth = 44.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                // Hit area first: the idle scale below is visual only, so the target stays full size.
                .veriPress(onClickLabel = "Show $label", reduceMotion = reduceMotion, onClick = onClick)
                .semantics { role = Role.Tab; selected = isSelected }
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .glassBubble(isSelected, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(letter, color = fg, fontSize = 13.sp)
        }
    }
}

/**
 * Seven-day graph for both partners: draws in left to right on the measured Veri curve, the
 * selected day carries the lime marker and a breathing halo, tap or drag to move between days.
 */
@Composable
private fun CoupleLineGraph(
    days: List<VeriDay>,
    metric: VeriMetric,
    selected: Int,
    onSelect: (Int) -> Unit,
    reduceMotion: Boolean,
    partnerName: String
) {
    val context = LocalContext.current
    val myLine = MaterialTheme.colorScheme.onBackground
    val partnerLine = MaterialTheme.colorScheme.secondary
    val signal = MaterialTheme.colorScheme.sharedAccent
    val drawIn = remember(metric) { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(metric) {
        if (!reduceMotion) {
            drawIn.snapTo(0f)
            kotlinx.coroutines.delay(VeriMotion.REVEAL_STAGGER_MS * 2)
            drawIn.animateTo(1f, VeriMotion.reveal())
        }
    }
    val markerX by animateFloatAsState(
        selected.toFloat(),
        if (reduceMotion) snap() else spring(dampingRatio = 0.7f, stiffness = 320f),
        label = "marker"
    )
    val halo by if (reduceMotion) remember { mutableStateOf(0.5f) } else rememberInfiniteTransition(label = "halo")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "haloPulse")
    val select by rememberUpdatedState(onSelect)
    val current by rememberUpdatedState(selected)

    val mine = days.map { metric.valueOf(it.me) }
    val theirs = days.map { metric.valueOf(it.partner) }
    val all = (mine + theirs).filterNotNull()
    val top = ((all.maxOrNull() ?: 0L).coerceAtLeast(if (metric == VeriMetric.HeartRate) 60L else 10L) * 1.18f)
    val bottom = if (metric == VeriMetric.HeartRate && all.isNotEmpty()) (all.min() * 0.8f) else 0f
    val description = days.indices.joinToString("; ") { i ->
        "${days[i].date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}: you ${mine[i] ?: "no data"}, $partnerName ${theirs[i] ?: "no data"}"
    }

    fun indexAt(x: Float, width: Float): Int {
        if (days.isEmpty()) return 0
        val pad = width * 0.06f
        val step = (width - 2 * pad) / (days.size - 1).coerceAtLeast(1)
        return ((x - pad) / step).let { kotlin.math.round(it).toInt() }.coerceIn(0, days.lastIndex)
    }
    fun pick(i: Int) {
        if (i != current) {
            CoupleFitHaptics.performSubtleTick(context)
            select(i)
        }
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .semantics { contentDescription = "${metric.title}, last 7 days. $description" }
            .pointerInput(days.size) {
                detectTapGestures { pick(indexAt(it.x, size.width.toFloat())) }
            }
            .pointerInput(days.size) {
                detectHorizontalDragGestures { change, _ -> pick(indexAt(change.position.x, size.width.toFloat())) }
            }
    ) {
        if (days.isEmpty()) return@Canvas
        val pad = size.width * 0.06f
        val chartTop = 22.dp.toPx()
        val chartBottom = size.height - 10.dp.toPx()
        val step = (size.width - 2 * pad) / (days.size - 1).coerceAtLeast(1)
        fun x(i: Int) = pad + i * step
        fun y(v: Long) = chartBottom - ((v - bottom) / (top - bottom).coerceAtLeast(1f)) * (chartBottom - chartTop)

        // hairline grid
        for (g in 0..3) {
            val gy = chartTop + (chartBottom - chartTop) * g / 3f
            drawLine(myLine.copy(alpha = 0.06f), Offset(pad, gy), Offset(size.width - pad, gy), 1.dp.toPx())
        }

        clipRect(right = size.width * drawIn.value) {
            drawSeries(theirs, ::x, ::y, partnerLine, chartBottom, fill = true)
            drawSeries(mine, ::x, ::y, myLine, chartBottom, fill = false)
        }

        // selected day: dashed guide, lime marker, breathing halo on both points
        val mx = pad + markerX * step
        drawLine(
            myLine.copy(alpha = 0.35f), Offset(mx, chartTop), Offset(mx, chartBottom), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )
        val tri = Path().apply {
            moveTo(mx - 6.dp.toPx(), chartTop - 14.dp.toPx()); lineTo(mx + 6.dp.toPx(), chartTop - 14.dp.toPx()); lineTo(mx, chartTop - 3.dp.toPx()); close()
        }
        drawPath(tri, signal)
        if (drawIn.value >= 0.98f) {
            listOf(theirs to partnerLine, mine to myLine).forEach { (series, tint) ->
                series.getOrNull(selected)?.let { v ->
                    val c = Offset(x(selected), y(v))
                    drawCircle(tint.copy(alpha = 0.18f + 0.12f * halo), radius = (9f + 5f * halo).dp.toPx(), center = c)
                    drawCircle(tint, radius = 4.5.dp.toPx(), center = c)
                }
            }
            // glass knob (Hydroflask) on your point, or your partner's when you have no data
            (mine.getOrNull(selected) ?: theirs.getOrNull(selected))?.let { v ->
                val c = Offset(x(selected), y(v))
                val r = 11.dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.14f), radius = r, center = c)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.35f), Color.Transparent),
                        center = c + Offset(-3.dp.toPx(), -4.dp.toPx()), radius = 9.dp.toPx()
                    ),
                    radius = r, center = c
                )
                drawCircle(Color.White.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(1.2.dp.toPx()))
                drawCircle(Color.White, radius = 3.dp.toPx(), center = c)
            }
        }
    }
}

/** Smooth line through the non-null points (gaps stay open), with an optional soft area fill. */
private fun DrawScope.drawSeries(
    values: List<Long?>,
    x: (Int) -> Float,
    y: (Long) -> Float,
    tint: Color,
    baseline: Float,
    fill: Boolean
) {
    var run = mutableListOf<Offset>()
    val runs = mutableListOf<List<Offset>>()
    values.forEachIndexed { i, v ->
        if (v == null) { if (run.isNotEmpty()) runs += run; run = mutableListOf() } else run += Offset(x(i), y(v))
    }
    if (run.isNotEmpty()) runs += run
    runs.forEach { pts ->
        val line = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (k in 1 until pts.size) {
                val a = pts[k - 1]; val b = pts[k]
                val mid = (a.x + b.x) / 2f
                cubicTo(mid, a.y, mid, b.y, b.x, b.y)
            }
        }
        if (fill && pts.size > 1) {
            val area = Path().apply {
                addPath(line)
                lineTo(pts.last().x, baseline); lineTo(pts.first().x, baseline); close()
            }
            drawPath(area, Brush.verticalGradient(listOf(tint.copy(alpha = 0.28f), Color.Transparent), startY = pts.minOf { it.y }, endY = baseline))
        }
        drawPath(line, tint, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        pts.forEach { drawCircle(tint.copy(alpha = 0.9f), radius = 2.5.dp.toPx(), center = it) }
    }
}

/** Week totals, daily averages and how many days each of you led, as three small Veri plates. */
@Composable
private fun WeekSummary(days: List<VeriDay>, metric: VeriMetric, partnerName: String) {
    val mine = days.mapNotNull { metric.valueOf(it.me) }
    val theirs = days.mapNotNull { metric.valueOf(it.partner) }
    val averaged = metric == VeriMetric.HeartRate
    fun total(xs: List<Long>) = if (averaged) (if (xs.isEmpty()) 0 else xs.sum() / xs.size) else xs.sum()
    val led = days.count { d -> (metric.valueOf(d.me) ?: 0L) > (metric.valueOf(d.partner) ?: 0L) }
    val theyLed = days.count { d -> (metric.valueOf(d.partner) ?: 0L) > (metric.valueOf(d.me) ?: 0L) }
    Column(Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (averaged) {
            // A higher pulse is not "winning": heart rate gets averages, peaks and coverage.
            SummaryPlate("7-day avg", "%,d".format(total(mine)), "%,d".format(total(theirs)), Modifier.weight(1f))
            SummaryPlate("Highest", "%,d".format(mine.maxOrNull() ?: 0L), "%,d".format(theirs.maxOrNull() ?: 0L), Modifier.weight(1f))
            SummaryPlate("Days recorded", mine.size.toString(), theirs.size.toString(), Modifier.weight(1f))
        } else {
            SummaryPlate("7-day total", "%,d".format(total(mine)), "%,d".format(total(theirs)), Modifier.weight(1f))
            SummaryPlate(
                "Daily avg",
                "%,d".format(if (mine.isEmpty()) 0 else mine.sum() / mine.size),
                "%,d".format(if (theirs.isEmpty()) 0 else theirs.sum() / theirs.size),
                Modifier.weight(1f)
            )
            SummaryPlate("Days ahead", led.toString(), theyLed.toString(), Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(16.dp))
    VeriLeadTitle(
        lead = "This week",
        main = when {
            averaged -> "you have readings on ${mine.size} of 7 days, $partnerName on ${theirs.size}."
            led > theyLed -> "you led on $led of 7 days."
            theyLed > led -> "$partnerName led on $theyLed of 7 days."
            else -> "you two are level."
        },
        size = 18
    )
    }
}

@Composable
private fun SummaryPlate(title: String, mine: String, theirs: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            .padding(14.dp)
    ) {
        Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        Text(mine, fontSize = 18.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
        Text(theirs, fontSize = 18.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.secondary, maxLines = 1)
    }
}
