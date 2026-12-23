package com.cmstudio.player.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.cmstudio.player.engine.MpvEngineController
import com.cmstudio.player.torrent.MpvxTorrentEngine
import com.cmstudio.player.ui.AppSettings
import com.cmstudio.player.ui.ModernHomeActivity
import com.cmstudio.player.ui.music.AudioPlayerManager
import com.cmstudio.player.ui.player.ModernPlayerActivity

/**
 * Background/foreground Media3 MediaSessionService backing BOTH music/audio playback
 * and background video playback with lockscreen controls, media notification, and focus handling.
 */
@OptIn(UnstableApi::class)
class MediaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        if (attachedVideoPlayer != null || AudioPlayerManager.currentTrack.value != null) {
            ensureMediaSession(isVideoAttach = attachedVideoPlayer != null)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ATTACH_VIDEO -> {
                if (attachedVideoPlayer != null) {
                    if (!ensureActiveForegroundFallback()) {
                        stopForegroundQuietly()
                        stopSelf()
                        return START_NOT_STICKY
                    }
                    ensureMediaSession(isVideoAttach = true)
                } else {
                    ensurePlaceholderForegroundThenStop()
                    return START_NOT_STICKY
                }
            }
            ACTION_DETACH_VIDEO -> {
                if (mediaSession?.player === attachedVideoPlayer || attachedVideoPlayer == null) {
                    releaseSessionOnly()
                    ensurePlaceholderForegroundThenStop()
                }
                return START_NOT_STICKY
            }
            else -> {
                if (attachedVideoPlayer != null || AudioPlayerManager.currentTrack.value != null) {
                    if (!ensureActiveForegroundFallback()) {
                        stopForegroundQuietly()
                        stopSelf()
                        return START_NOT_STICKY
                    }
                    ensureMediaSession(isVideoAttach = attachedVideoPlayer != null)
                } else {
                    // Never fall through to MediaSessionService.super.onStartCommand() when idle:
                    // stopSelfSafely() calls startForeground() and crashes with ForegroundServiceStartNotAllowedException.
                    ensurePlaceholderForegroundThenStop()
                    return START_NOT_STICKY
                }
            }
        }
        return try {
            super.onStartCommand(intent, flags, startId)
        } catch (t: Throwable) {
            Log.w(TAG, "MediaSessionService.onStartCommand failed: ${t.message}")
            releaseSessionOnly()
            stopForegroundQuietly()
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun ensureActiveForegroundFallback(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(android.app.NotificationManager::class.java)
                if (nm != null && nm.getNotificationChannel("mpvx_playback_bg") == null) {
                    nm.createNotificationChannel(
                        android.app.NotificationChannel(
                            "mpvx_playback_bg",
                            "Playback Service",
                            android.app.NotificationManager.IMPORTANCE_LOW
                        )
                    )
                }
                val targetIntent = if (attachedVideoPlayer != null) {
                    Intent(this, ModernPlayerActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    }
                } else {
                    Intent(this, ModernHomeActivity::class.java).apply {
                        putExtra("open_tab", "MUSIC")
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                }
                val contentIntent = PendingIntent.getActivity(
                    this,
                    if (attachedVideoPlayer != null) 1002 else 1001,
                    targetIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notifTitle = attachedVideoPlayer?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
                    ?: AudioPlayerManager.currentTrack.value?.title?.takeIf { it.isNotBlank() }
                    ?: "MPVX Player"
                val notifText = if (attachedVideoPlayer != null) {
                    "Playing video in background • Tap to return"
                } else {
                    "Playing audio • Tap to open player"
                }
                val notif = android.app.Notification.Builder(this, "mpvx_playback_bg")
                    .setContentTitle(notifTitle)
                    .setContentText(notifText)
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentIntent(contentIntent)
                    .setOngoing(true)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(9001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(9001, notif)
                }
            }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Foreground promotion skipped: ${t.message}")
            false
        }
    }

    private fun stopForegroundQuietly() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
    }

    private fun ensurePlaceholderForegroundThenStop() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(android.app.NotificationManager::class.java)
                if (nm != null && nm.getNotificationChannel("mpvx_playback_bg") == null) {
                    nm.createNotificationChannel(
                        android.app.NotificationChannel(
                            "mpvx_playback_bg",
                            "Playback Service",
                            android.app.NotificationManager.IMPORTANCE_LOW
                        )
                    )
                }
                val notif = android.app.Notification.Builder(this, "mpvx_playback_bg")
                    .setContentTitle("MPVX Player")
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(9001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                } else {
                    startForeground(9001, notif)
                }
            }
        } catch (_: Throwable) {
        }
        stopForegroundQuietly()
        stopSelf()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        if (mediaSession == null && (attachedVideoPlayer != null || AudioPlayerManager.currentTrack.value != null)) {
            ensureMediaSession(isVideoAttach = attachedVideoPlayer != null)
        }
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val sessionId = mediaSession?.id
        val isVideoSession = attachedVideoPlayer != null || sessionId == "mpvx_video_session"
        val bgEnabled = AppSettings.backgroundPlayback.value
        val shouldStop = shouldStopPlaybackOnTaskRemoved(
            isVideoSession = isVideoSession,
            backgroundPlaybackEnabled = bgEnabled
        )
        if (shouldStop) {
            if (isVideoSession) {
                runCatching { attachedVideoPlayer?.pause() }
                runCatching { MpvEngineController.muteForTeardown() }
                runCatching { MpvEngineController.pause() }
                runCatching { MpvxTorrentEngine.stopActiveStream() }
                attachedVideoPlayer = null
            } else {
                runCatching { AudioPlayerManager.pausePlayback() }
                runCatching { MpvEngineController.pause() }
            }
            releaseSessionOnly()
            stopForegroundQuietly()
            stopSelf()
            return
        }
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            releaseSessionOnly()
            stopForegroundQuietly()
            stopSelf()
        }
    }

    override fun onDestroy() {
        releaseSessionOnly()
        if (activeInstance === this) {
            activeInstance = null
        }
        super.onDestroy()
    }

    private fun ensureMediaSession(isVideoAttach: Boolean) {
        val videoPlayer = if (isVideoAttach) attachedVideoPlayer else null
        if (videoPlayer != null) {
            if (mediaSession?.player === videoPlayer) return
            AudioPlayerManager.pausePlayback()
            releaseSessionOnly()
            val launchVideo = Intent(this, ModernPlayerActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                1002,
                launchVideo,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val created = MediaSession.Builder(this, videoPlayer)
                .setId("mpvx_video_session")
                .setSessionActivity(pendingIntent)
                .build()
            mediaSession = created
            addSession(created)
            return
        }

        val musicAlreadyActive = mediaSession != null && mediaSession?.id == "mpvx_music_session"
        if (musicAlreadyActive) return
        releaseSessionOnly()
        AudioPlayerManager.init(this)
        val player = AudioPlayerManager.getOrCreatePlayer(this)
        val launchIntent = Intent(this, ModernHomeActivity::class.java).apply {
            putExtra("open_tab", "MUSIC")
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val created = MediaSession.Builder(this, player)
            .setId("mpvx_music_session")
            .setSessionActivity(pendingIntent)
            .build()
        mediaSession = created
        addSession(created)
    }

    private fun releaseSessionOnly() {
        mediaSession?.let { session ->
            try {
                removeSession(session)
                session.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Error releasing MediaSession: ${t.message}")
            }
            mediaSession = null
        }
    }

    companion object {
        private const val TAG = "MediaPlaybackService"
        private const val ACTION_ATTACH_VIDEO = "com.cmstudio.player.ACTION_ATTACH_VIDEO"
        private const val ACTION_DETACH_VIDEO = "com.cmstudio.player.ACTION_DETACH_VIDEO"

        @Volatile
        private var activeInstance: MediaPlaybackService? = null

        @Volatile
        var attachedVideoPlayer: Player? = null
            private set

        /**
         * Video sessions always stop cleanly when swiped out of Recents so ghost audio never keeps playing
         * without a visible task; music sessions stop unless background playback is explicitly enabled.
         */
        fun shouldStopPlaybackOnTaskRemoved(
            isVideoSession: Boolean,
            backgroundPlaybackEnabled: Boolean
        ): Boolean = isVideoSession || !backgroundPlaybackEnabled

        fun attachVideoPlayer(context: Context, player: Player) {
            attachedVideoPlayer = player
            val intent = Intent(context.applicationContext, MediaPlaybackService::class.java).apply {
                action = ACTION_ATTACH_VIDEO
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to start foreground video session: ${t.message}")
            }
        }

        fun detachVideoPlayer(context: Context, player: Player?) {
            if (player != null && attachedVideoPlayer !== player) return
            val hasVideoSession = attachedVideoPlayer != null ||
                activeInstance?.mediaSession?.id == "mpvx_video_session"
            if (!hasVideoSession) return
            attachedVideoPlayer = null
            val appCtx = context.applicationContext
            val teardown = Runnable {
                activeInstance?.let { service ->
                    if (service.mediaSession?.id == "mpvx_video_session") {
                        service.releaseSessionOnly()
                        service.stopForegroundQuietly()
                        service.stopSelf()
                    }
                }
                if (activeInstance?.mediaSession == null) {
                    runCatching { appCtx.stopService(Intent(appCtx, MediaPlaybackService::class.java)) }
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                teardown.run()
            } else {
                Handler(Looper.getMainLooper()).post(teardown)
            }
        }

        fun stopAndRelease() {
            attachedVideoPlayer = null
            val teardown = Runnable {
                activeInstance?.let { service ->
                    service.releaseSessionOnly()
                    service.stopForegroundQuietly()
                    service.stopSelf()
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                teardown.run()
            } else {
                Handler(Looper.getMainLooper()).post(teardown)
            }
        }
    }
}
