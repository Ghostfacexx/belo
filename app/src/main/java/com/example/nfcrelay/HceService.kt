package com.example.nfcrelay.hce

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.util.Log
import com.example.nfcrelay.net.RelayClient
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

class HceService : HostApduService() {

    override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
        // Forward APDU to relay, wait for response from READER device.
        return try {
            val client = RelayClient.instanceOrNull()
                ?: return STATUS_6F00 // Not connected
            val timeoutMs = 1000L
            var response: ByteArray? = null
            runBlocking {
                response = client.sendApduAndWait(commandApdu, timeoutMs)
            }
            response ?: STATUS_6F00
        } catch (t: Throwable) {
            Log.e("HceService", "APDU error", t)
            STATUS_6F00
        }
    }

    override fun onDeactivated(reason: Int) {
        Log.i("HceService", "Deactivated: $reason")
    }

    companion object {
        private val STATUS_6F00 = byteArrayOf(0x6F.toByte(), 0x00.toByte())
    }
}
