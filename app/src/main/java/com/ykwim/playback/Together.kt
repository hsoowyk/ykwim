package com.ykwim.playback

import com.ykwim.data.Http
import com.ykwim.data.Prefs
import com.ykwim.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * Listen Together: one phone hosts, others follow along in sync.
 * Rides on a free public MQTT broker over WebSocket, so there is no server to run.
 * Only the song id, position and nicknames travel; anyone with the room code can join.
 */
object Together {
    private const val BROKER = "wss://broker.hivemq.com:8884/mqtt"

    @Serializable data class Beat(val host: String, val song: Song?, val pos: Long, val playing: Boolean, val seq: Long)
    @Serializable data class Hello(val id: String, val name: String)

    data class Room(val code: String, val hosting: Boolean, val connected: Boolean, val members: Map<String, String>, val hostName: String = "")

    private val _room = MutableStateFlow<Room?>(null)
    val room: StateFlow<Room?> = _room

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ws: WebSocket? = null
    private var loop: Job? = null
    private val clientId = "ykwim-" + (100000..999999).random()
    private val seen = mutableMapOf<String, Pair<String, Long>>()
    private var seq = 0L
    private var lastSongId: String? = null
    private val inbox = ByteArrayOutputStream()

    private fun name() = Prefs.nickname.value.ifBlank { "someone" }
    private fun topic(code: String, leaf: String) = "ykwim/together/v1/$code/$leaf"

    fun newCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet.random() }.joinToString("")
    }

    fun host() = open(newCode(), hosting = true)
    fun join(code: String) = open(code.trim().uppercase(), hosting = false)

    fun leave() {
        val r = _room.value
        loop?.cancel(); loop = null
        if (r != null && r.hosting) runCatching { publish(topic(r.code, "beat"), ByteArray(0), retain = true) } // clear retained state
        ws?.send(byteArrayOf(0xE0.toByte(), 0).toByteString())
        ws?.close(1000, null); ws = null
        _room.value = null; seen.clear(); lastSongId = null
    }

    private fun open(code: String, hosting: Boolean) {
        leave()
        _room.value = Room(code, hosting, connected = false, members = emptyMap())
        val req = Request.Builder().url(BROKER).header("Sec-WebSocket-Protocol", "mqtt").build()
        ws = Http.client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(connectPacket().toByteString())
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                inbox.write(bytes.toByteArray()); drain(code)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    if (_room.value?.code == code) {
                        _room.value = _room.value?.copy(connected = false)
                        delay(3000); if (_room.value?.code == code) open(code, hosting)
                    }
                }
            }
        })
    }

    private fun onConnected(code: String) {
        val hosting = _room.value?.hosting ?: return
        _room.value = _room.value?.copy(connected = true)
        subscribe(topic(code, "hello"))
        if (!hosting) subscribe(topic(code, "beat"))
        loop?.cancel()
        loop = scope.launch {
            var tick = 0
            while (isActive) {
                if (tick % 10 == 0) publish(topic(code, "hello"), json.encodeToString(Hello.serializer(), Hello(clientId, name())).encodeToByteArray())
                if (hosting) sendBeat(code)
                if (tick % 15 == 0) ws?.send(byteArrayOf(0xC0.toByte(), 0).toByteString()) // ping
                val now = System.currentTimeMillis()
                seen.entries.removeAll { now - it.value.second > 35_000 }
                _room.value = _room.value?.copy(members = seen.mapValues { it.value.first })
                tick++
                delay(1000)
            }
        }
    }

    private fun sendBeat(code: String) {
        val ui = PlayerConnection.ui.value
        val beat = Beat(name(), ui.current, PlayerConnection.positionMs, ui.playing, seq++)
        publish(topic(code, "beat"), json.encodeToString(Beat.serializer(), beat).encodeToByteArray(), retain = true)
    }

    private fun onMessage(code: String, topic: String, payload: ByteArray, retained: Boolean) {
        when (topic.substringAfterLast('/')) {
            "hello" -> runCatching { json.decodeFromString(Hello.serializer(), payload.decodeToString()) }.getOrNull()?.let {
                if (it.id != clientId) seen[it.id] = it.name to System.currentTimeMillis()
            }
            "beat" -> {
                if (payload.isEmpty()) { _room.value = _room.value?.copy(hostName = "(host left)"); return }
                val b = runCatching { json.decodeFromString(Beat.serializer(), payload.decodeToString()) }.getOrNull() ?: return
                _room.value = _room.value?.copy(hostName = b.host)
                follow(b, fresh = !retained)
            }
        }
    }

    /** Guest side: match the host's song, play state and position. */
    private fun follow(b: Beat, fresh: Boolean) {
        val song = b.song ?: return
        val ui = PlayerConnection.ui.value
        if (ui.current?.id != song.id && lastSongId != song.id) {
            lastSongId = song.id
            PlayerConnection.play(listOf(song))
            return
        }
        lastSongId = song.id
        if (ui.playing != b.playing) PlayerConnection.setPlaying(b.playing)
        // Retained beats are stale; only trust live ones for position. ~150 ms for the trip.
        if (fresh && b.playing && ui.current?.id == song.id) {
            val target = b.pos + 150
            if (abs(PlayerConnection.positionMs - target) > 1200) PlayerConnection.seekTo(target)
        }
    }

    // ---- Minimal MQTT 3.1.1 (QoS 0 only).

    private fun str(s: String): ByteArray { val b = s.encodeToByteArray(); return byteArrayOf((b.size shr 8).toByte(), b.size.toByte()) + b }

    private fun packet(type: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(type)
        var len = body.size
        do { var d = len % 128; len /= 128; if (len > 0) d = d or 0x80; out.write(d) } while (len > 0)
        out.write(body)
        return out.toByteArray()
    }

    private fun connectPacket(): ByteArray =
        packet(0x10, str("MQTT") + byteArrayOf(4, 0x02, 0, 60) + str(clientId))

    private var packetId = 1
    private fun subscribe(t: String) {
        val id = packetId++
        ws?.send(packet(0x82, byteArrayOf((id shr 8).toByte(), id.toByte()) + str(t) + byteArrayOf(0)).toByteString())
    }

    private fun publish(t: String, payload: ByteArray, retain: Boolean = false) {
        ws?.send(packet(0x30 or (if (retain) 1 else 0), str(t) + payload).toByteString())
    }

    @Synchronized
    private fun drain(code: String) {
        val buf = inbox.toByteArray()
        var i = 0
        while (i < buf.size) {
            val start = i
            if (i + 2 > buf.size) break
            val head = buf[i].toInt() and 0xFF; i++
            var len = 0; var mul = 1; var ok = false
            while (i < buf.size) {
                val d = buf[i].toInt() and 0xFF; i++
                len += (d and 0x7F) * mul; mul *= 128
                if (d and 0x80 == 0) { ok = true; break }
            }
            if (!ok || i + len > buf.size) { i = start; break }
            val body = buf.copyOfRange(i, i + len); i += len
            when (head shr 4) {
                2 -> scope.launch { onConnected(code) } // CONNACK
                3 -> {
                    val tl = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
                    val t = body.copyOfRange(2, 2 + tl).decodeToString()
                    val qos = (head shr 1) and 3
                    val p = body.copyOfRange(2 + tl + if (qos > 0) 2 else 0, body.size)
                    val retained = head and 1 == 1
                    scope.launch { onMessage(code, t, p, retained) }
                }
            }
        }
        inbox.reset()
        if (i < buf.size) inbox.write(buf, i, buf.size - i)
    }
}
