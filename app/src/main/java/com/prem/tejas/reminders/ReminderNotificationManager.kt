package com.prem.tejas.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.prem.tejas.MainActivity
import com.prem.tejas.R
import com.prem.tejas.domain.model.Reminder
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderNotificationManager @Inject constructor(
    @param:ApplicationContext private val context: Context
) : ReminderNotifier {
    fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TEJAS Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Time-sensitive personal reminder notifications"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    override fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun showReminderNotification(reminder: Reminder): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannel()

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_MODULE, "Reminders")
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }

        val requestCode = notificationIdFor(reminder.id)
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = reminder.notes.ifBlank { "Scheduled TEJAS reminder" }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tejas_notification)
            .setContentTitle(reminder.title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(requestCode, notification)
        return true
    }

    override fun cancelNotification(reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(reminderId))
    }

    private fun notificationIdFor(reminderId: Long): Int =
        (reminderId xor (reminderId ushr 32)).toInt().let { if (it == 0) 1 else it }

    companion object {
        const val CHANNEL_ID = "tejas_reminders_channel"
        const val EXTRA_OPEN_MODULE = "extra_open_module"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
    }
}
