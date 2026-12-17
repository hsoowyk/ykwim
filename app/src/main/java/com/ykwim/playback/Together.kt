package com.ykwim.playback

import com.ykwim.data.Http
import com.ykwim.data.Prefs
import com.ykwim.data.Song
import com.ykwim.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/**
 * Listen Together on Metrolist's protocol (metroserver): a WebSocket of protobuf envelopes.
 * Rooms are shared with Metrolist, SimpMusic, meofishes and other ykwim users.
 * The host controls playback; listeners follow, ask to join and can suggest songs.
 */
object Together {
    const val SERVER = "wss://metroserverx.meowery.eu/ws"
    private const val VERSION = "ykwim/1.0"

    data class User(val id: String, val name: String, val host: Boolean = false, val connected: Boolean = true)
    data class Suggestion(val id: String, val from: String, val song: Song)
    data class Room(
        val code: String = "",
        val hosting: Boolean = false,
        val connected: Boolean = false,
        val status: String = "",
        val users: List<User> = emptyList(),
        val pending: List<User> = emptyList(),
        val suggestions: List<Suggestion> = emptyList(),
    ) {
        val hostName get() = users.firstOrNull { it.host }?.name.orEmpty()
        val link get() = "https://metrolist.cc/listen?code=$code"
    }

    private val _room = MutableStateFlow<Room?>(null)
    val room: StateFlow<Room?> = _room

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ws: WebSocket? = null
    private var jobs = mutableListOf<Job>()
    private var reqId = 0L
    private var pingSeq = 0L
    private var hostSeq = 0L
    @Volatile private var offset = 0L // server clock − local clock
    private var userId = ""
    private var token = ""
    private var revision = 0L
    private var applying = false
    private var trackId: String? = null
    /** Guest: last known room playback (pos at server time [at]). */
    private var remotePos = 0L; private var remoteAt = 0L; private var remotePlaying = false

    private fun name() = Prefs.nickname.value.ifBlank { "ykwim listener" }
    private fun serverNow() = System.currentTimeMillis() + offset
    private fun update(f: (Room) -> Room) { _room.value = _room.value?.let(f) }

    // ── Public API ───────────────────────────────────────────────────────────

    fun host() = connect(Room(status = "Opening a room…", hosting = true)) { send("create_room", Pb().str(1, name())) }

    fun join(input: String) {
        val code = Regex("code=([A-Za-z0-9]+)").find(input)?.groupValues?.get(1) ?: input.trim()
        connect(Room(code = code.uppercase(), status = "Asking the host to let you in…")) { send("join_room", Pb().str(1, code.uppercase()).str(2, name())) }
    }

    fun leave() {
        runCatching { send("leave_room", Pb()) }
        close()
        _room.value = null
    }

    fun approve(id: String) { send("approve_join", Pb().str(1, id)); update { r -> r.copy(pending = r.pending.filterNot { it.id == id }) } }
    fun reject(id: String) { send("reject_join", Pb().str(1, id).str(2, "Not now")); update { r -> r.copy(pending = r.pending.filterNot { it.id == id }) } }
    fun kick(id: String) = send("kick_user", Pb().str(1, id).str(2, "Removed by host"))
    fun makeHost(id: String) = send("transfer_host", Pb().str(1, id))

    fun approveSuggestion(s: Suggestion) {
        send("approve_suggestion", Pb().str(1, s.id))
        PlayerConnection.playNext(s.song)
        update { r -> r.copy(suggestions = r.suggestions - s) }
    }
    fun rejectSuggestion(s: Suggestion) { send("reject_suggestion", Pb().str(1, s.id).str(2, "")); update { r -> r.copy(suggestions = r.suggestions - s) } }

    /** Listener: propose a song to the host. */
    fun suggest(song: Song) = send("suggest_track", Pb().bytes(1, track(song, suggestedBy = name())))

    val isGuest get() = _room.value?.let { it.code.isNotEmpty() && !it.hosting && it.connected } == true

    /** Called by PlayerConnection when the user seeks. */
    fun onLocalSeek(ms: Long) {
        val r = _room.value ?: return
        if (r.hosting && !applying && trackId != null) playback("seek", positionMs = ms)
    }

    // ── Connection ───────────────────────────────────────────────────────────

    private fun connect(initial: Room, then: () -> Unit) {
        close()
        _room.value = initial
        open(then)
    }

