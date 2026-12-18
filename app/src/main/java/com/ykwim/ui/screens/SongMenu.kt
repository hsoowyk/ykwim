package com.ykwim.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Artist
import com.ykwim.data.Brain
import com.ykwim.data.LocalStore
import com.ykwim.data.Repo
import com.ykwim.data.Song
import com.ykwim.data.SongMemory
import com.ykwim.data.formatTime
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.launch

/** Global long-press / ⋮ menu for any song, anywhere. */
object SongMenu {
    var song by mutableStateOf<Song?>(null)
        private set
    fun open(s: Song) { song = s }
    fun close() { song = null }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongMenuSheet(onArtist: (Artist) -> Unit) {
    val song = SongMenu.song ?: return
    val c = Yk.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var drag by remember { mutableFloatStateOf(0f) }
    var picking by remember(song.id) { mutableStateOf(false) }
    val brain by Brain.data.collectAsState()
    val favs by LocalStore.favorites.collectAsState()
    val ui by PlayerConnection.ui.collectAsState()
    val isCurrent = ui.current?.id == song.id
    val hidden = song.id in brain.hidden
    val blocked = Brain.isBlocked(song.artist)
    val fav = favs.any { it.id == song.id }
    fun toast(t: String) = Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show()
    fun done(t: String? = null) { t?.let(::toast); SongMenu.close() }

    Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = 0.55f)).press(scaleTo = 1f) { SongMenu.close() }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .graphicsLayer { translationY = drag }
                .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(c.surface)
                .press(scaleTo = 1f) {}
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(24.dp).pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = { if (drag > 120) SongMenu.close(); drag = 0f }) { _, d -> drag = (drag + d).coerceAtLeast(0f) }
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(c.muted.copy(alpha = 0.5f))) }

            // Header: what it is and what the brain knows about it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(song.thumb, Shapes.song, 56.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(song.title, size = 17.sp, weight = FontWeight.Black, maxLines = 2)
                    Txt(song.artist, size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft)
                    val st = brain.stats[song.id]
                    val facts = listOfNotNull(
                        st?.takeIf { it.plays > 0 }?.let { "played ${it.plays}×" },
                        st?.takeIf { it.skips > 0 }?.let { "skipped ${it.skips}×" },
                        st?.takeIf { it.ms > 60_000 }?.let { "${it.ms / 60000} min total" },
                        if (st == null) "never played" else null,
                    )
                    Txt(facts.joinToString(" · "), size = 12.sp, weight = FontWeight.Bold, color = c.muted)
                }
            }
            Brain.why[song.id]?.let { WhyChip(it, Modifier.padding(top = 10.dp)) }
            Stars(song)
            Spacer(Modifier.height(14.dp))

            if (picking) {
                PlaylistPicker(song) { name -> done("Added to $name") }
                return@Column
            }

            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
                val w = Modifier.weight(1f)
                Action(YkIcons.playNext, "Play next", w) { PlayerConnection.playNext(song); done("Plays next") }
                Action(YkIcons.queue, "Add to queue", w) { PlayerConnection.addToQueue(listOf(song)); done("Added to queue") }
                if (ui.queue.size > 1 && !isCurrent) Action(YkIcons.playlist, "After album", w) { PlayerConnection.playAfterAlbum(listOf(song)); done("Plays after this album") }
                Action(YkIcons.radio, "Start radio", w) { PlayerConnection.radio(song); done() }
                Action(YkIcons.playlistAdd, "Playlist", w) { picking = true }
                Action(if (fav) YkIcons.heartFilled else YkIcons.heart, if (fav) "Unfavorite" else "Favorite", w) {
                    LocalStore.toggleFavorite(song)
                    val on = LocalStore.isFavorite(song.id)
                    com.ykwim.data.Repo.like(song, on)
                    done(if (on) "Saved to favorites" else "Removed")
                }
                Action(YkIcons.download, "Download", w) { com.ykwim.playback.Downloads.add(listOf(song)); done("Downloading") }
                Action(YkIcons.artist, "Go to artist", w) {
                    scope.launch {
                        val a = Repo.findArtist(song.artist)
                        if (a != null) { SongMenu.close(); onArtist(a) } else toast("Couldn't find ${song.artist}")
                    }
                }
                Action(YkIcons.share, "Share", w) {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "${song.title} — ${song.artist}\nhttps://music.youtube.com/watch?v=${song.id}"), null))
                    done()
                }
                if (com.ykwim.playback.Together.isGuest) Action(YkIcons.people, "Suggest to room", w) { com.ykwim.playback.Together.suggest(song); done("Sent to the host") }
                Action(YkIcons.youtube, "Copy link", w) {
                    val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("link", "https://music.youtube.com/watch?v=${song.id}"))
                    done("Link copied")
                }
            }

            if (isCurrent) {
                Spacer(Modifier.height(16.dp))
                Txt("JUST FOR THIS SONG", size = 11.sp, weight = FontWeight.Black, color = c.muted, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(8.dp))
                val mem = brain.memory[song.id]
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (mem?.speed != null) "Speed & pitch remembered ✓" else "Remember speed & pitch", mem?.speed != null, Modifier.weight(1f)) {
                        val base = Brain.memory(song.id) ?: SongMemory()
                        Brain.remember(song.id, if (mem?.speed != null) base.copy(speed = null, pitch = null) else base.copy(speed = com.ykwim.data.Prefs.speed.value, pitch = com.ykwim.data.Prefs.pitch.value))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val start = mem?.startMs ?: 0
                    Pill(if (start > 0) "Starts at ${(start / 1000).formatTime()} ✓" else "Always start from here", start > 0, Modifier.weight(1f)) {
                        val base = Brain.memory(song.id) ?: SongMemory()
                        Brain.remember(song.id, base.copy(startMs = if (start > 0) 0 else PlayerConnection.positionMs))
                    }
                    val end = mem?.endMs ?: 0
                    Pill(if (end > 0) "Ends at ${(end / 1000).formatTime()} ✓" else "End here", end > 0) {
                        val base = Brain.memory(song.id) ?: SongMemory()
                        Brain.remember(song.id, base.copy(endMs = if (end > 0) 0 else PlayerConnection.positionMs))
                    }
                    if (mem != null) Pill("Forget", false) { Brain.remember(song.id, null); PlayerConnection.sendCommand(com.ykwim.playback.CMD_REAPPLY) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Txt("LESS OF THIS", size = 11.sp, weight = FontWeight.Black, color = c.muted, letterSpacing = 1.5.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (hidden) "Hidden — tap to undo" else "Hide this song", hidden, Modifier.weight(1f), icon = YkIcons.hide) {
                    Brain.hide(song, !hidden); done(if (hidden) "Back in rotation" else "Won't show up in radio or mixes")
                }
                Pill(if (blocked) "Unblock artist" else "Block ${song.artist.take(18)}", blocked, Modifier.weight(1f), icon = YkIcons.block) {
                    Brain.block(song.artist, !blocked); done(if (blocked) "Unblocked" else "No more ${song.artist} in radio")
                }
            }
            Spacer(Modifier.height(8.dp))
            val pb by com.ykwim.playback.PlaybackStore.data.collectAsState()
            val snoozed = (pb.snoozed[song.id]?.until ?: 0) > System.currentTimeMillis()
            val notTaste = song.id in pb.notTaste
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (snoozed) "Snoozed ${com.ykwim.playback.SongRules.snoozedDays(song.id)}d — wake" else "Snooze 30 days", snoozed, Modifier.weight(1f), icon = YkIcons.moon) {
                    if (snoozed) com.ykwim.playback.SongRules.unsnooze(song.id) else com.ykwim.playback.SongRules.snooze(song)
                    done(if (snoozed) "Back in rotation" else "Taking a 30-day break")
                }
                Pill(if (notTaste) "Not counted ✓" else "Don't count for my taste", notTaste, Modifier.weight(1f)) {
                    com.ykwim.playback.SongRules.setCounts(song, notTaste)
                    done(if (notTaste) "Counts for your taste again" else "Won't shape your mixes")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
fun WhyChip(reason: String, modifier: Modifier = Modifier) {
    val c = Yk.colors
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(c.accent.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(YkIcons.sparkle, c.accent, size = 14.dp)
        Spacer(Modifier.width(6.dp))
        Txt(reason, size = 12.sp, weight = FontWeight.ExtraBold, color = c.accent)
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Yk.colors
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(c.surfaceHigh).press(onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, c.accent, size = 22.dp)
        Spacer(Modifier.height(6.dp))
        Txt(label, size = 12.sp, weight = FontWeight.Black)
    }
}

@Composable
fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = Yk.colors
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (on) c.accent.copy(alpha = 0.2f) else c.surfaceHigh).press(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, if (on) c.accent else c.textSoft, size = 16.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, size = 13.sp, weight = FontWeight.Black, color = if (on) c.accent else c.text)
    }
}

@Composable
private fun PlaylistPicker(song: Song, onAdded: (String) -> Unit) {
    val c = Yk.colors
    val lists = Brain.data.collectAsState().value.playlists
    var name by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceHigh).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                if (name.isEmpty()) Txt("New playlist name", size = 14.sp, weight = FontWeight.Bold, color = c.muted)
                BasicTextField(name, { name = it.take(60) }, singleLine = true, cursorBrush = SolidColor(c.accent),
                    textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Nunito))
            }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.accent).press { val p = Brain.createPlaylist(name, listOf(song)); onAdded(p.name) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Txt("Create", size = 13.sp, weight = FontWeight.Black, color = c.onAccent)
            }
        }
        lists.forEach { p ->
            val has = p.songs.any { it.id == song.id }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceHigh)
                    .press(enabled = !has) { Brain.addToPlaylist(p.id, listOf(song)); onAdded(p.name) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(YkIcons.playlist, c.accent, size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Txt(p.name, size = 15.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Txt(if (has) "already in" else "${p.songs.size}", size = 12.sp, weight = FontWeight.Bold, color = c.muted)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
