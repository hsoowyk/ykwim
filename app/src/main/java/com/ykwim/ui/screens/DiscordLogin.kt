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

/** Discord login in a WebView; once inside the app we read the session token from storage. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DiscordLoginScreen(onDone: () -> Unit) {
    val c = Yk.colors
    Column(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).press(onClick = onDone), contentAlignment = Alignment.Center) { Icon(YkIcons.close, c.text, contentDescription = "Cancel") }
            Txt("Connect Discord", size = 18.sp, weight = FontWeight.Black)
        }
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        if (!url.contains("/channels/") && !url.contains("/app")) return
                        view.evaluateJavascript(
                            "(function(){var i=document.createElement('iframe');document.body.appendChild(i);return i.contentWindow.localStorage.token;})()"
                        ) { raw ->
                            val t = raw?.trim('"')?.removeSurrounding("\\\"")?.trim('"')
                            if (!t.isNullOrBlank() && t != "null") { Discord.signIn(t); onDone() }
                        }
                    }
                }
                loadUrl("https://discord.com/login")
            }
        })
    }
}