    private fun open(then: () -> Unit) {
        var negotiated = false
        val req = Request.Builder().url(SERVER).header("User-Agent", VERSION).build()
        ws = Http.client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val caps = Pb().bool(1, true).bool(2, true).str(3, VERSION)
                listOf("request_id", "server_restarting", "suggestion_ack", "replace_queue", "host_sequence", "track_revision").forEach { caps.str(4, it) }
                webSocket.send(envelope("client_capabilities", caps.bytes()))
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val (type, payload) = decodeEnvelope(bytes.toByteArray()) ?: return
                scope.launch {
                    if (!negotiated) {
                        if (type == "server_capabilities") {
                            negotiated = true
                            update { it.copy(connected = true) }
                            startLoops(); then()
                        } else if (type == "error") fail(PbMsg(payload).str(2).ifBlank { "Server said no" })
                        return@launch
                    }
                    handle(type, PbMsg(payload), payload)
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("together", "connection failed", t)
                scope.launch { if (ws === webSocket) dropped(t.message ?: "connection lost") }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                scope.launch { if (ws === webSocket) dropped(reason.ifBlank { "closed" }) }
            }
        })
    }

    private fun dropped(why: String) {
        val r = _room.value ?: return
        jobs.forEach { it.cancel() }; jobs.clear(); ws = null
        if (r.code.isNotEmpty() && token.isNotEmpty()) {
            update { it.copy(connected = false, status = "Reconnecting…") }
            scope.launch { delay(3000); if (_room.value != null) open { send("reconnect", Pb().str(1, token)) } }
        } else fail("Couldn't reach the room server ($why)")
    }

    private fun fail(msg: String) {
        Log.w("together", msg)
        close()
        _room.value = Room(status = msg)
    }

    private fun close() {
        jobs.forEach { it.cancel() }; jobs.clear()
        ws?.close(1000, null); ws = null
        userId = ""; token = ""; trackId = null; revision = 0; hostSeq = 0
    }

    private fun startLoops() {
        jobs += scope.launch { while (isActive) { send("ping", Pb().i64(1, System.currentTimeMillis()).u64(2, ++pingSeq)); delay(5000) } }
        // Host: mirror local playback to the room.
        jobs += scope.launch {
            PlayerConnection.ui.map { it.current?.id to it.playing }.distinctUntilChanged().collect { (id, playing) ->
                val r = _room.value ?: return@collect
                if (!r.hosting || applying || r.code.isEmpty() || id == null) return@collect
                if (id != trackId) shareCurrent() else playback(if (playing) "play" else "pause", positionMs = PlayerConnection.positionMs)
            }
        }
        // Listener: gentle drift correction against the room clock.
        jobs += scope.launch {
            while (isActive) {
                delay(3000)
                val r = _room.value ?: continue
                if (r.hosting || !remotePlaying || trackId == null || PlayerConnection.ui.value.current?.id != trackId) continue
                val target = projected(remotePos, remoteAt, true)
                if (abs(PlayerConnection.positionMs - target) > 1500) { applying = true; PlayerConnection.seekTo(target); applying = false }
            }
        }
    }

    // ── Incoming ─────────────────────────────────────────────────────────────

    private fun handle(type: String, m: PbMsg, raw: ByteArray) {
        if (type != "pong" && type != "ack") Log.d("together", "← $type")
        when (type) {
            "pong" -> {
                val now = System.currentTimeMillis(); val sent = m.i64(1); val recv = m.i64(2); val sendT = m.i64(3)
                if (sent > 0 && recv > 0) offset = ((recv - sent) + (sendT - now)) / 2
            }
            "room_created" -> {
                userId = m.str(2); token = m.str(3)
                update { it.copy(code = m.str(1), hosting = true, status = "", users = listOf(User(userId, name(), host = true))) }
                shareCurrent()
            }
            "join_approved", "reconnected" -> {
                userId = m.str(2)
                if (type == "join_approved") token = m.str(3)
                val st = PbMsg(if (type == "join_approved") m.raw(4) else m.raw(3))
                val users = st.all(3).map { PbMsg(it).let { u -> User(u.str(1), u.str(2), u.bool(3), u.bool(4)) } }
                val isHost = if (type == "reconnected") m.bool(4) else false
                update { it.copy(code = m.str(1), hosting = isHost, connected = true, status = "", users = users) }
                applyState(st.raw(4).takeIf { it.isNotEmpty() }, st.bool(5), st.i64(6), st.i64(7), st.u64(10))
            }
            "join_rejected" -> fail("The host didn't let you in" + m.str(1).let { if (it.isBlank()) "" else ": $it" })
            "kicked" -> fail("You were removed from the room" + m.str(1).let { if (it.isBlank()) "" else ": $it" })
            "join_request" -> update { r -> r.copy(pending = r.pending.filterNot { it.id == m.str(1) } + User(m.str(1), m.str(2))) }
            "user_joined", "user_reconnected" -> {
                update { r -> r.copy(users = r.users.filterNot { it.id == m.str(1) } + User(m.str(1), m.str(2)), pending = r.pending.filterNot { it.id == m.str(1) }) }
                if (type == "user_joined" && _room.value?.hosting == true) shareCurrent()
            }
            "user_left" -> update { r -> r.copy(users = r.users.filterNot { it.id == m.str(1) }) }
            "user_disconnected" -> update { r -> r.copy(users = r.users.map { if (it.id == m.str(1)) it.copy(connected = false) else it }) }
            "host_changed" -> {
                val hostId = m.str(1)
                update { r -> r.copy(hosting = hostId == userId, users = r.users.map { it.copy(host = it.id == hostId) }) }
                if (hostId == userId) shareCurrent()
            }
            "sync_playback" -> if (_room.value?.hosting == false) applyAction(m)
            "sync_state" -> if (_room.value?.hosting == false) applyState(m.raw(1).takeIf { it.isNotEmpty() }, m.bool(2), m.i64(3), m.i64(4), m.u64(7))
            "suggestion_received" -> {
                val s = Suggestion(m.str(1), m.str(3), song(PbMsg(m.raw(4))))
                update { r -> r.copy(suggestions = r.suggestions + s) }
            }
            "suggestion_approved" -> update { it.copy(status = "Your suggestion was added: " + song(PbMsg(m.raw(2))).title) }
            "suggestion_rejected" -> update { it.copy(status = "Your suggestion wasn't accepted") }
            "error" -> {
                val code = m.str(1)
                Log.w("together", "server error $code: ${m.str(2)}")
                if (code != "stale_action" && code != "stale_track") update { it.copy(status = m.str(2).ifBlank { code }) }
            }
            "server_restarting" -> update { it.copy(status = "Server restarting, hang on…") }
        }
    }

    private fun projected(pos: Long, at: Long, playing: Boolean): Long {
        if (playing && at > 0) { val d = serverNow() - at; if (d in 1..59_999) return pos + d }
        return pos
    }

    private fun applyState(trackBytes: ByteArray?, playing: Boolean, pos: Long, at: Long, rev: Long) {
        revision = rev
        val t = trackBytes ?: return
        remotePos = pos; remoteAt = at; remotePlaying = playing
        playRemote(song(PbMsg(t)), projected(pos, at, playing), playing)
    }

    private fun applyAction(a: PbMsg) {
        revision = a.u64(10)
        val action = a.str(1)
        val tr = a.raw(4).takeIf { it.isNotEmpty() }?.let { song(PbMsg(it)) }
        val at = a.i64(11).takeIf { it > 0 } ?: a.i64(9)
        val pos = a.i64(3)
        Log.d("together", "host: $action ${a.str(2)} @${pos / 1000}s")
        when (action) {
            "change_track" -> if (tr != null) { remotePos = pos; remoteAt = at; remotePlaying = true; playRemote(tr, pos, true) }
            "play" -> {
                remotePos = pos; remoteAt = at; remotePlaying = true
                val p = projected(pos, at, true)
                if (tr != null && a.str(2) != trackId) playRemote(tr, p, true)
                else withApplying { PlayerConnection.seekTo(p); PlayerConnection.setPlaying(true) }
            }
            "pause" -> { remotePos = pos; remoteAt = at; remotePlaying = false; withApplying { PlayerConnection.setPlaying(false); PlayerConnection.seekTo(pos) } }
            "seek" -> { remotePos = pos; remoteAt = at; withApplying { PlayerConnection.seekTo(projected(pos, at, remotePlaying)) } }
        }
    }

    private inline fun withApplying(f: () -> Unit) { applying = true; try { f() } finally { applying = false } }

    private fun playRemote(s: Song, pos: Long, playing: Boolean) {
        if (s.id != trackId || PlayerConnection.ui.value.current?.id != s.id) {
            trackId = s.id
            withApplying { PlayerConnection.play(listOf(s)) }
            val rev = revision
            scope.launch {
                // Wait for the song to load, jump to the room position, tell the room we're ready.
                delay(1800)
                withApplying {
                    PlayerConnection.seekTo(projected(remotePos, remoteAt, remotePlaying))
                    PlayerConnection.setPlaying(playing)
                }
                send("buffer_ready", Pb().str(1, s.id).u64(2, rev))
            }
            return
        }
        withApplying { PlayerConnection.seekTo(pos); PlayerConnection.setPlaying(playing) }
    }

    // ── Outgoing ─────────────────────────────────────────────────────────────

    private fun shareCurrent() {
        val r = _room.value ?: return
        if (!r.hosting || r.code.isEmpty()) return
        val ui = PlayerConnection.ui.value
        val s = ui.current ?: return
        trackId = s.id
        playback("change_track", song = s)
        playback(if (ui.playing) "play" else "pause", song = s, positionMs = PlayerConnection.positionMs)
    }

    private fun playback(action: String, song: Song? = null, positionMs: Long = 0) {
        val id = song?.id ?: trackId ?: return
        val p = Pb().str(1, action).str(2, id).i64(3, positionMs)
        song?.let { p.bytes(4, track(it)) }
        if (action == "play" || action == "seek") p.i64(11, serverNow())
        p.u64(14, ++hostSeq)
        send("playback_action", p)
    }

    private fun send(type: String, p: Pb) { ws?.send(envelope(type, p.bytes())) }

    private fun envelope(type: String, payload: ByteArray): ByteString =
        Pb().str(1, type).bytes(2, payload).u64(4, ++reqId).bytes().toByteString()

    private fun decodeEnvelope(b: ByteArray): Pair<String, ByteArray>? = runCatching {
        val m = PbMsg(b)
        var payload = m.raw(2)
        if (m.bool(3) && payload.isNotEmpty()) payload = GZIPInputStream(payload.inputStream()).use { it.readBytes() }
        m.str(1) to payload
    }.getOrNull()

    private fun track(s: Song, suggestedBy: String = ""): Pb =
        Pb().str(1, s.id).str(2, s.title).str(3, s.artist).i64(5, s.durationSec * 1000).str(6, s.thumb).str(7, suggestedBy)

    private fun song(t: PbMsg) = Song(t.str(1), t.str(2), t.str(3), t.str(6), t.i64(5) / 1000)
}

