package com.simats.intellifile.ui.saved

import android.widget.Toast
import com.simats.intellifile.ui.common.AnimatedChecklistButton
import com.simats.intellifile.ui.common.AnimatedMicrophoneButton
import com.simats.intellifile.ui.common.AnimatedRefreshButton
import com.simats.intellifile.ui.common.FilesLoadingCard
import com.simats.intellifile.ui.common.IntelliSpaceIndexingDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import com.simats.intellifile.ui.common.DraggableScrollbar
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simats.intellifile.R
import com.simats.intellifile.data.local.LocalFileDatabaseHelper
import com.simats.intellifile.data.manager.LocalFileManager
import com.simats.intellifile.data.model.LocalFileItem
import com.simats.intellifile.data.repository.DocumentRepository
import com.simats.intellifile.ui.home.PriorityLevel
import com.simats.intellifile.ui.home.PriorityTag
import kotlinx.coroutines.launch

data class SavedFileItem(
    val title: String,
    val size: String,
    val dateText: String,
    val priority: PriorityLevel? = null,
    val iconResId: Int = R.drawable.pdf,
    val uriString: String = "",
    val path: String = "",
    val isBookmarked: Boolean = false,
    val isVaultSynced: Boolean = false
)

enum class PriorityFilter(val label: String, val level: PriorityLevel?) {
    ALL("All", null),
    BOOKMARKED("Bookmarked", null),
    IMPORTANT("High", PriorityLevel.IMPORTANT),
    NORMAL("Medium", PriorityLevel.NORMAL),
    LOW("Low", PriorityLevel.LOW)
}

