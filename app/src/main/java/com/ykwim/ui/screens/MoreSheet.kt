package com.ykwim.ui.screens

import androidx.compose.ui.graphics.Color
import com.ykwim.ui.components.sheetSurface
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Prefs
import com.ykwim.data.formatTime
import com.ykwim.playback.PlayerUi
import com.ykwim.playback.SleepTimer
import com.ykwim.playback.Together
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.NameField
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.delay

/** The ⋮ sheet: less-used player options. */
@Composable
fun MoreSheet(ui: PlayerUi, onClose: () -> Unit, onQueue: () -> Unit) {
    val c = Yk.colors
    val ctx = LocalContext.current
    var drag by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(com.ykwim.ui.components.Scrim).press(scaleTo = 1f, onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .graphicsLayer { translationY = drag }
                .sheetSurface()
                .press(scaleTo = 1f) {}
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { if (drag > 120) onClose(); drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) }
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(c.muted.copy(alpha = 0.5f))) }

            // Design v2 "player actions": shuffle and repeat up top, timers in chips, then rows.
            val left by com.ykwim.playback.RepeatN.left.collectAsState()
            val shuffleMode by com.ykwim.playback.PlaybackPrefs.shuffleMode.state.collectAsState()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeCard(YkIcons.shuffle, "Shuffle", if (ui.shuffle) com.ykwim.playback.ShuffleModes.MODES.getOrElse(shuffleMode) { "On" } else "Off", ui.shuffle, Modifier.weight(1f)) {
                    com.ykwim.playback.PlayerConnection.setShuffle(!ui.shuffle)
                }
                val rep = when {
                    left > 0 -> "×$left more"
                    ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ALL -> "All"
                    ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE -> "This song"
                    else -> "Off"
                }
                ModeCard(YkIcons.repeat, "Repeat", rep, ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF || left > 0, Modifier.weight(1f)) {
                    com.ykwim.playback.PlayerConnection.cycleRepeat()
                }
            }
            if (ui.shuffle) {
                Spacer(Modifier.height(8.dp))
                ChipRow(com.ykwim.playback.ShuffleModes.MODES.mapIndexed { i, m -> m to (shuffleMode == i) }) { com.ykwim.playback.PlaybackPrefs.shuffleMode.set(it) }
            }
            Section(YkIcons.repeat, "Play this again") {
                val times = listOf(1, 2, 3, 5, 10)
                ChipRow(times.map { "${it}×" to (left == it) } + listOf("∞" to (ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE && left == 0))) { i ->
                    if (i < times.size) com.ykwim.playback.PlayerConnection.repeatTimes(times[i])
                    else while (com.ykwim.playback.PlayerConnection.ui.value.repeat != androidx.media3.common.Player.REPEAT_MODE_ONE) com.ykwim.playback.PlayerConnection.cycleRepeat()
                }
            }
            Section(YkIcons.moon, "Sleep timer") { SleepRow() }
            Divider()
            var alarmOpen by remember { mutableStateOf(false) }
            var loopOpen by remember { mutableStateOf(false) }
            val at by Prefs.alarmAt.state.collectAsState()
            OptRow(YkIcons.clock, "Alarm", if (at >= 0) "Wake up to music · %02d:%02d".format(at / 60, at % 60) else "Wake up to music") { alarmOpen = !alarmOpen }
            if (alarmOpen) Box(Modifier.padding(start = 36.dp, bottom = 8.dp)) { Column { AlarmRow() } }
            val a by com.ykwim.playback.AbLoop.a.collectAsState()
            OptRow(YkIcons.repeat, "Loop a part", if (a >= 0) "On · from ${(a / 1000).formatTime()}" else "Pick where it starts and ends") { loopOpen = !loopOpen }
            if (loopOpen) Box(Modifier.padding(start = 36.dp, bottom = 8.dp)) { Column { LoopRow() } }
            OptRow(YkIcons.cast, "Output", "Play on another speaker or headphones") { openOutputSwitcher(ctx) }
            val priv by Prefs.privateSession.state.collectAsState()
            OptRow(YkIcons.hide, "Private session", "Don't learn from what I play now", trailing = { com.ykwim.ui.components.Toggle(priv) { Prefs.privateSession.set(it) } }) { Prefs.privateSession.set(!priv) }
            Divider()
            val dlDone by com.ykwim.playback.Downloads.done.collectAsState()
            val dlProg by com.ykwim.playback.Downloads.progress.collectAsState()
            OptRow(YkIcons.queue, "Queue", "${ui.queue.size} songs") { onQueue() }
            val id = ui.current?.id
            OptRow(YkIcons.download, "Download", when {
                id == null -> "Keep it offline"
                dlDone.any { it.id == id } -> "Saved offline ✓"
                id in dlProg -> "Downloading… ${((dlProg[id] ?: 0f) * 100).toInt()}%"
                else -> "Keep it offline"
            }) { ui.current?.let { com.ykwim.playback.Downloads.add(listOf(it)) } }
            OptRow(YkIcons.share, "Share", "Send a link") {
                ui.current?.let { s ->
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "${s.title} — ${s.artist}\nhttps://music.youtube.com/watch?v=${s.id}"), null))
                }
            }
            val ctx2 = LocalContext.current
            OptRow(YkIcons.pin, "Bookmark this moment", "Bookmarks and saved queues are in Library") {
                ui.current?.let { com.ykwim.playback.SongRules.bookmark(it, com.ykwim.playback.PlayerConnection.positionMs)
                    android.widget.Toast.makeText(ctx2, "Saved at ${(com.ykwim.playback.PlayerConnection.positionMs / 1000).formatTime()}", android.widget.Toast.LENGTH_SHORT).show() }
            }
            OptRow(YkIcons.people, "Listen together", "Start or join a room") { onClose(); com.ykwim.ui.Nav.open("together") }
            ui.current?.let { cur -> OptRow(YkIcons.more, "More for this song", "Playlist, radio, artist, remember speed, hide…") { onClose(); SongMenu.open(cur) } }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PlayModeRow(ui: PlayerUi) {
    val left by com.ykwim.playback.RepeatN.left.collectAsState()
    val repeatLabel = when {
        left > 0 -> "Repeat ×$left more"
        ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat all"
        ui.repeat == androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat one"
        else -> "Repeat off"
    }
    ChipRow(listOf("Shuffle" to ui.shuffle, repeatLabel to (ui.repeat != androidx.media3.common.Player.REPEAT_MODE_OFF))) { i ->
        if (i == 0) com.ykwim.playback.PlayerConnection.setShuffle(!ui.shuffle) else com.ykwim.playback.PlayerConnection.cycleRepeat()
    }
    if (ui.shuffle) {
        Spacer(Modifier.height(8.dp))
        val mode by com.ykwim.playback.PlaybackPrefs.shuffleMode.state.collectAsState()
        ChipRow(com.ykwim.playback.ShuffleModes.MODES.mapIndexed { i, m -> m to (mode == i) }) { com.ykwim.playback.PlaybackPrefs.shuffleMode.set(it) }
    }
    Spacer(Modifier.height(8.dp))
    val times = listOf(1, 2, 3, 5, 10)
    ChipRow(listOf("Play again:" to false) + times.map { "${it}×" to (left == it) }) { i ->
        if (i > 0) com.ykwim.playback.PlayerConnection.repeatTimes(times[i - 1])
    }
}

