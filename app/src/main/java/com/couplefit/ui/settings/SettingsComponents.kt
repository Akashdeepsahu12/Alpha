package com.couplefit.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.couplefit.ui.components.AnimatedCheckIcon
import com.couplefit.ui.components.AnimatedChevronRightIcon
import com.couplefit.ui.components.AppleSwitch
import com.couplefit.ui.theme.AnimationTokens
import com.couplefit.ui.theme.AppSpacing
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.SystemRed
import com.couplefit.ui.theme.SystemRedDeepLight
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.veriPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

// Settings building blocks in the Veri language (Phase 84): plates, icon-tile rows, pills, the copy chip
// and the sharing meter. Every motion here comes from the AnimationTokens springs and stops under reduce motion.

private val TileSize = 36.dp
private val RowMinHeight = 56.dp

/** Dividers start where row text starts: row padding + tile + gap. */
private val DividerInset = AppSpacing.md + TileSize + AppSpacing.sm

/** How long the couple-ID chip says "Copied" before it reads "Copy" again. */
private const val COPY_CONFIRM_MS = 1600L

/** [AnimationTokens.SpringPhysical] for any value type (colours, offsets): settles without bounce. */
internal fun <T> physicalSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
    dampingRatio = AnimationTokens.SpringPhysical.dampingRatio,
    stiffness = AnimationTokens.SpringPhysical.stiffness,
    visibilityThreshold = visibilityThreshold
)

/** [AnimationTokens.SpringResponsive] for any value type: a small, quick rebound. */
internal fun <T> responsiveSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
    dampingRatio = AnimationTokens.SpringResponsive.dampingRatio,
    stiffness = AnimationTokens.SpringResponsive.stiffness,
    visibilityThreshold = visibilityThreshold
)

/** [AnimationTokens.SpringNavigation] for any value type: the slide, fade and resize between Settings tabs. */
internal fun <T> navigationSpring(visibilityThreshold: T? = null): SpringSpec<T> = spring(
    dampingRatio = AnimationTokens.SpringNavigation.dampingRatio,
    stiffness = AnimationTokens.SpringNavigation.stiffness,
    visibilityThreshold = visibilityThreshold
)

/** A light scheme has a page brighter than mid-grey. */
private fun ColorScheme.isLight(): Boolean = background.luminance() > 0.5f

/**
 * Destructive words, outlines and dots on a plate (Unlink, the danger-zone and delete-account dots): the theme's
 * red in dark; in light the deeper [SystemRedDeepLight], since iOS red on the cream plate is only 3.1:1.
 */
internal fun dangerContentColor(scheme: ColorScheme): Color = if (scheme.isLight()) SystemRedDeepLight else scheme.error

/** The Delete button's fill: SystemRed under Ink words in dark; the deeper red under white words in light. */
internal fun dangerFillColor(scheme: ColorScheme): Color = if (scheme.isLight()) SystemRedDeepLight else SystemRed

/** The Delete button's words, on [dangerFillColor]: the theme's on-primary (Ink in dark, white in light). */
internal fun onDangerFillColor(scheme: ColorScheme): Color = scheme.onPrimary

/** A switch's track while off: half the text colour, so the track keeps 3:1 against the plate in both themes. */
internal fun switchOffTrack(scheme: ColorScheme): Color = scheme.onSurface.copy(alpha = 0.5f)

/**
 * A spring kick each time [key] changes after the first composition. With SpringResponsive (damping 0.68,
 * stiffness 1500) the value peaks near `1 + kick × 0.012` about 30 ms in and settles back to 1. Reduce motion
 * keeps it at 1.
 * Read the result inside a graphics layer so the pop never recomposes.
 */
@Composable
internal fun rememberPop(key: Boolean, reduceMotion: Boolean, kick: Float): Animatable<Float, AnimationVector1D> {
    val pop = remember { Animatable(1f) }
    val latestKey by rememberUpdatedState(key)
    val still by rememberUpdatedState(reduceMotion)
    LaunchedEffect(pop) {
        snapshotFlow { latestKey }.drop(1).collectLatest {
            if (still) pop.snapTo(1f) else pop.animateTo(1f, AnimationTokens.SpringResponsive, initialVelocity = kick)
        }
    }
    return pop
}

