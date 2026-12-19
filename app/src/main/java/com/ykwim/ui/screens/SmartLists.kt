package com.ykwim.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.ykwim.data.Brain
import com.ykwim.data.Song
import com.ykwim.playback.PlayerConnection
import com.ykwim.ui.components.EmptyNote
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SongBanner
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** meofishes' smart lists. Each can be played or saved as a playlist. */
enum class SmartList(val title: String, val blurb: String) {
    BestRated("Best rated", "Your 4 and 5 star songs first"),
    MostPlayed("Most played", "Real listens only — 30 s or half the song"),
    Forgotten("Forgotten favorites", "Loved once, not played for 30 days"),
    Skipped("Often skipped", "Skipped more than finished — maybe hide them?"),
    Hidden("Hidden songs", "Never played by radio, shuffle or mixes"),
    ;
    fun songs(): List<Song> = when (this) {
        BestRated -> Brain.bestRated()
        MostPlayed -> Brain.mostPlayed(100)
        Forgotten -> Brain.forgotten(100)
        Skipped -> Brain.oftenSkipped()
        Hidden -> Brain.hiddenSongs()
    }
}

@Composable
fun SmartListScreen(kind: SmartList, bottomPad: Dp, currentId: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val c = Yk.colors
    val data by Brain.data.collectAsState()
    val songs = remember(data) { kind.songs() }
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Txt(kind.title.lowercase(), size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.weight(1f))
                if (songs.isNotEmpty() && kind != SmartList.Hidden) Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.accent).press { PlayerConnection.play(songs) },
                    contentAlignment = Alignment.Center,
                ) { Icon(YkIcons.play, c.onAccent, size = 24.dp, contentDescription = "Play") }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("${songs.size} songs · ${kind.blurb}", size = 13.sp, weight = FontWeight.Bold, color = c.muted, maxLines = 2, modifier = Modifier.weight(1f).padding(start = 6.dp))
                if (songs.isNotEmpty()) Pill("Save as playlist", false) { onSaved(Brain.createPlaylist(kind.title, songs).id) }
            }
        }
        if (songs.isEmpty()) item {
            EmptyNote("Nothing here yet", when (kind) {
                SmartList.BestRated -> "Rate songs from their ⋮ menu (1–5 stars)."
                SmartList.Hidden -> "Hide songs from their ⋮ menu."
                else -> "Keep listening — this fills itself."
            })
        }
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            SongBanner(s, { PlayerConnection.play(songs, i) }, highlight = s.id == currentId) {
                when (kind) {
                    SmartList.BestRated -> Txt("★".repeat(data.ratings[s.id] ?: 0), size = 13.sp, weight = FontWeight.Bold, color = c.accent)
                    SmartList.MostPlayed -> Txt("${data.stats[s.id]?.plays ?: 0}×", size = 13.sp, weight = FontWeight.Bold, color = c.accent)
                    SmartList.Skipped -> Pill("Hide", false) { Brain.hide(s) }
                    SmartList.Hidden -> Pill("Unhide", false) { Brain.hide(s, false) }
                    else -> {}
                }
            }
        }
    }
}

/** The 5-star row used in the song menu. */
@Composable
fun Stars(song: Song) {
    val c = Yk.colors
    val data by Brain.data.collectAsState()
    val r = data.ratings[song.id] ?: 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            Box(Modifier.size(40.dp).press { Brain.rate(song, if (r == i) 0 else i) }, contentAlignment = Alignment.Center) {
                Txt(if (i <= r) "★" else "☆", size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, color = if (i <= r) c.accent else c.muted)
            }
        }
        if (r > 0) Txt("tap again to clear", size = 11.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Lyric card: the line being sung, the cover and the title on a 1080×1350 picture. */
suspend fun shareLyricCard(ctx: Context, line: String, song: Song, accent: Int, accent2: Int) {
    val cover = withContext(Dispatchers.IO) {
        runCatching {
            val res = SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(song.thumb).size(420).allowHardware(false).build())
            (res as? SuccessResult)?.image?.toBitmap()
        }.getOrNull()
    }
    val f = withContext(Dispatchers.Default) {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(bmp)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(accent, 0xFF16121A.toInt(), accent2), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        })
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun p(size: Float, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = 0xFFFFFFFF.toInt(); this.alpha = alpha; typeface = bold }
        // Cover + title at the top.
        cover?.let { b ->
            val dst = RectF(90f, 110f, 330f, 350f)
            val path = android.graphics.Path().apply { addRoundRect(dst, 36f, 36f, android.graphics.Path.Direction.CW) }
            cv.save(); cv.clipPath(path); cv.drawBitmap(b, null, dst, Paint(Paint.FILTER_BITMAP_FLAG)); cv.restore()
        }
        fun clip(s: String, paint: Paint, max: Float): String { var t = s; while (t.length > 1 && paint.measureText(t) > max) t = t.dropLast(2) + "…"; return t }
        cv.drawText(clip(song.title, p(50f), 620f), 370f, 210f, p(50f))
        cv.drawText(clip(song.artist, p(38f), 620f), 370f, 270f, p(38f, 190))
        // The line, wrapped, big.
        val lp = p(if (line.length > 90) 64f else 84f)
        val words = line.split(' ')
        val rows = mutableListOf<String>(); var cur = ""
        for (wd in words) { val t = if (cur.isEmpty()) wd else "$cur $wd"; if (lp.measureText(t) > w - 180f && cur.isNotEmpty()) { rows += cur; cur = wd } else cur = t }
        if (cur.isNotEmpty()) rows += cur
        val lh = lp.textSize * 1.25f
        var y = (h - rows.size * lh) / 2f + lp.textSize + 60f
        rows.take(9).forEach { cv.drawText(it, 90f, y, lp); y += lh }
        cv.drawText("ykwim", 90f, h - 100f, p(40f, 170))
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        File(dir, "ykwim-lyric.png").also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; bmp.recycle() }
    }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share lyric"))
}

fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()
