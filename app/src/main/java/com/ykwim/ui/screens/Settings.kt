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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/** The five categories (design v2). The bottom bar turns into these while Settings is open. */
enum class SettingsCat(val label: String, val icon: ImageVector) {
    Sound("Sound", YkIcons.note), Look("Look", YkIcons.palette), Plugins("Plugins", YkIcons.plugin),
    Library("Library", YkIcons.storage), You("You", YkIcons.person),
}

/** Which category is open; the bottom bar in AppRoot reads and sets it. */
object SettingsNav { var cat by androidx.compose.runtime.mutableIntStateOf(0) }

@Composable
private fun <T> Pref<T>.v(): T = state.collectAsState().value

@Composable
fun SettingsScreen(
    bottomPad: Dp, onLogin: () -> Unit, onDiscord: () -> Unit,
    onPlugins: () -> Unit = {}, onLogs: () -> Unit = {}, onBlocked: () -> Unit = {}, onStats: () -> Unit = {}, onHome: () -> Unit = {}, onBack: () -> Unit,
) {
    val c = Yk.colors
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        // Search across every category, then a home button.
        Row(Modifier.padding(start = 12.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = onBack)
            Row(
                Modifier.weight(1f).height(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(YkIcons.search, c.text.copy(alpha = 0.7f), size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Txt("Search settings…", size = 13.sp, weight = FontWeight.Medium, color = c.text.copy(alpha = 0.5f))
                    androidx.compose.foundation.text.BasicTextField(
                        query, { query = it.take(40) }, singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                        textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = com.ykwim.ui.theme.Body),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) Box(Modifier.size(30.dp).press { query = "" }, contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.muted, size = 15.dp, contentDescription = "Clear") }
            }
            com.ykwim.ui.components.CircleButton(YkIcons.home, "Home", onClick = onHome)
        }
        if (query.isNotBlank()) { SettingsSearchResults(query) { k -> SettingsNav.cat = k; query = "" }; return@Column }
        Txt(SettingsCat.entries[SettingsNav.cat].label, size = 34.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Expanded, modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 4.dp))
        AnimatedContent(SettingsNav.cat, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "cat") { k ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (SettingsCat.entries[k]) {
                    SettingsCat.Sound -> { AudioSettings(); PlayerSettings(onBlocked, onStats); ExtraSettings("player"); ExtraSettings("audio") }
                    SettingsCat.Look -> { LookSettings(); LyricsSettings(); ExtraSettings("look"); ExtraSettings("lyrics") }
                    SettingsCat.Plugins -> PluginSettings(onPlugins)
                    SettingsCat.Library -> { StorageSettings(); ExtraSettings("storage") }
                    SettingsCat.You -> { AccountSettings(onLogin, onDiscord); DevSettings(onLogs, onPlugins); ExtraSettings("account"); ExtraSettings("dev") }
                }
            }
        }
    }
}

@Composable
private fun PluginSettings(onPlugins: () -> Unit) {
    val c = Yk.colors
    val plugs by com.ykwim.plugins.Plugins.plugins.collectAsState()
    SettingCard("Plugins") {
        SettingRow("Manage plugins", "${plugs.size} installed · sources, lyrics, looks and more", onClick = onPlugins) { Icon(YkIcons.next, c.muted, size = 18.dp) }
        SwitchRow("Update by themselves", "Install plugin updates from your repositories in the background", Prefs.autoUpdatePlugins.v()) { Prefs.autoUpdatePlugins.set(it) }
    }
}

/** One searchable setting: label, category, and other words people use for it. */
private class Entry(val label: String, val cat: SettingsCat, val words: String = "")

