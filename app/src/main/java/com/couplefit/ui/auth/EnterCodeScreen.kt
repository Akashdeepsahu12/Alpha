package com.couplefit.ui.auth

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.couplefit.R
import com.couplefit.data.pairing.InviteCodes
import com.couplefit.data.pairing.NfcStatus
import com.couplefit.data.pairing.QrCodes
import com.couplefit.data.pairing.nfcStatus
import com.couplefit.data.pairing.scanInviteQr
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.APP_DISPLAY_NAME
import com.couplefit.ui.veri.DotMatrixNumber
import com.couplefit.ui.veri.PairingErrorCard
import com.couplefit.ui.veri.VeriBackChip
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriTextAction
import kotlinx.coroutines.launch

/** Six dot-matrix slots over a hidden numeric field; each digit forms with a haptic tick. */
@Composable
fun EnterCodeScreen(
    authViewModel: AuthViewModel,
    onNavigateToInvite: () -> Unit,
    onNavigateBack: () -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val uiState by authViewModel.uiState.collectAsState()
    val code = uiState.enteredCode
    var nfc by remember { mutableStateOf(nfcStatus(context)) }
    var showTap by rememberSaveable { mutableStateOf(false) }

    // Rechecked on resume: the person may be coming back from NFC settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) nfc = nfcStatus(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Tapjacking: an overlay must not be able to steer taps onto the pair button.
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.filterTouchesWhenObscured
        view.filterTouchesWhenObscured = true
        onDispose { view.filterTouchesWhenObscured = previous }
    }

    val submit = {
        focusManager.clearFocus()
        if (code.length == 6) authViewModel.redeemCode(code)
    }

    // Every QR payload passes the strict parser and only fills the slots; the person taps to pair.
    val usePayload: (String) -> Unit = { raw ->
        val parsed = InviteCodes.parse(raw)
        if (parsed != null) authViewModel.updateEnteredCode(parsed, requireConfirm = true)
        else authViewModel.reportPairingFailure("That QR isn't an $APP_DISPLAY_NAME invite.")
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = QrCodes.decodeUri(context, uri)
                if (raw == null) authViewModel.reportPairingFailure("No QR code found in that image.") else usePayload(raw)
            }
        }
    }

    if (showTap) {
        TapToPairScreen(authViewModel = authViewModel, reduceMotion = reduceMotion, onCancel = { authViewModel.clearMessages(); showTap = false }, modifier = modifier)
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
                Text("Enter the\ncode.", color = MaterialTheme.colorScheme.onBackground, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp)
            }
            Spacer(Modifier.height(14.dp))
            VeriRise(index = 1, reduceMotion = reduceMotion) {
                VeriLeadTitle(lead = "Your partner's six digits.", main = "Enter them to link your accounts.", size = 16)
            }
            Spacer(Modifier.height(32.dp))

            VeriRise(index = 2, reduceMotion = reduceMotion) {
                BasicTextField(
                    value = code,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() }.take(6)
                        if (clean.length != code.length) CoupleFitHaptics.performSubtleTick(context, haptic)
                        authViewModel.updateEnteredCode(clean)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Six digit pairing code, ${code.length} of 6 entered" },
                    decorationBox = { _ ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(6) { i -> CodeSlot(digit = code.getOrNull(i), active = i == code.length, modifier = Modifier.weight(1f)) }
                        }
                    }
                )
            }

            Spacer(Modifier.height(8.dp))
            VeriTextAction(
                lead = "",
                action = "Paste from clipboard",
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                        ?.filter { it.isDigit() }?.take(6)
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { authViewModel.updateEnteredCode(it, requireConfirm = true) }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(Modifier.height(20.dp))
            // A linked, pasted or scanned code only prefills; nothing pairs until this tap.
            val confirm = uiState.codeNeedsConfirmation
            if (confirm) {
                Text(
                    stringResource(R.string.code_needs_confirmation),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }
                )
            }
            // One node for both labels, so focus and the accessible name stay on the same button.
            VeriPillButton(
                text = if (confirm) stringResource(R.string.pair_with_code, code) else stringResource(R.string.connect_with_partner),
                filled = true,
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                enabled = code.length == 6 && !uiState.isLoading,
                loading = uiState.isLoading,
                onClick = if (confirm) ({ focusManager.clearFocus(); authViewModel.confirmDeepLinkCode() }) else submit,
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(visible = uiState.errorMessage != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                uiState.errorMessage?.let { PairingErrorCard(error = it, modifier = Modifier.padding(top = 16.dp)) }
            }

            Spacer(Modifier.height(20.dp))
            VeriRise(index = 3, reduceMotion = reduceMotion) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VeriPillButton(
                        text = "Scan QR code",
                        icon = Icons.Filled.QrCodeScanner,
                        reduceMotion = reduceMotion,
                        onClick = {
                            scope.launch {
                                // success(null) is a cancelled scan: nothing to report.
                                scanInviteQr(context)
                                    .onSuccess { raw -> raw?.let(usePayload) }
                                    .onFailure { authViewModel.reportPairingFailure("The QR scanner isn't available. Upload a screenshot of the QR instead.") }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    VeriPillButton(
                        text = "Upload QR from gallery",
                        icon = Icons.Filled.PhotoLibrary,
                        reduceMotion = reduceMotion,
                        onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    when (nfc) {
                        NfcStatus.Ready -> VeriPillButton(
                            text = "Tap phones",
                            icon = Icons.Filled.Nfc,
                            reduceMotion = reduceMotion,
                            onClick = { showTap = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                        NfcStatus.Off -> VeriPillButton(
                            text = "Turn on NFC to tap phones",
                            icon = Icons.Filled.Nfc,
                            reduceMotion = reduceMotion,
                            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                        NfcStatus.Unsupported -> Unit
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            VeriTextAction(lead = "No code yet?", action = "Create an invite", onClick = onNavigateToInvite, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun CodeSlot(digit: Char?, active: Boolean, modifier: Modifier = Modifier) {
    val rim by animateColorAsState(
        targetValue = if (active) VeriPalette.Lime else MaterialTheme.colorScheme.outlineVariant,
        label = "slotRim"
    )
    val blink by rememberInfiniteTransition(label = "caret").animateFloat(0.2f, 1f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "caretBlink")
    Box(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, rim, RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (digit != null) {
            DotMatrixNumber(value = digit.toString(), dotSize = 4.5.dp, color = VeriPalette.Paper, contentDescription = digit.toString())
        } else if (active) {
            // Starship-lime caret: the ruler's indicator tick.
            Spacer(Modifier.width(2.dp).height(30.dp).alpha(blink).background(VeriPalette.Lime))
        } else {
            Spacer(Modifier.size(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)))
        }
    }
}
