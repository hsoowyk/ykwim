package com.ykwim.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Pref
import com.ykwim.data.formatTime
import com.ykwim.playback.PlaybackPrefs as P
import com.ykwim.playback.PlaybackStore
import com.ykwim.playback.PlayerConnection
import com.ykwim.playback.ShuffleModes
import com.ykwim.playback.SongRules
import com.ykwim.ui.Nav
import com.ykwim.ui.RouteCtx
import com.ykwim.ui.components.Cover
import com.ykwim.ui.components.Segmented
import com.ykwim.ui.components.SettingCard
import com.ykwim.ui.components.SettingRow
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.SwitchRow
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Shapes
import com.ykwim.ui.theme.Yk

@Composable
private fun <T> Pref<T>.v(): T = state.collectAsState().value

private fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

// ── Settings → Player ──────────────────────────────────────────────────────

@Composable
fun PlaybackSettingsCards() {
    val c = Yk.colors
    val d by PlaybackStore.data.collectAsState()
    SettingCard("Queue") {
        SwitchRow("Keep \"Play next\" in order", "Several \"Play next\" play in the order you added them", P.insertInOrder.v()) { P.insertInOrder.set(it) }
        SwitchRow("Several queues", "Starting an album or playlist saves the old queue so you can go back to it", P.multiQueue.v()) { P.multiQueue.set(it) }
        SettingRow("Saved queues", "${d.queues.size} saved", onClick = { Nav.open("queues") })
        SettingRow("Bookmarks", "${d.bookmarks.size} moments saved inside songs", onClick = { Nav.open("bookmarks") })
    }
    SettingCard("Shuffle") {
        Segmented(listOf("Standard", "Fresh", "Albums", "Favorites"), P.shuffleMode.v()) { P.shuffleMode.set(it) }
        Txt(when (P.shuffleMode.v()) {
            ShuffleModes.FEWER_REPEATS -> "Songs you heard lately go to the back."
            ShuffleModes.ALBUMS -> "Albums in random order, each one in its own order."
            ShuffleModes.FAVORITES -> "Favorites and well-rated songs come up more often."
            else -> "Plain random (no artist twice in a row with smart shuffle)."
        }, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(top = 6.dp))
    }
    SettingCard("Radio & autoplay filters") {
        Txt("Only for songs picked for you. Never for an album or playlist you chose.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2)
        SwitchRow("No covers", "Skip covers, karaoke and tributes", P.noCovers.v()) { P.noCovers.set(it) }
        SwitchRow("No remixes", "Skip remixes, sped up, slowed and nightcore", P.noRemixes.v()) { P.noRemixes.set(it) }
        SwitchRow("No live versions", null, P.noLive.v()) { P.noLive.set(it) }
        Txt("Explicit", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
        Segmented(listOf("Any", "Clean only", "Explicit only"), P.explicitMode.v()) { P.explicitMode.set(it) }
        SettingRow("Snoozed songs", "${d.snoozed.size} songs taking a break", onClick = { Nav.open("snoozed") })
    }
    SettingCard("Sleep") {
        SwitchRow("Shake to add 5 min", "While the sleep timer runs", P.shakeToExtend.v()) { P.shakeToExtend.set(it) }
        val at = P.bedtimeAt.v()
        Txt("Bedtime", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
        val times = listOf(-1, 21 * 60 + 30, 22 * 60, 22 * 60 + 30, 23 * 60, 23 * 60 + 30, 0, 60)
        ChipRow(times.map { (if (it < 0) "Off" else hhmm(it)) to (it == at) }) { P.bedtimeAt.set(times[it]) }
        if (at >= 0) {
            Spacer(Modifier.height(8.dp))
            val mins = listOf(15, 30, 45, 60)
            ChipRow(mins.map { "$it min" to (P.bedtimeTimer.v() == it) }) { P.bedtimeTimer.set(mins[it]) }
            Txt("From ${hhmm(at)}, if music is playing, the sleep timer starts by itself.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(top = 6.dp))
        }
    }
    SettingCard("Pause rules") {
        SwitchRow("Pause when headphones come out", null, P.pauseOnUnplug.v()) { P.pauseOnUnplug.set(it) }
        SwitchRow("Pause on calls, lower for notifications", "Off: ykwim keeps playing over other apps", P.audioFocus.v()) { P.audioFocus.set(it) }
        SwitchRow("Pause at zero volume", null, P.pauseAtZero.v()) { P.pauseAtZero.set(it) }
        SwitchRow("Resume when headphones connect", "Each device can have its own rule below", P.resumeOnConnect.v()) { P.resumeOnConnect.set(it) }
        d.devices.forEach { dev ->
            SwitchRow(dev.name, "Start playing when it connects", dev.autoplay) { on ->
                PlaybackStore.edit { s -> s.copy(devices = s.devices.map { if (it.key == dev.key) it.copy(autoplay = on) else it }) }
            }
        }
    }
}

// ── Settings → Storage ─────────────────────────────────────────────────────

@Composable
fun DataSettingsCard() {
    val c = Yk.colors
    val q = listOf("high", "normal", "low")
    val ql = listOf("High", "Normal", "Low")
    SettingCard("Streaming quality") {
        Txt("On Wi-Fi", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
        Segmented(ql, q.indexOf(P.wifiQuality.v()).coerceAtLeast(0)) { P.wifiQuality.set(q[it]) }
        Txt("On mobile data", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        Segmented(ql, q.indexOf(P.mobileQuality.v()).coerceAtLeast(0)) { P.mobileQuality.set(q[it]) }
        SwitchRow("Data saver", "Lowest quality everywhere and no pre-loading", P.dataSaver.v()) { P.dataSaver.set(it) }
        Txt("Codec", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        val codecs = listOf("auto", "opus", "aac")
        Segmented(listOf("Auto", "Opus", "AAC"), codecs.indexOf(P.codec.v()).coerceAtLeast(0)) { P.codec.set(codecs[it]) }
        Txt("Plugins that can choose (like YouTube Music) follow this.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(top = 4.dp))
    }
    SettingCard("Pre-load") {
        val n = listOf(0, 2, 3, 5)
        Txt("Songs ahead to get ready", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
        Segmented(listOf("1", "2", "3", "5"), n.indexOf(P.precacheNext.v()).coerceAtLeast(0)) { P.precacheNext.set(n[it]) }
        SwitchRow("Also on mobile data", null, P.precacheOnMobile.v()) { P.precacheOnMobile.set(it) }
    }
}

// ── Screens ────────────────────────────────────────────────────────────────

@Composable
fun QueuesScreen(ctx: RouteCtx) {
    val c = Yk.colors
    val d by PlaybackStore.data.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = ctx.bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header("Saved queues", ctx.back) { Pill("Save current", false) { PlayerConnection.stashQueue() } } }
        if (d.queues.isEmpty()) item { Txt("Nothing saved yet. When you start something new, the old queue lands here.", size = 13.sp, color = c.muted, maxLines = 3, modifier = Modifier.padding(start = 4.dp)) }
        items(d.queues, key = { it.id }) { q ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).press { PlayerConnection.restoreQueue(q.id); Nav.player() }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(q.songs.getOrNull(q.index)?.thumb ?: q.songs.firstOrNull()?.thumb.orEmpty(), Shapes.song, 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(q.name, size = 15.sp, weight = FontWeight.ExtraBold, maxLines = 1)
                    Txt("${q.songs.size} songs · at ${q.index + 1}: ${q.songs.getOrNull(q.index)?.title.orEmpty()}", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 1)
                }
                Pill("Remove", false) { PlaybackStore.edit { it.copy(queues = it.queues.filterNot { x -> x.id == q.id }) } }
            }
        }
    }
}

@Composable
fun BookmarksScreen(ctx: RouteCtx) {
    val c = Yk.colors
    val d by PlaybackStore.data.collectAsState()
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = ctx.bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header("Bookmarks", ctx.back) }
        if (d.bookmarks.isEmpty()) item { Txt("Save a moment from the player's ⋮ menu: \"Bookmark this moment\".", size = 13.sp, color = c.muted, maxLines = 2, modifier = Modifier.padding(start = 4.dp)) }
        items(d.bookmarks, key = { it.id }) { b ->
            SongBanner(b.song, {
                PlayerConnection.play(listOf(b.song), 0, b.positionMs)
            }, menu = false, highlight = b.song.id == ctx.currentId) {
                Pill((b.positionMs / 1000).formatTime(), false) {}
                Spacer(Modifier.width(6.dp))
                Pill("✕", false) { SongRules.removeBookmark(b.id) }
            }
        }
    }
}

@Composable
fun SnoozedScreen(ctx: RouteCtx) {
    val c = Yk.colors
    val d by PlaybackStore.data.collectAsState()
    val list = d.snoozed.values.filter { it.until > System.currentTimeMillis() }.sortedBy { it.until }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = ctx.bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header("Snoozed", ctx.back) }
        if (list.isEmpty()) item { Txt("No songs snoozed. \"Snooze 30 days\" in a song's ⋮ menu keeps it out of radio and mixes for a while.", size = 13.sp, color = c.muted, maxLines = 3, modifier = Modifier.padding(start = 4.dp)) }
        items(list, key = { it.song.id }) { s ->
            SongBanner(s.song, {}, menu = false) {
                Pill("${SongRules.snoozedDays(s.song.id)}d", false) {}
                Spacer(Modifier.width(6.dp))
                Pill("Wake", false) { SongRules.unsnooze(s.song.id) }
            }
        }
        if (d.notTaste.isNotEmpty()) {
            item { Txt("NOT COUNTED FOR YOUR TASTE", size = 12.sp, weight = FontWeight.Bold, color = c.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp)) }
            items(d.notTaste.values.toList(), key = { "t" + it.id }) { s ->
                SongBanner(s, {}, menu = false) { Pill("Count again", false) { SongRules.setCounts(s, true) } }
            }
        }
    }
}
