package com.couplefit.ui.navigation

import androidx.annotation.RawRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.components.AmbientVideoBackground
import com.couplefit.ui.components.AmbientVideoRegistry
import com.couplefit.ui.glass.GlassEffectStyle
import com.couplefit.ui.glass.LocalAppBackdrop
import com.couplefit.ui.glass.LocalLiquidGlassEnabled
import com.couplefit.ui.glass.expoGlassEffect
import com.couplefit.ui.glass.isGlassSupported
import com.couplefit.ui.glass.layerBackdrop
import com.couplefit.ui.glass.rememberLayerBackdrop
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.glassDock
import com.couplefit.ui.theme.iosMomentumClickable

/**
 * Adaptive navigation container in the Veri language.
 *
 * - Compact (<600dp): a floating charcoal pill dock over full-bleed content. The active tab wears the
 *   cream capsule of Veri's "Start tracking (+)" control and slides between tabs on a spring with a
 *   slight stretch-and-squash, with a haptic tick on every change.
 * - Medium/Expanded (≥600dp): a charcoal NavigationRail with the same cream indicator.
 *
 * The compact dock samples only the screen behind it, keeping tab icons and labels sharp.
 */
@Composable
fun CoupleFitNavigationSuite(
    windowSizeClass: WindowSizeClass,
    selectedDestination: TopLevelDestination,
    onDestinationSelected: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    @RawRes ambientVideoResId: Int = AmbientVideoRegistry.defaultAsset.resId,
    includeVideoBackground: Boolean = false,
    liquidGlassEnabled: Boolean = true,
    glassEffectStyle: GlassEffectStyle = GlassEffectStyle.Regular,
    isInteractive: Boolean = true,
    glassTintColor: Color? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val isCompact = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact
    val haptic = LocalHapticFeedback.current
    val destinations = TopLevelDestination.allDestinations
    val selectedIndex = destinations.indexOf(selectedDestination).coerceAtLeast(0)
    val pillShape = RoundedCornerShape(percent = 50)

    // Dock tabs tick through iosMomentumClickable; the rail items need their own tick.
    val select: (TopLevelDestination) -> Unit = { destination -> onDestinationSelected(destination) }

    Box(modifier = modifier.fillMaxSize()) {
        if (includeVideoBackground) {
            AmbientVideoBackground(modifier = Modifier.fillMaxSize(), videoResId = ambientVideoResId, reduceMotion = reduceMotion)
        }

        if (isCompact) {
            val useGlass = liquidGlassEnabled && LocalLiquidGlassEnabled.current &&
                glassEffectStyle != GlassEffectStyle.None && isGlassSupported()
            val backdrop = if (useGlass) rememberLayerBackdrop() else null
            Box(modifier = Modifier.fillMaxSize().then(
                if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier
            )) {
                content(PaddingValues(bottom = 96.dp))
            }

            // Status-bar scrim: scrolled content fades out under the clock instead of colliding with it.
            val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
                .asPaddingValues().calculateTopPadding()
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusTop + 18.dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                            0.6f to MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
                            1f to Color.Transparent
                        )
                    )
            )

            CompositionLocalProvider(LocalAppBackdrop provides backdrop) {
                val dock = if (backdrop != null) {
                    Modifier.expoGlassEffect(
                        shape = pillShape,
                        glassEffectStyle = glassEffectStyle,
                        isInteractive = isInteractive,
                        tintColor = glassTintColor ?: MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
                        reduceMotion = reduceMotion
                    )
                } else {
                    Modifier.glassDock(shape = pillShape)
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .navigationBarsPadding()
                        .height(68.dp)
                        .then(dock)
                        .padding(6.dp)
                ) {
                    val tabWidth = maxWidth / destinations.size
                    val animatedIndex by animateFloatAsState(
                        targetValue = selectedIndex.toFloat(),
                        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 380f),
                        label = "dockIndex"
                    )
                    // Lag between target and spring drives the capsule's stretch while it travels.
                    val lag = if (reduceMotion) 0f else kotlin.math.abs(selectedIndex - animatedIndex).coerceIn(0f, 1f)

                    Box(
                        modifier = Modifier
                            .width(tabWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                translationX = (tabWidth * animatedIndex).toPx()
                                scaleX = 1f + lag * 0.22f
                                scaleY = 1f - lag * 0.10f
                            }
                            .padding(horizontal = 3.dp)
                            .clip(pillShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        destinations.forEachIndexed { index, destination ->
                            DockTab(
                                destination = destination,
                                isSelected = index == selectedIndex,
                                reduceMotion = reduceMotion,
                                onClick = { select(destination) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier
                        .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                        .width(84.dp)
                        .fillMaxHeight()
                        .glassDock(shape = RoundedCornerShape(32.dp)),
                    containerColor = Color.Transparent,
                    header = { Spacer(modifier = Modifier.height(16.dp)) }
                ) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = MaterialTheme.colorScheme.primary
                    )
                    destinations.forEach { destination ->
                        val isSelected = destination == selectedDestination
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { CoupleFitHaptics.performSubtleTick(null, haptic); select(destination) },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = destination.contentDescription
                                )
                            },
                            label = { Text(text = destination.label) },
                            colors = railColors
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    content(PaddingValues(0.dp))
                }
            }
        }
    }
}

@Composable
private fun DockTab(
    destination: TopLevelDestination,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reduceMotion) snap() else tween(180),
        label = "tabTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected && !reduceMotion) 1.08f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "tabScale"
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(percent = 50))
            .iosMomentumClickable(
                pressedScale = if (reduceMotion) 1f else 0.92f,
                pressedAlpha = if (reduceMotion) 1f else 0.85f,
                onClick = onClick
            )
            .semantics {
                role = Role.Tab
                selected = isSelected
                contentDescription = destination.contentDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { scaleX = iconScale; scaleY = iconScale }
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = destination.label, color = tint, fontSize = 11.sp, maxLines = 1)
    }
}
