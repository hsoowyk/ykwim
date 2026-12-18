package com.ykwim.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow

/** Network state helpers for data-use rules. */
object Conn {
    fun metered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }
    fun wifi(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}

/**
 * Headphones and Bluetooth: "Resume when headphones connect" and per-device autoplay rules
 * (Settings → Player → Devices). Also tells the UI which output is in use ("Output").
 */
object DeviceWatch {
    data class Out(val key: String, val name: String, val type: Int)
    val outputs = MutableStateFlow<List<Out>>(emptyList())
    private var started = false

    private fun isHeadset(t: Int) = t in setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
    )

    fun key(d: AudioDeviceInfo) = "${d.type}:${d.productName}"

    fun label(t: Int) = when (t) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Phone speaker"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        else -> "Output"
    }

    fun start(context: Context, player: ExoPlayer) {
        if (started) return
        started = true
        val am = context.getSystemService(AudioManager::class.java) ?: return
        fun refresh() {
            outputs.value = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { it.isSink && (isHeadset(it.type) || it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_HDMI) }
                .map { Out(key(it), it.productName?.toString()?.takeIf { n -> n.isNotBlank() && it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } ?: label(it.type), it.type) }
                .distinctBy { it.key }
        }
        var ready = false
        am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                refresh()
                if (!ready) { ready = true; return } // the first call lists what's already there
                val hs = added.firstOrNull { it.isSink && isHeadset(it.type) } ?: return
                val rule = PlaybackStore.value.devices.firstOrNull { it.key == key(hs) }
                val go = rule?.autoplay ?: PlaybackPrefs.resumeOnConnect.value
                if (go && !player.isPlaying && player.mediaItemCount > 0) {
                    com.ykwim.util.Log.i("play", "${hs.productName} connected: resuming")
                    player.prepare(); player.play()
                }
                // Remember devices we've seen so they can get their own rule.
                if (rule == null) PlaybackStore.edit { d -> d.copy(devices = (d.devices + DeviceRule(key(hs), hs.productName?.toString().orEmpty().ifBlank { label(hs.type) }, autoplay = PlaybackPrefs.resumeOnConnect.value)).takeLast(20)) }
            }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refresh()
        }, Handler(Looper.getMainLooper()))
    }
}
