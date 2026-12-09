package com.simats.intellifile.ui.home

import android.widget.Toast
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import com.simats.intellifile.ui.common.FilesLoadingCard
import android.Manifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import androidx.compose.foundation.border

import android.content.Intent

import android.net.Uri
import androidx.compose.ui.text.style.TextOverflow
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.simats.intellifile.data.model.ReminderType
import com.simats.intellifile.data.manager.SmartReminderManager
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Description

import android.os.Build

import android.provider.Settings

import androidx.compose.material.icons.filled.Folder

import androidx.compose.material.icons.filled.Shield

import androidx.compose.material3.Card

import androidx.compose.material3.CardDefaults

import androidx.lifecycle.Lifecycle

import androidx.lifecycle.LifecycleEventObserver

import androidx.lifecycle.compose.LocalLifecycleOwner

import androidx.activity.compose.rememberLauncherForActivityResult

import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CircularProgressIndicator

import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.animation.core.spring

import androidx.compose.foundation.Canvas

import androidx.compose.foundation.Image

import androidx.compose.foundation.background

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.lazy.LazyColumn

import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.simats.intellifile.ui.common.AnimatedMicrophoneButton
import com.simats.intellifile.ui.common.AnimatedRefreshButton
import com.simats.intellifile.ui.common.DraggableScrollbar

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.foundation.text.BasicTextField

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.filled.Add

import androidx.compose.material.icons.filled.Check

import androidx.compose.material.icons.filled.FolderOpen

import androidx.compose.material.icons.filled.Mic

import androidx.compose.material.icons.filled.PriorityHigh

import androidx.compose.material.icons.filled.Refresh

import androidx.compose.material.icons.filled.Remove

import androidx.compose.material.icons.filled.Search

import androidx.compose.material.icons.outlined.Share

import androidx.compose.material3.Button

import androidx.compose.material3.Icon

import androidx.compose.material3.IconButton

import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.Text

import androidx.compose.runtime.*

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.clip

import androidx.compose.ui.graphics.Brush

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.res.painterResource

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.style.TextAlign

import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import com.simats.intellifile.R

import com.simats.intellifile.data.manager.LocalFileManager

import com.simats.intellifile.data.model.LocalFileItem

import kotlinx.coroutines.delay

import kotlinx.coroutines.launch



enum class PriorityLevel(
    val title: String,
    val count: Int,
    val backgroundColor: Color,
    val iconBackgroundColor: Color,
    val textColor: Color,
    val icon: ImageVector,
    val badgeResId: Int = R.drawable.priority_badge_important,
    val borderColor: Color = Color(0xFFFFA0B4),
    val glowColor: Color = Color(0xFFFF6B8B),
    val gradientColors: List<Color> = listOf(Color(0xFFFFF0F4), Color(0xFFFFE2EA))
) {
    IMPORTANT(
        title = "High",
        count = 0,
        backgroundColor = Color(0xFFFFF0F3),
        iconBackgroundColor = Color(0xFFE11D48),
        textColor = Color(0xFFE11D48),
        icon = Icons.Default.PriorityHigh,
        badgeResId = R.drawable.priority_badge_important,
        borderColor = Color(0xFFFFA0B4),
        glowColor = Color(0xFFFF6B8B).copy(alpha = 0.35f),
        gradientColors = listOf(Color(0xFFFFF0F4), Color(0xFFFFE2EA))
    ),
    NORMAL(
        title = "Medium",
        count = 0,
        backgroundColor = Color(0xFFFFFBF0),
        iconBackgroundColor = Color(0xFFF59E0B),
        textColor = Color(0xFFD97706),
        icon = Icons.Default.Remove,
        badgeResId = R.drawable.priority_badge_normal,
        borderColor = Color(0xFFF6C768),
        glowColor = Color(0xFFF59E0B).copy(alpha = 0.35f),
        gradientColors = listOf(Color(0xFFFFFDF5), Color(0xFFFFF2D6))
    ),
    LOW(
        title = "Low",
        count = 0,
        backgroundColor = Color(0xFFF0FDF4),
        iconBackgroundColor = Color(0xFF10B981),
        textColor = Color(0xFF059669),
        icon = Icons.Default.Check,
        badgeResId = R.drawable.priority_badge_low,
        borderColor = Color(0xFF86EFAC),
        glowColor = Color(0xFF10B981).copy(alpha = 0.35f),
        gradientColors = listOf(Color(0xFFF0FDF5), Color(0xFFDCFCE7))
    )
}