// ── Minimal protobuf wire format (enough for metroproto) ─────────────────────

class Pb {
    private val out = ByteArrayOutputStream()
    private fun varint(v: Long) { var x = v; while (x and 0x7FL.inv() != 0L) { out.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 }; out.write(x.toInt()) }
    private fun tag(n: Int, wire: Int) = varint(((n shl 3) or wire).toLong())
    fun u64(n: Int, v: Long) = apply { if (v != 0L) { tag(n, 0); varint(v) } }
    fun i64(n: Int, v: Long) = u64(n, v)
    fun bool(n: Int, v: Boolean) = apply { if (v) u64(n, 1) }
    fun bytes(n: Int, v: ByteArray) = apply { if (v.isNotEmpty()) { tag(n, 2); varint(v.size.toLong()); out.write(v) } }
    fun bytes(n: Int, v: Pb) = bytes(n, v.bytes())
    fun str(n: Int, v: String) = apply { if (v.isNotEmpty()) bytes(n, v.encodeToByteArray()) }
    fun bytes(): ByteArray = out.toByteArray()
}

class PbMsg(b: ByteArray) {
    private val fields = HashMap<Int, MutableList<Any>>()
    init {
        var i = 0
        fun varint(): Long { var r = 0L; var s = 0; while (true) { val x = b[i++].toInt() and 0xFF; r = r or ((x and 0x7F).toLong() shl s); if (x and 0x80 == 0) return r; s += 7 } }
        runCatching {
            while (i < b.size) {
                val key = varint(); val n = (key ushr 3).toInt()
                val v: Any = when ((key and 7).toInt()) {
                    0 -> varint()
                    1 -> { var r = 0L; for (k in 0 until 8) r = r or ((b[i + k].toLong() and 0xFF) shl (8 * k)); i += 8; r }
                    2 -> { val len = varint().toInt(); val r = b.copyOfRange(i, i + len); i += len; r }
                    5 -> { var r = 0L; for (k in 0 until 4) r = r or ((b[i + k].toLong() and 0xFF) shl (8 * k)); i += 4; r }
                    else -> return@runCatching
                }
                fields.getOrPut(n) { mutableListOf() }.add(v)
            }
        }
    }
    fun raw(n: Int): ByteArray = fields[n]?.lastOrNull() as? ByteArray ?: ByteArray(0)
    fun str(n: Int): String = raw(n).decodeToString()
    fun u64(n: Int): Long = fields[n]?.lastOrNull() as? Long ?: 0L
    fun i64(n: Int) = u64(n)
    fun bool(n: Int) = u64(n) != 0L
    fun all(n: Int): List<ByteArray> = fields[n]?.filterIsInstance<ByteArray>().orEmpty()
}
