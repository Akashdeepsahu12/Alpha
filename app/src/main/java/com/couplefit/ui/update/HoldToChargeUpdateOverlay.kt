package com.couplefit.ui.update

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import com.couplefit.data.update.AppUpdateInfo
import com.couplefit.ui.theme.AnimationTokens
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.SystemRedDark
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.theme.dialogMeasure
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.VeriCardShape
import com.couplefit.ui.veri.VeriMotion
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.glassBubble
import com.couplefit.ui.veri.veriGlass
import com.couplefit.ui.veri.veriHaptic
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val RING = 168.dp
private val SQUIRCLE = 96.dp
private val RING_STROKE = 10.dp
private val BLUR_BEHIND = 24.dp
private val CARD_MAX_WIDTH = 420.dp
private val FOCUS_RING = 2.dp
private const val MAX_BADGE_FONT_SCALE = 1.3f
private val ACTIVATE_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)

/** The app's squircle, as on the Alpha mark. */
private val SquircleShape = RoundedCornerShape(percent = 26)

/** Near-opaque charcoal, so Muted copy keeps 4.5:1 whatever the blurred screen behind is. */
private val CardFill = Brush.verticalGradient(
    listOf(VeriPalette.Surface.copy(alpha = 0.92f), VeriPalette.Canvas.copy(alpha = 0.94f))
)

/** The aura's dark core sits behind the ring. */
private val CoreBounds = floatArrayOf(0.06f, -0.06f, 0.94f, 0.62f)
private val GlassTint = Color.White.copy(alpha = 0.10f)
private val PillTint = VeriPalette.Canvas.copy(alpha = 0.8f)

private const val SCRIM_ALPHA = 0.75f
private const val SQUISH = 0.08f
private const val PULSE = 0.04f
private const val RIPPLE_MS = 1600
private const val SHIMMER_MS = 700
private const val HINT_MS = 1600L

/** Where the sweep reaches full Lime. Jade starts the charge, Lime (the single signal) finishes it. */
private const val LIME_AT = 0.75f
private const val GLOW_FADE_IN = 0.04f

/**
 * An update prompt you charge by holding. Holding the badge fills the ring over [HoldToCharge.CHARGE_MS],
 * ticking faster near full. At full it pops, calls [onStartUpdate], and the same ring becomes the download
 * meter, then a Lime "tap to install" badge. A quick tap wiggles the badge to teach the hold. TalkBack gets a
 * plain "Install update" action, so holding is never the only way in (WCAG 2.5.7).
 *
 * It is a dialog window: it traps focus, Back means "Remind me later" (nothing when [AppUpdateInfo.isMandatory]),
 * and on Android 12+ the platform blurs the app behind it. Where cross-window blur is off it only dims.
 */