/** A Veri plate: charcoal fill, hairline rim, card radius, with an optional heading inside the top. */
@Composable
fun SettingsPlate(
    modifier: Modifier = Modifier,
    label: String? = null,
    labelDot: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(vertical = AppSpacing.xxs)
    ) {
        if (label != null) {
            Row(
                modifier = Modifier
                    .padding(start = AppSpacing.md, end = AppSpacing.md, top = AppSpacing.sm, bottom = AppSpacing.xxs)
                    .semantics { heading() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                if (labelDot != null) Box(Modifier.size(8.dp).background(labelDot, CircleShape))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        content()
    }
}

/** 36 dp tile with an ink glyph on a Veri accent; dims when [active] is false and pops when it changes. */
@Composable
fun SettingsIconTile(icon: ImageVector, accent: Color, active: Boolean = true, reduceMotion: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        targetValue = if (active) accent else scheme.surfaceContainerHigh,
        animationSpec = if (reduceMotion) snap() else physicalSpring(),
        label = "tileFill"
    )
    val glyph by animateColorAsState(
        targetValue = if (active) VeriPalette.Ink else scheme.onSurfaceVariant,
        animationSpec = if (reduceMotion) snap() else physicalSpring(),
        label = "tileGlyph"
    )
    val pop = rememberPop(active, reduceMotion, kick = 7.5f)
    Box(
        modifier = Modifier
            .size(TileSize)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .background(fill, MaterialTheme.shapes.small),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = glyph, modifier = Modifier.size(20.dp))
    }
}

/** A settings row: tile (or [leading]), title and subtitle, then [trailing]. Clickable when [onClick] is set. */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = VeriPalette.Jade,
    subtitle: String? = null,
    titleColor: Color = Color.Unspecified,
    subtitleFontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    reduceMotion: Boolean = false
) {
    val interaction = if (onClick != null) {
        Modifier.veriPress(onClickLabel ?: title, reduceMotion, pressedScale = 0.98f, onClick = onClick)
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    SettingsRowLayout(
        modifier = modifier.then(interaction),
        icon = icon, accent = accent, active = true, reduceMotion = reduceMotion,
        title = title, subtitle = subtitle, titleColor = titleColor, subtitleFontFamily = subtitleFontFamily,
        leading = leading, trailing = trailing
    )
}

/**
 * A switch row that is one TalkBack stop: the whole row toggles (role Switch, On/Off), and the inner
 * [AppleSwitch] is touch-only. [onCheckedChangeWithOrigin] gets the switch's window centre, for the theme reveal.
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = VeriPalette.Jade,
    subtitle: String? = null,
    enabled: Boolean = true,
    reduceMotion: Boolean = false,
    onCheckedChangeWithOrigin: ((Boolean, Offset) -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val change: (Boolean) -> Unit = { value ->
        if (onCheckedChangeWithOrigin != null) onCheckedChangeWithOrigin(value, origin) else onCheckedChange(value)
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.98f else 1f,
        animationSpec = AnimationTokens.SpringResponsive,
        label = "switchRowPress"
    )
    SettingsRowLayout(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { value -> CoupleFitHaptics.performClick(context); change(value) }
            ),
        icon = icon, accent = accent, active = checked, reduceMotion = reduceMotion,
        title = title, subtitle = subtitle, titleColor = Color.Unspecified, leading = null,
        trailing = {
            Box(
                Modifier
                    .clearAndSetSemantics {}
                    .onGloballyPositioned { origin = it.boundsInWindow().center }
            ) {
                AppleSwitch(
                    checked = checked,
                    onCheckedChange = change,
                    enabled = enabled,
                    onColor = VeriPalette.Jade,
                    offColor = switchOffTrack(MaterialTheme.colorScheme)
                )
            }
        }
    )
}

@Composable
private fun SettingsRowLayout(
    modifier: Modifier,
    icon: ImageVector?,
    accent: Color,
    active: Boolean,
    reduceMotion: Boolean,
    title: String,
    subtitle: String?,
    titleColor: Color,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    subtitleFontFamily: androidx.compose.ui.text.font.FontFamily? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
    ) {
        when {
            leading != null -> leading()
            icon != null -> SettingsIconTile(icon, accent, active, reduceMotion)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = titleColor.takeOrElse { MaterialTheme.colorScheme.onSurface }
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = subtitleFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

/** Hairline between rows of one plate, inset to the row text. */
@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = DividerInset),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/** Decorative chevron for rows that open something; the row itself carries the role and label. */
@Composable
fun SettingsChevron(reduceMotion: Boolean = false) {
    AnimatedChevronRightIcon(
        modifier = Modifier.size(16.dp),
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        reduceMotion = reduceMotion,
        contentDescription = null
    )
}

