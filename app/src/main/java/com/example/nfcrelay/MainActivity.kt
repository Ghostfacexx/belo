package com.example.nfcrelay

import android.nfc.NfcAdapter
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.nfcrelay.net.RelayClient
import com.example.nfcrelay.reader.NfcReader

class MainActivity : AppCompatActivity() {

    private var nfcAdapter: NfcAdapter? = null
    private var nfcReader: NfcReader? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)

        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val url = findViewById<EditText>(R.id.url)
        val sessionId = findViewById<EditText>(R.id.sessionId)
        val roleGroup = findViewById<RadioGroup>(R.id.roleGroup)
        val roleHce = findViewById<RadioButton>(R.id.roleHce)
        val connect = findViewById<Button>(R.id.connect)
        val status = findViewById<TextView>(R.id.status)

        connect.setOnClickListener {
            val wsUrl = url.text.toString().trim()
            val sid = sessionId.text.toString().trim()
            val role = if (roleHce.isChecked) RelayClient.Role.HCE else RelayClient.Role.READER

            RelayClient.init(applicationContext)
            RelayClient.connect(wsUrl, sid, role,
                onState = { s -> runOnUiThread { status.text = "Status: $s" } },
                onError = { e -> runOnUiThread { status.text = "Error: ${e.message}" } }
            )

            if (role == RelayClient.Role.READER) {
                val adapter = nfcAdapter
                if (adapter == null || !adapter.isEnabled) {
                    Toast.makeText(this, "NFC not available or disabled", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                nfcReader = NfcReader(this, adapter)
                nfcReader?.enable()
                Toast.makeText(this, "READER mode enabled. Tap your tag/reader.", Toast.LENGTH_LONG).show()
            } else {
                nfcReader?.disable()
                nfcReader = null
                Toast.makeText(this, "HCE mode active. Present to reader that selects your AID.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nfcReader?.enable()
    }

    override fun onPause() {
        super.onPause()
        nfcReader?.disable()
    }
}
