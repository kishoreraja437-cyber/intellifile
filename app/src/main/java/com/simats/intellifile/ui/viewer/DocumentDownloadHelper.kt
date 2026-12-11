package com.simats.intellifile.ui.viewer

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.simats.intellifile.data.manager.LocalFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream

data class DownloadResult(
    val success: Boolean,
    val fileName: String,
    val location: String,
    val uri: Uri?,
    val mimeType: String,
    val errorMessage: String? = null
)

object DocumentDownloadHelper {

    private val DuskyAqua = Color(0xFF55A9AF)

    /**
     * Downloads/saves the currently opened original file to phone storage Downloads.
     * Preserves original filename, extension, and content without conversion.
     */
    suspend fun downloadDocument(
        context: Context,
        fileName: String,
        fileUriString: String,
        filePath: String,
        effectiveFormat: String,
        onProgress: (Float) -> Unit = {}
    ): DownloadResult = withContext(Dispatchers.IO) {
        var outputStream: OutputStream? = null
        var targetUri: Uri? = null

        try {
            val safeFileName = if (fileName.isNotBlank()) {
                fileName.trim()
            } else if (filePath.isNotBlank()) {
                File(filePath).name
            } else {
                "Document.${effectiveFormat.lowercase()}"
            }

            val cleanExt = if (safeFileName.contains('.')) {
                safeFileName.substringAfterLast('.').lowercase()
            } else {
                effectiveFormat.lowercase().ifBlank { "pdf" }
            }
            val fullFileName = if (safeFileName.contains('.')) safeFileName else "$safeFileName.$cleanExt"
            val baseName = fullFileName.substringBeforeLast('.')
            val mimeType = LocalFileManager.resolveMimeType(fullFileName)

            val totalLength = try {
                if (filePath.isNotBlank()) {
                    val f = File(filePath)
                    if (f.exists()) f.length() else -1L
                } else if (fileUriString.isNotBlank()) {
                    context.contentResolver.openFileDescriptor(Uri.parse(fileUriString), "r")?.use {
                        it.statSize
                    } ?: -1L
                } else -1L
            } catch (_: Exception) {
                -1L
            }

            var finalName = fullFileName
            var finalLocation = "Downloads/$fullFileName"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fullFileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                targetUri = context.contentResolver.insert(collection, contentValues)
                    ?: throw IOException("Failed to create MediaStore entry in Downloads")

                outputStream = context.contentResolver.openOutputStream(targetUri)
                    ?: throw IOException("Failed to open output stream for download")

                LocalFileManager.openInputStream(context, fileUriString, filePath)?.use { input ->
                    outputStream.use { output ->
                        val buffer = ByteArray(8192)
                        var bytesCopied = 0L
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            if (totalLength > 0) {
                                val prog = (bytesCopied.toFloat() / totalLength).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(prog) }
                            }
                            read = input.read(buffer)
                        }
                        output.flush()
                    }
                }

                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                context.contentResolver.update(targetUri, contentValues, null, null)

