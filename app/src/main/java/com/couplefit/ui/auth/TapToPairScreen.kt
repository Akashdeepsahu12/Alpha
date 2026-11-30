package com.couplefit.ui.auth

import android.nfc.NfcAdapter
import android.nfc.tech.IsoDep
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.couplefit.data.model.PairingFeedback
import com.couplefit.data.pairing.NfcInvite
import com.couplefit.ui.veri.VeriTextAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

private const val READER_FLAGS = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
private const val ISO_DEP_TIMEOUT_MS = 3000
private const val FAILED_HOLD_MS = 2000L

/**
 * Joiner side of NFC pairing: reader mode reads the inviter's code from its HCE service and
 * redeems it. Reader mode only runs while this screen is resumed.
 */
@Composable
fun TapToPairScreen(
    authViewModel: AuthViewModel,
    reduceMotion: Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activity = LocalContext.current as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by authViewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(NfcDialState.Searching) }
    // Guards the binder thread: one tag exchange at a time, released once that tag is closed.
    val busy = remember { AtomicBoolean(false) }

    BackHandler(onBack = onCancel)

    LaunchedEffect(uiState.pairingFeedback) {
        if (uiState.pairingFeedback is PairingFeedback.Success) phase = NfcDialState.Done
    }
    LaunchedEffect(phase) {
        if (phase == NfcDialState.Failed) {
            delay(FAILED_HOLD_MS)
            phase = NfcDialState.Searching
        }
    }

    // Runs on an NFC binder thread, so the IsoDep exchange never touches the main thread.
    val readerCallback = remember(authViewModel, scope) {
        NfcAdapter.ReaderCallback { tag ->
            if (!busy.compareAndSet(false, true)) return@ReaderCallback
            val isoDep = IsoDep.get(tag)
            if (isoDep == null) {
                busy.set(false)
                return@ReaderCallback
            }
            fun release() {
                runCatching { isoDep.close() }
                busy.set(false)
            }
            val code = try {
                isoDep.connect()
                isoDep.timeout = ISO_DEP_TIMEOUT_MS
                NfcInvite.parseCodeResponse(isoDep.transceive(NfcInvite.selectApdu()))
            } catch (e: Exception) {
                // The phones slid apart mid-read: keep searching rather than flash a failure.
                release()
                return@ReaderCallback
            }
            if (code == null) {
                release()
                scope.launch {
                    phase = NfcDialState.Failed
                    authViewModel.reportPairingFailure("Couldn't read an invite. Open Invite on your partner's phone and tap again.")
                }
                return@ReaderCallback
            }
            scope.launch { phase = NfcDialState.Connecting }
            val accepted = authViewModel.redeemFromNfc(code) { ok ->
                // Plain thread, not the composition scope: on success this screen has already left
                // composition, and the tag must still be answered and closed. The inviter treats it as a hint.
                thread(name = "nfc-pair-result") {
                    runCatching { isoDep.transceive(NfcInvite.resultApdu(ok)) }
                    release()
                }
                if (!ok) phase = NfcDialState.Failed
            }
            if (!accepted) release()
        }
    }

    DisposableEffect(lifecycleOwner, activity, readerCallback) {
        val adapter = activity?.let { NfcAdapter.getDefaultAdapter(it) }
        if (activity == null || adapter == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { adapter.enableReaderMode(activity, readerCallback, READER_FLAGS, null) }
                Lifecycle.Event.ON_PAUSE -> runCatching { adapter.disableReaderMode(activity) }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { adapter.disableReaderMode(activity) }
        }
    }

    val status = when (phase) {
        NfcDialState.Searching -> "Searching for your partner's phone…"
        NfcDialState.Connecting -> "Connecting…"
        NfcDialState.Done -> "Connected"
        NfcDialState.Failed -> uiState.errorMessage ?: "Couldn't connect. Try again."
    }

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
                status = status,
                state = phase,
                reduceMotion = reduceMotion
            )
            Spacer(Modifier.height(16.dp))
            VeriTextAction(lead = "", action = "Cancel", onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}
