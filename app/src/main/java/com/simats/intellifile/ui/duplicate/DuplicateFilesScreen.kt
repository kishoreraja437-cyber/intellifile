package com.simats.intellifile.ui.duplicate

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.simats.intellifile.R
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.DuplicateDetectionManager
import com.simats.intellifile.data.manager.LocalFileManager
import com.simats.intellifile.data.model.DuplicateCategory
import com.simats.intellifile.data.model.DuplicateFileItem
import com.simats.intellifile.data.model.DuplicateGroup
import com.simats.intellifile.data.model.DuplicateScanProgress
import com.simats.intellifile.data.model.DuplicateScanSummary
import com.simats.intellifile.ui.detail.FileDetailData
import com.simats.intellifile.ui.home.PriorityLevel
import com.simats.intellifile.ui.theme.AppBackgroundLight
import com.simats.intellifile.ui.theme.AppPrimary
import com.simats.intellifile.ui.theme.AppSecondary
import com.simats.intellifile.ui.theme.AppTextDark
import com.simats.intellifile.ui.theme.AppTextMuted
import com.simats.intellifile.ui.viewer.DocumentViewerScreen
import com.simats.intellifile.ui.viewer.ppt.PPTViewerScreen
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicateFilesScreen(
    onBackClick: () -> Unit,
    onOpenFile: (FileDetailData) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // State
    var scanSummary by remember { mutableStateOf(DuplicateDetectionManager.getSavedScanSummary(context)) }
    var duplicateGroups by remember { mutableStateOf(DuplicateDetectionManager.getCachedGroups(context)) }
    var selectedFilter by remember { mutableStateOf(DuplicateCategory.ALL) }
    var scanProgress by remember { mutableStateOf(DuplicateScanProgress()) }
    var isScanning by remember { mutableStateOf(false) }

    // Active in-screen preview state (preserves full scroll, expanded and selection state)
    var activeViewingFile by remember { mutableStateOf<FileDetailData?>(null) }
    val listState = rememberLazyListState()

    // Safe deletion dialog state
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }

    // Intercept Android System Back Press & One-Tap Gesture
    BackHandler(enabled = true) {
        if (activeViewingFile != null) {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            activeViewingFile = null
        } else {
            onBackClick()
        }
    }

    // Start scan helper
    fun startScan() {
        if (isScanning) return
        isScanning = true
        scope.launch {
            val (summary, groups) = DuplicateDetectionManager.scanForDuplicates(context) { progress ->
                scanProgress = progress
            }
            scanSummary = summary
            duplicateGroups = groups
            isScanning = false
        }
    }

    // Load initial data
    LaunchedEffect(Unit) {
        val saved = DuplicateDetectionManager.getSavedScanSummary(context)
        scanSummary = saved
        duplicateGroups = DuplicateDetectionManager.getCachedGroups(context)
        if (!saved.isScanned) {
            // Auto-start scan on first visit if never scanned
            startScan()
        }
    }

    // Selected files for deletion
    val selectedFiles = remember(duplicateGroups) {
        duplicateGroups.flatMap { it.copies.filter { copy -> copy.isSelected } }
    }
    val selectedCount = selectedFiles.size
    val selectedBytes = remember(selectedFiles) { selectedFiles.sumOf { it.sizeBytes } }
    val selectedBytesFormatted = remember(selectedBytes) { DuplicateDetectionManager.formatBytes(selectedBytes) }

    // Filtered groups
    val filteredGroups = remember(duplicateGroups, selectedFilter) {
        duplicateGroups.filter { DuplicateDetectionManager.matchesFilter(it, selectedFilter) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Duplicate File Detective",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppTextDark
                            )
                            Text(
                                text = if (isScanning) "Scanning storage..." else "${scanSummary.totalGroups} groups · ${scanSummary.potentialSavingsFormatted} savings",
                                fontSize = 12.sp,
                                color = AppTextMuted
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            if (activeViewingFile != null) {
                                (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                activeViewingFile = null
                            } else {
                                onBackClick()
                            }
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = AppTextDark
                            )
                        }
                    },
                actions = {
                    IconButton(
                        onClick = { startScan() },
                        enabled = !isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Scan Again",
                            tint = if (isScanning) Color.LightGray else AppPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        },
        bottomBar = {
            // Floating bottom selection action bar
            AnimatedVisibility(
                visible = selectedCount > 0 && !isScanning,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 8.dp,
                    color = Color.White
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "$selectedCount files selected",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppTextDark
                            )
                            Text(
                                text = "Frees $selectedBytesFormatted",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppPrimary
                            )
                        }

                        Button(
                            onClick = { showDeleteConfirmDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFE53935)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Delete Selected",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = AppBackgroundLight
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item { Spacer(modifier = Modifier.height(6.dp)) }

                // 1. Scanning In-Progress Card
                if (isScanning) {
                    item {
                        ScanningProgressCard(
                            progress = scanProgress,
                            onCancel = {
                                DuplicateDetectionManager.cancelScan()
                                isScanning = false
                            }
                        )
                    }
                }

                // 2. Dashboard Summary Card (Shown when scanned)
                if (scanSummary.isScanned && !isScanning) {
                    item {
                        DuplicateSummaryCard(
                            summary = scanSummary,
                            onScanAgain = { startScan() },
                            onSelectAllRemovable = {
                                // Select all removable copies (copies where isOriginal == false)
                                duplicateGroups = duplicateGroups.map { grp ->
                                    val updatedCopies = grp.copies.map { c ->
                                        c.copy(isSelected = !c.isOriginal)
                                    }
                                    grp.copy(copies = updatedCopies)
                                }
                            },
                            onDeselectAll = {
                                duplicateGroups = duplicateGroups.map { grp ->
                                    val updatedCopies = grp.copies.map { c ->
                                        c.copy(isSelected = false)
                                    }
                                    grp.copy(copies = updatedCopies)
                                }
                            },
                            hasSelectedFiles = selectedCount > 0
                        )
                    }
                }

                // 3. Filter Chips Row
                if (scanSummary.isScanned && !isScanning && duplicateGroups.isNotEmpty()) {
                    item {
                        FilterChipsRow(
                            selectedFilter = selectedFilter,
                            groups = duplicateGroups,
                            onSelectFilter = { selectedFilter = it }
                        )
                    }
                }

                // 4. Duplicate Groups List or Empty State
                if (!isScanning) {
                    if (!scanSummary.isScanned) {
                        item {
                            InitialEmptyStateCard(onStartScan = { startScan() })
                        }
                    } else if (duplicateGroups.isEmpty()) {
                        item {
                            NoDuplicatesCard(onRefresh = { startScan() })
                        }
                    } else if (filteredGroups.isEmpty()) {
                        item {
                            NoFilterMatchesCard(filter = selectedFilter)
                        }
                    } else {
                        items(filteredGroups, key = { it.groupId }) { group ->
                            DuplicateGroupCard(
                                group = group,
                                onToggleExpand = {
                                    duplicateGroups = duplicateGroups.map { g ->
                                        if (g.groupId == group.groupId) g.copy(isExpanded = !g.isExpanded) else g
                                    }
                                },
                                onToggleFileSelection = { fileId ->
                                    // STRICT SAFETY RULE ENFORCEMENT:
                                    // Prevent selecting the last remaining unselected copy in this group!
                                    val currentGroup = duplicateGroups.firstOrNull { it.groupId == group.groupId }
                                    if (currentGroup != null) {
                                        val targetFile = currentGroup.copies.firstOrNull { it.id == fileId }
                                        if (targetFile != null) {
                                            val unselectedCopies = currentGroup.copies.filter { !it.isSelected }
                                            // If trying to select this file and it is the ONLY unselected copy left in this group:
                                            if (!targetFile.isSelected && unselectedCopies.size <= 1) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Safe Deletion: At least one original copy must be kept!")
                                                }
                                                return@DuplicateGroupCard
                                            }

                                            // Toggle selection
                                            val updatedCopies = currentGroup.copies.map { c ->
                                                if (c.id == fileId) c.copy(isSelected = !c.isSelected) else c
                                            }
                                            duplicateGroups = duplicateGroups.map { g ->
                                                if (g.groupId == group.groupId) g.copy(copies = updatedCopies) else g
                                            }
                                        }
                                    }
                                },
                                onOpenFile = { copy ->
                                    openFileItem(context, copy) { detail ->
                                        activeViewingFile = detail
                                    }
                                }
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(if (selectedCount > 0) 80.dp else 24.dp)) }
            }
        }
    }

    // Safe Deletion Confirmation Dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = Color(0xFFE53935),
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "Delete $selectedCount Duplicate Files?",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppTextDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "This will permanently remove $selectedCount selected duplicate copies and free $selectedBytesFormatted of phone storage.",
                        fontSize = 14.sp,
                        color = Color(0xFF374151)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = Color(0xFF059669),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "At least one original copy of each file is guaranteed safe and retained.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF059669)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleting = true
                        scope.launch {
                            val result = DuplicateDetectionManager.deleteSelectedFiles(context, selectedFiles)
                            isDeleting = false
                            showDeleteConfirmDialog = false
                            // Refresh local state
                            scanSummary = DuplicateDetectionManager.getSavedScanSummary(context)
                            duplicateGroups = DuplicateDetectionManager.getCachedGroups(context)
                            snackbarHostState.showSnackbar(
                                if (result.deletedCount > 0) "Safely deleted ${result.deletedCount} duplicates (${result.freedFormatted} freed)!"
                                else "Deletion failed or files inaccessible."
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    enabled = !isDeleting
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteConfirmDialog = false },
                    enabled = !isDeleting
                ) {
                    Text("Cancel", color = AppTextDark)
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Full-screen In-App Viewer Overlay
    activeViewingFile?.let { viewingFile ->
        val format = viewingFile.fileType.substringBefore(" ").uppercase()
        val name = viewingFile.fileName
        val key = if (viewingFile.path.isNotBlank()) viewingFile.path else viewingFile.uriString

        LaunchedEffect(key, name) {
            if (key.isNotBlank()) {
                try {
                    LocalFileDatabaseHelper.getInstance(context).recordFileOpened(key, name)
                } catch (_: Exception) {}
            }
        }

        val isPresentation = format in listOf("PPT", "PPTX", "PPS", "PPSX", "POT", "POTX", "ODP") ||
                name.endsWith(".pptx", ignoreCase = true) ||
                name.endsWith(".ppt", ignoreCase = true)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            if (isPresentation) {
                PPTViewerScreen(
                    fileName = name,
                    filePath = viewingFile.path,
                    fileUriString = viewingFile.uriString,
                    onBackClick = {
                        (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        activeViewingFile = null
                    },
                    onShareClick = {
                        shareFile(context, viewingFile)
                    }
                )
            } else {
                DocumentViewerScreen(
                    fileName = viewingFile.fileName,
                    filePath = viewingFile.path,
                    fileUriString = viewingFile.uriString,
                    fileFormat = format,
                    totalPages = 1,
                    onBackClick = {
                        (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        activeViewingFile = null
                    },
                    onShareClick = {
                        shareFile(context, viewingFile)
                    },
                    onMoreClick = {
                        shareFile(context, viewingFile)
                    },
                    onSetPriorityClick = {
                        activeViewingFile = null
                    },
                    onConfirmSave = {
                        if (key.isNotBlank()) {
                            try {
                                LocalFileDatabaseHelper.getInstance(context).toggleBookmark(key, viewingFile.fileName)
                                Toast.makeText(context, "Saved to Bookmarks", Toast.LENGTH_SHORT).show()
                            } catch (_: Exception) {}
                        }
                    }
                )
            }
        }
    }
} // End of outer Box
}

