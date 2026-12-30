package com.couplefit.ui.veri

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.staticCompositionLocalOf
import com.couplefit.ui.glass.BackdropEffectScope
import com.couplefit.ui.glass.LayerBackdrop
import com.couplefit.ui.glass.LocalLiquidGlassEnabled
import com.couplefit.ui.glass.drawBackdrop
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What sits behind glass inside an [AuraCard] with `glassBackdrop = true`. Glass reached by it
 * refracts the real pixels behind it; glass elsewhere (over the flat charcoal plate, where there
 * is nothing to bend) falls back to the painted material.
 */
val LocalVeriBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * Liquid-glass material clipped to [shape]. Content draws inside the glass, under the sheen.
 *
 * Live (API 31+, a [LocalVeriBackdrop], glass not switched off in Settings): the backdrop is
 * saturated, blurred and, on API 33+, bent near the edges by the AGSL lens with chromatic
 * dispersion. The painted tint, sheen, edge ring and specular rim go on top in both modes.
 */
@Composable
fun Modifier.veriGlass(
    shape: Shape,
    tint: Color = Color.White.copy(alpha = 0.07f),
    rim: Float = 1f
): Modifier {
    val backdrop = LocalVeriBackdrop.current
    val live = backdrop != null && LocalLiquidGlassEnabled.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return clip(shape)
        .then(if (live) Modifier.drawBackdrop(backdrop!!, { shape }, effects = { liquidLens(shape) }) else Modifier)
        .paintedGlass(shape, tint, rim)
}

private fun BackdropEffectScope.liquidLens(shape: Shape) {
    colorControls(saturation = 1.6f)
    val minDim = minOf(size.width, size.height)
    // Frost scales with the element (24dp pill ~3.4dp, 64dp pill 8dp), like the reveal blur, so small glass stays legible.
    blur((minDim * 0.14f).coerceIn(3.dp.toPx(), 8.dp.toPx()))
    val edge = (minDim * 0.3f).coerceAtMost(16.dp.toPx())
    val radius = (shape as? CornerBasedShape)?.topStart?.toPx(size, this) ?: (minDim / 2f)
    lens(refractionHeight = edge, refractionAmount = edge * 1.4f, depthEffect = true, chromaticAberration = true, cornerRadius = radius)
}

private fun Modifier.paintedGlass(shape: Shape, tint: Color, rim: Float): Modifier = this
    .drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val sheen = Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.16f), 0.42f to Color.White.copy(alpha = 0.02f),
            0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.14f)
        )
        val glint = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(size.width * 0.28f, 0f), radius = size.width.coerceAtLeast(1f) * 0.6f
        )
        val rimBrush = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.62f * rim), 0.45f to Color.White.copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = 0.34f * rim),
            start = Offset.Zero, end = Offset(size.width, size.height)
        )
        val edge = Stroke(12.dp.toPx())
        val hairline = Stroke(1.4.dp.toPx())
        onDrawWithContent {
            drawPath(path, tint)
            drawContent()
            drawPath(path, sheen)
            drawPath(path, glint)
            drawPath(path, Color.White.copy(alpha = 0.07f * rim), style = edge) // half falls outside the clip: a soft inner band
            drawPath(path, rimBrush, style = hairline)
        }
    }

/** Bubble chip surface (Aera context chips): glass when idle, primary fill when picked. */
@Composable
fun Modifier.glassBubble(selected: Boolean, shape: Shape): Modifier =
    if (selected) clip(shape).background(MaterialTheme.colorScheme.primary, shape)
    else veriGlass(shape, tint = Color.White.copy(alpha = 0.06f))

// ---------------------------------------------------------------------------
// Halftone particle cluster (the dotted orb inside Aera's tiles)
// ---------------------------------------------------------------------------

/**
 * Concentric rings of halftone dots that shrink toward the edge and counter-rotate slowly,
 * with a few sparkles that twinkle and orbit near the centre. Decorative: hidden from TalkBack.
 */
