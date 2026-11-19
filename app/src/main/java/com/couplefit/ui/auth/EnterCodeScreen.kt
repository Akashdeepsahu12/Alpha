package com.couplefit.ui.auth

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.couplefit.ui.theme.CoupleFitHaptics
import com.couplefit.ui.theme.VeriPalette
import com.couplefit.ui.veri.DotMatrixNumber
import com.couplefit.ui.veri.PairingErrorCard
import com.couplefit.ui.veri.VeriBackChip
import com.couplefit.ui.veri.VeriLeadTitle
import com.couplefit.ui.veri.VeriPillButton
import com.couplefit.ui.veri.VeriRise
import com.couplefit.ui.veri.VeriTextAction

/** Six dot-matrix slots over a hidden numeric field; each digit forms with a haptic tick. */
@Composable
fun EnterCodeScreen(
    authViewModel: AuthViewModel,
    onNavigateToInvite: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val uiState by authViewModel.uiState.collectAsState()
    val code = uiState.enteredCode

    val submit = {
        focusManager.clearFocus()
        if (code.length == 6) authViewModel.redeemCode(code)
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
                Text("Enter the\ncode.", color = MaterialTheme.colorScheme.onBackground, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp)
            }
            Spacer(Modifier.height(14.dp))
            VeriRise(index = 1, reduceMotion = false) {
                VeriLeadTitle(lead = "Your partner's six digits.", main = "Enter them to link your accounts.", size = 16)
            }
            Spacer(Modifier.height(32.dp))

            VeriRise(index = 2, reduceMotion = false) {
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
                        ?.let { authViewModel.updateEnteredCode(it) }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(Modifier.height(20.dp))
            VeriPillButton(
                text = "Connect with partner",
                filled = true,
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                enabled = code.length == 6 && !uiState.isLoading,
                loading = uiState.isLoading,
                onClick = submit,
                modifier = Modifier.fillMaxWidth()
            )

            AnimatedVisibility(visible = uiState.errorMessage != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                uiState.errorMessage?.let { PairingErrorCard(error = it, modifier = Modifier.padding(top = 16.dp)) }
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
