package com.example.nfcrelay.net
import com.example.nfcrelay.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import okhttp3.HttpUrl.Companion.toHttpUrl
import android.content.Context
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
class RelayClient private constructor(
    context: Context
) {
    enum class Role { HCE, READER }
    private val http = OkHttpClient()
    private var ws: WebSocket? = null
    private var role: Role = Role.HCE
    private var sessionId: String = ""
        val safeServer = (server?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_SERVER)
        val safeSession = (session?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_SESSION)
    private val pending = mutableMapOf<Int, CompletableDeferred<ByteArray>>()
    private var nextSeq = 1
    // Handler used by READER role: called when APDU arrives from HCE
    @Volatile
    private var apduHandler: (suspend (ByteArray) -> ByteArray)? = null
    fun setApduHandler(handler: suspend (ByteArray) -> ByteArray) {
        apduHandler = handler
    }
    fun clearApduHandler() {
        apduHandler = null
    suspend fun sendApduAndWait(apdu: ByteArray, timeoutMs: Long): ByteArray? {
        if (ws == null) return null
        val seq = synchronized(this) { nextSeq++ }
        val fut = CompletableDeferred<ByteArray>()
        pending[seq] = fut
        val payload = Base64.encodeToString(apdu, Base64.NO_WRAP)
        val json = """{"type":"apdu","seq":$seq,"payload":"$payload"}"""
        ws?.send(json)
        val res = withTimeoutOrNull(timeoutMs) { fut.await() }
        pending.remove(seq)
        return res
    fun connect(
        url: String,
        sessionId: String,
        role: Role,
        onState: (String) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        this.role = role
        this.sessionId = sessionId
        val wsUrl = url.replaceFirst("^ws://","http://").replaceFirst("^wss://","https://").toHttpUrl().newBuilder()
            .addQueryParameter("session", sessionId)
            .addQueryParameter("role", role.name)
            .build()
            .toString()
        val req = Request.Builder().url(finalWsUrl).build()
        onState("connecting")
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onState("connected")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    handleMessage(text)
                } catch (t: Throwable) {
                    Log.e("RelayClient", "handleMessage error", t)
                }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onError(t)
                onState("disconnected")
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                onState("closing: $code $reason")
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onState("closed: $code $reason")
        })
    private fun handleMessage(text: String) {
        // Super tiny JSON parsing for known fields
        if (!text.contains("\"type\"")) return
        when {
            text.contains("\"type\":\"apdu_resp\"") -> {
                val seq = text.substringAfter("\"seq\":").substringBefore(",").trim().toInt()
                val base64 = text.substringAfter("\"payload\":\"").substringBefore("\"")
                val data = Base64.decode(base64, Base64.NO_WRAP)
                pending.remove(seq)?.complete(data)
            text.contains("\"type\":\"apdu\"") && role == Role.READER -> {
                val apdu = Base64.decode(base64, Base64.NO_WRAP)
                val handler = apduHandler
                if (handler != null) {
                    // Handle in background, then send response
                    kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                        try {
                            val resp = handler.invoke(apdu)
                            val payload = Base64.encodeToString(resp, Base64.NO_WRAP)
                            val json = """{"type":"apdu_resp","seq":$seq,"payload":"$payload"}"""
                            ws?.send(json)
                        } catch (t: Throwable) {
                            Log.e("RelayClient", "APDU handler error", t)
                            val json = """{"type":"apdu_resp","seq":$seq,"payload":""}"""
                        }
                    }
                } else {
                    // No handler; send empty response
                    val json = """{"type":"apdu_resp","seq":$seq,"payload":""}"""
                    ws?.send(json)
        }
    companion object {
        @Volatile private var INSTANCE: RelayClient? = null
        fun init(context: Context) {
            if (INSTANCE == null) {
                synchronized(this) {
                    if (INSTANCE == null) {
                        INSTANCE = RelayClient(context.applicationContext)
        fun instanceOrNull(): RelayClient? = INSTANCE
        fun connect(
            url: String,
            sessionId: String,
            role: Role,
            onState: (String) -> Unit,
            onError: (Throwable) -> Unit
        ) {
            val c = INSTANCE ?: throw IllegalStateException("Call RelayClient.init(context) first")
            c.connect(url, sessionId, role, onState, onError)
}
