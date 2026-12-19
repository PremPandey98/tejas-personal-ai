package com.prem.tejas.ai.modelmanager.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps user-initiated model downloads alive across normal UI navigation and backgrounding.
 * Inference remains 100% offline; this service only runs while a download is active.
 */
class ModelDownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Downloading local AI model"
                val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Preparing transfer..."
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val notification = buildNotification(this, title, text, progress)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                return START_NOT_STICKY
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "tejas_model_downloads"
        const val NOTIFICATION_ID = 5301
        const val ACTION_START_OR_UPDATE = "com.prem.tejas.ai.modelmanager.DOWNLOAD_UPDATE"
        const val ACTION_STOP = "com.prem.tejas.ai.modelmanager.DOWNLOAD_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_PROGRESS = "extra_progress"

        fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "AI Model Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for user-initiated local GGUF model downloads."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun buildNotification(
            context: Context,
            title: String,
            text: String,
            progressPercent: Int
        ): Notification {
            ensureChannel(context)
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .apply {
                    if (progressPercent in 0..100) {
                        setProgress(100, progressPercent, false)
                    } else {
                        setProgress(0, 0, true)
                    }
                }
                .build()
        }
    }
}

@Singleton
class AndroidDownloadServiceController @Inject constructor(
    @param:ApplicationContext private val context: Context
) : DownloadServiceController {

    private val activeModelName = AtomicReference<String?>(null)
    private var lastUpdateMillis = 0L

    override fun onDownloadStarted(modelId: String, displayName: String) {
        activeModelName.set(displayName)
        runCatching {
            val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                action = ModelDownloadForegroundService.ACTION_START_OR_UPDATE
                putExtra(ModelDownloadForegroundService.EXTRA_TITLE, "TEJAS AI Model Download")
                putExtra(ModelDownloadForegroundService.EXTRA_TEXT, "Downloading $displayName")
                putExtra(ModelDownloadForegroundService.EXTRA_PROGRESS, 0)
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    override fun onDownloadProgress(modelId: String, displayName: String, progressPercent: Int) {
        val now = System.currentTimeMillis()
        if (now - lastUpdateMillis < 750L && progressPercent < 100) return
        lastUpdateMillis = now
        activeModelName.set(displayName)
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val notification = ModelDownloadForegroundService.buildNotification(
                context = context,
                title = "Downloading $displayName",
                text = if (progressPercent in 0..100) "$progressPercent% complete" else "Downloading...",
                progressPercent = progressPercent
            )
            manager?.notify(ModelDownloadForegroundService.NOTIFICATION_ID, notification)
        }
    }

    override fun onDownloadFinished(modelId: String, remainingActiveDownloads: Int) {
        if (remainingActiveDownloads <= 0) {
            activeModelName.set(null)
            runCatching {
                val intent = Intent(context, ModelDownloadForegroundService::class.java).apply {
                    action = ModelDownloadForegroundService.ACTION_STOP
                }
                context.startService(intent)
            }
        }
    }
}

