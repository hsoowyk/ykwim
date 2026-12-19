package com.ykwim.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Yk
import com.ykwim.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Human-readable logs: what's loading, what got stuck, which lyrics source answered,
 * and the last crash. Filter by level or text, share in one tap.
 */
@Composable
fun LogsScreen(bottomPad: Dp, onBack: () -> Unit) {
    val c = Yk.colors
    val ctx = LocalContext.current
    val version by Log.version.collectAsState()
    var level by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var crashOpen by remember { mutableStateOf(false) }
    val crashes = remember(version) { Log.crashes() }
    val all = remember(version) { Log.entries() }
    val min = listOf(Log.Level.D, Log.Level.I, Log.Level.W, Log.Level.E)[level]
    val shown = remember(all, level, query) {
        all.asReversed().filter { it.level >= min && (query.isBlank() || it.tag.contains(query, true) || it.msg.contains(query, true)) }.take(1500)
    }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    val list = rememberLazyListState()
    LaunchedEffect(level, query) { list.scrollToItem(0) }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        state = list,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomPad),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = onBack)
                Spacer(Modifier.width(12.dp))
                Txt("logs", size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.weight(1f))
                Pill("Share", false, icon = YkIcons.share) {
                    val text = buildString {
                        crashes.firstOrNull()?.let { append(it.readText().take(20_000)).append("\n\n──── log ────\n") }
                        append(Log.text(1500))
                    }
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "ykwim logs").putExtra(Intent.EXTRA_TEXT, text), "Share logs"))
                }
                Box(Modifier.padding(start = 6.dp)) { Pill("Clear", false) { Log.clear() } }
            }
        }
        if (crashes.isNotEmpty()) item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accent.copy(alpha = 0.15f)).press(scaleTo = 0.98f) { crashOpen = !crashOpen }.padding(14.dp)) {
                Txt("Last crash · ${crashes.first().name.removePrefix("crash-").removeSuffix(".txt")}", size = 14.sp, weight = FontWeight.Bold, color = c.accent)
                val text = remember(crashes) { crashes.first().readText() }
                BasicText(
                    if (crashOpen) text.take(8000) else text.lineSequence().drop(2).take(4).joinToString("\n"),
                    style = TextStyle(color = c.textSoft, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Txt(if (crashOpen) "Tap to fold" else "Tap to read all", size = 12.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.weight(1f))
                    Pill("Dismiss", false) { Log.dismissCrashes(); Log.i("app", "Crash report dismissed") }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Everything", "Info+", "Problems", "Errors").forEachIndexed { i, label -> Pill(label, level == i) { level = i } }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(YkIcons.search, c.muted, size = 18.dp)
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (query.isEmpty()) Txt("Filter: play, stream, lyrics, net…", size = 14.sp, weight = FontWeight.Bold, color = c.muted)
                    BasicTextField(query, { query = it }, singleLine = true, cursorBrush = SolidColor(c.accent),
                        textStyle = TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = Nunito))
                }
            }
        }
        item { Txt("${shown.size} entries · newest first", size = 12.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(4.dp)) }
        items(shown) { e ->
            val tint = when (e.level) { Log.Level.E -> c.accent; Log.Level.W -> c.accent2; Log.Level.I -> c.text; Log.Level.D -> c.muted }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (e.level >= Log.Level.W) tint.copy(alpha = 0.08f) else c.bg).padding(horizontal = 8.dp, vertical = 5.dp)) {
                BasicText(fmt.format(Date(e.time)), style = TextStyle(color = c.muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace), modifier = Modifier.padding(end = 8.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(e.tag, style = TextStyle(color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Nunito))
                    BasicText(e.msg.take(2000), style = TextStyle(color = if (e.level == Log.Level.D) c.textSoft else c.text, fontSize = 12.sp, fontFamily = FontFamily.Monospace))
                }
            }
        }
    }
}