/**
 * Handles opening or previewing a duplicate copy.
 */
private fun openFileItem(
    context: Context,
    copy: DuplicateFileItem,
    onOpenFile: (FileDetailData) -> Unit
) {
    val ext = copy.extension.uppercase()
    val isDocument = listOf(
        "PDF", "DOC", "DOCX", "PPT", "PPTX", "XLS", "XLSX", "TXT", "CSV",
        "RTF", "ODT", "ODS", "ODP", "JSON", "XML", "HTML", "HTM", "CSS", "PY", "JS"
    ).contains(ext)

    if (isDocument) {
        val detail = FileDetailData(
            fileName = copy.name,
            fileSize = copy.sizeFormatted,
            fileType = "$ext Document",
            createdDate = copy.dateModifiedFormatted,
            modifiedDate = copy.dateModifiedFormatted,
            priority = PriorityLevel.NORMAL,
            iconResId = LocalFileManager.resolveIconResId(ext),
            uriString = copy.uriString,
            path = copy.path,
            isVaultSynced = false
        )
        onOpenFile(detail)
    } else {
        // System intent preview for media and other file types
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            val uri = if (copy.path.isNotBlank()) {
                val f = File(copy.path)
                try {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                } catch (e: Exception) {
                    Uri.parse(copy.uriString)
                }
            } else {
                Uri.parse(copy.uriString)
            }
            val mime = LocalFileManager.resolveMimeType(copy.name)
            intent.setDataAndType(uri, mime.ifBlank { "*/*" })
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to preview this file.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open file: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * Handles sharing a file from viewer.
 */
private fun shareFile(context: Context, f: FileDetailData) {
    try {
        val uri = if (f.path.isNotBlank()) {
            val file = File(f.path)
            try {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            } catch (e: Exception) {
                Uri.parse(f.uriString)
            }
        } else {
            Uri.parse(f.uriString)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = LocalFileManager.resolveMimeType(f.fileName).ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${f.fileName}"))
    } catch (e: Exception) {
        Toast.makeText(context, "Cannot share file: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Scanning Progress Card with real-time feedback and Cancel option.
 */
@Composable
fun ScanningProgressCard(
    progress: DuplicateScanProgress,
    onCancel: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = AppPrimary,
                        strokeWidth = 3.dp
                    )
                    Text(
                        text = "Scanning Device Files",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppTextDark
                    )
                }

                TextButton(onClick = onCancel) {
                    Text(
                        text = "Cancel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE53935)
                    )
                }
            }

            Text(
                text = progress.stage.ifBlank { "Scanning storage for duplicate candidates..." },
                fontSize = 13.sp,
                color = AppTextMuted
            )

            LinearProgressIndicator(
                progress = { progress.progressPercent.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = AppPrimary,
                trackColor = Color(0xFFE2E8F0)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${progress.filesScannedCount} files scanned",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B)
                )
                Text(
                    text = "${progress.duplicateGroupsFound} duplicate groups found",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AppPrimary
                )
            }
        }
    }
}

/**
 * Clean Summary Dashboard Card displaying 4 key metrics and quick selection actions.
 */
@Composable
fun DuplicateSummaryCard(
    summary: DuplicateScanSummary,
    onScanAgain: () -> Unit,
    onSelectAllRemovable: () -> Unit,
    onDeselectAll: () -> Unit,
    hasSelectedFiles: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp),
        border = BorderStroke(1.5.dp, AppPrimary)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE0F2F1)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = AppPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column {
                        Text(
                            text = "Storage Savings",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppTextDark
                        )
                        Text(
                            text = "Last scan: ${summary.lastScanFormatted}",
                            fontSize = 11.sp,
                            color = AppTextMuted
                        )
                    }
                }

                TextButton(onClick = onScanAgain) {
                    Text(
                        text = "Scan Again",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppPrimary
                    )
                }
            }

            // 4 Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Potential Savings",
                    value = summary.potentialSavingsFormatted,
                    isHighlight = true
                )
                MetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Duplicate Groups",
                    value = "${summary.totalGroups}",
                    isHighlight = false
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Extra Copies",
                    value = "${summary.totalDuplicateCopies} copies",
                    isHighlight = false
                )
                MetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Total Occupied",
                    value = summary.totalStorageOccupiedFormatted,
                    isHighlight = false
                )
            }

            HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

            // Selection Convenience Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick selection:",
                    fontSize = 12.sp,
                    color = AppTextMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onSelectAllRemovable,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "Select All Duplicates",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppPrimary
                        )
                    }

                    if (hasSelectedFiles) {
                        TextButton(
                            onClick = onDeselectAll,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Deselect All",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    isHighlight: Boolean
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isHighlight) Color(0xFFE8F6F6) else Color(0xFFF8FAFC))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (isHighlight) AppPrimary else Color(0xFF64748B)
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (isHighlight) AppTextDark else Color(0xFF1E293B)
            )
        }
    }
}