private val Index = listOf(
    Entry("Equalizer", SettingsCat.Sound, "eq equalizador graves agudos bands bass treble"),
    Entry("Bass boost", SettingsCat.Sound, "grave reforço graves bass"),
    Entry("Reverb", SettingsCat.Sound, "eco room sala reverberação"),
    Entry("Pre-amp", SettingsCat.Sound, "gain ganho preamp loud"),
    Entry("Normalize volume", SettingsCat.Sound, "loudness normalizar volume igual replaygain"),
    Entry("Balance", SettingsCat.Sound, "esquerda direita left right equilíbrio"),
    Entry("Mono", SettingsCat.Sound, "um fone single channel"),
    Entry("Headphone crossfeed", SettingsCat.Sound, "fone crossfeed headphones"),
    Entry("Speed", SettingsCat.Sound, "velocidade tempo rápido lento nightcore slowed"),
    Entry("Pitch", SettingsCat.Sound, "tom afinação nightcore"),
    Entry("Skip silence", SettingsCat.Sound, "silêncio pular"),
    Entry("Fade between songs", SettingsCat.Sound, "crossfade transição fade gapless"),
    Entry("Sound mode", SettingsCat.Sound, "modo efeitos effects"),
    Entry("Ambient sound", SettingsCat.Sound, "chuva rain ambiente noise ruído"),
    Entry("Streaming quality", SettingsCat.Sound, "qualidade bitrate flac lossless hi-res data dados"),
    Entry("Data saver", SettingsCat.Sound, "economia dados mobile 4g"),
    Entry("Autoplay radio", SettingsCat.Sound, "rádio autoplay continuar infinite"),
    Entry("Smart shuffle", SettingsCat.Sound, "aleatório shuffle misturar"),
    Entry("Skip-aware radio", SettingsCat.Sound, "pular skip rádio"),
    Entry("SponsorBlock", SettingsCat.Sound, "sponsor patrocínio intro skip"),
    Entry("Private session", SettingsCat.Sound, "privado incógnito incognito history"),
    Entry("Remember the queue", SettingsCat.Sound, "fila queue restore lembrar"),
    Entry("Sleep timer", SettingsCat.Sound, "dormir timer sono shake"),
    Entry("Pause rules", SettingsCat.Sound, "pausar fone headphones calls ligação"),
    Entry("Haptics", SettingsCat.Sound, "vibração vibrate haptic"),
    Entry("UI sounds", SettingsCat.Sound, "sons clique click"),
    Entry("Hidden songs & blocked artists", SettingsCat.Sound, "bloquear block esconder hide"),
    Entry("Palette", SettingsCat.Look, "tema theme cores colors"),
    Entry("Theme", SettingsCat.Look, "escuro claro dark light modo"),
    Entry("AMOLED black", SettingsCat.Look, "preto black oled amoled"),
    Entry("Material You", SettingsCat.Look, "wallpaper papel parede dynamic"),
    Entry("Accent", SettingsCat.Look, "cor destaque color"),
    Entry("Your name", SettingsCat.Look, "nome greeting saudação"),
    Entry("Start on", SettingsCat.Look, "aba inicial start tab"),
    Entry("Home shelves", SettingsCat.Look, "home prateleiras seções sections"),
    Entry("Square covers", SettingsCat.Look, "capas quadradas covers"),
    Entry("Interface size", SettingsCat.Look, "tamanho escala scale zoom"),
    Entry("Player style", SettingsCat.Look, "player estilo disco vinil classic cover"),
    Entry("Spin the cover", SettingsCat.Look, "girar disco spin rotation"),
    Entry("Reactive gradient", SettingsCat.Look, "fundo background gradiente"),
    Entry("Lyrics text size", SettingsCat.Look, "letra tamanho texto lyrics"),
    Entry("Translate lyrics", SettingsCat.Look, "tradução traduzir letra translation"),
    Entry("Latin letters", SettingsCat.Look, "romanização romaji romanize"),
    Entry("Lyrics sources", SettingsCat.Look, "letra fontes provider lrclib"),
    Entry("Manage plugins", SettingsCat.Plugins, "plugin extensões fonte source repo"),
    Entry("Plugin updates", SettingsCat.Plugins, "atualizar update auto"),
    Entry("Song cache", SettingsCat.Library, "cache armazenamento storage espaço"),
    Entry("Clear cache", SettingsCat.Library, "limpar cache apagar"),
    Entry("Listening history", SettingsCat.Library, "histórico history apagar"),
    Entry("Downloads", SettingsCat.Library, "baixar offline download"),
    Entry("Account", SettingsCat.You, "conta login entrar youtube google sign"),
    Entry("Backup", SettingsCat.You, "backup restaurar restore exportar"),
    Entry("Import from Metrolist", SettingsCat.You, "importar metrolist"),
    Entry("Discord", SettingsCat.You, "discord rich presence status"),
    Entry("Listen together", SettingsCat.You, "juntos together amigos room sala"),
    Entry("Logs", SettingsCat.You, "logs debug erro error"),
    Entry("Crash reports", SettingsCat.You, "crash travou erro"),
    Entry("About", SettingsCat.You, "sobre versão version"),
)

