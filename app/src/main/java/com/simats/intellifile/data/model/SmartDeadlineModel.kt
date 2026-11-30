package com.simats.intellifile.data.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Categorization of detected deadlines and dates.
 */
enum class DeadlineCategory(val title: String, val groupName: String) {
    ASSIGNMENT("Assignment Deadline", "Academic"),
    PROJECT("Project Deadline", "Project"),
    SUBMISSION("Submission Date", "Academic"),
    EXAM("Exam Date", "Academic"),
    REGISTRATION("Registration Deadline", "Official"),
    PAYMENT("Payment Due Date", "Finance"),
    EXPIRY("Expiry Date", "Official"),
    EVENT("Event Date", "Event"),
    MEETING("Meeting Date", "Event"),
    OTHER("Important Date", "General");

    companion object {
        fun fromString(value: String?): DeadlineCategory {
            if (value == null) return OTHER
            return entries.firstOrNull { 
                it.name.equals(value, ignoreCase = true) || it.title.equals(value, ignoreCase = true) 
            } ?: OTHER
        }
    }
}

/**
 * AI Confidence Level for the detected date and deadline purpose.
 */
enum class ConfidenceLevel(val label: String, val threshold: Float) {
    HIGH("High Confidence", 0.85f),
    MEDIUM("Medium Confidence", 0.65f),
    LOW("Low Confidence", 0.40f);

    companion object {
        fun fromString(value: String?): ConfidenceLevel {
            if (value == null) return MEDIUM
            return entries.firstOrNull { 
                it.name.equals(value, ignoreCase = true) || it.label.contains(value, ignoreCase = true) 
            } ?: MEDIUM
        }
    }
}

/**
 * Workflow status of the reminder.
 */
enum class ReminderStatus {
    PENDING_REVIEW,
    ACCEPTED,
    REJECTED,
    COMPLETED,
    DELETED;

    companion object {
        fun fromString(value: String?): ReminderStatus {
            if (value == null) return ACCEPTED
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ACCEPTED
        }
    }
}

/**
 * Distinguishes AI-detected reminders from user-created manual reminders.
 */
enum class ReminderType(val label: String) {
    AI("AI"),
    MANUAL("Manual");

    companion object {
        fun fromString(value: String?): ReminderType {
            if (value != null && value.equals("MANUAL", ignoreCase = true)) return MANUAL
            return AI
        }
    }
}

/**
 * Dashboard filter tabs.
 */
enum class ReminderFilter(val label: String) {
    ALL("All Reminders"),
    COMPLETED("Completed")
}

/**
 * Smart Deadline Item representing a date detected by AI or set manually by user.
 */
data class SmartDeadlineItem(
    val id: Long = 0L,
    val vaultDocId: Int? = null,
    val documentName: String,
    val filePath: String = "",
    val fileUri: String = "",
    val detectedDateMillis: Long,
    val detectedDateStr: String,
    val purpose: String,
    val category: DeadlineCategory = DeadlineCategory.OTHER,
    val reminderType: ReminderType = ReminderType.AI,
    val snippet: String = "",
    val description: String = "",
    val pageOrSlide: String = "Page 1",
    val confidence: ConfidenceLevel = ConfidenceLevel.HIGH,
    val status: ReminderStatus = ReminderStatus.ACCEPTED,
    val remindAtMillis: Long = 0L,
    val notificationSchedule: String = "AI_9_16",
    val isCompleted: Boolean = false,
    val isDeleted: Boolean = false,
    val scheduledNotificationIds: String = "",
    val deliveryStatus: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val isOverdue: Boolean
        get() = !isCompleted && System.currentTimeMillis() > detectedDateMillis && !isToday

    val isToday: Boolean
        get() {
            val nowCal = Calendar.getInstance()
            val dateCal = Calendar.getInstance().apply { timeInMillis = detectedDateMillis }
            return nowCal.get(Calendar.YEAR) == dateCal.get(Calendar.YEAR) &&
                    nowCal.get(Calendar.DAY_OF_YEAR) == dateCal.get(Calendar.DAY_OF_YEAR)
        }

    val isTomorrow: Boolean
        get() {
            val nowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            val dateCal = Calendar.getInstance().apply { timeInMillis = detectedDateMillis }
            return nowCal.get(Calendar.YEAR) == dateCal.get(Calendar.YEAR) &&
                    nowCal.get(Calendar.DAY_OF_YEAR) == dateCal.get(Calendar.DAY_OF_YEAR)
        }

    val daysRemaining: Int
        get() {
            val now = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val target = Calendar.getInstance().apply {
                timeInMillis = detectedDateMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val diffMillis = target - now
            return (diffMillis / (24L * 60L * 60L * 1000L)).toInt()
        }

    val formattedDeadlineDate: String
        get() {
            return try {
                val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                sdf.format(Date(detectedDateMillis))
            } catch (_: Exception) {
                detectedDateStr
            }
        }

    val formattedRemainingTime: String
        get() {
            if (isCompleted) return "Completed"
            if (isToday) return "Due Today"
            if (isTomorrow) return "Due Tomorrow"
            val days = daysRemaining
            return when {
                days < 0 -> "Overdue by ${-days} ${if (-days == 1) "day" else "days"}"
                days == 1 -> "Due in 1 day"
                else -> "Due in $days days"
            }
        }

    val formattedReminderTime: String
        get() {
            if (remindAtMillis <= 0L) return "09:00 AM"
            return try {
                val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
                sdf.format(Date(remindAtMillis))
            } catch (_: Exception) {
                "09:00 AM"
            }
        }

    val formattedNotificationScheduleText: String
        get() {
            if (reminderType == ReminderType.MANUAL) {
                return "At $formattedReminderTime"
            }
            // AI-generated reminder
            return if (isTomorrow) {
                "Tomorrow at 09:00 AM & 04:00 PM"
            } else if (isToday) {
                "Today at 09:00 AM"
            } else {
                "1 day before at 09:00 AM & 04:00 PM"
            }
        }

    val typeLabel: String
        get() = if (reminderType == ReminderType.MANUAL) "Manual" else "AI"

    val statusLabel: String
        get() = when {
            isCompleted -> "Completed"
            isOverdue -> "Overdue"
            isToday -> "Due Today"
            isTomorrow -> "Due Tomorrow"
            status == ReminderStatus.PENDING_REVIEW -> "Pending Review"
            else -> "Active"
        }
}