@Composable
fun HoldToChargeUpdateOverlay(
    updateInfo: AppUpdateInfo,
    uiState: UpdateUiState,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onViewReleaseNotes: () -> Unit,
    onDismiss: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val mandatory = updateInfo.isMandatory
    Dialog(
        onDismissRequest = { if (!mandatory) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !mandatory,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BlurBehindDialogWindow()
        val scrim = remember { Animatable(if (reduceMotion) 1f else 0f) }
        LaunchedEffect(Unit) { scrim.animateTo(1f, tween(300)) }
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .drawBehind { drawRect(VeriPalette.Ink, alpha = SCRIM_ALPHA * scrim.value) }
                .semantics { paneTitle = "Version update" }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .safeDrawingPadding()
                    .padding(AppSpacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                VeriRise(index = 0, reduceMotion = reduceMotion, modifier = Modifier.dialogMeasure(maxWidth = CARD_MAX_WIDTH)) {
                    UpdateCard(updateInfo, uiState, onStartUpdate, onInstallUpdate, onViewReleaseNotes, onDismiss, reduceMotion)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateCard(
    info: AppUpdateInfo,
    uiState: UpdateUiState,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onViewReleaseNotes: () -> Unit,
    onDismiss: () -> Unit,
    reduceMotion: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by rememberUpdatedState(uiState)
    val start by rememberUpdatedState(onStartUpdate)
    val install by rememberUpdatedState(onInstallUpdate)
    val still by rememberUpdatedState(reduceMotion)
    val shakeVelocity = with(LocalDensity.current) { 400.dp.toPx() }

    val hold = remember { Animatable(0f) }   // linear fraction of the hold; the finger owns it
    val ring = remember { Animatable(0f) }   // the arc once the ViewModel owns it (download, ready)
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    val pulse = remember { Animatable(0f) }
    val shimmer = remember { Animatable(0f) }
    var pressed by remember { mutableStateOf(false) }
    var fired by remember { mutableStateOf(false) }
    var hints by remember { mutableIntStateOf(0) }
    var hinting by remember { mutableStateOf(false) }

    fun charge(): Float = maxOf(HoldToCharge.charge(hold.value), (state as? UpdateUiState.Charging)?.progress ?: 0f)
    fun arc(): Float = when (val s = state) {
        UpdateUiState.Charged -> 1f
        else -> if (HoldToCharge.isChargeable(s)) maxOf(charge(), ring.value) else ring.value
    }

    // What the copy shows: a hold in progress reads as Charging. Whole percents, so a hold recomposes ~100 times, not every frame.
    val shown by remember {
        derivedStateOf(structuralEqualityPolicy()) {
            val s = state
            val pct = HoldToCharge.percent(charge())
            if ((s is UpdateUiState.Idle || s is UpdateUiState.Error) && pct > 0) UpdateUiState.Charging(pct / 100f) else s
        }
    }

    fun hint() {
        hints++
        CoupleFitHaptics.performSubtleTick(context)
        if (still) return
        scope.launch {
            shake.snapTo(0f)
            shake.animateTo(0f, AnimationTokens.SpringNavigation, initialVelocity = shakeVelocity)
        }
        scope.launch {
            pulse.animateTo(1f, AnimationTokens.SpringResponsive)
            pulse.animateTo(0f, AnimationTokens.SpringResponsive)
        }
    }

    fun fire() {
        if (fired) return
        fired = true
        // The ring is full and stays full until the download takes it over; the hold is spent.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            ring.snapTo(1f)
            hold.snapTo(0f)
        }
        CoupleFitHaptics.performThud(context)
        if (!still) {
            scope.launch {
                pop.snapTo(1f - SQUISH)
                // The bouncy token (DampingRatioMediumBouncy): one visible overshoot past full size.
                pop.animateTo(1f, AnimationTokens.SpringNavigation, initialVelocity = 2.5f)
            }
            scope.launch {
                shimmer.snapTo(0f)
                shimmer.animateTo(1f, tween(SHIMMER_MS, easing = VeriMotion.RevealEasing))
                shimmer.snapTo(0f)
            }
        }
        start()
    }

    // The same ring carries on: it drains from full to the download's progress, then fills to ready.
    LaunchedEffect(uiState) {
        when (val s = uiState) {
            is UpdateUiState.Downloading ->
                if (reduceMotion) ring.snapTo(s.progress) else ring.animateTo(s.progress, AnimationTokens.SpringPhysical)
            UpdateUiState.ReadyToInstall ->
                if (reduceMotion) ring.snapTo(1f) else ring.animateTo(1f, AnimationTokens.SpringPhysical)
            UpdateUiState.Idle, is UpdateUiState.Error -> if (fired) {
                fired = false
                if (reduceMotion) ring.snapTo(0f) else ring.animateTo(0f, AnimationTokens.SpringPhysical)
            }
            else -> Unit
        }
    }

    val rippling = !reduceMotion && (pressed || uiState is UpdateUiState.Charged || uiState is UpdateUiState.Downloading)
    val rippleStrength by animateFloatAsState(if (rippling) 1f else 0f, tween(400), label = "rippleStrength")
    val rippleClock = rememberInfiniteTransition(label = "ripple")
    // Drifts while active and while fading out; at rest the rings sit still and faint (and tests can idle).
    val ripple: State<Float> = if (rippling || rippleStrength > 0f) {
        rippleClock.animateFloat(0f, 1f, infiniteRepeatable(tween(RIPPLE_MS, easing = LinearEasing)), label = "ripplePhase")
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    var focused by remember { mutableStateOf(false) }

    // Ramping haptics: a light tick at each threshold on the way up, closer together past 70%.
    LaunchedEffect(Unit) {
        var last = 0
        snapshotFlow { HoldToCharge.ticksCrossed(HoldToCharge.charge(hold.value)) }.collect { n ->
            if (n > last && pressed) CoupleFitHaptics.performSubtleTick(context)
            last = n
        }
    }

    LaunchedEffect(hints) {
        if (hints == 0) return@LaunchedEffect
        hinting = true
        delay(HINT_MS)
        hinting = false
    }

    AuraCard(
        fill = CardFill,
        coreBounds = CoreBounds,
        reduceMotion = reduceMotion,
        glassBackdrop = true,
        modifier = Modifier.fillMaxWidth().veriGlass(VeriCardShape, tint = Color.Transparent)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = AppSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "VERSION UPDATE",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold),
                color = VeriPalette.Paper,
                modifier = Modifier
                    .zIndex(1f) // above the ring's glow
                    // Glass draws its sheen over the text, so the pill starts from charcoal to keep Paper at 4.5:1.
                    .veriGlass(CircleShape, tint = PillTint)
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs)
            )
            Spacer(Modifier.height(AppSpacing.lg))

            Box(
                Modifier
                    .size(RING)
                    .graphicsLayer {
                        translationX = shake.value
                        val s = 1f + PULSE * pulse.value
                        scaleX = s
                        scaleY = s
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val s = state
                            if (s is UpdateUiState.ReadyToInstall) {
                                if (waitForUpOrCancellation() != null) {
                                    CoupleFitHaptics.performClick(context)
                                    install()
                                }
                                return@awaitEachGesture
                            }
                            if (!HoldToCharge.isChargeable(s) || fired) return@awaitEachGesture
                            down.consume()
                            pressed = true
                            val charging = scope.launch {
                                val left = ((1f - hold.value) * HoldToCharge.CHARGE_MS).roundToInt()
                                hold.animateTo(1f, tween(left, easing = LinearEasing))
                                fire()
                            }
                            val up = waitForUpOrCancellation()
                            pressed = false
                            if (fired) return@awaitEachGesture
                            charging.cancel()
                            scope.launch { if (still) hold.snapTo(0f) else hold.animateTo(0f, AnimationTokens.SpringPhysical) }
                            if (up != null && up.uptimeMillis - down.uptimeMillis < HoldToCharge.QUICK_TAP_MS) hint()
                        }
                    }
                    // A keyboard, D-pad or Switch Access press does what TalkBack's action does: no hold needed.
                    .onFocusChanged { focused = it.isFocused }
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyUp || e.key !in ACTIVATE_KEYS) return@onKeyEvent false
                        when {
                            state is UpdateUiState.ReadyToInstall -> { install(); true }
                            HoldToCharge.isChargeable(state) && !fired -> { fire(); true }
                            else -> false
                        }
                    }
                    .focusable()
                    .clearAndSetSemantics {
                        role = Role.Button
                        // Names what the badge shows, so "Install" can be spoken to Voice Access.
                        contentDescription =
                            if (uiState is UpdateUiState.ReadyToInstall) "Install ${info.versionName}" else "Update to ${info.versionName}"
                        when (val s = shown) {
                            is UpdateUiState.Charging -> stateDescription = "${HoldToCharge.percent(s.progress)} percent charged"
                            UpdateUiState.Charged -> stateDescription = "Charged"
                            // Tens, so TalkBack is not re-reading the badge on every percent.
                            is UpdateUiState.Downloading -> stateDescription = "Downloading, ${HoldToCharge.percent(s.progress) / 10 * 10} percent"
                            UpdateUiState.ReadyToInstall -> stateDescription = "Ready to install"
                            else -> Unit
                        }
                        when {
                            uiState is UpdateUiState.ReadyToInstall -> onClick("Install update") { install(); true }
                            HoldToCharge.isChargeable(uiState) -> onClick("Install update") { fire(); true }
                            else -> disabled()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Spacer(
                    Modifier.matchParentSize().drawWithCache {
                        val stroke = RING_STROKE.toPx()
                        val radius = (size.minDimension - stroke) / 2f
                        val c = size.center
                        val track = Stroke(stroke)
                        val glow = Stroke(stroke * 2.4f)
                        val rippleLine = Stroke(1.dp.toPx())
                        val shimmerWide = Stroke(28.dp.toPx())
                        val shimmerThin = Stroke(2.dp.toPx())
                        val sweep = Brush.sweepGradient(
                            0f to VeriPalette.Jade, LIME_AT to VeriPalette.Lime, 1f to VeriPalette.Lime, center = c
                        )
                        // The wide glow fades in from the start, where a flat cap would show as a hard edge.
                        val glowSweep = Brush.sweepGradient(
                            0f to Color.Transparent, GLOW_FADE_IN to VeriPalette.Jade, LIME_AT to VeriPalette.Lime,
                            1f to VeriPalette.Lime, center = c
                        )
                        val jadeAt = c + Offset(-radius * 0.45f, -radius * 0.2f)
                        val limeAt = c + Offset(radius * 0.45f, radius * 0.3f)
                        val jadeField = Brush.radialGradient(listOf(VeriPalette.Jade, Color.Transparent), center = jadeAt, radius = radius * 2f)
                        val limeField = Brush.radialGradient(listOf(VeriPalette.Lime, Color.Transparent), center = limeAt, radius = radius * 1.7f)
                        val tipGlow = Brush.radialGradient(listOf(VeriPalette.Lime, Color.Transparent), center = Offset.Zero, radius = stroke * 2f)
                        val arcTopLeft = Offset(c.x - radius, c.y - radius)
                        val arcSize = Size(radius * 2f, radius * 2f)
                        onDrawBehind {
                            val p = arc()
                            val energy = maxOf(p, 0.18f)
                            // Ambient Jade and Lime fields, brighter as the charge builds. The card clips them.
                            drawCircle(jadeField, radius * 2f, jadeAt, alpha = 0.10f + 0.30f * energy)
                            drawCircle(limeField, radius * 1.7f, limeAt, alpha = 0.05f + 0.22f * energy)
                            // Faint concentric ripples, drifting outward while charging or downloading.
                            for (i in 0 until 3) {
                                val f = (ripple.value + i / 3f) % 1f
                                drawCircle(
                                    VeriPalette.Lime, radius + stroke + f * radius * 0.3f, c,
                                    alpha = (1f - f) * (0.05f + 0.20f * rippleStrength), style = rippleLine
                                )
                            }
                            // The full-charge wave, sweeping out across the card.
                            val wave = shimmer.value
                            if (wave > 0f) {
                                val r = radius + wave * size.width * 1.6f
                                drawCircle(VeriPalette.Lime, r, c, alpha = 0.10f * (1f - wave), style = shimmerWide)
                                drawCircle(VeriPalette.Paper, r, c, alpha = 0.35f * (1f - wave), style = shimmerThin)
                            }
                            drawCircle(VeriPalette.Paper, radius, c, alpha = 0.08f, style = track)
                            if (p > 0.001f) {
                                rotate(-90f, c) {
                                    drawArc(glowSweep, 0f, 360f * p, false, arcTopLeft, arcSize, alpha = 0.12f + 0.25f * p, style = glow)
                                    drawArc(sweep, 0f, 360f * p, false, arcTopLeft, arcSize, style = track)
                                }
                                // Round ends drawn as dots, so the sweep's seam never shows in a cap.
                                val angle = (-90f + 360f * p) * (PI.toFloat() / 180f)
                                val tip = Offset(c.x + cos(angle) * radius, c.y + sin(angle) * radius)
                                drawCircle(VeriPalette.Jade, stroke / 2f, Offset(c.x, c.y - radius))
                                translate(tip.x, tip.y) { drawCircle(tipGlow, stroke * 2f, Offset.Zero, alpha = 0.35f + 0.5f * p) }
                                drawCircle(lerp(VeriPalette.Jade, VeriPalette.Lime, (p / LIME_AT).coerceAtMost(1f)), stroke / 2f, tip)
                            }
                        }
                    }
                )
                val squircleTint by animateColorAsState(
                    if (uiState is UpdateUiState.ReadyToInstall) VeriPalette.Lime else GlassTint,
                    animationSpec = if (reduceMotion) snap() else tween(320),
                    label = "squircleTint"
                )
                Box(
                    Modifier
                        .size(SQUIRCLE)
                        .graphicsLayer {
                            val squish = if (HoldToCharge.isChargeable(state) && !fired) 1f - SQUISH * charge() else 1f
                            val s = squish * pop.value
                            scaleX = s
                            scaleY = s
                        }
                        .veriGlass(SquircleShape, tint = squircleTint)
                        .then(if (focused) Modifier.border(FOCUS_RING, VeriPalette.Paper, SquircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    CenterLabel(info.versionName, uiState, reduceMotion)
                }
            }

            Spacer(Modifier.height(AppSpacing.lg))
            Text(
                HoldToCharge.headline(info.versionName, shown),
                style = MaterialTheme.typography.titleLarge,
                color = VeriPalette.Paper,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(AppSpacing.xs))
            val subtitleColor by animateColorAsState(
                when {
                    shown is UpdateUiState.Error -> SystemRedDark
                    hinting -> VeriPalette.Lime
                    else -> VeriPalette.Muted
                },
                animationSpec = if (reduceMotion) snap() else tween(240),
                label = "subtitleColor"
            )
            Text(
                HoldToCharge.subtitle(shown),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum", lineBreak = LineBreak.Heading),
                color = subtitleColor,
                textAlign = TextAlign.Center,
                // Two lines in every state: the charging and error copy wrap, and a card that grew mid-hold
                // would slide the badge out from under the finger.
                minLines = 2,
                // Status changes are announced, an error at once; the per-percent charge count is not.
                modifier = Modifier.semantics {
                    when (shown) {
                        is UpdateUiState.Charging -> Unit
                        is UpdateUiState.Error -> liveRegion = LiveRegionMode.Assertive
                        else -> liveRegion = LiveRegionMode.Polite
                    }
                }
            )

            if (info.highlights.isNotEmpty()) {
                Spacer(Modifier.height(AppSpacing.md))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)
                ) {
                    info.highlights.forEach { HighlightChip(it) }
                }
            }

            Spacer(Modifier.height(AppSpacing.md))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs, Alignment.CenterHorizontally)
            ) {
                TextButton(onClick = veriHaptic(onViewReleaseNotes)) {
                    Text("Tap to view release notes", style = MaterialTheme.typography.labelLarge, color = VeriPalette.Paper)
                }
                if (!info.isMandatory) {
                    TextButton(onClick = veriHaptic(onDismiss)) {
                        Text("Remind me later", style = MaterialTheme.typography.labelLarge, color = VeriPalette.Muted)
                    }
                }
            }
        }
    }
}

