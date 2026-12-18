package com.ykwim.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.media3.common.Player
import com.ykwim.R
import com.ykwim.ui.MainActivity

/** Home-screen widget: cover, title, artist, previous / play-pause / next. */
class NowWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = push(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (!action.startsWith("com.ykwim.widget.")) return
        val p = player
        if (p == null) { // Nothing playing: open the app.
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        when (action) {
            TOGGLE -> if (p.isPlaying) p.pause() else { if (p.playbackState == Player.STATE_IDLE) p.prepare(); p.play() }
            NEXT -> if (p.hasNextMediaItem()) p.seekToNextMediaItem()
            PREV -> if (p.currentPosition > 4000 || !p.hasPreviousMediaItem()) p.seekTo(0) else p.seekToPreviousMediaItem()
        }
    }

    companion object {
        private const val TOGGLE = "com.ykwim.widget.TOGGLE"
        private const val NEXT = "com.ykwim.widget.NEXT"
        private const val PREV = "com.ykwim.widget.PREV"

        /** The service's player while it runs (set by PlaybackService). */
        @Volatile var player: Player? = null
        @Volatile private var title = "ykwim"
        @Volatile private var artist = "Tap to open"
        /** Last known play state, readable from any thread. */
        @Volatile var playing = false
            private set
        @Volatile private var cover: Bitmap? = null

        fun update(context: Context, title: String?, artist: String?, playing: Boolean, cover: Bitmap? = this.cover) {
            this.title = title ?: "ykwim"; this.artist = artist ?: ""; this.playing = playing; this.cover = cover
            push(context)
        }

        private fun push(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = runCatching { m.getAppWidgetIds(ComponentName(context, NowWidget::class.java)) }.getOrNull() ?: return
            if (ids.isEmpty()) return
            val v = RemoteViews(context.packageName, R.layout.widget_now)
            v.setTextViewText(R.id.w_title, title)
            v.setTextViewText(R.id.w_artist, artist)
            v.setImageViewResource(R.id.w_toggle, if (playing) R.drawable.w_pause else R.drawable.w_play)
            cover?.let { v.setImageViewBitmap(R.id.w_cover, it) } ?: v.setImageViewResource(R.id.w_cover, R.drawable.w_note)
            fun pi(action: String, code: Int) = PendingIntent.getBroadcast(context, code, Intent(context, NowWidget::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_toggle, pi(TOGGLE, 1))
            v.setOnClickPendingIntent(R.id.w_next, pi(NEXT, 2))
            v.setOnClickPendingIntent(R.id.w_prev, pi(PREV, 3))
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            m.updateAppWidget(ids, v)
        }
    }
}
