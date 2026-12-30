package com.couplefit.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.couplefit.ui.settings.dangerContentColor
import com.couplefit.ui.settings.dangerFillColor
import com.couplefit.ui.settings.onDangerFillColor
import com.couplefit.ui.settings.switchOffTrack
import com.couplefit.ui.theme.*
import com.couplefit.ui.veri.leadTitleLeadColor
import com.couplefit.ui.veri.segmentCapsuleColor
import com.couplefit.ui.veri.segmentRimColor
import com.couplefit.ui.veri.segmentSelectedLabelColor
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Deterministic Test Suite verifying WCAG 2.2 Level AA / AAA text contrast ratios
 * for all semantic tokens in [Color.kt] across dark and light palettes (Phase 60: TXT-01, TXT-02).
 */
class TextColorContrastTest {

    private fun linearizeComponent(c: Float): Double {
        return if (c <= 0.04045f) {
            c / 12.92
        } else {
            ((c + 0.055) / 1.055).pow(2.4)
        }
    }

    private fun calculateRelativeLuminance(color: Color): Double {
        val r = linearizeComponent(color.red)
        val g = linearizeComponent(color.green)
        val b = linearizeComponent(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * Blends a foreground color with alpha onto an opaque background color.
     */
    private fun compositeOver(fg: Color, bg: Color): Color {
        val alpha = fg.alpha
        val r = fg.red * alpha + bg.red * (1f - alpha)
        val g = fg.green * alpha + bg.green * (1f - alpha)
        val b = fg.blue * alpha + bg.blue * (1f - alpha)
        return Color(r, g, b, 1f)
    }

    private fun calculateContrastRatio(fg: Color, bg: Color): Double {
        val effectiveFg = if (fg.alpha < 1f) compositeOver(fg, bg) else fg
        val l1 = calculateRelativeLuminance(effectiveFg)
        val l2 = calculateRelativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `dark mode primary text exceeds 12 to 1 contrast on dark surface`() {
        val contrast = calculateContrastRatio(TextPrimaryDark, SurfaceDark)
        assertTrue("Dark primary text contrast was $contrast, expected >= 12.0", contrast >= 12.0)
    }

    @Test
    fun `dark mode secondary text exceeds 7 to 1 contrast on dark surface`() {
        val contrast = calculateContrastRatio(TextSecondaryDark, SurfaceDark)
        assertTrue("Dark secondary text contrast was $contrast, expected >= 7.0 (WCAG AAA)", contrast >= 7.0)
    }

    @Test
    fun `dark mode tertiary text exceeds 4_5 to 1 contrast on dark surface`() {
        val contrast = calculateContrastRatio(TextTertiaryDark, SurfaceDark)
        assertTrue("Dark tertiary text contrast was $contrast, expected >= 4.5 (WCAG AA)", contrast >= 4.5)
    }

    @Test
    fun `light mode primary text exceeds 12 to 1 contrast on light surface`() {
        val contrast = calculateContrastRatio(TextPrimaryLight, SurfaceLight)
        assertTrue("Light primary text contrast was $contrast, expected >= 12.0", contrast >= 12.0)
    }

    @Test
    fun `light mode secondary text exceeds 7 to 1 contrast on light surface`() {
        val contrast = calculateContrastRatio(TextSecondaryLight, SurfaceLight)
        assertTrue("Light secondary text contrast was $contrast, expected >= 7.0 (WCAG AAA)", contrast >= 7.0)
    }

    @Test
    fun `light mode tertiary text exceeds 4_5 to 1 contrast on light surface`() {
        val contrast = calculateContrastRatio(TextTertiaryLight, SurfaceLight)
        assertTrue("Light tertiary text contrast was $contrast, expected >= 4.5 (WCAG AA)", contrast >= 4.5)
    }

    @Test
    fun `user identity tokens satisfy WCAG contrast on accents`() {
        val userContrast = calculateContrastRatio(CoupleFitIdentityTokens.OnUserAccent, CoupleFitIdentityTokens.UserPrimary)
        assertTrue("User identity text contrast was $userContrast, expected >= 7.0 (WCAG AAA)", userContrast >= 7.0)

        val partnerContrast = calculateContrastRatio(CoupleFitIdentityTokens.OnPartnerAccent, CoupleFitIdentityTokens.PartnerPrimary)
        assertTrue("Partner identity text contrast was $partnerContrast, expected >= 3.0 (WCAG AA Large/Bold)", partnerContrast >= 3.0)
    }

    @Test
    fun `Cobalt Bloom controls and hero stay readable in both themes`() {
        for ((name, scheme) in themes) {
            val crest = if (scheme == DarkColorScheme) VeriPalette.CobaltBright else VeriPalette.LightBlue
            for ((text, fill) in listOf(
                scheme.onPrimary to scheme.primary,
                scheme.onSecondary to scheme.secondary,
                scheme.onTertiary to scheme.tertiary,
                scheme.onBackground to crest,
                scheme.onSurfaceVariant to crest
            )) {
                val ratio = calculateContrastRatio(text, fill)
                assertTrue("$name $text on $fill was $ratio", ratio >= 4.5)
            }
            assertTrue("$name shared marker", calculateContrastRatio(scheme.sharedAccent, crest) >= 3.0)
        }
    }

    // Phase 84 Settings: what each theme draws, measured against the surface it sits on.
    private val themes = listOf("dark" to DarkColorScheme, "light" to LightColorScheme)

    @Test
    fun `danger words and dots keep 4_5 to 1 on a plate in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(dangerContentColor(scheme), scheme.surfaceContainer)
            assertTrue("$name danger red on the plate was $contrast, expected >= 4.5", contrast >= 4.5)
        }
    }

    @Test
    fun `delete button words keep 4_5 to 1 on its red in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(onDangerFillColor(scheme), dangerFillColor(scheme))
            assertTrue("$name Delete words on red were $contrast, expected >= 4.5", contrast >= 4.5)
        }
    }

    @Test
    fun `an off switch track keeps 3 to 1 against its plate in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(switchOffTrack(scheme), scheme.surfaceContainer)
            assertTrue("$name off track was $contrast, expected >= 3.0 (WCAG 1.4.11)", contrast >= 3.0)
        }
    }

    @Test
    fun `segmented capsule keeps 3 to 1 against its track in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(segmentCapsuleColor(scheme), scheme.surfaceContainer)
            assertTrue("$name selected-tab capsule was $contrast, expected >= 3.0 (WCAG 1.4.11)", contrast >= 3.0)
        }
    }

    @Test
    fun `segmented selected label keeps 4_5 to 1 on the capsule in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(segmentSelectedLabelColor(scheme), segmentCapsuleColor(scheme))
            assertTrue("$name selected label was $contrast, expected >= 4.5", contrast >= 4.5)
        }
    }

    @Test
    fun `segmented rim shows on the light track as it does on the dark one`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(segmentRimColor(scheme), scheme.surfaceContainer)
            assertTrue("$name rim was $contrast, expected >= 1.2 (the dark rim measures 1.22)", contrast >= 1.2)
        }
    }

    @Test
    fun `lead word of a Veri title keeps 3 to 1 on the page in both themes`() {
        for ((name, scheme) in themes) {
            val contrast = calculateContrastRatio(leadTitleLeadColor(scheme), scheme.background)
            assertTrue("$name lead word was $contrast, expected >= 3.0 (large text)", contrast >= 3.0)
        }
    }
}