private enum class CenterKind { Version, Percent, Install }

/** The badge's word: the version, then the download percent, then "Install". Fades only between kinds. */
@Composable
private fun CenterLabel(version: String, state: UpdateUiState, reduceMotion: Boolean) {
    val kind = when (state) {
        is UpdateUiState.Downloading -> CenterKind.Percent
        UpdateUiState.ReadyToInstall -> CenterKind.Install
        else -> CenterKind.Version
    }
    val text = when (state) {
        is UpdateUiState.Downloading -> "${HoldToCharge.percent(state.progress)}%"
        UpdateUiState.ReadyToInstall -> "Install"
        else -> version
    }
    val density = LocalDensity.current
    // Grows with the font size up to what the badge holds; the headline carries the version at full scale.
    val scale = density.fontScale.coerceIn(1f, MAX_BADGE_FONT_SCALE)
    AnimatedContent(
        targetState = kind to text,
        transitionSpec = {
            if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
            else fadeIn(tween(220)) togetherWith fadeOut(tween(220))
        },
        contentKey = { it.first },
        label = "updateCenter"
    ) { (k, t) ->
        Text(
            t,
            color = if (k == CenterKind.Install) VeriPalette.Ink else VeriPalette.Paper,
            fontSize = with(density) { ((if (t.length > 6) 16.dp else 20.dp) * scale).toSp() },
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun HighlightChip(label: String) {
    Row(
        Modifier
            .glassBubble(selected = false, shape = CircleShape)
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
    ) {
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = VeriPalette.Lime, modifier = Modifier.size(14.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = VeriPalette.Paper,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp)
        )
    }
}

/** Platform blur behind this dialog on Android 12+. The scrim does the dimming, so it can fade in. */
@Composable
private fun BlurBehindDialogWindow() {
    val view = LocalView.current
    val radius = with(LocalDensity.current) { BLUR_BEHIND.roundToPx() }
    LaunchedEffect(view, radius) {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@LaunchedEffect
        window.setDimAmount(0f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = radius }
        }
    }
}