@Composable
fun ParticleCluster(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    rings: Int = 6,
    reduceMotion: Boolean = false
) {
    val t = rememberInfiniteTransition(label = "particles")
    val phase by if (reduceMotion) remember { mutableFloatStateOf(0.15f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "spin"
    )
    // Own layer: the 14 s loop must not redraw (and re-refract) the glass this sits in every frame.
    Canvas(modifier.clearAndSetSemantics { }.graphicsLayer()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val step = size.minDimension / 2f / (rings + 0.5f)
        val tau = 2f * PI.toFloat()
        for (r in 1..rings) {
            val n = 6 * r
            val spin = phase * tau * (if (r % 2 == 0) -1f else 1f) / r
            val k = r / rings.toFloat()
            val dot = step * 0.30f * (1.15f - 0.8f * k)
            val alpha = 0.85f * (1f - k * 0.78f)
            for (i in 0 until n) {
                val a = spin + i * tau / n
                drawCircle(color.copy(alpha = alpha), dot, Offset(c.x + cos(a) * step * r, c.y + sin(a) * step * r))
            }
        }
        SPARKLES.forEach { (seed, orbit, scale) ->
            val tw = 0.5f + 0.5f * sin((phase * 6f + seed) * tau)
            val a = (seed + phase * 0.5f) * tau
            val p = Offset(c.x + cos(a) * step * orbit, c.y + sin(a) * step * orbit)
            drawCircle(Color.White.copy(alpha = 0.25f * tw), step * scale * 0.9f, p)
            drawCircle(Color.White.copy(alpha = 0.55f + 0.45f * tw), step * scale * 0.42f, p)
        }
    }
}

// (phase seed, orbit radius in ring steps, size in ring steps)
private val SPARKLES = listOf(
    Triple(0.10f, 0.9f, 1.9f), Triple(0.35f, 1.8f, 1.3f), Triple(0.62f, 1.3f, 1.6f),
    Triple(0.81f, 2.4f, 1.1f), Triple(0.47f, 0.4f, 2.3f)
)

// ---------------------------------------------------------------------------
// Slide-to-confirm glass pill (Aera "Save Result", Hydroflask "Start Cycle")
// ---------------------------------------------------------------------------

/**
 * Glass stadium with a cream thumb. Drag past 80% to confirm; the thumb springs home after.
 * Tapping the thumb plays the slide, and TalkBack gets a plain button action, so dragging
 * is never the only way to trigger it (WCAG 2.5.7). One confirm per slide, however it is triggered.
 */
@Composable
fun GlassSlidePill(
    label: String,
    onConfirm: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val confirm by rememberUpdatedState(onConfirm)
    val still by rememberUpdatedState(reduceMotion)
    val x = remember { Animatable(0f) }
    var maxX by remember { mutableFloatStateOf(1f) }
    // True from a confirm until the thumb is home: blocks a second nudge and any drag a late spring would yank.
    val firing = remember { booleanArrayOf(false) }
    val thumb = 52.dp
    val inset = 6.dp
    fun progress() = (x.value / maxX).coerceIn(0f, 1f)

    fun settle(fire: Boolean) {
        if (firing[0]) return
        firing[0] = fire
        scope.launch {
            try {
                if (fire) {
                    x.animateTo(maxX, if (still) snap() else spring(dampingRatio = 0.8f, stiffness = 500f))
                    CoupleFitHaptics.performClick(context)
                    confirm()
                    if (!still) delay(650)
                }
                x.animateTo(0f, if (still) snap() else spring(dampingRatio = 0.62f, stiffness = 260f))
            } finally {
                if (fire) firing[0] = false
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(thumb + inset * 2)
            .onSizeChanged { maxX = (it.width - with(density) { (thumb + inset * 2).toPx() }).coerceAtLeast(1f) }
            .veriGlass(CircleShape, tint = Color.White.copy(alpha = 0.10f))
            .drawBehind {
                // The glass fills behind the thumb as it travels; read here so a drag only redraws.
                val d = thumb.toPx()
                val w = d + x.value
                val left = if (rtl) size.width - inset.toPx() - w else inset.toPx()
                drawRoundRect(
                    Color.White.copy(alpha = 0.08f + 0.14f * progress()),
                    Offset(left, inset.toPx()), Size(w, d), CornerRadius(d / 2f)
                )
            }
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(label) { settle(true); true }
            }
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = thumb + inset * 2 + 16.dp, end = 64.dp)
                .graphicsLayer { alpha = (1f - progress() * 1.6f).coerceIn(0f, 1f) }
        )
        ChevronDots(
            reduceMotion,
            Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).graphicsLayer { alpha = 1f - progress() }
        )
        Box(
            Modifier
                .offset { IntOffset(x.value.roundToInt(), 0) } // offset {} mirrors itself in RTL
                .padding(inset)
                .size(thumb)
                .graphicsLayer { scaleX = 1f + 0.06f * progress(); scaleY = scaleX }
                .background(VeriPalette.Paper, CircleShape)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { settle(x.value > maxX * 0.8f) },
                        onDragCancel = { settle(false) }
                    ) { change, dx ->
                        change.consume()
                        if (!firing[0]) {
                            val step = if (rtl) -dx else dx
                            // Undispatched so drag-end reads the position this delta produced.
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                x.snapTo((x.value + step).coerceIn(0f, maxX))
                            }
                        }
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onTap = { settle(true) }) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = VeriPalette.Ink, modifier = Modifier.size(22.dp))
        }
    }
}

/** Three dots brightening in a left-to-right wave: "slide this way". Drawn, so the wave never recomposes. */
@Composable
private fun ChevronDots(reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "chev")
    val p by if (reduceMotion) remember { mutableFloatStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "wave"
    )
    Canvas(modifier.size(width = 29.dp, height = 5.dp)) {
        repeat(3) { k ->
            val local = ((p - k * 0.18f) % 1f + 1f) % 1f
            val lit = if (reduceMotion) 0.6f else 0.3f + 0.7f * sin(local * PI.toFloat())
            drawCircle(Color.White.copy(alpha = lit), 2.5.dp.toPx(), Offset((2.5f + 12f * k).dp.toPx(), size.height / 2f))
        }
    }
}

