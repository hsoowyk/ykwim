package com.ykwim.ui.screens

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
    Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = 0.5f)).press(scaleTo = 1f, onClick = onClose)) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .graphicsLayer { translationY = drag }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(c.surface)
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

            val dlDone by com.ykwim.playback.Downloads.done.collectAsState()
            val dlProg by com.ykwim.playback.Downloads.progress.collectAsState()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigAction(YkIcons.queue, "Queue", Modifier.weight(1f)) { onQueue() }
                val id = ui.current?.id
                val label = when {
                    id == null -> "Download"
                    dlDone.any { it.id == id } -> "Offline ✓"
                    id in dlProg -> "${((dlProg[id] ?: 0f) * 100).toInt()}%"
                    else -> "Download"
                }
                BigAction(YkIcons.download, label, Modifier.weight(1f)) { ui.current?.let { com.ykwim.playback.Downloads.add(listOf(it)) } }
                BigAction(YkIcons.share, "Share", Modifier.weight(1f)) {
                    ui.current?.let { s ->
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "${s.title} — ${s.artist}\nhttps://music.youtube.com/watch?v=${s.id}"), null))
                    }
                }
            }
            Section(YkIcons.shuffle, "Play mode") { PlayModeRow(ui) }
            Section(YkIcons.sparkle, "Mood") { MoodDial() }
            ui.current?.let { cur ->
                Box(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceHigh).press { onClose(); SongMenu.open(cur) }.padding(14.dp)) {
                    Txt("More for this song: playlist, radio, artist, remember speed, hide…", size = 13.sp, weight = FontWeight.ExtraBold, color = c.textSoft, maxLines = 2)
                }
            }
            Section(YkIcons.wave, "Sound mode") {
                val mode by Prefs.soundMode.state.collectAsState()
                ChipRow(com.ykwim.playback.Effects.MODES.mapIndexed { i, m -> m to (mode == i) }) { Prefs.soundMode.set(it) }
                Spacer(Modifier.height(8.dp))
                val amb by Prefs.ambient.state.collectAsState()
                ChipRow(listOf("Ambient:" to false) + com.ykwim.playback.Effects.AMBIENT.drop(1).mapIndexed { i, m -> m to (amb == i + 1) }) { i ->
                    if (i > 0) Prefs.ambient.set(if (amb == i) 0 else i)
                }
                if (amb > 0) com.ykwim.ui.components.SliderRow("Ambient volume", Prefs.ambientVol.state.collectAsState().value, 0.05f..1f, 0.05f, { "${(it * 100).toInt()}%" }) { Prefs.ambientVol.set(it) }
            }
            Section(YkIcons.pin, "Moments & queues") {
                val ctx2 = LocalContext.current
                ChipRow(listOf("Bookmark this moment" to false, "Bookmarks" to false, "Saved queues" to false)) { i ->
                    when (i) {
                        0 -> ui.current?.let { com.ykwim.playback.SongRules.bookmark(it, com.ykwim.playback.PlayerConnection.positionMs)
                            android.widget.Toast.makeText(ctx2, "Saved at ${(com.ykwim.playback.PlayerConnection.positionMs / 1000).formatTime()}", android.widget.Toast.LENGTH_SHORT).show() }
                        1 -> { onClose(); com.ykwim.ui.Nav.open("bookmarks") }
                        else -> { onClose(); com.ykwim.ui.Nav.open("queues") }
                    }
                }
            }
            Section(YkIcons.repeat, "Loop a part") { LoopRow() }
            Section(YkIcons.moon, "Sleep timer") { SleepRow() }
            Section(YkIcons.clock, "Alarm") { AlarmRow() }
            Section(YkIcons.speed, "Speed") {
                val sp by Prefs.speed.state.collectAsState()
                ChipRow(listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f).map { v -> "%.2fx".format(v).replace(".00", "") to (sp == v) }) { i ->
                    Prefs.speed.set(listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f)[i])
                }
                Spacer(Modifier.height(8.dp))
                val follows by Prefs.pitchFollows.state.collectAsState()
                ChipRow(listOf("Pitch follows speed (record player)" to follows)) { Prefs.pitchFollows.set(!follows) }
            }
            Section(YkIcons.people, "Listen together") { TogetherPanel() }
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
        Txt("Comfort", size = 12.sp, weight = FontWeight.Black, color = c.muted)
        Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            com.ykwim.ui.components.SliderRow("", mood, 0f..1f, 0.05f, { com.ykwim.data.Brain.moodLabel(it) }) { Prefs.mood.set(it) }
        }
        Txt("Adventure", size = 12.sp, weight = FontWeight.Black, color = c.muted)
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
private fun BigAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Yk.colors
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(c.surfaceHigh).press(onClick = onClick).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, c.accent, size = 26.dp)
        Spacer(Modifier.height(6.dp))
        Txt(label, size = 14.sp, weight = FontWeight.Black)
    }
}

@Composable
private fun Section(icon: ImageVector, title: String, content: @Composable () -> Unit) {
    val c = Yk.colors
    Column(Modifier.padding(top = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, c.accent, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Txt(title, size = 16.sp, weight = FontWeight.Black)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
internal fun ChipRow(items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val c = Yk.colors
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, (label, on) ->
            Box(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) c.accent else c.surfaceHigh).press { onPick(i) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) { Txt(label, size = 13.sp, weight = FontWeight.Black, color = if (on) c.onAccent else c.text) }
        }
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
