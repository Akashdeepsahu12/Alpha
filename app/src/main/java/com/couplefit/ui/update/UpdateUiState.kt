package com.couplefit.ui.update

import androidx.compose.animation.core.FastOutLinearInEasing

/**
 * Every visual state of [HoldToChargeUpdateOverlay]. [AppUpdateViewModel] never emits [Charging]: the overlay
 * derives it from the finger, so a hold costs no round trip through the ViewModel.
 */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data class Charging(val progress: Float) : UpdateUiState
    /** Full charge: the pop and shimmer play for [HoldToCharge.CELEBRATION_MS] before the download starts. */
    data object Charged : UpdateUiState
    data class Downloading(val progress: Float) : UpdateUiState
    data object ReadyToInstall : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/** Timing, haptic rhythm and copy of the hold-to-charge gesture, kept pure so tests can pin them. */
internal object HoldToCharge {
    const val CHARGE_MS = 1500
    const val QUICK_TAP_MS = 200L
    const val CELEBRATION_MS = 450L

    /** A light tick every 12% up to 60%, then every 6% from 70%: the last stretch buzzes faster. */
    val TICKS = floatArrayOf(0.12f, 0.24f, 0.36f, 0.48f, 0.60f, 0.70f, 0.76f, 0.82f, 0.88f, 0.94f)

    fun ticksCrossed(charge: Float): Int = TICKS.count { charge >= it }

    /** Charge for a linear fraction of the hold. Accelerating: the last fifth of the hold fills about 30%. */
    fun charge(hold: Float): Float = FastOutLinearInEasing.transform(hold.coerceIn(0f, 1f))

    /** Whole percent, rounded down (0.996 reads 99, never an early 100). The epsilon keeps 0.57f at 57. */
    fun percent(progress: Float): Int = (progress.coerceIn(0f, 1f) * 100f + 0.001f).toInt()

    fun isChargeable(state: UpdateUiState): Boolean =
        state is UpdateUiState.Idle || state is UpdateUiState.Error || state is UpdateUiState.Charging

    fun headline(version: String, state: UpdateUiState): String = when (state) {
        UpdateUiState.Charged, is UpdateUiState.Downloading -> "Powering up $version"
        UpdateUiState.ReadyToInstall -> "$version is ready"
        else -> "Hold to power up $version"
    }

    fun subtitle(state: UpdateUiState): String = when (state) {
        UpdateUiState.Idle -> "Press & hold the badge to install"
        is UpdateUiState.Charging -> "Press & hold to charge and install • ${percent(state.progress)}% Charged"
        UpdateUiState.Charged -> "Charged. Starting the download…"
        is UpdateUiState.Downloading -> "Downloading update…"
        UpdateUiState.ReadyToInstall -> "Tap the badge to install"
        is UpdateUiState.Error -> state.message
    }
}
