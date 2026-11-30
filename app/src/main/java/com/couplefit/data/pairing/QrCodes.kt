package com.couplefit.data.pairing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.roundToInt

object QrCodes {

    private const val INK = 0xFF08080E.toInt()
    private const val PAPER = 0xFFFFFFFF.toInt()
    private const val MAX_HEADER_PIXELS = 50_000_000L
    private const val MAX_DECODE_SIDE = 1600

    private val encodeHints = mapOf(
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
        EncodeHintType.MARGIN to 4
    )

    // MultiFormatReader, not QRCodeReader: only it honours ALSO_INVERTED (dark-mode screenshots).
    private val decodeHints = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.ALSO_INVERTED to true
    )

    fun encode(text: String, sizePx: Int): BitMatrix =
        QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, sizePx, sizePx, encodeHints)

    fun decode(argb: IntArray, width: Int, height: Int): String? = try {
        val source = RGBLuminanceSource(width, height, argb)
        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), decodeHints).text
    } catch (e: ReaderException) {
        null
    }

    fun bitmap(text: String, sizePx: Int): Bitmap {
        val matrix = encode(text, sizePx)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                pixels[row + x] = if (matrix[x, y]) INK else PAPER
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** Gallery images are untrusted: the size is checked from the header before any pixels are allocated. */
    suspend fun decodeUri(context: Context, uri: Uri): String? = withContext(Dispatchers.Default) {
        try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val image = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                if (w.toLong() * h > MAX_HEADER_PIXELS) throw IOException("Image too large to scan")
                val longest = maxOf(w, h)
                if (longest > MAX_DECODE_SIDE) {
                    val scale = MAX_DECODE_SIDE.toFloat() / longest
                    decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val width = image.width
            val height = image.height
            val pixels = IntArray(width * height)
            image.getPixels(pixels, 0, width, 0, 0, width, height)
            image.recycle()
            decode(pixels, width, height)
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }
}
