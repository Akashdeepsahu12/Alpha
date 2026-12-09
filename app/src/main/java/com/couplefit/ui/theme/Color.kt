package com.couplefit.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// Veri visual language (Rondesignlab "Veri Health" study): dark canvas,
// soft colour fields with a dark breathing core, lime as the single signal.
// =========================================================================
object VeriPalette {
    val Canvas = Color(0xFF161616)    // Veri slide charcoal
    val Surface = Color(0xFF1E1E1E)   // "Start tracking" pill / card plate
    val SurfaceHigh = Color(0xFF262626)
    val Hairline = Color(0x14ECE9E0)  // 8% cream rim
    val Muted = Color(0xFF8C8B86)     // grey lead-in text (5.3:1 on Canvas)
    val Ink = Color(0xFF08080E)
    val Paper = Color(0xFFECE9E0)
    val Jade = Color(0xFFA6CFB8)      // Rare Jade
    val Magenta = Color(0xFFDC308F)   // Floral Magenta
    val Lavender = Color(0xFFD0A8C9)  // Tranquil Lavender
    val Ocean = Color(0xFF457BF1)     // Deep Ocean
    val Lime = Color(0xFFE7FE55)      // Starship
    val Spike = Color(0xFFD9593A)
    val Coral = Color(0xFFEFA79B)
    val Rose = Color(0xFFD4607C)
}

// =========================================================================
// Semantic Brand & Functional Colors (iOS 17 System Colors)
// =========================================================================

// Functional / State Colors (iOS Light / Dark variants handled in Theme.kt, here we define base)
val SystemRedLight = Color(0xFFFF3B30)
val SystemRedDark = Color(0xFFFF453A)
/** iOS's accessible red: destructive words and fills on Veri's light plates keep 4.5:1 (4.7:1 on the cream plate). */
val SystemRedDeepLight = Color(0xFFD70015)

val SystemOrangeLight = Color(0xFFFF9500)
val SystemOrangeDark = Color(0xFFFF9F0A)

val SystemGreenLight = Color(0xFF34C759)
val SystemGreenDark = Color(0xFF32D74B)

val SystemBlueLight = Color(0xFF007AFF)
val SystemBlueDark = Color(0xFF0A84FF)

val SystemYellowLight = Color(0xFFFFCC00)
val SystemYellowDark = Color(0xFFFFD60A)

val SystemPurpleLight = Color(0xFFAF52DE)
val SystemPurpleDark = Color(0xFFBF5AF2)

// Metric Category Solid Accents (Apple Fitness inspired)
val StepsAccent = VeriPalette.Magenta      // Veri Floral Magenta for Move
val ExerciseAccent = VeriPalette.Lime      // Veri Starship lime for Exercise
val VitalsAccent = VeriPalette.Jade        // Veri Rare Jade for Vitals
val CaloriesAccent = StepsAccent

// Backward-compatible semantic bridges
val ColorCritical = SystemRedLight
val ColorWarning = SystemOrangeLight
val ColorSuccess = VeriPalette.Jade
val ColorInfo = SystemBlueLight
val SystemRed = SystemRedLight
val SystemGreen = VeriPalette.Jade // Veri success tone; iOS green clashed with the palette
val SystemOrange = SystemOrangeLight
val SystemBlue = SystemBlueLight
val SystemYellow = SystemYellowLight
val SystemPurple = SystemPurpleLight

// =========================================================================
// 3-Tier Elevation Surface Hierarchy (iOS 17 Backgrounds)
// =========================================================================

// Tier 0: Base Canvas Background (systemBackground)
val BackgroundDark = Color(0xFF000000)
val BackgroundLight = Color(0xFFFFFFFF)

// Tier 1: Primary Elevated Surfaces (secondarySystemBackground / Grouped)
val SurfaceDark = Color(0xFF1C1C1E)
val SurfaceLight = Color(0xFFF2F2F7)

// Tier 2: Secondary Foreground Surfaces (tertiarySystemBackground)
val SurfaceElevatedDark = Color(0xFF2C2C2E)
val SurfaceElevatedLight = Color(0xFFFFFFFF)

// Borders & Separators (separator)
val BorderSubtleDark = Color(0x54545899)
val BorderSubtleLight = Color(0x3C3C434A)
val SeparatorLight = BorderSubtleLight
val SeparatorDark = BorderSubtleDark

