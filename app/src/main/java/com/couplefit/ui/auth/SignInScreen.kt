package com.couplefit.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.APP_DISPLAY_NAME
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.DotMatrixNumber
import com.couplefit.ui.veri.PairingErrorCard
import com.couplefit.ui.veri.VeriBracket
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRhythmDots
import com.couplefit.ui.veri.VeriMotion

/** Veri "Human synergy" opener: brand voice, a breathing aura, and the two ways in. */
@Composable
fun SignInScreen(
    authViewModel: AuthViewModel,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by authViewModel.uiState.collectAsState()
    val guest = { authViewModel.signInAsGuest("Demo Partner") }
    SignInContent(
        uiState = uiState,
        reduceMotion = reduceMotion,
        onGoogle = {
            val activity = context.findActivity()
            if (activity != null) authViewModel.signInWithGoogle(activity) else guest()
        },
        onGuest = guest,
        modifier = modifier
    )
}

@Composable
internal fun SignInContent(
    uiState: AuthUiState,
    reduceMotion: Boolean,
    onGoogle: () -> Unit,
    onGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            WelcomeRise(0, reduceMotion) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    Text("For him / For her", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(44.dp))

            WelcomeRise(1, reduceMotion) {
                Text(
                    text = "For him.\nFor her.\nFor life.",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 40.sp,
                    lineHeight = 46.sp,
                    letterSpacing = (-0.6).sp
                )
            }

            Spacer(Modifier.height(22.dp))
            WelcomeRise(2, reduceMotion) { VeriRhythmDots(reduceMotion = reduceMotion) }
            Spacer(Modifier.height(22.dp))

            WelcomeRise(3, reduceMotion) {
                VeriLeadTitle(
                    lead = "Health is key to connection.",
                    main = "$APP_DISPLAY_NAME aligns your daily rhythm with your partner's, in real time.",
                    size = 18
                )
            }

            Spacer(Modifier.height(28.dp))

            WelcomeRise(3, reduceMotion) {
                AuraCard(
                    fill = Brush.verticalGradient(listOf(VeriPalette.WelcomePink, VeriPalette.WelcomeViolet)),
                    drift = true,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.fillMaxWidth().height(190.dp)
                ) {
                    Text("Together", color = VeriPalette.Paper, fontSize = 16.sp)
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        DotMatrixNumber(value = "2", dotSize = 7.dp, color = VeriPalette.Paper, contentDescription = "Two people", reduceMotion = reduceMotion)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("hearts,", color = VeriPalette.Paper, fontSize = 18.sp)
                            Text("one rhythm", color = VeriPalette.Paper, fontSize = 18.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        VeriBracket("Steps", color = VeriPalette.Paper.copy(alpha = 0.8f))
                        VeriBracket("Heart", color = VeriPalette.Paper.copy(alpha = 0.8f))
                        VeriBracket("Streaks", color = VeriPalette.Paper.copy(alpha = 0.8f))
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            WelcomeRise(3, reduceMotion) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VeriPillButton(
                        text = "Continue with Google",
                        reduceMotion = reduceMotion,
                        filled = true,
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        loading = uiState.isLoading,
                        enabled = !uiState.isLoading,
                        onClick = onGoogle,
                        modifier = Modifier.fillMaxWidth()
                    )
                    VeriPillButton(
                        text = "Start as guest",
                        reduceMotion = reduceMotion,
                        enabled = !uiState.isLoading,
                        onClick = onGuest,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            AnimatedVisibility(
                visible = uiState.errorMessage != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                uiState.errorMessage?.let { PairingErrorCard(error = it, modifier = Modifier.padding(top = 16.dp)) }
            }

            Spacer(Modifier.height(24.dp))
            WelcomeRise(3, reduceMotion, Modifier.align(Alignment.CenterHorizontally)) {
                Text(
                    "Optimized for male & female physiology",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun WelcomeRise(index: Int, reduceMotion: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) progress.snapTo(1f)
        else progress.animateTo(1f, tween(480, index * 85, VeriMotion.RevealEasing))
    }
    Box(modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * size.height * VeriMotion.REVEAL_RISE_FRACTION
    }) { content() }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
