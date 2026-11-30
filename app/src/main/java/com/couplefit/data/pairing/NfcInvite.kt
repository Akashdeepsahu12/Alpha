package com.couplefit.data.pairing

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface NfcInviteEvent {
    data object Served : NfcInviteEvent
    data class Result(val ok: Boolean) : NfcInviteEvent
}

/**
 * NFC pairing protocol. The inviter's phone acts as an HCE card that answers SELECT with its
 * 6-digit code; the joiner's phone reads it and, while still in the field, reports back whether
 * the redeem worked.
 */
object NfcInvite {

    private val aid = byteArrayOf(
        0xF0.toByte(), 0x43, 0x4F, 0x55, 0x50, 0x4C, 0x45, 0x46, 0x49, 0x54
    )
    private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
    private val SW_FILE_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
    private val SW_INS_NOT_SUPPORTED = byteArrayOf(0x6D, 0x00)
    private const val CODE_LENGTH = 6
    private const val SERVED_WINDOW_MS = 60_000L

    val AID: ByteArray get() = aid.copyOf()

    fun selectApdu(): ByteArray =
        byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) + aid + 0x00.toByte()

    fun resultApdu(ok: Boolean): ByteArray =
        byteArrayOf(0x80.toByte(), 0x10, 0x00, 0x00, 0x01, (if (ok) 0x00 else 0x01).toByte())

    fun parseCodeResponse(response: ByteArray): String? {
        if (response.size != CODE_LENGTH + 2) return null
        if (response[CODE_LENGTH] != SW_OK[0] || response[CODE_LENGTH + 1] != SW_OK[1]) return null
        val digits = response.copyOfRange(0, CODE_LENGTH)
        if (!digits.all { it in 0x30..0x39 }) return null
        return String(digits, Charsets.US_ASCII)
    }

    fun respond(apdu: ByteArray, code: String?): Pair<ByteArray, NfcInviteEvent?> = when {
        isSelect(apdu) -> {
            val digits = code?.takeIf { it.length == CODE_LENGTH && it.all { c -> c in '0'..'9' } }
            if (digits == null) SW_FILE_NOT_FOUND.copyOf() to null
            else digits.toByteArray(Charsets.US_ASCII) + SW_OK to NfcInviteEvent.Served
        }
        isResult(apdu) -> SW_OK.copyOf() to NfcInviteEvent.Result(ok = apdu[5] == 0x00.toByte())
        else -> SW_INS_NOT_SUPPORTED.copyOf() to null
    }

    @Volatile
    var activeCode: String? = null

    // 0 = never served. Internal so tests can reset process state between cases.
    @Volatile
    internal var servedAt: Long = 0L

    fun servedRecently(now: Long = System.currentTimeMillis()): Boolean =
        servedAt > 0L && now - servedAt in 0..SERVED_WINDOW_MS

    /** Ends the NFC window early, so a later QR or typed-code link isn't mistaken for a tap. */
    fun forgetServe() {
        servedAt = 0L
    }

    private val _events = MutableSharedFlow<NfcInviteEvent>(
        extraBufferCapacity = 4,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<NfcInviteEvent> = _events.asSharedFlow()

    fun handle(apdu: ByteArray): ByteArray {
        val (response, event) = respond(apdu, activeCode)
        when (event) {
            NfcInviteEvent.Served -> {
                servedAt = System.currentTimeMillis()
                _events.tryEmit(event)
            }
            // A result from a reader we never served is noise from some other device.
            is NfcInviteEvent.Result -> if (servedRecently()) _events.tryEmit(event)
            null -> Unit
        }
        return response
    }

    // 00 A4 04 00 Lc <AID> [Le]
    private fun isSelect(apdu: ByteArray): Boolean {
        if (apdu.size != 5 + aid.size && apdu.size != 6 + aid.size) return false
        if (apdu[0] != 0x00.toByte() || apdu[1] != 0xA4.toByte() || apdu[2] != 0x04.toByte() || apdu[3] != 0x00.toByte()) return false
        if (apdu[4] != aid.size.toByte()) return false
        return apdu.copyOfRange(5, 5 + aid.size).contentEquals(aid)
    }

    // 80 10 00 00 01 {00 | 01}
    private fun isResult(apdu: ByteArray): Boolean =
        apdu.size == 6 &&
            apdu[0] == 0x80.toByte() && apdu[1] == 0x10.toByte() && apdu[2] == 0x00.toByte() &&
            apdu[3] == 0x00.toByte() && apdu[4] == 0x01.toByte() &&
            (apdu[5] == 0x00.toByte() || apdu[5] == 0x01.toByte())
}