/** Status pill: a [color] dot and tint; the words stay in the readable text colour in both themes. */
@Composable
fun StatusPill(text: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** "Saved" confirmation that drops in after a change and is announced politely. */
@Composable
fun SavedPill(visible: Boolean, reduceMotion: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            if (visible) contentDescription = "Saved"
        }
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (reduceMotion) EnterTransition.None else {
                slideInVertically(responsiveSpring(IntOffset.VisibilityThreshold)) { -it / 2 } +
                    fadeIn(physicalSpring()) +
                    scaleIn(responsiveSpring(), initialScale = 0.9f)
            },
            exit = if (reduceMotion) ExitTransition.None else {
                slideOutVertically(physicalSpring(IntOffset.VisibilityThreshold)) { -it / 2 } + fadeOut(physicalSpring())
            }
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)
            ) {
                Box(Modifier.size(8.dp).background(VeriPalette.Lime, CircleShape))
                Text("Saved", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** "Copy" chip for the couple ID; turns into a tick and "Copied" for a moment after a tap. */
@Composable
fun CopyChip(onCopy: () -> Unit, reduceMotion: Boolean = false) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPY_CONFIRM_MS)
            copied = false
        }
    }
    Box(
        modifier = Modifier
            .veriPress("Copy couple ID", reduceMotion) { onCopy(); copied = true }
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = AppSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(physicalSpring()) + scaleIn(responsiveSpring(), initialScale = 0.8f)) togetherWith
                        fadeOut(physicalSpring())
                }
            },
            label = "copyChip"
        ) { done ->
            if (done) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.xxs)
                ) {
                    AnimatedCheckIcon(
                        modifier = Modifier.size(14.dp),
                        tint = VeriPalette.Jade,
                        reduceMotion = reduceMotion,
                        contentDescription = null
                    )
                    Text("Copied", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            } else {
                Text("Copy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * "N of M shared" with one pip per metric. The count rolls up when it grows and down when it shrinks;
 * a pip pops and fills when its metric changes. TalkBack reads one sentence naming the partner.
 */
@Composable
fun ShareMeter(flags: List<Boolean>, accents: List<Color>, partnerName: String, reduceMotion: Boolean = false) {
    val count = flags.count { it }
    val total = flags.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
            .clearAndSetSemantics { contentDescription = "$count of $total metrics shared with $partnerName" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    val up = targetState > initialState
                    val offset = responsiveSpring(IntOffset.VisibilityThreshold)
                    (slideInVertically(offset) { if (up) it else -it } + fadeIn(physicalSpring())) togetherWith
                        (slideOutVertically(offset) { if (up) -it else it } + fadeOut(physicalSpring())) using
                        SizeTransform(clip = true)
                }
            },
            label = "shareCount"
        ) { n ->
            Text(
                text = "$n",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = " of $total shared",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs), verticalAlignment = Alignment.CenterVertically) {
            flags.forEachIndexed { i, on -> SharePip(on, accents.getOrElse(i) { VeriPalette.Jade }, reduceMotion) }
        }
    }
}

/** One meter slot: an empty ring when the metric is private, its accent when shared. */
@Composable
private fun SharePip(on: Boolean, accent: Color, reduceMotion: Boolean) {
    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    val fill = animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else AnimationTokens.SpringPhysical,
        label = "pipFill"
    )
    val pop = rememberPop(on, reduceMotion, kick = 15f)
    Box(
        Modifier
            .size(10.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .drawWithCache {
                val strokeWidth = 1.5.dp.toPx()
                val stroke = Stroke(strokeWidth)
                onDrawBehind {
                    val f = fill.value.coerceIn(0f, 1f)
                    drawCircle(ring, radius = size.minDimension / 2f - strokeWidth / 2f, alpha = 1f - f, style = stroke)
                    drawCircle(accent, alpha = f)
                }
            }
    )
}
