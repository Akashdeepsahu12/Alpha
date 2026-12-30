package com.couplefit.ui.veri

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import com.couplefit.ui.glass.layerBackdrop
import com.couplefit.ui.glass.rememberLayerBackdrop
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.theme.sharedAccent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

val VeriCardShape = RoundedCornerShape(30.dp)

// ---------------------------------------------------------------------------
// Motion helpers
// ---------------------------------------------------------------------------

/** Spring press feedback + a light haptic tick, shared by every Veri control. */
@Composable
fun Modifier.veriPress(
    onClickLabel: String,
    reduceMotion: Boolean = false,
    onClick: () -> Unit
): Modifier = veriPress(onClickLabel, reduceMotion, pressedScale = 0.95f, onClick = onClick)

/**
 * [veriPress] with its own [pressedScale]: full-width rows press to 0.98 so their edges barely move.
 * An overload rather than a default parameter, because some callers pass `onClick` positionally.
 */
@Composable
fun Modifier.veriPress(
    onClickLabel: String,
    reduceMotion: Boolean,
    pressedScale: Float,
    onClick: () -> Unit
): Modifier {
    val context = LocalContext.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "veriPress"
    )
    val glow by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "veriGlow"
    )
    LaunchedEffect(pressed) { if (pressed) CoupleFitHaptics.performSubtleTick(context) }
    return this
        .graphicsLayer {
            scaleX = scale; scaleY = scale
            // Glow shift: the pressed surface lifts in brightness, shape-agnostic, API 31+.
            renderEffect = if (Build.VERSION.SDK_INT >= 31) pressGlow((glow * 8f).roundToInt()) else null
        }
        .clickable(
            interactionSource = source,
            indication = null,
            role = Role.Button,
            onClickLabel = onClickLabel,
            onClick = { CoupleFitHaptics.performClick(context); onClick() }
        )
}

// Nine cached brightness steps so a press never allocates a RenderEffect per frame.
private val pressGlowSteps = arrayOfNulls<androidx.compose.ui.graphics.RenderEffect>(9)

@androidx.annotation.RequiresApi(31)
private fun pressGlow(level: Int): androidx.compose.ui.graphics.RenderEffect? {
    if (level <= 0) return null
    val i = level.coerceAtMost(8)
    return pressGlowSteps[i] ?: run {
        val g = i / 8f
        val m = 1f + 0.10f * g
        val o = 255f * 0.035f * g
        val matrix = android.graphics.ColorMatrix(floatArrayOf(m, 0f, 0f, 0f, o, 0f, m, 0f, 0f, o, 0f, 0f, m, 0f, o, 0f, 0f, 0f, 1f, 0f))
        android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(matrix))
            .asComposeRenderEffect().also { pressGlowSteps[i] = it }
    }
}

/**
 * Staggered defocus reveal: fade, rise and sharpen, timed exactly like the Veri bento entrance
 * (see [VeriMotion] for the measured spec). [index] is the element's place in reading order.
 */
@Composable
fun VeriRise(
    index: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val p = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(index * VeriMotion.REVEAL_STAGGER_MS)
            p.animateTo(1f, VeriMotion.reveal())
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            // Everything is read here, in the draw layer: the reveal never recomposes its content.
            val v = p.value
            alpha = (v * 1.6f).coerceIn(0f, 1f)
            translationY = (1f - v) * size.height * VeriMotion.REVEAL_RISE_FRACTION
            val s = VeriMotion.REVEAL_START_SCALE + (1f - VeriMotion.REVEAL_START_SCALE) * v
            scaleX = s; scaleY = s
            // Blur sized to the element and cleared by the time it is opaque; Decal edges fade out
            // instead of smearing. Ignored below API 31, where the element just fades and rises.
            renderEffect = VeriMotion.revealBlurEffect(VeriMotion.revealBlurPx(v, size.height, density))
        },
        content = content
    )
}

