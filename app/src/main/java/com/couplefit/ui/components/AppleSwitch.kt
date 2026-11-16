package com.couplefit.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

private val TrackWidth = 51.dp
private val TrackHeight = 31.dp
private val ThumbSize = 27.dp
private val ThumbPad = 2.dp
private val GrabStretch = 6.dp

// Port of unlumen-ui AppleSwitch: thumb spring stiffness 700 / damping 48 (ratio ~0.91),
// separate "grab" spring widens the thumb while pressed, drag snaps at the midpoint.
private val ThumbSpring = spring<Float>(dampingRatio = 0.91f, stiffness = 700f)

@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onColor: Color,
    offColor: Color,
) {
    val density = LocalDensity.current
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    var pressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val target = dragFraction ?: if (checked) 1f else 0f
    val progress by animateFloatAsState(
        target,
        animationSpec = if (dragFraction != null) spring(stiffness = Spring.StiffnessHigh) else ThumbSpring,
        label = "applesw-progress",
    )
    val stretch by animateDpAsState(
        if (pressed) GrabStretch else 0.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "applesw-grab",
    )

    val thumbWidth = ThumbSize + stretch
    val travel = TrackWidth - ThumbSize - ThumbPad * 2
    val thumbX = ThumbPad + travel * progress - stretch * progress // keep stretch growing toward the track centre
    val trackColor = lerp(offColor, onColor, progress.coerceIn(0f, 1f))
    val travelPx = with(density) { travel.toPx() }

    Box(
        modifier = modifier
            .requiredSize(TrackWidth, TrackHeight)
            .semantics {
                role = Role.Switch
                stateDescription = if (checked) "On" else "Off"
            }
            .clip(CircleShape)
            .background(trackColor.copy(alpha = if (enabled) 1f else 0.5f))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume() // keep the parent row's clickable from double-toggling
                    pressed = true
                    val startX = down.position.x
                    val startFraction = if (currentChecked) 1f else 0f
                    var dragged = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull() ?: break
                        val dx = change.position.x - startX
                        if (!dragged && kotlin.math.abs(dx) > 3.dp.toPx()) dragged = true
                        if (dragged) {
                            dragFraction = (startFraction + dx / travelPx).coerceIn(0f, 1f)
                        }
                        change.consume()
                        if (!change.pressed) break
                    }
                    val result = if (dragged) (dragFraction ?: startFraction) >= 0.5f else !currentChecked
                    pressed = false
                    dragFraction = null
                    if (result != currentChecked) currentOnChange(result)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbX)
                .size(thumbWidth, ThumbSize)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}
