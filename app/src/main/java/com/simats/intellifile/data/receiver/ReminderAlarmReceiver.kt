package com.simats.intellifile.data.receiver

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.simats.intellifile.MainActivity
import com.simats.intellifile.R
import com.simats.intellifile.data.manager.NotificationHelper
import com.simats.intellifile.data.manager.SmartReminderManager
import com.simats.intellifile.data.session.SessionManager

/**
 * BroadcastReceiver triggered by AlarmManager exact alarms to display
 * instant, visible Android heads-up popup/banner deadline reminders.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(SmartReminderManager.EXTRA_REMINDER_ID, 0L)
        val docName = intent.getStringExtra(SmartReminderManager.EXTRA_DOC_NAME) ?: "Document"
        val purpose = intent.getStringExtra(SmartReminderManager.EXTRA_PURPOSE) ?: "Deadline"
        val daysBefore = intent.getIntExtra(SmartReminderManager.EXTRA_DAYS_BEFORE, 1)
        val deadlineStr = intent.getStringExtra(SmartReminderManager.EXTRA_DEADLINE_STR) ?: "Soon"
        val slot = intent.getStringExtra(SmartReminderManager.EXTRA_ALARM_SLOT) ?: ""

        val session = SessionManager(context)
        if (!session.isDeadlineRemindersEnabled()) return
        if (session.isQuietHoursEnabled() && NotificationHelper.isInQuietHours()) return
        if (!NotificationHelper.hasNotificationPermission(context)) return

        // Ensure notification channels exist with HIGH importance
        NotificationHelper.createNotificationChannels(context)

        val title = when (daysBefore) {
            0 -> "🚨 Deadline Today: $docName"
            1 -> "⏰ Assignment Deadline Tomorrow"
            else -> "⏰ $purpose Reminder: $docName"
        }

        val message = when (daysBefore) {
            0 -> "$purpose is DUE TODAY ($deadlineStr). Please submit or mark completed."
            1 -> "\"$docName\" is due tomorrow ($deadlineStr). Please submit it on time."
            else -> "\"$docName\" deadline is approaching on $deadlineStr."
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "reminder_dashboard")
            putExtra("reminder_id", reminderId)
        }

        val notifReqCode = (reminderId * 100 + if (slot == "4PM") 16 else if (slot == "10AM") 10 else 1).toInt()

        val pendingIntent = PendingIntent.getActivity(
            context,
            notifReqCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        // Build heads-up popup banner notification (PRIORITY_MAX + DEFAULT_ALL + VISIBILITY_PUBLIC)
        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_DEADLINE_REMINDERS)
            .setSmallIcon(R.drawable.mainlogo)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(defaultSound)
            .setVibrate(longArrayOf(0, 350, 200, 350))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, false) // Enables instant heads-up banner over running apps
            .build()

        try {
            val notifId = (2000 + notifReqCode % 8000)
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {}
    }
}