@Composable
fun SavedScreen(
    modifier: Modifier = Modifier,
    priorityUpdateVersion: Int = 0,
    initialFilter: PriorityFilter = PriorityFilter.ALL,
    onBackClick: () -> Unit = {},
    onOpenFile: (SavedFileItem) -> Unit = {},
    onShareFileClick: (SavedFileItem) -> Unit = {},
    onMoreOptionsClick: (SavedFileItem) -> Unit = {},
    onMicClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val docRepo = remember { DocumentRepository(context) }
    val dbHelper = remember { LocalFileDatabaseHelper.getInstance(context) }

    val listState = rememberLazyListState()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember(initialFilter) { mutableStateOf(initialFilter) }
    LaunchedEffect(initialFilter) {
        selectedFilter = initialFilter
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var realFiles by remember { mutableStateOf<List<LocalFileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Multi-select & Batch Vault Move State
    var isMultiSelectMode by remember { mutableStateOf(false) }
    val selectedFiles = remember { mutableStateListOf<SavedFileItem>() }
    var isMovingToVault by remember { mutableStateOf(false) }
    var vaultMoveCurrentIndex by remember { mutableIntStateOf(0) }
    var vaultMoveTotalCount by remember { mutableIntStateOf(0) }
    var moveProgressMessage by remember { mutableStateOf("") }
    var showVaultConfirmDialog by remember { mutableStateOf(false) }
    var fileToDelete by remember { mutableStateOf<SavedFileItem?>(null) }
    var showBatchDeleteConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTrigger, priorityUpdateVersion) {
        isLoading = true
        withContext(Dispatchers.IO) {
            try {
                val serverResult = docRepo.getDocuments()
                serverResult.onSuccess { docs ->
                    LocalFileDatabaseHelper.getInstance(context).restoreServerDocuments(docs)
                }
            } catch (_: Exception) {}
        }
        val loaded = withContext(Dispatchers.IO) {
            LocalFileManager.getDeviceFiles(context)
        }
        delay(600)
        realFiles = loaded
        isLoading = false
    }

    // Only show documents explicitly bookmarked or explicitly assigned a priority
    val savedFiles = remember(realFiles) {
        realFiles.filter { it.isBookmarked || it.priority != null }.map { item ->
            SavedFileItem(
                title = item.title,
                size = item.sizeFormatted,
                dateText = item.dateText,
                priority = item.priority,
                iconResId = item.iconResId,
                uriString = item.uri.toString(),
                path = item.path,
                isBookmarked = item.isBookmarked,
                isVaultSynced = item.isVaultSynced
            )
        }
    }

    val filteredFiles = remember(savedFiles, searchQuery, selectedFilter) {
        savedFiles.filter { file ->
            val matchesSearch = file.title.contains(searchQuery, ignoreCase = true)
            val matchesPriority = when (selectedFilter) {
                PriorityFilter.ALL -> true
                PriorityFilter.BOOKMARKED -> file.isBookmarked
                else -> file.priority == selectedFilter.level
            }
            matchesSearch && matchesPriority
        }
    }

    fun toggleFileSelection(file: SavedFileItem) {
        if (selectedFiles.contains(file)) {
            selectedFiles.remove(file)
            if (selectedFiles.isEmpty()) {
                isMultiSelectMode = false
            }
        } else {
            selectedFiles.add(file)
        }
    }

    fun executeBatchVaultMove() {
        if (selectedFiles.isEmpty()) return
        isMovingToVault = true
        val filesToMove = selectedFiles.toList()
        vaultMoveCurrentIndex = 0
        vaultMoveTotalCount = filesToMove.size

        coroutineScope.launch {
            var successCount = 0
            var lastError: String? = null

            filesToMove.forEachIndexed { index, file ->
                vaultMoveCurrentIndex = index + 1
                moveProgressMessage = "Moving file ${index + 1} of ${filesToMove.size}: ${file.title}..."
                val result = docRepo.uploadToVault(
                    filePath = file.path,
                    uriString = file.uriString,
                    fileName = file.title,
                    priority = file.priority?.name
                )
                result.onSuccess {
                    val key = if (file.path.isNotBlank()) file.path else file.uriString
                    dbHelper.setVaultStatus(key, file.title, true)
                    successCount++
                }.onFailure { ex ->
                    lastError = ex.message
                }
            }

            isMovingToVault = false
            moveProgressMessage = ""

            if (successCount > 0) {
                val msg = if (successCount == 1) {
                    "1 file moved to IntelliSpace successfully!"
                } else {
                    "$successCount files moved to IntelliSpace successfully!"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                selectedFiles.clear()
                isMultiSelectMode = false
                refreshTrigger++
            } else {
                Toast.makeText(context, "Move failed: ${lastError ?: "Unknown error"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Confirmation Dialog for moving files to IntelliSpace
    if (showVaultConfirmDialog) {
        AlertDialog(
            onDismissRequest = { if (!isMovingToVault) showVaultConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFF10B981)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Move ${selectedFiles.size} File${if (selectedFiles.size > 1) "s" else ""} to IntelliSpace?",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column {
                    Text(
                        text = "Moving ${selectedFiles.size} document${if (selectedFiles.size > 1) "s" else ""} into the IntelliSpace enables complete text extraction, semantic RAG search, AI summarization, and interactive Q&A.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFF374151)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Selected for IntelliSpace:",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    selectedFiles.take(4).forEach { f ->
                        Text(
                            text = "• ${f.title}",
                            fontSize = 12.sp,
                            color = Color(0xFF4B5563),
                            maxLines = 1
                        )
                    }
                    if (selectedFiles.size > 4) {
                        Text(
                            text = "...and ${selectedFiles.size - 4} more documents",
                            fontSize = 12.sp,
                            color = Color(0xFF6B7280),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVaultConfirmDialog = false
                        executeBatchVaultMove()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (selectedFiles.size > 2) "Move ${selectedFiles.size} Files" else "Move to IntelliSpace",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showVaultConfirmDialog = false }) {
                    Text("Cancel", color = Color(0xFF6B7280))
                }
            }
        )
    }

    // Modal Progress Dialog while moving batch files to IntelliSpace
    if (isMovingToVault) {
        IntelliSpaceIndexingDialog(
            currentIndex = vaultMoveCurrentIndex,
            totalCount = vaultMoveTotalCount
        )
    }

    // Confirmation Dialog for deleting a single file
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

    // Confirmation Dialog for batch deleting selected files
    if (showBatchDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text("Delete ${selectedFiles.size} Files?", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = "Are you sure you want to permanently delete these ${selectedFiles.size} files from your device? This action cannot be undone.",
                    fontSize = 14.sp,
                    color = Color(0xFF4B5563)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchDeleteConfirmDialog = false
                        val targets = selectedFiles.toList()
                        var deletedCount = 0
                        targets.forEach { target ->
                            if (LocalFileManager.deleteLocalFile(context, target.path, target.uriString)) {
                                deletedCount++
                            }
                        }
                        selectedFiles.clear()
                        isMultiSelectMode = false
                        Toast.makeText(context, "$deletedCount files deleted", Toast.LENGTH_SHORT).show()
                        refreshTrigger++
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Delete All", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirmDialog = false }) {
                    Text("Cancel", color = Color(0xFF64748B))
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Bar
            if (isMultiSelectMode) {
                // Multi-selection Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            isMultiSelectMode = false
                            selectedFiles.clear()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Selection",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            text = "${selectedFiles.size} selected",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    TextButton(onClick = {
                        if (selectedFiles.size == filteredFiles.size && filteredFiles.isNotEmpty()) {
                            selectedFiles.clear()
                        } else {
                            selectedFiles.clear()
                            selectedFiles.addAll(filteredFiles)
                        }
                    }) {
                        Text(
                            text = if (selectedFiles.size == filteredFiles.size && filteredFiles.isNotEmpty()) "Deselect All" else "Select All",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                // Default Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Text(
                            text = "Saved Files",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AnimatedMicrophoneButton(
                            onClick = onMicClick,
                            buttonSize = 36.dp
                        )

                        AnimatedChecklistButton(
                            onClick = { isMultiSelectMode = true },
                            isSelected = isMultiSelectMode,
                            buttonSize = 36.dp
                        )

                        AnimatedRefreshButton(
                            onClick = { refreshTrigger++ },
                            isRefreshing = isLoading,
                            buttonSize = 36.dp
                        )
                    }
                }
            }

            // Search Bar & Filter Chips
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = if (isMultiSelectMode && selectedFiles.isNotEmpty()) 90.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                item {
                    // Search Input Box
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = Color(0xFF6B7280),
                            modifier = Modifier.size(20.dp)
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search saved documents...",
                                        fontSize = 14.sp,
                                        color = Color(0xFF9CA3AF)
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }
                }

                item {
                    // Priority & Bookmark Filter Chips Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PriorityFilter.values().forEach { filter ->
                            val isSelected = filter == selectedFilter
                            FilterChip(
                                filter = filter,
                                isSelected = isSelected,
                                onClick = { selectedFilter = filter }
                            )
                        }
                    }
                }

                // Loading state, Empty state, or Saved File Cards List
                if (isLoading) {
                    item {
                        val filterTitle = when (selectedFilter) {
                            PriorityFilter.ALL -> "Saved Documents"
                            PriorityFilter.BOOKMARKED -> "Bookmarked Documents"
                            PriorityFilter.IMPORTANT -> "High Priority Documents"
                            PriorityFilter.NORMAL -> "Medium Priority Documents"
                            PriorityFilter.LOW -> "Low Priority Documents"
                        }
                        FilesLoadingCard(
                            title = filterTitle,
                            loadingText = "Loading saved files..."
                        )
                    }
                } else if (filteredFiles.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Empty",
                                tint = Color(0xFF9CA3AF),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val emptyTitle = when {
                                searchQuery.isNotBlank() -> "No files match \"$searchQuery\""
                                selectedFilter == PriorityFilter.IMPORTANT -> "No High priority files yet"
                                selectedFilter == PriorityFilter.NORMAL -> "No Medium priority files yet"
                                selectedFilter == PriorityFilter.LOW -> "No Low priority files yet"
                                selectedFilter == PriorityFilter.BOOKMARKED -> "No bookmarked files yet"
                                else -> "No saved documents yet"
                            }
                            val emptySubtitle = when {
                                searchQuery.isNotBlank() -> "Try searching with a different term."
                                selectedFilter != PriorityFilter.ALL -> "Files assigned this priority will appear here."
                                else -> "Assign a priority to a document to view it here."
                            }
                            Text(
                                text = emptyTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = emptySubtitle,
                                fontSize = 13.sp,
                                color = Color(0xFF6B7280),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Saved File Cards List
                items(filteredFiles) { file ->
                    val isSelected = selectedFiles.contains(file)
                    SavedFileCard(
                        file = file,
                        isMultiSelectMode = isMultiSelectMode,
                        isSelected = isSelected,
                        onClick = {
                            if (isMultiSelectMode) {
                                toggleFileSelection(file)
                            }
                        },
                        onLongClick = {
                            if (!isMultiSelectMode) {
                                isMultiSelectMode = true
                                selectedFiles.add(file)
                            } else {
                                toggleFileSelection(file)
                            }
                        },
                        onOpenClick = { onOpenFile(file) },
                        onShareClick = { onShareFileClick(file) },
                        onToggleBookmark = {
                            val key = if (file.path.isNotBlank()) file.path else file.uriString
                            val newBookmarked = !file.isBookmarked
                            dbHelper.setBookmarked(key, file.title, newBookmarked)
                            Toast.makeText(
                                context,
                                if (newBookmarked) "Added to Bookmarks" else "Removed from Bookmarks",
                                Toast.LENGTH_SHORT
                            ).show()
                            refreshTrigger++
                        },
                        onDeleteClick = { fileToDelete = file }
                    )
                }
            }

            DraggableScrollbar(
                state = listState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 8.dp, bottom = 8.dp)
            )
        }
        }

        // Floating Bottom Action Bar for Multi-selection & Move to IntelliSpace
        AnimatedVisibility(
            visible = isMultiSelectMode && selectedFiles.isNotEmpty(),
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 10.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedFiles.size} document${if (selectedFiles.size > 1) "s" else ""} selected",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (selectedFiles.size > 2) "Ready for batch IntelliSpace move" else "Ready to move into IntelliSpace",
                            fontSize = 12.sp,
                            color = Color(0xFF6B7280)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { showBatchDeleteConfirmDialog = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFEE2E2))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Selected",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Button(
                            onClick = { showVaultConfirmDialog = true },
                            enabled = !isMovingToVault,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (selectedFiles.size > 2) "Move ${selectedFiles.size} to IntelliSpace"
                                else if (selectedFiles.size == 2) "Move 2 to IntelliSpace"
                                else "Move to IntelliSpace",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilterChip(
    filter: PriorityFilter,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chipScale by animateFloatAsState(
        targetValue = if (isSelected) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
        label = "chipScale"
    )
    val backgroundColor = when (filter) {
        PriorityFilter.ALL -> if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
        PriorityFilter.BOOKMARKED -> if (isSelected) Color(0xFF6C5CE7) else Color(0xFFF3F0FF)
        PriorityFilter.IMPORTANT -> if (isSelected) Color(0xFFFFE2EA) else Color(0xFFFFF0F3)
        PriorityFilter.NORMAL -> if (isSelected) Color(0xFFFFF2D6) else Color(0xFFFFFDF5)
        PriorityFilter.LOW -> if (isSelected) Color(0xFFDCFCE7) else Color(0xFFF0FDF5)
    }

    val textColor = when (filter) {
        PriorityFilter.ALL -> if (isSelected) Color.White else Color(0xFF4B5563)
        PriorityFilter.BOOKMARKED -> if (isSelected) Color.White else Color(0xFF6C5CE7)
        PriorityFilter.IMPORTANT -> Color(0xFFE11D48)
        PriorityFilter.NORMAL -> Color(0xFFD97706)
        PriorityFilter.LOW -> Color(0xFF059669)
    }

    val borderColor = when (filter) {
        PriorityFilter.ALL -> Color.Transparent
        PriorityFilter.BOOKMARKED -> if (isSelected) Color(0xFF6C5CE7) else Color(0xFFD8B4FE)
        PriorityFilter.IMPORTANT -> if (isSelected) Color(0xFFFFA0B4) else Color(0xFFFFA0B4).copy(alpha = 0.5f)
        PriorityFilter.NORMAL -> if (isSelected) Color(0xFFF6C768) else Color(0xFFF6C768).copy(alpha = 0.5f)
        PriorityFilter.LOW -> if (isSelected) Color(0xFF86EFAC) else Color(0xFF86EFAC).copy(alpha = 0.5f)
    }

    Box(
        modifier = modifier
            .graphicsLayer(scaleX = chipScale, scaleY = chipScale)
            .clip(CircleShape)
            .background(backgroundColor)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (filter == PriorityFilter.BOOKMARKED) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = filter.label,
                    tint = textColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            } else if (filter.level != null) {
                Image(
                    painter = painterResource(id = filter.level.badgeResId),
                    contentDescription = filter.label,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = filter.label,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }
    }
}

@Composable
fun SavedFileCard(
    file: SavedFileItem,
    isMultiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onOpenClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmark: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isMenuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
            .border(
                width = if (isSelected) 1.5.dp else 0.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(18.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isMultiSelectMode) {
            val checkScale by animateFloatAsState(
                targetValue = if (isSelected) 1.0f else 0.2f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "checkScale"
            )

            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .border(2.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFFD1D5DB), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp).graphicsLayer(scaleX = checkScale, scaleY = checkScale)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Image(
            painter = painterResource(id = file.iconResId),
            contentDescription = "File Type Icon",
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = file.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = "${file.size} · ${file.dateText}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                if (file.priority != null) {
                    PriorityTag(priority = file.priority)
                }
                if (file.isBookmarked) {
                    if (file.priority != null) Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFF3F0FF),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD8B4FE))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = "Bookmarked",
                                tint = Color(0xFF6C5CE7),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Bookmarked",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF6C5CE7)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (!isMultiSelectMode) {
            Button(
                onClick = onOpenClick,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(
                    text = "Open",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box {
                IconButton(
                    onClick = { isMenuOpen = true },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More Options",
                        tint = Color(0xFF374151),
                        modifier = Modifier.size(18.dp)
                    )
                }

                SavedFileOptionsDropdownMenu(
                    expanded = isMenuOpen,
                    isBookmarked = file.isBookmarked,
                    onDismissRequest = { isMenuOpen = false },
                    onShareClick = onShareClick,
                    onToggleBookmark = onToggleBookmark,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
fun SavedFileOptionsDropdownMenu(
    expanded: Boolean,
    isBookmarked: Boolean = false,
    onDismissRequest: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmark: () -> Unit = {},
    onDeleteClick: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest
    ) {
        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Outlined.BookmarkRemove else Icons.Default.Bookmark,
                        contentDescription = if (isBookmarked) "Remove Bookmark" else "Bookmark",
                        tint = Color(0xFF6C5CE7),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isBookmarked) "Remove Bookmark" else "Bookmark",
                        fontSize = 14.sp,
                        color = Color(0xFF374151)
                    )
                }
            },
            onClick = {
                onDismissRequest()
                onToggleBookmark()
            }
        )

        HorizontalDivider(color = Color(0xFFF3F4F6))

        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share",
                        tint = Color(0xFF374151),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Share",
                        fontSize = 14.sp,
                        color = Color(0xFF374151)
                    )
                }
            },
            onClick = {
                onDismissRequest()
                onShareClick()
            }
        )

        HorizontalDivider(color = Color(0xFFF3F4F6))

        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Delete",
                        fontSize = 14.sp,
                        color = Color(0xFFEF4444)
                    )
                }
            },
            onClick = {
                onDismissRequest()
                onDeleteClick()
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
fun SavedScreenPreview() {
    SavedScreen()
}
