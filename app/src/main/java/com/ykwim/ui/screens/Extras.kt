package com.ykwim.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ykwim.data.Brain
import com.ykwim.data.Receipt
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Yk
import java.io.File

@Composable
internal fun Header(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val c = Yk.colors
    // Design v2: round see-through back button, lowercase heading.
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = onBack)
        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        Txt(title.lowercase(), size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, accent: Boolean = false, onClick: () -> Unit) {
    val c = Yk.colors
    Box(Modifier.padding(start = 6.dp).size(46.dp).clip(RoundedCornerShape(23.dp)).background(if (accent) c.accent else androidx.compose.ui.graphics.Color.Black).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, if (accent) c.onAccent else c.text, size = 22.dp, contentDescription = label)
    }
}

// ── Local playlist ──────────────────────────────────────────────────────────

@Composable
fun LocalPlaylistScreen(id: String, bottomPad: Dp, currentId: String?, onBack: () -> Unit) {
    val c = Yk.colors
    val data by Brain.data.collectAsState()
    val p = data.playlists.firstOrNull { it.id == id }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var exportKind by remember { mutableStateOf("mepw") }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val pl = Brain.data.value.playlists.firstOrNull { it.id == id }
        if (uri == null || pl == null) return@rememberLauncherForActivityResult
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val text = if (exportKind == "m3u8") com.ykwim.data.Mepw.m3u(pl) else com.ykwim.data.Mepw.export(listOf(pl))
            runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
        }
    }
    if (p == null) { Box(Modifier.fillMaxSize()) { EmptyNote("Playlist gone", "It was deleted.", Modifier.align(Alignment.Center)) }; return }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Header(p.name, onBack) {
                if (p.songs.isNotEmpty()) {
                    RoundAction(YkIcons.shuffle, "Shuffle") { PlayerConnection.play(p.songs.filter(Brain::allowed).shuffled()) }
                    RoundAction(YkIcons.play, "Play", accent = true) { PlayerConnection.play(p.songs) }
                }
            }
        }
        item {
            val mins = p.songs.sumOf { it.durationSec } / 60
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt("${p.songs.size} songs" + (if (mins > 0) " · $mins min" else ""), size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.weight(1f).padding(start = 6.dp))
                Pill("Rename", renaming) { renaming = !renaming }
                Pill("Tools", tools) { tools = !tools }
                Pill(if (confirmDelete) "Sure? Delete" else "Delete", confirmDelete) { if (confirmDelete) { com.ykwim.library.Library.deletePlaylist(id); onBack() } else confirmDelete = true }
            }
        }
        if (renaming) item {
            var name by remember { mutableStateOf(p.name) }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                    BasicTextField(name, { name = it.take(60) }, singleLine = true, cursorBrush = SolidColor(c.accent),
                        textStyle = TextStyle(color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = Nunito))
                }
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.accent).press { Brain.renamePlaylist(id, name.ifBlank { p.name }); renaming = false }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Txt("Save", size = 13.sp, weight = FontWeight.Bold, color = c.onAccent)
                }
            }
        }
        if (tools) item {
            // meofishes playlist tools.
            var merging by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Remove repeats", false) { val n = Brain.dedupePlaylist(id); toast(ctx, if (n == 0) "No repeats" else "Removed $n repeated") }
                    Pill("Merge with…", merging) { merging = !merging }
                    Pill("Export .mepw", false) { exportKind = "mepw"; save.launch(p.name + ".mepw") }
                    Pill("Export .m3u8", false) { exportKind = "m3u8"; save.launch(p.name + ".m3u8") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val stats = data.stats
                    Pill("Shuffle order", false) { Brain.reorderPlaylist(id, p.songs.shuffled()); toast(ctx, "Saved in a new order") }
                    Pill("Sort: title", false) { Brain.reorderPlaylist(id, p.songs.sortedBy { it.title.lowercase() }) }
                    Pill("Sort: artist", false) { Brain.reorderPlaylist(id, p.songs.sortedBy { it.artist.lowercase() }) }
                    Pill("Sort: most played", false) { Brain.reorderPlaylist(id, p.songs.sortedByDescending { stats[it.id]?.plays ?: 0 }) }
                    Pill("Sort: length", false) { Brain.reorderPlaylist(id, p.songs.sortedBy { it.durationSec }) }
                    Pill("Reverse", false) { Brain.reorderPlaylist(id, p.songs.reversed()) }
                }
                if (merging) data.playlists.filter { it.id != id }.forEach { other ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f)).press {
                        val m = Brain.mergePlaylists("${p.name} + ${other.name}", listOf(id, other.id)); toast(ctx, "Made \"${m.name}\" · ${m.songs.size} songs"); merging = false
                    }.padding(12.dp)) { Txt("${other.name} · ${other.songs.size}", size = 14.sp, weight = FontWeight.ExtraBold) }
                }
                if (merging && data.playlists.size < 2) Txt("Make another playlist first.", size = 12.sp, color = c.muted)
            }
        }
        if (p.songs.isEmpty()) item { EmptyNote("Nothing here yet", "Hold any song (or tap its ⋮) and pick Playlist.") }
        itemsIndexed(p.songs, key = { _, s -> s.id }) { i, s ->
            SongBanner(s, { PlayerConnection.play(p.songs, i) }, highlight = s.id == currentId, menu = false) {
                if (i > 0) Box(Modifier.size(36.dp).press { Brain.movePlaylistSong(id, i, i - 1) }, contentAlignment = Alignment.Center) { Icon(YkIcons.up, c.muted, size = 18.dp, contentDescription = "Move up") }
                Box(Modifier.size(36.dp).press { Brain.removeFromPlaylist(id, s.id) }, contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.muted, size = 16.dp, contentDescription = "Remove") }
                Box(Modifier.size(36.dp).press { SongMenu.open(s) }, contentAlignment = Alignment.Center) { Icon(YkIcons.more, c.muted, size = 18.dp, contentDescription = "Song options") }
            }
        }
    }
}