@Composable
private fun SettingsSearchResults(query: String, onOpen: (Int) -> Unit) {
    val c = Yk.colors
    val hits = remember(query) {
        val q = com.ykwim.library.Fuzzy.tokens(query)
        Index.map { e ->
            val words = com.ykwim.library.Fuzzy.tokens(e.label + " " + e.words)
            // Every typed word must match some word (start, exact or one typo); the label counts more.
            val score = q.sumOf { w -> words.maxOfOrNull { com.ykwim.library.Fuzzy.wordScore(w, it) } ?: 0.0 }
            val ok = q.all { w -> words.any { com.ykwim.library.Fuzzy.wordScore(w, it) > 0 } }
            e to if (ok) score + if (e.label.contains(query, true)) 1.0 else 0.0 else 0.0
        }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (hits.isEmpty()) com.ykwim.ui.components.EmptyNote("Nothing found", "Try another word, in English or Portuguese.")
        hits.forEach { e ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.card).press(scaleTo = 0.98f) { onOpen(e.cat.ordinal) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(e.cat.icon, c.accent, size = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(e.label, size = 15.sp, weight = FontWeight.Bold)
                    Txt(e.cat.label, size = 12.sp, weight = FontWeight.Normal, color = c.muted)
                }
                Icon(YkIcons.next, c.muted, size = 16.dp)
            }
        }
    }
}

