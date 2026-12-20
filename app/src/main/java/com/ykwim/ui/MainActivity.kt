package com.ykwim.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ykwim.playback.PlayerConnection
import kotlinx.coroutines.launch
import com.ykwim.ui.theme.YkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        PlayerConnection.connect(applicationContext)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        handle(intent)
        setContent { YkTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** VIEW links and shared text both end up as a URL for AppRoot to open. */
    private fun handle(i: Intent?) {
        // A plugin file (NAME.ykp, an older NAME.yk.TYPE, a .zip) opened from a file manager or browser download: install it.
        val data = i?.data
        if (i?.action == Intent.ACTION_VIEW && data != null && (data.scheme == "content" || data.scheme == "file")) {
            val ctx = applicationContext
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                com.ykwim.plugins.Plugins.install { com.ykwim.plugins.Installer.fromUri(ctx, data) }
                    .onSuccess { android.widget.Toast.makeText(ctx, "Installed ${it.name}" + (it.unsupported?.let { u -> " — $u" } ?: ""), android.widget.Toast.LENGTH_LONG).show() }
                    .onFailure { android.widget.Toast.makeText(ctx, "Plugin not installed: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
            }
            return
        }
        val url = when (i?.action) {
            Intent.ACTION_VIEW -> i.dataString
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { Regex("https?://\\S+").find(it)?.value }
            else -> null
        } ?: return
        com.ykwim.util.Log.i("link", "Opening $url")
        Links.pending.value = url
    }

    override fun onDestroy() {
        if (isFinishing) PlayerConnection.release()
        super.onDestroy()
    }
}
