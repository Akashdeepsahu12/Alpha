package com.couplefit.ui.veri

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.theme.sharedAccent
import kotlinx.coroutines.delay

private val ValueStyle @Composable get() = MaterialTheme.typography.headlineLarge.copy(
    fontSize = 34.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp, color = Color.White
)
private val LabelStyle @Composable get() = MaterialTheme.typography.labelLarge.copy(
    fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Color.White.copy(alpha = 0.92f)
)
private val UnitStyle @Composable get() = MaterialTheme.typography.labelLarge.copy(
    fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Color.White
)

private val PulseTileShape = RoundedCornerShape(40.dp)

/**
 * Veri "health grid" bento for the couple: one wide combined card plus four colour fields.
 * Tapping a card replays its count-up with a haptic tick.
 */
@Composable
fun CouplePulseGrid(
    userSteps: Long,
    userProgress: Float,
    partnerName: String,
    partnerSteps: Long,
    partnerProgress: Float,
    heartRate: Int,
    activeMinutes: Long,
    syncLabel: String,
    isSyncing: Boolean,
    onOpenSync: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onOpen: ((PulseCard) -> Unit)? = null,
    /** Non-null while the partner has no data for today: their tile shows "—" and this, e.g. "Last synced Nov 20". */
    partnerSyncNote: String? = null
) {
    val replay = remember { mutableStateListOf(0, 0, 0, 0, 0) }
    fun bump(i: Int) { if (onOpen != null) onOpen(PulseCard.entries[i]) else replay[i]++ }
    val pName = partnerName.ifBlank { "Partner" }
    val together = userSteps + partnerSteps
    val togetherProgress = ((userProgress + partnerProgress) / 2f).coerceIn(0f, 1f)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VeriRise(0, reduceMotion) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Couple pulse",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontSize = 22.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                LivePill(syncLabel, isSyncing, reduceMotion, onOpenSync)
            }
        }

        VeriRise(1, reduceMotion) {
            AuraCard(
                fill = Brush.linearGradient(listOf(VeriPalette.Coral, VeriPalette.Rose)),
                coreBounds = floatArrayOf(0.25f, 0.2f, 1.3f, 1.6f),
                shape = PulseTileShape,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 124.dp)
                    .veriPress("Open together steps", reduceMotion) { bump(0) }
                    .veriGlass(PulseTileShape, tint = Color.Transparent)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Together today", style = LabelStyle)
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            CountUpText(together.toDouble(), ValueStyle, Color.White, replayKey = replay[0], reduceMotion = reduceMotion)
                            Text(" steps", style = UnitStyle, modifier = Modifier.padding(bottom = 6.dp))
                        }
                    }
                    // No dial: the share of the joint goal is set as dot-matrix digits, Veri-style.
                    Column(horizontalAlignment = Alignment.End) {
                        DotMatrixNumber(
                            value = (togetherProgress * 100).toInt().coerceIn(0, 100).toString(),
                            dotSize = 4.dp,
                            color = Color.White,
                            contentDescription = "${(togetherProgress * 100).toInt()} percent of today's joint goal",
                            reduceMotion = reduceMotion
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("% of goal", style = UnitStyle)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VeriRise(2, reduceMotion, Modifier.weight(1f)) {
                MetricAura(
                    label = "You", fill = Brush.linearGradient(listOf(VeriPalette.JadeStart, VeriPalette.JadeEnd)),
                    value = userSteps.toDouble(), unit = "steps", replayKey = replay[1],
                    reduceMotion = reduceMotion, onTap = { bump(1) }
                ) { MarkerBar(userProgress, replay[1], reduceMotion) }
            }
            VeriRise(3, reduceMotion, Modifier.weight(1f)) {
                MetricAura(
                    label = pName, fill = Brush.linearGradient(listOf(VeriPalette.BerryStart, VeriPalette.Lavender)),
                    coreBounds = floatArrayOf(0.08f, 0f, 0.92f, 1f),
                    value = partnerSteps.toDouble(), unit = "steps", replayKey = replay[2],
                    valueOverride = if (partnerSyncNote != null) "—" else null,
                    // One sentence for TalkBack; the visible note below is hidden from it so it isn't read twice.
                    spokenValue = partnerSyncNote?.let { "no steps yet today, ${it.replaceFirstChar(Char::lowercaseChar)}" },
                    reduceMotion = reduceMotion, onTap = { bump(2) }
                ) {
                    if (partnerSyncNote != null) {
                        Text(
                            partnerSyncNote,
                            style = UnitStyle,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clearAndSetSemantics {}
                        )
                    } else {
                        BlinkDots(reduceMotion)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VeriRise(4, reduceMotion, Modifier.weight(1f)) {
                // 0 bpm is no reading, not a measurement: show "—" like the live monitor's "No heart-rate samples".
                val noHeartRate = heartRate <= 0
                MetricAura(
                    label = "Heart rate", fill = Brush.linearGradient(listOf(VeriPalette.Ocean, VeriPalette.Ocean)),
                    value = heartRate.toDouble(), unit = "bpm", replayKey = replay[3],
                    trailing = if (noHeartRate) null else if (heartRate in 50..100) "Good" else "Check",
                    valueOverride = if (noHeartRate) "—" else null,
                    spokenValue = if (noHeartRate) "no reading yet today" else null,
                    reduceMotion = reduceMotion, onTap = { bump(3) }
                ) { MiniRuler(((heartRate - 40f) / 140f).coerceIn(0f, 1f), replay[3], reduceMotion) }
            }
            VeriRise(5, reduceMotion, Modifier.weight(1f)) {
                MetricAura(
                    label = "Active", fill = Brush.linearGradient(listOf(VeriPalette.Spike, VeriPalette.Spike)),
                    coreBounds = floatArrayOf(0.45f, 0.1f, 1.2f, 0.9f), drift = true,
                    value = activeMinutes.toDouble(), unit = "min", replayKey = replay[4],
                    reduceMotion = reduceMotion, onTap = { bump(4) }
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.weight(1f))
                        ParticleCluster(Modifier.requiredSize(64.dp), reduceMotion = reduceMotion)
                    }
                }
            }
        }
    }
}

