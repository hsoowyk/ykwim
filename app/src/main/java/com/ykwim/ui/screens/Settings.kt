package com.ykwim.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Backup
import com.ykwim.data.LocalStore
import com.ykwim.data.Pref
import com.ykwim.data.Prefs
import com.ykwim.playback.AudioCache
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Segmented
import com.ykwim.ui.components.SettingCard
import com.ykwim.ui.components.SettingRow
import com.ykwim.ui.components.SliderRow
import com.ykwim.ui.components.SwitchRow
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.components.rememberMotion
import com.ykwim.ui.theme.Accents
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Cat(val label: String, val icon: ImageVector) {
    Look("Look", YkIcons.palette), Player("Player", YkIcons.tune), Lyrics("Lyrics", YkIcons.lyrics),
    Audio("Audio", YkIcons.wave), Storage("Storage", YkIcons.storage), Account("Account", YkIcons.person),
}

@Composable
private fun <T> Pref<T>.v(): T = state.collectAsState().value

@Composable
fun SettingsScreen(bottomPad: Dp, onLogin: () -> Unit, onDiscord: () -> Unit, onBack: () -> Unit) {
    val c = Yk.colors
    var cat by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).press(onClick = onBack), contentAlignment = Alignment.Center) { Icon(YkIcons.back, c.text, contentDescription = "Back") }
            Txt("Settings", size = 26.sp, weight = FontWeight.Black)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Cat.entries.forEachIndexed { i, k ->
                val on = i == cat
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.press { cat = i }) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.accent else c.surface),
                        contentAlignment = Alignment.Center,
                    ) { Icon(k.icon, if (on) c.onAccent else c.textSoft, size = 24.dp) }
                    Txt(k.label, size = 12.sp, weight = FontWeight.Black, color = if (on) c.accent else c.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        AnimatedContent(cat, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "cat") { k ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (Cat.entries[k]) {
                    Cat.Look -> LookSettings()
                    Cat.Player -> PlayerSettings()
                    Cat.Lyrics -> LyricsSettings()
                    Cat.Audio -> AudioSettings()
                    Cat.Storage -> StorageSettings()
                    Cat.Account -> AccountSettings(onLogin, onDiscord)
                }
            }
        }
    }
}

@Composable
private fun LookSettings() {
    val c = Yk.colors
    // Live preview: a tiny player that reflects every change instantly.
    val motion = rememberMotion(true)
    Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.45f), c.bg, c.accent2.copy(alpha = 0.3f))))) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(104.dp).graphicsLayer { rotationZ = motion.rotation }.clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(c.accent, c.surfaceHigh, c.accent2, c.accent)))
            ) { Box(Modifier.align(Alignment.Center).size(18.dp).clip(CircleShape).background(c.bg)) }
            Spacer(Modifier.width(18.dp))
            Column {
                Txt("Preview", size = 22.sp, weight = FontWeight.Black)
                Txt("ykwim", size = 14.sp, weight = FontWeight.SemiBold, color = c.textSoft)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(CircleShape).background(c.accent).padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Txt("Play", size = 13.sp, weight = FontWeight.Black, color = c.onAccent)
                }
            }
        }
    }
    SettingCard("Theme") {
        Segmented(listOf("System", "Dark", "Light"), Prefs.theme.v()) { Prefs.theme.set(it) }
        SwitchRow("Pure black", "OLED-friendly dark background", Prefs.pureBlack.v()) { Prefs.pureBlack.set(it) }
    }
    SettingCard("Accent") {
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val sel = Prefs.accent.v()
            Accents.forEachIndexed { i, (d, l, _) ->
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (c.dark) d else l)
                        .border(3.dp, if (i == sel) c.text else c.surface, CircleShape).press { Prefs.accent.set(i) },
                    contentAlignment = Alignment.Center,
                ) { if (i == sel) Icon(YkIcons.check, c.onAccent, size = 18.dp) }
            }
        }
    }
    SettingCard("Disc") {
        SwitchRow("Spin the cover", "The round cover turns like a record while playing", Prefs.spin.v()) { Prefs.spin.set(it) }
        SliderRow("One turn every", Prefs.spinSeconds.v(), 4f..30f, 1f, { "${it.toInt()} s" }) { Prefs.spinSeconds.set(it) }
    }
    SettingCard("Player background") {
        SwitchRow("Reactive gradient", "Colors pulse with bass and treble", Prefs.reactiveBg.v()) { Prefs.reactiveBg.set(it) }
    }
}

@Composable
private fun PlayerSettings() {
    SettingCard("Feel") {
        SwitchRow("Haptics", "Tiny taps on every press", Prefs.haptics.v()) { Prefs.haptics.set(it) }
        SwitchRow("UI sounds", "Soft pops and ticks", Prefs.uiSounds.v()) { Prefs.uiSounds.set(it) }
        SliderRow("Hide time labels after", Prefs.labelsHideSec.v(), 1f..10f, 1f, { "${it.toInt()} s" }) { Prefs.labelsHideSec.set(it) }
    }
    SettingCard("Queue") {
        SwitchRow("Autoplay radio", "Keep going with similar songs when the queue ends", Prefs.autoRadio.v()) { Prefs.autoRadio.set(it) }
        SwitchRow("Private session", "Don't save what you play to history", Prefs.privateSession.v()) { Prefs.privateSession.set(it) }
    }
}

