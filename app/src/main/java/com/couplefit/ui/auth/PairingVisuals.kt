package com.couplefit.ui.auth

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.data.model.PairingFeedback
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.PhoneOutline
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.drawSensorDial
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

enum class NfcDialState { Searching, Connecting, Done, Failed }

private val FailRed = Color(0xFFC62828)
private val PanelShape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp, bottomStart = 30.dp, bottomEnd = 30.dp)

/** Horizontal shake offset: 3 cycles of ±10dp while [p] runs 0 → 1, at rest on both ends. */
private fun Density.shakeX(p: Float) = sin(p * 6f * PI.toFloat()) * 10.dp.toPx()

/** The Veri sensor dial bound to an NFC pairing attempt. Decorative: the panel's status line speaks. */
@Composable
fun NfcDial(state: NfcDialState, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    val disc = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    var angle by remember { mutableFloatStateOf(0f) }
    val connecting by rememberUpdatedState(state == NfcDialState.Connecting)
    val glow by animateColorAsState(
        when (state) {
            NfcDialState.Done -> VeriPalette.Lime
            NfcDialState.Failed -> FailRed
            else -> Color.White
        },
        tween(300), label = "nfcGlow"
    )

    if (!reduceMotion) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (isActive) {
                withFrameNanos { t ->
                    // 5 s per turn while searching, 2 s while connecting.
                    if (last != 0L) angle = (angle + (t - last) / 1e9f * if (connecting) 180f else 72f) % 360f
                    last = t
                }
            }
        }
    }
    LaunchedEffect(state) {
        val settle = spring<Float>(dampingRatio = 0.45f, stiffness = 380f)
        when (state) {
            NfcDialState.Searching -> {
                launch { progress.animateTo(0f, tween(300)) }
                disc.animateTo(1f, settle)
            }
            NfcDialState.Connecting -> {
                launch { progress.animateTo(0.85f, tween(2400, easing = LinearEasing)) }
                if (!reduceMotion) {
                    disc.animateTo(0.94f, infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse))
                }
            }
            NfcDialState.Done -> {
                launch { progress.animateTo(1f, tween(300)) }
                disc.animateTo(1.06f, settle)
            }
            NfcDialState.Failed -> {
                launch { progress.animateTo(0f, tween(300)) }
                launch { disc.animateTo(1f, settle) }
                if (!reduceMotion) {
                    shake.snapTo(0f)
                    shake.animateTo(1f, tween(360, easing = LinearEasing))
                }
            }
        }
    }

    Canvas(
        modifier
            .size(280.dp)
            .graphicsLayer { translationX = shakeX(shake.value) }
            .clearAndSetSemantics {}
    ) {
        drawSensorDial(angle, progress.value, disc.value, glow)
    }
}

/** The Veri "Move camera closer to a sensor" screen: jade card, dark vignette, title, dial, status, phone. */
@Composable
fun NfcTapPanel(
    title: String,
    status: String,
    state: NfcDialState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {}
) {
    AuraCard(
        fill = SolidColor(VeriPalette.Jade),
        // Ink core raised so the white title sits on ≥4.5:1 (measured on device); fades to sage at the bottom.
        coreBounds = floatArrayOf(-0.04f, -0.2f, 1.04f, 1f),
        shape = PanelShape,
        reduceMotion = reduceMotion,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal, fontSize = 20.sp),
                color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(32.dp))
            NfcDial(state, reduceMotion)
            Spacer(Modifier.height(24.dp))
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center,
                // Done and Failed are announced by PairingFeedbackOverlay; speaking them here too doubles them.
                modifier = if (state == NfcDialState.Searching || state == NfcDialState.Connecting) {
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                } else Modifier
            )
            Spacer(Modifier.height(28.dp))
            PhoneOutline(reduceMotion)
            footer()
        }
    }
}

/**
 * Full-screen pairing outcome drawn above everything: a jade reveal with a check on success,
 * a red double flash on failure. Never takes touches or focus; calls [onFinished] with the
 * instance it showed once its sequence ends. Null draws nothing.
 */