                context.contentResolver.query(targetUri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        finalName = cursor.getString(0) ?: fullFileName
                        finalLocation = "Downloads/$finalName"
                    }
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!downloadsDir.exists()) {
                    downloadsDir.mkdirs()
                }
                var targetFile = File(downloadsDir, fullFileName)
                var counter = 1
                while (targetFile.exists()) {
                    targetFile = File(downloadsDir, "$baseName ($counter).$cleanExt")
                    counter++
                }
                finalName = targetFile.name
                finalLocation = targetFile.absolutePath

                targetFile.outputStream().use { output ->
                    LocalFileManager.openInputStream(context, fileUriString, filePath)?.use { input ->
                        val buffer = ByteArray(8192)
                        var bytesCopied = 0L
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            if (totalLength > 0) {
                                val prog = (bytesCopied.toFloat() / totalLength).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(prog) }
                            }
                            read = input.read(buffer)
                        }
                        output.flush()
                    }
                }

                targetUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
                MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf(mimeType), null)
            }

            DownloadResult(
                success = true,
                fileName = finalName,
                location = finalLocation,
                uri = targetUri,
                mimeType = mimeType
            )
        } catch (e: Exception) {
            e.printStackTrace()
            if (targetUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    context.contentResolver.delete(targetUri, null, null)
                } catch (_: Exception) {}
            }
            DownloadResult(
                success = false,
                fileName = fileName,
                location = "",
                uri = null,
                mimeType = "",
                errorMessage = e.localizedMessage ?: "Failed to save file to Downloads"
            )
        }
    }

    /**
     * Shares the document using native Android sharing sheet via secure FileProvider or Content URI.
     */
    fun shareDocumentWithSystem(
        context: Context,
        fileName: String,
        fileUriString: String,
        filePath: String
    ) {
        try {
            var contentUri: Uri? = null

            if (filePath.isNotBlank()) {
                val file = File(filePath)
                if (file.exists() && file.canRead()) {
                    contentUri = try {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            }

            if (contentUri == null && fileUriString.isNotBlank()) {
                val parsed = Uri.parse(fileUriString)
                if (parsed.scheme == "content") {
                    contentUri = parsed
                } else if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                    val file = File(parsed.path!!)
                    if (file.exists() && file.canRead()) {
                        contentUri = try {
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                        } catch (_: Exception) {
                            null
                        }
                    }
                } else if (fileUriString.startsWith("http", ignoreCase = true)) {
                    CoroutineScope(Dispatchers.IO). launch {
                        try {
                            val safeName = fileName.ifBlank { "shared_document" }
                            val cacheFile = File(context.cacheDir, "shared_$safeName")
                            java.net.URL(fileUriString).openStream().use { input ->
                                cacheFile.outputStream().use { output ->
                                    input.copyTo(output)
                                }
                            }
                            if (cacheFile.exists() && cacheFile.length() > 0) {
                                val remoteUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    cacheFile
                                )
                                withContext(Dispatchers.Main) {
                                    val mimeType = LocalFileManager.resolveMimeType(fileName)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = mimeType
                                        putExtra(Intent.EXTRA_STREAM, remoteUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    val chooser = Intent.createChooser(shareIntent, "Share $fileName").apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    context.startActivity(chooser)
                                }
                            } else {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Cannot share file: content unavailable", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Failed to share: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    return
                }
            }

            if (contentUri == null) {
                val safeName = fileName.ifBlank { "shared_document" }
                val cacheFile = File(context.cacheDir, "shared_$safeName")
                LocalFileManager.openInputStream(context, fileUriString, filePath)?.use { input ->
                    cacheFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (cacheFile.exists() && cacheFile.length() > 0) {
                    contentUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cacheFile
                    )
                }
            }

            if (contentUri != null) {
                val mimeType = LocalFileManager.resolveMimeType(fileName)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(shareIntent, "Share $fileName").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            } else {
                Toast.makeText(context, "Cannot share file: content unavailable", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to share: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Opens the downloaded file with an external viewer or default handler.
     */
    fun openDownloadedDocument(context: Context, uri: Uri, mimeType: String, fileName: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Open $fileName").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "No app available to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun DownloadProgressDialog(fileName: String, progress: Float?) {
        Dialog(onDismissRequest = {}) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = DuskyAqua,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(48.dp)
                    )

                    Text(
                        text = "Downloading Document",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = "Saving $fileName to Downloads...",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (progress != null && progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = DuskyAqua,
                            trackColor = DuskyAqua.copy(alpha = 0.2f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DuskyAqua
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun DownloadSuccessDialog(
        fileName: String,
        location: String,
        onOpenFile: () -> Unit,
        onDismiss: () -> Unit
    ) {
        Dialog(onDismissRequest = onDismiss) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(DuskyAqua.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = DuskyAqua,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Text(
                        text = "Downloaded Successfully",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fileName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Saved to: $location",
                            fontSize = 11.5.sp,
                            color = Color.Gray,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Done", fontSize = 13.sp)
                        }

                        Button(
                            onClick = onOpenFile,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DuskyAqua),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open File", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun DownloadErrorDialog(
        errorMessage: String,
        onDismiss: () -> Unit
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = {
                Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(text = "Download Failed", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Text(text = errorMessage, fontSize = 13.sp, color = Color.Gray)
            },
            confirmButton = {
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DuskyAqua)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
