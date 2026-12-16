package com.ykwim.playback

import android.content.Context
import androidx.media3.common.Player
import com.ykwim.data.Account
import com.ykwim.data.Http
import com.ykwim.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * "Listening to YouTube Music" on Discord, via the user's own Discord session (like Metrolist/Kizzy).
 * Discord doesn't officially allow this for user accounts, so it's opt-in.
 */
object Discord {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private var ws: WebSocket? = null
    private var beat: Job? = null
    @Volatile private var seq: Long? = null
    @Volatile private var ready = false
    private var last: JsonObject? = null

    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token

    fun init(context: Context) {
        app = context.applicationContext
        _token.value = sp().getString("t", null)?.let { runCatching { Account.decrypt(it) }.getOrNull() }
    }

    fun signIn(token: String) {
        _token.value = token
        sp().edit().putString("t", Account.encrypt(token)).apply()
        Prefs.discord.set(true)
    }

    fun signOut() {
        _token.value = null; sp().edit().clear().apply(); Prefs.discord.set(false); close()
    }

    private fun sp() = app.getSharedPreferences("ykwim_discord", Context.MODE_PRIVATE)

    /** Called from the playback service: mirrors what's playing into the Discord status. */
    suspend fun follow(player: Player) {
        while (true) {
            val enabled = Prefs.discord.value && _token.value != null
            if (!enabled) { if (ws != null) close() }
            else {
                if (ws == null) connect()
                val item = player.currentMediaItem
                val activity = if (item != null && player.isPlaying) {
                    val now = System.currentTimeMillis()
                    val start = now - player.currentPosition
                    val end = if (player.duration > 0) start + player.duration else 0
                    buildJsonObject {
                        put("name", "YouTube Music"); put("type", 2)
                        put("details", item.mediaMetadata.title?.toString().orEmpty().take(128))
                        put("state", "by " + item.mediaMetadata.artist?.toString().orEmpty().take(120))
                        putJsonObject("timestamps") { put("start", start); if (end > 0) put("end", end) }
                    }
                } else null
                val presence = buildJsonObject {
                    put("since", 0); put("status", "online"); put("afk", false)
                    putJsonArray("activities") { if (activity != null) add(activity) }
                }
                // Resend when the song or play state changes, or the clock drifted > 3 s.
                val changed = last?.let { prev -> !sameish(prev, presence) } ?: true
                if (ready && changed) { send(3, presence); last = presence }
            }
            delay(2000)
        }
    }

    private fun sameish(a: JsonObject, b: JsonObject): Boolean {
        fun key(o: JsonObject): Pair<String, Long> {
            val act = (o["activities"] as? kotlinx.serialization.json.JsonArray)?.firstOrNull()?.jsonObject ?: return "" to 0
            val start = act["timestamps"]?.jsonObject?.get("start")?.jsonPrimitive?.longOrNull ?: 0
            return (act["details"].toString() + act["state"]) to start
        }
        val (ka, sa) = key(a); val (kb, sb) = key(b)
        return ka == kb && kotlin.math.abs(sa - sb) < 3000
    }

    private fun connect() {
        val token = _token.value ?: return
        ready = false
        ws = Http.client.newWebSocket(Request.Builder().url("wss://gateway.discord.gg/?v=10&encoding=json").build(), object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                msg["s"]?.jsonPrimitive?.longOrNull?.let { seq = it }
                when (msg["op"]?.jsonPrimitive?.int) {
                    10 -> {
                        val interval = msg["d"]!!.jsonObject["heartbeat_interval"]!!.jsonPrimitive.longOrNull ?: 41250
                        beat?.cancel()
                        beat = scope.launch { while (true) { delay(interval); send(1, seq) } }
                        send(2, buildJsonObject {
                            put("token", token); put("capabilities", 65); put("intents", 0); put("compress", false)
                            putJsonObject("properties") { put("os", "Android"); put("browser", "Discord Android"); put("device", "ykwim") }
                        })
                    }
                    0 -> if (msg["t"]?.jsonPrimitive?.content == "READY") { ready = true; last = null }
                    7, 9 -> { close(); }
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { close() }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                // 4004 = bad token.
                if (code == 4004) scope.launch { signOut() }
                close()
            }
        })
    }

    private fun send(op: Int, d: Any?) {
        val payload = buildJsonObject {
            put("op", op)
            when (d) {
                is JsonObject -> put("d", d)
                is Long -> put("d", d)
                null -> put("d", kotlinx.serialization.json.JsonNull)
                else -> put("d", d.toString())
            }
        }
        ws?.send(payload.toString())
    }

    private fun close() {
        beat?.cancel(); beat = null
        ws?.close(1000, null); ws = null; ready = false; last = null
    }

}