/** Animated number that counts up from zero whenever [replayKey] changes. */
@Composable
fun CountUpText(
    value: Double,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    decimals: Int = 0,
    grouping: Boolean = true,
    replayKey: Any = Unit,
    reduceMotion: Boolean = false
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(value, replayKey) {
        if (reduceMotion) { shown.snapTo(value.toFloat()); return@LaunchedEffect }
        shown.snapTo(0f)
        shown.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing))
    }
    val text = when {
        decimals > 0 -> "%.${decimals}f".format(shown.value)
        grouping -> "%,d".format(shown.value.roundToInt())
        else -> shown.value.roundToInt().toString()
    }
    Text(text = text, style = style, color = color, modifier = modifier)
}

// ---------------------------------------------------------------------------
// Aura card: a colour field with a soft dark core that breathes
// ---------------------------------------------------------------------------

/**
 * @param coreBounds fractional rect (left, top, right, bottom) of the dark core ellipse,
 *                   may extend past the card like the CSS insets in the Veri study.
 */
@Composable
fun AuraCard(
    fill: Brush,
    modifier: Modifier = Modifier,
    core: Color = VeriPalette.AuraCore,
    coreBounds: FloatArray = floatArrayOf(-0.06f, 0.04f, 1.06f, 0.96f),
    drift: Boolean = false,
    shape: Shape = VeriCardShape,
    reduceMotion: Boolean = false,
    glassBackdrop: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val t = rememberInfiniteTransition(label = "aura")
    val breathe by if (reduceMotion) remember { mutableFloatStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe"
    )
    val wander by if (reduceMotion || !drift) remember { mutableFloatStateOf(0f) } else t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(3500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift"
    )
    val paint: DrawScope.() -> Unit = {
        drawRect(fill)
        drawAuraCore(core, coreBounds, 1f + 0.12f * breathe, -0.02f * breathe, wander)
    }
    if (!glassBackdrop) {
        Column(modifier = modifier.clip(shape).drawBehind(paint).padding(18.dp), content = content)
        return
    }
    // Glass inside this card refracts the aura, so the aura is recorded on its own layer as a
    // sibling under the content: a glass child must never sample a layer that contains itself.
    val backdrop = rememberLayerBackdrop()
    Box(modifier.clip(shape), propagateMinConstraints = true) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop).drawBehind(paint))
        CompositionLocalProvider(LocalVeriBackdrop provides backdrop) {
            Column(Modifier.padding(18.dp), content = content)
        }
    }
}

private fun DrawScope.drawAuraCore(core: Color, b: FloatArray, scale: Float, lift: Float, wander: Float) {
    val l = b[0] * size.width; val tp = b[1] * size.height
    val r = b[2] * size.width; val bt = b[3] * size.height
    val rx = (r - l) / 2f; val ry = (bt - tp) / 2f
    val center = Offset(
        (l + r) / 2f - wander * 0.3f * size.width,
        (tp + bt) / 2f + (lift + wander * 0.12f) * size.height
    )
    val brush = Brush.radialGradient(
        0f to core, 0.42f to core, 1f to core.copy(alpha = 0f),
        center = center, radius = rx.coerceAtLeast(1f)
    )
    scale(scale * (1f + wander * 0.25f), scale * (ry / rx.coerceAtLeast(1f)) * (1f + wander * 0.25f), pivot = center) {
        drawCircle(brush, radius = rx, center = center)
    }
}

// ---------------------------------------------------------------------------
// Dot-matrix digits (5x7)
// ---------------------------------------------------------------------------

private val GLYPHS = arrayOf(
    "01110100011000110001100011000101110", "00100011000010000100001000010001110",
    "01110100010000100010001000100011111", "11110000010000101110000010000111110",
    "00010001100101010010111110001000010", "11111100001111000001000011000101110",
    "01110100001000011110100011000101110", "11111000010001000100010000100001000",
    "01110100011000101110100011000101110", "01110100011000101111000010000101110",
)

/** Bitmap of a single digit; exposed for tests. */
internal fun glyphBits(digit: Char): String = if (digit == '.') DOT_GLYPH else GLYPHS[digit - '0']

private const val DOT_GLYPH = "00000000000000000000000000000000100"

/**
 * Digits drawn as a 5x7 LED dot grid. On change every dot scatters to its new state with
 * its own small delay and an overshoot, so numbers re-form instead of snapping.
 */
