package com.couplefit.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// Direct port of unlumen-ui AppleSwitch (size "md", tone "neutral"); all numbers are the web values in dp.
private val TrackW = 62.dp
private val TrackH = 30.dp
private const val ThumbW = 32f
private const val ThumbH = 24f
private const val Pad = 4f
private const val Border = 1f
private const val Travel = 22 // 62 track - 32 thumb - 2 * 4 padding
private const val DragSlop = 3f
private val TouchTarget = 48.dp // a11y: hit area is taller than the 30dp track

// framer-motion spring {stiffness, damping, mass} -> Compose spring (mass fixed at 1):
// stiffness' = k / m, ratio = c / (2 * sqrt(k * m))
private val ThumbSpring = spring<Float>(dampingRatio = 1.2232f, stiffness = 700f / 0.55f)
private val GrabSpring = spring<Float>(dampingRatio = 0.5590f, stiffness = 500f)

// RenderEffect blur needs API 31; without it the glow/liquid layers would draw as hard-edged pills.
private val CanBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private fun lerpf(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onColor: Color,
    offColor: Color,
) {
    val currentChecked by rememberUpdatedState(checked)
    val context = androidx.compose.ui.platform.LocalContext.current
    val latestOnChange by rememberUpdatedState(onCheckedChange)
    // Every flip, by tap or drag, lands with a crisp click.
    val currentOnChange: (Boolean) -> Unit = { v -> com.couplefit.ui.theme.CoupleFitHaptics.performClick(context); latestOnChange(v) }
    var grabbed by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableStateOf<Float?>(null) }

    val thumbX by animateFloatAsState(
        dragTarget ?: if (checked) Travel.toFloat() else 0f,
        animationSpec = ThumbSpring,
        label = "applesw-thumb",
    )
    val grab = animateFloatAsState(if (grabbed) 1f else 0f, GrabSpring, label = "applesw-grab").value
        .coerceIn(0f, 1f) // framer's useTransform clamps to the output range
    val currentThumbX by rememberUpdatedState(thumbX)

    val progress = (thumbX / Travel).coerceIn(0f, 1f)
    val thumbWidth = lerpf(ThumbW, ThumbW + Pad * 4.5f, grab)
    val thumbHeight = lerpf(ThumbH, ThumbH + Pad * 2.3f, grab)
    val thumbLeft = Border + Pad + thumbX - (thumbWidth - ThumbW) / 2f
    val glowAlpha = if (progress < 0.7f) lerpf(0f, 0.18f, progress / 0.7f) else lerpf(0.18f, 0.2f, (progress - 0.7f) / 0.3f)

    Box(
        modifier = modifier
            .size(TrackW, TouchTarget)
            .alpha(if (enabled) 1f else 0.45f)
            .semantics {
                role = Role.Switch
                stateDescription = if (checked) "On" else "Off"
                if (!enabled) disabled()
                onClick {
                    currentOnChange(!currentChecked)
                    true
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume() // keep the parent row's clickable from double-toggling
                    val startX = down.position.x
                    val startThumb = currentThumbX
                    var dragging = false
                    var finished = false
                    grabbed = true
                    dragTarget = startThumb
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed && !dragging) break // parent took the gesture (vertical scroll)
                            val dx = (change.position.x - startX) / density
                            if (abs(dx) > DragSlop) dragging = true
                            if (dragging) {
                                dragTarget = (startThumb + dx).coerceIn(0f, Travel.toFloat())
                                change.consume()
                            }
                            if (!change.pressed) {
                                finished = true
                                break
                            }
                        }
                        val release = dragTarget
                        if (finished) {
                            if (dragging) {
                                val next = (release ?: startThumb) >= Travel / 2f
                                if (next != currentChecked) currentOnChange(next)
                            } else {
                                currentOnChange(!currentChecked)
                            }
                        }
                    } finally {
                        // runs on cancel too, so the thumb never stays stretched or mid-track
                        grabbed = false
                        dragTarget = null
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(TrackW, TrackH)) {
            // button surface: glass fill + border
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.10f), CircleShape)
                    .border(Border.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            )
            // glow behind the track
            if (CanBlur) Box(
                Modifier
                    .align(Alignment.Center)
                    .size((TrackW.value - 2 * Border + 8).dp, (TrackH.value - 2 * Border + 8).dp)
                    .graphicsLayer {
                        alpha = glowAlpha
                        val s = lerpf(0.82f, 1f, progress)
                        scaleX = s
                        scaleY = s
                    }
                    .blur(12.dp, BlurredEdgeTreatment.Unbounded)
                    .background(onColor.copy(alpha = 0.32f), CircleShape),
            )
            // off layer + on layer fading in with thumb progress
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(Border.dp)
                    .clip(CircleShape),
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(offColor)
                        .drawWithContent {
                            drawContent()
                            insetEdge(Color.White.copy(alpha = 0.34f), 1.dp.toPx())
                            insetEdge(Color.Black.copy(alpha = 0.08f), -1.dp.toPx())
                        },
                )
                Box(Modifier.fillMaxSize().alpha(progress).background(onColor))
            }
            // "liquid" glass blob under the thumb while grabbed. Always frosted white: tinting it with the theme
            // background made it a dark translucent box in dark mode.
            if (CanBlur) Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbLeft.dp)
                    .size(thumbWidth.dp, thumbHeight.dp)
                    .graphicsLayer {
                        alpha = lerpf(0f, 0.76f, grab)
                        val sc = lerpf(0.82f, 1.08f, grab)
                        scaleX = sc
                        scaleY = sc
                    }
                    .blur(9.dp, BlurredEdgeTreatment.Unbounded)
                    .background(Color.White.copy(alpha = 0.82f), CircleShape),
            )
            // thumb: fades to 0.2 while grabbed so the liquid shows through; shadow stays outside the shape
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbLeft.dp)
                    .size(thumbWidth.dp, thumbHeight.dp)
                    .graphicsLayer { alpha = lerpf(1f, 0.2f, grab) }
                    .drawBehind {
                        outerShadow(3.dp.toPx(), 11.dp.toPx(), 0.24f)
                        outerShadow(1.dp.toPx(), 1.dp.toPx(), 0.12f)
                    }
                    .background(Color.White, CircleShape)
                    .drawWithContent {
                        drawContent()
                        insetEdge(Color.White.copy(alpha = 0.78f), 1.dp.toPx())
                        insetEdge(Color.Black.copy(alpha = 0.05f), -1.dp.toPx())
                    },
            )
            // refraction lens: only visible while grabbed, drawn on top so the thumb fade doesn't dim it
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbLeft.dp)
                    .size(thumbWidth.dp, thumbHeight.dp)
                    .drawWithContent { if (grab > 0.01f) drawLens(grab, lerp(offColor, onColor, progress)) },
            )
        }
    }
}

