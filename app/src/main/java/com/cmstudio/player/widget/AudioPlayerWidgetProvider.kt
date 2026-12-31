package com.cmstudio.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.cmstudio.player.R
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.ModernHomeActivity
import com.cmstudio.player.ui.music.AudioPlayerManager

/**
 * Lightweight Material-inspired Home Screen widget for MPVX Music Studio.
 * Updates on demand when playback state/track changes (zero polling battery drain).
 */
class AudioPlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        AppSettings.init(context.applicationContext)
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appCtx = context.applicationContext
        AppSettings.init(appCtx)
        AudioPlayerManager.init(appCtx)
        when (intent.action) {
            ACTION_PLAY_PAUSE -> AudioPlayerManager.togglePlayPause()
            ACTION_NEXT -> AudioPlayerManager.playNext()
            ACTION_PREV -> AudioPlayerManager.playPrevious()
            else -> return
        }
        requestUpdate(appCtx)
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.cmstudio.player.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.cmstudio.player.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.cmstudio.player.widget.ACTION_PREV"

        fun requestUpdate(context: Context) {
            val appCtx = context.applicationContext
            if (!AppSettings.enableAudioWidgetUpdates.value) return
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, AudioPlayerWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val views = buildViews(appCtx)
            ids.forEach { id -> manager.updateAppWidget(id, views) }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_audio_player)
            val track = AudioPlayerManager.currentTrack.value
            val isPlaying = AudioPlayerManager.isPlaying.value

            val title = track?.title?.takeIf { it.isNotBlank() } ?: "MPVX Music"
            val subtitle = when {
                track == null -> "Tap to open Music Studio"
                track.artist.isNotBlank() -> track.artist
                track.album.isNotBlank() -> track.album
                else -> "Playing in MPVX"
            }

            views.setTextViewText(R.id.widget_audio_title, title)
            views.setTextViewText(R.id.widget_audio_subtitle, subtitle)
            views.setImageViewResource(
                R.id.widget_audio_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )

            val launchIntent = Intent(context, ModernHomeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_tab", "MUSIC")
            }
            val openPending = PendingIntent.getActivity(
                context,
                1001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_audio_root, openPending)
            views.setOnClickPendingIntent(R.id.widget_audio_prev, actionIntent(context, ACTION_PREV, 1002))
            views.setOnClickPendingIntent(R.id.widget_audio_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 1003))
            views.setOnClickPendingIntent(R.id.widget_audio_next, actionIntent(context, ACTION_NEXT, 1004))
            return views
        }

        private fun actionIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, AudioPlayerWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
