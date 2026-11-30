package com.simats.intellifile.ui.reminders

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.SmartReminderManager
import com.simats.intellifile.data.model.*
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDashboardScreen(
    onBackClick: () -> Unit,
    onOpenFile: (String, String, String) -> Unit, // (fileName, uriString, filePath)
    initialFilter: ReminderFilter = ReminderFilter.ALL
) {
    BackHandler(onBack = onBackClick)
    val context = LocalContext.current
    val dbHelper = remember { LocalFileDatabaseHelper.getInstance(context) }

    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var allReminders by remember { mutableStateOf<List<SmartDeadlineItem>>(emptyList()) }
    var reviewingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }
    var editingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }
    var deletingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }

    // Load data from SQLite
    LaunchedEffect(refreshTrigger, selectedFilter) {
        allReminders = dbHelper.getAllSmartReminders(selectedFilter)
    }

    val primaryColor = Color(0xFF55A9AF)

    // Review Dialog for pending items
    reviewingItem?.let { item ->
        DeadlineReviewDialog(
            item = item,
            onDismiss = { reviewingItem = null },
            onAccept = { updated ->
                dbHelper.updateReminderDeadline(
                    id = updated.id,
                    newDateMillis = updated.detectedDateMillis,
                    newDateStr = updated.detectedDateStr,
                    newRemindAtMillis = updated.remindAtMillis,
                    purpose = updated.purpose,
                    category = updated.category
                )
                SmartReminderManager.scheduleReminderAlarms(context, updated)
                reviewingItem = null
                refreshTrigger++
                Toast.makeText(context, "Reminder scheduled for ${updated.purpose}", Toast.LENGTH_SHORT).show()
            },
            onReject = { rejected ->
                dbHelper.updateReminderStatus(rejected.id, ReminderStatus.REJECTED)
                SmartReminderManager.cancelReminderAlarms(context, rejected.id)
                reviewingItem = null
                refreshTrigger++
            }
        )
    }

    // Edit Dialog
    editingItem?.let { item ->
        EditDeadlineDialog(
            item = item,
            onDismiss = { editingItem = null },
            onSave = { id, purpose, category, dateMillis, dateStr, customRemindMillis ->
                val (schedule, remindAt) = if (item.reminderType == ReminderType.MANUAL) {
                    Pair("MANUAL", customRemindMillis)
                } else {
                    val remindCal = Calendar.getInstance().apply {
                        timeInMillis = dateMillis
                        add(Calendar.DAY_OF_YEAR, -1)
                        set(Calendar.HOUR_OF_DAY, 9)
                        set(Calendar.MINUTE, 0)
                    }
                    Pair("AI_9_16", remindCal.timeInMillis)
                }

                dbHelper.updateReminderDeadline(
                    id = id,
                    newDateMillis = dateMillis,
                    newDateStr = dateStr,
                    newRemindAtMillis = remindAt,
                    purpose = purpose,
                    category = category,
                    notificationSchedule = schedule,
                    reminderType = item.reminderType
                )
                val updated = item.copy(
                    purpose = purpose,
                    category = category,
                    detectedDateMillis = dateMillis,
                    detectedDateStr = dateStr,
                    remindAtMillis = remindAt,
                    notificationSchedule = schedule
                )
                SmartReminderManager.scheduleReminderAlarms(context, updated)
                editingItem = null
                refreshTrigger++
                Toast.makeText(context, "Deadline updated successfully", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Delete Confirmation Dialog
    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("Delete Reminder?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete this reminder for \"${item.purpose}\"? This will cancel all scheduled notifications.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        dbHelper.deleteSmartReminder(item.id)
                        SmartReminderManager.cancelReminderAlarms(context, item.id)
                        deletingItem = null
                        refreshTrigger++
                        Toast.makeText(context, "Reminder deleted", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Smart AI Reminders",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Document Deadlines & Notifications",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { refreshTrigger++ }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = primaryColor
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Simple Clean Filter Chips: "All Reminders" and "Completed"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == ReminderFilter.ALL,
                    onClick = { selectedFilter = ReminderFilter.ALL },
                    label = {
                        Text(
                            text = "All Reminders",
                            fontWeight = if (selectedFilter == ReminderFilter.ALL) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = primaryColor.copy(alpha = 0.15f),
                        selectedLabelColor = primaryColor
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                FilterChip(
                    selected = selectedFilter == ReminderFilter.COMPLETED,
                    onClick = { selectedFilter = ReminderFilter.COMPLETED },
                    label = {
                        Text(
                            text = "Completed",
                            fontWeight = if (selectedFilter == ReminderFilter.COMPLETED) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.15f),
                        selectedLabelColor = Color(0xFF10B981)
                    ),
                    shape = RoundedCornerShape(10.dp)
                )
            }

            // Reminders List
            if (allReminders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(primaryColor.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventAvailable,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Text(
                            text = if (selectedFilter == ReminderFilter.ALL) "No Deadlines Found" else "No Completed Reminders",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Documents added to IntelliSpace are analyzed automatically for deadlines, assignment dates, and exams.",
                            fontSize = 13.sp,
                            color = Color.Gray,
                            lineHeight = 18.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(allReminders, key = { it.id }) { item ->
                        ReminderCard(
                            item = item,
                            onToggleComplete = {
                                dbHelper.toggleReminderCompleted(item.id)
                                if (!item.isCompleted) {
                                    SmartReminderManager.cancelReminderAlarms(context, item.id)
                                } else {
                                    SmartReminderManager.scheduleReminderAlarms(context, item)
                                }
                                refreshTrigger++
                            },
                            onViewDocument = {
                                onOpenFile(item.documentName, item.fileUri, item.filePath)
                            },
                            onEdit = { editingItem = item },
                            onDelete = { deletingItem = item },
                            onReview = { reviewingItem = item }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderCard(
    item: SmartDeadlineItem,
    onToggleComplete: () -> Unit,
    onViewDocument: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReview: () -> Unit
) {
    val categoryColor = when (item.category) {
        DeadlineCategory.ASSIGNMENT -> Color(0xFF6366F1)
        DeadlineCategory.PROJECT -> Color(0xFF8B5CF6)
        DeadlineCategory.SUBMISSION -> Color(0xFF3B82F6)
        DeadlineCategory.EXAM -> Color(0xFFEC4899)
        DeadlineCategory.REGISTRATION -> Color(0xFFF59E0B)
        DeadlineCategory.PAYMENT -> Color(0xFF10B981)
        DeadlineCategory.EXPIRY -> Color(0xFFEF4444)
        DeadlineCategory.EVENT -> Color(0xFF06B6D4)
        DeadlineCategory.MEETING -> Color(0xFF14B8A6)
        DeadlineCategory.OTHER -> Color(0xFF6B7280)
    }

    val statusColor = when {
        item.isCompleted -> Color(0xFF10B981)
        item.status == ReminderStatus.PENDING_REVIEW -> Color(0xFFF59E0B)
        item.isOverdue -> Color(0xFFEF4444)
        item.isToday -> Color(0xFFEF4444)
        item.isTomorrow -> Color(0xFFF59E0B)
        else -> Color(0xFF55A9AF)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Row: Type Badge (AI / Manual), Category Pill, & Reminder Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Type Badge (AI or Manual)
                    val isAi = item.reminderType == ReminderType.AI
                    val typeBadgeColor = if (isAi) Color(0xFF6366F1) else Color(0xFF55A9AF)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(typeBadgeColor.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (isAi) Icons.Default.AutoAwesome else Icons.Default.EditCalendar,
                                contentDescription = null,
                                tint = typeBadgeColor,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = item.typeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = typeBadgeColor
                            )
                        }
                    }

                    // Category Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(categoryColor.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = item.category.title.substringBefore(" "),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = categoryColor
                        )
                    }
                }

                // Reminder Status
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = item.statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            // Reminder Title / Purpose
            Text(
                text = item.purpose,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Document Name Row (Clickable to open file)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                    .clickable { onViewDocument() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = Color(0xFF55A9AF),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = item.documentName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "View",
                        fontSize = 12.sp,
                        color = Color(0xFF55A9AF),
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = Color(0xFF55A9AF),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Essential Info: Detected Deadline Date
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Deadline Date: ",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
                Text(
                    text = item.formattedDeadlineDate,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    text = "(${item.formattedRemainingTime})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }

            // Essential Info: Reminder Notification Time
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Notification: ",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
                Text(
                    text = item.formattedNotificationScheduleText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                )
            }

            // Snippet context (if available)
            if (item.snippet.isNotBlank()) {
                Text(
                    text = "\"${item.snippet}\"",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // AI Review prompt if pending
            if (item.status == ReminderStatus.PENDING_REVIEW) {
                Button(
                    onClick = onReview,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Review AI Suggestion", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), thickness = 0.8.dp)

            // Essential Actions: Mark Complete, Edit Reminder, Delete Reminder
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Complete Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onToggleComplete() }
                ) {
                    Icon(
                        imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = "Toggle Complete",
                        tint = if (item.isCompleted) Color(0xFF10B981) else Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (item.isCompleted) "Completed" else "Mark Done",
                        fontSize = 12.sp,
                        color = if (item.isCompleted) Color(0xFF10B981) else Color.Gray,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Action buttons: Edit and Delete
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!item.isCompleted) {
                        TextButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditCalendar,
                                contentDescription = "Edit",
                                tint = Color(0xFF55A9AF),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit", fontSize = 12.sp, color = Color(0xFF55A9AF), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", fontSize = 12.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
