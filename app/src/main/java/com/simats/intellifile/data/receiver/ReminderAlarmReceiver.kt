package com.simats.intellifile.data.receiver

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.simats.intellifile.MainActivity
import com.simats.intellifile.R
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.NotificationHelper
import com.simats.intellifile.data.manager.SmartReminderManager
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.session.SessionManager

/**
 * BroadcastReceiver triggered by AlarmManager exact alarms to display
 * instant, visible Android heads-up popup/banner deadline reminders.
 *
 * Prevents unwanted repeated notifications by verifying reminder status
 * (active vs completed/deleted) and checking delivery tracking.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(SmartReminderManager.EXTRA_REMINDER_ID, 0L)
        val docName = intent.getStringExtra(SmartReminderManager.EXTRA_DOC_NAME) ?: "Document"
        val slot = intent.getStringExtra(SmartReminderManager.EXTRA_ALARM_SLOT) ?: ""
        val customTitle = intent.getStringExtra(SmartReminderManager.EXTRA_CUSTOM_TITLE)
        val customMessage = intent.getStringExtra(SmartReminderManager.EXTRA_CUSTOM_MESSAGE)

        // 1. Verify in SQLite: Check if reminder is deleted or completed
        val dbHelper = LocalFileDatabaseHelper.getInstance(context)
        val reminder = dbHelper.getSmartReminderById(reminderId)

        if (reminder == null || reminder.isCompleted || reminder.isDeleted ||
            reminder.status == ReminderStatus.REJECTED || reminder.status == ReminderStatus.DELETED) {
            // Cancel any remaining alarms for completed/deleted reminder
            SmartReminderManager.cancelReminderAlarms(context, reminderId)
            return
        }

        // 2. Prevent duplicate notification delivery for the same slot
        val deliveredSlots = reminder.deliveryStatus.split(",").map { it.trim() }
        if (slot.isNotBlank() && deliveredSlots.contains(slot)) {
            // This slot was already delivered! Prevent duplicate notification.
            return
        }

        val session = SessionManager(context)
        if (!session.isDeadlineRemindersEnabled()) return
        if (session.isQuietHoursEnabled() && NotificationHelper.isInQuietHours()) return
        if (!NotificationHelper.hasNotificationPermission(context)) return

        // Ensure notification channels exist with HIGH importance
        NotificationHelper.createNotificationChannels(context)

        // Notification title & message matching user's exact specification
        val title = customTitle ?: when (slot) {
            "TODAY_9AM" -> "🚨 Deadline Today: $docName"
            "TOMORROW_9AM", "TOMORROW_4PM" -> "⏰ Assignment Deadline Tomorrow"
            else -> "⏰ Reminder: $docName"
        }

        val message = customMessage ?: when (slot) {
            "TODAY_9AM" -> "Assignment submission is due today."
            "TOMORROW_9AM", "TOMORROW_4PM" -> "Assignment deadline is tomorrow."
            else -> "${reminder.purpose} is scheduled for ${reminder.formattedDeadlineDate}."
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "reminder_dashboard")
            putExtra("reminder_id", reminderId)
        }

        val notifReqCode = (reminderId * 100 + when (slot) {
            "TOMORROW_9AM" -> 9
            "TOMORROW_4PM" -> 16
            "TODAY_9AM" -> 90
            else -> 1
        }).toInt()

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
            .setFullScreenIntent(pendingIntent, false)
            .build()

        try {
            val notifId = (2000 + notifReqCode % 8000)
            NotificationManagerCompat.from(context).notify(notifId, notification)

            // 3. Record that this slot has been delivered to prevent duplicate alerts
            if (slot.isNotBlank()) {
                dbHelper.updateReminderDeliveryStatus(reminderId, slot)
            }
        } catch (_: SecurityException) {}
    }
}
