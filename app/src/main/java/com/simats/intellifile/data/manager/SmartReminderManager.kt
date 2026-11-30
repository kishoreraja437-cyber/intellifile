package com.simats.intellifile.data.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.simats.intellifile.data.receiver.ReminderAlarmReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Orchestrates smart deadline reminder scheduling, notifications, and background document analysis.
 *
 * Implements:
 * - One-Day-Before Rule: Strictly schedules AI notifications one day prior to deadline at 10:00 AM & 04:00 PM.
 * - Reliable heads-up popup notifications with exact alarms.
 * - Flexible custom time scheduling for manual user reminders.
 */
object SmartReminderManager {

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_DOC_NAME = "extra_doc_name"
    const val EXTRA_PURPOSE = "extra_purpose"
    const val EXTRA_DAYS_BEFORE = "extra_days_before"
    const val EXTRA_DEADLINE_STR = "extra_deadline_str"
    const val EXTRA_ALARM_SLOT = "extra_alarm_slot"

    /**
     * Schedules reminders strictly 1 day before the deadline at 10:00 AM & 04:00 PM for AI reminders,
     * or at custom user-selected times for manual reminders.
     */
    fun scheduleReminderAlarms(context: Context, item: SmartDeadlineItem) {
        if (item.isCompleted || item.status == ReminderStatus.REJECTED) return

        // Always cancel previous alarms before scheduling new/updated ones
        cancelReminderAlarms(context, item.id)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = System.currentTimeMillis()

        val isAiScheduled = item.notificationSchedule.contains("AI") ||
                item.notificationSchedule.contains("10,16") ||
                item.notificationSchedule.isBlank() ||
                item.notificationSchedule == "7,3,1,0" ||
                item.notificationSchedule == "1"

        if (isAiScheduled) {
            // One day before deadline at 10:00 AM & 04:00 PM
            val cal10Am = Calendar.getInstance().apply {
                timeInMillis = item.detectedDateMillis
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val cal4Pm = Calendar.getInstance().apply {
                timeInMillis = item.detectedDateMillis
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, 16)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            // Schedule 10:00 AM alarm (request code: id * 100 + 10)
            if (cal10Am.timeInMillis > now) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = cal10Am.timeInMillis,
                    requestCode = (item.id * 100 + 10).toInt(),
                    item = item,
                    daysBefore = 1,
                    slot = "10AM"
                )
            }

            // Schedule 04:00 PM alarm (request code: id * 100 + 16)
            if (cal4Pm.timeInMillis > now) {
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = cal4Pm.timeInMillis,
                    requestCode = (item.id * 100 + 16).toInt(),
                    item = item,
                    daysBefore = 1,
                    slot = "4PM"
                )
            }

            // If the deadline is TODAY and has not passed
            if (item.isToday && item.detectedDateMillis > now) {
                val calTodayMorning = Calendar.getInstance().apply {
                    timeInMillis = item.detectedDateMillis
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val todayTrigger = if (calTodayMorning.timeInMillis > now) calTodayMorning.timeInMillis else now + 30_000L
                scheduleExactAlarm(
                    context = context,
                    alarmManager = alarmManager,
                    triggerMillis = todayTrigger,
                    requestCode = (item.id * 100 + 0).toInt(),
                    item = item,
                    daysBefore = 0,
                    slot = "TODAY"
                )
            }
        }

        // Custom manual reminder time (request code: id * 100 + 1)
        if (item.remindAtMillis > now) {
            scheduleExactAlarm(
                context = context,
                alarmManager = alarmManager,
                triggerMillis = item.remindAtMillis,
                requestCode = (item.id * 100 + 1).toInt(),
                item = item,
                daysBefore = item.daysRemaining,
                slot = "MANUAL"
            )
        }
    }

    private fun scheduleExactAlarm(
        context: Context,
        alarmManager: AlarmManager,
        triggerMillis: Long,
        requestCode: Int,
        item: SmartDeadlineItem,
        daysBefore: Int,
        slot: String
    ) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = "com.simats.intellifile.ACTION_DEADLINE_REMINDER"
            putExtra(EXTRA_REMINDER_ID, item.id)
            putExtra(EXTRA_DOC_NAME, item.documentName)
            putExtra(EXTRA_PURPOSE, item.purpose)
            putExtra(EXTRA_DAYS_BEFORE, daysBefore)
            putExtra(EXTRA_DEADLINE_STR, item.formattedDeadlineDate)
            putExtra(EXTRA_ALARM_SLOT, slot)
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
     * Cancels all scheduled reminder alarms for an item across all slots.
     */
    fun cancelReminderAlarms(context: Context, reminderId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val codes = listOf(10, 16, 1, 0, 7, 3, 9)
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
    }

    /**
     * Reschedules all active alarms (called on device boot or update).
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
     * schedules alarms for High-Confidence deadlines, and posts notification alerts.
     */
    suspend fun analyzeAndScheduleIntelliSpaceDocument(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String,
        vaultDocId: Int?
    ): List<SmartDeadlineItem> = withContext(Dispatchers.IO) {
        try {
            val detected = SmartDeadlineDetector.analyzeDocument(
                context = context,
                uriString = uriString,
                filePath = filePath,
                fileName = fileName,
                vaultDocId = vaultDocId
            )

            if (detected.isEmpty()) return@withContext emptyList()

            val dbHelper = LocalFileDatabaseHelper.getInstance(context)
            val savedItems = mutableListOf<SmartDeadlineItem>()

            for (item in detected) {
                val id = dbHelper.insertSmartReminder(item)
                val savedItem = item.copy(id = id)
                savedItems.add(savedItem)

                // High confidence auto-schedules 10 AM & 4 PM alarms 1 day before
                if (item.confidence == ConfidenceLevel.HIGH && item.status == ReminderStatus.ACCEPTED) {
                    scheduleReminderAlarms(context, savedItem)
                }
            }

            // Send instant toast / notification about the detected deadline
            val primaryItem = savedItems.firstOrNull()
            if (primaryItem != null) {
                val notifText = "${primaryItem.purpose} on ${primaryItem.formattedDeadlineDate}"
                NotificationHelper.sendDeadlineReminder(
                    context = context,
                    fileName = fileName,
                    deadlineText = notifText
                )
            }

            savedItems
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}