@Composable
private fun LookSettings() {
    val c = Yk.colors
    // Live preview: a tiny player that reflects every change instantly.
    val motion = rememberMotion(true)
    Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(c.accent.copy(alpha = 0.45f), c.bg, c.accent2.copy(alpha = 0.3f))))) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(104.dp).graphicsLayer { rotationZ = motion.rotation }.clip(CircleShape)
                    .background(Brush.sweepGradient(listOf(c.accent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f), c.accent2, c.accent)))
            ) { Box(Modifier.align(Alignment.Center).size(18.dp).clip(CircleShape).background(c.bg)) }
            Spacer(Modifier.width(18.dp))
            Column {
                Txt("Preview", size = 22.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                Txt("ykwim", size = 14.sp, weight = FontWeight.SemiBold, color = c.textSoft)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.clip(CircleShape).background(c.accent).padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Txt("Play", size = 13.sp, weight = FontWeight.Bold, color = c.onAccent)
                }
            }
        }
    }
    SettingCard("Palette") {
        // meofishes' themes, ready-made; "ykwim" uses the theme + accent below.
        val sel = Prefs.palette.v()
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            com.ykwim.ui.theme.Palettes.forEachIndexed { i, (name, p) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.press { Prefs.palette.set(i); com.ykwim.plugins.Plugins.emit("theme.change", mapOf("theme" to name)) }) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(p?.bg ?: c.bg).border(3.dp, if (i == sel) c.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(20.dp).clip(CircleShape).background(p?.accent ?: c.accent)) }
                    Txt(name, size = 11.sp, weight = FontWeight.Bold, color = if (i == sel) c.accent else c.muted, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
    SettingCard("Your name") {
        var n by remember { mutableStateOf(Prefs.name.value) }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f)).padding(horizontal = 14.dp, vertical = 14.dp)) {
            if (n.isEmpty()) Txt("For the greeting on Home", size = 14.sp, weight = FontWeight.Bold, color = c.muted)
            androidx.compose.foundation.text.BasicTextField(n, { n = it.take(30); Prefs.name.set(n.trim()) }, singleLine = true, cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                textStyle = androidx.compose.ui.text.TextStyle(color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = com.ykwim.ui.theme.Nunito), modifier = Modifier.fillMaxWidth())
        }
    }
    if (Prefs.palette.v() == 0) SettingCard("Theme") {
        Segmented(listOf("System", "Dark", "Light"), Prefs.theme.v()) { Prefs.theme.set(it); com.ykwim.plugins.Plugins.emit("theme.change", mapOf("theme" to listOf("system", "dark", "light")[it])) }
        if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow("Material You", "Colors from your wallpaper", Prefs.materialYou.v()) { Prefs.materialYou.set(it) }
        SwitchRow("AMOLED black", "True black background in dark mode (works with Material You too)", Prefs.pureBlack.v()) { Prefs.pureBlack.set(it) }
    }
    SettingCard("Layout") {
        Txt("Start on", size = 13.sp, weight = FontWeight.Bold, color = c.muted)
        Segmented(com.ykwim.ui.Tab.entries.map { it.label }, com.ykwim.ui.Tab.fromSaved(Prefs.startTab.v()).ordinal) { Prefs.startTab.set(com.ykwim.ui.Tab.entries[it].saved) }
        SwitchRow("Square covers", "Song covers as rounded squares instead of discs", Prefs.squareCovers.v()) { Prefs.squareCovers.set(it) }
        Txt("Home shelves", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.padding(top = 8.dp))
        val hidden = Prefs.homeHidden.v().split(',').filter { it.isNotBlank() }.toSet()
        HomeShelves.forEach { (key, label) ->
            SwitchRow(label, null, key !in hidden) { on -> Prefs.homeHidden.set((if (on) hidden - key else hidden + key).joinToString(",")) }
        }
    }
    SettingCard("Interface size") {
        SliderRow("Size", Prefs.uiScale.v(), 0.75f..1.2f, 0.05f, { "${(it * 100).toInt()}%" }) { Prefs.uiScale.set(it) }
        Txt("Smaller makes margins, covers and text more compact.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2)
    }
    if (Prefs.palette.v() == 0 && !(Prefs.materialYou.v() && android.os.Build.VERSION.SDK_INT >= 31)) SettingCard("Accent") {
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val sel = Prefs.accent.v()
            Accents.forEachIndexed { i, (d, l, _) ->
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (c.dark) d else l)
                        .border(3.dp, if (i == sel) c.text else androidx.compose.ui.graphics.Color.Black, CircleShape).press { Prefs.accent.set(i) },
                    contentAlignment = Alignment.Center,
                ) { if (i == sel) Icon(YkIcons.check, c.onAccent, size = 18.dp) }
            }
        }
    }
    SettingCard("Disc") {
        SwitchRow("Spin the cover", "The round cover turns like a record while playing", Prefs.spin.v()) { Prefs.spin.set(it) }
        SliderRow("One turn every", Prefs.spinSeconds.v(), 4f..30f, 1f, { "${it.toInt()} s" }) { Prefs.spinSeconds.set(it) }
    }
    SettingCard("Player style") {
        Segmented(listOf("Classic", "Vinyl", "Cover"), PlayerStyle.pref.v()) { PlayerStyle.pref.set(it) }
        Txt("Classic is the original player. Disc is the new design.", size = 12.sp, weight = FontWeight.SemiBold, color = Yk.colors.muted, modifier = Modifier.padding(top = 6.dp))
    }
    SettingCard("Player background") {
        SwitchRow("Reactive gradient", "Colors pulse with bass and treble", Prefs.reactiveBg.v()) { Prefs.reactiveBg.set(it) }
    }
}

