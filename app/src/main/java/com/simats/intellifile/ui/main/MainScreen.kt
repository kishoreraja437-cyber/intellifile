package com.simats.intellifile.ui.main

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import com.simats.intellifile.ui.reminders.ReminderDashboardScreen

import androidx.compose.animation.AnimatedContent

import androidx.compose.animation.core.Animatable

import androidx.compose.animation.core.Spring

import androidx.compose.animation.core.animateDpAsState

import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.animation.core.spring

import androidx.compose.animation.core.tween

import androidx.compose.animation.fadeIn

import androidx.compose.animation.fadeOut

import androidx.compose.animation.scaleIn

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

import androidx.compose.foundation.Canvas

import androidx.compose.foundation.background

import androidx.compose.foundation.border

import androidx.compose.foundation.clickable

import androidx.compose.foundation.interaction.MutableInteractionSource

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.filled.AutoAwesome

import androidx.compose.material.icons.filled.Bookmark

import androidx.compose.material.icons.filled.Favorite

import androidx.compose.material.icons.filled.Folder

import androidx.compose.material.icons.filled.Home

import androidx.compose.material.icons.filled.Person

import androidx.compose.material.icons.outlined.AutoAwesome

import androidx.compose.material.icons.outlined.BookmarkBorder

import androidx.compose.material.icons.outlined.FavoriteBorder

import androidx.compose.material.icons.outlined.Folder

import androidx.compose.material.icons.outlined.Home

import androidx.compose.material.icons.outlined.Person

import androidx.compose.material3.Icon

import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.Scaffold

import androidx.compose.material3.Text

import androidx.compose.runtime.*

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

import androidx.compose.ui.draw.clip

import androidx.compose.ui.draw.shadow

import androidx.compose.ui.geometry.Offset

import androidx.compose.ui.geometry.Size

import androidx.compose.ui.graphics.Brush

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.Path

import androidx.compose.ui.graphics.drawscope.Stroke

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.tooling.preview.Preview

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp

import android.net.Uri

import com.simats.intellifile.R

import com.simats.intellifile.data.local.LocalFileDatabaseHelper

import com.simats.intellifile.data.manager.LocalFileManager

import com.simats.intellifile.data.model.LocalFileItem

import com.simats.intellifile.ui.about.AboutScreen

import com.simats.intellifile.ui.ai.AiChatHistoryScreen

import com.simats.intellifile.ui.ai.AiScreen
import com.simats.intellifile.ui.voice.VoiceAssistantModal


import com.simats.intellifile.ui.detail.FileDetailData
import com.simats.intellifile.ui.detail.FileDetailScreen
import com.simats.intellifile.ui.dialog.ZipExtractionDialog
import com.simats.intellifile.ui.files.ExtractedFolderViewerScreen
import java.io.File

import com.simats.intellifile.ui.feedback.FeedbackScreen

import com.simats.intellifile.ui.feedback.FeedbackSuccessScreen

import com.simats.intellifile.ui.files.MyFilesScreen

import com.simats.intellifile.ui.home.HomeScreen

import com.simats.intellifile.ui.home.PriorityLevel

import com.simats.intellifile.ui.home.RecentFilesScreen

import com.simats.intellifile.ui.notifications.NotificationsScreen

import com.simats.intellifile.ui.permission.FilePermissionsDetailScreen

import com.simats.intellifile.ui.profile.ProfileScreen

import com.simats.intellifile.ui.saved.FileSavedSuccessScreen

import com.simats.intellifile.ui.saved.PriorityFilter
import com.simats.intellifile.ui.security.AppLockSettingsScreen

import com.simats.intellifile.ui.saved.SavedScreen

import com.simats.intellifile.ui.share.ShareFileScreen

import com.simats.intellifile.ui.support.ContactSupportScreen

import com.simats.intellifile.ui.support.ContactUsSuccessScreen

import com.simats.intellifile.ui.support.HelpSupportScreen

import com.simats.intellifile.ui.theme.AppThemeMode

import com.simats.intellifile.ui.theme.ThemeSettingsScreen

import com.simats.intellifile.ui.storage.PhoneStorageScreen
import com.simats.intellifile.ui.duplicate.DuplicateFilesScreen
import com.simats.intellifile.ui.viewer.DocumentDownloadHelper
import com.simats.intellifile.ui.viewer.DocumentViewerScreen
import com.simats.intellifile.ui.viewer.ppt.PPTViewerScreen



enum class BottomNavItem(

    val title: String,

    val selectedIcon: ImageVector,

    val unselectedIcon: ImageVector

) {

    HOME("Home", Icons.Default.Home, Icons.Outlined.Home),

    AI("AI", Icons.Default.AutoAwesome, Icons.Outlined.AutoAwesome),

    FILES("Files", Icons.Default.Folder, Icons.Outlined.Folder),

    SAVED("Saved", Icons.Default.Bookmark, Icons.Outlined.BookmarkBorder),

    PROFILE("Profile", Icons.Default.Person, Icons.Outlined.Person)

}



@Composable