enum class PulseCard { Together, You, Partner, Heart, Active }

@Composable
private fun MetricAura(
    label: String,
    fill: Brush,
    value: Double,
    unit: String,
    replayKey: Int,
    reduceMotion: Boolean,
    onTap: () -> Unit,
    core: Color = VeriPalette.AuraCore,
    coreBounds: FloatArray = floatArrayOf(-0.06f, 0.04f, 1.06f, 0.96f),
    drift: Boolean = false,
    trailing: String? = null,
    /** Replaces the count-up number when there is nothing to count, e.g. "—". */
    valueOverride: String? = null,
    /** What TalkBack reads instead of "<value> <unit>" when [valueOverride] is shown. */
    spokenValue: String? = null,
    middle: @Composable () -> Unit
) {
    AuraCard(
        fill = fill, core = core, coreBounds = coreBounds, drift = drift, shape = PulseTileShape, reduceMotion = reduceMotion,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 146.dp)
            .veriPress("Open $label", reduceMotion, onTap)
            .veriGlass(PulseTileShape, tint = Color.Transparent)
    ) {
        Text(label, style = LabelStyle, maxLines = 1)
        Spacer(Modifier.height(14.dp))
        // At least 20dp, so a text note can grow at large font scales instead of being clipped.
        Box(Modifier.fillMaxWidth().heightIn(min = 20.dp), contentAlignment = Alignment.CenterStart) { middle() }
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            // TalkBack reads one settled sentence instead of the animating digits
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = if (valueOverride != null) "$label, ${spokenValue ?: "no reading"}" else "$label ${value.toLong()} $unit"
            }
        ) {
            if (valueOverride != null) {
                Text(valueOverride, style = ValueStyle.copy(fontSize = 30.sp), color = Color.White)
            } else {
                CountUpText(value, ValueStyle.copy(fontSize = 30.sp), Color.White, replayKey = replayKey, reduceMotion = reduceMotion)
            }
            Text(" $unit", style = UnitStyle, modifier = Modifier.padding(bottom = 5.dp).weight(1f))
            if (trailing != null) Text(trailing, style = UnitStyle, modifier = Modifier.padding(bottom = 5.dp))
        }
    }
}

@Composable
private fun LivePill(label: String, isSyncing: Boolean, reduceMotion: Boolean, onClick: () -> Unit) {
    val signal = MaterialTheme.colorScheme.sharedAccent
    val t = rememberInfiniteTransition(label = "live")
    val ping by if (reduceMotion) remember { mutableStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (isSyncing) 700 else 1800)), label = "ping"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .veriPress("Open sync", reduceMotion, onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Box(
            Modifier
                .size(8.dp)
                .drawBehind {
                    drawCircle(signal.copy(alpha = 0.5f * (1f - ping)), radius = size.minDimension / 2f * (1f + 2.2f * ping))
                    drawCircle(signal)
                }
        )
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), maxLines = 1)
    }
}

/** Gradient bar with a lime triangle that slides to [progress] (Veri "time in range"). */
@Composable
internal fun MarkerBar(progress: Float, replayKey: Int, reduceMotion: Boolean) {
    var shown by remember { mutableStateOf(if (reduceMotion) progress else 0f) }
    androidx.compose.runtime.LaunchedEffect(progress, replayKey) {
        if (reduceMotion) { shown = progress; return@LaunchedEffect }
        shown = 0f; delay(400); shown = progress.coerceIn(0f, 1f)
    }
    val x by animateFloatAsState(shown, spring(dampingRatio = 0.6f, stiffness = 60f), label = "marker")
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val y = size.height * 0.7f
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, VeriPalette.JadeEnd, VeriPalette.Jade)),
            Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round
        )
        val px = size.width * x
        val tri = Path().apply {
            moveTo(px - 6.dp.toPx(), y - 1.dp.toPx()); lineTo(px + 6.dp.toPx(), y - 1.dp.toPx()); lineTo(px, y - 11.dp.toPx()); close()
        }
        drawPath(tri, VeriPalette.Lime)
    }
}

