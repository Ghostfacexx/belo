package com.example.nfcrelay.reader

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.util.Log
import com.example.nfcrelay.net.RelayClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NfcReader(
    private val activity: Activity,
    private val adapter: NfcAdapter
) : NfcAdapter.ReaderCallback {

    private var isoDep: IsoDep? = null

    fun enable() {
        adapter.enableReaderMode(
            activity,
            this,
            NfcAdapter.FLAG_READER_NFC_A or
                    NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            Bundle()
        )
    }

    fun disable() {
        adapter.disableReaderMode(activity)
        disconnect()
    }

    override fun onTagDiscovered(tag: Tag?) {
        try {
            val dep = IsoDep.get(tag) ?: return
            dep.timeout = 1000 // ms
            dep.connect()
            isoDep = dep
            Log.i("NfcReader", "IsoDep connected")

            // Register APDU handler: receive APDU from HCE via relay, transceive, send response back.
            RelayClient.instanceOrNull()?.setApduHandler { apdu ->
                val current = isoDep ?: throw IllegalStateException("IsoDep not connected")
                current.transceive(apdu)
            }
        } catch (t: Throwable) {
            Log.e("NfcReader", "onTagDiscovered error", t)
            disconnect()
        }
    }

    private fun disconnect() {
        try {
            isoDep?.close()
        } catch (_: Throwable) { }
        isoDep = null
        // Clear handler to avoid sending when not connected
        RelayClient.instanceOrNull()?.clearApduHandler()
    }
}