data class RecentFile(

    val title: String,

    val format: String,

    val size: String,

    val dateText: String,

    val priority: PriorityLevel? = null,

    val iconResId: Int = R.drawable.pdf,

    val uriString: String = "",

    val path: String = "",

    val isVaultSynced: Boolean = false

)



@Composable

fun HomeScreen(

    modifier: Modifier = Modifier,

    priorityUpdateVersion: Int = 0,

    externalSearchQuery: String = "",

    onSeeAllClick: () -> Unit = {},

    onMicClick: () -> Unit = {},

    onPriorityCardClick: (PriorityLevel) -> Unit = {},

    onFileClick: (RecentFile) -> Unit = {},

    onShareFileClick: (RecentFile) -> Unit = {},

    onOpenRemindersDashboard: () -> Unit = {},

    onOpenFileFromReminder: (String, String, String) -> Unit = { _, _, _ -> }

) {

    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf(externalSearchQuery) }



    LaunchedEffect(externalSearchQuery) {

        if (externalSearchQuery.isNotBlank()) {

            searchQuery = externalSearchQuery

        }

    }

    val listState = rememberLazyListState()
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val refreshRotation = remember { Animatable(0f) }
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            refreshRotation.animateTo(
                targetValue = refreshRotation.value + 360f,
                animationSpec = tween(600, easing = FastOutSlowInEasing)
            )
        }
    }

    var realFiles by remember { mutableStateOf(LocalFileManager.getCachedFilesSnapshot() ?: emptyList()) }

    var isLoading by remember { mutableStateOf(LocalFileManager.getCachedFilesSnapshot() == null) }
    var fileToDelete by remember { mutableStateOf<RecentFile?>(null) }
    var upcomingReminders by remember { mutableStateOf<List<SmartDeadlineItem>>(emptyList()) }



    val lifecycleOwner = LocalLifecycleOwner.current

    val scope = rememberCoroutineScope()

    var hasStoragePermission by remember { mutableStateOf(LocalFileManager.hasStoragePermission(context)) }



    DisposableEffect(lifecycleOwner) {

        val observer = LifecycleEventObserver { _, event ->

            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = LocalFileManager.hasStoragePermission(context)
                if (updated != hasStoragePermission) {
                    hasStoragePermission = updated
                    refreshTrigger++
                }
                scope.launch(Dispatchers.IO) {
                    val freshReminders = LocalFileDatabaseHelper.getInstance(context).getUpcomingSmartReminders(limit = 50)
                    withContext(Dispatchers.Main) {
                        upcomingReminders = freshReminders
                    }
                }
            }

        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {

            lifecycleOwner.lifecycle.removeObserver(observer)

        }

    }



    val manageStorageLauncher = rememberLauncherForActivityResult(

        contract = ActivityResultContracts.StartActivityForResult()

    ) {

        hasStoragePermission = LocalFileManager.hasStoragePermission(context)

        refreshTrigger++

    }



    val legacyPermissionLauncher = rememberLauncherForActivityResult(

        contract = ActivityResultContracts.RequestPermission()

    ) { granted ->

        hasStoragePermission = granted

        refreshTrigger++

    }



    fun requestStoragePermission() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {

            try {

                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {

                    data = Uri.parse("package:${context.packageName}")

                }

                manageStorageLauncher.launch(intent)

            } catch (e: Exception) {

                try {

                    val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

                    manageStorageLauncher.launch(fallbackIntent)

                } catch (e2: Exception) {

                    val settingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {

                        data = Uri.parse("package:${context.packageName}")

                    }

                    manageStorageLauncher.launch(settingsIntent)

                }

            }

        } else {

            legacyPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)

        }

    }



    // Query real document files asynchronously from storage and restore server-side priorities & documents
    LaunchedEffect(refreshTrigger, priorityUpdateVersion) {
        val hasCached = realFiles.isNotEmpty() || LocalFileManager.getCachedFilesSnapshot() != null
        if (!hasCached) {
            isLoading = true
        }
        hasStoragePermission = LocalFileManager.hasStoragePermission(context)

        val forceScan = refreshTrigger > 0
        val loaded = withContext(Dispatchers.IO) {
            if (!forceScan) {
                LocalFileManager.refreshMetadataInCache(context)
                    ?: LocalFileManager.getDeviceFiles(context, forceRefresh = false)
            } else {
                LocalFileManager.getDeviceFiles(context, forceRefresh = true)
            }
        }
        val reminders = withContext(Dispatchers.IO) {
            LocalFileDatabaseHelper.getInstance(context).getUpcomingSmartReminders(limit = 50)
        }
        realFiles = loaded
        upcomingReminders = reminders
        isLoading = false

        // Sync server-side documents in the background without blocking UI rendering
        if (!hasCached || forceScan) {
            withContext(Dispatchers.IO) {
                try {
                    val docRepo = com.simats.intellifile.data.repository.DocumentRepository(context)
                    val serverResult = docRepo.getDocuments()
                    serverResult.onSuccess { docs ->
                        LocalFileDatabaseHelper.getInstance(context).restoreServerDocuments(docs)
                        val refreshed = LocalFileManager.refreshMetadataInCache(context)
                        if (refreshed != null) {
                            realFiles = refreshed
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }



    // SAF Document picker strictly for documents (no images/audio)

    val openDocLauncher = rememberLauncherForActivityResult(

        contract = ActivityResultContracts.OpenMultipleDocuments()

    ) { uris: List<Uri> ->

        if (uris.isNotEmpty()) {

            refreshTrigger++

        }

    }



    val allRecentFiles = remember(realFiles) {

        realFiles.map { item ->

            RecentFile(

                title = item.title,

                format = item.format,

                size = item.sizeFormatted,

                dateText = item.dateText,

                priority = item.priority,

                iconResId = item.iconResId,

                uriString = item.uri.toString(),

                path = item.path,

                isVaultSynced = item.isVaultSynced

            )

        }

    }



    // Priority counts reflect strictly user-marked files

    val importantCount = remember(realFiles) { realFiles.count { it.priority == PriorityLevel.IMPORTANT } }

    val normalCount = remember(realFiles) { realFiles.count { it.priority == PriorityLevel.NORMAL } }

    val lowCount = remember(realFiles) { realFiles.count { it.priority == PriorityLevel.LOW } }



    val filteredFiles = remember(searchQuery, allRecentFiles) {
        if (searchQuery.isBlank()) {
            allRecentFiles.take(10)
        } else {
            val q = searchQuery.trim()
            val isPptQuery = q.equals("ppt", ignoreCase = true) || q.equals("pptx", ignoreCase = true) || q.equals("powerpoint", ignoreCase = true) || q.equals("presentation", ignoreCase = true)
            allRecentFiles.filter {
                it.title.contains(q, ignoreCase = true) ||
                (isPptQuery && (it.format.equals("PPT", ignoreCase = true) || it.format.equals("PPTX", ignoreCase = true)))
            }
        }
    }



    Box(

        modifier = modifier

            .fillMaxSize()

            .background(MaterialTheme.colorScheme.background)

    ) {

        LazyColumn(

            state = listState,

            modifier = Modifier.fillMaxSize(),

            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),

            verticalArrangement = Arrangement.spacedBy(20.dp)

        ) {

            // Search Bar Section

            item {

                SearchBar(

                    query = searchQuery,

                    onQueryChange = { searchQuery = it },

                    onMicClick = onMicClick

                )

            }



            // Prominent Permission Banner if permission is not yet granted

            if (!hasStoragePermission) {

                item {

                    Card(

                        shape = RoundedCornerShape(16.dp),

                        colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF8F8)),

                        modifier = Modifier

                            .fillMaxWidth()

                            .border(1.5.dp, Color(0xFF55A9AF), RoundedCornerShape(16.dp))

                    ) {

                        Row(

                            modifier = Modifier

                                .fillMaxWidth()

                                .padding(16.dp),

                            verticalAlignment = Alignment.CenterVertically

                        ) {

                            Box(

                                modifier = Modifier

                                    .size(44.dp)

                                    .clip(CircleShape)

                                    .background(Color(0xFF55A9AF)),

                                contentAlignment = Alignment.Center

                            ) {

                                Icon(

                                    imageVector = Icons.Default.Folder,

                                    contentDescription = null,

                                    tint = Color.White,

                                    modifier = Modifier.size(24.dp)

                                )

                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {

                                Text(

                                    text = "Grant Document Access",

                                    fontWeight = FontWeight.Bold,

                                    fontSize = 15.sp,

                                    color = MaterialTheme.colorScheme.onSurface

                                )

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(

                                    text = "Allow document access to find and organize your files.",

                                    fontSize = 12.sp,

                                    color = Color(0xFF537779),

                                    lineHeight = 16.sp

                                )

                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(

                                onClick = { requestStoragePermission() },

                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF55A9AF)),

                                shape = RoundedCornerShape(10.dp),

                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

                            ) {

                                Text("Grant", fontSize = 13.sp, fontWeight = FontWeight.Bold)

                            }

                        }

                    }

                }

            }



            // Summary Cards Row with Real Marked Counts

            item {

                Row(

                    modifier = Modifier.fillMaxWidth(),

                    horizontalArrangement = Arrangement.spacedBy(12.dp)

                ) {

                    PrioritySummaryCard(

                        priority = PriorityLevel.IMPORTANT,

                        count = importantCount,

                        displayTitle = "High",

                        onClick = { onPriorityCardClick(PriorityLevel.IMPORTANT) },

                        modifier = Modifier.weight(1f)

                    )

                    PrioritySummaryCard(

                        priority = PriorityLevel.NORMAL,

                        count = normalCount,

                        displayTitle = "Medium",

                        onClick = { onPriorityCardClick(PriorityLevel.NORMAL) },

                        modifier = Modifier.weight(1f)

                    )

                    PrioritySummaryCard(

                        priority = PriorityLevel.LOW,

                        count = lowCount,

                        onClick = { onPriorityCardClick(PriorityLevel.LOW) },

                        modifier = Modifier.weight(1f)

                    )

                }

            }

            // Upcoming Deadlines & Reminders Section
            item {
                UpcomingRemindersSection(
                    reminders = upcomingReminders,
                    onViewAllClick = onOpenRemindersDashboard,
                    onReminderClick = { item ->
                        onOpenFileFromReminder(item.documentName, item.fileUri, item.filePath)
                    },
                    onToggleComplete = { id ->
                        scope.launch(Dispatchers.IO) {
                            LocalFileDatabaseHelper.getInstance(context).toggleReminderCompleted(id)
                            SmartReminderManager.cancelReminderAlarms(context, id)
                            val fresh = LocalFileDatabaseHelper.getInstance(context).getUpcomingSmartReminders(limit = 50)
                            withContext(Dispatchers.Main) {
                                upcomingReminders = fresh
                                Toast.makeText(context, "Reminder marked as completed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onDeleteReminder = { id ->
                        scope.launch(Dispatchers.IO) {
                            LocalFileDatabaseHelper.getInstance(context).markReminderDeleted(id)
                            SmartReminderManager.cancelReminderAlarms(context, id)
                            val fresh = LocalFileDatabaseHelper.getInstance(context).getUpcomingSmartReminders(limit = 50)
                            withContext(Dispatchers.Main) {
                                upcomingReminders = fresh
                                Toast.makeText(context, "Reminder deleted", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }



            if (isLoading) {
                item {
                    RecentFilesLoadingCard(onSeeAllClick = onSeeAllClick)
                }
            } else {
                // Recent Files Header with Refresh button
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Recent Files",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            AnimatedRefreshButton(
                                onClick = { refreshTrigger++ },
                                isRefreshing = isLoading,
                                buttonSize = 28.dp
                            )
                        }

                        Text(
                            text = "See all (${allRecentFiles.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF55A9AF),
                            modifier = Modifier.clickable { onSeeAllClick() }
                        )
                    }
                }

                // Empty state when phone has no scanned documents
                if (filteredFiles.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Empty",
                                tint = Color(0xFF9CA3AF),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (searchQuery.isNotBlank()) "No files match \"$searchQuery\"" else "No documents found on device",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "IntelliFile reads document files (PDF, Word, PowerPoint, Excel, Text) locally on your phone.",
                                fontSize = 13.sp,
                                color = Color(0xFF6B7280),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            if (!hasStoragePermission) {
                                Button(
                                    onClick = { requestStoragePermission() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF55A9AF)
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Grant Document Access", fontSize = 14.sp)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        openDocLauncher.launch(
                                            arrayOf(
                                                "application/pdf",
                                                "application/msword",
                                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                "application/vnd.ms-excel",
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "application/vnd.ms-powerpoint",
                                                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                                "text/plain",
                                                "text/csv"
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pick Documents to View", fontSize = 14.sp)
                                }
                            }
                        }
                    }
                } else {
                    // Recent Real File Items
                    items(filteredFiles) { file ->
                        RecentFileCard(
                            file = file,
                            onClick = { onFileClick(file) },
                            onShareClick = { onShareFileClick(file) },
                            onDeleteClick = { fileToDelete = file }
                        )
                    }
                }
            }

        }

        DraggableScrollbar(
            state = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 16.dp, bottom = 16.dp)
        )
    }

    // Confirmation Dialog for deleting a recent file
    fileToDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text("Delete File?", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Are you sure you want to permanently delete \"${file.title}\" from your device? This action cannot be undone.",
                    fontSize = 14.sp,
                    color = Color(0xFF4B5563)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = file
                        fileToDelete = null
                        val deleted = LocalFileManager.deleteLocalFile(context, target.path, target.uriString)
                        if (deleted) {
                            Toast.makeText(context, "\"${target.title}\" deleted", Toast.LENGTH_SHORT).show()
                            refreshTrigger++
                        } else {
                            Toast.makeText(context, "Could not delete \"${target.title}\"", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Delete", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        )
    }
}



@Composable

fun SearchBar(

    query: String,

    onQueryChange: (String) -> Unit,

    onMicClick: () -> Unit,

    modifier: Modifier = Modifier

) {

    var isMicPressed by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "ambientMicPulse")
    val idlePulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulseScale"
    )
    val idlePulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulseAlpha"
    )

    val micScale by animateFloatAsState(

        targetValue = if (isMicPressed) 1.25f else 1.0f,

        animationSpec = spring(

            dampingRatio = Spring.DampingRatioMediumBouncy,

            stiffness = Spring.StiffnessLow

        ),

        label = "micScale"

    )



    val coroutineScope = rememberCoroutineScope()



    Row(

        modifier = modifier

            .fillMaxWidth()

            .height(56.dp)

            .clip(CircleShape)

            .background(MaterialTheme.colorScheme.surfaceVariant)

            .padding(horizontal = 16.dp, vertical = 6.dp),

        verticalAlignment = Alignment.CenterVertically

    ) {

        Icon(

            imageVector = Icons.Default.Search,

            contentDescription = "Search Icon",

            tint = MaterialTheme.colorScheme.onBackground,

            modifier = Modifier.size(22.dp)

        )



        Spacer(modifier = Modifier.width(12.dp))



        Box(

            modifier = Modifier.weight(1f),

            contentAlignment = Alignment.CenterStart

        ) {

            if (query.isEmpty()) {

                Text(

                    text = "Search...",

                    fontSize = 15.sp,

                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)

                )

            }

            BasicTextField(

                value = query,

                onValueChange = onQueryChange,

                singleLine = true,

                modifier = Modifier.fillMaxWidth()

            )

        }



        Spacer(modifier = Modifier.width(8.dp))



        // Animated Mic Button matching Global Design Reference
        AnimatedMicrophoneButton(
            onClick = onMicClick,
            buttonSize = 38.dp
        )
    }
}



@Composable
fun PrioritySummaryCard(
    priority: PriorityLevel,
    count: Int? = null,
    displayTitle: String = priority.title,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isCardPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isCardPressed) 0.94f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cardScale"
    )

    val isDarkCard = MaterialTheme.colorScheme.background.red < 0.2f
    val cardModifier = if (isDarkCard) {
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1E1E1E))
            .border(width = 1.dp, color = Color(0xFF2C2C2C), shape = RoundedCornerShape(24.dp))
    } else {
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(brush = Brush.verticalGradient(priority.gradientColors))
            .border(width = 1.8.dp, color = priority.borderColor, shape = RoundedCornerShape(24.dp))
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = if (isDarkCard) Color.Black.copy(alpha = 0.4f) else priority.glowColor,
                spotColor = if (isDarkCard) Color.Black.copy(alpha = 0.4f) else priority.glowColor,
                clip = false
            )
            .then(cardModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
    ) {
        // Specular 3D Glass Arc Highlight in top-left corner
        Canvas(modifier = Modifier.matchParentSize()) {
            val cornerRadius = 24.dp.toPx()
            val highlightWidth = size.width * 0.44f
            val highlightHeight = size.height * 0.32f

            // Soft specular gleam oval in top-left curve
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.35f),
                        Color.Transparent
                    ),
                    center = Offset(cornerRadius * 0.85f, cornerRadius * 0.80f),
                    radius = cornerRadius * 1.3f
                ),
                topLeft = Offset(7.dp.toPx(), 6.dp.toPx()),
                size = Size(highlightWidth, highlightHeight)
            )

            // Inner glass rim line along top edge
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    startX = cornerRadius * 0.7f,
                    endX = size.width * 0.65f
                ),
                start = Offset(cornerRadius * 0.7f, 2.5.dp.toPx()),
                end = Offset(size.width * 0.65f, 2.5.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Card Content: 3D Badge, Title, Dynamic Count
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 18.dp, start = 8.dp, end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = priority.badgeResId),
                contentDescription = displayTitle,
                modifier = Modifier.size(46.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = displayTitle,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = priority.textColor,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = (count ?: priority.count).toString(),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable

fun RecentFileCard(
    file: RecentFile,
    onClick: () -> Unit,
    onShareClick: () -> Unit = {},
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {

    Row(

        modifier = modifier

            .fillMaxWidth()

            .clip(RoundedCornerShape(18.dp))

            .background(MaterialTheme.colorScheme.surface)

            .clickable { onClick() }

            .padding(14.dp),

        verticalAlignment = Alignment.CenterVertically

    ) {

        Image(

            painter = painterResource(id = file.iconResId),

            contentDescription = "File Type Icon",

            modifier = Modifier

                .size(44.dp)

                .clip(RoundedCornerShape(10.dp))

        )



        Spacer(modifier = Modifier.width(14.dp))



        Column(

            modifier = Modifier.weight(1f)

        ) {

            Text(

                text = file.title,

                fontSize = 15.sp,

                fontWeight = FontWeight.Bold,

                color = MaterialTheme.colorScheme.onSurface,

                maxLines = 1,

                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis

            )



            Spacer(modifier = Modifier.height(4.dp))



            Text(

                text = "${file.format} · ${file.size} · ${file.dateText}",

                fontSize = 12.sp,

                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),

                maxLines = 1,

                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis

            )

        }



        Spacer(modifier = Modifier.width(8.dp))



        // Display priority badge only if the user has explicitly assigned one

        if (file.priority != null) {

            PriorityTag(priority = file.priority)

            Spacer(modifier = Modifier.width(6.dp))

        }



        IconButton(
            onClick = onShareClick,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = "Share File",
                tint = Color(0xFF6B7280),
                modifier = Modifier.size(16.dp)
            )
        }

        if (onDeleteClick != null) {
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete File",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(17.dp)
                )
            }
        }

    }

}



