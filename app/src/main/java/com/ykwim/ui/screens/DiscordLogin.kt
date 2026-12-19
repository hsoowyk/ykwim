package com.ykwim.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ykwim.playback.Discord
import com.ykwim.ui.components.Icon
import com.ykwim.ui.components.Txt
import com.ykwim.ui.components.YkIcons
import com.ykwim.ui.components.press
import com.ykwim.ui.theme.Yk

/**
 * Discord login in a WebView. Discord's web app switches pages without reloading, so instead of
 * waiting for a page load we look for the session token every moment: it appears as soon as the
 * login goes through, long before the heavy app finishes loading.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DiscordLoginScreen(onDone: () -> Unit) {
    val c = Yk.colors
    var progress by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).press(onClick = onDone), contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.text, contentDescription = "Cancel") }
            Txt(if (progress in 1..99) "Connect Discord · loading…" else "Connect Discord", size = 18.sp, weight = FontWeight.Normal, family = com.ykwim.ui.theme.Cal)
        }
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if (progress in 1..99) Box(Modifier.fillMaxWidth(progress / 100f).height(3.dp).background(c.accent))
        }
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36"
                webChromeClient = object : android.webkit.WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                }
                webViewClient = WebViewClient()
                val js = "(function(){try{var t=null;try{t=window.localStorage.getItem('token')}catch(e){}" +
                    "if(!t){var i=document.createElement('iframe');i.style.display='none';document.body.appendChild(i);t=i.contentWindow.localStorage.getItem('token');i.remove();}" +
                    "return t;}catch(e){return null}})()"
                val poll = object : Runnable {
                    override fun run() {
                        if (done || !isAttachedToWindow && progress > 0) return
                        evaluateJavascript(js) { raw ->
                            val t = raw?.trim()?.removeSurrounding("\"")?.removeSurrounding("\\\"")?.trim('"')
                            if (!done && !t.isNullOrBlank() && t != "null") { done = true; Discord.signIn(t); onDone() }
                        }
                        postDelayed(this, 700)
                    }
                }
                postDelayed(poll, 1000)
                loadUrl("https://discord.com/login")
            }
        })
    }
}
