package com.ykwim.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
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
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk

/**
 * Sign in for the main source plugin, as its manifest's `login` block says: open its page in a
 * WebView and, once the page reaches `done` with the `cookie` set, keep the cookies (encrypted).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onDone: () -> Unit) {
    val c = Yk.colors
    val plugin = remember { Account.loginPlugin() }
    val login = plugin?.manifest?.login
    Column(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).press(onClick = onDone), contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.text, contentDescription = "Cancel") }
            Txt(login?.label?.takeIf { it != "Sign in" } ?: "Sign in · ${plugin?.name ?: ""}", size = 18.sp, weight = FontWeight.Black, maxLines = 1)
        }
        if (plugin == null || login == null) {
            Txt("No installed plugin offers sign-in.", size = 14.sp, weight = FontWeight.SemiBold, color = c.muted, modifier = Modifier.padding(24.dp))
            return@Column
        }
        val cookieUrl = login.cookieUrl.ifEmpty { login.done }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    if (login.userAgent.isNotEmpty()) settings.userAgentString = login.userAgent
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        var finished = false
                        override fun onPageFinished(view: WebView, url: String) {
                            if (finished || (login.done.isNotEmpty() && !url.startsWith(login.done))) return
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