@Composable
private fun PlayerSettings(onBlocked: () -> Unit, onStats: () -> Unit) {
    SettingCard("Feel") {
        SwitchRow("Haptics", "Tiny taps on every press", Prefs.haptics.v()) { Prefs.haptics.set(it) }
        SwitchRow("UI sounds", "Soft pops and ticks", Prefs.uiSounds.v()) { Prefs.uiSounds.set(it) }
        SliderRow("Hide time labels after", Prefs.labelsHideSec.v(), 1f..10f, 1f, { "${it.toInt()} s" }) { Prefs.labelsHideSec.set(it) }
    }
    SettingCard("Queue") {
        SwitchRow("Autoplay radio", "Keep going with similar songs when the queue ends", Prefs.autoRadio.v()) { Prefs.autoRadio.set(it) }
        SwitchRow("Private session", "Don't save what you play to history or stats", Prefs.privateSession.v()) { Prefs.privateSession.set(it) }
        SwitchRow("Remember the queue", "Pick up where you left off after closing the app", Prefs.restoreQueue.v()) { Prefs.restoreQueue.set(it) }
        SwitchRow("Smart shuffle", "The same artist doesn't play twice in a row when it can be avoided", Prefs.smartShuffle.v()) { Prefs.smartShuffle.set(it) }
        SwitchRow("Fade on play and pause", "A quick soft fade instead of a hard cut", Prefs.fadePause.v()) { Prefs.fadePause.set(it) }
    }
    SettingCard("Skip parts without music") {
        SwitchRow("SponsorBlock", "Talking, intros, sponsors and \"subscribe\" bits in music videos are skipped (community database at sponsor.ajay.app)", Prefs.sponsorBlock.v()) { Prefs.sponsorBlock.set(it) }
        if (Prefs.sponsorBlock.v()) {
            val on = Prefs.sbCats.v().split(',').filter { it.isNotBlank() }
            com.ykwim.playback.SponsorBlock.CATEGORIES.forEach { (key, label) ->
                SwitchRow(label, null, key in on) { v -> Prefs.sbCats.set((if (v) on + key else on - key).joinToString(",")) }
            }
        }
    }
    SettingCard("Radio brain") {
        MoodDial()
        SwitchRow("Skip-aware radio", "Leave out hidden songs, blocked artists and songs you always skip", Prefs.skipAware.v()) { Prefs.skipAware.set(it) }
        SettingRow("Hidden songs & blocked artists", "Manage what never plays", onClick = onBlocked)
        SettingRow("Your listening stats", "Minutes, top songs, receipts — stored only on this phone", onClick = onStats)
    }
}

@Composable
private fun LyricsSettings() {
    val c = Yk.colors
    SettingCard("Display") {
        SliderRow("Text size", Prefs.lyricsSize.v(), 20f..44f, 1f, { "${it.toInt()} sp" }) { Prefs.lyricsSize.set(it) }
        SwitchRow("Stretch the sung syllable", "Words widen as they're sung", Prefs.lyricsStretch.v()) { Prefs.lyricsStretch.set(it) }
        Segmented(listOf("Left", "Center"), Prefs.lyricsAlign.v()) { Prefs.lyricsAlign.set(it) }
        SwitchRow("Breathing dots", "Three dots during instrumental gaps longer than 5 s", Prefs.lyricsDots.v()) { Prefs.lyricsDots.set(it) }
    }
    SettingCard("Translation") {
        SwitchRow("Translate lyrics", "A translated line under each line (also the 文A button in the lyrics)", Prefs.translate.v()) { Prefs.translate.set(it) }
        val langs = listOf("" to "Phone", "en" to "English", "pt" to "Português", "es" to "Español", "fr" to "Français", "de" to "Deutsch", "ja" to "日本語", "ko" to "한국어")
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            langs.forEach { (code, label) ->
                val sel = Prefs.translateTo.v() == code
                Box(Modifier.clip(CircleShape).background(if (sel) c.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f)).press { Prefs.translateTo.set(code) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Txt(label, size = 13.sp, weight = FontWeight.Bold, color = if (sel) c.onAccent else c.textSoft)
                }
            }
        }
    }
    SettingCard("Latin letters") {
        Txt("Japanese kana, Korean hangul and Cyrillic, romanized", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted)
        Segmented(listOf("Off", "Under the line", "Instead"), Prefs.romanize.v()) { Prefs.romanize.set(it) }
    }
    SettingCard("Sources") {
        com.ykwim.plugins.Plugins.plugins.collectAsState().value
        val src = com.ykwim.plugins.Plugins.lyricSources()
        if (src.isEmpty()) Txt("No lyrics plugin enabled. Install one (LRCLIB, Kugou, NetEase…) in Under the hood → Plugins.", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3)
        src.forEachIndexed { i, (_, name) -> SettingRow("${i + 1}. $name", if (i == 0) "Asked first; word-synced lyrics always win" else null) }
        Txt("Order them in Plugins → Priority.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
    }
}

