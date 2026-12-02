package com.simats.intellifile.ui.reminders

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.LocalFileManager
import com.simats.intellifile.data.manager.SmartDeadlineDetector
import com.simats.intellifile.data.manager.SmartReminderManager
import com.simats.intellifile.data.model.*
import com.simats.intellifile.data.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

private val DuskyAqua = Color(0xFF55A9AF)
private val DeepTeal = Color(0xFF358389)
private val SoftAquaTop = Color(0xFFE5F6F7)
private val SoftAquaMid = Color(0xFFF3FAFA)
private val AquaBorder = Color(0xFFC3E5E7)
private val DarkTealText = Color(0xFF183A3C)
private val MutedTealText = Color(0xFF537779)
private val VioletAccent = Color(0xFF7D74C9)
private val CompletedGreen = Color(0xFF10B981)
private val CompletedDarkGreen = Color(0xFF059669)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderDashboardScreen(
    onBackClick: () -> Unit,
    onOpenFile: (String, String, String) -> Unit, // (fileName, uriString, filePath)
    initialFilter: ReminderFilter = ReminderFilter.ALL
) {
    BackHandler(onBack = onBackClick)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dbHelper = remember { LocalFileDatabaseHelper.getInstance(context) }

    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var allReminders by remember { mutableStateOf<List<SmartDeadlineItem>>(emptyList()) }
    var activeCount by remember { mutableIntStateOf(0) }
    var completedCount by remember { mutableIntStateOf(0) }
    var isScanningAi by remember { mutableStateOf(false) }

    var reviewingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }
    var editingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }
    var deletingItem by remember { mutableStateOf<SmartDeadlineItem?>(null) }

    // Load data from SQLite
    LaunchedEffect(refreshTrigger, selectedFilter) {
        withContext(Dispatchers.IO) {
            val currentList = dbHelper.getAllSmartReminders(selectedFilter)
            val allActive = dbHelper.getAllSmartReminders(ReminderFilter.ALL)
            val allComp = dbHelper.getAllSmartReminders(ReminderFilter.COMPLETED)
            withContext(Dispatchers.Main) {
                allReminders = currentList
                activeCount = allActive.size
                completedCount = allComp.size
            }
        }
    }

    // Document picker fallback when IntelliSpace has no documents yet
    val scanPickedDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isScanningAi = true
            scope.launch(Dispatchers.IO) {
                var pickedName = "Document.pdf"
                try {
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx != -1 && cursor.moveToFirst()) {
                            pickedName = cursor.getString(idx) ?: pickedName
                        }
                    }
                } catch (_: Exception) {}

                val detected = SmartDeadlineDetector.analyzeDocument(
                    context = context,
                    uriString = uri.toString(),
                    filePath = "",
                    fileName = pickedName,
                    vaultDocId = null
                )
                var addedCount = 0
                for (item in detected) {
                    val insertedId = dbHelper.insertSmartReminder(item)
                    if (insertedId > 0L) {
                        val saved = item.copy(id = insertedId)
                        if (saved.confidence == ConfidenceLevel.HIGH && saved.status == ReminderStatus.ACCEPTED) {
                            SmartReminderManager.scheduleReminderAlarms(context, saved)
                        }
                        addedCount++
                    }
                }
                withContext(Dispatchers.Main) {
                    isScanningAi = false
                    refreshTrigger++
                    if (addedCount > 0) {
                        Toast.makeText(context, "AI detected $addedCount deadline(s) in $pickedName!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No explicit deadlines found in $pickedName.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun triggerExistingAiScanWorkflow() {
        if (isScanningAi) return
        isScanningAi = true
        scope.launch(Dispatchers.IO) {
            var scannedDocs = 0
            var totalDetected = 0
            var vaultEmpty = false
            try {
                val docRepo = DocumentRepository(context)
                val vaultDocs = docRepo.getDocuments().getOrElse {
                    DocumentRepository.getCachedVaultDocs(context)
                }
                vaultEmpty = vaultDocs.isEmpty()

                if (vaultDocs.isNotEmpty()) {
                    val deviceFiles = LocalFileManager.getDeviceFiles(context)
                    for (doc in vaultDocs) {
                        scannedDocs++
                        val (uriStr, filePath) = LocalFileManager.resolveVaultDocumentAccess(
                            context = context,
                            doc = doc,
                            deviceFiles = deviceFiles
                        )
                        val detected = SmartReminderManager.analyzeAndScheduleIntelliSpaceDocument(
                            context = context,
                            uriString = uriStr,
                            filePath = filePath,
                            fileName = doc.title,
                            vaultDocId = doc.id
                        )
                        totalDetected += detected.size
                    }
                }
            } catch (_: Exception) {}

            withContext(Dispatchers.Main) {
                isScanningAi = false
                refreshTrigger++
                when {
                    totalDetected > 0 -> {
                        Toast.makeText(
                            context,
                            "Smart AI detected $totalDetected deadline(s)!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    vaultEmpty -> {
                        Toast.makeText(
                            context,
                            "Select a document to scan with AI for deadlines",
                            Toast.LENGTH_SHORT
                        ).show()
                        scanPickedDocLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "application/msword",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "application/vnd.ms-powerpoint",
                                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                "application/vnd.ms-excel",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "text/plain",
                                "text/csv"
                            )
                        )
                    }
                    else -> {
                        Toast.makeText(
                            context,
                            "Scanned $scannedDocs IntelliSpace document(s). No new deadlines found.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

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
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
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
                    Text("Cancel", color = MutedTealText)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SoftAquaTop, SoftAquaMid, Color.White)
                )
            )
    ) {
        // Subtle Decorative Aqua Waves at the Bottom
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height

            val backWave = Path().apply {
                moveTo(0f, h * 0.45f)
                cubicTo(w * 0.28f, h * 0.15f, w * 0.65f, h * 0.78f, w, h * 0.35f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = backWave,
                color = DuskyAqua.copy(alpha = 0.08f)
            )

            val frontWave = Path().apply {
                moveTo(0f, h * 0.68f)
                cubicTo(w * 0.35f, h * 0.92f, w * 0.70f, h * 0.40f, w, h * 0.62f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = frontWave,
                color = DuskyAqua.copy(alpha = 0.12f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // 1. Common Decorative Header for Both Screens
            SmartRemindersHeader(
                onBackClick = onBackClick,
                onRefreshClick = { refreshTrigger++ }
            )

            // 2. Two Rounded Tabs: All Reminders & Completed
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReminderTabPill(
                    title = "All Reminders",
                    count = activeCount,
                    isSelected = selectedFilter == ReminderFilter.ALL,
                    onClick = { selectedFilter = ReminderFilter.ALL },
                    modifier = Modifier.weight(1f)
                )

                ReminderTabPill(
                    title = "Completed",
                    count = completedCount,
                    isSelected = selectedFilter == ReminderFilter.COMPLETED,
                    onClick = { selectedFilter = ReminderFilter.COMPLETED },
                    modifier = Modifier.weight(1f)
                )
            }

            // 3. Dynamic Tab Content with Smooth Transition
            AnimatedContent(
                targetState = Pair(selectedFilter, allReminders),
                transitionSpec = {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(160))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "reminders_tab_content"
            ) { (currentFilter, remindersList) ->
                if (remindersList.isEmpty()) {
                    if (currentFilter == ReminderFilter.ALL) {
                        AllRemindersEmptyState(
                            isScanning = isScanningAi,
                            onScanWithAiClick = { triggerExistingAiScanWorkflow() }
                        )
                    } else {
                        CompletedRemindersEmptyState()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(remindersList, key = { _, it -> it.id }) { _, item ->
                            CreativeReminderCard(
                                item = item,
                                onToggleComplete = {
                                    dbHelper.toggleReminderCompleted(item.id)
                                    if (!item.isCompleted) {
                                        SmartReminderManager.cancelReminderAlarms(context, item.id)
                                        Toast.makeText(context, "Moved to Completed", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val reactivated = item.copy(
                                            isCompleted = false,
                                            status = ReminderStatus.ACCEPTED
                                        )
                                        SmartReminderManager.scheduleReminderAlarms(context, reactivated)
                                        Toast.makeText(context, "Moved back to All Reminders", Toast.LENGTH_SHORT).show()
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
}

@Composable
private fun SmartRemindersHeader(
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    var headerEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { headerEntered = true }

    Surface(
        shape = RoundedCornerShape(bottomStart = 26.dp, bottomEnd = 26.dp),
        color = Color.Transparent,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFFD6EFF1), Color(0xFFEDF9F9), Color.White)
                    )
                )
                .statusBarsPadding()
        ) {
            // Subtle aqua decorative circles
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = DuskyAqua.copy(alpha = 0.10f),
                    radius = size.height * 0.65f,
                    center = Offset(size.width * 0.90f, size.height * 0.25f)
                )
                drawCircle(
                    color = DuskyAqua.copy(alpha = 0.07f),
                    radius = size.height * 0.42f,
                    center = Offset(size.width * 0.12f, size.height * 0.85f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Back Navigation Icon
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(2.dp, CircleShape, ambientColor = DuskyAqua.copy(alpha = 0.2f))
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.dp, AquaBorder, CircleShape)
                            .clickable { onBackClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = DarkTealText,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Smart AI Reminders",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkTealText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Document Deadlines & Notifications",
                            fontSize = 12.sp,
                            color = MutedTealText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Small Calendar & Bell Illustration
                    AnimatedVisibility(
                        visible = headerEntered,
                        enter = fadeIn(tween(350)) + scaleIn(initialScale = 0.85f, animationSpec = tween(350))
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .shadow(2.dp, RoundedCornerShape(11.dp))
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color.White)
                                    .border(1.dp, AquaBorder, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = DuskyAqua,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(listOf(DuskyAqua, DeepTeal))
                                    )
                                    .border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }

                    // Refresh Button
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(2.dp, CircleShape, ambientColor = DuskyAqua.copy(alpha = 0.2f))
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.dp, AquaBorder, CircleShape)
                            .clickable { onRefreshClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh",
                            tint = DuskyAqua,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderTabPill(
    title: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val textColor by animateColorAsState(
        targetValue = if (isSelected) Color.White else DeepTeal,
        animationSpec = tween(220),
        label = "tab_text_color"
    )
    val badgeBgColor by animateColorAsState(
        targetValue = if (isSelected) Color.White.copy(alpha = 0.24f) else DuskyAqua.copy(alpha = 0.14f),
        animationSpec = tween(220),
        label = "tab_badge_bg"
    )

    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(100),
        label = "tab_press_scale"
    )

    val bgModifier = if (isSelected) {
        Modifier
            .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = DuskyAqua.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(listOf(DuskyAqua, DeepTeal))
            )
    } else {
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.9f))
            .border(1.2.dp, AquaBorder, RoundedCornerShape(16.dp))
    }

    Box(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .then(bgModifier)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = if (isSelected) Color.White else DuskyAqua)
            ) { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBgColor)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        }
    }
}

@Composable
private fun CreativeReminderCard(
    item: SmartDeadlineItem,
    onToggleComplete: () -> Unit,
    onViewDocument: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onReview: () -> Unit
) {
    val categoryColor = when (item.category) {
        DeadlineCategory.ASSIGNMENT -> Color(0xFF4F46E5)
        DeadlineCategory.PROJECT -> VioletAccent
        DeadlineCategory.SUBMISSION -> Color(0xFF0284C7)
        DeadlineCategory.EXAM -> Color(0xFFDB2777)
        DeadlineCategory.REGISTRATION -> Color(0xFFD97706)
        DeadlineCategory.PAYMENT -> Color(0xFF059669)
        DeadlineCategory.EXPIRY -> Color(0xFFDC2626)
        DeadlineCategory.EVENT -> Color(0xFF0891B2)
        DeadlineCategory.MEETING -> Color(0xFF0D9488)
        DeadlineCategory.OTHER -> MutedTealText
    }

    val statusColor = when {
        item.isCompleted -> CompletedGreen
        item.status == ReminderStatus.PENDING_REVIEW -> Color(0xFFD97706)
        item.isOverdue -> Color(0xFFEF4444)
        item.isToday -> Color(0xFFEF4444)
        item.isTomorrow -> Color(0xFFF59E0B)
        else -> DuskyAqua
    }

    val docIconRes = remember(item.documentName) {
        LocalFileManager.getFileIconResId(item.documentName)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = 1.2.dp,
            color = if (item.isCompleted) DuskyAqua.copy(alpha = 0.5f) else AquaBorder
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Optional subtle green completion corner accent for completed cards
            if (item.isCompleted) {
                Canvas(
                    modifier = Modifier
                        .size(46.dp)
                        .align(Alignment.TopEnd)
                ) {
                    val path = Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(0f, 0f)
                        lineTo(size.width, size.height)
                        close()
                    }
                    drawPath(path = path, color = CompletedGreen.copy(alpha = 0.14f))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                // TOP SECTION: Manual/AI Badge, Category Badge, Status Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val isAi = item.reminderType == ReminderType.AI
                        val typeBg = if (isAi) VioletAccent.copy(alpha = 0.12f) else DuskyAqua.copy(alpha = 0.13f)
                        val typeColor = if (isAi) VioletAccent else DeepTeal

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(typeBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAi) Icons.Default.AutoAwesome else Icons.Default.EditCalendar,
                                    contentDescription = null,
                                    tint = typeColor,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = item.typeLabel,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = typeColor
                                )
                            }
                        }

                        // Category Badge (e.g., Assignment)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(categoryColor.copy(alpha = 0.11f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = item.category.title.substringBefore(" "),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = categoryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Status Badge (Completed / Active / Due Today / etc.)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(statusColor.copy(alpha = 0.13f))
                            .border(0.8.dp, statusColor.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (item.isCompleted) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = item.statusLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                    }
                }

                // MIDDLE SECTION: Reminder Title
                Text(
                    text = item.purpose,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkTealText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Linked Document Card Row with Format Icon & View Action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFEEF8F8), Color(0xFFF6FCFC))
                            )
                        )
                        .border(1.dp, AquaBorder.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        .clickable { onViewDocument() }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(0.8.dp, AquaBorder, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = docIconRes),
                                contentDescription = "Document Format",
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }

                        Text(
                            text = item.documentName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkTealText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .border(0.8.dp, AquaBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "View",
                            fontSize = 11.5.sp,
                            color = DeepTeal,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "View Document",
                            tint = DeepTeal,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Actual Deadline Date & Completed / Countdown Indicator
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = DuskyAqua,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Deadline:",
                            fontSize = 12.sp,
                            color = MutedTealText
                        )
                        Text(
                            text = item.formattedDeadlineDate,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkTealText,
                            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(statusColor.copy(alpha = 0.1f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.formattedRemainingTime,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                maxLines = 1
                            )
                        }
                    }

                    // Actual Notification Time / Schedule
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = DuskyAqua,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Notification:",
                            fontSize = 12.sp,
                            color = MutedTealText
                        )
                        Text(
                            text = item.formattedNotificationScheduleText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkTealText.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Optional context snippet or description
                val detailNote = item.description.ifBlank { item.snippet }
                if (detailNote.isNotBlank()) {
                    Text(
                        text = if (item.description.isNotBlank()) detailNote else "\"$detailNote\"",
                        fontSize = 11.5.sp,
                        color = MutedTealText,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // AI Review prompt if pending
                if (item.status == ReminderStatus.PENDING_REVIEW && !item.isCompleted) {
                    Button(
                        onClick = onReview,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Review AI Suggestion", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = AquaBorder.copy(alpha = 0.65f), thickness = 1.dp)

                // BOTTOM SECTION: Green Completed Status / Mark Done Toggle & Red Delete Action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Complete / Completed Status Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (item.isCompleted) CompletedGreen.copy(alpha = 0.1f)
                                else Color(0xFFF3FAFA)
                            )
                            .clickable { onToggleComplete() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = "Toggle Complete",
                            tint = if (item.isCompleted) CompletedDarkGreen else MutedTealText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (item.isCompleted) "Completed" else "Mark Done",
                            fontSize = 12.sp,
                            color = if (item.isCompleted) CompletedDarkGreen else DarkTealText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Edit (active only) and Delete Actions
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!item.isCompleted) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DuskyAqua.copy(alpha = 0.1f))
                                    .clickable { onEdit() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EditCalendar,
                                    contentDescription = "Edit",
                                    tint = DeepTeal,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Edit",
                                    fontSize = 12.sp,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFEF4444).copy(alpha = 0.09f))
                                .clickable { onDelete() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete",
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Delete",
                                fontSize = 12.sp,
                                color = Color(0xFFDC2626),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllRemindersEmptyState(
    isScanning: Boolean,
    onScanWithAiClick: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Large Creative Calendar + Checkmark / Document-Search Illustration
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(420)) + scaleIn(
                initialScale = 0.85f,
                animationSpec = tween(420, easing = FastOutSlowInEasing)
            )
        ) {
            Box(
                modifier = Modifier.size(156.dp),
                contentAlignment = Alignment.Center
            ) {
                // Soft concentric aqua glow circles
                Box(
                    modifier = Modifier
                        .size(152.dp)
                        .clip(CircleShape)
                        .background(DuskyAqua.copy(alpha = 0.09f))
                )
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(DuskyAqua.copy(alpha = 0.14f))
                )

                // Stylized Calendar Card Illustration
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, AquaBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
                    modifier = Modifier.size(width = 96.dp, height = 96.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Top calendar aqua bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(
                                    Brush.horizontalGradient(listOf(DuskyAqua, DeepTeal))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.85f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.85f))
                                )
                            }
                        }

                        // Calendar body grid dots + checkmark visual
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(3) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xFFE6F4F5))
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFFE6F4F5))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(DuskyAqua.copy(alpha = 0.35f))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFFE6F4F5))
                                )
                            }
                        }
                    }
                }

                // Overlapping Document-Search / Checkmark Badge
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 14.dp)
                        .size(44.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(DuskyAqua, VioletAccent))
                        )
                        .border(2.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Small sparkle accent top-left
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 18.dp, top = 16.dp)
                        .size(26.dp)
                        .shadow(2.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, AquaBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = VioletAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "No Deadlines Found",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = DarkTealText,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Documents added to IntelliSpace are analyzed automatically for deadlines, assignment dates, and exams.",
            fontSize = 13.5.sp,
            color = MutedTealText,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(26.dp))

        // Prominent Pill Button: Scan Document with AI
        val scanInteraction = remember { MutableInteractionSource() }
        val isPressed by scanInteraction.collectIsPressedAsState()
        val btnScale by animateFloatAsState(
            targetValue = if (isPressed) 0.97f else 1f,
            animationSpec = tween(110),
            label = "empty_scan_btn_scale"
        )

        Box(
            modifier = Modifier
                .graphicsLayer(scaleX = btnScale, scaleY = btnScale)
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(50),
                    ambientColor = DuskyAqua.copy(alpha = 0.35f),
                    spotColor = VioletAccent.copy(alpha = 0.30f)
                )
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(DuskyAqua, Color(0xFF6B99C3), VioletAccent)
                    )
                )
                .clickable(
                    interactionSource = scanInteraction,
                    indication = ripple(color = Color.White),
                    enabled = !isScanning
                ) { onScanWithAiClick() }
                .padding(horizontal = 24.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Scanning Documents...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Scan Document with AI",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletedRemindersEmptyState() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(420)) + scaleIn(
                initialScale = 0.85f,
                animationSpec = tween(420, easing = FastOutSlowInEasing)
            )
        ) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(132.dp)
                        .clip(CircleShape)
                        .background(CompletedGreen.copy(alpha = 0.08f))
                )
                Box(
                    modifier = Modifier
                        .size(98.dp)
                        .clip(CircleShape)
                        .background(DuskyAqua.copy(alpha = 0.13f))
                )
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(4.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .border(1.5.dp, AquaBorder, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.TaskAlt,
                        contentDescription = null,
                        tint = CompletedGreen,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "No Completed Reminders",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = DarkTealText,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Deadlines you mark as completed will appear here until you choose to remove them.",
            fontSize = 13.5.sp,
            color = MutedTealText,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
    }
}