@Composable
fun PairingFeedbackOverlay(feedback: PairingFeedback?, reduceMotion: Boolean, onFinished: (PairingFeedback) -> Unit) {
    if (feedback == null) return
    val finished by rememberUpdatedState(onFinished)
    key(feedback) {
        when (feedback) {
            is PairingFeedback.Success -> SuccessWash(reduceMotion) { finished(feedback) }
            is PairingFeedback.Failure -> FailureFlash(feedback.message, reduceMotion) { finished(feedback) }
        }
    }
}

@Composable
private fun SuccessWash(reduceMotion: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val start = if (reduceMotion) 1f else 0f
    val reveal = remember { Animatable(start) }
    val disc = remember { Animatable(start) }
    val tick = remember { Animatable(start) }
    val fade = remember { Animatable(1f - start) }
    var announce by remember { mutableStateOf(false) }
    val check = remember { Path() }
    val trimmed = remember { Path() }
    val measure = remember { PathMeasure() }

    LaunchedEffect(Unit) {
        CoupleFitHaptics.performCelebration(context)
        if (reduceMotion) {
            fade.animateTo(1f, tween(250))
        } else {
            launch { delay(160); disc.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
            val draw = launch { delay(380); tick.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
            reveal.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            draw.join()
        }
        announce = true
        delay(1100)
        fade.animateTo(0f, tween(if (reduceMotion) 250 else 400))
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            // The wash is opaque, so taps must not land on the hidden Dashboard beneath it.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
    ) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics {}) {
            drawCircle(VeriPalette.Jade, radius = hypot(size.width, size.height) / 2f * reveal.value)
        }
        Column(Modifier.align(Alignment.Center).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(112.dp).clearAndSetSemantics {}) {
                val r = size.minDimension / 2f
                scale(disc.value) {
                    drawCircle(Color.White, r)
                    check.reset()
                    check.moveTo(center.x - r * 0.42f, center.y + r * 0.02f)
                    check.lineTo(center.x - r * 0.12f, center.y + r * 0.32f)
                    check.lineTo(center.x + r * 0.44f, center.y - r * 0.28f)
                    measure.setPath(check, false)
                    trimmed.reset()
                    measure.getSegment(0f, measure.length * tick.value, trimmed, true)
                    drawPath(trimmed, VeriPalette.Ink, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            Spacer(Modifier.height(28.dp))
            VeriRise(3, reduceMotion) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clearAndSetSemantics {
                        liveRegion = LiveRegionMode.Polite
                        if (announce) contentDescription = "Connected with your partner"
                    }
                ) {
                    Text(
                        "Connected",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Normal),
                        color = VeriPalette.Ink
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "You and your partner are paired.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = VeriPalette.Ink.copy(alpha = 0.8f), textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun FailureFlash(message: String, reduceMotion: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val flash = remember { Animatable(0f) }
    val content = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    var announce by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        CoupleFitHaptics.performThud(context)
        if (reduceMotion) {
            // One static tint: 200 ms in, 500 ms hold, 200 ms out.
            launch { content.animateTo(1f, tween(200)) }
            flash.animateTo(0.25f, tween(200))
            announce = true
            delay(500)
            launch { content.animateTo(0f, tween(200)) }
            flash.animateTo(0f, tween(200))
        } else {
            // Two 150 ms rise/fall pulses (600 ms), then the text holds 150 ms and fades in 150 ms: 900 ms total.
            launch { content.animateTo(1f, tween(150)) }
            launch { shake.animateTo(1f, tween(360, easing = LinearEasing)) }
            repeat(2) {
                flash.animateTo(0.45f, tween(150))
                announce = true
                flash.animateTo(0f, tween(150))
            }
            delay(150)
            content.animateTo(0f, tween(150))
        }
        onDone()
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics {}) { drawRect(FailRed, alpha = flash.value) }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp)
                .graphicsLayer { alpha = content.value; translationX = shakeX(shake.value) }
                // Ink plate keeps the white text at AA contrast over any screen underneath.
                .background(VeriPalette.Ink.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .clearAndSetSemantics {
                    liveRegion = LiveRegionMode.Polite
                    if (announce) contentDescription = "Couldn't connect. $message"
                }
        ) {
            Text("Couldn't connect", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center
            )
        }
    }
}