/**
 * Filter Chips row for document types, media, archives, and other.
 */
@Composable
fun FilterChipsRow(
    selectedFilter: DuplicateCategory,
    groups: List<DuplicateGroup>,
    onSelectFilter: (DuplicateCategory) -> Unit
) {
    val scrollState = rememberScrollState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DuplicateCategory.entries
            .filter {
                it != DuplicateCategory.DOCUMENTS &&
                    it != DuplicateCategory.EXCEL &&
                    it != DuplicateCategory.OTHER
            }
            .forEach { category ->
            val count = if (category == DuplicateCategory.ALL) groups.size
            else groups.count { DuplicateDetectionManager.matchesFilter(it, category) }

            val isSelected = (selectedFilter == category)
            FilterChipItem(
                title = category.displayName,
                count = count,
                isSelected = isSelected,
                onClick = { onSelectFilter(category) }
            )
        }
    }
}

@Composable
private fun FilterChipItem(
    title: String,
    count: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (isSelected) AppPrimary else Color.White
    val textCol = if (isSelected) Color.White else Color(0xFF475569)
    val borderCol = if (isSelected) AppPrimary else Color(0xFFE2E8F0)

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, borderCol, RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textCol
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) Color.White.copy(alpha = 0.25f) else Color(0xFFF1F5F9))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "$count",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = textCol
                    )
                }
            }
        }
    }
}

