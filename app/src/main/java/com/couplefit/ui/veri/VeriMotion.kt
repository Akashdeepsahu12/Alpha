package com.couplefit.ui.veri

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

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

    /** Blur radius (dp) an element starts from; RenderEffect blur needs API 31+. */
    const val REVEAL_BLUR_DP = 16f

    /** Live-graph sequence offsets measured from the Sugar reel. */
    const val NUMBER_AFTER_LABEL_MS = 300L
    const val WAVE_DRAW_IN_MS = 320
    const val WAVE_AFTER_NUMBER_MS = 600L

    fun <T> reveal(): TweenSpec<T> = tween(REVEAL_DURATION_MS, easing = RevealEasing)
}
