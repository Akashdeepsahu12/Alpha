package com.couplefit.ui.veri

import kotlin.math.abs

/**
 * Light along the folds of Cobalt Shift. Normalized coordinates preserve the diagonal
 * across screen sizes. The roughly three-second transit is independent of refresh rate.
 */
internal fun cobaltLight(x: Float, y: Float, seconds: Float): Float {
    val distance = y - 0.32f * x + 0.07f * x * (1f - x)
    val phase = seconds - 3f * distance

    // A broad wash fills the lower left at the start and rolls back in near the end.
    val wash = fold(phase - 5.85f - 0.64f * x, 1.98f) *
        (0.48f + 0.35f * smooth(distance + 0.35f) - 0.13f * x)
    val edge = fold(phase - 6.82f, 0.62f) * (0.13f + 0.16f * (1f - x))

    // The second crest gains light as it descends, leaving a navy trough behind it.
    val crest = fold(phase + 0.12f, 1.52f) *
        (0.04f + 0.65f * smooth(distance + 0.18f) + 0.09f * x)
    val bounce = fold(phase - 0.96f, 1.03f) * (0.04f + 0.35f * smooth(distance + 0.1f))

    // The narrower reflection peaks near the right edge about 3.3 s into the loop.
    val ridge = phase - 2.09f - 0.08f * x * x
    val sheen = fold(ridge, 1.03f) * (0.19f + 0.47f * smooth(distance + 0.22f))
    val glint = fold(ridge, 0.38f) * 0.32f * x * x * smooth(distance + 0.52f)
    return (wash + edge + crest + bounce + sheen + glint).coerceIn(0f, 0.84f)
}

private fun smooth(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Compact, soft-edged highlight with zero slope at both the peak and the edges. */
private fun fold(offset: Float, radius: Float): Float {
    val delta = abs(offset % 8f)
    return smooth(1f - minOf(delta, 8f - delta) / radius)
}