/**
 * Expandable Duplicate File Group Card showing group summary and individual copies.
 */
@Composable
fun DuplicateGroupCard(
    group: DuplicateGroup,
    onToggleExpand: () -> Unit,
    onToggleFileSelection: (String) -> Unit,
    onOpenFile: (DuplicateFileItem) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(200)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp),
        border = BorderStroke(1.5.dp, AppPrimary)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Group Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Category Icon - Reusing Home Screen Recent Files Logo
                    val groupExt = if (group.extension.isNotBlank()) group.extension else group.representativeName.substringAfterLast('.', "")
                    val groupIconRes = LocalFileManager.resolveIconResId(groupExt)
                    Image(
                        painter = painterResource(id = groupIconRes),
                        contentDescription = "${group.extension} File Icon",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = group.representativeName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppTextDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${group.totalCopiesCount} copies",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF475569)
                            )
                            Text(text = "·", fontSize = 12.sp, color = Color(0xFF94A3B8))
                            Text(
                                text = group.fileSizeFormatted,
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(text = "·", fontSize = 12.sp, color = Color(0xFF94A3B8))
                            Text(
                                text = "Save ${group.potentialSavingsFormatted}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppPrimary
                            )
                        }
                    }
                }

                IconButton(onClick = onToggleExpand) {
                    Icon(
                        imageVector = if (group.isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = "Expand",
                        tint = Color(0xFF64748B)
                    )
                }
            }

            // Expanded Copies List
            if (group.isExpanded) {
                HorizontalDivider(color = Color(0xFFF1F5F9), thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.copies.forEach { copy ->
                        DuplicateCopyRow(
                            copy = copy,
                            onToggleSelection = { onToggleFileSelection(copy.id) },
                            onOpenFile = { onOpenFile(copy) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Individual Duplicate Copy Row with Keep/Original badge, path, date, checkbox, and preview button.
 */
@Composable
fun DuplicateCopyRow(
    copy: DuplicateFileItem,
    onToggleSelection: () -> Unit,
    onOpenFile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (copy.isSelected) Color(0xFFFFF1F2) else Color(0xFFF8FAFC))
            .clickable(onClick = onToggleSelection)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = copy.isSelected,
                onCheckedChange = { onToggleSelection() },
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFFE53935),
                    uncheckedColor = Color(0xFF94A3B8)
                )
            )

            val copyExt = if (copy.extension.isNotBlank()) copy.extension else copy.name.substringAfterLast('.', "")
            val copyIconRes = LocalFileManager.resolveIconResId(copyExt)
            Image(
                painter = painterResource(id = copyIconRes),
                contentDescription = "${copy.extension} File Icon",
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = copy.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (copy.isSelected) Color(0xFF991B1B) else AppTextDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (copy.isOriginal) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFE0F2F1))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "KEEP / ORIGINAL",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00695C)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = Color(0xFF94A3B8)
                    )
                    Text(
                        text = copy.parentFolder,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(text = "·", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                    Text(
                        text = copy.dateModifiedFormatted,
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }

        IconButton(
            onClick = onOpenFile,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Visibility,
                contentDescription = "Preview",
                tint = AppPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Initial empty state when Duplicate File Detective has not scanned yet.
 */
@Composable
private fun InitialEmptyStateCard(onStartScan: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE0F2F1)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = AppPrimary,
                    modifier = Modifier.size(34.dp)
                )
            }

            Text(
                text = "Duplicate File Detective",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = AppTextDark
            )

            Text(
                text = "Scan your phone to find identical files and safe storage savings. Verified using multi-stage SHA-256 content verification.",
                fontSize = 13.sp,
                color = AppTextMuted,
                textAlign = TextAlign.Center
            )

            Button(
                onClick = onStartScan,
                colors = ButtonDefaults.buttonColors(containerColor = AppPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Scan Now",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Empty state when a scan completed and 0 duplicate files were detected.
 */
@Composable
private fun NoDuplicatesCard(onRefresh: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE8F5E9)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CleaningServices,
                    contentDescription = null,
                    tint = Color(0xFF2E7D32),
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = "No Duplicate Files Found!",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = AppTextDark
            )

            Text(
                text = "Your phone storage is clean and optimized. Every file has unique contents.",
                fontSize = 13.sp,
                color = AppTextMuted,
                textAlign = TextAlign.Center
            )

            TextButton(onClick = onRefresh) {
                Text(
                    text = "Scan Again",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppPrimary
                )
            }
        }
    }
}

/**
 * Empty state when the active category filter has no matching duplicates.
 */
@Composable
private fun NoFilterMatchesCard(filter: DuplicateCategory) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "No ${filter.displayName} duplicates",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppTextDark
            )
            Text(
                text = "There are no duplicate files under the ${filter.displayName} category.",
                fontSize = 12.sp,
                color = AppTextMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}
