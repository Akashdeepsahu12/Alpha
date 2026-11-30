package com.couplefit.ui.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.couplefit.data.pairing.NfcInvite
import com.couplefit.data.pairing.NfcInviteEvent
import com.couplefit.data.pairing.NfcStatus
import com.couplefit.data.pairing.QrCodes
import com.couplefit.data.pairing.nfcStatus
import com.couplefit.data.pairing.shareInviteQr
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
import com.couplefit.ui.veri.VeriSegmented
import com.couplefit.ui.veri.VeriTextAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import timber.log.Timber

private val QR_SIZE = 240.dp
private const val NFC_PANEL_TIMEOUT_MS = 35_000L

/** Shows the server-issued 6-digit code in Veri dot-matrix numerals and waits live for the partner. */
@Composable
fun InvitePartnerScreen(
    authViewModel: AuthViewModel,
    onNavigateToEnterCode: () -> Unit,
    onNavigateBack: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by authViewModel.uiState.collectAsState()
    var showQr by rememberSaveable { mutableStateOf(false) }
    var nfc by remember { mutableStateOf(nfcStatus(context)) }
    // Non-zero while the NFC panel is up; each Served restarts its window.
    var nfcServedAt by remember { mutableLongStateOf(0L) }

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

    // The HCE service answers only while this screen is started, so a phone in a pocket never serves a code.
    DisposableEffect(lifecycleOwner, inviteCode) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> NfcInvite.activeCode = inviteCode
                Lifecycle.Event.ON_RESUME -> nfc = nfcStatus(context)
                Lifecycle.Event.ON_STOP -> {
                    NfcInvite.activeCode = null
                    NfcInvite.forgetServe()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            NfcInvite.activeCode = null
            NfcInvite.forgetServe()
        }
    }

    // The result APDU is only a hint: success triggers a server check, never the link itself.
    LaunchedEffect(Unit) {
        NfcInvite.events.collect { event ->
            when (event) {
                NfcInviteEvent.Served -> nfcServedAt = SystemClock.elapsedRealtime()
                is NfcInviteEvent.Result -> if (event.ok) {
                    authViewModel.checkManualPartnerLinkStatus()
                } else {
                    nfcServedAt = 0L
                    NfcInvite.forgetServe()
                    authViewModel.reportPairingFailure("Your partner's phone couldn't connect. Try again.")
                }
            }
        }
    }
    LaunchedEffect(nfcServedAt) {
        if (nfcServedAt != 0L) {
            delay(NFC_PANEL_TIMEOUT_MS)
            nfcServedAt = 0L
        }
    }

    if (nfcServedAt != 0L) {
        BackHandler { nfcServedAt = 0L }
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                NfcTapPanel(
                    title = "Hold your phones\nback to back",
                    status = "Connecting to your partner's phone…",
                    state = NfcDialState.Connecting,
                    reduceMotion = reduceMotion
                )
                Spacer(Modifier.height(16.dp))
                VeriTextAction(lead = "", action = "Back to code", onClick = { nfcServedAt = 0L }, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
        return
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

            VeriRise(index = 0, reduceMotion = reduceMotion) {
                Text("Invite your\npartner.", color = MaterialTheme.colorScheme.onBackground, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp)
            }
            Spacer(Modifier.height(14.dp))
            VeriRise(index = 1, reduceMotion = reduceMotion) {
                VeriLeadTitle(lead = "One code, two people.", main = "Share it and $APP_DISPLAY_NAME links you the moment they enter it.", size = 16)
            }

            Spacer(Modifier.height(28.dp))

            VeriRise(index = 2, reduceMotion = reduceMotion) {
                Column {
                    if (inviteCode != null) {
                        VeriSegmented(
                            options = listOf("Code", "QR"),
                            selected = if (showQr) 1 else 0,
                            onSelect = { showQr = it == 1 },
                            reduceMotion = reduceMotion
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    val qrCode = inviteCode?.takeIf { showQr }
                    AuraCard(
                        fill = Brush.verticalGradient(listOf(VeriPalette.Jade, VeriPalette.Jade.copy(alpha = 0.85f))),
                        reduceMotion = reduceMotion,
                        modifier = if (qrCode != null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().height(230.dp)
                    ) {
                        if (qrCode != null) {
                            InviteQr(inviteCode = qrCode, inviteUrl = inviteUrl)
                        } else {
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
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            VeriBracket("Single use", color = VeriPalette.Paper.copy(alpha = 0.8f))
                            VeriBracket("Expires in 24h", color = VeriPalette.Paper.copy(alpha = 0.8f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            if (inviteCode != null) WaitingPill()
            Spacer(Modifier.height(20.dp))

            VeriRise(index = 3, reduceMotion = reduceMotion) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (inviteCode == null && !uiState.isLoading) {
                        VeriPillButton(text = "Try again", filled = true, onClick = { authViewModel.generateInviteCode() }, modifier = Modifier.fillMaxWidth())
                    } else {
                        VeriPillButton(
                            text = "Share QR code",
                            icon = Icons.Filled.QrCode2,
                            enabled = inviteCode != null,
                            reduceMotion = reduceMotion,
                            onClick = {
                                inviteCode?.let { code ->
                                    // Writes the PNG on this thread; a full disk must not take the screen down.
                                    try {
                                        shareInviteQr(context, code, inviteUrl)
                                    } catch (e: Exception) {
                                        Timber.w(e, "Invite QR share failed")
                                        Toast.makeText(context, "Couldn't prepare the QR image. Share the link instead.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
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
                    if (inviteCode != null && nfc == NfcStatus.Ready) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Nfc, contentDescription = null, tint = VeriPalette.Muted, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Or hold your phones back to back", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
                                Text("Your partner taps Tap phones on their side.", color = VeriPalette.Muted, fontSize = 13.sp)
                            }
                        }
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

/** The invite link as an Ink-on-white QR; the digits stay readable beside it for anyone who can't scan. */
@Composable
private fun ColumnScope.InviteQr(inviteCode: String, inviteUrl: String) {
    // One pixel per module (~41 px) keeps encoding off the frame budget; FilterQuality.None scales it crisp.
    val qr = remember(inviteUrl) { QrCodes.bitmap(inviteUrl, 0).asImageBitmap() }
    val spoken = inviteCode.toCharArray().joinToString(" ")
    Text("Scan to pair", color = VeriPalette.Paper, fontSize = 16.sp)
    Spacer(Modifier.height(16.dp))
    Image(
        bitmap = qr,
        contentDescription = "QR code for invite code $spoken",
        // Never smooth the module edges when scaling up.
        filterQuality = FilterQuality.None,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(QR_SIZE)
            .clip(RoundedCornerShape(16.dp))
    )
    Spacer(Modifier.height(14.dp))
    Text(
        "${inviteCode.take(3)} ${inviteCode.drop(3)}",
        color = VeriPalette.Paper,
        fontSize = 24.sp,
        letterSpacing = 4.sp,
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .semantics { contentDescription = "Pairing code $spoken" }
    )
    Spacer(Modifier.height(18.dp))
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
