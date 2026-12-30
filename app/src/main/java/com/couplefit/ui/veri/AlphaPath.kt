package com.couplefit.ui.veri

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.PathParser
import com.couplefit.R
import com.couplefit.ui.theme.VeriPalette
import kotlin.math.exp

@Composable
internal fun AlphaPath(elapsedMs: () -> Float, modifier: Modifier = Modifier) {
    val arch = stringResource(R.string.alpha_arch)
    Spacer(modifier.drawWithCache {
        val span = minOf(size.width, size.height * 0.6f)
        if (span <= 0f) return@drawWithCache onDrawBehind {}
        val glow = Brush.radialGradient(
            listOf(VeriPalette.CobaltMid, VeriPalette.Canvas),
            center = Offset(size.width * 0.5f, size.height * 0.53f),
            radius = span * 0.72f
        )
        // Keep the launcher's 108-unit coordinates so the tracker stays on its left stroke.
        val path = PathParser.createPathFromPathData(arch)
        val shadow = VeriPalette.Ocean.copy(alpha = 136f / 255f).toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            shader = LinearGradient(
                37f, 67f, 66f, 39f, VeriPalette.Ocean.toArgb(), VeriPalette.Lavender.toArgb(), Shader.TileMode.CLAMP
            )
        }
        onDrawBehind {
            val t = elapsedMs()
            val focus = pathEase(t, 370f, 1640f)
            val exit = ((t - 1750f) / 360f).coerceIn(0f, 1f)
            val rush = exit * exit * exit
            val climb = pathEase(t, 430f, 1790f) * 0.79f
            val tracker = Offset(36.99f + 11.89f * climb, 67.45f - 25.09f * climb)
            val zoom = span * (0.0076f + 0.0021f * pathEase(t, 0f, 560f)) * exp(2.33f * focus + 1.1f * rush)

            drawRect(glow)
            withTransform({
                translate(center.x, size.height * (0.5f + 0.1f * focus + 1.5f * rush))
                rotate(-18.33465f * focus, Offset.Zero)
                scale(zoom, zoom * (1f - 0.34f * focus), Offset.Zero)
                translate(-54f - (tracker.x - 54f) * focus * (2f - focus), -54f - (tracker.y - 54f) * focus)
            }) {
                paint.strokeWidth = 4.72f - 3.28f * focus
                paint.setShadowLayer(span * (0.045f + 0.055f * focus) / zoom, 0f, 0f, shadow)
                drawContext.canvas.nativeCanvas.drawPath(path, paint)
                val alpha = 1f - pathEase(t, 1010f, 1370f)
                if (alpha > 0f) {
                    drawCircle(VeriPalette.Jade, 2.6f, Offset(48.33f, 57.06f), alpha)
                    drawCircle(VeriPalette.Magenta, 2.6f, Offset(59.67f, 57.06f), alpha)
                    for (step in -1..1) {
                        drawCircle(VeriPalette.Lime, 0.945f, Offset(54f + step * 1.89f, 57.06f), alpha)
                    }
                }
                val reveal = pathEase(t, 340f, 620f)
                drawCircle(VeriPalette.Canvas, (3.15f - 1.68f * focus) * reveal, tracker)
                drawCircle(VeriPalette.Paper, (1.9f - 1.04f * focus) * reveal, tracker)
            }
        }
    })
}

private fun pathEase(time: Float, start: Float, end: Float): Float {
    val p = ((time - start) / (end - start)).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}
