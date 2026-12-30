package com.couplefit.ui.veri

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.couplefit.R
import com.couplefit.ui.theme.VeriPalette

private const val PATH_MS = 2110
private const val HANDOFF_MS = 200
private const val FADE_MS = 160

@Composable
internal fun AlphaLaunch(enabled: Boolean, reduceMotion: Boolean, content: @Composable () -> Unit) {
    var finished by remember { mutableStateOf(!enabled) }
    val clock = remember { Animatable(0f) }
    val playing = enabled && !finished
    val onPath by remember { derivedStateOf { clock.value < PATH_MS } }
    LaunchedEffect(playing, reduceMotion) {
        if (playing) {
            val duration = if (reduceMotion) FADE_MS else PATH_MS + HANDOFF_MS
            clock.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
        }
        // A link arriving during launch cancels the intro even after the link is consumed.
        finished = true
    }
    Box(Modifier.fillMaxSize().background(VeriPalette.Canvas)) {
        // Keep covered destinations out of focus and start their entrance only at handoff.
        if (!playing || reduceMotion || !onPath) {
            val fade = if (playing && !reduceMotion) Modifier.graphicsLayer {
                alpha = ((clock.value - PATH_MS) / HANDOFF_MS).coerceIn(0f, 1f)
            } else Modifier
            Surface(Modifier.fillMaxSize().then(fade), color = MaterialTheme.colorScheme.background, content = content)
        }
        if (playing && onPath) {
            val name = stringResource(R.string.app_name)
            AlphaPath(
                elapsedMs = { if (reduceMotion) 0f else clock.value },
                modifier = Modifier.fillMaxSize()
                    .semantics { contentDescription = name }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.skip_intro)
                    ) { finished = true }
                    .graphicsLayer {
                        val ms = clock.value
                        if (reduceMotion) {
                            alpha = (1f - ms / FADE_MS).coerceAtLeast(0f)
                        } else {
                            alpha = ((PATH_MS - ms) / 150f).coerceIn(0f, 1f)
                            val rush = ((ms - 1780f) / 330f).coerceIn(0f, 1f)
                            renderEffect = VeriMotion.revealBlurEffect(14f * density * rush * rush)
                        }
                    }
            )
        }
    }
}