/** Nine white dots blinking in a travelling wave (Veri "variability"). */
@Composable
private fun BlinkDots(reduceMotion: Boolean) {
    val t = rememberInfiniteTransition(label = "dots")
    val phase by if (reduceMotion) remember { mutableStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800, easing = androidx.compose.animation.core.LinearEasing)), label = "phase"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(9) { k ->
            val local = ((phase - k * 0.072f) % 1f + 1f) % 1f
            val dip = 1f - 0.75f * kotlin.math.sin(local * Math.PI.toFloat()).let { it * it }
            Box(
                Modifier
                    .offset(x = if (k % 3 == 2) (-3).dp else 0.dp)
                    .size(4.dp)
                    .graphicsLayer { alpha = dip; scaleX = 0.6f + 0.4f * dip; scaleY = scaleX }
                    .background(Color.White, CircleShape)
            )
        }
    }
}

/** Short tick ruler with a lime needle sliding to [fraction] (Veri "vitamin D"). */
@Composable
internal fun MiniRuler(fraction: Float, replayKey: Int, reduceMotion: Boolean) {
    var shown by remember { mutableStateOf(if (reduceMotion) fraction else 0f) }
    androidx.compose.runtime.LaunchedEffect(fraction, replayKey) {
        if (reduceMotion) { shown = fraction; return@LaunchedEffect }
        shown = 0f; delay(500); shown = fraction
    }
    val x by animateFloatAsState(shown, spring(dampingRatio = 0.6f, stiffness = 60f), label = "needle")
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.width(maxWidth * 0.8f).height(18.dp)) {
            var px = 0f
            while (px <= size.width) {
                drawLine(Color.White.copy(alpha = 0.45f), Offset(px, 3.dp.toPx()), Offset(px, size.height), 1.5.dp.toPx())
                px += 7.dp.toPx()
            }
            val nx = size.width * x
            drawLine(VeriPalette.Lime, Offset(nx, 0f), Offset(nx, size.height + 2.dp.toPx()), 2.dp.toPx())
            val tri = Path().apply {
                moveTo(nx - 5.dp.toPx(), -8.dp.toPx()); lineTo(nx + 5.dp.toPx(), -8.dp.toPx()); lineTo(nx, 0f); close()
            }
            drawPath(tri, VeriPalette.Lime)
        }
    }
}

// ---------------------------------------------------------------------------
// Sync sheet: the Veri "sensor sync" screen bound to a real forced sync
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeriSyncSheet(
    partnerName: String,
    reduceMotion: Boolean,
    onSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var state by remember { mutableStateOf(VeriSyncState.Idle) }
    var closeKey by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(closeKey) {
        if (closeKey > 0) { delay(1100); sheetState.hide(); onDismiss() }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = VeriPalette.Jade,
        contentColor = Color.White,
        dragHandle = null,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    ) {
        AuraCard(
            fill = Brush.linearGradient(listOf(VeriPalette.Jade, VeriPalette.Jade)),
            coreBounds = floatArrayOf(-0.14f, 0.03f, 1.14f, 0.97f),
            shape = androidx.compose.ui.graphics.RectangleShape,
            reduceMotion = reduceMotion,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Hold to sync with\n${partnerName.ifBlank { "your partner" }}",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontSize = 20.sp),
                    color = Color.White, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(32.dp))
                SyncDial(
                    onSynced = { onSync(); closeKey++ },
                    reduceMotion = reduceMotion,
                    onStateChange = { state = it }
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    when (state) {
                        VeriSyncState.Idle -> "Press and hold the disc"
                        VeriSyncState.Syncing -> "Syncing couple pulse…"
                        VeriSyncState.Done -> "You're in sync"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.height(28.dp))
                PhoneOutline(reduceMotion)
            }
        }
    }
}

@Composable
internal fun PhoneOutline(reduceMotion: Boolean) {
    val t = rememberInfiniteTransition(label = "cam")
    val ping by if (reduceMotion) remember { mutableStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Restart), label = "ping"
    )
    Canvas(Modifier.width(200.dp).height(70.dp)) {
        val stroke = Stroke(1.5.dp.toPx())
        val w = size.width; val r = 34.dp.toPx()
        val body = Path().apply {
            moveTo(0f, size.height + r); lineTo(0f, r)
            quadraticBezierTo(0f, 0f, r, 0f); lineTo(w - r, 0f)
            quadraticBezierTo(w, 0f, w, r); lineTo(w, size.height + r)
        }
        drawPath(body, Color.White.copy(alpha = 0.55f), style = stroke)
        val sw = w * 0.38f
        drawRoundRect(
            Color.White.copy(alpha = 0.55f), Offset((w - sw) / 2f, 10.dp.toPx()),
            androidx.compose.ui.geometry.Size(sw, 14.dp.toPx()),
            androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()), style = stroke
        )
        val cam = Offset(w * 0.62f + 5.dp.toPx(), 17.dp.toPx())
        drawCircle(Color.White.copy(alpha = 0.4f * (1f - ping)), 5.dp.toPx() + 22.dp.toPx() * ping, cam)
        drawCircle(Color.White, 5.dp.toPx(), cam)
    }
}
