package com.couplefit.service

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.couplefit.data.pairing.NfcInvite

/** HCE card for NFC partner pairing. All protocol logic lives in [NfcInvite]; never log APDUs, they carry the code. */
class PairingApduService : HostApduService() {

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray =
        NfcInvite.handle(commandApdu ?: ByteArray(0))

    override fun onDeactivated(reason: Int) = Unit
}
