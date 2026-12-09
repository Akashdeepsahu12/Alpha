package com.couplefit.ui.update

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.couplefit.data.update.AppUpdateInfo
import com.couplefit.data.update.AppUpdateRepository
import com.couplefit.data.update.UpdateVerificationException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import javax.inject.Inject

/** Checks once per launch for a newer release and runs the charge, download and install flow for it. */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val repository: AppUpdateRepository
) : ViewModel() {

    private val _update = MutableStateFlow<AppUpdateInfo?>(null)
    /** The update to offer; null when there is none, it is snoozed, or the user chose "Remind me later". */
    val update: StateFlow<AppUpdateInfo?> = _update.asStateFlow()

    private val _uiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var apk: File? = null
    private var work: Job? = null

    init {
        viewModelScope.launch {
            try {
                val info = repository.checkForUpdate() ?: return@launch
                if (info.isMandatory || !repository.isSnoozed(info.versionName)) _update.value = info
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Update check failed")
            }
        }
    }

    /** Full charge (or the accessibility action): a short celebration, then download and check the APK. */
    fun startUpdate() {
        val info = _update.value ?: return
        if (work?.isActive == true || _uiState.value is UpdateUiState.ReadyToInstall) return
        work = viewModelScope.launch {
            _uiState.value = UpdateUiState.Charged
            delay(HoldToCharge.CELEBRATION_MS)
            _uiState.value = UpdateUiState.Downloading(0f)
            _uiState.value = try {
                // Progress arrives on the download thread; a late tick must not undo "Remind me later".
                apk = repository.download(info) { p ->
                    _uiState.update { if (it is UpdateUiState.Downloading) UpdateUiState.Downloading(p) else it }
                }
                UpdateUiState.ReadyToInstall
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateVerificationException) {
                ensureActive()
                Timber.w(e, "Update rejected")
                UpdateUiState.Error("That download wasn't a genuine Alpha update, so it was deleted. Hold to try again.")
            } catch (e: Exception) {
                // Cancelling closes the connection, so a cancelled download can surface as an IOException.
                ensureActive()
                Timber.w(e, "Update download failed")
                UpdateUiState.Error("The download stopped. Check your connection, then hold to try again.")
            }
        }
    }

    /** Opens Android's installer for the checked APK; [launch] is the Activity's startActivity. */
    fun install(launch: (Intent) -> Unit) {
        val file = apk ?: return
        if (!file.exists()) {
            // Android may clear the cache while the app waits in the background.
            apk = null
            _uiState.value = UpdateUiState.Error("The download was cleared. Hold to download it again.")
            return
        }
        try {
            launch(repository.installIntent(file))
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No package installer")
            _uiState.value = UpdateUiState.Error("Android couldn't open its installer. Hold to download again.")
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "The installer can't be given the download")
            _uiState.value = UpdateUiState.Error("Android couldn't open its installer. Hold to download again.")
        }
    }

    /** "Remind me later": stop any download and hide this version for a day. Ignored while mandatory. */
    fun dismiss() {
        val info = _update.value ?: return
        if (info.isMandatory) return
        work?.cancel()
        _update.value = null
        _uiState.value = UpdateUiState.Idle
        viewModelScope.launch {
            try {
                repository.snooze(info.versionName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't save the update snooze")
            }
        }
    }
}
