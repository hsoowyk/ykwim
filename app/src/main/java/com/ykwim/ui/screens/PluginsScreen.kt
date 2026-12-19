package com.ykwim.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ykwim.plugins.Cap
import com.ykwim.plugins.CatalogEntry
import com.ykwim.plugins.Installer
import com.ykwim.plugins.Manifest
import com.ykwim.plugins.Plugin
import com.ykwim.plugins.Plugins
import com.ykwim.plugins.SettingDef
import com.ykwim.plugins.get
import com.ykwim.plugins.text
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.SettingCard
import com.ykwim.ui.components.SettingRow
import com.ykwim.ui.components.SwitchRow
import com.ykwim.ui.components.Toggle
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Nunito
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Settings → Plugins: installed plugins, their settings and logs, and installing new ones. */
@Composable
fun PluginsScreen(bottomPad: Dp, onBack: () -> Unit) {
    val c = Yk.colors
    // "" = list, "install", "p:<id>" = detail, "log:<id>" = log
    var page by rememberSaveable { mutableStateOf("") }
    fun up() { page = if (page.startsWith("log:")) "p:" + page.removePrefix("log:") else "" }
    BackHandler(page.isNotEmpty()) { up() }
    val plugins by Plugins.plugins.collectAsState()

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        val title = when {
            page == "install" -> "Add plugins"
            page.startsWith("p:") -> plugins.firstOrNull { it.id == page.removePrefix("p:") }?.name ?: "Plugin"
            page.startsWith("log:") -> "Log"
            else -> "Plugins"
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            com.ykwim.ui.components.CircleButton(YkIcons.back, "Back", onClick = { if (page.isEmpty()) onBack() else up() })
                Spacer(Modifier.width(12.dp))
            Txt(title.lowercase(), size = 26.sp, weight = FontWeight.Bold, family = com.ykwim.ui.theme.Display, modifier = Modifier.weight(1f))
            if (page.isEmpty()) {
                Row(
                    Modifier.clip(CircleShape).background(c.accent).press { page = "install" }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(YkIcons.plus, c.onAccent, size = 18.dp)
                    Spacer(Modifier.width(4.dp))
                    Txt("Add", size = 14.sp, weight = FontWeight.Bold, color = c.onAccent)
                }
                Spacer(Modifier.width(8.dp))
            }
        }
        AnimatedContent(page, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "plugins") { pg ->
            when {
                pg == "install" -> InstallPage(bottomPad) { id -> page = "p:$id" }
                pg.startsWith("p:") -> plugins.firstOrNull { it.id == pg.removePrefix("p:") }?.let { p ->
                    DetailPage(p, bottomPad, onLog = { page = "log:${p.id}" }, onGone = { page = "" })
                } ?: Box(Modifier.fillMaxSize())
                pg.startsWith("log:") -> plugins.firstOrNull { it.id == pg.removePrefix("log:") }?.let { LogPage(it, bottomPad) } ?: Box(Modifier.fillMaxSize())
                else -> ListPage(plugins, bottomPad) { page = "p:$it" }
            }
        }
    }
}

// ---------------------------------------------------------------- list

@Composable
private fun ListPage(plugins: List<Plugin>, bottomPad: Dp, onOpen: (String) -> Unit) {
    val c = Yk.colors
    val state by Plugins.state.collectAsState()
    if (plugins.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Note("No plugins yet", "Tap Add to install one from a link, a file or a catalog. ykwim reads the same plugin.json as meofishes.")
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "updates") { UpdatesCard() }
        item(key = "hint") {
            Txt("Higher in the list wins when several plugins can do the same thing.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(horizontal = 4.dp))
        }
        items(plugins, key = { it.id }) { p ->
            val idx = plugins.indexOf(p)
            val on = state.enabled[p.id] == true
            PluginCard(p, on, first = idx == 0, last = idx == plugins.lastIndex, onOpen = { onOpen(p.id) })
        }
        item(key = "priority") { PriorityCard(plugins, state) }
    }
}