/** One slider from familiar to never-heard; steers radio and autoplay. */
@Composable
fun MoodDial() {
    val c = Yk.colors
    val mood by Prefs.mood.state.collectAsState()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Txt("Comfort", size = 12.sp, weight = FontWeight.Bold, color = c.text.copy(alpha = 0.8f))
        Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            com.ykwim.ui.components.SliderRow("", mood, 0f..1f, 0.05f, { com.ykwim.data.Brain.moodLabel(it) }) { Prefs.mood.set(it) }
        }
        Txt("Adventure", size = 12.sp, weight = FontWeight.Bold, color = c.text.copy(alpha = 0.8f))
    }
    Txt(
        when {
            mood < 0.3f -> "Radio leans on songs you already love."
            mood > 0.7f -> "Radio digs for things you've never heard."
            else -> "A mix of favorites and discoveries."
        },
        size = 12.sp, weight = FontWeight.Bold, color = c.textSoft,
    )
}

@Composable
private fun ModeCard(icon: ImageVector, title: String, sub: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Yk.colors
    val bg by androidx.compose.animation.animateColorAsState(if (on) c.accent else Color.Black, label = "mode")
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(bg).press(scaleTo = 0.96f, onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, c.text, size = 22.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Txt(title, size = 15.sp, weight = FontWeight.Bold)
            Txt(sub, size = 12.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.8f))
        }
    }
}

