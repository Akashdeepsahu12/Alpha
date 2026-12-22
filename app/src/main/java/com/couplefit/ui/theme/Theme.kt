package com.couplefit.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Veri: neutral greys only, so no Material purple tint leaks into sheets, chips or cards.
// Primary is Veri's cream "paper" pill with ink text (its "Start tracking" control); colour
// (jade, magenta, ocean, lime) is reserved for data, as in the Veri study.
// Internal so the contrast tests can measure what each theme draws.
internal val DarkColorScheme = darkColorScheme(
    primary = VeriPalette.Paper,
    onPrimary = VeriPalette.Ink,
    primaryContainer = VeriPalette.SurfaceHigh,
    onPrimaryContainer = VeriPalette.Paper,
    secondary = VeriPalette.Magenta,
    onSecondary = Color.White,
    secondaryContainer = VeriPalette.SurfaceHigh,  // tonal buttons/chips read as Veri charcoal pills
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
    onSurfaceVariant = Color(0xFFC4C6CC), // Keep small labels readable across the brightest silk folds.
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF101010),
    surfaceContainerLow = Color(0xFF1A1A1A),
    surfaceContainer = VeriPalette.Surface,
    surfaceContainerHigh = VeriPalette.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF2E2E2E),
    inverseSurface = VeriPalette.Paper,
    inverseOnSurface = VeriPalette.Canvas,
    outline = Color(0x40ECE9E0),
    outlineVariant = VeriPalette.Hairline,
    error = SystemRedDark,
    onError = TextPrimaryDark
)

internal val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2F6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E8DB),
    onPrimaryContainer = Color(0xFF173A2A),
    secondary = VeriPalette.Magenta,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3DBE9),
    onSecondaryContainer = Color(0xFF5A0F38),
    tertiary = Color(0xFF7A4F73),
    onTertiary = Color.White,
    background = VeriPalette.Paper,
    onBackground = VeriPalette.Canvas,
    surface = Color(0xFFF4F2EC),
    onSurface = VeriPalette.Canvas,
    surfaceVariant = Color(0xFFE2DFD6),
    onSurfaceVariant = Color(0xFF45433E),
    surfaceTint = Color(0xFF2F6B4F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F5F0),
    surfaceContainer = Color(0xFFF1EFE9),
    surfaceContainerHigh = Color(0xFFEBE9E2),
    surfaceContainerHighest = Color(0xFFE5E2DA),
    outline = Color(0x40121212),
    outlineVariant = Color(0x22121212),
    error = SystemRedLight,
    onError = Color.White
)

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
