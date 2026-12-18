package com.ykwim.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.ykwim.data.Brain
import com.ykwim.data.Song
import java.util.Calendar
import kotlin.math.sqrt

/**
 * Rules that shape what plays: content filters for radio/autoplay, shake to extend the sleep
 * timer, and bedtime. Installed once from the app; the service asks [allowedInRadio].
 */
object PlaybackRules {
    private val cover = Regex("""\b(cover|tribute|karaoke|instrumental version|in the style of)\b""", RegexOption.IGNORE_CASE)
    private val remix = Regex("""\b(remix|rmx|edit|bootleg|mashup|sped up|slowed|nightcore|8d audio)\b""", RegexOption.IGNORE_CASE)
    private val live = Regex("""\b(live|ao vivo|en vivo|unplugged|acoustic session|concert)\b""", RegexOption.IGNORE_CASE)

    /** Content filters. Never applied to an album or playlist the user chose, only to picks made for them. */
    fun passesFilters(s: Song): Boolean {
        val t = s.title
        if (PlaybackPrefs.noCovers.value && cover.containsMatchIn(t)) return false
        if (PlaybackPrefs.noRemixes.value && remix.containsMatchIn(t)) return false
        if (PlaybackPrefs.noLive.value && live.containsMatchIn(t)) return false
        when (PlaybackPrefs.explicitMode.value) {
            1 -> if (s.explicit == true) return false
            2 -> if (s.explicit == false) return false
        }
        return true
    }

    private var app: Context? = null

    /** The stream quality to ask plugins for right now: "high", "normal" or "low". */
    fun quality(): String {
        if (PlaybackPrefs.dataSaver.value) return "low"
        val c = app ?: return PlaybackPrefs.wifiQuality.value
        return if (Conn.metered(c)) PlaybackPrefs.mobileQuality.value else PlaybackPrefs.wifiQuality.value
    }

    fun install(context: Context) {
        app = context.applicationContext
        PlaybackStore.init(context)
        SongRules.install()
        Brain.extraRule = { s -> !SongRules.isSnoozed(s.id) && passesFilters(s) }
    }

    // ── Shake to add 5 min ──
    private var shake: SensorEventListener? = null

    fun watchShake(context: Context, on: Boolean) {
        val sm = context.getSystemService(SensorManager::class.java) ?: return
        shake?.let { sm.unregisterListener(it) }; shake = null
        if (!on) return
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        var last = 0L
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (g > 2.6f && now - last > 2000 && SleepTimer.endsAt.value > 0) {
                    last = now; SleepTimer.extend(5)
                    com.ykwim.util.Log.i("sleep", "Shake: +5 min")
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI)
        shake = l
    }

    // ── Bedtime ──
    private var bedtimeDay = -1

    /** Called every minute while playing: at bedtime, the sleep timer starts by itself (once a day). */
    fun checkBedtime(): Boolean {
        val at = PlaybackPrefs.bedtimeAt.value
        if (at < 0 || SleepTimer.active) return false
        val c = Calendar.getInstance()
        val mins = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val day = c.get(Calendar.DAY_OF_YEAR)
        // Inside a two-hour window after bedtime (handles midnight wrap).
        val since = (mins - at + 1440) % 1440
        if (since > 120 || day == bedtimeDay) return false
        bedtimeDay = day
        SleepTimer.start(PlaybackPrefs.bedtimeTimer.value)
        com.ykwim.util.Log.i("sleep", "Bedtime: sleep timer ${PlaybackPrefs.bedtimeTimer.value} min")
        return true
    }
}