@Composable
private fun AudioSettings() {
    SettingCard("Sound") {
        SwitchRow("Normalize volume", "Every song at about the same loudness", Prefs.normalize.v()) { Prefs.normalize.set(it) }
        SwitchRow("Skip silence", "Trim quiet gaps", Prefs.skipSilence.v()) { Prefs.skipSilence.set(it) }
        SliderRow("Fade between songs", Prefs.fadeSec.v(), 0f..12f, 1f, { if (it == 0f) "Off" else "${it.toInt()} s" }) { Prefs.fadeSec.set(it) }
    }
    SettingCard("Sound mode") {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.ykwim.playback.Effects.MODES.forEachIndexed { i, m -> Pill(m, Prefs.soundMode.v() == i) { Prefs.soundMode.set(i) } }
        }
        Txt(when (Prefs.soundMode.v()) {
            1 -> "Faster and higher, like a sped-up record"; 2 -> "Slower, lower, with a soft room around it"
            3 -> "The music circles around your head — use headphones"; 4 -> "Takes the voice out (works best on songs with centered vocals)"
            else -> "Just the song"
        }, size = 13.sp, weight = FontWeight.SemiBold, color = Yk.colors.muted, maxLines = 2)
    }
    SettingCard("Effects") {
        SliderRow("Pre-amp", Prefs.preampDb.v(), -12f..6f, 0.5f, { if (it == 0f) "0 dB" else "%+.1f dB".format(it) }) { Prefs.preampDb.set(it) }
        SliderRow("Reverb", Prefs.reverb.v(), 0f..1f, 0.05f, { if (it == 0f) "Off" else "${(it * 100).toInt()}%" }) { Prefs.reverb.set(it) }
        SwitchRow("Headphone crossfeed", "Blends a little of each side into the other — easier on the ears", Prefs.crossfeed.v()) { Prefs.crossfeed.set(it) }
        SwitchRow("Mono", "Both ears hear the same", Prefs.mono.v()) { Prefs.mono.set(it) }
        SliderRow("Balance", Prefs.balance.v(), -1f..1f, 0.05f, { when { it < 0f -> "L ${(-it * 100).toInt()}%"; it > 0f -> "R ${(it * 100).toInt()}%"; else -> "Center" } }) { Prefs.balance.set(it) }
        SwitchRow("Pitch follows speed", "Like a record player: faster is higher", Prefs.pitchFollows.v()) { Prefs.pitchFollows.set(it) }
    }
    SettingCard("Ambient sound") {
        Txt("Rain, wind or noise under the music, made on the phone", size = 13.sp, weight = FontWeight.SemiBold, color = Yk.colors.muted)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.ykwim.playback.Effects.AMBIENT.forEachIndexed { i, m -> Pill(m, Prefs.ambient.v() == i) { Prefs.ambient.set(i) } }
        }
        if (Prefs.ambient.v() > 0) SliderRow("Volume", Prefs.ambientVol.v(), 0.05f..1f, 0.05f, { "${(it * 100).toInt()}%" }) { Prefs.ambientVol.set(it) }
    }
    SettingCard("Equalizer") {
        val bands by com.ykwim.playback.Eq.bands.collectAsState()
        val presets by com.ykwim.playback.Eq.presets.collectAsState()
        val on = Prefs.eqOn.v()
        SwitchRow("Equalizer", if (bands.isEmpty()) "Starts working once something plays" else "${bands.size} bands, uses Android's audio engine", on) { Prefs.eqOn.set(it) }
        if (on) {
            if (presets.isNotEmpty()) {
                val sel = Prefs.eqPreset.v()
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEachIndexed { i, name -> Pill(name, sel == i) { com.ykwim.playback.Eq.usePreset(i) } }
                    Pill("Flat", false) { com.ykwim.playback.Eq.reset() }
                }
            }
            Prefs.eqBands.v() // recompose when levels change
            val levels = com.ykwim.playback.Eq.levels()
            bands.forEachIndexed { i, b ->
                val hz = if (b.centerHz >= 1000) "%.1f kHz".format(b.centerHz / 1000f).replace(".0 ", " ") else "${b.centerHz} Hz"
                SliderRow(hz, (levels.getOrElse(i) { 0 }) / 100f, b.min / 100f..b.max / 100f, 0.5f, { "%+.1f dB".format(it) }) { com.ykwim.playback.Eq.setLevel(i, (it * 100).toInt()) }
            }
            SliderRow("Bass boost", Prefs.bassBoost.v(), 0f..1f, 0.05f, { if (it == 0f) "Off" else "${(it * 100).toInt()}%" }) { Prefs.bassBoost.set(it) }
        }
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
    val importMt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        Toast.makeText(ctx, "Importing…", Toast.LENGTH_SHORT).show()
        scope.launch {
            runCatching { com.ykwim.data.Metrolist.import(ctx, uri) }
                .onSuccess { Toast.makeText(ctx, "Imported ${it.liked} likes, ${it.plays} plays and ${it.playlists} playlists", Toast.LENGTH_LONG).show() }
                .onFailure { Toast.makeText(ctx, "Import failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }
    val loginPlugin = remember(com.ykwim.plugins.Plugins.plugins.collectAsState().value) { com.ykwim.data.Account.loginPlugin() }
    if (loginPlugin != null) SettingCard("Account · ${loginPlugin.name}") {
        val me by com.ykwim.data.Account.me.collectAsState()
        val cookie by com.ykwim.data.Account.cookie.collectAsState()
        if (cookie == null) SettingRow(loginPlugin.manifest.login?.label ?: "Sign in", "Your feed, likes and playlists", onClick = onLogin)
        else {
            SettingRow("Signed in", me?.name ?: loginPlugin.name)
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
        SettingRow("Back up", "Settings, favorites, history, playlists and stats in one file", onClick = {
            save.launch("ykwim-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json")
        })
        SettingRow("Restore", "Load a ykwim backup file", onClick = { open.launch(arrayOf("application/json", "*/*")) })
        SettingRow("Import from Metrolist", "Likes, history, play counts, playlists and searches from a Metrolist / InnerTune / OuterTune backup", onClick = { importMt.launch(arrayOf("*/*")) })
    }
}

@Composable
private fun DevSettings(onLogs: () -> Unit, onPlugins: () -> Unit) {
    val ctx = LocalContext.current
    SettingCard("Plugins") {
        val list by com.ykwim.plugins.Plugins.plugins.collectAsState()
        com.ykwim.plugins.Plugins.state.collectAsState().value
        val updates by com.ykwim.plugins.Updates.available.collectAsState()
        SettingRow("Plugins", "${list.size} installed · ${list.count { com.ykwim.plugins.Plugins.isEnabled(it.id) }} on" + (if (updates.isNotEmpty()) " · ${updates.size} updates" else "") + " · meofishes-compatible sources, lyrics, covers and scrobblers", onClick = onPlugins)
    }
    SettingCard("Diagnostics") {
        val v by com.ykwim.util.Log.version.collectAsState()
        val problems = remember(v) { com.ykwim.util.Log.entries().count { it.level >= com.ykwim.util.Log.Level.W } }
        SettingRow("Logs", "What's loading, what got stuck, which songs failed" + if (problems > 0) " · $problems problems" else "", onClick = onLogs)
        val crashes = remember(v) { com.ykwim.util.Log.crashes().size }
        SettingRow("Crash reports", if (crashes == 0) "No crashes 🎉" else "$crashes waiting · open Logs to read", onClick = onLogs)
    }
    SettingCard("About") {
        val info = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull() }
        SettingRow("ykwim", "Version ${info?.versionName ?: "?"} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}")
        val brain by com.ykwim.data.Brain.data.collectAsState()
        SettingRow("Local brain", "${brain.stats.size} songs known · ${brain.log.size} plays logged · ${brain.playlists.size} playlists")
    }
}
