package com.couplefit.ui.veri

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.SystemRedDark
import com.couplefit.ui.theme.VeriPalette

/** Display name shown everywhere the brand appears. */
const val APP_DISPLAY_NAME = "Alpha"

/** Wraps a click action with a light haptic click, for Material buttons that have no press hook. */
@Composable
fun veriHaptic(action: () -> Unit): () -> Unit {
    val context = LocalContext.current
    return { CoupleFitHaptics.performClick(context); action() }
}

/** The Alpha app mark: Veri's cream squircle with the lowercase wordmark set in Helvetica Neue. */
@Composable
fun AlphaMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f))
            .background(VeriPalette.Paper),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "alpha",
            color = Color(0xFF1B1B1B),
            fontSize = (size.value * 0.27f).sp,
            letterSpacing = (-0.02 * size.value * 0.27f).sp
        )
    }
}

/** The grey of [VeriLeadTitle]'s lead word: the theme's secondary text (Muted in dark), readable on either page. */
internal fun leadTitleLeadColor(scheme: ColorScheme): Color = scheme.onSurfaceVariant

/** Grey lead-in that runs into cream text, the Veri headline device ("We need to … Veri cannot be…"). */
@Composable
fun VeriLeadTitle(lead: String, main: String, modifier: Modifier = Modifier, size: Int = 28, align: TextAlign = TextAlign.Start) {
    Text(
        text = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = leadTitleLeadColor(MaterialTheme.colorScheme))); append(lead); pop()
            if (lead.isNotEmpty()) append(" ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.onBackground)); append(main); pop()
        },
        fontSize = size.sp,
        lineHeight = (size * 1.18f).sp,
        letterSpacing = (-0.01 * size).sp,
        textAlign = align,
        modifier = modifier
    )
}

/** "[ Label ]" bracket caption used on every Veri poster. */
@Composable
fun VeriBracket(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text = "[ $text ]", color = color, fontSize = 13.sp, modifier = modifier)
}

/** The ". . . .. .... ." rhythm dots that divide Veri sections; the brightest dot pulses slowly. */
@Composable
fun VeriRhythmDots(modifier: Modifier = Modifier, reduceMotion: Boolean = false) {
    val gaps = listOf(10, 8, 8, 4, 8, 4, 4, 4, 8)
    val pulse by if (reduceMotion) androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    else rememberInfiniteTransition(label = "dots").animateFloat(0.35f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "dotPulse")
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        gaps.forEachIndexed { i, g ->
            Box(
                Modifier
                    .size(3.dp)
                    .alpha(if (i == 5) pulse else 0.85f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground)
            )
            if (i < gaps.lastIndex) Spacer(Modifier.width(g.dp))
        }
    }
}

/**
 * Veri's "Start tracking (+)" control: a charcoal pill with a cream disc carrying the icon.
 * [filled] flips it to a cream pill with ink text for the single primary action on a screen.
 */
