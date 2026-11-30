package com.simats.intellifile.data.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.ReminderType
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.simats.intellifile.data.receiver.ReminderAlarmReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Orchestrates smart deadline reminder scheduling, notifications, and background document analysis.
 *
 * Implements strict notification rules:
 * - Case A (Deadline is Tomorrow): Exactly TWO notifications (09:00 AM & 04:00 PM) saying "Assignment deadline is tomorrow."
 * - Case B (Deadline is Today): Exactly ONE notification at 09:00 AM saying "Assignment submission is due today."
 * - Manual Reminders: Exactly ONE notification at the user-selected date and time. No 9 AM/4 PM or repeated alerts.
 * - Prevents duplicate scheduling, repeated notifications on app open, and resurrecting deleted reminders.
 */
object SmartReminderManager {

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_DOC_NAME = "extra_doc_name"
    const val EXTRA_PURPOSE = "extra_purpose"
    const val EXTRA_DAYS_BEFORE = "extra_days_before"
    const val EXTRA_DEADLINE_STR = "extra_deadline_str"
    const val EXTRA_ALARM_SLOT = "extra_alarm_slot"
    const val EXTRA_CUSTOM_TITLE = "extra_custom_title"
    const val EXTRA_CUSTOM_MESSAGE = "extra_custom_message"

    /**
     * Schedules reminders according to exact AI and Manual rules.
     */
    fun scheduleReminderAlarms(context: Context, item: SmartDeadlineItem) {
        if (item.isCompleted || item.isDeleted || item.status == ReminderStatus.REJECTED || item.status == ReminderStatus.DELETED) {
            cancelReminderAlarms(context, item.id)
            return
        }

        // Always cancel previous alarms before scheduling new/updated ones
        cancelReminderAlarms(context, item.id)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()
        val dbHelper = LocalFileDatabaseHelper.getInstance(context)
        val scheduledIds = mutableListOf<Int>()
        val deliveredSlots = item.deliveryStatus.split(",").map { it.trim() }

        // If deadline is already past and not today, do not schedule past notifications
        if (item.detectedDateMillis < now && !item.isToday) {
            return
        }

        if (item.reminderType == ReminderType.MANUAL) {
            // ==========================================
            // Rule 2: Manual Reminder - User Selected Time Only
            // ==========================================
            if (item.remindAtMillis > now && !deliveredSlots.contains("MANUAL")) {
                val reqCode = (item.id * 100 + 1).toInt()
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = item.remindAtMillis,
                    requestCode = reqCode,
                    item = item,
                    slot = "MANUAL",
                    title = "⏰ Reminder: ${item.documentName}",
                    message = "${item.purpose} is scheduled for ${item.formattedDeadlineDate}."
                )
                scheduledIds.add(reqCode)
            }
        } else {
            // ==========================================
            // Rule 1: AI Reminder - Exact Notification Rules
            // ==========================================
            val deadlineCal = Calendar.getInstance().apply {
                timeInMillis = item.detectedDateMillis
            }

            // Target day before deadline (Tomorrow)
            val dayBeforeCal = (deadlineCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -1)
            }

            // Case A: 09:00 AM on the day before deadline
            val calTomorrow9Am = (dayBeforeCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Case A: 04:00 PM on the day before deadline
            val calTomorrow4Pm = (dayBeforeCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 16)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Case B: 09:00 AM on the deadline day
            val calToday9Am = (deadlineCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Schedule Tomorrow 09:00 AM
            if (calTomorrow9Am.timeInMillis > now && !deliveredSlots.contains("TOMORROW_9AM")) {
                val reqCode = (item.id * 100 + 9).toInt()
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = calTomorrow9Am.timeInMillis,
                    requestCode = reqCode,
                    item = item,
                    slot = "TOMORROW_9AM",
                    title = "⏰ Assignment Deadline Tomorrow",
                    message = "Assignment deadline is tomorrow."
                )
                scheduledIds.add(reqCode)
            }

            // Schedule Tomorrow 04:00 PM
            if (calTomorrow4Pm.timeInMillis > now && !deliveredSlots.contains("TOMORROW_4PM")) {
                val reqCode = (item.id * 100 + 16).toInt()
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = calTomorrow4Pm.timeInMillis,
                    requestCode = reqCode,
                    item = item,
                    slot = "TOMORROW_4PM",
                    title = "⏰ Assignment Deadline Tomorrow",
                    message = "Assignment deadline is tomorrow."
                )
                scheduledIds.add(reqCode)
            }

