package com.couplefit.ui.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.APP_DISPLAY_NAME
import com.couplefit.ui.veri.AuraCard
import com.couplefit.ui.veri.DotMatrixNumber
import com.couplefit.ui.veri.PairingErrorCard
import com.couplefit.ui.veri.VeriBackChip
import com.couplefit.ui.veri.VeriBracket
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriTextAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Shows the server-issued 6-digit code in Veri dot-matrix numerals and waits live for the partner. */
@Composable
fun InvitePartnerScreen(
    authViewModel: AuthViewModel,
    onNavigateToEnterCode: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by authViewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        if (uiState.activeInvite == null) authViewModel.generateInviteCode()
    }

    val invite = uiState.activeInvite
    val inviteCode = invite?.inviteCode?.takeIf { it.isNotBlank() && it.length == 6 }
    val inviteUrl = invite?.inviteUrl ?: inviteCode?.let { "https://couplefit.app/invite/$it" } ?: ""

    // Live link listener plus a periodic one-shot check in case the socket drops.
    val activeCoupleId = invite?.coupleId
    LaunchedEffect(activeCoupleId, inviteCode) {
        if (!activeCoupleId.isNullOrBlank() || !inviteCode.isNullOrBlank()) {
            authViewModel.startListeningForPartnerLinking(coupleId = activeCoupleId ?: "", inviteCode = inviteCode ?: "")
            while (isActive) {
                delay(3500L)
                authViewModel.checkManualPartnerLinkStatus(activeCoupleId, inviteCode)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            VeriBackChip(onClick = onNavigateBack)
            Spacer(Modifier.height(28.dp))

            VeriRise(index = 0, reduceMotion = false) {
                Text("Invite your\npartner.", color = MaterialTheme.colorScheme.onBackground, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp)
            }
            Spacer(Modifier.height(14.dp))
            VeriRise(index = 1, reduceMotion = false) {
                VeriLeadTitle(lead = "One code, two people.", main = "Share it and $APP_DISPLAY_NAME links you the moment they enter it.", size = 16)
            }

            Spacer(Modifier.height(28.dp))

            VeriRise(index = 2, reduceMotion = false) {
                AuraCard(
                    fill = Brush.verticalGradient(listOf(VeriPalette.Jade, VeriPalette.Jade.copy(alpha = 0.85f))),
                    modifier = Modifier.fillMaxWidth().height(230.dp)
                ) {
                    Text("Pairing code", color = VeriPalette.Paper, fontSize = 16.sp)
                    Spacer(Modifier.weight(1f))
                    when {
                        inviteCode != null -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                            // Six 5x7 glyphs span ~50 dot widths.
                            DotMatrixNumber(
                                value = inviteCode,
                                dotSize = (maxWidth / 50f).coerceAtMost(8.dp),
                                color = VeriPalette.Paper,
                                contentDescription = "Pairing code ${inviteCode.toCharArray().joinToString(" ")}"
                            )
                        }
                        uiState.isLoading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = VeriPalette.Paper, strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Generating a secure code…", color = VeriPalette.Paper, fontSize = 15.sp)
                        }
                        else -> Text("Couldn't create a code.", color = VeriPalette.Paper, fontSize = 18.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        VeriBracket("Single use", color = VeriPalette.Paper.copy(alpha = 0.8f))
                        VeriBracket("Expires in 24h", color = VeriPalette.Paper.copy(alpha = 0.8f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            if (inviteCode != null) WaitingPill()
            Spacer(Modifier.height(20.dp))

            VeriRise(index = 3, reduceMotion = false) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (inviteCode == null && !uiState.isLoading) {
                        VeriPillButton(text = "Try again", filled = true, onClick = { authViewModel.generateInviteCode() }, modifier = Modifier.fillMaxWidth())
                    } else {
                        VeriPillButton(
                            text = "Share invite link",
                            filled = true,
                            icon = Icons.Filled.Share,
                            enabled = inviteCode != null,
                            onClick = {
                                val shareText = "Let's move together on $APP_DISPLAY_NAME.\n\nTap to pair: $inviteUrl\n\nOr open $APP_DISPLAY_NAME and enter code $inviteCode"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "$APP_DISPLAY_NAME invite")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share $APP_DISPLAY_NAME invite"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        VeriPillButton(
                            text = "Copy code",
                            icon = Icons.Filled.ContentCopy,
                            enabled = inviteCode != null,
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("$APP_DISPLAY_NAME pairing code", inviteCode))
                                Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            AnimatedVisibility(visible = uiState.errorMessage != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                uiState.errorMessage?.let { PairingErrorCard(error = it, modifier = Modifier.padding(top = 16.dp)) }
            }

            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (inviteCode != null) {
                    VeriTextAction(lead = "Partner already entered it?", action = "Check now", onClick = { authViewModel.checkManualPartnerLinkStatus(activeCoupleId, inviteCode) })
                    VeriTextAction(lead = "", action = "Generate a new code", onClick = { authViewModel.regenerateInviteCode() })
                }
                VeriTextAction(lead = "Got a code instead?", action = "Enter code", onClick = onNavigateToEnterCode)
                VeriTextAction(lead = "Just looking?", action = "Explore the demo", onClick = { authViewModel.enterDemoDashboard() })
            }
        }
    }
}

/** Live status: a breathing Starship-lime dot while the listener waits for the partner. */
@Composable
private fun WaitingPill() {
    val pulse by rememberInfiniteTransition(label = "wait").animateFloat(0.3f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "waitDot")
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(Modifier.size(8.dp).alpha(pulse).clip(CircleShape).background(VeriPalette.Lime))
        Spacer(Modifier.width(10.dp))
        Text("Waiting for your partner…", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
    }
}