/** New versions in the user's repositories: check, update all, auto-update switch. */
@Composable
private fun UpdatesCard() {
    val c = Yk.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val list by com.ykwim.plugins.Updates.available.collectAsState()
    val busy by com.ykwim.plugins.Updates.busy.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var checked by rememberSaveable { mutableStateOf(false) }
    val auto by com.ykwim.data.Prefs.autoUpdatePlugins.state.collectAsState()
    SettingCard(if (list.isEmpty()) "Updates" else "Updates · ${list.size}") {
        list.forEach { u ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                Txt(u.entry.name, size = 14.sp, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                Txt("${u.installed} → ${u.entry.version}", size = 12.sp, weight = FontWeight.Bold, color = c.accent)
            }
        }
        if (list.isEmpty()) Txt(
            when { checking -> "Looking for new versions…"; checked -> "Everything is up to date."; else -> "ykwim looks for new plugin versions twice a day." },
            size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(if (checking) "Checking…" else "Check now", YkIcons.store, modifier = Modifier.weight(1f), enabled = !checking && !busy) {
                checking = true
                scope.launch {
                    val r = runCatching { com.ykwim.plugins.Updates.check() }
                    checking = false; checked = true
                    r.onFailure { android.widget.Toast.makeText(ctx, "Couldn't reach a repository: ${it.message}", android.widget.Toast.LENGTH_SHORT).show() }
                }
            }
            if (list.isNotEmpty()) Button(if (busy) "Updating…" else "Update all", YkIcons.check, primary = true, modifier = Modifier.weight(1f), enabled = !busy) {
                scope.launch {
                    val failed = com.ykwim.plugins.Updates.install()
                    android.widget.Toast.makeText(ctx, if (failed.isEmpty()) "Plugins updated" else failed.joinToString("\n"), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        com.ykwim.ui.components.SwitchRow("Update by themselves", "New versions install while nothing is playing", auto) { com.ykwim.data.Prefs.autoUpdatePlugins.set(it) }
    }
}

/** meofishes' "Plugin priority": order per capability, and the icon pack. */
@Composable
private fun PriorityCard(plugins: List<Plugin>, state: com.ykwim.plugins.HostState) {
    val c = Yk.colors
    val caps = Cap.entries.mapNotNull { cap -> Plugins.providers(cap).takeIf { it.size > 1 }?.let { cap to it } }
    val packs = plugins.filter { it.manifest.icons.isNotEmpty() && state.enabled[it.id] == true }
    if (caps.isEmpty() && packs.isEmpty()) return
    SettingCard("Priority") {
        if (caps.isNotEmpty()) Txt("Who answers first when several plugins can do the same thing.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(bottom = 6.dp))
        caps.forEach { (cap, list) ->
            Txt(cap.label, size = 13.sp, weight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
            list.forEachIndexed { i, p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt("${i + 1}. ${p.name}", size = 14.sp, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                    SmallIcon(YkIcons.up, enabled = i > 0) { Plugins.setCapOrder(cap, list.map { it.id }.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                    SmallIcon(YkIcons.down, enabled = i < list.lastIndex) { Plugins.setCapOrder(cap, list.map { it.id }.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                }
            }
        }
        if (packs.isNotEmpty()) {
            Txt("Icon pack", size = 13.sp, weight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf<Plugin?>(null) + packs).forEach { p ->
                    val sel = (p?.id ?: "") == state.iconPack
                    Box(
                        Modifier.clip(CircleShape).background(if (sel) c.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f)).press { Plugins.setIconPack(p?.id) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Txt(p?.name ?: "Built-in", size = 13.sp, weight = FontWeight.Bold, color = if (sel) c.onAccent else c.textSoft) }
                }
            }
        }
    }
}

@Composable
private fun PluginCard(p: Plugin, on: Boolean, first: Boolean, last: Boolean, onOpen: () -> Unit) {
    val c = Yk.colors
    val m = p.manifest
    val unsupported = m.unsupported
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).press(scaleTo = 0.98f, onClick = onOpen).padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(p.name, size = 16.sp, weight = FontWeight.ExtraBold)
                Txt(listOf(m.version.takeIf { it.isNotBlank() }?.let { "v$it" }, m.author.takeIf { it.isNotBlank() }).filterNotNull().joinToString(" · "), size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
            }
            if (unsupported == null) Toggle(on) { Plugins.setEnabled(p.id, it) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (unsupported != null) Badge("Desktop only", warn = true)
                m.kinds.forEach { Badge(it) }
                if (m.isScript) Badge("js", soft = true)
            }
            SmallIcon(YkIcons.up, enabled = !first) { Plugins.move(p.id, -1) }
            SmallIcon(YkIcons.down, enabled = !last) { Plugins.move(p.id, +1) }
        }
        val err = p.lastError
        if (on && err != null) Txt(err, size = 12.sp, weight = FontWeight.SemiBold, color = c.accent, maxLines = 2, modifier = Modifier.padding(top = 4.dp, end = 6.dp))
    }
}

@Composable
private fun Badge(text: String, warn: Boolean = false, soft: Boolean = false, strike: Boolean = false) {
    val c = Yk.colors
    val bg = when { warn -> c.accent.copy(alpha = 0.22f); soft -> c.bg; else -> androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f) }
    val fg = when { warn -> c.accent; strike -> c.muted; else -> c.textSoft }
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 4.dp)) {
        Txt(if (strike) "✕ $text" else text, size = 11.sp, weight = FontWeight.Bold, color = fg, letterSpacing = 0.6.sp)
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Yk.colors
    Box(Modifier.size(38.dp).clip(CircleShape).press(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, if (enabled) c.textSoft else c.muted.copy(alpha = 0.35f), size = 20.dp)
    }
}

@Composable
private fun Note(title: String, body: String) {
    val c = Yk.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(18.dp)) {
        Txt(title, size = 16.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
        Spacer(Modifier.height(4.dp))
        Txt(body, size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 6)
    }
}

@Composable
internal fun Button(text: String, icon: ImageVector? = null, primary: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Yk.colors
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (primary) c.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))
            .press(enabled = enabled, scaleTo = 0.95f, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, if (primary) c.onAccent else c.textSoft, size = 18.dp); Spacer(Modifier.width(6.dp)) }
        Txt(text, size = 14.sp, weight = FontWeight.Bold, color = (if (primary) c.onAccent else c.textSoft).copy(alpha = if (enabled) 1f else 0.5f))
    }
}

