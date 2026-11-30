package com.couplefit.ui.veri

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode

/**
 * Motion measured from the Veri case-study reels (Behance gallery 244192609), using the
 * reanimate method: record the reference, write a per-element spec, fit the curve, compare.
 *
 * Reference: Vimeo 1165282333, the bento "Stay in range" grid entrance, sampled at 30 fps.
 * Per card the progress signal was colour saturation and edge sharpness relative to the settled
 * frame; the five cards settle in reading order (average glucose, time in range, variability,
 * vitamin D, spikes) and leave in exact reverse.
 *
 * Fitted (least squares over 13 samples of the lead card, RMS error ~0.02):
 *   duration 1100 ms, cubic-bezier(0.05, 0.20, 0.60, 0.95)
 * Stagger between consecutive cards: 150-200 ms, mean ~170 ms.
 * Vertical travel: the lead card's centroid rose 22 px on a 205 px tall card (~11 % of height).
 * The cards come in heavily defocused and sharpen as they settle.
 *
 * Reference: Vimeo 1165282306, the "Sugar 90" live graph. Label fades in first, the dot-matrix
 * number defocus-reveals about 300 ms later, then the wave draws in left to right in ~300 ms and
 * keeps drifting under a fixed lime "now" marker.
 */
object VeriMotion {
    val RevealEasing: Easing = CubicBezierEasing(0.05f, 0.20f, 0.60f, 0.95f)
    const val REVEAL_DURATION_MS = 1100
    const val REVEAL_STAGGER_MS = 170L

    /** Fraction of an element's own height it rises while revealing. */
    const val REVEAL_RISE_FRACTION = 0.11f
    const val REVEAL_START_SCALE = 0.96f

    /** Largest reveal blur (dp), reached by elements ~133dp tall and up. RenderEffect blur needs API 31+. */
    const val REVEAL_BLUR_DP = 16f
    /** Smallest reveal blur (dp), so chips and short labels still visibly defocus. */
    const val REVEAL_BLUR_MIN_DP = 4f
    /** Reveal blur as a fraction of the element's height: the same defocus reads alike on a chip and a card. */
    const val REVEAL_BLUR_HEIGHT_FRACTION = 0.12f
    /** Progress at which the blur has fully cleared; opacity completes at 0.625, so nothing is ever opaque-but-smeared. */
    const val REVEAL_SHARP_AT = 0.7f

    /** Live-graph sequence offsets measured from the Sugar reel. */
    const val NUMBER_AFTER_LABEL_MS = 300L
    const val WAVE_DRAW_IN_MS = 320
    const val WAVE_AFTER_NUMBER_MS = 600L

    fun <T> reveal(): TweenSpec<T> = tween(REVEAL_DURATION_MS, easing = RevealEasing)

    /**
     * Blur radius in px for an element of [heightPx] at reveal [progress] (0..1). Squared falloff, so the
     * last pixels of defocus melt away instead of stepping off when the effect is removed.
     */
    fun revealBlurPx(progress: Float, heightPx: Float, density: Float): Float {
        val k = (1f - progress / REVEAL_SHARP_AT).coerceIn(0f, 1f)
        val max = (heightPx * REVEAL_BLUR_HEIGHT_FRACTION).coerceIn(REVEAL_BLUR_MIN_DP * density, REVEAL_BLUR_DP * density)
        return max * k * k
    }

    /** Decal-edged blur for a graphics layer, or null once it is too small to see (drops the offscreen pass). */
    fun revealBlurEffect(radiusPx: Float): RenderEffect? =
        if (radiusPx < 0.5f) null else BlurEffect(radiusPx, radiusPx, TileMode.Decal)
}
