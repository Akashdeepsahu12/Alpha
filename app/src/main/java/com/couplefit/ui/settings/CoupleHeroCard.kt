package com.couplefit.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.SystemOrange
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.VeriMotion
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.veriPress
import kotlinx.coroutines.delay
import kotlin.math.abs

private val AvatarSize = 56.dp

/** The LivePill ping cadence (CouplePulseGrid); the linked dot and the heartbeat light share one beat. */
private const val BEAT_MS = 1800

/** Length of the light that runs along the heartbeat line, as a share of the line. */
private const val LIGHT_SPAN = 0.18f

/**
 * Settings hero: your avatar and your partner's joined by a heartbeat line on a Jade aura, then who you are
 * linked with and when you last synced. Not paired (or the demo couple): a dashed "+" slot, a still dashed line
 * and a "Pair with partner" pill. Shows only real state; the partner has no photo, so they show as an initial.
 */
@Composable
fun CoupleHeroCard(
    userName: String,
    userPhotoUrl: String?,
    partnerName: String,
    isLinked: Boolean,
    syncLabel: String,
    onChangePhoto: () -> Unit,
    onPair: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val beat: State<Float>? = if (isLinked && !reduceMotion) {
        rememberInfiniteTransition(label = "heroBeat").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(BEAT_MS, easing = LinearEasing)),
            label = "beat"
        )
    } else {
        null
    }

    // The ink core follows the text block, wherever font size and state put it (see heroCoreBounds).
    var textTop by remember { mutableFloatStateOf(0.55f) }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(2) }
    fun placeCore() {
        val card = coords[0] ?: return
        val text = coords[1] ?: return
        if (!card.isAttached || !text.isAttached || card.size.height == 0) return
        val top = (card.localPositionOf(text, Offset.Zero).y / card.size.height).coerceIn(0f, 1f)
        if (abs(top - textTop) > 0.01f) textTop = top
    }

    AuraCard(
        fill = SolidColor(VeriPalette.Jade),
        core = VeriPalette.Ink,
        coreBounds = heroCoreBounds(textTop),
        drift = false,
        reduceMotion = reduceMotion,
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords[0] = it; placeCore() }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            YouAvatar(userName, userPhotoUrl, onChangePhoto, reduceMotion)
            HeartbeatLink(
                isLinked = isLinked,
                reduceMotion = reduceMotion,
                beat = beat,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .padding(horizontal = AppSpacing.xs)
            )
            PartnerAvatar(partnerName, isLinked)
        }
        Spacer(Modifier.height(AppSpacing.md))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords[1] = it; placeCore() }
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isLinked) "Linked with $partnerName" else "Not paired yet",
                style = MaterialTheme.typography.titleLarge,
                color = VeriPalette.Paper,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(AppSpacing.xxs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                LinkedDot(isLinked, beat)
                Text(
                    text = if (isLinked) syncLabel else "Invite your partner or enter their code",
                    style = MaterialTheme.typography.labelLarge,
                    color = VeriPalette.Paper,
                    textAlign = TextAlign.Center
                )
            }
        }
        if (!isLinked) {
            Spacer(Modifier.height(AppSpacing.md))
            VeriPillButton(
                text = "Pair with partner",
                onClick = onPair,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                filled = true,
                icon = Icons.Filled.Favorite,
                reduceMotion = reduceMotion
            )
        }
    }
}

/** Your photo (or initial) on an ink disc with an edit badge; tapping it opens the photo picker. */
@Composable
private fun YouAvatar(name: String, photoUrl: String?, onChangePhoto: () -> Unit, reduceMotion: Boolean) {
    Box(
        Modifier
            .size(AvatarSize)
            .veriPress("Change profile photo", reduceMotion, onChangePhoto)
            .clearAndSetSemantics { contentDescription = "Your profile photo" }
    ) {
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(VeriPalette.Ink),
            contentAlignment = Alignment.Center
        ) {
            if (photoUrl != null) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Text(avatarInitial(name), style = MaterialTheme.typography.titleLarge, color = VeriPalette.Jade)
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(18.dp)
                .background(VeriPalette.Paper, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Edit, contentDescription = null, tint = VeriPalette.Ink, modifier = Modifier.size(11.dp))
        }
    }
}