// ── Stats & receipts ────────────────────────────────────────────────────────

@Composable
fun StatsScreen(bottomPad: Dp, onBack: () -> Unit) {
    val c = Yk.colors
    val ctx = LocalContext.current
    val data by Brain.data.collectAsState()
    var range by remember { mutableIntStateOf(0) }
    val days = listOf(1, 7, 30, 0)[range]
    val r = remember(data.log.size, days) { Brain.receipt(days) }
    val top = remember(data.stats.size) { Brain.mostPlayed(10) }
    val forgotten = remember(data.stats.size) { Brain.forgotten(8) }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header("Your listening", onBack) { RoundAction(YkIcons.share, "Share receipt", accent = true) { shareReceipt(ctx, r, c.accent.toArgb(), c.accent2.toArgb()) } } }
        item { com.ykwim.ui.components.Segmented(listOf("Today", "Week", "Month", "All"), range) { range = it } }
        item { ReceiptCard(r) }
        if (top.isNotEmpty()) {
            item { Txt("ALL-TIME TOP", size = 12.sp, weight = FontWeight.Bold, color = c.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
            itemsIndexed(top, key = { _, s -> "t" + s.id }) { i, s ->
                SongBanner(s, { PlayerConnection.play(top, i) }) { Txt("${data.stats[s.id]?.plays ?: 0}×", size = 13.sp, weight = FontWeight.Bold, color = c.accent) }
            }
        }
        if (forgotten.isNotEmpty()) {
            item { Txt("YOU USED TO LOVE THESE", size = 12.sp, weight = FontWeight.Bold, color = c.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
            itemsIndexed(forgotten, key = { _, s -> "f" + s.id }) { i, s -> SongBanner(s, { PlayerConnection.play(forgotten, i) }) }
        }
        if (data.log.isEmpty()) item { EmptyNote("Nothing yet", "Play some music — ykwim keeps the stats on your phone only.") }
    }
}

@Composable
private fun ReceiptCard(r: Receipt) {
    val c = Yk.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.45f), androidx.compose.ui.graphics.Color.Black, c.accent2.copy(alpha = 0.3f))))
            .padding(20.dp),
    ) {
        Txt(r.label.uppercase() + " · " + r.mood.uppercase(), size = 12.sp, weight = FontWeight.Bold, color = c.textSoft, letterSpacing = 1.5.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Txt("${r.minutes}", size = 54.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, color = c.accent)
            Txt(" min", size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, modifier = Modifier.padding(bottom = 10.dp))
        }
        Txt("${r.plays} plays · ${r.skips} skips · ${r.newSongs} new to you", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft)
        if (r.topSongs.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            r.topSongs.forEachIndexed { i, (s, n) ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("${i + 1}", size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = c.accent, modifier = Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(s.title, size = 14.sp, weight = FontWeight.ExtraBold)
                        Txt(s.artist, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
                    }
                    Txt("$n×", size = 13.sp, weight = FontWeight.Bold, color = c.textSoft)
                }
            }
        }
        if (r.topArtists.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Txt("Artists: " + r.topArtists.joinToString(" · ") { it.first }, size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 2)
        }
    }
}