@Composable
fun VeriPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    filled: Boolean = false,
    icon: ImageVector? = Icons.Filled.Add,
    reduceMotion: Boolean = false
) {
    val bg = if (filled) VeriPalette.Paper else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (filled) VeriPalette.Ink else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (filled) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, shape)
            .then(if (enabled && !loading) Modifier.veriPress(onClickLabel = text, reduceMotion = reduceMotion, onClick = onClick) else Modifier)
            .padding(start = 26.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = text, color = fg, fontSize = 16.sp, modifier = Modifier.weight(1f, fill = false).padding(end = 14.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (filled) VeriPalette.Ink else VeriPalette.Paper),
            contentAlignment = Alignment.Center
        ) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = if (filled) VeriPalette.Paper else VeriPalette.Ink
                )
                icon != null -> Icon(icon, contentDescription = null, tint = if (filled) VeriPalette.Paper else VeriPalette.Ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Quiet text action: muted copy with a cream underline word, sized to a 48dp touch target. */
@Composable
fun VeriTextAction(lead: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(percent = 50))
            .veriPress(onClickLabel = action, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = androidx.compose.ui.text.buildAnnotatedString {
                pushStyle(androidx.compose.ui.text.SpanStyle(color = VeriPalette.Muted)); append(lead); pop()
                if (lead.isNotEmpty()) append(" ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.onBackground, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)); append(action); pop()
            },
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Error card for the pairing flow. Maps backend failures to what the person can actually do;
 * it never suggests loosening security rules.
 */
@Composable
fun PairingErrorCard(error: String, modifier: Modifier = Modifier) {
    val lower = error.lowercase()
    val (title, body) = when {
        "permission_denied" in lower || "insufficient permissions" in lower ->
            "Pairing was refused" to "The server rejected this request. Check that the code is right and that neither of you is already paired, then try again."
        "not_found" in lower || "not found" in lower || "unavailable" in lower || "deadline" in lower || "timed out" in lower ->
            "Pairing service unavailable" to "We couldn't reach the pairing service. Check your connection and try again in a moment."
        "has not been used" in lower || "is disabled" in lower ->
            "Database not set up" to "This project's Cloud Firestore database hasn't been created yet, so pairing can't work until it is."
        else -> "Something went wrong" to error
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(SystemRedDark.copy(alpha = 0.10f))
            .border(1.dp, SystemRedDark.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(18.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive } // TalkBack announces the failure as it appears
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/**
 * A Veri notice: charcoal plate, an accent dot, one sentence of context and a cream pill action.
 * Used for setup prompts (Health Connect missing, permissions) instead of Material alert cards.
 */
@Composable
fun VeriNoticeCard(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = VeriPalette.Lime,
    reduceMotion: Boolean = false
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, VeriPalette.Hairline, shape)
            .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(body, color = VeriPalette.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(VeriPalette.Paper)
                .veriPress(onClickLabel = actionLabel, reduceMotion = reduceMotion, onClick = onAction)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(actionLabel, color = VeriPalette.Ink, fontSize = 14.sp)
        }
    }
}

/** [VeriSegmented]'s sliding capsule: the theme's text colour (cream in dark, charcoal in light), so it shows on either track. */
internal fun segmentCapsuleColor(scheme: ColorScheme): Color = scheme.onSurface

/** The selected option's label: Ink on a light capsule, Paper on a dark one. */
internal fun segmentSelectedLabelColor(scheme: ColorScheme): Color =
    if (segmentCapsuleColor(scheme).luminance() > 0.5f) VeriPalette.Ink else VeriPalette.Paper

/** The rim around [VeriSegmented]'s track: the plates' hairline (8 % cream in dark, 13 % ink in light). */
internal fun segmentRimColor(scheme: ColorScheme): Color = scheme.outlineVariant

/**
 * Veri segmented control: a pill track with the dock's capsule (cream in dark, charcoal in light) sliding to
 * the selected option on a spring, stretching slightly while it travels. Haptic tick on change.
 */
@Composable
fun VeriSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false
) {
    val shape = RoundedCornerShape(percent = 50)
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(1.dp, segmentRimColor(scheme), shape)
            .padding(4.dp)
    ) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        // A selection outside the options (such as -1) means none: the capsule fades out instead of
        // sliding past the edge, and returns when a real selection comes back.
        val hasSelection = selected in options.indices
        val target = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))
        val index by androidx.compose.animation.core.animateFloatAsState(
            target.toFloat(),
            if (reduceMotion) androidx.compose.animation.core.snap()
            else androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 380f),
            label = "segment"
        )
        val capsule by androidx.compose.animation.core.animateFloatAsState(
            if (hasSelection) 1f else 0f,
            if (reduceMotion) androidx.compose.animation.core.snap()
            else com.couplefit.ui.theme.AnimationTokens.SpringPhysical,
            label = "segmentCapsule"
        )
        val lag = if (reduceMotion) 0f else kotlin.math.abs(target - index).coerceIn(0f, 1f)
        Box(
            Modifier
                .width(segment)
                .fillMaxHeight()
                .graphicsLayer {
                    alpha = capsule
                    translationX = (segment * index).toPx()
                    scaleX = 1f + lag * 0.18f
                    scaleY = 1f - lag * 0.08f
                }
                .clip(shape)
                .background(segmentCapsuleColor(scheme))
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val isOn = i == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .veriPress(onClickLabel = label, reduceMotion = reduceMotion) { if (!isOn) onSelect(i) }
                        .semantics {
                            role = androidx.compose.ui.semantics.Role.Tab
                            this.selected = isOn
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (isOn) segmentSelectedLabelColor(scheme) else scheme.onSurface,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Veri's round "←" chip from the day selector, used as the back control on full-screen steps. */
@Composable
fun VeriBackChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .veriPress(onClickLabel = "Back", onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}
