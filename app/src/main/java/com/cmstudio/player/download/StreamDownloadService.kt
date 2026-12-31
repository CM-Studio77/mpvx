package com.cmstudio.player.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.cmstudio.player.ui.ModernHomeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground download service hosting background HTTP and yt-dlp stream transfers with live progress.
 */
class StreamDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var drainJob: Job? = null
    private var lastNotificationMs = 0L
    @Volatile
    private var latestStartId: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val initial = buildProgressNotification(null)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    initial,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, initial)
            }
        } catch (t: Throwable) {
            android.util.Log.w("StreamDownloadService", "startForeground failed: ${t.message}")
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_CANCEL_ACTIVE) {
            StreamDownloadManager.cancelActive(this)
            stopForegroundCompat()
            stopSelfResult(startId)
            return START_NOT_STICKY
        }

        if (drainJob?.isActive != true) {
            drainJob = scope.launch {
                try {
                    // Drain continuously while foreground is active so Android 12+ never needs a background restart
                    while (true) {
                        StreamDownloadManager.drainQueue(applicationContext) { snapshot ->
                            val now = System.currentTimeMillis()
                            if (snapshot != null && (now - lastNotificationMs >= 450L || snapshot.isTerminal)) {
                                lastNotificationMs = now
                                updateNotification(snapshot)
                            }
                        }
                        if (!StreamDownloadManager.hasPendingDownloads()) break
                    }
                } finally {
                    val finishedStartId = latestStartId
                    if (!StreamDownloadManager.hasPendingDownloads()) {
                        stopForegroundCompat()
                        stopSelfResult(finishedStartId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Required on Android 15/16 (targetSdk 35+) for dataSync 6h runtime quota
        StreamDownloadManager.pauseActive(this)
        stopForegroundCompat()
        stopSelfResult(startId)
    }

    private fun updateNotification(snapshot: StreamDownloadItem) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.notify(NOTIFICATION_ID, buildProgressNotification(snapshot))
    }

    private fun buildProgressNotification(snapshot: StreamDownloadItem?): Notification {
        val title = snapshot?.title?.takeIf { it.isNotBlank() } ?: "Downloading stream"
        val progressInt = snapshot?.progressPercent?.toInt()?.coerceIn(0, 100) ?: 0
        val indeterminate = snapshot == null || (snapshot.totalBytes <= 0L && snapshot.progressPercent <= 0f)
        val detail = when {
            snapshot == null -> "Preparing stream transfer..."
            snapshot.status == StreamDownloadStatus.COMPLETED -> "Saved to Downloads/MPVX"
            snapshot.status == StreamDownloadStatus.FAILED -> snapshot.errorMessage.ifBlank { "Download failed" }
            else -> listOfNotNull(
                if (progressInt > 0) "$progressInt%" else null,
                snapshot.speedText.takeIf { it.isNotBlank() },
                snapshot.detailText.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Downloading..." }
        }

        val cancelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                101,
                Intent(this, StreamDownloadService::class.java).setAction(ACTION_CANCEL_ACTIVE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                101,
                Intent(this, StreamDownloadService::class.java).setAction(ACTION_CANCEL_ACTIVE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            102,
            Intent(this, ModernHomeActivity::class.java)
                .putExtra(EXTRA_OPEN_DOWNLOADS, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(snapshot?.isTerminal != true)
            .setProgress(100, progressInt, indeterminate)
            .addAction(0, getString(android.R.string.cancel), cancelIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Video & Stream Downloads",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Progress notifications for online stream and video downloads"
                    }
                )
            }
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "mpvx_stream_downloads"
        private const val NOTIFICATION_ID = 0x59E4
        private const val ACTION_CANCEL_ACTIVE = "com.cmstudio.player.download.CANCEL_ACTIVE"
        const val EXTRA_OPEN_DOWNLOADS = "mpvx_open_downloads"

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, StreamDownloadService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (t: Throwable) {
                android.util.Log.w("StreamDownloadService", "Unable to start download service: ${t.message}")
            }
        }
    }
}
