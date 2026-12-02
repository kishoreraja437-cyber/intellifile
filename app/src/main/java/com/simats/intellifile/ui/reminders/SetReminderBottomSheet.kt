package com.simats.intellifile.ui.reminders

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.LocalFileManager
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

private val DuskyAqua = Color(0xFF55A9AF)
private val DeepTeal = Color(0xFF36848A)
private val SoftAquaBg = Color(0xFFF3FAFA)
private val AquaCardTint = Color(0xFFEAF7F7)
private val AquaBorder = Color(0xFFC5E6E8)
private val AquaPlaceholder = Color(0xFF55A9AF).copy(alpha = 0.58f)
private val DarkTealText = Color(0xFF183A3C)
private val MutedTealText = Color(0xFF537779)
private val SoftVioletAccent = Color(0xFF7D74C9)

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

    // Gentle entrance state for header illustration
    var headerVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { headerVisible = true }

    // Subtle sparkle animation for AI Scan button
    val sparkleTransition = rememberInfiniteTransition(label = "ai_sparkle")
    val sparkleScale by sparkleTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sparkle_scale"
    )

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

    // Dynamic days remaining computation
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

    // Date Picker Dialog (UTC <-> Local normalized)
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
                    Text("Confirm", color = DuskyAqua, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = MutedTealText)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val fileIconResId = remember(fileName) {
        LocalFileManager.getFileIconResId(fileName)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = DuskyAqua.copy(alpha = 0.35f)
            )
        },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(SoftAquaBg, Color.White, Color.White)
                    )
                )
                .imePadding()
        ) {
            // Scrollable Form Content
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                // 1. Creative Compact Header with Decorative Aqua Background & Illustration
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFE3F5F6), Color(0xFFF4FBFB))
                            )
                        )
                        .border(1.dp, AquaBorder, RoundedCornerShape(20.dp))
                ) {
                    // Subtle aqua decorative circles
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawCircle(
                            color = DuskyAqua.copy(alpha = 0.08f),
                            radius = size.height * 0.65f,
                            center = Offset(size.width * 0.92f, size.height * 0.25f)
                        )
                        drawCircle(
                            color = DuskyAqua.copy(alpha = 0.06f),
                            radius = size.height * 0.42f,
                            center = Offset(size.width * 0.78f, size.height * 0.88f)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.9f))
                                    .border(1.dp, AquaBorder, CircleShape)
                                    .clickable { onDismiss() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = DarkTealText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (existingReminder != null) "Edit Reminder" else "Set Document Reminder",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Smart Notifications & Milestone Alerts",
                                    fontSize = 11.5.sp,
                                    color = MutedTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (existingReminder != null) {
                                IconButton(
                                    onClick = {
                                        onDeleteReminder(existingReminder.id)
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.85f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Calendar & Notification Bell Illustration
                            AnimatedVisibility(
                                visible = headerVisible,
                                enter = fadeIn(tween(350)) + scaleIn(initialScale = 0.86f, animationSpec = tween(350))
                            ) {
                                Box(
                                    modifier = Modifier.size(50.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .shadow(3.dp, RoundedCornerShape(13.dp))
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(Color.White)
                                            .border(1.dp, AquaBorder, RoundedCornerShape(13.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (existingReminder != null) Icons.Default.EditCalendar else Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = DuskyAqua,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(22.dp)
                                            .shadow(2.dp, CircleShape)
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
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. Linked Document Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = DuskyAqua.copy(alpha = 0.15f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(AquaCardTint, Color(0xFFF6FCFC))
                            )
                        )
                        .border(1.dp, AquaBorder, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.White)
                                .border(1.dp, AquaBorder, RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = fileIconResId),
                                contentDescription = "Document Format",
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fileName,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkTealText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isVaultSynced) "Linked IntelliSpace Vault Document" else "Linked Device Document",
                                fontSize = 11.sp,
                                color = if (isVaultSynced) Color(0xFF2563EB) else MutedTealText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(DuskyAqua.copy(alpha = 0.14f))
                                .border(1.dp, DuskyAqua.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(DuskyAqua)
                            )
                            Text(
                                text = "Linked",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepTeal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 3. AI Deadline Scan Button / AI Suggested Card
                if (aiSuggestedItem != null) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, DuskyAqua.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = DuskyAqua.copy(alpha = 0.14f))
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFFE6F6F7), Color(0xFFF2EFFB))
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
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
                                        tint = DuskyAqua,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer(scaleX = sparkleScale, scaleY = sparkleScale)
                                    )
                                    Text(
                                        text = if (aiSuggestedItems.size > 1) {
                                            "AI Detected (${selectedSuggestionIndex + 1}/${aiSuggestedItems.size})"
                                        } else {
                                            "AI Detected Deadline"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal
                                    )
                                }
                                Text(
                                    text = aiSuggestedItem!!.confidence.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (aiSuggestedItem!!.confidence == ConfidenceLevel.HIGH) Color(0xFF0D9488) else Color(0xFFD97706)
                                )
                            }

                            Text(
                                text = "${aiSuggestedItem!!.purpose} • ${aiSuggestedItem!!.formattedDeadlineDate} • ${aiSuggestedItem!!.formattedReminderTime}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkTealText
                            )

                            if (aiSuggestedItem!!.snippet.isNotBlank()) {
                                Text(
                                    text = "\"${aiSuggestedItem!!.snippet}\"",
                                    fontSize = 11.sp,
                                    color = MutedTealText,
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
                                            CircularProgressIndicator(modifier = Modifier.size(12.dp), color = DuskyAqua, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Scanning...", fontSize = 11.sp, color = DeepTeal)
                                        } else {
                                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Re-scan", fontSize = 11.sp, color = DeepTeal, fontWeight = FontWeight.SemiBold)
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
                                            Text("Next Date", fontSize = 11.sp, color = SoftVioletAccent, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        applyAiSuggestion(aiSuggestedItem!!, "Applied AI suggested deadline")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DuskyAqua),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Use Suggestion", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                } else {
                    val scanInteraction = remember { MutableInteractionSource() }
                    val isScanPressed by scanInteraction.collectIsPressedAsState()
                    val scanScale by animateFloatAsState(
                        targetValue = if (isScanPressed) 0.98f else 1f,
                        animationSpec = tween(120),
                        label = "scan_btn_scale"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer(scaleX = scanScale, scaleY = scanScale)
                            .shadow(
                                elevation = 5.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = DuskyAqua.copy(alpha = 0.35f),
                                spotColor = SoftVioletAccent.copy(alpha = 0.25f)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(DuskyAqua, Color(0xFF6A9CC4), SoftVioletAccent)
                                )
                            )
                            .clickable(
                                interactionSource = scanInteraction,
                                indication = ripple(color = Color.White),
                                enabled = !isAnalyzingWithAi
                            ) { runAiDocumentScan() }
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isAnalyzingWithAi) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier
                                                .size(17.dp)
                                                .graphicsLayer(scaleX = sparkleScale, scaleY = sparkleScale)
                                        )
                                    }
                                }

                                Text(
                                    text = if (isAnalyzingWithAi) {
                                        "Scanning document with AI..."
                                    } else {
                                        "Scan Document with AI for Deadlines"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 4. Reminder Title Section (Rounded multiline text input)
                SectionLabel(
                    icon = Icons.Outlined.EditNote,
                    text = "Reminder Title *"
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = {
                        Text(
                            text = "e.g. Assignment Submission, Project Due Date",
                            color = AquaPlaceholder,
                            fontSize = 13.sp
                        )
                    },
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = DarkTealText
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = DuskyAqua,
                        unfocusedBorderColor = AquaBorder,
                        cursorColor = DuskyAqua
                    )
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 5. Category & Deadline Date Two-Column Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Category Selector
                    val categoryStyling = remember(selectedCategory) { getCategoryVisualStyle(selectedCategory) }

                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(
                            icon = categoryStyling.icon,
                            text = "Category"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box {
                            Surface(
                                onClick = { showCategoryDropdown = true },
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                shadowElevation = 1.dp,
                                border = BorderStroke(1.dp, categoryStyling.borderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(categoryStyling.tintColor.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = categoryStyling.icon,
                                                contentDescription = null,
                                                tint = categoryStyling.tintColor,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = selectedCategory.title.substringBefore(" "),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DarkTealText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(categoryStyling.urgencyColor)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = MutedTealText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showCategoryDropdown,
                                onDismissRequest = { showCategoryDropdown = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                DeadlineCategory.entries.forEach { cat ->
                                    val style = getCategoryVisualStyle(cat)
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(style.tintColor.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = style.icon,
                                                    contentDescription = null,
                                                    tint = style.tintColor,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        },
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = cat.title,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (cat == selectedCategory) FontWeight.Bold else FontWeight.Medium,
                                                    color = DarkTealText
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(style.urgencyColor.copy(alpha = 0.12f))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = style.urgencyLabel,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = style.urgencyColor
                                                    )
                                                }
                                            }
                                        },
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
                        SectionLabel(
                            icon = Icons.Default.CalendarToday,
                            text = "Deadline Date *"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            onClick = { showDatePicker = true },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 1.dp,
                            border = BorderStroke(1.dp, AquaBorder),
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
                                    fontWeight = FontWeight.SemiBold,
                                    color = DarkTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Pick Deadline Date",
                                    tint = DuskyAqua,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 6. Notification Time & Countdown Side-by-Side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Notification Time
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(
                            icon = Icons.Outlined.NotificationsActive,
                            text = "Notification Time"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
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
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 1.dp,
                            border = BorderStroke(1.dp, AquaBorder),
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
                                    fontWeight = FontWeight.SemiBold,
                                    color = DarkTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsActive,
                                    contentDescription = "Pick Notification Time",
                                    tint = DuskyAqua,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Dynamic Countdown Card
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel(
                            icon = Icons.Default.HourglassBottom,
                            text = "Countdown"
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val isOverdue = daysRemaining < 0
                        val isUrgentToday = daysRemaining == 0
                        val isTomorrow = daysRemaining == 1

                        val countdownTextColor = when {
                            isOverdue || isUrgentToday -> Color(0xFFDC2626)
                            isTomorrow -> Color(0xFFD97706)
                            else -> DeepTeal
                        }
                        val countdownGradient = when {
                            isOverdue || isUrgentToday -> listOf(Color(0xFFFEE2E2), Color(0xFFFFF5F5))
                            isTomorrow -> listOf(Color(0xFFFEF3C7), Color(0xFFFFFBEB))
                            else -> listOf(Color(0xFFD6F0F2), Color(0xFFEDF9F9))
                        }
                        val countdownBorderColor = when {
                            isOverdue || isUrgentToday -> Color(0xFFFCA5A5)
                            isTomorrow -> Color(0xFFFCD34D)
                            else -> DuskyAqua.copy(alpha = 0.4f)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(countdownGradient))
                                .border(1.dp, countdownBorderColor, RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = remainingLabel,
                                transitionSpec = {
                                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                                },
                                label = "countdown_anim"
                            ) { label ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.HourglassBottom,
                                        contentDescription = null,
                                        tint = countdownTextColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = label,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = countdownTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 7. Notification Schedule Summary Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = DuskyAqua.copy(alpha = 0.16f))
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFE0F4F5), Color(0xFFF4FBFB))
                            )
                        )
                        .border(1.dp, AquaBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .shadow(2.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(1.dp, AquaBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = DuskyAqua,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Notification Schedule",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkTealText
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(DuskyAqua.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "$formattedDeadline • $formattedReminderTime",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "One notification will be sent on $formattedDeadline at $formattedReminderTime.",
                                fontSize = 11.5.sp,
                                color = MutedTealText,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 8. Notes / Description Section
                SectionLabel(
                    icon = Icons.Outlined.Description,
                    text = "Notes / Description (Optional)"
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = {
                        Text(
                            text = "e.g. Upload PDF report to classroom portal...",
                            color = AquaPlaceholder,
                            fontSize = 13.sp
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 13.5.sp,
                        color = DarkTealText,
                        lineHeight = 19.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = DuskyAqua,
                        unfocusedBorderColor = AquaBorder,
                        cursorColor = DuskyAqua
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            // 9. Sticky Responsive Bottom Action Buttons
            Surface(
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = AquaBorder.copy(alpha = 0.6f), thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Cancel Button: White bg, Dusky Aqua outline, Teal text
                        val cancelInteraction = remember { MutableInteractionSource() }
                        val isCancelPressed by cancelInteraction.collectIsPressedAsState()
                        val cancelScale by animateFloatAsState(
                            targetValue = if (isCancelPressed) 0.97f else 1f,
                            animationSpec = tween(110),
                            label = "cancel_scale"
                        )

                        OutlinedButton(
                            onClick = onDismiss,
                            interactionSource = cancelInteraction,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, DuskyAqua),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = DeepTeal
                            ),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer(scaleX = cancelScale, scaleY = cancelScale)
                        ) {
                            Text(
                                text = "Cancel",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepTeal
                            )
                        }

                        // Save Reminder Button: Dusky Aqua / Teal Gradient, White Save Icon, White Bold Text
                        val saveInteraction = remember { MutableInteractionSource() }
                        val isSavePressed by saveInteraction.collectIsPressedAsState()
                        val saveScale by animateFloatAsState(
                            targetValue = if (isSavePressed) 0.97f else 1f,
                            animationSpec = tween(110),
                            label = "save_scale"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1.45f)
                                .graphicsLayer(scaleX = saveScale, scaleY = saveScale)
                                .shadow(
                                    elevation = 4.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    ambientColor = DuskyAqua.copy(alpha = 0.35f)
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(DuskyAqua, DeepTeal)
                                    )
                                )
                                .clickable(
                                    interactionSource = saveInteraction,
                                    indication = ripple(color = Color.White)
                                ) {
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
                                }
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Save,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (existingReminder != null) "Update Reminder" else "Save Reminder",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    icon: ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = DuskyAqua,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MutedTealText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class CategoryVisualStyle(
    val icon: ImageVector,
    val tintColor: Color,
    val borderColor: Color,
    val urgencyLabel: String,
    val urgencyColor: Color
)

private fun getCategoryVisualStyle(category: DeadlineCategory): CategoryVisualStyle {
    return when (category) {
        DeadlineCategory.EXAM -> CategoryVisualStyle(
            icon = Icons.Outlined.School,
            tintColor = Color(0xFFE11D48),
            borderColor = Color(0xFFFDA4AF),
            urgencyLabel = "Important",
            urgencyColor = Color(0xFFDC2626)
        )
        DeadlineCategory.PAYMENT -> CategoryVisualStyle(
            icon = Icons.Outlined.Payments,
            tintColor = Color(0xFFDC2626),
            borderColor = Color(0xFFFCA5A5),
            urgencyLabel = "Important",
            urgencyColor = Color(0xFFDC2626)
        )
        DeadlineCategory.EXPIRY -> CategoryVisualStyle(
            icon = Icons.Outlined.EventBusy,
            tintColor = Color(0xFFD97706),
            borderColor = Color(0xFFFCD34D),
            urgencyLabel = "Important",
            urgencyColor = Color(0xFFDC2626)
        )
        DeadlineCategory.SUBMISSION -> CategoryVisualStyle(
            icon = Icons.Outlined.UploadFile,
            tintColor = Color(0xFF0284C7),
            borderColor = AquaBorder,
            urgencyLabel = "Important",
            urgencyColor = Color(0xFFDC2626)
        )
        DeadlineCategory.ASSIGNMENT -> CategoryVisualStyle(
            icon = Icons.Outlined.Assignment,
            tintColor = DuskyAqua,
            borderColor = AquaBorder,
            urgencyLabel = "Normal",
            urgencyColor = DeepTeal
        )
        DeadlineCategory.PROJECT -> CategoryVisualStyle(
            icon = Icons.Outlined.WorkOutline,
            tintColor = Color(0xFF6366F1),
            borderColor = Color(0xFFC7D2FE),
            urgencyLabel = "Normal",
            urgencyColor = DeepTeal
        )
        DeadlineCategory.REGISTRATION -> CategoryVisualStyle(
            icon = Icons.Outlined.AppRegistration,
            tintColor = Color(0xFF0D9488),
            borderColor = AquaBorder,
            urgencyLabel = "Normal",
            urgencyColor = DeepTeal
        )
        DeadlineCategory.EVENT -> CategoryVisualStyle(
            icon = Icons.Outlined.Celebration,
            tintColor = Color(0xFF10B981),
            borderColor = Color(0xFFA7F3D0),
            urgencyLabel = "Low",
            urgencyColor = Color(0xFF059669)
        )
        DeadlineCategory.MEETING -> CategoryVisualStyle(
            icon = Icons.Outlined.Groups,
            tintColor = Color(0xFF0EA5E9),
            borderColor = Color(0xFFBAE6FD),
            urgencyLabel = "Low",
            urgencyColor = Color(0xFF059669)
        )
        DeadlineCategory.OTHER -> CategoryVisualStyle(
            icon = Icons.Outlined.EventNote,
            tintColor = DuskyAqua,
            borderColor = AquaBorder,
            urgencyLabel = "Low",
            urgencyColor = Color(0xFF059669)
        )
    }
}