@Composable
fun DotMatrixNumber(
    value: String,
    dotSize: Dp,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false
) {
    val digits = value.filter { it.isDigit() || it == '.' }.ifEmpty { "0" }
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf(digits) }
    val p = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(digits) {
        if (digits != to) { from = to; to = digits; p.snapTo(0f) }
        if (reduceMotion) p.snapTo(1f) else p.animateTo(1f, tween(700, easing = LinearEasing))
    }
    val gap = 0.45f
    val glyphW = 5f + 4f * gap
    val glyphH = 7f + 6f * gap
    val spacing = 1.8f
    val n = to.length
    Canvas(
        modifier = modifier
            .size(dotSize * (n * glyphW + (n - 1) * spacing), dotSize * glyphH)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val d = dotSize.toPx()
        for (g in 0 until n) {
            val toBits = glyphBits(to[g])
            val fromBits = from.getOrNull(g - (n - from.length))?.let(::glyphBits)
            val ox = g * (glyphW + spacing) * d
            for (k in 0 until 35) {
                val delayFrac = (((g * 35 + k) * 2654435761L) ushr 7 and 1023L) / 1023f * 0.4f
                val local = ((p.value - delayFrac) / 0.6f).coerceIn(0f, 1f)
                val a = if (fromBits?.get(k) == '1') 1f else 0f
                val b = if (toBits[k] == '1') 1f else 0f
                val v = lerp(a, b, local)
                val pop = lerp(a, b, easeOutBack(local))
                val cx = ox + (k % 5) * (1f + gap) * d + d / 2f
                val cy = (k / 5) * (1f + gap) * d + d / 2f
                drawCircle(
                    color = color.copy(alpha = color.alpha * (0.07f + 0.93f * v)),
                    radius = d / 2f * (0.4f + 0.6f * pop.coerceAtLeast(0f)),
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    return 1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
}

// ---------------------------------------------------------------------------
// Ruler slider with lime needle and a haptic tick per step
// ---------------------------------------------------------------------------

@Composable
fun VeriRuler(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    valueLabel: (Int) -> String = { it.toString() },
    tickColor: Color = Color.White,
    ticksPerStep: Int = 4,
    reduceMotion: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { 32.dp.toPx() }
    val max = (range.last - range.first).toFloat()
    var pos by remember { mutableFloatStateOf((value - range.first).toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val onChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(Unit) {
        snapshotFlow { pos.roundToInt() }.distinctUntilChanged().drop(1).collect { i ->
            CoupleFitHaptics.performSubtleTick(context)
            onChange(range.first + i)
        }
    }
    LaunchedEffect(value) {
        val target = (value - range.first).toFloat().coerceIn(0f, max)
        if (!dragging && settle?.isActive != true && pos.roundToInt() != target.roundToInt()) {
            pos = target
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .draggable(
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta -> pos = (pos - delta / stepPx).coerceIn(0f, max) },
                onDragStarted = { settle?.cancel(); dragging = true },
                onDragStopped = { velocity ->
                    dragging = false
                    val target = (pos - velocity / stepPx * 0.12f).roundToInt().coerceIn(0, max.toInt()).toFloat()
                    if (reduceMotion) {
                        pos = pos.roundToInt().toFloat()
                    } else {
                        settle = scope.launch {
                            animate(pos, target, -velocity / stepPx, spring(0.75f, 200f)) { v, _ ->
                                pos = v.coerceIn(0f, max)
                            }
                        }
                    }
                }
            )
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = valueLabel(range.first + pos.roundToInt())
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = (range.first + pos.roundToInt()).toFloat(),
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = (range.last - range.first - 1).coerceAtLeast(0)
                )
                setProgress { target ->
                    settle?.cancel()
                    pos = (target.roundToInt().coerceIn(range) - range.first).toFloat()
                    true
                }
            }
    ) {
        val cx = size.width / 2f
        val tick = stepPx / ticksPerStep
        val first = ((pos * ticksPerStep) - (cx / tick)).toInt() - 1
        val last = ((pos * ticksPerStep) + (cx / tick)).toInt() + 1
        for (i in first..last) {
            if (i < 0 || i > max * ticksPerStep) continue
            val x = cx + (i / ticksPerStep.toFloat() - pos) * stepPx
            val fade = (1f - abs(x - cx) / cx).coerceIn(0f, 1f)
            val major = i % ticksPerStep == 0
            val h = if (major) size.height * 0.62f else size.height * 0.3f
            drawLine(
                tickColor.copy(alpha = 0.7f * fade.pow(0.8f)),
                Offset(x, size.height / 2f - h / 2f), Offset(x, size.height / 2f + h / 2f),
                strokeWidth = 1.5.dp.toPx()
            )
        }
        drawLine(VeriPalette.Lime.copy(alpha = 0.25f), Offset(cx, 0f), Offset(cx, size.height), 8.dp.toPx(), StrokeCap.Round)
        drawLine(VeriPalette.Lime, Offset(cx, 0f), Offset(cx, size.height), 2.5.dp.toPx(), StrokeCap.Round)
    }
}

// ---------------------------------------------------------------------------
// Hold-to-sync dial
// ---------------------------------------------------------------------------

/**
 * Press and hold to sync: a lime ring fills over [holdMillis] with a haptic tick per segment,
 * the radar sweep speeds up, and release before the end rewinds. TalkBack double-tap runs the
 * whole fill.
 */
@Composable
fun SyncDial(
    onSynced: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 2200,
    reduceMotion: Boolean = false,
    onStateChange: (VeriSyncState) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var angle by remember { mutableFloatStateOf(0f) }
    val synced by rememberUpdatedState(onSynced)
    val stateChange by rememberUpdatedState(onStateChange)

    val discScale by animateFloatAsState(
        targetValue = when { done -> 1.06f; holding -> 0.92f; else -> 1f },
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 380f),
        label = "disc"
    )

    if (!reduceMotion) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (isActive) {
                androidx.compose.runtime.withFrameNanos { t ->
                    if (last != 0L) angle = (angle + (t - last) / 1e9f * if (holding) 330f else 72f) % 360f
                    last = t
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { (progress.value * 24).toInt() }.distinctUntilChanged().drop(1).collect {
            if (holding) CoupleFitHaptics.performSubtleTick(context)
        }
    }

    fun fill() = scope.launch {
        holding = true
        stateChange(VeriSyncState.Syncing)
        val remaining = ((1f - progress.value) * holdMillis).toInt()
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        holding = false
        done = true
        CoupleFitHaptics.performCelebration(context)
        stateChange(VeriSyncState.Done)
        synced()
    }

    Box(
        modifier = modifier
            .size(280.dp)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (done) return@detectTapGestures
                    val job = fill()
                    tryAwaitRelease()
                    if (!done) {
                        job.cancel()
                        holding = false
                        stateChange(VeriSyncState.Idle)
                        scope.launch { progress.animateTo(0f, tween(400)) }
                    }
                })
            }
            .semantics {
                role = Role.Button
                contentDescription = "Sync dial"
                stateDescription = if (done) "Synced" else "Hold to sync"
                onClick("Sync now") { if (!done) fill(); true }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawSensorDial(angle, progress.value, discScale, if (done) VeriPalette.Lime else Color.White)
        }
    }
}

