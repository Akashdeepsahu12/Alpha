package com.couplefit.data.pairing

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.nfc.NfcManager
import androidx.core.content.FileProvider
import com.couplefit.R
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.io.File

enum class NfcStatus { Unsupported, Off, Ready }

private const val TORCH_PULSE_MS = 180L

fun nfcStatus(context: Context): NfcStatus {
    val adapter = context.getSystemService(NfcManager::class.java)?.defaultAdapter
        ?: return NfcStatus.Unsupported
    return if (adapter.isEnabled) NfcStatus.Ready else NfcStatus.Off
}

fun shareInviteQr(context: Context, code: String, url: String) {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, "couplefit-invite.png")
    val qr = QrCodes.bitmap(url, 1024)
    file.outputStream().use { qr.compress(Bitmap.CompressFormat.PNG, 100, it) }
    qr.recycle()

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val appName = context.getString(R.string.app_name)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Let's move together on $appName.\n\nTap to pair: $url\n\nOr open $appName and enter code $code")
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share $appName invite QR"))
}

suspend fun scanInviteQr(context: Context): Result<String?> {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
        .build()
    return try {
        val barcode = GmsBarcodeScanning.getClient(context, options).startScan().await()
        Result.success(barcode.rawValue)
    } catch (e: CancellationException) {
        // await() reports a user-cancelled scan as CancellationException; only rethrow if we were cancelled.
        currentCoroutineContext().ensureActive()
        Result.success(null)
    } catch (e: MlKitException) {
        if (e.errorCode == MlKitException.CODE_SCANNER_CANCELLED) Result.success(null) else Result.failure(e)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun blinkTorch(context: Context) {
    val manager = context.getSystemService(CameraManager::class.java) ?: return
    val cameraId = try {
        manager.cameraIdList.firstOrNull { id ->
            val traits = manager.getCameraCharacteristics(id)
            traits.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK &&
                traits.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: Exception) {
        null
    } ?: return

    try {
        manager.setTorchMode(cameraId, true)
        delay(TORCH_PULSE_MS)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Busy camera or flash in use elsewhere: the pulse is decorative, so skip it.
        Timber.w(e, "Torch pulse skipped")
    } finally {
        runCatching { manager.setTorchMode(cameraId, false) }
    }
}