// ---------------------------------------------------------------------------
// Comparison card (Aera "AI Glucose Scan": previous vs today on one range)
// ---------------------------------------------------------------------------

/** Signed percent change, or null with no baseline. */
internal fun percentChange(previous: Long, today: Long): Int? =
    if (previous <= 0L) null else (((today - previous) * 100.0) / previous).roundToInt()

/** 8240 → "8,240"; 12400 → "12.4k", so both numbers leave room for the track. */
internal fun compactCount(v: Long): String =
    if (v < 10_000) "%,d".format(v) else "%.1fk".format(v / 1000.0)

/**
 * Glass card comparing [previous] with [today] on one scale. A glass pill carrying the change
 * glides from the previous position to today's; the slide pill at the bottom runs [onAction].
 */
@Composable
fun GlassCompareCard(
    title: String,
    subtitle: String,
    previous: Long,
    today: Long,
    unit: String,
    actionLabel: String,
    onAction: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    previousLabel: String = "Yesterday",
    todayLabel: String = "Today"
) {
    val delta = percentChange(previous, today)
    val verdict = when {
        delta == null -> if (today > 0) "First day" else "Not started"
        delta > 0 -> "Ahead"
        delta < 0 -> "Behind"
        else -> "Even"
    }
    val shape = RoundedCornerShape(36.dp)
    AuraCard(
        // Deeper magenta-to-plum than the palette ends, so white labels keep >= 4.5:1.
        fill = Brush.linearGradient(listOf(Color(0xFFB8226F), Color(0xFF7A2E86))),
        core = Color(0xFF2A1240),
        coreBounds = floatArrayOf(-0.1f, 0.15f, 1.1f, 1.25f),
        drift = true,
        shape = shape,
        reduceMotion = reduceMotion,
        glassBackdrop = true,
        modifier = modifier.fillMaxWidth().veriGlass(shape, tint = Color.Transparent)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = "$title. $previousLabel $previous $unit, $todayLabel $today $unit. " +
                    (delta?.let { "${if (it >= 0) "Up" else "Down"} ${abs(it)} percent." } ?: verdict)
            }
        ) {
            Box(Modifier.size(46.dp).veriGlass(CircleShape, tint = Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                ParticleCluster(Modifier.size(30.dp), rings = 3, reduceMotion = reduceMotion)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), color = Color.White)
                Text("·  $subtitle", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clearAndSetSemantics { }) {
            CompareValue(previous, previousLabel, Alignment.Start)
            CompareTrack(previous, today, delta, verdict, reduceMotion, Modifier.weight(1f).padding(horizontal = 10.dp))
            CompareValue(today, todayLabel, Alignment.End)
        }
        Spacer(Modifier.height(18.dp))
        GlassSlidePill(actionLabel, onAction, reduceMotion)
    }
}

@Composable
private fun CompareValue(value: Long, label: String, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Text(
            compactCount(value),
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, fontWeight = FontWeight.Light),
            color = Color.White
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
    }
}

@Composable
private fun CompareTrack(previous: Long, today: Long, delta: Int?, verdict: String, reduceMotion: Boolean, modifier: Modifier) {
    val top = (maxOf(previous, today) * 1.25f).coerceAtLeast(1f)
    val from = previous / top
    val to = today / top
    val pos = remember { Animatable(if (reduceMotion) to else from) }
    val intro = remember { booleanArrayOf(true) }
    LaunchedEffect(from, to) {
        if (reduceMotion) { pos.snapTo(to); return@LaunchedEffect }
        // Glide from yesterday once; live step ticks after that just ease to the new value.
        if (intro[0]) { intro[0] = false; pos.snapTo(from); delay(450) }
        pos.animateTo(to, spring(dampingRatio = 0.62f, stiffness = 70f))
    }
    val pill = delta?.let { (if (it > 0) "+" else "") + "$it%" } ?: "New"
    BoxWithConstraints(modifier.height(64.dp)) {
        val pillW = 52.dp
        val left = (maxWidth * pos.value - pillW / 2).coerceIn(0.dp, (maxWidth - pillW).coerceAtLeast(0.dp))
        Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            val y = size.height / 2f
            val tick = 5.dp.toPx()
            // The track stops at the pill's edges, so the glass label never reads struck through.
            clipRect(left = left.toPx(), right = (left + pillW).toPx(), clipOp = ClipOp.Difference) {
                drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.6f), Offset(0f, y - tick), Offset(0f, y + tick), 1.5.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width, y - tick), Offset(size.width, y + tick), 1.5.dp.toPx())
                val a = size.width * minOf(from, pos.value)
                val b = size.width * maxOf(from, pos.value)
                drawLine(Color.White, Offset(a, y), Offset(b, y), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = 0.7f), 3.dp.toPx(), Offset(size.width * from, y))
            }
        }
        Box(
            Modifier
                .offset(x = left, y = 8.dp)
                .size(pillW, 24.dp)
                .veriGlass(CircleShape, tint = Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) { Text(pill, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1) }
        Text(
            verdict, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}