/** Veri sensor face: ticks, lime [progress] ticks, radar sweep at [angle], disc with a [glow] halo. */
internal fun DrawScope.drawSensorDial(angle: Float, progress: Float, discScale: Float, glow: Color) {
    val r = size.minDimension / 2f
    val c = center
    // static outer ticks
    for (i in 0 until 72) rotate(i * 5f, c) {
        drawLine(Color.White.copy(alpha = 0.8f), Offset(c.x, c.y - r), Offset(c.x, c.y - r * 0.94f), 1.5.dp.toPx())
    }
    // lime progress ticks
    val lit = (progress * 72).toInt()
    for (i in 0 until lit) rotate(i * 5f, c) {
        drawLine(VeriPalette.Lime, Offset(c.x, c.y - r * 0.93f), Offset(c.x, c.y - r * 0.86f), 2.2.dp.toPx(), StrokeCap.Round)
    }
    // crosshair ring + guide lines
    drawCircle(Color.White.copy(alpha = 0.2f), r * 0.66f, c, style = Stroke(1.5.dp.toPx()))
    rotate(105f, c) {
        drawLine(
            Color.White.copy(alpha = 0.4f), c, Offset(c.x + r * 0.62f, c.y), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        )
    }
    rotate(200f, c) { drawLine(Color.White.copy(alpha = 0.2f), c, Offset(c.x + r * 0.62f, c.y), 1.dp.toPx()) }
    // radar sweep
    rotate(angle, c) {
        listOf(0f, 5f, 10f, 15f).forEachIndexed { i, a ->
            rotate(a, c) {
                drawLine(
                    if (i == 2) VeriPalette.Lime else Color.White,
                    Offset(c.x, c.y - r * 0.9f), Offset(c.x, c.y - r * 0.67f), 2.dp.toPx(), StrokeCap.Round
                )
            }
        }
    }
    // sensor disc
    val dr = r * 0.46f * discScale
    drawCircle(
        Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), Color.Transparent), center = c, radius = dr * 1.7f),
        dr * 1.7f, c
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White, Color(0xFFE3E6EC), Color(0xFFBFC4CF)),
            center = Offset(c.x - dr * 0.3f, c.y - dr * 0.4f), radius = dr * 1.4f
        ), dr, c
    )
    drawCircle(Color.Black.copy(alpha = 0.12f), dr * 0.86f, c, style = Stroke(1.dp.toPx()))
    drawCircle(Color(0xFF8F97A6), 7.dp.toPx(), c)
    drawCircle(Color.White, 3.dp.toPx(), c)
}

