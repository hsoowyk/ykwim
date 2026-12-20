package com.ykwim.ui.screens

import com.ykwim.plugins.labels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.data.Prefs
import com.ykwim.plugins.CatalogEntry
import com.ykwim.plugins.Installer
import com.ykwim.plugins.Plugins
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.launch

private sealed interface Step {
    data object Ask : Step
    data class Loading(val url: String) : Step
    data class Pick(val url: String, val name: String, val entries: List<CatalogEntry>) : Step
    data class Installing(val done: Int, val total: Int, val now: String) : Step
    data class Failed(val msg: String) : Step
    data class Done(val failed: List<String>) : Step
}

/**
 * First run: ykwim ships with no music source. Ask whether the user has their own plugin
 * repository or wants ykwim's default one (hosted on GitHub), then install what they pick.
 */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val c = Yk.colors
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<Step>(Step.Ask) }
    var own by remember { mutableStateOf("") }

    fun load(raw: String) {
        val url = Installer.repoUrl(raw)
        step = Step.Loading(url)
        scope.launch {
            Plugins.catalog(url)
                .onSuccess { (name, list) -> step = if (list.isEmpty()) Step.Failed("That repository has no plugins.") else Step.Pick(url, name, list) }
                .onFailure { step = Step.Failed(it.message ?: "Could not load the repository") }
        }
    }

    fun install(url: String, picked: List<CatalogEntry>) {
        Plugins.addCatalog(url)
        scope.launch {
            val failed = mutableListOf<String>()
            picked.forEachIndexed { i, e ->
                step = Step.Installing(i, picked.size, e.name)
                Plugins.install { Installer.fromCatalog(e) }.onFailure { failed += "${e.name}: ${it.message ?: "failed"}" }
            }
            step = Step.Done(failed)
        }
    }

    fun finish() { Prefs.setupDone.set(true); onDone() }

    Column(
        Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Txt("ykwim", size = 40.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, color = c.accent)
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "setup") { s ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (s) {
                    Step.Ask -> {
                        Txt("Where should your music come from?", size = 24.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, maxLines = 3)
                        Txt("ykwim plays nothing by itself: songs, lyrics and covers come from plugins. Pick a plugin repository to start.",
                            size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 5)
                        Choice("ykwim default", "YouTube Music (NewPipe Extractor) and lyrics, from ykwim's repository on GitHub.", YkIcons.note, primary = true) {
                            load(Installer.DEFAULT_REPO)
                        }
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(16.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Txt("I have a repository", size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                                Txt("A ykwim-compatible index.json (meofishes repositories work too). GitHub repo links are fine.",
                                    size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3)
                                Field(own, { own = it }, placeholder = "https://github.com/you/plugins")
                                Button("Use this repository", YkIcons.link, enabled = own.isNotBlank(), modifier = Modifier.fillMaxWidth()) { load(own.trim()) }
                            }
                        }
                        Txt("Skip for now", size = 13.sp, weight = FontWeight.Bold, color = c.muted,
                            modifier = Modifier.clip(CircleShape).press(onClick = ::finish).padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                    is Step.Loading -> {
                        Txt("Reading the repository…", size = 20.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                        Txt(s.url, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2)
                    }
                    is Step.Pick -> {
                        val picked = remember(s) { mutableStateListOf<String>().apply { addAll(s.entries.filter { it.recommended }.map { it.id }.ifEmpty { s.entries.map { it.id } }) } }
                        Txt(s.name, size = 24.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, maxLines = 2)
                        Txt("Choose the plugins to install. You can add or remove plugins later in Settings → Plugins.",
                            size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 4)
                        s.entries.forEach { e ->
                            val on = e.id in picked
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f) else androidx.compose.ui.graphics.Color.Black)
                                    .press { if (on) picked.remove(e.id) else picked.add(e.id) }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape).background(if (on) c.accent else c.bg).border(2.dp, if (on) c.accent else c.muted, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) { if (on) Icon(YkIcons.check, c.onAccent, size = 16.dp) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Txt(e.name + (if (e.recommended) "  ★" else ""), size = 15.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, maxLines = 1)
                                    if (e.description.isNotEmpty()) Txt(e.description, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3)
                                    Txt((e.labels.joinToString(" · ") + " · v" + e.version).trim(' ', '·'), size = 11.sp, weight = FontWeight.Bold, color = c.muted, maxLines = 1)
                                }
                            }
                        }
                        Button(if (picked.isEmpty()) "Pick at least one" else "Install ${picked.size}", YkIcons.download, primary = true, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                            install(s.url, s.entries.filter { it.id in picked })
                        }
                        Button("Back", modifier = Modifier.fillMaxWidth()) { step = Step.Ask }
                    }
                    is Step.Installing -> {
                        Txt("Installing ${s.done + 1} of ${s.total}…", size = 20.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                        Txt(s.now, size = 14.sp, weight = FontWeight.SemiBold, color = c.muted)
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))) {
                            Box(Modifier.fillMaxWidth((s.done + 0.5f) / s.total).height(8.dp).clip(CircleShape).background(c.accent))
                        }
                    }
                    is Step.Failed -> {
                        Txt("That didn't work", size = 22.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                        Txt(s.msg, size = 13.sp, weight = FontWeight.SemiBold, color = c.accent, maxLines = 6)
                        Button("Try again", primary = true, modifier = Modifier.fillMaxWidth()) { step = Step.Ask }
                    }
                    is Step.Done -> {
                        Txt(if (s.failed.isEmpty()) "All set ♪" else "Almost set", size = 24.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display)
                        s.failed.forEach { Txt(it, size = 12.sp, weight = FontWeight.SemiBold, color = c.accent, maxLines = 3) }
                        Button("Start listening", YkIcons.play, primary = true, modifier = Modifier.fillMaxWidth()) { finish() }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Choice(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, primary: Boolean, onClick: () -> Unit) {
    val c = Yk.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (primary) c.accent else androidx.compose.ui.graphics.Color.Black).press(scaleTo = 0.97f, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, if (primary) c.onAccent else c.text, size = 28.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt(title, size = 17.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, color = if (primary) c.onAccent else c.text)
            Txt(sub, size = 12.sp, weight = FontWeight.SemiBold, color = (if (primary) c.onAccent else c.muted).copy(alpha = 0.85f), maxLines = 3)
        }
    }
}
