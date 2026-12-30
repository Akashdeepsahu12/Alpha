package com.couplefit.ui.theme

import androidx.compose.ui.graphics.Color

// Cobalt Bloom. Bright identity colors also appear on dark cards in light mode.
object VeriPalette {
    val Canvas = Color(0xFF050A21)
    val CobaltMid = Color(0xFF102565)
    val CobaltBright = Color(0xFF254FB0)
    val Surface = Color(0xFF101938)
    val SurfaceHigh = Color(0xFF19274C)
    val Hairline = Color(0x14FAF7EE)
    val Muted = Color(0xFFD6DFF8)
    val Ink = Color(0xFF090E29)
    val Paper = Color(0xFFFAF7EE)
    val Jade = Color(0xFF78E1BD)
    val Magenta = Color(0xFFFF78BC)
    val Lavender = Color(0xFFBD88FF)
    val Ocean = Color(0xFF497FFF)
    val Lime = Color(0xFFE3FF56)
    val Spike = Color(0xFFFA693B)
    val Coral = Color(0xFFFF9873)
    val Rose = Color(0xFFF03789)

    val LightCanvas = Color(0xFFFFFAF1)
    val LightMid = Color(0xFFF0F1FC)
    val LightBlue = Color(0xFFC4D4FF)
    val LightInk = Color(0xFF0B1337)
    val LightJade = Color(0xFF006B52)
    val LightMagenta = Color(0xFFB41066)
    val LightLime = Color(0xFF506407)

    val AuraCore = Color(0xFF080A1D)
    val JadeStart = Color(0xFF71DFB3)
    val JadeEnd = Color(0xFF28BBA1)
    val BerryStart = Color(0xFFED73C0)
    val WelcomePink = Color(0xFFED238B)
    val WelcomeViolet = Color(0xFFC192F9)
    val HeartStart = Color(0xFFED3169)
    val HeartEnd = Color(0xFFB50F88)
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
val StepsAccent = VeriPalette.Magenta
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
val MotionSkyMid = VeriPalette.JadeStart
val MotionBlueEnd = VeriPalette.JadeEnd
val MotionGlowCyan = Color(0xFFB4F5DE)
val MotionTrackDark = VeriPalette.SurfaceHigh
val MotionTrackLight = Color(0xFFE2E8F0)

val MotionPartnerStart = VeriPalette.Magenta
val MotionPartnerMid = VeriPalette.BerryStart
val MotionPartnerEnd = VeriPalette.Lavender
val MotionPartnerGlow = VeriPalette.WelcomePink

// =========================================================================
// Dual-User Signature Identity Tokens (DSN-01, CLR-01, CLR-02)
// =========================================================================
object CoupleFitIdentityTokens {
    val UserPrimary = MotionCyanStart
    val UserMid = MotionSkyMid
    val UserEnd = MotionBlueEnd
    val UserGlow = MotionGlowCyan
    val OnUserAccent = VeriPalette.Ink

    val PartnerPrimary = MotionPartnerStart
    val PartnerMid = MotionPartnerMid
    val PartnerEnd = MotionPartnerEnd
    val PartnerGlow = MotionPartnerGlow
    val OnPartnerAccent = VeriPalette.Ink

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


