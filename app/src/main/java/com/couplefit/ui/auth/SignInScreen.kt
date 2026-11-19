package com.couplefit.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.APP_DISPLAY_NAME
import com.couplefit.ui.veri.AlphaMark
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.DotMatrixNumber
import com.couplefit.ui.veri.PairingErrorCard
import com.couplefit.ui.veri.VeriBracket
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRhythmDots
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriTextAction

/** Veri "Human synergy" opener: brand voice, a breathing aura, and the two ways in. */
@Composable
fun SignInScreen(
    authViewModel: AuthViewModel,
    onNavigateToEnterCode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by authViewModel.uiState.collectAsState()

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
            VeriRise(index = 0, reduceMotion = false) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    AlphaMark(size = 48.dp)
                    Text("For him / For her", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(44.dp))

            VeriRise(index = 1, reduceMotion = false) {
                Text(
                    text = "For him.\nFor her.\nFor life.",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 40.sp,
                    lineHeight = 46.sp,
                    letterSpacing = (-0.6).sp
                )
            }

            Spacer(Modifier.height(22.dp))
            VeriRise(index = 2, reduceMotion = false) { VeriRhythmDots() }
            Spacer(Modifier.height(22.dp))

            VeriRise(index = 3, reduceMotion = false) {
                VeriLeadTitle(
                    lead = "Health is key to connection.",
                    main = "$APP_DISPLAY_NAME aligns your daily rhythm with your partner's, in real time.",
                    size = 18
                )
            }

            Spacer(Modifier.height(28.dp))

            VeriRise(index = 4, reduceMotion = false) {
                AuraCard(
                    fill = Brush.verticalGradient(listOf(VeriPalette.Magenta, VeriPalette.Lavender)),
                    drift = true,
                    modifier = Modifier.fillMaxWidth().height(190.dp)
                ) {
                    Text("Together", color = VeriPalette.Paper, fontSize = 16.sp)
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        DotMatrixNumber(value = "2", dotSize = 7.dp, color = VeriPalette.Paper, contentDescription = "Two people")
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

            VeriRise(index = 5, reduceMotion = false) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VeriPillButton(
                        text = "Continue with Google",
                        filled = true,
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        loading = uiState.isLoading,
                        enabled = !uiState.isLoading,
                        onClick = {
                            val activity = context.findActivity()
                            if (activity != null) authViewModel.signInWithGoogle(activity) else authViewModel.signInAsGuest("Demo Partner")
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    VeriPillButton(
                        text = "Start as guest",
                        enabled = !uiState.isLoading,
                        onClick = { authViewModel.signInAsGuest("Demo Partner") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    VeriTextAction(
                        lead = "Got an invite from your partner?",
                        action = "Enter code",
                        onClick = onNavigateToEnterCode,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    VeriTextAction(
                        lead = "Just looking?",
                        action = "Explore the demo",
                        onClick = { authViewModel.enterDemoDashboard() },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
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
            Text(
                "Optimized for male & female physiology",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