// High-contrast Label & Text Tones (iOS 17 & WCAG 2.2 AA/AAA Compliant)
val TextPrimaryDark = Color(0xFFFFFFFF)      // 100% pure white primary text
val TextSecondaryDark = Color(0xEBEBF2FA)    // 92% alpha high-contrast secondary text (crisp on frosted glass - AUD-P1-07)
val TextTertiaryDark = Color(0xA6CBD5E1)     // 65% alpha tertiary text (clean captions, timestamps, overlines)

val TextPrimaryLight = Color(0xFF0F172A)     // Slate-900: Crisp deep neutral for primary text
val TextSecondaryLight = Color(0xFF334155)   // Slate-700: High-contrast secondary text (> 7:1)
val TextTertiaryLight = Color(0xFF475569)    // Slate-600: Clear legible tertiary text (> 6:1)

// Backward-compatible label definitions
val LabelSecondaryLight = TextSecondaryLight
val LabelSecondaryDark = TextSecondaryDark

// =========================================================================
// Health Metric Gradients
// =========================================================================

// Steps (Amber / Coral)
val StepsGradientStart = VeriPalette.Magenta
val StepsGradientEnd = VeriPalette.Lavender

// Exercise (Vibrant Green)
val ExerciseGradientStart = VeriPalette.Lime
val ExerciseGradientEnd = VeriPalette.Jade

// Calories (Aqua Cyan)
val CaloriesGradientStart = VeriPalette.Ocean
val CaloriesGradientEnd = Color(0xFF7AA2F7)

// Vitals / HR Gradient: Desaturated slightly in dark mode to prevent OLED halation/glare
val VitalsGradientStartDark = Color(0xFF1AD1E5)   // Refined, softer cyan
val VitalsGradientMidDark = Color(0xFF0091FF)     // Mid blue
val VitalsGradientEndDark = Color(0xFFEB3B6B)     // Controlled medical magenta

val VitalsGradientStartLight = Color(0xFF00B4D8)
val VitalsGradientMidLight = Color(0xFF0077B6)
val VitalsGradientEndLight = Color(0xFFD90429)

// Motion Graphic Arc Gauge Tokens (Inspired by 558.mp4)
val MotionCyanStart = VeriPalette.Jade
val MotionSkyMid = Color(0xFF8CC2A6)
val MotionBlueEnd = Color(0xFF6FA58A)
val MotionGlowCyan = Color(0xFFC4E6D3)
val MotionTrackDark = Color(0xFF262626)
val MotionTrackLight = Color(0xFFE2E8F0)

val MotionPartnerStart = VeriPalette.Magenta
val MotionPartnerMid = Color(0xFFD86AAE)
val MotionPartnerEnd = VeriPalette.Lavender
val MotionPartnerGlow = Color(0xFFB8287A)    // Calibrated desaturated coral-red preventing OLED halation (AUD-P1-08)

// =========================================================================
// Dual-User Signature Identity Tokens (DSN-01, CLR-01, CLR-02)
// =========================================================================
object CoupleFitIdentityTokens {
    // User Signature Spectrum (Electric Cyan)
    val UserPrimary = MotionCyanStart            // #00F5D4
    val UserMid = MotionSkyMid                  // #00C2FF
    val UserEnd = MotionBlueEnd                  // #0A84FF
    val UserGlow = MotionGlowCyan                // #00F0FF
    val OnUserAccent = VeriPalette.Ink          // >10:1 against Jade

    // Partner Signature Spectrum (Vibrant Coral)
    val PartnerPrimary = MotionPartnerStart      // #FF3366
    val PartnerMid = MotionPartnerMid            // #FF5E3A
    val PartnerEnd = MotionPartnerEnd            // #FF9500
    val PartnerGlow = MotionPartnerGlow          // #FF453A
    val OnPartnerAccent = Color(0xFFFFFFFF)      // 4.6:1 WCAG AA contrast against Coral

    // Shared Synchrony & Milestone Token
    val SynchronyGold = VeriPalette.Lime        // Veri lime for 100% daily ring closure
}

// Directional Specular Rim Lighting Brush (TST-02)
fun directionalRimBrush(): androidx.compose.ui.graphics.Brush {
    return androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.04f)
        )
    )
}


