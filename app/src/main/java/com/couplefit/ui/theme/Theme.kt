package com.couplefit.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Cobalt Bloom uses ink on bright fills and white on the deeper light-theme accents.
// Internal so the contrast tests can measure what each theme draws.
internal val DarkColorScheme = darkColorScheme(
    primary = VeriPalette.Paper,
    onPrimary = VeriPalette.Ink,
    primaryContainer = VeriPalette.SurfaceHigh,
    onPrimaryContainer = VeriPalette.Paper,
    secondary = VeriPalette.Magenta,
    onSecondary = VeriPalette.Ink,
    secondaryContainer = VeriPalette.SurfaceHigh,
    onSecondaryContainer = VeriPalette.Paper,
    tertiary = VeriPalette.Lavender,
    onTertiary = VeriPalette.Ink,
    tertiaryContainer = Color(0xFF34283A),
    onTertiaryContainer = VeriPalette.Lavender,
    background = VeriPalette.Canvas,
    onBackground = VeriPalette.Paper,
    surface = VeriPalette.Surface,
    onSurface = VeriPalette.Paper,
    surfaceVariant = VeriPalette.SurfaceHigh,
    onSurfaceVariant = VeriPalette.Muted, // Keep small labels readable across the brightest silk folds.
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF080F2B),
    surfaceContainerLow = Color(0xFF0C1434),
    surfaceContainer = VeriPalette.Surface,
    surfaceContainerHigh = VeriPalette.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF233462),
    inverseSurface = VeriPalette.Paper,
    inverseOnSurface = VeriPalette.Canvas,
    outline = Color(0x40FAF7EE),
    outlineVariant = VeriPalette.Hairline,
    error = SystemRedDark,
    onError = VeriPalette.Ink
)

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFF193683),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE5FF),
    onPrimaryContainer = Color(0xFF0D265D),
    secondary = VeriPalette.LightMagenta,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3DBE9),
    onSecondaryContainer = Color(0xFF5A0F38),
    tertiary = VeriPalette.LightJade,
    onTertiary = Color.White,
    background = VeriPalette.LightCanvas,
    onBackground = VeriPalette.LightInk,
    surface = Color(0xFFFFFCF6),
    onSurface = VeriPalette.LightInk,
    surfaceVariant = Color(0xFFE2E6F7),
    onSurfaceVariant = Color(0xFF39466C),
    surfaceTint = Color(0xFF193683),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9F9FF),
    surfaceContainer = Color(0xFFFFFEF6),
    surfaceContainerHigh = VeriPalette.LightMid,
    surfaceContainerHighest = Color(0xFFE4E9FC),
    outline = Color(0x40121212),
    outlineVariant = Color(0x22121212),
    error = SystemRedDeepLight,
    onError = Color.White
)

// Shared progress on the page. Dark gradient cards keep the bright signal in both modes.
internal val ColorScheme.sharedAccent: Color
    get() = if (background.luminance() > 0.5f) VeriPalette.LightLime else VeriPalette.Lime

@Composable
fun CoupleFitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            if (Build.VERSION.SDK_INT < 35) {
                @Suppress("DEPRECATION")
                window.statusBarColor = androidx.compose.ui.graphics.Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = androidx.compose.ui.graphics.Color.Transparent.toArgb()
            }
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    val adaptiveTypography = rememberAdaptiveTypography()
    val adaptiveHeroMetric = rememberAdaptiveHeroMetric()

    CompositionLocalProvider(
        LocalHeroMetricDisplay provides adaptiveHeroMetric
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = adaptiveTypography,
            shapes = Shapes,
            content = content
        )
    }
}