/** A row in a sheet: icon, title, a short line under it, something on the right. */
@Composable
internal fun OptRow(icon: ImageVector, title: String, sub: String? = null, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = Yk.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).press(scaleTo = 0.98f, onClick = onClick).padding(horizontal = 4.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, c.text, size = 22.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 15.sp, weight = FontWeight.SemiBold)
            if (sub != null) Txt(sub, size = 12.sp, weight = FontWeight.Normal, color = c.text.copy(alpha = 0.6f), maxLines = 2)
        }
        trailing?.invoke()
    }
}

@Composable
internal fun Divider() { Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(Color(0xFF262626))) }

@Composable
private fun Section(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    val c = Yk.colors
    Column(Modifier.padding(top = 14.dp)) {
        Txt(title.uppercase(), size = 11.sp, weight = FontWeight.Bold, color = c.text.copy(alpha = 0.55f), letterSpacing = 0.8.sp)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
internal fun ChipRow(items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val c = Yk.colors
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, (label, on) -> com.ykwim.ui.components.Chip(label, on = on) { onPick(i) } }
    }
}

@Composable
private fun LoopRow() {
    val c = Yk.colors
    val a by com.ykwim.playback.AbLoop.a.collectAsState()
    val b by com.ykwim.playback.AbLoop.b.collectAsState()
    ChipRow(listOf(
        (if (a >= 0) "From ${(a / 1000).formatTime()}" else "Loop from here") to (a >= 0),
        (if (b >= 0) "Until ${(b / 1000).formatTime()}" else "…until here") to (b >= 0),
        "Clear" to false,
    )) { i ->
        val pos = com.ykwim.playback.PlayerConnection.positionMs
        when (i) { 0 -> com.ykwim.playback.AbLoop.from(pos); 1 -> com.ykwim.playback.AbLoop.until(pos); else -> com.ykwim.playback.AbLoop.clear() }
    }
    Txt(if (a >= 0 && b > a) "Repeating ${(a / 1000).formatTime()} – ${(b / 1000).formatTime()} until you clear it or change songs" else "Tap at the start, then at the end of the part you want on repeat.",
        size = 12.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun AlarmRow() {
    val c = Yk.colors
    val ctx = LocalContext.current
    val at by Prefs.alarmAt.state.collectAsState()
    var pick by remember { mutableStateOf(false) }
    ChipRow(listOf((if (at >= 0) "⏰ %02d:%02d".format(at / 60, at % 60) else "Set alarm") to (at >= 0), "Off" to false)) { i ->
        if (i == 0) pick = !pick else { com.ykwim.playback.Alarm.set(ctx, -1); pick = false }
    }
    if (pick) {
        var h by remember { mutableFloatStateOf(if (at >= 0) (at / 60).toFloat() else 7f) }
        var m by remember { mutableFloatStateOf(if (at >= 0) (at % 60).toFloat() else 30f) }
        com.ykwim.ui.components.SliderRow("Hour", h, 0f..23f, 1f, { "%02d".format(it.toInt()) }) { h = it }
        com.ykwim.ui.components.SliderRow("Minute", m, 0f..55f, 5f, { "%02d".format(it.toInt()) }) { m = it }
        Box(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(c.accent).press {
            com.ykwim.playback.Alarm.set(ctx, h.toInt() * 60 + m.toInt()); pick = false
        }.padding(horizontal = 16.dp, vertical = 10.dp)) { Txt("Wake me at %02d:%02d".format(h.toInt(), m.toInt()), size = 13.sp, weight = FontWeight.Black, color = c.onAccent) }
    }
    Txt("Starts playing (your queue, or a surprise mix) with the volume rising over a minute.", size = 12.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SleepRow() {
    val c = Yk.colors
    val endsAt by SleepTimer.endsAt.collectAsState()
    val eot by SleepTimer.endOfTrack.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) { while (endsAt > 0) { now = System.currentTimeMillis(); delay(1000) } }
    val mins = listOf(5, 15, 30, 45, 60, 90)
    val songsLeft by SleepTimer.songsLeft.collectAsState()
    val eoa by SleepTimer.endOfAlbum.collectAsState()
    ChipRow(mins.map { "$it min" to false } + listOf("End of song" to eot, "After 3 songs" to (songsLeft > 0), "End of album" to eoa, "Off" to false)) { i ->
        when {
            i < mins.size -> SleepTimer.start(mins[i])
            i == mins.size -> SleepTimer.atEndOfTrack()
            i == mins.size + 1 -> SleepTimer.afterSongs(3)
            i == mins.size + 2 -> SleepTimer.atEndOfAlbum()
            else -> SleepTimer.cancel()
        }
    }
    if (endsAt > 0) {
        Spacer(Modifier.height(8.dp))
        ChipRow(listOf("+5 min" to false, "+15 min" to false)) { SleepTimer.extend(if (it == 0) 5 else 15) }
    }
    if (songsLeft > 0) Txt("Stopping after $songsLeft more song${if (songsLeft == 1) "" else "s"}", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, modifier = Modifier.padding(top = 8.dp))
    if (eoa) Txt("Stopping when this album ends", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, modifier = Modifier.padding(top = 8.dp))
    if (endsAt > 0) Txt("Stopping in ${((endsAt - now) / 1000).formatTime()} · fades out gently", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, modifier = Modifier.padding(top = 8.dp))
    else if (eot) Txt("Stopping when this song ends", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, modifier = Modifier.padding(top = 8.dp))
}

@Composable
internal fun TogetherPanel() {
    val c = Yk.colors
    val ctx = LocalContext.current
    val room by Together.room.collectAsState()
    val r = room
    if (r == null || r.code.isEmpty() && !r.connected) {
        var code by remember { mutableStateOf("") }
        r?.status?.takeIf { it.isNotBlank() }?.let { Txt(it, size = 13.sp, weight = FontWeight.Bold, color = c.accent, maxLines = 3, modifier = Modifier.padding(bottom = 8.dp)) }
        NameField()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(18.dp)).background(c.accent).press { Together.host() }.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Txt("Start a room", size = 14.sp, weight = FontWeight.Black, color = c.onAccent)
            }
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(c.surfaceHigh).padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    if (code.isEmpty()) Txt("Code or link", size = 14.sp, weight = FontWeight.Black, color = c.muted)
                    BasicTextField(
                        code, { code = it.trim().take(80) }, singleLine = true,
                        textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Black, fontFamily = Nunito, letterSpacing = 1.sp),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    )
                }
                val ok = code.length >= 4
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (ok) c.accent else c.surface).press(enabled = ok) { Together.join(code) }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Txt("Join", size = 13.sp, weight = FontWeight.Black, color = if (ok) c.onAccent else c.muted)
                }
            }
        }
        Txt("Works with Metrolist, SimpMusic and meofishes rooms. Only the song, timing and your name are shared.", size = 12.sp, color = c.muted, maxLines = 3, modifier = Modifier.padding(top = 8.dp))
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.surfaceHigh).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(
                    when { r.code.isEmpty() -> r.status; r.hosting -> "You're hosting"; else -> "Listening with ${r.hostName.ifBlank { "the host" }}" },
                    size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 2,
                )
                if (r.code.isNotEmpty()) Txt(r.code, size = 30.sp, weight = FontWeight.Black, color = c.accent, letterSpacing = 4.sp)
            }
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (r.connected) c.accent else c.muted))
        }
        if (r.code.isNotEmpty() && r.status.isNotBlank()) Txt(r.status, size = 12.sp, weight = FontWeight.Bold, color = c.accent, maxLines = 2)
        if (r.users.isNotEmpty()) Txt(
            r.users.joinToString(" · ") { (if (it.host) "★ " else "") + it.name + (if (!it.connected) " (away)" else "") },
            size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 3,
        )
        if (r.hosting && r.users.size <= 1 && r.code.isNotEmpty()) Txt("Nobody else here yet — send the invite.", size = 12.sp, color = c.muted)
        // Host: people knocking.
        r.pending.forEach { u ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accent.copy(alpha = 0.14f)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt("${u.name} wants in", size = 13.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Pill("Let in", true) { Together.approve(u.id) }
                Spacer(Modifier.width(6.dp))
                Pill("No", false) { Together.reject(u.id) }
            }
        }
        // Host: suggestions from listeners.
        r.suggestions.forEach { sg ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Txt(sg.song.title, size = 13.sp, weight = FontWeight.ExtraBold)
                    Txt("suggested by ${sg.from}", size = 11.sp, weight = FontWeight.Bold, color = c.muted)
                }
                Pill("Play next", true) { Together.approveSuggestion(sg) }
                Spacer(Modifier.width(6.dp))
                Pill("✕", false) { Together.rejectSuggestion(sg) }
            }
        }
        if (!r.hosting && r.code.isNotEmpty()) Txt("The host controls the music. Suggest songs from any song's ⋮ menu.", size = 12.sp, color = c.muted, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (r.code.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(16.dp)).background(c.accent).press {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Listen with me — room ${r.code}\n${r.link}"), null))
            }.padding(horizontal = 16.dp, vertical = 10.dp)) { Txt("Invite", size = 13.sp, weight = FontWeight.Black, color = c.onAccent) }
            Box(Modifier.clip(RoundedCornerShape(16.dp)).background(c.surface).press { Together.leave() }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Txt("Leave", size = 13.sp, weight = FontWeight.Black)
            }
        }
    }
}

