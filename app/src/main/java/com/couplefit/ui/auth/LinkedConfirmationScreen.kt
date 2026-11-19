package com.couplefit.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.SyncDial
import com.couplefit.ui.veri.VeriBracket
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriSyncState

/** Paired: the Veri sensor dial, held to "sync" both rhythms before entering the app. */
@Composable
fun LinkedConfirmationScreen(
    partnerId: String,
    onContinueToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(VeriSyncState.Idle) }
    LaunchedEffect(Unit) { CoupleFitHaptics.performCelebration(context) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            VeriRise(index = 0, reduceMotion = false) {
                Text("You're\nconnected.", color = MaterialTheme.colorScheme.onBackground, fontSize = 36.sp, lineHeight = 42.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(10.dp))
            VeriRise(index = 1, reduceMotion = false) {
                Text(
                    "Steps, active minutes and challenges now sync between you in real time.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(24.dp))

            VeriRise(index = 2, reduceMotion = false) {
                AuraCard(
                    fill = Brush.verticalGradient(listOf(VeriPalette.Jade, VeriPalette.Jade)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when (state) {
                            VeriSyncState.Idle -> "Hold the dial to sync\nyour rhythms"
                            VeriSyncState.Syncing -> "Syncing…"
                            VeriSyncState.Done -> "In sync"
                        },
                        color = VeriPalette.Paper,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SyncDial(onSynced = onContinueToDashboard, onStateChange = { state = it })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        VeriBracket("You", color = VeriPalette.Paper.copy(alpha = 0.8f))
                        VeriBracket(if (partnerId.length > 10) "${partnerId.take(10)}…" else partnerId, color = VeriPalette.Paper.copy(alpha = 0.8f))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            VeriPillButton(text = "Start tracking", filled = true, onClick = onContinueToDashboard, modifier = Modifier.fillMaxWidth())
        }
    }
}