@Composable
internal fun Field(
    value: String, onChange: (String) -> Unit, placeholder: String = "", password: Boolean = false,
    number: Boolean = false, multiline: Boolean = false, mono: Boolean = false,
) {
    val c = Yk.colors
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (value.isEmpty() && placeholder.isNotEmpty()) Txt(placeholder, size = 15.sp, weight = FontWeight.SemiBold, color = c.muted)
        BasicTextField(
            value, onChange, singleLine = !multiline, minLines = if (multiline) 3 else 1,
            textStyle = TextStyle(color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = if (mono) FontFamily.Monospace else Nunito),
            cursorBrush = SolidColor(c.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = when { password -> KeyboardType.Password; number -> KeyboardType.Decimal; multiline -> KeyboardType.Text; else -> KeyboardType.Uri.takeIf { placeholder.startsWith("https") } ?: KeyboardType.Text },
                autoCorrectEnabled = false,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---------------------------------------------------------------- detail

@Composable
private fun DetailPage(p: Plugin, bottomPad: Dp, onLog: () -> Unit, onGone: () -> Unit) {
    val c = Yk.colors
    val m = p.manifest
    val state by Plugins.state.collectAsState()
    val on = state.enabled[p.id] == true
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(c.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(YkIcons.plugin, c.accent, size = 26.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Txt(p.name, size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
                    Txt(listOf("v" + m.version, m.author, m.id).filter { it.isNotBlank() && it != "v" }.joinToString(" · "), size = 12.sp, weight = FontWeight.SemiBold, color = c.muted)
                }
                if (m.unsupported == null) Toggle(on) { Plugins.setEnabled(p.id, it) }
            }
            if (m.description.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Txt(m.description, size = 13.sp, weight = FontWeight.SemiBold, color = c.textSoft, maxLines = 8)
            }
            if (m.homepage.isNotBlank()) Txt(m.homepage, size = 12.sp, weight = FontWeight.Bold, color = c.accent, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                m.unsupported?.let { Badge(it, warn = true) }
                m.kinds.forEach { Badge(it) }
                Badge(m.runtime.ifBlank { "assets" }, soft = true)
            }
        }

        if (m.unsupported == null) {
            SettingCard("Can do") {
                if (p.allowed.isEmpty() && p.blocked.isEmpty()) Txt("Nothing ykwim can use.", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.allowed.forEach { Badge(it.label) }
                    p.blocked.forEach { Badge("${it.label} (needs ${it.type})", strike = true) }
                }
                if (Cap.LYRICS in p.allowed) Txt("Pick it in Settings → Lyrics to use it as a lyrics source.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(bottom = 4.dp))
                if (m.source?.resolver == "match" || m.source?.resolver == "ytdlp") Txt("Its tracks play through YouTube (matched by artist and title).", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(bottom = 4.dp))
            }
        }

        if (m.settings.isNotEmpty() && m.unsupported == null) {
            val values = state.settings[p.id].orEmpty()
            SettingCard("Settings") {
                m.settings.forEach { s -> SettingField(p.id, s, values[s.key] ?: s.defaultText) }
            }
        }

        val login = m.login
        if (login != null && login.isScript && m.unsupported == null) {
            var open by remember { mutableStateOf(false) }
            // The plugin may say how its sign-in stands: export loginStatus() → { message }.
            var status by remember { mutableStateOf("") }
            LaunchedEffect(p.id, open, on) {
                if (!open && on) status = runCatching { Plugins.call(p.id, "loginStatus", kotlinx.serialization.json.JsonObject(emptyMap())) }
                    .getOrNull()?.let { (it["message"] ?: it).text() }.orEmpty()
            }
            SettingCard(login.label.takeIf { it != "Sign in" } ?: "Sign in") {
                if (login.hint.isNotBlank()) Txt(login.hint, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 4, modifier = Modifier.padding(vertical = 4.dp))
                if (status.isNotBlank()) Txt(status, size = 13.sp, weight = FontWeight.Bold, color = c.textSoft, maxLines = 3, modifier = Modifier.padding(vertical = 4.dp))
                Button(login.label, YkIcons.plugin, primary = true, enabled = on, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) { open = true }
                if (!on) Txt("Turn the plugin on first.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (open) androidx.compose.ui.window.Dialog(
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
            ) { LoginScreen(p.id) { open = false } }
        }

        val err = p.lastError
        if (err != null) Note("Last error", err)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button("Log", YkIcons.log, modifier = Modifier.weight(1f), onClick = onLog)
            var confirm by remember { mutableStateOf(false) }
            LaunchedEffect(confirm) { if (confirm) { delay(3000); confirm = false } }
            Button(if (confirm) "Tap to confirm" else "Uninstall", YkIcons.trash, primary = confirm, modifier = Modifier.weight(1f)) {
                if (confirm) { Plugins.uninstall(p.id); onGone() } else confirm = true
            }
        }
    }
}

/** One auto-generated settings control. Text is saved after a short pause in typing. */
@Composable
private fun SettingField(id: String, s: SettingDef, saved: String) {
    val c = Yk.colors
    val label = s.label.ifBlank { s.key }
    val sub = s.description.ifBlank { null }
    when (s.kind) {
        "bool" -> SwitchRow(label, sub, saved.equals("true", true) || saved == "1") { Plugins.setSetting(id, s.key, it.toString()) }
        "choice" -> {
            Column(Modifier.padding(vertical = 8.dp)) {
                Txt(label, size = 15.sp, weight = FontWeight.ExtraBold)
                if (sub != null) Txt(sub, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.choiceList.forEach { (value, text) ->
                        val sel = value == saved
                        Box(
                            Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) c.accent else androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f))
                                .press { Plugins.setSetting(id, s.key, value) }.padding(horizontal = 14.dp, vertical = 9.dp)
                        ) { Txt(text, size = 13.sp, weight = FontWeight.Bold, color = if (sel) c.onAccent else c.textSoft) }
                    }
                }
            }
        }
        else -> {
            val list = s.kind == "list"
            var text by remember(id, s.key) { mutableStateOf(if (list) saved.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") else saved) }
            LaunchedEffect(text) {
                val v = if (list) text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",") else text
                if (v != saved) { delay(700); Plugins.setSetting(id, s.key, v) }
            }
            Column(Modifier.padding(vertical = 8.dp)) {
                Txt(label, size = 15.sp, weight = FontWeight.ExtraBold)
                if (sub != null) Txt(sub, size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3)
                if (list) Txt("One per line", size = 11.sp, weight = FontWeight.SemiBold, color = c.muted)
                Spacer(Modifier.height(6.dp))
                Field(
                    text, { text = it }, placeholder = s.placeholder.ifBlank { s.defaultText },
                    password = s.kind == "password", number = s.kind == "number", multiline = list || s.type == "textarea",
                )
            }
        }
    }
}

// ---------------------------------------------------------------- log

@Composable
private fun LogPage(p: Plugin, bottomPad: Dp) {
    val c = Yk.colors
    val version by Plugins.logs.collectAsState()
    val lines = remember(version) { p.log.all().asReversed() }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("${p.name} · newest first", size = 13.sp, weight = FontWeight.Bold, color = c.muted, modifier = Modifier.weight(1f))
            Button("Clear") { p.log.clear() }
        }
        if (lines.isEmpty()) Box(Modifier.padding(16.dp)) { Note("Nothing yet", "Calls, timings and errors of this plugin show up here.") }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPad + 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(lines.size) { i ->
                val l = lines[i]
                val col = when (l.level) { 'E' -> c.accent; 'W' -> c.accent2; 'D' -> c.muted; else -> c.textSoft }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(androidx.compose.ui.graphics.Color.Black).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Txt(fmt.format(Date(l.time)), size = 11.sp, weight = FontWeight.Bold, color = c.muted, family = FontFamily.Monospace)
                    Spacer(Modifier.width(8.dp))
                    Txt(l.msg, size = 12.sp, weight = FontWeight.SemiBold, color = col, maxLines = 12, family = FontFamily.Monospace)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- install

private sealed interface Catalog {
    data object Loading : Catalog
    data class Ready(val name: String, val entries: List<CatalogEntry>) : Catalog
    data class Failed(val msg: String) : Catalog
}

@Composable
private fun InstallPage(bottomPad: Dp, onInstalled: (String) -> Unit) {
    val c = Yk.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Plugins.state.collectAsState()
    val plugins by Plugins.plugins.collectAsState()
    var url by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // ok? to message

    fun run(how: () -> Manifest) {
        if (busy) return
        busy = true; status = null
        scope.launch {
            Plugins.install(how)
                .onSuccess { m -> status = true to "Installed ${m.name}" + (m.unsupported?.let { " — $it" } ?: ""); onInstalled(m.id) }
                .onFailure { status = false to (it.message ?: it.javaClass.simpleName) }
            busy = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run { Installer.fromUri(ctx, uri) }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomPad + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingCard("From a link") {
            Txt("A .yk plugin (name.yk.src…), a .zip, a plugin.json or a .js.", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 2, modifier = Modifier.padding(bottom = 8.dp))
            Field(url, { url = it }, placeholder = "https://…/plugin.zip")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(if (busy) "Installing…" else "Install", YkIcons.link, primary = true, enabled = url.isNotBlank() && !busy, modifier = Modifier.weight(1f)) {
                    val u = url; run { Installer.fromUrl(u) }
                }
                Button("From file", YkIcons.file, enabled = !busy, modifier = Modifier.weight(1f)) {
                    picker.launch(arrayOf("*/*")) // .yk.TYPE files have no MIME type of their own
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        status?.let { (ok, msg) ->
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (ok) androidx.compose.ui.graphics.Color.Black else c.accent.copy(alpha = 0.18f)).padding(14.dp)) {
                Txt(msg, size = 13.sp, weight = FontWeight.Bold, color = if (ok) c.text else c.accent, maxLines = 4)
            }
        }

        // Catalogs: each loads once per visit.
        val loaded = remember { mutableStateMapOf<String, Catalog>() }
        state.catalogs.forEach { cat ->
            LaunchedEffect(cat) {
                if (loaded[cat] == null) {
                    loaded[cat] = Catalog.Loading
                    loaded[cat] = Plugins.catalog(cat).fold({ Catalog.Ready(it.first, it.second) }, { Catalog.Failed(it.message ?: "could not load") })
                }
            }
            val cs = loaded[cat] ?: Catalog.Loading
            SettingCard(if (cs is Catalog.Ready) "Catalog · ${cs.name}" else "Catalog") {
                Txt(cat, size = 11.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 1)
                when (cs) {
                    Catalog.Loading -> Txt("Loading…", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(vertical = 10.dp))
                    is Catalog.Failed -> Txt(cs.msg, size = 13.sp, weight = FontWeight.SemiBold, color = c.accent, maxLines = 3, modifier = Modifier.padding(vertical = 10.dp))
                    is Catalog.Ready -> {
                        if (cs.entries.isEmpty()) Txt("No plugins in this catalog.", size = 13.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(vertical = 10.dp))
                        cs.entries.forEach { e ->
                            val have = plugins.firstOrNull { it.id == e.id }
                            val desktop = e.runtime == "process" || (e.types.isNotEmpty() && e.types.all { it == "ani" || it == "xtm" })
                            SettingRow(e.name, listOfNotNull(
                                e.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                                e.types.joinToString(" ").takeIf { it.isNotBlank() },
                                "desktop only".takeIf { desktop },
                            ).joinToString(" · ") + (if (e.description.isNotBlank()) "\n" + e.description else "")) {
                                val label = when {
                                    have == null -> "Get"
                                    have.manifest.version != e.version && e.version.isNotBlank() -> "Update"
                                    else -> "Open"
                                }
                                Box(
                                    Modifier.clip(CircleShape).background(if (label == "Open") androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.4f) else c.accent)
                                        .press(enabled = !busy) { if (label == "Open") onInstalled(e.id) else run { Installer.fromCatalog(e) } }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) { Txt(label, size = 13.sp, weight = FontWeight.Bold, color = if (label == "Open") c.textSoft else c.onAccent) }
                            }
                        }
                    }
                }
                Row(Modifier.padding(top = 4.dp)) {
                    Button("Remove catalog", YkIcons.trash) { Plugins.setCatalogs(state.catalogs - cat); loaded.remove(cat) }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        SettingCard("Add a repository") {
            var cat by rememberSaveable { mutableStateOf("") }
            Txt("A GitHub repo link or an index.json (meofishes catalog format). ykwim's default: github.com/hsoowyk/ykwim/tree/plugins/default", size = 12.sp, weight = FontWeight.SemiBold, color = c.muted, maxLines = 3, modifier = Modifier.padding(bottom = 8.dp))
            Field(cat, { cat = it }, placeholder = "github.com/you/your-plugins")
            Spacer(Modifier.height(10.dp))
            Button("Add repository", YkIcons.store, enabled = cat.length > 4, modifier = Modifier.fillMaxWidth()) {
                Plugins.setCatalogs(state.catalogs + Installer.repoUrl(cat)); cat = ""
            }
            if (Installer.DEFAULT_REPO !in state.catalogs) Button("Add ykwim's default repository", YkIcons.store, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Plugins.setCatalogs(state.catalogs + Installer.DEFAULT_REPO)
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.heightIn(min = 8.dp))
    }
}