/** Draws the receipt as an image (no extra libraries) and opens the share sheet. */
private fun shareReceipt(ctx: Context, r: Receipt, accent: Int, accent2: Int) {
    val w = 1080; val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val cv = android.graphics.Canvas(bmp)
    val bg = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(accent, 0xFF16121A.toInt(), accent2), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP) }
    cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
    val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    fun p(size: Float, color: Int = 0xFFFFFFFF.toInt(), alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; this.alpha = alpha; typeface = bold }
    fun clip(s: String, paint: Paint, max: Float): String { var t = s; while (t.length > 1 && paint.measureText(t) > max) t = t.dropLast(2) + "…"; return t }
    var y = 150f
    cv.drawText("ykwim receipt", 90f, y, p(44f, alpha = 200)); y += 70
    cv.drawText("${r.label} · ${r.mood}", 90f, y, p(40f, alpha = 170)); y += 220
    cv.drawText("${r.minutes}", 90f, y, p(220f)); y += 70
    cv.drawText("minutes of music", 90f, y, p(48f, alpha = 220)); y += 70
    cv.drawText("${r.plays} plays · ${r.skips} skips · ${r.newSongs} new", 90f, y, p(38f, alpha = 180)); y += 110
    r.topSongs.forEachIndexed { i, (s, n) ->
        cv.drawText("${i + 1}", 90f, y, p(52f))
        cv.drawText(clip(s.title, p(46f), 760f), 170f, y - 8, p(46f))
        cv.drawText(clip("${s.artist} · $n×", p(34f), 760f), 170f, y + 38, p(34f, alpha = 170))
        y += 120
    }
    if (r.topArtists.isNotEmpty()) cv.drawText(clip("Artists: " + r.topArtists.joinToString(" · ") { it.first }, p(36f), 900f), 90f, h - 110f, p(36f, alpha = 200))
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, "ykwim-receipt.png")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share receipt"))
}

// ── Hidden songs & blocked artists ──────────────────────────────────────────

@Composable
fun BlockedScreen(bottomPad: Dp, onBack: () -> Unit) {
    val c = Yk.colors
    val data by Brain.data.collectAsState()
    val hidden = data.hidden.mapNotNull { data.songs[it] }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header("Hidden & blocked", onBack) }
        item { Txt("BLOCKED ARTISTS", size = 12.sp, weight = FontWeight.Bold, color = c.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp)) }
        if (data.blocked.isEmpty()) item { Txt("None. Block one from any song's ⋮ menu.", size = 13.sp, color = c.muted, modifier = Modifier.padding(start = 4.dp)) }
        items(data.blocked.toList()) { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Txt(a.replaceFirstChar { it.uppercase() }, size = 15.sp, weight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Pill("Unblock", false) { Brain.block(a, false) }
            }
        }
        item { Txt("HIDDEN SONGS", size = 12.sp, weight = FontWeight.Bold, color = c.muted, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 4.dp, top = 10.dp)) }
        if (hidden.isEmpty()) item { Txt("None. Hidden songs never show up in radio, shuffle or mixes.", size = 13.sp, color = c.muted, maxLines = 2, modifier = Modifier.padding(start = 4.dp)) }
        items(hidden, key = { it.id }) { s ->
            SongBanner(s, {}, menu = false) { Pill("Unhide", false) { Brain.hide(s, false) } }
        }
    }
}