            // Case B: On Deadline Day, send exactly ONE notification at 09:00 AM only
            if (calToday9Am.timeInMillis > now && !deliveredSlots.contains("TODAY_9AM")) {
                val reqCode = (item.id * 100 + 90).toInt()
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = calToday9Am.timeInMillis,
                    requestCode = reqCode,
                    item = item,
                    slot = "TODAY_9AM",
                    title = "🚨 Deadline Today: ${item.documentName}",
                    message = "Assignment submission is due today."
                )
                scheduledIds.add(reqCode)
            }
        }

        // Persist scheduled notification request codes
        dbHelper.updateScheduledNotificationIds(item.id, scheduledIds.joinToString(","))
    }

    private fun scheduleExactAlarm(
        context: Context,
        alarmManager: AlarmManager,
        triggerMillis: Long,
        requestCode: Int,
        item: SmartDeadlineItem,
        slot: String,
        title: String,
        message: String
    ) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = "com.simats.intellifile.ACTION_DEADLINE_REMINDER"
            putExtra(EXTRA_REMINDER_ID, item.id)
            putExtra(EXTRA_DOC_NAME, item.documentName)
            putExtra(EXTRA_PURPOSE, item.purpose)
            putExtra(EXTRA_DEADLINE_STR, item.formattedDeadlineDate)
            putExtra(EXTRA_ALARM_SLOT, slot)
            putExtra(EXTRA_CUSTOM_TITLE, title)
            putExtra(EXTRA_CUSTOM_MESSAGE, message)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Cancels all scheduled reminder alarms for an item across all possible slots.
     */
    fun cancelReminderAlarms(context: Context, reminderId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val codes = listOf(9, 16, 90, 1, 0, 10, 3, 7)
        for (code in codes) {
            // New format: id * 100 + code
            val intentNew = Intent(context, ReminderAlarmReceiver::class.java)
            val rcNew = (reminderId * 100 + code).toInt()
            val piNew = PendingIntent.getBroadcast(
                context,
                rcNew,
                intentNew,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (piNew != null) {
                try {
                    alarmManager.cancel(piNew)
                    piNew.cancel()
                } catch (_: Exception) {}
            }

            // Legacy format: id * 10 + code
            val rcOld = (reminderId * 10 + code).toInt()
            val piOld = PendingIntent.getBroadcast(
                context,
                rcOld,
                intentNew,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (piOld != null) {
                try {
                    alarmManager.cancel(piOld)
                    piOld.cancel()
                } catch (_: Exception) {}
            }
        }

        // Clear scheduled IDs in database
        try {
            LocalFileDatabaseHelper.getInstance(context).updateScheduledNotificationIds(reminderId, "")
        } catch (_: Exception) {}
    }

    /**
     * Reschedules all active alarms (called on device boot or system time update).
     */
    fun rescheduleAllActiveAlarms(context: Context) {
        val dbHelper = LocalFileDatabaseHelper.getInstance(context)
        val activeItems = dbHelper.getActiveAlarmsToReschedule()
        for (item in activeItems) {
            scheduleReminderAlarms(context, item)
        }
    }

    /**
     * Asynchronously analyzes an uploaded IntelliSpace document, inserts detected deadlines into SQLite,
     * and schedules alarms for High-Confidence deadlines.
     *
     * Adheres to user deletion preference: If the user previously deleted a reminder for this document,
     * it will NOT be recreated automatically during re-analysis.
     * Does NOT send instant notifications on analysis.
     */
    suspend fun analyzeAndScheduleIntelliSpaceDocument(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String,
        vaultDocId: Int?
    ): List<SmartDeadlineItem> = withContext(Dispatchers.IO) {
        try {
            val dbHelper = LocalFileDatabaseHelper.getInstance(context)

            // Respect user's previous deletion decision: if deleted, do not recreate!
            if (dbHelper.isReminderDeletedForDocument(fileName, vaultDocId, filePath)) {
                return@withContext emptyList()
            }

            val detected = SmartDeadlineDetector.analyzeDocument(
                context = context,
                uriString = uriString,
                filePath = filePath,
                fileName = fileName,
                vaultDocId = vaultDocId
            )

            if (detected.isEmpty()) return@withContext emptyList()

            val savedItems = mutableListOf<SmartDeadlineItem>()

            for (item in detected) {
                if (dbHelper.isReminderDeletedForDocument(item.documentName, item.vaultDocId, item.filePath)) {
                    continue
                }

                val id = dbHelper.insertSmartReminder(item)
                val savedItem = item.copy(id = id)
                savedItems.add(savedItem)

                // High confidence auto-schedules exact alarms for future deadlines
                if (item.confidence == ConfidenceLevel.HIGH && item.status == ReminderStatus.ACCEPTED) {
                    scheduleReminderAlarms(context, savedItem)
                }
            }

            savedItems
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}