// CSS `inset 0 <dy> 0 color`: the pill minus itself shifted by dy, painted in color.
private fun DrawScope.insetEdge(color: Color, dy: Float) {
    val r = CornerRadius(size.height / 2f)
    val full = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, r)) }
    val shifted = Path().apply { addRoundRect(RoundRect(0f, dy, size.width, size.height + dy, r)) }
    drawPath(Path.combine(PathOperation.Difference, full, shifted), color)
}


// CSS-style outer box-shadow: Compose's Modifier.shadow also paints inside the shape, which showed as a
// black box once the thumb turned translucent. Clip the shape out and blur only what is left.
private fun DrawScope.outerShadow(dy: Float, blur: Float, alpha: Float) {
    val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2f))) }
    clipPath(shape, ClipOp.Difference) {
        drawIntoCanvas { canvas ->
            val paint = Paint()
            paint.asFrameworkPaint().setShadowLayer(blur, 0f, dy, Color.Black.copy(alpha = alpha).toArgb())
            canvas.drawRoundRect(0f, 0f, size.width, size.height, size.height / 2f, size.height / 2f, paint)
        }
    }
}

// Faux refraction for the grabbed thumb: the track colour bends in from the rim, the red/blue channels
// split along the edge (chromatic dispersion) and a specular streak sits top-left.
private fun DrawScope.drawLens(grab: Float, track: Color) {
    val r = size.height / 2f
    val pill = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
    clipPath(pill) {
        drawRect(
            Brush.radialGradient(
                0.55f to Color.Transparent,
                1f to track.copy(alpha = 0.55f * grab),
                center = Offset(size.width / 2f, size.height * 0.42f),
                radius = size.width * 0.62f,
            ),
        )
        val w = 1.2.dp.toPx()
        drawRoundRect(Color(0xFFFF4D6D).copy(alpha = 0.35f * grab), Offset(-0.8.dp.toPx(), 0f), size, CornerRadius(r), Stroke(w))
        drawRoundRect(Color(0xFF4D9CFF).copy(alpha = 0.35f * grab), Offset(0.8.dp.toPx(), 0f), size, CornerRadius(r), Stroke(w))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f * grab), Color.Transparent), 0f, size.height * 0.6f),
            style = Stroke(1.5.dp.toPx()),
            cornerRadius = CornerRadius(r),
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.55f * grab),
            Offset(size.width * 0.18f, size.height * 0.14f),
            androidx.compose.ui.geometry.Size(size.width * 0.34f, size.height * 0.16f),
            CornerRadius(size.height * 0.08f),
        )
    }
}