enum class VeriSyncState { Idle, Syncing, Done }

// ---------------------------------------------------------------------------
// Live converging wave (the Veri "sugar" graph)
// ---------------------------------------------------------------------------

@Composable
fun ConvergingWave(
    pulseKey: Any,
    modifier: Modifier = Modifier,
    accent: Color = androidx.compose.material3.MaterialTheme.colorScheme.sharedAccent,
    reduceMotion: Boolean = false
) {
    var time by remember { mutableFloatStateOf(0f) }
    val kick = remember { Animatable(0f) }
    // Draws in left to right once, after the number above it has settled (Veri "Sugar" reel).
    val drawIn = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (drawIn.value < 1f) {
            delay(VeriMotion.WAVE_AFTER_NUMBER_MS)
            drawIn.animateTo(1f, tween(VeriMotion.WAVE_DRAW_IN_MS, easing = VeriMotion.RevealEasing))
        }
    }
    LaunchedEffect(pulseKey) {
        if (reduceMotion) return@LaunchedEffect
        kick.snapTo(1f); kick.animateTo(0f, tween(1600))
    }
    if (!reduceMotion) LaunchedEffect(Unit) {
        while (isActive) androidx.compose.runtime.withFrameNanos { t -> time = t / 1e6f }
    }
    val line = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
    Canvas(modifier.fillMaxWidth().height(70.dp)) {
        clipRect(right = size.width * drawIn.value) {
            drawWave(time, kick.value, accent, line)
        }
    }
}

private fun DrawScope.drawWave(time: Float, kick: Float, accent: Color, line: Color) {
    run {
        val mx = size.width * 0.6f
        val mid = size.height / 2f
        for (i in 0 until 3) {
            val path = Path()
            var x = 0f
            while (x <= mx) {
                val env = sin(PI * x / mx).toFloat().coerceAtLeast(0f).pow(0.8f) * (1f - x / (size.width * 0.93f))
                val y = mid + (10f + kick * 14f).dp.toPx() * env *
                    sin(x / (13f + i * 3f).dp.toPx() + time / (480f + i * 140f) + i * 2f)
                if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                x += 3f
            }
            drawPath(path, if (i == 0) accent else line.copy(alpha = 0.4f), style = Stroke(1.dp.toPx()))
        }
        drawLine(
            Brush.horizontalGradient(listOf(line, Color.Transparent), startX = mx, endX = size.width),
            Offset(mx, mid), Offset(size.width, mid), 1.dp.toPx()
        )
        val tri = Path().apply {
            moveTo(mx - 6.dp.toPx(), mid - 12.dp.toPx()); lineTo(mx + 6.dp.toPx(), mid - 12.dp.toPx()); lineTo(mx, mid - 2.dp.toPx()); close()
        }
        drawPath(tri, accent)
    }
}

