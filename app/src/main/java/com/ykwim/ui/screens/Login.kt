package com.ykwim.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ykwim.data.Account
import com.ykwim.plugins.Plugin
import com.ykwim.plugins.Plugins
import com.ykwim.plugins.get
import com.ykwim.plugins.text
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File

/** Outlives the sign-in screen, so the plugin's `login` call finishes after it closes. */
private val loginScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Sign in as a plugin's manifest `login` block says, in a WebView.
 *
 * - Cookie logins (no `script`): the main account plugin; once the page reaches `done` with the
 *   `cookie` set, keep the cookies (encrypted).
 * - Script logins (`script`, plugin API 2): any plugin, from its page in Settings → Plugins. The
 *   script runs in the page and calls `ykwim.done(value)`; the value goes to the plugin.
 *
 * [pluginId] null = the main account plugin.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun LoginScreen(pluginId: String? = null, onDone: () -> Unit) {
    val c = Yk.colors
    val plugin = remember(pluginId) { if (pluginId == null) Account.loginPlugin() else Plugins.find0(pluginId) }
    val login = plugin?.manifest?.login
    Column(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).press(onClick = onDone), contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.text, contentDescription = "Cancel") }
            Txt(login?.label?.takeIf { it != "Sign in" } ?: "Sign in · ${plugin?.name ?: ""}", size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal, maxLines = 1)
        }
        if (plugin == null || login == null) {
            Txt("No installed plugin offers sign-in.", size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(24.dp))
            return@Column
        }
        val script = remember(plugin.id) { if (login.isScript) loginScript(plugin) else "" }
        val cookieUrl = login.cookieUrl.ifEmpty { login.done }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    if (login.userAgent.isNotEmpty()) settings.userAgentString = login.userAgent
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    var finished = false
                    if (login.isScript) {
                        val home = hostOf(login.url)
                        val main = Handler(Looper.getMainLooper())
                        addJavascriptInterface(object {
                            /** From the page's script: the value to hand to the plugin. Only on the login page's own host. */
                            @JavascriptInterface
                            fun done(value: String?) {
                                main.post {
                                    if (finished || value.isNullOrBlank() || hostOf(url ?: "") != home) return@post
                                    finished = true
                                    finishScriptLogin(ctx.applicationContext, plugin, value)
                                    onDone()
                                }
                            }

                            @JavascriptInterface
                            fun log(msg: String?) { plugin.log.add('D', "login: ${msg.orEmpty().take(300)}") }
                        }, "ykwim")
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                            if (script.isNotEmpty()) view.evaluateJavascript(script, null)
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            if (finished) return
                            if (login.isScript) {
                                // Again once the page is there: scripts written for it guard against running twice.
                                view.evaluateJavascript(script, null)
                                return
                            }
                            if (login.done.isNotEmpty() && !url.startsWith(login.done)) return
                            val cookie = CookieManager.getInstance().getCookie(cookieUrl) ?: return
                            if (login.cookie.isEmpty() || login.cookie in cookie) {
                                finished = true
                                Account.signIn(plugin.id, cookie)
                                onDone()
                            }
                        }
                    }
                    loadUrl(login.url)
                }
            },
        )
    }
}

private fun hostOf(url: String): String = runCatching { java.net.URI(url).host?.lowercase().orEmpty() }.getOrDefault("")

/** The login block's `script`: a .js file inside the plugin folder, or inline code. */
private fun loginScript(p: Plugin): String {
    val s = p.manifest.login?.script.orEmpty()
    if (s.endsWith(".js")) {
        val f = File(p.dir, s).canonicalFile
        if (f.path.startsWith(p.dir.canonicalPath + File.separator) && f.isFile) return f.readText()
        p.log.add('E', "login script $s not found")
        return ""
    }
    return s
}

/** Keep the value (when the login block names a setting) and hand it to the plugin's `login` export. */
private fun finishScriptLogin(ctx: android.content.Context, p: Plugin, value: String) {
    val login = p.manifest.login ?: return
    if (login.setting.isNotEmpty()) Plugins.setSetting(p.id, login.setting, value)
    loginScope.launch {
        val r = runCatching { Plugins.call(p.id, "login", buildJsonObject { put("value", JsonPrimitive(value)) }) }
        val msg = r.fold(
            onSuccess = { e -> e?.let { it["message"].text() }.orEmpty().ifEmpty { if (e != null) "${p.name}: done" else "" } },
            onFailure = { "${p.name}: ${it.message ?: "sign-in failed"}" },
        )
        if (msg.isNotEmpty()) withContext(Dispatchers.Main) { Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show() }
    }
}