/** Your partner's initial on an ink disc, or a dashed "+" slot when there is no partner. Decorative. */
@Composable
private fun PartnerAvatar(name: String, isLinked: Boolean) {
    val slot = if (isLinked) {
        Modifier
            .clip(CircleShape)
            .background(VeriPalette.Ink)
    } else {
        Modifier.drawWithCache {
            val width = 1.5.dp.toPx()
            val ring = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            onDrawBehind {
                drawCircle(VeriPalette.Ink, radius = size.minDimension / 2f - width / 2f, alpha = 0.6f, style = ring)
            }
        }
    }
    Box(
        Modifier
            .size(AvatarSize)
            .clearAndSetSemantics {}
            .then(slot),
        contentAlignment = Alignment.Center
    ) {
        if (isLinked) {
            Text(avatarInitial(name), style = MaterialTheme.typography.titleLarge, color = VeriPalette.Lavender)
        } else {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = VeriPalette.Ink.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * The line between the two avatars. Linked: a heartbeat that draws in like the live-monitor wave, then a soft
 * light runs along it on every [beat]. Not linked: a still, dashed line. Animated values are read only while
 * drawing, so the line never recomposes.
 */
@Composable
private fun HeartbeatLink(isLinked: Boolean, reduceMotion: Boolean, beat: State<Float>?, modifier: Modifier) {
    val drawIn = remember { Animatable(if (isLinked && !reduceMotion) 0f else 1f) }
    LaunchedEffect(isLinked, reduceMotion) {
        if (!isLinked || reduceMotion) {
            drawIn.snapTo(1f)
        } else if (drawIn.value < 1f) {
            delay(VeriMotion.NUMBER_AFTER_LABEL_MS + VeriMotion.WAVE_AFTER_NUMBER_MS)
            drawIn.animateTo(1f, tween(VeriMotion.WAVE_DRAW_IN_MS, easing = VeriMotion.RevealEasing))
        }
    }
    Spacer(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val line = Path().apply {
                if (isLinked) {
                    HeartbeatPoints.forEachIndexed { i, (x, y) ->
                        if (i == 0) moveTo(x * w, y * h) else lineTo(x * w, y * h)
                    }
                } else {
                    moveTo(0f, h / 2f)
                    lineTo(w, h / 2f)
                }
            }
            val measure = PathMeasure().apply { setPath(line, false) }
            val length = measure.length
            val drawn = Path()
            val light = Path()
            val lineStroke = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = if (isLinked) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
            )
            val lightStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                if (!isLinked) {
                    drawPath(line, VeriPalette.Ink, alpha = 0.45f, style = lineStroke)
                    return@onDrawBehind
                }
                val progress = drawIn.value
                drawn.reset()
                measure.getSegment(0f, length * progress, drawn, true)
                drawPath(drawn, VeriPalette.Ink, alpha = 0.7f, style = lineStroke)
                val t = beat?.value ?: return@onDrawBehind
                if (progress < 1f) return@onDrawBehind
                val head = t * (1f + LIGHT_SPAN) * length
                light.reset()
                measure.getSegment((head - LIGHT_SPAN * length).coerceAtLeast(0f), head.coerceAtMost(length), light, true)
                drawPath(light, VeriPalette.Paper, alpha = 0.85f, style = lightStroke)
            }
        }
    )
}

/** Lime when linked, pinging with the beat like the dashboard's live pill; still orange when not paired. */
@Composable
private fun LinkedDot(isLinked: Boolean, beat: State<Float>?) {
    val color = if (isLinked) VeriPalette.Lime else SystemOrange
    Box(
        Modifier
            .size(8.dp)
            .drawBehind {
                val t = beat?.value
                if (t != null) {
                    val p = FastOutSlowInEasing.transform(t)
                    drawCircle(color, radius = size.minDimension / 2f * (1f + 2.2f * p), alpha = 0.5f * (1f - p))
                }
                drawCircle(color)
            }
    )
}