/** Listen Together on its own page (the people button on Home). */
@Composable
fun TogetherScreen(ctx: com.ykwim.ui.RouteCtx) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars)
            .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = ctx.bottomPad),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
    ) {
        Header("together", ctx.back)
        Txt("Listen with friends in real time. Works with Metrolist, SimpMusic and meofishes rooms.", size = 13.sp, weight = FontWeight.Normal, color = Yk.colors.textSoft, maxLines = 3)
        TogetherPanel()
    }
}


/** The Sound panel (tune icon next to the title): the basics; the full set lives in Settings → Sound. */
@Composable
fun SoundSheet(onClose: () -> Unit) {
    val c = Yk.colors
    var drag by remember { mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize().background(com.ykwim.ui.components.Scrim).press(scaleTo = 1f, onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .graphicsLayer { translationY = drag }
                .sheetSurface()
                .press(scaleTo = 1f) {}
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { if (drag > 120) onClose(); drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).press(onClick = onClose), contentAlignment = Alignment.Center) { Icon(YkIcons.down, c.text, size = 24.dp, contentDescription = "Close") }
                Spacer(Modifier.weight(1f))
                Txt("Sound", size = 30.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Expanded)
            }
            com.ykwim.ui.components.CardRow("Configuration", "This menu only has the basics. Everything is in Settings → Sound.", onClick = {
                onClose(); SettingsNav.cat = SettingsCat.Sound.ordinal; com.ykwim.ui.Nav.open(com.ykwim.ui.Page.Settings)
            }, right = { Icon(YkIcons.next, c.text, size = 20.dp) })
            val mono by Prefs.mono.state.collectAsState()
            com.ykwim.ui.components.CardRow("Mono", "Makes your sound \u201Csideless\u201D.", onClick = { Prefs.mono.set(!mono) }, right = { com.ykwim.ui.components.Toggle(mono) { Prefs.mono.set(it) } })
            val sp by Prefs.speed.state.collectAsState()
            val pitch by Prefs.pitch.state.collectAsState()
            val mode by Prefs.soundMode.state.collectAsState()
            val amb by Prefs.ambient.state.collectAsState()
            com.ykwim.ui.components.CardRow("Modifiers", "Changes how you hear this song.", below = {
                Column {
                    com.ykwim.ui.components.SliderRow("Speed", sp, 0.5f..2f, 0.05f, { "%.2f×".format(it) }) { Prefs.speed.set(it) }
                    val st = (12 * kotlin.math.ln(pitch.toDouble()) / kotlin.math.ln(2.0)).toFloat()
                    com.ykwim.ui.components.SliderRow("Tone", st, -6f..6f, 1f, { v -> if (v == 0f) "0" else "%+d".format(v.toInt()) }) { Prefs.pitch.set(Math.pow(2.0, it / 12.0).toFloat()) }
                    Spacer(Modifier.height(6.dp))
                    val presets = com.ykwim.playback.Effects.MODES.drop(1)
                    ChipRow(presets.mapIndexed { i, m -> m to (mode == i + 1) } + listOf("Rain" to (amb == 1))) { i ->
                        if (i < presets.size) Prefs.soundMode.set(if (mode == i + 1) 0 else i + 1) else Prefs.ambient.set(if (amb == 1) 0 else 1)
                    }
                }
            })
            val norm by Prefs.normalize.state.collectAsState()
            com.ykwim.ui.components.CardRow("Same volume for every song", "Evens out loud and quiet tracks.", onClick = { Prefs.normalize.set(!norm) }, right = { com.ykwim.ui.components.Toggle(norm) { Prefs.normalize.set(it) } })
            com.ykwim.ui.components.SectionTitle("Recommendation", Modifier.padding(top = 8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black).padding(12.dp)) { MoodDial() }
            Spacer(Modifier.height(10.dp))
        }
    }
}