@Composable
private fun LyricsSettings() {
    SettingCard("Display") {
        SliderRow("Text size", Prefs.lyricsSize.v(), 20f..44f, 1f, { "${it.toInt()} sp" }) { Prefs.lyricsSize.set(it) }
        SwitchRow("Stretch the sung syllable", "Words widen as they're sung", Prefs.lyricsStretch.v()) { Prefs.lyricsStretch.set(it) }
    }
    SettingCard("Sources (tap to toggle)") {
        val enabled = Prefs.lyricsSources.v().split(',').filter { it.isNotBlank() }
        com.ykwim.lyrics.Lyrics.sources.forEach { (key, name) ->
            SwitchRow(name, null, key in enabled) { on ->
                val list = if (on) enabled + key else enabled - key
                Prefs.lyricsSources.set(com.ykwim.lyrics.Lyrics.sources.map { it.first }.filter { it in list }.joinToString(","))
            }
        }
    }
}

@Composable
private fun AudioSettings() {
    SettingCard("Sound") {
        SwitchRow("Normalize volume", "Every song at about the same loudness", Prefs.normalize.v()) { Prefs.normalize.set(it) }
        SwitchRow("Skip silence", "Trim quiet gaps", Prefs.skipSilence.v()) { Prefs.skipSilence.set(it) }
        SliderRow("Fade between songs", Prefs.fadeSec.v(), 0f..12f, 1f, { if (it == 0f) "Off" else "${it.toInt()} s" }) { Prefs.fadeSec.set(it) }
    }
    SettingCard("Tempo") {
        SliderRow("Speed", Prefs.speed.v(), 0.5f..2f, 0.05f, { "%.2fx".format(it) }) { Prefs.speed.set(it) }
        SliderRow("Pitch", Prefs.pitch.v(), 0.5f..2f, 0.05f, { "%.2fx".format(it) }) { Prefs.pitch.set(it) }
        SettingRow("Reset", "Back to 1.00x", onClick = { Prefs.speed.set(1f); Prefs.pitch.set(1f) })
    }
}

@Composable
private fun StorageSettings() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var used by remember { mutableLongStateOf(-1L) }
    LaunchedEffect(Unit) { used = withContext(Dispatchers.IO) { runCatching { AudioCache.get(ctx).cacheSpace }.getOrDefault(0L) } }
    SettingCard("Song cache") {
        SettingRow("In use", if (used < 0) "…" else "%.1f MB".format(used / 1048576f))
        SliderRow("Max size", Prefs.cacheGb.v(), 0.25f..8f, 0.25f, { "%.2f GB".format(it) }) { Prefs.cacheGb.set(it) }
        SettingRow("Clear cache", "Applies to songs not playing right now", onClick = {
            scope.launch {
                withContext(Dispatchers.IO) { val cache = AudioCache.get(ctx); cache.keys.toList().forEach { k -> runCatching { cache.removeResource(k) } } }
                used = 0; Toast.makeText(ctx, "Cache cleared", Toast.LENGTH_SHORT).show()
            }
        })
    }
    SettingCard("History") {
        SettingRow("Clear listening history", null, onClick = { LocalStore.clearHistory(); Toast.makeText(ctx, "History cleared", Toast.LENGTH_SHORT).show() })
    }
}

@Composable
private fun AccountSettings(onLogin: () -> Unit, onDiscord: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { Backup.write(ctx, uri) }
                .onSuccess { Toast.makeText(ctx, "Backup saved", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { Backup.read(ctx, uri) }
                .onSuccess { Toast.makeText(ctx, "Restored", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    SettingCard("YouTube account") {
        val me by com.ykwim.data.Account.me.collectAsState()
        val cookie by com.ykwim.data.Account.cookie.collectAsState()
        if (cookie == null) SettingRow("Sign in with Google", "Your feed, likes and playlists", onClick = onLogin)
        else {
            SettingRow("Signed in", me?.name ?: "YouTube Music")
            SettingRow("Sign out", "Forget the account on this phone", onClick = { com.ykwim.data.Account.signOut() })
        }
    }
    SettingCard("Discord") {
        val dt by com.ykwim.playback.Discord.token.collectAsState()
        if (dt == null) SettingRow("Show what you're listening to", "Log in to Discord. Discord doesn't officially allow apps to use your account this way — use at your own risk.", onClick = onDiscord)
        else {
            SwitchRow("Rich presence", "\"Listening to YouTube Music\" on your profile", Prefs.discord.v()) { Prefs.discord.set(it) }
            SettingRow("Disconnect Discord", null, onClick = { com.ykwim.playback.Discord.signOut() })
        }
    }
    SettingCard("Listen together") {
        com.ykwim.ui.components.NameField()
    }
    SettingCard("Backup") {
        SettingRow("Back up", "Settings, favorites and history in one file", onClick = {
            save.launch("ykwim-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json")
        })
        SettingRow("Restore", "Load a ykwim backup file", onClick = { open.launch(arrayOf("application/json", "*/*")) })
    }
}
