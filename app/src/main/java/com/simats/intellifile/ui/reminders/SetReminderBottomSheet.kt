package com.simats.intellifile.ui.reminders

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.simats.intellifile.data.manager.NotificationHelper
import com.simats.intellifile.data.manager.SmartDeadlineDetector
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.DeadlineCategory
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.ReminderType
import com.simats.intellifile.data.model.SmartDeadlineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetReminderBottomSheet(
    fileName: String,
    filePath: String = "",
    fileUriString: String = "",
    vaultDocId: Int? = null,
    isVaultSynced: Boolean = false,
    existingReminder: SmartDeadlineItem? = null,
    onDismiss: () -> Unit,
    onSaveReminder: (SmartDeadlineItem) -> Unit,
    onDeleteReminder: (Long) -> Unit = {},
    onToggleComplete: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dbHelper = remember { LocalFileDatabaseHelper.getInstance(context) }
    val primaryColor = Color(0xFF55A9AF)

    // Form fields
    var title by remember { mutableStateOf(existingReminder?.purpose ?: "") }
    var description by remember { mutableStateOf(existingReminder?.description ?: "") }
    var selectedCategory by remember { mutableStateOf(existingReminder?.category ?: DeadlineCategory.OTHER) }

    // Initial date defaults to existing or 7 days from now
    val defaultTargetCal = remember {
        Calendar.getInstance().apply {
            if (existingReminder != null && existingReminder.detectedDateMillis > 0) {
                timeInMillis = existingReminder.detectedDateMillis
            } else {
                add(Calendar.DAY_OF_YEAR, 7)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
            }
        }
    }

    var deadlineMillis by remember { mutableLongStateOf(defaultTargetCal.timeInMillis) }
    val initialTimeCal = remember(existingReminder) {
        Calendar.getInstance().apply {
            if (existingReminder != null && existingReminder.remindAtMillis > 0) {
                timeInMillis = existingReminder.remindAtMillis
            } else {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
            }
        }
    }
    var reminderHour by remember { mutableIntStateOf(initialTimeCal.get(Calendar.HOUR_OF_DAY)) }
    var reminderMinute by remember { mutableIntStateOf(initialTimeCal.get(Calendar.MINUTE)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showCategoryDropdown by remember { mutableStateOf(false) }
    var isAnalyzingWithAi by remember { mutableStateOf(false) }
    var aiSuggestedItems by remember { mutableStateOf<List<SmartDeadlineItem>>(emptyList()) }
    var selectedSuggestionIndex by remember { mutableIntStateOf(0) }
    var aiSuggestedItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }

    fun applyAiSuggestion(item: SmartDeadlineItem, toastMsg: String? = null) {
        title = item.purpose
        selectedCategory = item.category
        deadlineMillis = item.detectedDateMillis
        if (item.remindAtMillis > 0L) {
            val timeCal = Calendar.getInstance().apply {
                timeInMillis = item.remindAtMillis
            }
            reminderHour = timeCal.get(Calendar.HOUR_OF_DAY)
            reminderMinute = timeCal.get(Calendar.MINUTE)
        }
        val autoDesc = when {
            item.description.isNotBlank() -> item.description
            item.snippet.isNotBlank() -> "Scanned from ${item.pageOrSlide}: \"${item.snippet}\""
            else -> ""
        }
        if (autoDesc.isNotBlank()) {
            description = autoDesc
        }
        if (!toastMsg.isNullOrBlank()) {
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }
    }

    fun runAiDocumentScan() {
        if (isAnalyzingWithAi) return
        isAnalyzingWithAi = true
        scope.launch {
            val items = withContext(Dispatchers.IO) {
                SmartDeadlineDetector.analyzeDocument(
                    context = context,
                    uriString = fileUriString,
                    filePath = filePath,
                    fileName = fileName,
                    vaultDocId = vaultDocId
                )
            }
            isAnalyzingWithAi = false
            if (items.isNotEmpty()) {
                aiSuggestedItems = items
                selectedSuggestionIndex = 0
                val topItem = items.first()
                aiSuggestedItem = topItem
                applyAiSuggestion(topItem, "AI filled details: ${topItem.purpose}")
            } else {
                Toast.makeText(
                    context,
                    "No explicit deadlines found in document. You can set one manually below.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Check if an AI deadline was already detected in database for this document
    LaunchedEffect(fileName, vaultDocId) {
        val existingDbReminders = withContext(Dispatchers.IO) {
            dbHelper.getRemindersForFile(filePath.ifBlank { fileUriString }, fileName, vaultDocId)
        }
        val withSnippets = existingDbReminders.filter { it.snippet.isNotBlank() }
        val firstWithSnippet = withSnippets.firstOrNull()
        if (firstWithSnippet != null && existingReminder == null) {
            aiSuggestedItems = withSnippets
            selectedSuggestionIndex = 0
            aiSuggestedItem = firstWithSnippet
            if (title.isBlank()) {
                applyAiSuggestion(firstWithSnippet)
            }
        }
    }

    val sdfDate = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    val formattedDeadline = remember(deadlineMillis) { sdfDate.format(Date(deadlineMillis)) }

    val formattedReminderTime = remember(reminderHour, reminderMinute) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, reminderHour)
            set(Calendar.MINUTE, reminderMinute)
        }
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    // Days remaining computation
    val daysRemaining = remember(deadlineMillis) {
        val now = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val target = Calendar.getInstance().apply {
            timeInMillis = deadlineMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        ((target - now) / (24L * 60L * 60L * 1000L)).toInt()
    }

    val remainingLabel = remember(daysRemaining) {
        when {
            daysRemaining < 0 -> "Overdue by ${-daysRemaining} ${if (-daysRemaining == 1) "day" else "days"}"
            daysRemaining == 0 -> "Due Today"
            daysRemaining == 1 -> "Due Tomorrow"
            else -> "Due in $daysRemaining days"
        }
    }

    // Date Picker Dialog
    if (showDatePicker) {
        val localCal = Calendar.getInstance().apply { timeInMillis = deadlineMillis }
        val utcInitMillis = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH), localCal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        }.timeInMillis

        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = utcInitMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtcMillis ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtcMillis
                            }
                            val cal = Calendar.getInstance().apply {
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                                set(Calendar.HOUR_OF_DAY, 23)
                                set(Calendar.MINUTE, 59)
                                set(Calendar.SECOND, 59)
                                set(Calendar.MILLISECOND, 999)
                            }
                            deadlineMillis = cal.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Confirm", color = primaryColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(primaryColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (existingReminder != null) Icons.Default.EditCalendar else Icons.Default.AddAlert,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (existingReminder != null) "Edit Reminder" else "Set Document Reminder",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Smart Notifications & Milestone Alerts",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }

                if (existingReminder != null) {
                    IconButton(
                        onClick = {
                            onDeleteReminder(existingReminder.id)
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFFEF4444)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Linked Document Card (Always linked to selected file)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isVaultSynced) "Linked IntelliSpace Vault Document" else "Linked Device Document",
                            fontSize = 11.sp,
                            color = if (isVaultSynced) Color(0xFF2563EB) else Color.Gray
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(primaryColor.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Linked",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor
                        )
                    }
                }
            }

            // AI Smart Detection Section (Available for both IntelliSpace and Device documents)
            if (aiSuggestedItem != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF55A9AF).copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, Color(0xFF55A9AF).copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (aiSuggestedItems.size > 1) {
                                        "AI Detected (${selectedSuggestionIndex + 1}/${aiSuggestedItems.size})"
                                    } else {
                                        "AI Detected Deadline"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryColor
                                )
                            }
                            Text(
                                text = aiSuggestedItem!!.confidence.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (aiSuggestedItem!!.confidence == ConfidenceLevel.HIGH) Color(0xFF10B981) else Color(0xFFF59E0B)
                            )
                        }

                        Text(
                            text = "${aiSuggestedItem!!.purpose} • ${aiSuggestedItem!!.formattedDeadlineDate} • ${aiSuggestedItem!!.formattedReminderTime}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (aiSuggestedItem!!.snippet.isNotBlank()) {
                            Text(
                                text = "\"${aiSuggestedItem!!.snippet}\"",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = { runAiDocumentScan() },
                                    enabled = !isAnalyzingWithAi,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    if (isAnalyzingWithAi) {
                                        CircularProgressIndicator(modifier = Modifier.size(12.dp), color = primaryColor, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Scanning...", fontSize = 11.sp, color = primaryColor)
                                    } else {
                                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = primaryColor, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Re-scan", fontSize = 11.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                if (aiSuggestedItems.size > 1) {
                                    TextButton(
                                        onClick = {
                                            val nextIdx = (selectedSuggestionIndex + 1) % aiSuggestedItems.size
                                            selectedSuggestionIndex = nextIdx
                                            val nextItem = aiSuggestedItems[nextIdx]
                                            aiSuggestedItem = nextItem
                                            applyAiSuggestion(nextItem, "Switched to: ${nextItem.purpose}")
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Next Date", fontSize = 11.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    applyAiSuggestion(aiSuggestedItem!!, "Applied AI suggested deadline")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Use Suggestion", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                // Offer AI Scan for Deadlines on any document
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { runAiDocumentScan() },
                    enabled = !isAnalyzingWithAi,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    if (isAnalyzingWithAi) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = primaryColor, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scanning document with AI...", fontSize = 12.sp, color = primaryColor)
                    } else {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = primaryColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Scan Document with AI for Deadlines", fontSize = 12.sp, color = primaryColor, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Reminder Title Input
            Text(
                text = "Reminder Title *",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("e.g. Assignment Submission, Project Due Date") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primaryColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Category & Date Pickers Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Category Dropdown
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Category",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box {
                        OutlinedCard(
                            onClick = { showCategoryDropdown = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = selectedCategory.title.substringBefore(" "),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(imageVector = Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }

                        DropdownMenu(
                            expanded = showCategoryDropdown,
                            onDismissRequest = { showCategoryDropdown = false }
                        ) {
                            DeadlineCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.title, fontSize = 13.sp) },
                                    onClick = {
                                        selectedCategory = cat
                                        showCategoryDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Deadline Date Picker
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deadline Date *",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedCard(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formattedDeadline,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Time Picker & Relative Status Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Time Picker
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notification Time",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedCard(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    reminderHour = h
                                    reminderMinute = m
                                },
                                reminderHour,
                                reminderMinute,
                                false
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formattedReminderTime,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Relative Badge
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Countdown",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val badgeColor = when {
                        daysRemaining < 0 -> Color(0xFFEF4444)
                        daysRemaining == 0 -> Color(0xFFEF4444)
                        daysRemaining == 1 -> Color(0xFFF59E0B)
                        else -> Color(0xFF55A9AF)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeColor.copy(alpha = 0.12f))
                            .padding(horizontal = 12.dp, vertical = 13.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = remainingLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Notification Schedule Info Card (Exact Single Notification Rule for Manual Reminders)
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = primaryColor.copy(alpha = 0.08f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Notification Schedule",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "One notification will be sent on $formattedDeadline at $formattedReminderTime.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Optional Description / Notes
            Text(
                text = "Notes / Description (Optional)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = { Text("e.g. Upload PDF report to classroom portal...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primaryColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", fontSize = 14.sp)
                }

                Button(
                    onClick = {
                        val finalTitle = title.ifBlank { "Document Deadline" }
                        val remindCal = Calendar.getInstance().apply {
                            timeInMillis = deadlineMillis
                            set(Calendar.HOUR_OF_DAY, reminderHour)
                            set(Calendar.MINUTE, reminderMinute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }

                        val itemToSave = (existingReminder ?: SmartDeadlineItem(
                            vaultDocId = vaultDocId,
                            documentName = fileName,
                            filePath = filePath,
                            fileUri = fileUriString,
                            detectedDateMillis = deadlineMillis,
                            detectedDateStr = formattedDeadline,
                            purpose = finalTitle,
                            category = selectedCategory,
                            status = ReminderStatus.ACCEPTED,
                            reminderType = ReminderType.MANUAL,
                            remindAtMillis = remindCal.timeInMillis,
                            description = description,
                            notificationSchedule = "MANUAL"
                        )).copy(
                            purpose = finalTitle,
                            category = selectedCategory,
                            detectedDateMillis = deadlineMillis,
                            detectedDateStr = formattedDeadline,
                            remindAtMillis = remindCal.timeInMillis,
                            description = description,
                            reminderType = ReminderType.MANUAL,
                            notificationSchedule = "MANUAL",
                            status = ReminderStatus.ACCEPTED,
                            isCompleted = false
                        )

                        onSaveReminder(itemToSave)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.5f),
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Icon(
                        imageVector = Icons.Default.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (existingReminder != null) "Update Reminder" else "Save Reminder",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