// ---------------------------------------------------------------------------
// Cobalt Shift — a native approximation of the GetGradients silk preset.
// ---------------------------------------------------------------------------

@Composable
fun VeriAmbientBackground(
    isDarkTheme: Boolean = androidx.compose.material3.MaterialTheme.colorScheme.background == VeriPalette.Canvas,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val silk = remember { CobaltSilk() }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(silk, reduceMotion) {
        if (!reduceMotion && !ready) {
            silk.prepare()
            ready = true
        }
    }
    val seconds = if (reduceMotion || !ready) null else rememberInfiniteTransition(label = "Cobalt Shift")
        .animateFloat(0f, 8f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "flow")
    val grain = remember { grainBrush() }
    Canvas(modifier.graphicsLayer()) {
        val time = seconds?.value ?: 0f
        drawIntoCanvas { silk.draw(it.nativeCanvas, size.width, size.height, time, isDarkTheme) }
        // The grain tile repeats every 128 pixels, so its translation also loops exactly.
        val dx = time * 16f
        translate(dx, -dx) {
            drawRect(grain, topLeft = Offset(-dx, dx), size = size, alpha = 0.035f)
        }
    }
}

/** Each vertex carries the local silk colour. Android interpolates across the triangles. */
private class CobaltSilk {
    private val columns = 16
    private val rows = 40
    private val colors = IntArray((columns + 1) * (rows + 1))
    private val vertices = FloatArray(colors.size * 2)
    private var width = 0f
    private var height = 0f
    private val white = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
    private val dark = palette(VeriPalette.Canvas, VeriPalette.CobaltMid, VeriPalette.CobaltBright)
    private val light = palette(VeriPalette.LightCanvas, VeriPalette.LightMid, VeriPalette.LightBlue)

    // cobaltLight peaks at 0.84. Map that crest to the brightest approved background.
    private fun palette(base: Color, mid: Color, crest: Color) = IntArray(256) { i ->
        val level = (i / (255f * 0.84f)).coerceAtMost(1f)
        if (level < 0.5f) lerp(base, mid, level * 2f).toArgb()
        else lerp(mid, crest, level * 2f - 1f).toArgb()
    }

    // Only light coefficients are cached. Interpolate at the display's actual frame time.
    private fun lighting(time: Float) = FloatArray(colors.size) { i ->
        val x = (i % (columns + 1)).toFloat() / columns
        val y = (i / (columns + 1)).toFloat() / rows
        cobaltLight(x, y, time) * 255f
    }

    private val opening = lighting(0f)
    private var keys = arrayOf(opening)

    suspend fun prepare() {
        keys = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            Array(96) { if (it == 0) opening else lighting(it / 12f) }
        }
    }

    fun draw(canvas: android.graphics.Canvas, width: Float, height: Float, time: Float, isDarkTheme: Boolean) {
        val palette = if (isDarkTheme) dark else light
        if (width != this.width || height != this.height) {
            this.width = width
            this.height = height
            for (i in colors.indices) {
                vertices[2 * i] = width * (i % (columns + 1)) / columns
                vertices[2 * i + 1] = height * (i / (columns + 1)) / rows
            }
        }
        val position = time * 12f
        val key = position.toInt()
        val from = keys[key % keys.size]
        val to = keys[(key + 1) % keys.size]
        val fraction = position - key
        for (i in colors.indices) {
            colors[i] = palette[lerp(from[i], to[i], fraction).roundToInt()]
        }
        canvas.drawBitmapMesh(white, columns, rows, vertices, 0, colors, 0, null)
    }
}

private fun grainBrush(): Brush {
    val n = 128
    val rnd = java.util.Random(28)
    val px = IntArray(n * n) { val v = rnd.nextInt(256); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
    val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
    return ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
}
