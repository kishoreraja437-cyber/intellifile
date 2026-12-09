package com.simats.intellifile.ui.profile

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import com.simats.intellifile.ui.common.AnimatedMicrophoneButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.simats.intellifile.R
import com.simats.intellifile.ui.dialog.LogoutConfirmationDialog

@Composable
fun ProfileScreen(
    profileViewModel: ProfileViewModel = viewModel(),
    modifier: Modifier = Modifier,
    userName: String = "User Name",
    userEmail: String = "user@email.com",
    onBackClick: () -> Unit = {},
    onFilePermissionsClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onAppLockClick: () -> Unit = {},
    onThemeClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    onHelpSupportClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    onMicClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by profileViewModel.uiState.collectAsState()

    val user = uiState.user
    val sessionEmail = profileViewModel.getEmail()
    val sessionName = profileViewModel.getFullName()

    val currentName = user?.full_name?.ifBlank { sessionName }?.ifBlank { userName } ?: sessionName.ifBlank { userName }
    val currentEmail = user?.email?.ifBlank { sessionEmail }?.ifBlank { userEmail } ?: sessionEmail.ifBlank { userEmail }
    val profileImageUrl = user?.profile_image

    val isDarkMode = MaterialTheme.colorScheme.background.red < 0.2f
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showCameraPhotoPicker by remember { mutableStateOf(false) }
    var showViewPhotoDialog by remember { mutableStateOf(false) }

    var selectedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        if (!profileViewModel.authRepo.hasCachedProfile() && uiState.user == null) {
            profileViewModel.loadProfile(forceRefresh = false)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedAvatarUri = uri
            showCameraPhotoPicker = false
            profileViewModel.uploadProfilePhoto(uri) {
                selectedAvatarUri = null
            }
        }
    }

    val cameraPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            try {
                val tempFile = java.io.File(context.cacheDir, "camera_profile_${System.currentTimeMillis()}.jpg")
                tempFile.outputStream().use { out ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
                val uri = Uri.fromFile(tempFile)
                selectedAvatarUri = uri
                showCameraPhotoPicker = false
                profileViewModel.uploadProfilePhoto(uri) {
                    selectedAvatarUri = null
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to capture image: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (showLogoutDialog) {
        LogoutConfirmationDialog(
            onDismissRequest = { showLogoutDialog = false },
            onConfirmLogout = {
                showLogoutDialog = false
                profileViewModel.logout {
                    onLogoutClick()
                }
            },
            onCancel = { showLogoutDialog = false }
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            initialName = currentName,
            initialEmail = currentEmail,
            isLoading = uiState.isLoading,
            onDismissRequest = { showEditProfileDialog = false },
            onSaveProfile = { newName, newEmail ->
                profileViewModel.editProfile(newName, newEmail) {
                    showEditProfileDialog = false
                }
            }
        )
    }

    if (showViewPhotoDialog) {
        ViewProfilePhotoDialog(
            selectedAvatarUri = selectedAvatarUri,
            remoteImageUrl = profileImageUrl,
            onDismissRequest = { showViewPhotoDialog = false }
        )
    }

    if (showCameraPhotoPicker) {
        ChangePhotoDialog(
            onDismissRequest = { showCameraPhotoPicker = false },
            onViewPhoto = {
                showCameraPhotoPicker = false
                showViewPhotoDialog = true
            },
            onTakePhoto = {
                cameraPhotoLauncher.launch(null)
            },
            onChooseFromGallery = {
                photoPickerLauncher.launch("image/*")
            },
            onRemovePhoto = {
                selectedAvatarUri = null
                profileViewModel.removeProfilePhoto()
                showCameraPhotoPicker = false
            }
        )
    }

    val duskyAqua = Color(0xFF55A9AF)
    val deepTeal = Color(0xFF36848A)
    val darkTealText = if (isDarkMode) MaterialTheme.colorScheme.onBackground else Color(0xFF183A3C)
    val mutedTealText = if (isDarkMode) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f) else Color(0xFF537779)
    val screenBackground = if (isDarkMode) MaterialTheme.colorScheme.background else Color(0xFFF1F9F9)
    val cardSurface = if (isDarkMode) MaterialTheme.colorScheme.surface else Color.White
    val cardBorderColor = if (isDarkMode) MaterialTheme.colorScheme.outline.copy(alpha = 0.25f) else Color(0xFFDCEFEF)
    val dividerColor = if (isDarkMode) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f) else Color(0xFFF0F6F6)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
        ) {
            // Top Header Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(cardSurface)
                        .border(1.dp, cardBorderColor, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = darkTealText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Profile",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = darkTealText
                    )
                }

                AnimatedMicrophoneButton(
                    onClick = onMicClick,
                    buttonSize = 36.dp,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            if (uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = duskyAqua
                )
                Spacer(modifier = Modifier.height(6.dp))
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // User Avatar & Identity Section
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier.clickable { showCameraPhotoPicker = true }
                ) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .shadow(4.dp, CircleShape, ambientColor = duskyAqua.copy(alpha = 0.2f))
                            .clip(CircleShape)
                            .background(cardSurface)
                            .border(2.dp, duskyAqua.copy(alpha = 0.45f), CircleShape)
                            .padding(2.5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE3F4F5)),
                        contentAlignment = Alignment.Center
                    ) {
                        val customBitmap = remember(selectedAvatarUri) {
                            selectedAvatarUri?.let { uri ->
                                try {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                        val source = ImageDecoder.createSource(context.contentResolver, uri)
                                        ImageDecoder.decodeBitmap(source).asImageBitmap()
                                    } else {
                                        context.contentResolver.openInputStream(uri)?.use { stream ->
                                            BitmapFactory.decodeStream(stream)?.asImageBitmap()
                                        }
                                    }
                                } catch (e: Exception) {
                                    null
                                }
                            }
                        }

                        if (customBitmap != null) {
                            Image(
                                bitmap = customBitmap,
                                contentDescription = "User Avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else if (!profileImageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = profileImageUrl,
                                contentDescription = "User Avatar",
                                contentScale = ContentScale.Crop,
                                placeholder = painterResource(id = R.drawable.human),
                                error = painterResource(id = R.drawable.human),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.human),
                                contentDescription = "User Avatar",
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    // Camera Icon Overlay Badge
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .shadow(2.dp, CircleShape)
                            .clip(CircleShape)
                            .background(duskyAqua)
                            .border(2.dp, Color.White, CircleShape)
                            .clickable { showCameraPhotoPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Change Profile Picture",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showEditProfileDialog = true }
                        .padding(horizontal = 8.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = currentName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = darkTealText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Name",
                        tint = duskyAqua,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = currentEmail,
                    fontSize = 12.5.sp,
                    color = mutedTealText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { showEditProfileDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Profile Settings Card (6 Settings)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = cardSurface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, cardBorderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    ProfileOptionRow(
                        icon = Icons.Outlined.ManageAccounts,
                        iconBgColor = Color(0xFFE4F4F5),
                        iconTint = Color(0xFF3D8E94),
                        label = "Edit Profile",
                        subtitle = "Update your personal details",
                        titleColor = darkTealText,
                        subtitleColor = mutedTealText,
                        onClick = { showEditProfileDialog = true }
                    )

                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    ProfileOptionRow(
                        icon = Icons.Outlined.Lock,
                        iconBgColor = Color(0xFFE6F7F1),
                        iconTint = Color(0xFF0D9488),
                        label = "File Permissions",
                        subtitle = "Manage document access",
                        titleColor = darkTealText,
                        subtitleColor = mutedTealText,
                        onClick = onFilePermissionsClick
                    )

                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    ProfileOptionRow(
                        icon = Icons.Outlined.Notifications,
                        iconBgColor = Color(0xFFE8F3FD),
                        iconTint = Color(0xFF2563EB),
                        label = "Notifications",
                        subtitle = "Set reminder & alert preferences",
                        titleColor = darkTealText,
                        subtitleColor = mutedTealText,
                        onClick = onNotificationsClick
                    )

                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    // Theme Setting Row with Existing Light/Dark Selector Pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeClick() }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFEFEBFB)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DarkMode,
                                    contentDescription = "Theme",
                                    tint = Color(0xFF6D5BD0),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Theme",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = darkTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Choose your app appearance",
                                    fontSize = 11.sp,
                                    color = mutedTealText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Light / Dark Theme Selector Pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFE6F5F6))
                                    .border(1.dp, Color(0xFFBFE4E7), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isDarkMode) "Dark" else "Light",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = deepTeal
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Navigate",
                                tint = mutedTealText.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    ProfileOptionRow(
                        icon = Icons.Outlined.Info,
                        iconBgColor = Color(0xFFFEF3E2),
                        iconTint = Color(0xFFD97706),
                        label = "About IntelliFile",
                        subtitle = "App version, features & more",
                        titleColor = darkTealText,
                        subtitleColor = mutedTealText,
                        onClick = onAboutClick
                    )

                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 18.dp)
                    )

                    ProfileOptionRow(
                        icon = Icons.Outlined.HeadsetMic,
                        iconBgColor = Color(0xFFFCEEF2),
                        iconTint = Color(0xFFE11D48),
                        label = "Help & Support",
                        subtitle = "FAQs, guides & contact support",
                        titleColor = darkTealText,
                        subtitleColor = mutedTealText,
                        onClick = onHelpSupportClick
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Wide Rounded Logout Button with Subtle Dusky Aqua-to-Teal Horizontal Gradient
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .shadow(
                        elevation = 3.dp,
                        shape = RoundedCornerShape(16.dp),
                        ambientColor = duskyAqua.copy(alpha = 0.3f)
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(duskyAqua, deepTeal)
                        )
                    )
                    .clickable { showLogoutDialog = true },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Logout",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = "Logout",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun EditProfileDialog(
    initialName: String,
    initialEmail: String,
    isLoading: Boolean = false,
    onDismissRequest: () -> Unit,
    onSaveProfile: (name: String, email: String) -> Unit
) {
    var nameInput by remember { mutableStateOf(initialName) }
    var emailInput by remember { mutableStateOf(initialEmail) }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Edit Profile",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Name Field
                ProfileInputField(
                    label = "Name",
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = "Enter your name",
                    icon = Icons.Outlined.Person
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Email Field
                ProfileInputField(
                    label = "Email",
                    value = emailInput,
                    onValueChange = { emailInput = it },
                    placeholder = "Enter your email",
                    icon = Icons.Outlined.Mail
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Save Button
                Button(
                    onClick = {
                        if (nameInput.isNotBlank() && emailInput.isNotBlank()) {
                            onSaveProfile(nameInput, emailInput)
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = "Save Changes",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Cancel Button
                Button(
                    onClick = onDismissRequest,
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: ImageVector
) {
    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color(0xFF374151),
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = 14.sp,
                        color = Color(0xFF9CA3AF)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ChangePhotoDialog(
    onDismissRequest: () -> Unit,
    onViewPhoto: () -> Unit,
    onTakePhoto: () -> Unit,
    onChooseFromGallery: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = "Camera",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Profile Picture",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Choose an action for your profile picture.",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // View Photo Button
                Button(
                    onClick = onViewPhoto,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = "View Photo",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "View Profile Picture",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Take Photo (Camera) Button
                Button(
                    onClick = onTakePhoto,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Take Photo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Take Photo (Camera)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Choose from Gallery Button
                Button(
                    onClick = onChooseFromGallery,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Choose from Gallery",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Remove Photo Button
                Button(
                    onClick = onRemovePhoto,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFEAEE)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove Photo",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Remove Photo",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Cancel Button
                Button(
                    onClick = onDismissRequest,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF4B5563)
                    )
                }
            }
        }
    }
}

@Composable
fun ViewProfilePhotoDialog(
    selectedAvatarUri: Uri?,
    remoteImageUrl: String? = null,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f)),
            color = Color.Transparent
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onDismissRequest() },
                contentAlignment = Alignment.Center
            ) {
                // Header Back / Close Action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(top = 40.dp, start = 16.dp, end = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismissRequest) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }

                    Text(
                        text = "Profile Picture",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.width(48.dp))
                }

                // Centered Image View
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    val customBitmap = remember(selectedAvatarUri) {
                        selectedAvatarUri?.let { uri ->
                            try {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                                    ImageDecoder.decodeBitmap(source).asImageBitmap()
                                } else {
                                    context.contentResolver.openInputStream(uri)?.use { stream ->
                                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                                    }
                                }
                            } catch (e: Exception) {
                                null
                            }
                        }
                    }

                    if (customBitmap != null) {
                        Image(
                            bitmap = customBitmap,
                            contentDescription = "Full Profile Picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else if (!remoteImageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = remoteImageUrl,
                            contentDescription = "Full Profile Picture",
                            contentScale = ContentScale.Crop,
                            placeholder = painterResource(id = R.drawable.human),
                            error = painterResource(id = R.drawable.human),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.human),
                            contentDescription = "Full Profile Picture",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(240.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileOptionRow(
    icon: ImageVector,
    iconBgColor: Color = Color(0xFFE4F4F5),
    iconTint: Color = Color(0xFF3D8E94),
    label: String,
    subtitle: String = "",
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Navigate",
            tint = subtitleColor.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ProfileScreenPreview() {
    ProfileScreen()
}