fun MainScreen(

    currentThemeMode: AppThemeMode = AppThemeMode.LIGHT,

    onThemeChanged: (AppThemeMode) -> Unit = {},

    onLogout: () -> Unit = {}

) {

    val context = LocalContext.current

    val sessionManager = remember { com.simats.intellifile.data.session.SessionManager(context) }
    val chatViewModel: com.simats.intellifile.ui.ai.ChatViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val priorityUpdateVersion by chatViewModel.priorityUpdateVersion.collectAsState()

    var selectedTab by remember { mutableStateOf(BottomNavItem.HOME) }
    var visitedTabs by remember { mutableStateOf(setOf(BottomNavItem.HOME)) }

    var savedPriorityFilter by remember { mutableStateOf(PriorityFilter.ALL) }
    var savedFilterVersion by remember { mutableIntStateOf(0) }



    // Secondary Screen States

    var isRecentFilesOpen by remember { mutableStateOf(false) }

    var isAiHistoryOpen by remember { mutableStateOf(false) }

    var activeAiConversationId by remember { mutableStateOf<String?>(null) }
    var isVoiceAssistantOpen by remember { mutableStateOf(false) }

    var homeVoiceSearchQuery by remember { mutableStateOf("") }


    var selectedDetailFile by remember { mutableStateOf<FileDetailData?>(null) }
    var activeExtractedFolder by remember { mutableStateOf<File?>(null) }
    var zipToExtract by remember { mutableStateOf<FileDetailData?>(null) }

    var isDocumentViewerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(isDocumentViewerOpen) {
        if (!isDocumentViewerOpen) {
            (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    var isFileSavedSuccessOpen by remember { mutableStateOf(false) }

    var isShareOpen by remember { mutableStateOf(false) }

    var isFilePermissionsOpen by remember { mutableStateOf(false) }

    var isNotificationsOpen by remember { mutableStateOf(false) }

    var isAppLockSettingsOpen by remember { mutableStateOf(false) }

    var isThemeOpen by remember { mutableStateOf(false) }

    var isAboutOpen by remember { mutableStateOf(false) }

    var isHelpSupportOpen by remember { mutableStateOf(false) }

    var isContactSupportOpen by remember { mutableStateOf(false) }

    var isContactSuccessOpen by remember { mutableStateOf(false) }

    var isFeedbackOpen by remember { mutableStateOf(false) }

    var isFeedbackSuccessOpen by remember { mutableStateOf(false) }

    var isPhoneStorageOpen by remember { mutableStateOf(false) }

    var isDuplicateDetectiveOpen by remember { mutableStateOf(false) }

    var isReminderDashboardOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val act = context as? Activity
        if (act?.intent?.getStringExtra("navigate_to") == "reminder_dashboard") {
            isReminderDashboardOpen = true
            act.intent.removeExtra("navigate_to")
        }
    }



    val tabBackStack = remember { mutableStateListOf(BottomNavItem.HOME) }

    fun navigateToTab(newTab: BottomNavItem) {
        if (selectedTab != newTab) {
            tabBackStack.remove(newTab)
            tabBackStack.add(newTab)
            selectedTab = newTab
        }
        visitedTabs = visitedTabs + newTab
        isVoiceAssistantOpen = false
        isRecentFilesOpen = false
        isAiHistoryOpen = false
        activeExtractedFolder = null
        zipToExtract = null
        selectedDetailFile = null
        isDocumentViewerOpen = false
        isFileSavedSuccessOpen = false
        isShareOpen = false
        isFilePermissionsOpen = false
        isNotificationsOpen = false
        isAppLockSettingsOpen = false
        isThemeOpen = false
        isAboutOpen = false
        isHelpSupportOpen = false
        isContactSupportOpen = false
        isContactSuccessOpen = false
        isFeedbackOpen = false
        isFeedbackSuccessOpen = false
        isPhoneStorageOpen = false
        isDuplicateDetectiveOpen = false
        isReminderDashboardOpen = false
    }

    fun handleGoBack() {
        isVoiceAssistantOpen = false
        when {
            isShareOpen -> isShareOpen = false
            isFileSavedSuccessOpen -> isFileSavedSuccessOpen = false
            isDocumentViewerOpen -> {
                (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                isDocumentViewerOpen = false
                selectedDetailFile = null
            }
            isReminderDashboardOpen -> isReminderDashboardOpen = false
            isDuplicateDetectiveOpen -> isDuplicateDetectiveOpen = false
            isPhoneStorageOpen -> isPhoneStorageOpen = false
            zipToExtract != null -> zipToExtract = null
            activeExtractedFolder != null -> activeExtractedFolder = null
            isFeedbackSuccessOpen -> isFeedbackSuccessOpen = false
            isFeedbackOpen -> isFeedbackOpen = false
            isContactSuccessOpen -> isContactSuccessOpen = false
            isContactSupportOpen -> isContactSupportOpen = false
            isHelpSupportOpen -> isHelpSupportOpen = false
            isAboutOpen -> isAboutOpen = false
            isThemeOpen -> isThemeOpen = false
            isAppLockSettingsOpen -> isAppLockSettingsOpen = false
            isNotificationsOpen -> isNotificationsOpen = false
            isFilePermissionsOpen -> isFilePermissionsOpen = false
            selectedDetailFile != null -> selectedDetailFile = null
            isAiHistoryOpen -> isAiHistoryOpen = false
            isRecentFilesOpen -> isRecentFilesOpen = false
            tabBackStack.size > 1 -> {
                tabBackStack.removeAt(tabBackStack.lastIndex)
                selectedTab = tabBackStack.last()
                visitedTabs = visitedTabs + selectedTab
            }
            selectedTab != BottomNavItem.HOME -> {
                selectedTab = BottomNavItem.HOME
                tabBackStack.clear()
                tabBackStack.add(BottomNavItem.HOME)
                visitedTabs = visitedTabs + BottomNavItem.HOME
            }
        }
    }

    val isOverlayScreenOpen = isVoiceAssistantOpen || isRecentFilesOpen || isAiHistoryOpen || selectedDetailFile != null ||
            activeExtractedFolder != null ||
            isDocumentViewerOpen || isFileSavedSuccessOpen || isShareOpen || isFilePermissionsOpen ||
            isNotificationsOpen || isAppLockSettingsOpen || isThemeOpen || isAboutOpen ||
            isHelpSupportOpen || isContactSupportOpen || isContactSuccessOpen ||
            isFeedbackOpen || isFeedbackSuccessOpen || isDuplicateDetectiveOpen || isPhoneStorageOpen || isReminderDashboardOpen

    // System Back Press Handler
    BackHandler(
        enabled = isOverlayScreenOpen || selectedTab != BottomNavItem.HOME || tabBackStack.size > 1
    ) {
        handleGoBack()
    }



    Scaffold(

        bottomBar = {

            if (!isOverlayScreenOpen) {

                BottomNavigationBar(
                    selectedTab = selectedTab,
                    onTabSelected = { newTab ->
                        if (newTab == BottomNavItem.SAVED) {
                            savedPriorityFilter = PriorityFilter.ALL
                            savedFilterVersion++
                        }
                        navigateToTab(newTab)
                    }
                )

            }

        }

    ) { innerPadding ->

        val currentNavigationKey = when {

            isShareOpen -> "share"

            isFileSavedSuccessOpen -> "file_saved_success"

            isDocumentViewerOpen -> "document_viewer"

            isDuplicateDetectiveOpen -> "duplicate_detective"

            isPhoneStorageOpen -> "phone_storage"

            isReminderDashboardOpen -> "reminder_dashboard"

            isFeedbackSuccessOpen -> "feedback_success"

            isFeedbackOpen -> "feedback"

            isContactSuccessOpen -> "contact_success"

            isContactSupportOpen -> "contact_support"

            isHelpSupportOpen -> "help_support"

            isAboutOpen -> "about"

            isThemeOpen -> "theme"

            isNotificationsOpen -> "notifications"

            isAppLockSettingsOpen -> "app_lock"

            isFilePermissionsOpen -> "file_permissions"

            selectedDetailFile != null -> "file_detail_${selectedDetailFile?.fileName}"

            isAiHistoryOpen -> "ai_history"

            isRecentFilesOpen -> "recent_files"

            else -> "tabs"

        }



        Box(

            modifier = Modifier

                .fillMaxSize()

                .padding(innerPadding)

        ) {

            AnimatedContent(

                targetState = currentNavigationKey,

                transitionSpec = {
                    if (targetState != "tabs" && initialState == "tabs") {
                        // Entering an overlay screen from tabs
                        (slideInVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { fullHeight -> (fullHeight * 0.08f).toInt() } +
                            fadeIn(animationSpec = tween(180)))
                            .togetherWith(
                                fadeOut(animationSpec = tween(140))
                            )
                    } else if (targetState == "tabs" && initialState != "tabs") {
                        // Returning from overlay screen back to tabs
                        fadeIn(animationSpec = tween(180))
                            .togetherWith(
                                slideOutVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)) { fullHeight -> (fullHeight * 0.08f).toInt() } +
                                fadeOut(animationSpec = tween(160))
                            )
                    } else {
                        // Overlay to overlay transition
                        fadeIn(animationSpec = tween(180))
                            .togetherWith(
                                fadeOut(animationSpec = tween(140))
                            )
                    }
                },
                label = "mainScreenTransition"

            ) { navKey ->

                when (navKey) {

                    "duplicate_detective" -> DuplicateFilesScreen(
                        onBackClick = { isDuplicateDetectiveOpen = false }
                    )

                    "reminder_dashboard" -> ReminderDashboardScreen(
                        onBackClick = { isReminderDashboardOpen = false },
                        onOpenFile = { fileName, uriString, filePath ->
                            val ext = fileName.substringAfterLast('.', "").uppercase()
                            selectedDetailFile = FileDetailData(
                                fileName = fileName,
                                fileSize = "",
                                fileType = "$ext Document",
                                createdDate = "",
                                modifiedDate = "",
                                path = filePath,
                                uriString = uriString,
                                iconResId = LocalFileManager.resolveIconResId(LocalFileManager.resolveFormat(fileName, null))
                            )
                            isDocumentViewerOpen = true
                        }
                    )

                    "phone_storage" -> PhoneStorageScreen(
                        onBackClick = { isPhoneStorageOpen = false }
                    )

                    "recent_files" -> RecentFilesScreen(

                        onBackClick = { handleGoBack() },

                        onMicClick = { isVoiceAssistantOpen = true },

                        onFileClick = { file ->

                            selectedDetailFile = FileDetailData(

                                fileName = file.title,

                                fileSize = file.size,

                                fileType = "${file.format} Document",

                                createdDate = file.dateText,

                                modifiedDate = file.dateText,

                                priority = file.priority,

                                iconResId = file.iconResId,

                                uriString = file.uriString,

                                path = file.path,

                                isVaultSynced = file.isVaultSynced

                            )

                        },

                        onShareFileClick = { file ->

                            selectedDetailFile = FileDetailData(

                                fileName = file.title,

                                fileSize = file.size,

                                fileType = "${file.format} Document",

                                priority = file.priority,

                                iconResId = file.iconResId,

                                uriString = file.uriString,

                                path = file.path,

                                isVaultSynced = file.isVaultSynced

                            )

                            isShareOpen = true

                        }

                    )



                    "document_viewer" -> {
                        val format = selectedDetailFile?.fileType?.substringBefore(" ")?.uppercase() ?: "PDF"
                        val name = selectedDetailFile?.fileName ?: "Document.pdf"
                        val key = if (!selectedDetailFile?.path.isNullOrBlank()) selectedDetailFile!!.path else (selectedDetailFile?.uriString ?: "")
                        LaunchedEffect(key, name) {
                            if (key.isNotBlank()) {
                                LocalFileDatabaseHelper.getInstance(context).recordFileOpened(key, name)
                            }
                        }
                        val isPresentation = format in listOf("PPT", "PPTX", "PPS", "PPSX", "POT", "POTX") ||
                                name.endsWith(".pptx", ignoreCase = true) ||
                                name.endsWith(".ppt", ignoreCase = true)

                        if (isPresentation) {
                            PPTViewerScreen(
                                fileName = name,
                                filePath = selectedDetailFile?.path ?: "",
                                fileUriString = selectedDetailFile?.uriString ?: "",
                                onBackClick = {
                                    (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    isDocumentViewerOpen = false
                                    if (selectedTab == BottomNavItem.AI || selectedTab == BottomNavItem.FILES) {
                                        selectedDetailFile = null
                                    }
                                },
                                onShareClick = {
                                    selectedDetailFile?.let { f ->
                                        DocumentDownloadHelper.shareDocumentWithSystem(
                                            context = context,
                                            fileName = f.fileName,
                                            fileUriString = f.uriString,
                                            filePath = f.path
                                        )
                                    }
                                }
                            )
                        } else {
                            DocumentViewerScreen(
                                fileName = selectedDetailFile?.fileName ?: "Document.pdf",
                                filePath = selectedDetailFile?.path ?: "",
                                fileUriString = selectedDetailFile?.uriString ?: "",
                                fileFormat = selectedDetailFile?.fileType?.substringBefore(" ") ?: "PDF",
                                totalPages = 1,
                                onBackClick = {
                                    (context as? Activity)?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    isDocumentViewerOpen = false
                                    if (selectedTab == BottomNavItem.AI || selectedTab == BottomNavItem.FILES) {
                                        selectedDetailFile = null
                                    }
                                },
                                onShareClick = {
                                    selectedDetailFile?.let { f ->
                                        DocumentDownloadHelper.shareDocumentWithSystem(
                                            context = context,
                                            fileName = f.fileName,
                                            fileUriString = f.uriString,
                                            filePath = f.path
                                        )
                                    }
                                },
                                onMoreClick = { isShareOpen = true },
                                onSetPriorityClick = {
                                    isDocumentViewerOpen = false
                                },
                                onConfirmSave = {
                                    selectedDetailFile?.let { f ->
                                        val key = if (f.path.isNotBlank()) f.path else f.uriString
                                        if (key.isNotBlank()) {
                                            LocalFileDatabaseHelper.getInstance(context).toggleBookmark(key, f.fileName)
                                            android.widget.Toast.makeText(context, "Saved to Bookmarks", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }



                    "file_saved_success" -> FileSavedSuccessScreen(

                        fileName = selectedDetailFile?.fileName ?: "Document.pdf",

                        fileSize = selectedDetailFile?.fileSize ?: "0 KB",

                        priority = selectedDetailFile?.priority ?: PriorityLevel.NORMAL,

                        onBackClick = { isFileSavedSuccessOpen = false },

                        onViewSavedClick = {

                            isFileSavedSuccessOpen = false

                            selectedDetailFile = null

                            isDocumentViewerOpen = false

                            navigateToTab(BottomNavItem.SAVED)

                        },

                        onGoToHomeClick = {

                            isFileSavedSuccessOpen = false

                            selectedDetailFile = null

                            isDocumentViewerOpen = false

                            navigateToTab(BottomNavItem.HOME)

                        }

                    )



                    "ai_history" -> AiChatHistoryScreen(
                        chatViewModel = chatViewModel,
                        onBackClick = { isAiHistoryOpen = false },

                        onNewChatClick = {
                            chatViewModel.startNewChat()
                            activeAiConversationId = null
                            isAiHistoryOpen = false
                            navigateToTab(BottomNavItem.AI)
                        },

                        onClearHistoryClick = {

                            activeAiConversationId = null

                        },

                        onDeleteIndividualClick = { deletedItem ->

                            if (activeAiConversationId == deletedItem.id) {

                                activeAiConversationId = null

                            }

                        },

                        onHistoryItemClick = { historyItem ->

                            chatViewModel.loadConversation(historyItem.id)

                            activeAiConversationId = historyItem.id

                            isAiHistoryOpen = false

                            navigateToTab(BottomNavItem.AI)

                        }

                    )



                    "share" -> ShareFileScreen(

                        fileName = selectedDetailFile?.fileName ?: "Document.pdf",

                        fileSize = selectedDetailFile?.fileSize ?: "0 KB",

                        fileFormat = selectedDetailFile?.fileType ?: "Document",

                        iconResId = selectedDetailFile?.iconResId ?: R.drawable.pdf,

                        filePath = selectedDetailFile?.path ?: "",

                        fileUriString = selectedDetailFile?.uriString ?: "",

                        onBackClick = { isShareOpen = false },

                        onShareOptionClick = { /* Share option clicked */ }

                    )



                    "file_permissions" -> FilePermissionsDetailScreen(

                        onBackClick = { isFilePermissionsOpen = false },

                        onManageAccessClick = {

                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {

                                try {

                                    val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {

                                        data = android.net.Uri.parse("package:${context.packageName}")

                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

                                    }

                                    context.startActivity(intent)

                                } catch (e: Exception) {

                                    val intent = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {

                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

                                    }

                                    context.startActivity(intent)

                                }

                            } else {

                                val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {

                                    data = android.net.Uri.parse("package:${context.packageName}")

                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

                                }

                                context.startActivity(intent)

                            }

                        },

                        onSelectFilesClick = {
                            isFilePermissionsOpen = false
                            navigateToTab(BottomNavItem.FILES)
                        }

                    )



                    "notifications" -> NotificationsScreen(

                        onBackClick = { isNotificationsOpen = false },

                        onSaveSettingsClick = { isNotificationsOpen = false }

                    )



                    "app_lock" -> AppLockSettingsScreen(

                        onBackClick = { isAppLockSettingsOpen = false }

                    )



                    "theme" -> ThemeSettingsScreen(

                        initialThemeMode = currentThemeMode,

                        onBackClick = { isThemeOpen = false },

                        onSaveTheme = { newTheme ->

                            onThemeChanged(newTheme)

                            isThemeOpen = false

                        }

                    )



                    "about" -> AboutScreen(

                        onBackClick = { isAboutOpen = false }

                    )



                    "help_support" -> HelpSupportScreen(

                        onBackClick = { isHelpSupportOpen = false },

                        onContactSupportClick = { isContactSupportOpen = true },

                        onSendFeedbackClick = { isFeedbackOpen = true }

                    )



                    "contact_support" -> ContactSupportScreen(

                        onBackClick = { isContactSupportOpen = false },

                        onSendMessageClick = { _, _, _, _ ->

                            isContactSupportOpen = false

                            isContactSuccessOpen = true

                        }

                    )



                    "contact_success" -> ContactUsSuccessScreen(

                        onBackClick = { isContactSuccessOpen = false },

                        onBackToContactUsClick = { isContactSuccessOpen = false },

                        onGoToHomeClick = {

                            isContactSuccessOpen = false

                            navigateToTab(BottomNavItem.HOME)

                        }

                    )



                    "feedback" -> FeedbackScreen(

                        onBackClick = { isFeedbackOpen = false },

                        onSubmitFeedbackClick = { _, _, _, _ ->

                            isFeedbackOpen = false

                            isFeedbackSuccessOpen = true

                        }

                    )



                    "feedback_success" -> FeedbackSuccessScreen(

                        onBackClick = { isFeedbackSuccessOpen = false },

                        onBackToFeedbackClick = { isFeedbackSuccessOpen = false },

                        onGoToHomeClick = {

                            isFeedbackSuccessOpen = false

                            navigateToTab(BottomNavItem.HOME)

                        }

                    )



                    else -> when {
                        selectedDetailFile != null -> FileDetailScreen(
                            fileData = selectedDetailFile!!,
                            onBackClick = { selectedDetailFile = null },
                            onOpenFileClick = {
                                val key = if (selectedDetailFile!!.path.isNotBlank()) selectedDetailFile!!.path else selectedDetailFile!!.uriString
                                LocalFileDatabaseHelper.getInstance(context).recordFileOpened(key, selectedDetailFile!!.fileName)
                                isDocumentViewerOpen = true
                            },
                            onShareClick = { isShareOpen = true },
                            onMoreOptionsClick = { isShareOpen = true },
                            onSetPriorityClick = {},
                            onPriorityChanged = { newPriority ->
                                selectedDetailFile = selectedDetailFile?.copy(priority = newPriority)
                            },
                            onExtractZipClick = { zipToExtract = it },
                            onOpenExtractedFolderClick = { activeExtractedFolder = it }
                        )

                        activeExtractedFolder != null -> ExtractedFolderViewerScreen(
                            rootFolder = activeExtractedFolder!!,
                            onBackClick = { activeExtractedFolder = null },
                            onOpenFileDetails = { fileItem ->
                                selectedDetailFile = fileItem
                            },
                            onOpenDirectViewer = { localItem ->
                                val ext = localItem.title.substringAfterLast('.', "").uppercase()
                                selectedDetailFile = FileDetailData(
                                    fileName = localItem.title,
                                    fileSize = localItem.sizeFormatted,
                                    fileType = "${if (ext.isNotBlank()) ext else localItem.format} Document",
                                    path = localItem.path,
                                    uriString = localItem.uri.toString(),
                                    iconResId = localItem.iconResId
                                )
                                isDocumentViewerOpen = true
                            },
                            onShareFile = { localItem ->
                                LocalFileManager.shareFileWithSystem(context, localItem)
                            }
                        )



                        else -> {
                            val allTabs = remember {
                                listOf(
                                    BottomNavItem.HOME,
                                    BottomNavItem.AI,
                                    BottomNavItem.FILES,
                                    BottomNavItem.SAVED,
                                    BottomNavItem.PROFILE
                                )
                            }

                            Box(modifier = Modifier.fillMaxSize()) {
                                allTabs.forEach { tab ->
                                    if (tab in visitedTabs) {
                                        val isCurrent = tab == selectedTab
                                        val tabAlpha by animateFloatAsState(
                                            targetValue = if (isCurrent) 1f else 0f,
                                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                            label = "tabAlpha_${tab.name}"
                                        )
                                        val tabTranslationX by animateFloatAsState(
                                            targetValue = if (isCurrent) 0f else (if (tab.ordinal > selectedTab.ordinal) 30f else -30f),
                                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                            label = "tabTrans_${tab.name}"
                                        )

                                        if (tabAlpha > 0f || isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .zIndex(if (isCurrent) 1f else 0f)
                                                    .graphicsLayer {
                                                        alpha = tabAlpha
                                                        translationX = tabTranslationX
                                                    }
                                                    .then(
                                                        if (!isCurrent) Modifier.clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null,
                                                            onClick = {}
                                                        ) else Modifier
                                                    )
                                            ) {
                                                when (tab) {
                                                    BottomNavItem.HOME -> HomeScreen(
                                                        priorityUpdateVersion = priorityUpdateVersion,
                                                        externalSearchQuery = homeVoiceSearchQuery,
                                                        onSeeAllClick = { isRecentFilesOpen = true },
                                                        onFileClick = { file ->
                                                            selectedDetailFile = FileDetailData(
                                                                fileName = file.title,
                                                                fileSize = file.size,
                                                                fileType = "${file.format} Document",
                                                                createdDate = file.dateText,
                                                                modifiedDate = file.dateText,
                                                                priority = file.priority,
                                                                iconResId = file.iconResId,
                                                                uriString = file.uriString,
                                                                path = file.path,
                                                                isVaultSynced = file.isVaultSynced
                                                            )
                                                        },
                                                        onShareFileClick = { file ->
                                                            selectedDetailFile = FileDetailData(
                                                                fileName = file.title,
                                                                fileSize = file.size,
                                                                fileType = "${file.format} Document",
                                                                createdDate = file.dateText,
                                                                modifiedDate = file.dateText,
                                                                priority = file.priority,
                                                                iconResId = file.iconResId,
                                                                uriString = file.uriString,
                                                                path = file.path,
                                                                isVaultSynced = file.isVaultSynced
                                                            )
                                                            isShareOpen = true
                                                        },
                                                        onPriorityCardClick = { priorityLevel ->
                                                            savedPriorityFilter = when (priorityLevel) {
                                                                PriorityLevel.IMPORTANT -> PriorityFilter.IMPORTANT
                                                                PriorityLevel.NORMAL -> PriorityFilter.NORMAL
                                                                PriorityLevel.LOW -> PriorityFilter.LOW
                                                            }
                                                            savedFilterVersion++
                                                            navigateToTab(BottomNavItem.SAVED)
                                                        },
                                                        onMicClick = { isVoiceAssistantOpen = true },
                                                        onOpenRemindersDashboard = {
                                                            isReminderDashboardOpen = true
                                                        },
                                                        onOpenFileFromReminder = { fileName, uriString, filePath ->
                                                            val ext = fileName.substringAfterLast('.', "").uppercase()
                                                            selectedDetailFile = FileDetailData(
                                                                fileName = fileName,
                                                                fileSize = "",
                                                                fileType = "$ext Document",
                                                                createdDate = "",
                                                                modifiedDate = "",
                                                                path = filePath,
                                                                uriString = uriString,
                                                                iconResId = LocalFileManager.resolveIconResId(LocalFileManager.resolveFormat(fileName, null))
                                                            )
                                                            isDocumentViewerOpen = true
                                                        }
                                                    )

                                                    BottomNavItem.AI -> AiScreen(
                                                        chatViewModel = chatViewModel,
                                                        initialConversationId = activeAiConversationId,
                                                        onBackClick = { handleGoBack() },
                                                        onMicClick = { isVoiceAssistantOpen = true },
                                                        onOpenFile = { aiFile ->
                                                            val localMatch = LocalFileManager.getDeviceFiles(context).firstOrNull {
                                                                it.title.equals(aiFile.title, ignoreCase = true) ||
                                                                it.title.equals(aiFile.title.substringBeforeLast('.'), ignoreCase = true) ||
                                                                (!aiFile.uriString.isNullOrBlank() && it.uri.toString() == aiFile.uriString) ||
                                                                (!aiFile.filePath.isNullOrBlank() && it.path == aiFile.filePath)
                                                            }

                                                            val finalUri = if (!aiFile.uriString.isNullOrBlank()) aiFile.uriString else (localMatch?.uri?.toString() ?: "")
                                                            val finalPath = if (!aiFile.filePath.isNullOrBlank()) aiFile.filePath else (localMatch?.path ?: "")

                                                            val resolvedIcon = when (aiFile.format.trim().removePrefix(".").uppercase()) {
                                                                "DOCX", "DOC" -> R.drawable.doc
                                                                "PPT", "PPTX" -> R.drawable.ppt
                                                                else -> R.drawable.pdf
                                                            }

                                                            selectedDetailFile = FileDetailData(
                                                                fileName = aiFile.title,
                                                                fileSize = aiFile.size,
                                                                fileType = "${aiFile.format} Document",
                                                                createdDate = aiFile.dateText,
                                                                modifiedDate = aiFile.dateText,
                                                                priority = aiFile.priority,
                                                                iconResId = resolvedIcon,
                                                                uriString = finalUri,
                                                                path = finalPath
                                                            )
                                                            isDocumentViewerOpen = true
                                                        },
                                                        onViewSearchHistoryClick = { isAiHistoryOpen = true },
                                                        onNewChatClick = {
                                                            activeAiConversationId = null
                                                        }
                                                    )

                                                    BottomNavItem.FILES -> MyFilesScreen(
                                                        priorityUpdateVersion = priorityUpdateVersion,
                                                        onBackClick = { handleGoBack() },
                                                        onMicClick = { isVoiceAssistantOpen = true },
                                                        onQuickAccessClick = { priorityLevel ->
                                                            savedPriorityFilter = when (priorityLevel) {
                                                                PriorityLevel.IMPORTANT -> PriorityFilter.IMPORTANT
                                                                PriorityLevel.NORMAL -> PriorityFilter.NORMAL
                                                                PriorityLevel.LOW -> PriorityFilter.LOW
                                                            }
                                                            savedFilterVersion++
                                                            navigateToTab(BottomNavItem.SAVED)
                                                        },
                                                        onNavigateToAiChat = { _ ->
                                                            navigateToTab(BottomNavItem.AI)
                                                        },
                                                        onOpenFile = { fileDetail ->
                                                            selectedDetailFile = fileDetail
                                                            isDocumentViewerOpen = true
                                                        },
                                                        onOpenExtractedFolder = { folder ->
                                                            activeExtractedFolder = folder
                                                        },
                                                        onExtractZip = { zipFile ->
                                                            zipToExtract = zipFile
                                                        },
                                                        onPhoneStorageClick = {
                                                            isPhoneStorageOpen = true
                                                        },
                                                        onDuplicateDetectiveClick = {
                                                            isDuplicateDetectiveOpen = true
                                                        }
                                                    )

                                                    BottomNavItem.SAVED -> key(savedFilterVersion) {
                                                        SavedScreen(
                                                            priorityUpdateVersion = priorityUpdateVersion,
                                                            initialFilter = savedPriorityFilter,
                                                            onBackClick = { handleGoBack() },
                                                            onMicClick = { isVoiceAssistantOpen = true },
                                                            onOpenFile = { file ->
                                                                val ext = file.title.substringAfterLast('.', "").uppercase()
                                                                val detectedType = if (ext.isNotBlank()) "$ext Document" else "Document"
                                                                selectedDetailFile = FileDetailData(
                                                                    fileName = file.title,
                                                                    fileSize = file.size,
                                                                    fileType = detectedType,
                                                                    createdDate = file.dateText,
                                                                    modifiedDate = file.dateText,
                                                                    category = "Saved Document",
                                                                    location = if (file.path.isNotBlank()) file.path else "Internal Storage",
                                                                    priority = file.priority,
                                                                    iconResId = file.iconResId,
                                                                    uriString = file.uriString,
                                                                    path = file.path,
                                                                    isVaultSynced = file.isVaultSynced
                                                                )
                                                                isDocumentViewerOpen = true
                                                            },
                                                            onShareFileClick = { file ->
                                                                val ext = file.title.substringAfterLast('.', "").uppercase()
                                                                val detectedType = if (ext.isNotBlank()) "$ext Document" else "Document"
                                                                selectedDetailFile = FileDetailData(
                                                                    fileName = file.title,
                                                                    fileSize = file.size,
                                                                    fileType = detectedType,
                                                                    priority = file.priority,
                                                                    iconResId = file.iconResId,
                                                                    uriString = file.uriString,
                                                                    path = file.path,
                                                                    isVaultSynced = file.isVaultSynced
                                                                )
                                                                isShareOpen = true
                                                            }
                                                        )
                                                    }

                                                    BottomNavItem.PROFILE -> ProfileScreen(
                                                        userName = sessionManager.getFullName(),
                                                        userEmail = sessionManager.getEmail(),
                                                        onBackClick = { handleGoBack() },
                                                        onMicClick = { isVoiceAssistantOpen = true },
                                                        onFilePermissionsClick = { isFilePermissionsOpen = true },
                                                        onNotificationsClick = { isNotificationsOpen = true },
                                                        onAppLockClick = { isAppLockSettingsOpen = true },
                                                        onThemeClick = { isThemeOpen = true },
                                                        onAboutClick = { isAboutOpen = true },
                                                        onHelpSupportClick = { isHelpSupportOpen = true },
                                                        onLogoutClick = onLogout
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

        }

    }

        if (zipToExtract != null) {
            ZipExtractionDialog(
                zipFileData = zipToExtract!!,
                onDismiss = { zipToExtract = null },
                onExtractionComplete = { extractedFolder ->
                    zipToExtract = null
                    activeExtractedFolder = extractedFolder
                }
            )
        }

        if (isVoiceAssistantOpen) {
            VoiceAssistantModal(
                onDismiss = { isVoiceAssistantOpen = false },
                onNavigateToTab = { tab ->
                    navigateToTab(tab)
                },
                onNavigateToOverlay = { overlayKey ->
                    isVoiceAssistantOpen = false
                    when (overlayKey) {
                        "recent_files" -> isRecentFilesOpen = true
                        "notifications" -> isNotificationsOpen = true
                        "theme" -> isThemeOpen = true
                        "about" -> isAboutOpen = true
                        "help" -> isHelpSupportOpen = true
                        "ai_history" -> isAiHistoryOpen = true
                        "app_lock" -> isAppLockSettingsOpen = true
                        "file_permissions" -> isFilePermissionsOpen = true
                        "feedback" -> isFeedbackOpen = true
                        "contact" -> isContactSupportOpen = true
                    }
                },
                onGoBack = {
                    handleGoBack()
                },
                onOpenInAiChat = { convId ->
                    activeAiConversationId = convId?.toString()
                    navigateToTab(BottomNavItem.AI)
                },
                onSearchHome = { query ->
                    homeVoiceSearchQuery = query
                    navigateToTab(BottomNavItem.HOME)
                },
                onOpenFile = { fileDetail ->
                    isVoiceAssistantOpen = false
                    selectedDetailFile = fileDetail
                }
            )
        }

}



@Composable
fun BottomNavigationBar(
    selectedTab: BottomNavItem,
    onTabSelected: (BottomNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = remember { BottomNavItem.entries }
    val selectedIndex = items.indexOf(selectedTab).coerceAtLeast(0)

    // Ultra-smooth physics glide for the liquid wave across tabs
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = 0.82f, // Gentle, controlled settle with zero harsh snap
            stiffness = 550f      // Responsive, fluid gliding without dragging lag
        ),
        label = "bottomNavWaveIndex"
    )

    // Expanding ripple animation state triggered when tab selection changes
    val rippleProgress = remember { Animatable(0f) }
    LaunchedEffect(selectedTab) {
        rippleProgress.snapTo(0f)
        rippleProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing)
        )
    }

    // Reusable Path objects to avoid frame-by-frame heap allocations during animation
    val bgPath = remember { Path() }
    val wavePath = remember { Path() }

    val isDarkNav = MaterialTheme.colorScheme.background.red < 0.2f &&
        MaterialTheme.colorScheme.background.green < 0.2f &&
        MaterialTheme.colorScheme.background.blue < 0.2f
    val navBgColor = if (isDarkNav) Color(0xFF1A1A1A) else Color.White
    val navBorderColor = if (isDarkNav) Color(0xFF2C2C2C) else Color(0xFFD8F1F4)
    val navActiveColor = if (isDarkNav) Color.White else Color(0xFF55A9AF)
    val navActiveLabelColor = if (isDarkNav) Color.White else Color(0xFF358389)
    val navInactiveColor = if (isDarkNav) Color(0xFF8E8E8E) else Color(0xFF134E5E)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        // Floating Rounded Pill Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = RoundedCornerShape(32.dp),
                    spotColor = if (isDarkNav) Color.Black.copy(alpha = 0.45f) else Color(0x3855A9AF),
                    ambientColor = if (isDarkNav) Color.Black.copy(alpha = 0.25f) else Color(0x1855A9AF)
                )
                .clip(RoundedCornerShape(32.dp))
                .background(navBgColor)
                .border(1.dp, navBorderColor, RoundedCornerShape(32.dp))
        ) {
            // 1. Canvas Layer: Zero-Allocation Fluid Liquid Wave & Expanding Ripple Ring
            Canvas(modifier = Modifier.fillMaxSize()) {
                val tabWidth = size.width / items.size
                val waveCenterX = tabWidth * (animatedIndex + 0.5f)
                val crestHeight = 22.dp.toPx()
                val waveSpan = tabWidth * 1.55f

                // (a) Ambient soft aqua glow wave (background layer)
                val bgSpan = tabWidth * 1.85f
                val bgHeight = 15.dp.toPx()
                val bgStartX = (waveCenterX - bgSpan).coerceAtLeast(0f)
                val bgEndX = (waveCenterX + bgSpan).coerceAtMost(size.width)

                bgPath.reset()
                bgPath.moveTo(0f, size.height)
                bgPath.lineTo(bgStartX, size.height)
                bgPath.cubicTo(
                    bgStartX + bgSpan * 0.45f, size.height,
                    waveCenterX - bgSpan * 0.28f, size.height - bgHeight,
                    waveCenterX, size.height - bgHeight
                )
                bgPath.cubicTo(
                    waveCenterX + bgSpan * 0.28f, size.height - bgHeight,
                    bgEndX - bgSpan * 0.45f, size.height,
                    bgEndX, size.height
                )
                bgPath.lineTo(size.width, size.height)
                bgPath.close()

                drawPath(
                    path = bgPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x3355A9AF),
                            Color(0x1455A9AF),
                            Color.Transparent
                        ),
                        startY = size.height - 20.dp.toPx(),
                        endY = size.height
                    )
                )

                // (b) Primary vibrant liquid wave contour (foreground wave)
                val waveStartX = (waveCenterX - waveSpan).coerceAtLeast(0f)
                val waveEndX = (waveCenterX + waveSpan).coerceAtMost(size.width)

                wavePath.reset()
                wavePath.moveTo(0f, size.height)
                wavePath.lineTo(waveStartX, size.height)
                wavePath.cubicTo(
                    waveStartX + waveSpan * 0.42f, size.height,
                    waveCenterX - waveSpan * 0.24f, size.height - crestHeight,
                    waveCenterX, size.height - crestHeight
                )
                wavePath.cubicTo(
                    waveCenterX + waveSpan * 0.24f, size.height - crestHeight,
                    waveEndX - waveSpan * 0.42f, size.height,
                    waveEndX, size.height
                )
                wavePath.lineTo(size.width, size.height)
                wavePath.close()

                drawPath(
                    path = wavePath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0x9955A9AF),
                            Color(0xDD55A9AF),
                            Color(0xFF358389)
                        ),
                        startY = size.height - crestHeight,
                        endY = size.height
                    )
                )

                // (c) Expanding subtle ripple animation below selected icon
                val rippleVal = rippleProgress.value
                if (rippleVal in 0.001f..0.999f) {
                    val rippleRadiusPx = 10.dp.toPx() + (26.dp.toPx() * rippleVal)
                    val rippleAlpha = (1f - rippleVal) * 0.5f
                    val strokeWidth = 2.dp.toPx() * (1f - rippleVal * 0.6f)

                    drawOval(
                        color = Color(0xFF55A9AF).copy(alpha = rippleAlpha),
                        topLeft = Offset(
                            x = waveCenterX - rippleRadiusPx,
                            y = (size.height - 18.dp.toPx()) - (rippleRadiusPx * 0.45f)
                        ),
                        size = Size(
                            width = rippleRadiusPx * 2f,
                            height = rippleRadiusPx * 0.9f
                        ),
                        style = Stroke(width = strokeWidth)
                    )
                }

                // (d) Subtle floating aqua droplets near active icon
                val dropletAlpha = (1f - kotlin.math.abs(animatedIndex - selectedIndex)).coerceIn(0f, 1f)
                if (dropletAlpha > 0.05f) {
                    drawCircle(
                        color = Color(0xFF55A9AF).copy(alpha = 0.55f * dropletAlpha),
                        radius = 3.dp.toPx(),
                        center = Offset(waveCenterX - 22.dp.toPx(), 22.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFF55A9AF).copy(alpha = 0.45f * dropletAlpha),
                        radius = 3.5.dp.toPx(),
                        center = Offset(waveCenterX + 20.dp.toPx(), 25.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFF55A9AF).copy(alpha = 0.35f * dropletAlpha),
                        radius = 2.dp.toPx(),
                        center = Offset(waveCenterX - 14.dp.toPx(), 36.dp.toPx())
                    )
                    drawCircle(
                        color = Color(0xFF55A9AF).copy(alpha = 0.4f * dropletAlpha),
                        radius = 2.dp.toPx(),
                        center = Offset(waveCenterX + 16.dp.toPx(), 38.dp.toPx())
                    )
                }
            }

            // 2. Interactive Navigation Tabs Row
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                items.forEach { item ->
                    val isSelected = item == selectedTab

                    // Smooth spring bounce upward for active icon
                    val bounceOffset by animateDpAsState(
                        targetValue = if (isSelected) (-8).dp else 0.dp,
                        animationSpec = spring(
                            dampingRatio = 0.65f, // Responsive bouncy feel
                            stiffness = 750f       // Quick, natural settle
                        ),
                        label = "bounceOffset_${item.title}"
                    )

                    // Spring scale for icon
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.16f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = 0.68f,
                            stiffness = 750f
                        ),
                        label = "iconScale_${item.title}"
                    )

                    // Soft circular highlight alpha & scale behind active icon
                    val highlightAlpha by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "highlightAlpha_${item.title}"
                    )
                    val highlightScale by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0.5f,
                        animationSpec = spring(
                            dampingRatio = 0.7f,
                            stiffness = 700f
                        ),
                        label = "highlightScale_${item.title}"
                    )

                    val iconTint by animateColorAsState(
                        targetValue = if (isSelected) navActiveColor else navInactiveColor,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        label = "iconTint_${item.title}"
                    )

                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) navActiveLabelColor else navInactiveColor,
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                        label = "labelColor_${item.title}"
                    )
                    val labelScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.05f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = 0.7f,
                            stiffness = 700f
                        ),
                        label = "labelScale_${item.title}"
                    )

                    val interactionSource = remember(item) { MutableInteractionSource() }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null
                            ) {
                                onTabSelected(item)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Icon Box with GPU-accelerated graphicsLayer translation (zero recomposition/relayout)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .graphicsLayer {
                                        translationY = bounceOffset.toPx()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                // Soft aqua circular highlight behind active icon (deferred to draw layer)
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .graphicsLayer {
                                            scaleX = highlightScale
                                            scaleY = highlightScale
                                            alpha = highlightAlpha
                                        }
                                        .background(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    Color(0x4055A9AF),
                                                    Color(0x1855A9AF),
                                                    Color.Transparent
                                                )
                                            ),
                                            shape = CircleShape
                                        )
                                )

                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.title,
                                    tint = iconTint,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                )
                            }

                            Spacer(modifier = Modifier.height(1.dp))

                            Text(
                                text = item.title,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = labelColor,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = labelScale
                                    scaleY = labelScale
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}



@Preview(showBackground = true)

@Composable

fun MainScreenPreview() {

    MainScreen()

}