@Composable

fun PriorityTag(

    priority: PriorityLevel,

    modifier: Modifier = Modifier

) {

    Row(

        modifier = modifier

            .clip(CircleShape)

            .background(priority.backgroundColor)

            .border(1.dp, priority.borderColor, CircleShape)

            .padding(horizontal = 8.dp, vertical = 4.dp),

        verticalAlignment = Alignment.CenterVertically

    ) {

        Image(

            painter = painterResource(id = priority.badgeResId),

            contentDescription = priority.title,

            modifier = Modifier.size(14.dp)

        )



        Spacer(modifier = Modifier.width(5.dp))



        Text(

            text = priority.title,

            fontSize = 11.sp,

            fontWeight = FontWeight.Bold,

            color = priority.textColor

        )

    }

}



@Composable
fun RecentFilesLoadingCard(
    onSeeAllClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    FilesLoadingCard(
        title = "Recent Files",
        actionText = "See all",
        onActionClick = onSeeAllClick,
        loadingText = "Loading recent files...",
        modifier = modifier
    )
}

@Composable
fun UpcomingRemindersSection(
    reminders: List<SmartDeadlineItem>,
    onViewAllClick: () -> Unit,
    onReminderClick: (SmartDeadlineItem) -> Unit,
    onToggleComplete: (Long) -> Unit = {},
    onDeleteReminder: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val primaryColor = Color(0xFF55A9AF)
    var itemToDelete by remember { mutableStateOf<SmartDeadlineItem?>(null) }

    // Delete Confirmation Dialog
    itemToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Delete Reminder?", fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete this reminder for \"${target.purpose}\"? All pending notifications will be cancelled.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.id
                        itemToDelete = null
                        onDeleteReminder(id)
                    }
                ) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            }
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.5.dp, primaryColor),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header: Title, Active Count Badge, and View All link (properly aligned & responsive)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(primaryColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Upcoming Reminders",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (reminders.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${reminders.size} Active",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                TextButton(
                    onClick = onViewAllClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "View All",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (reminders.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "No upcoming deadlines detected",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Documents in IntelliSpace are analyzed automatically.",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }
            } else {
                // Display ALL active, non-deleted reminders
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    reminders.forEach { item ->
                        val statusBadgeColor = when {
                            item.isCompleted -> Color(0xFF10B981)
                            item.isOverdue -> Color(0xFFEF4444)
                            item.isToday -> Color(0xFFEA580C)
                            item.isTomorrow -> Color(0xFFF59E0B)
                            else -> Color(0xFF55A9AF)
                        }

                        val isManual = item.reminderType == ReminderType.MANUAL
                        val typeBadgeColor = if (isManual) Color(0xFF0D9488) else Color(0xFF6366F1)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f))
                                .border(1.dp, statusBadgeColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Title, Reminder Type (AI/Manual), and Status
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = item.purpose,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))

                                    // Type Badge (AI or Manual)
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(typeBadgeColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isManual) Icons.Default.Edit else Icons.Default.AutoAwesome,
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

                                    Spacer(modifier = Modifier.width(6.dp))

                                    // Status Badge
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(statusBadgeColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.statusLabel,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = statusBadgeColor
                                        )
                                    }
                                }

                                // Document Name & Deadline Date (Clickable to open file)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onReminderClick(item) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = primaryColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = item.documentName,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(text = "•", fontSize = 11.sp, color = Color.Gray)
                                    Text(
                                        text = item.formattedDeadlineDate,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                    )
                                }

                                // Notification schedule info
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsActive,
                                        contentDescription = null,
                                        tint = primaryColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Alert: ${item.formattedNotificationScheduleText}",
                                        fontSize = 11.sp,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Action Buttons Row: Mark as Completed & Delete
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // Mark Done toggle
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable { onToggleComplete(item.id) }
                                            .padding(vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.isCompleted) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = "Mark Completed",
                                            tint = if (item.isCompleted) Color(0xFF10B981) else Color.Gray,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (item.isCompleted) "Completed" else "Mark Done",
                                            fontSize = 12.sp,
                                            color = if (item.isCompleted) Color(0xFF10B981) else Color.Gray,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }

                                    // Delete action button
                                    TextButton(
                                        onClick = { itemToDelete = item },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Delete",
                                            fontSize = 12.sp,
                                            color = Color(0xFFEF4444),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)

@Composable

fun HomeScreenPreview() {

    HomeScreen()

}

