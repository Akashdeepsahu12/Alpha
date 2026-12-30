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
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.couplefit.data.pairing.InviteCodes
import com.couplefit.data.pairing.NfcInvite
import com.couplefit.data.pairing.NfcInviteEvent
import com.couplefit.data.pairing.NfcStatus
import com.couplefit.data.pairing.QrCodes
import com.couplefit.data.pairing.nfcStatus
import com.couplefit.data.pairing.scanInviteQr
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
import com.couplefit.ui.veri.veriPress
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    val qrCode = inviteCode?.takeIf { showQr }
    val scope = rememberCoroutineScope()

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
                    AuraCard(
                        fill = Brush.verticalGradient(listOf(VeriPalette.Jade, VeriPalette.Jade.copy(alpha = 0.85f))),
                        reduceMotion = reduceMotion,
                        modifier = if (qrCode != null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().height(230.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (qrCode != null) "Scan to pair" else "Pairing code", color = VeriPalette.Paper, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            if (inviteCode != null) {
                                CardIconButton(Icons.Filled.ContentCopy, label = "Copy code", action = "copy", reduceMotion = reduceMotion) {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("$APP_DISPLAY_NAME pairing code", inviteCode))
                                    Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                                }
                                Spacer(Modifier.width(8.dp))
                                CardIconButton(Icons.Filled.Refresh, label = "Generate a new code", action = "replace the code", reduceMotion = reduceMotion) {
                                    authViewModel.regenerateInviteCode()
                                }
                            }
                        }
                        if (qrCode != null) {
                            InviteQr(inviteCode = qrCode, inviteUrl = inviteUrl)
                        } else {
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
                            text = "Share invite",
                            filled = true,
                            icon = Icons.Filled.Share,
                            enabled = inviteCode != null,
                            reduceMotion = reduceMotion,
                            onClick = { inviteCode?.let { shareInvite(context, it, inviteUrl) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    // The joiner's side of the open tab; kept outside the branch above so it survives a failed invite.
                    if (qrCode != null) {
                        VeriPillButton(
                            text = "Scan QR code",
                            icon = Icons.Filled.QrCodeScanner,
                            reduceMotion = reduceMotion,
                            onClick = {
                                scope.launch {
                                    // success(null) is a cancelled scan: nothing to report.
                                    scanInviteQr(context)
                                        .onSuccess { raw ->
                                            if (raw == null) return@onSuccess
                                            // A scanned code only prefills Enter code; the person still taps to pair.
                                            val parsed = InviteCodes.parse(raw)
                                            if (parsed == null) {
                                                authViewModel.reportPairingFailure("That QR isn't an $APP_DISPLAY_NAME invite.")
                                            } else {
                                                authViewModel.updateEnteredCode(parsed, requireConfirm = true)
                                                onNavigateToEnterCode()
                                            }
                                        }
                                        .onFailure { authViewModel.reportPairingFailure("The QR scanner isn't available. Use Enter code on the Code tab instead.") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        VeriPillButton(
                            text = "Enter code",
                            icon = Icons.Filled.Dialpad,
                            reduceMotion = reduceMotion,
                            onClick = onNavigateToEnterCode,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (inviteCode != null && nfc == NfcStatus.Ready) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Nfc, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Or hold your phones back to back", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
                                Text("Your partner taps Tap phones on their side.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.errorMessage != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                uiState.errorMessage?.let { PairingErrorCard(error = it, modifier = Modifier.padding(top = 16.dp)) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * A round glyph button for the code card's top-right corner. The Ink disc keeps the Paper glyph above
 * 3:1 on both the light Jade edge and the dark aura core; 44 dp keeps the touch target. [label] is the
 * spoken name and [action] the "double tap to …" verb, so TalkBack doesn't say the name twice.
 */
@Composable
private fun CardIconButton(icon: ImageVector, label: String, action: String, reduceMotion: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(VeriPalette.Ink.copy(alpha = 0.6f))
            .veriPress(onClickLabel = action, reduceMotion = reduceMotion, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = VeriPalette.Paper, modifier = Modifier.size(20.dp))
    }
}

/** One share: the QR image with the link and code as text. A failed PNG write (full disk) falls back to the text alone. */
private fun shareInvite(context: Context, code: String, url: String) {
    try {
        shareInviteQr(context, code, url)
    } catch (e: Exception) {
        Timber.w(e, "Invite QR share failed; sharing the link only")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "$APP_DISPLAY_NAME invite")
            putExtra(Intent.EXTRA_TEXT, "Let's move together on $APP_DISPLAY_NAME.\n\nTap to pair: $url\n\nOr open $APP_DISPLAY_NAME and enter code $code")
        }
        context.startActivity(Intent.createChooser(intent, "Share $APP_DISPLAY_NAME invite"))
    }
}

/** The invite link as an Ink-on-white QR; the digits stay readable beside it for anyone who can't scan. */
@Composable
private fun ColumnScope.InviteQr(inviteCode: String, inviteUrl: String) {
    // One pixel per module (~41 px) keeps encoding off the frame budget; FilterQuality.None scales it crisp.
    val qr = remember(inviteUrl) { QrCodes.bitmap(inviteUrl, 0).asImageBitmap() }
    val spoken = inviteCode.toCharArray().joinToString(" ")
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
