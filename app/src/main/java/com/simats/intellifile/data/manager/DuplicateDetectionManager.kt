package com.simats.intellifile.data.manager

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.simats.intellifile.data.model.DeletionResult
import com.simats.intellifile.data.model.DuplicateCategory
import com.simats.intellifile.data.model.DuplicateFileItem
import com.simats.intellifile.data.model.DuplicateGroup
import com.simats.intellifile.data.model.DuplicateScanProgress
import com.simats.intellifile.data.model.DuplicateScanSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Duplicate File Detective Engine
 *
 * Implements a reliable multi-stage duplicate detection algorithm:
 * Stage 1: Candidate Identification by exact file sizes.
 * Stage 2: Content Verification using streaming SHA-256 chunk reading.
 * Stage 3: Safe Retention Designation & Deletion Enforcement.
 */
object DuplicateDetectionManager {

    private const val PREFS_NAME = "duplicate_detective_prefs"
    private const val KEY_LAST_SCAN_TIME = "key_last_scan_time"
    private const val KEY_TOTAL_GROUPS = "key_total_groups"
    private const val KEY_TOTAL_COPIES = "key_total_copies"
    private const val KEY_POTENTIAL_SAVINGS = "key_potential_savings"
    private const val KEY_TOTAL_OCCUPIED = "key_total_occupied"
    private const val KEY_IS_SCANNED = "key_is_scanned"
    private const val CACHE_FILE_NAME = "duplicate_groups_cache.json"

    private val cancellationFlag = AtomicBoolean(false)
    private val gson = Gson()

    @Volatile
    private var inMemoryCachedGroups: List<DuplicateGroup>? = null

    fun cancelScan() {
        cancellationFlag.set(true)
    }

    // Supported Non-Media Document & Archive Formats
    val SUPPORTED_DOCUMENT_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "rtf", "odt",
        "ppt", "pptx", "odp",
        "xls", "xlsx", "ods", "csv",
        "txt"
    )

    val SUPPORTED_ARCHIVE_EXTENSIONS = setOf(
        "zip", "rar", "7z"
    )

    val SUPPORTED_TEXT_DATA_EXTENSIONS = setOf(
        "txt", "csv", "json", "xml", "html", "htm", "css", "py", "js"
    )

    val SUPPORTED_OTHER_EXTENSIONS = setOf(
        "apk"
    )

    val ALL_SUPPORTED_NON_MEDIA_EXTENSIONS = SUPPORTED_DOCUMENT_EXTENSIONS +
            SUPPORTED_ARCHIVE_EXTENSIONS +
            SUPPORTED_TEXT_DATA_EXTENSIONS +
            SUPPORTED_OTHER_EXTENSIONS

    // Explicitly Blacklisted Media Formats (Never scanned, listed, or hashed)
    val EXCLUDED_MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "ico", "heic", "heif", "tiff", "tif", "dng", "raw",
        "mp4", "mkv", "avi", "mov", "webm", "3gp", "wmv", "flv", "m4v", "ts", "mpg", "mpeg",
        "mp3", "wav", "aac", "flac", "ogg", "m4a", "wma", "opus", "amr", "mid", "midi"
    )

    /**
     * Resolves the primary non-media category for a given file extension.
     */
    fun resolveCategory(extension: String): DuplicateCategory {
        val ext = extension.lowercase(Locale.US).trim()
        return when (ext) {
            "pdf" -> DuplicateCategory.PDF
            "ppt", "pptx", "odp" -> DuplicateCategory.PPT
            "doc", "docx", "rtf", "odt" -> DuplicateCategory.DOC
            "xls", "xlsx", "ods" -> DuplicateCategory.EXCEL
            "txt", "csv", "json", "xml", "html", "htm", "css", "py", "js" -> DuplicateCategory.TEXT_DATA
            "zip", "rar", "7z" -> DuplicateCategory.ARCHIVES
            else -> DuplicateCategory.OTHER
        }
    }

    /**
     * Checks whether a group matches the selected filter category.
     */
    fun matchesFilter(group: DuplicateGroup, filter: DuplicateCategory): Boolean {
        if (filter == DuplicateCategory.ALL) return true
        if (filter == DuplicateCategory.DOCUMENTS) {
            return group.category == DuplicateCategory.DOCUMENTS ||
                    group.category == DuplicateCategory.PDF ||
                    group.category == DuplicateCategory.PPT ||
                    group.category == DuplicateCategory.DOC ||
                    group.category == DuplicateCategory.EXCEL ||
                    (group.category == DuplicateCategory.TEXT_DATA && (group.extension.equals("TXT", true) || group.extension.equals("CSV", true)))
        }
        return group.category == filter
    }

    /**
     * Formats bytes into human-readable representation.
     */
    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val tb = gb * 1024.0

        return when {
            safe >= tb -> String.format(Locale.US, "%.1f TB", safe / tb)
            safe >= gb -> String.format(Locale.US, "%.1f GB", safe / gb)
            safe >= mb -> String.format(Locale.US, "%.1f MB", safe / mb)
            safe >= kb -> String.format(Locale.US, "%.1f KB", safe / kb)
            else -> "$safe B"
        }
    }

    /**
     * Formats epoch timestamp into date-time string.
     */
    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "Never scanned"
        val sdf = SimpleDateFormat("MMM dd, yyyy · hh:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    /**
     * Retrieves saved scan summary from SharedPreferences.
     */
    fun getSavedScanSummary(context: Context): DuplicateScanSummary {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isScanned = prefs.getBoolean(KEY_IS_SCANNED, false)
        if (!isScanned) {
            return DuplicateScanSummary(
                totalGroups = 0,
                totalDuplicateCopies = 0,
                totalStorageOccupiedBytes = 0L,
                totalStorageOccupiedFormatted = "0 B",
                potentialSavingsBytes = 0L,
                potentialSavingsFormatted = "0 B",
                lastScanTimestamp = 0L,
                lastScanFormatted = "Never scanned",
                isScanned = false
            )
        }

        val timestamp = prefs.getLong(KEY_LAST_SCAN_TIME, 0L)
        val totalGroups = prefs.getInt(KEY_TOTAL_GROUPS, 0)
        val totalCopies = prefs.getInt(KEY_TOTAL_COPIES, 0)
        val savings = prefs.getLong(KEY_POTENTIAL_SAVINGS, 0L)
        val occupied = prefs.getLong(KEY_TOTAL_OCCUPIED, 0L)

        return DuplicateScanSummary(
            totalGroups = totalGroups,
            totalDuplicateCopies = totalCopies,
            totalStorageOccupiedBytes = occupied,
            totalStorageOccupiedFormatted = formatBytes(occupied),
            potentialSavingsBytes = savings,
            potentialSavingsFormatted = formatBytes(savings),
            lastScanTimestamp = timestamp,
            lastScanFormatted = formatTimestamp(timestamp),
            isScanned = true
        )
    }

    /**
     * Persists scan summary in SharedPreferences.
     */
    fun saveScanSummary(context: Context, summary: DuplicateScanSummary) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_IS_SCANNED, summary.isScanned)
            .putLong(KEY_LAST_SCAN_TIME, summary.lastScanTimestamp)
            .putInt(KEY_TOTAL_GROUPS, summary.totalGroups)
            .putInt(KEY_TOTAL_COPIES, summary.totalDuplicateCopies)
            .putLong(KEY_POTENTIAL_SAVINGS, summary.potentialSavingsBytes)
            .putLong(KEY_TOTAL_OCCUPIED, summary.totalStorageOccupiedBytes)
            .apply()
    }

    /**
     * Retrieves cached duplicate groups.
     */
    fun getCachedGroups(context: Context): List<DuplicateGroup> {
        inMemoryCachedGroups?.let { return it }

        val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
        if (!cacheFile.exists() || cacheFile.length() <= 0) {
            return emptyList()
        }

        return try {
            val json = cacheFile.readText()
            val type = object : TypeToken<List<DuplicateGroup>>() {}.type
            val groups: List<DuplicateGroup> = gson.fromJson(json, type) ?: emptyList()
            inMemoryCachedGroups = groups
            groups
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Persists duplicate groups to local JSON storage.
     */
    fun saveCachedGroups(context: Context, groups: List<DuplicateGroup>) {
        inMemoryCachedGroups = groups
        try {
            val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
            val json = gson.toJson(groups)
            cacheFile.writeText(json)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Performs a complete, accurate duplicate scan on the user's phone.
     *
     * Stage 1: Candidate Identification by comparing actual file sizes.
     * Stage 2: Content Verification using streaming SHA-256 chunk reading.
     * Stage 3: Groups assemble with recommended original copy retention.
     */
    suspend fun scanForDuplicates(
        context: Context,
        onProgress: (DuplicateScanProgress) -> Unit
    ): Pair<DuplicateScanSummary, List<DuplicateGroup>> = withContext(Dispatchers.IO) {
        cancellationFlag.set(false)

        onProgress(
            DuplicateScanProgress(
                isScanning = true,
                stage = "Discovering accessible device files...",
                filesScannedCount = 0,
                totalCandidateFiles = 0,
                currentCandidateIndex = 0,
                duplicateGroupsFound = 0,
                progressPercent = 0.05f
            )
        )

        // Raw file entry discovered on device
        data class DiscoveredFile(
            val id: String,
            val name: String,
            val path: String,
            val uriString: String,
            val sizeBytes: Long,
            val dateModified: Long,
            val extension: String,
            val parentFolder: String
        )

        val discoveredFiles = mutableListOf<DiscoveredFile>()
        val seenPathsOrUris = mutableSetOf<String>()

        // Helper to record file entry
        fun recordFile(
            id: String,
            name: String,
            path: String,
            uriString: String,
            size: Long,
            dateModified: Long
        ) {
            if (size <= 0L || name.isBlank()) return
            val uniqueKey = if (path.isNotBlank()) path else uriString
            if (uniqueKey.isBlank() || !seenPathsOrUris.add(uniqueKey)) return

            val ext = if (name.contains('.')) name.substringAfterLast('.', "").lowercase().trim() else ""
            if (ext.isBlank() || !ALL_SUPPORTED_NON_MEDIA_EXTENSIONS.contains(ext) || EXCLUDED_MEDIA_EXTENSIONS.contains(ext)) return

            val parent = when {
                path.isNotBlank() -> File(path).parentFile?.name ?: "Storage"
                else -> "Shared Storage"
            }

            discoveredFiles.add(
                DiscoveredFile(
                    id = id,
                    name = name,
                    path = path,
                    uriString = uriString,
                    sizeBytes = size,
                    dateModified = dateModified,
                    extension = ext,
                    parentFolder = parent
                )
            )
        }

        // 1. Query Android MediaStore for document and non-media files strictly
        try {
            val contentUri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MEDIA_TYPE
            )
            val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} != ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} AND " +
                    "${MediaStore.Files.FileColumns.MEDIA_TYPE} != ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO} AND " +
                    "${MediaStore.Files.FileColumns.MEDIA_TYPE} != ${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}"
            val cursor = context.contentResolver.query(contentUri, projection, selection, null, null)
            cursor?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndex(MediaStore.Files.FileColumns.SIZE)
                val dateCol = c.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val dataCol = c.getColumnIndex(MediaStore.Files.FileColumns.DATA)

                while (c.moveToNext()) {
                    if (cancellationFlag.get() || !currentCoroutineContext().isActive) break

                    val id = if (idCol != -1) c.getLong(idCol) else 0L
                    val name = if (nameCol != -1) c.getString(nameCol) else null
                    val size = if (sizeCol != -1) c.getLong(sizeCol) else 0L
                    val dateSec = if (dateCol != -1) c.getLong(dateCol) else 0L
                    val path = if (dataCol != -1) c.getString(dataCol) ?: "" else ""

                    if (name.isNullOrBlank()) continue
                    val itemUri = ContentUris.withAppendedId(contentUri, id)

                    var finalSize = size
                    var finalDateMillis = dateSec * 1000L
                    if (path.isNotBlank()) {
                        try {
                            val f = File(path)
                            if (f.exists() && f.canRead()) {
                                if (finalSize <= 0L) finalSize = f.length()
                                if (finalDateMillis <= 0L) finalDateMillis = f.lastModified()
                            }
                        } catch (_: Exception) {}
                    }

                    recordFile(
                        id = id.toString(),
                        name = name,
                        path = path,
                        uriString = itemUri.toString(),
                        size = finalSize,
                        dateModified = finalDateMillis
                    )

                    if (discoveredFiles.size % 100 == 0) {
                        onProgress(
                            DuplicateScanProgress(
                                isScanning = true,
                                stage = "Scanning document files (${discoveredFiles.size} found)...",
                                filesScannedCount = discoveredFiles.size,
                                totalCandidateFiles = 0,
                                currentCandidateIndex = 0,
                                duplicateGroupsFound = 0,
                                progressPercent = 0.15f
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Traversal of standard public document directories (strictly non-media)
        val publicDirs = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            File(Environment.getExternalStorageDirectory(), "Download"),
            File(Environment.getExternalStorageDirectory(), "Documents"),
            File(Environment.getExternalStorageDirectory(), "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents"),
            File(Environment.getExternalStorageDirectory(), "Telegram/Telegram Documents")
        )

        fun scanFolder(dir: File, depth: Int = 0) {
            if (depth > 6 || !dir.exists() || !dir.canRead() || !dir.isDirectory) return
            if (cancellationFlag.get()) return

            val files = try { dir.listFiles() } catch (_: Exception) { null } ?: return
            for (f in files) {
                if (cancellationFlag.get()) return
                try {
                    if (f.isDirectory && !f.name.startsWith(".")) {
                        val dirName = f.name.lowercase(Locale.US)
                        if (dirName == "dcim" || dirName == "pictures" || dirName == "movies" || dirName == "music" || dirName.contains("image") || dirName.contains("video")) {
                            continue
                        }
                        scanFolder(f, depth + 1)
                    } else if (f.isFile && f.length() > 0) {
                        val ext = f.extension.lowercase(Locale.US).trim()
                        if (ALL_SUPPORTED_NON_MEDIA_EXTENSIONS.contains(ext) && !EXCLUDED_MEDIA_EXTENSIONS.contains(ext)) {
                            recordFile(
                                id = f.canonicalPath,
                                name = f.name,
                                path = f.canonicalPath,
                                uriString = Uri.fromFile(f).toString(),
                                size = f.length(),
                                dateModified = f.lastModified()
                            )
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        for (dir in publicDirs) {
            if (cancellationFlag.get() || !currentCoroutineContext().isActive) break
            scanFolder(dir)
        }

        if (cancellationFlag.get() || !currentCoroutineContext().isActive) {
            return@withContext Pair(getSavedScanSummary(context), getCachedGroups(context))
        }

        // =========================================================================
        // STAGE 1: Candidate Identification by comparing actual file sizes.
        // Group files with matching sizes as candidates.
        // Files with unique sizes CANNOT be duplicates.
        // =========================================================================
        onProgress(
            DuplicateScanProgress(
                isScanning = true,
                stage = "Analyzing file sizes to identify candidates...",
                filesScannedCount = discoveredFiles.size,
                totalCandidateFiles = 0,
                currentCandidateIndex = 0,
                duplicateGroupsFound = 0,
                progressPercent = 0.25f
            )
        )

        val sizeCandidates = discoveredFiles
            .groupBy { it.sizeBytes }
            .filter { it.value.size >= 2 } // At least 2 files sharing the exact size

        val candidateFilesCount = sizeCandidates.values.sumOf { it.size }

        if (sizeCandidates.isEmpty() || candidateFilesCount == 0) {
            // No duplicate candidates found
            val emptySummary = DuplicateScanSummary(
                totalGroups = 0,
                totalDuplicateCopies = 0,
                totalStorageOccupiedBytes = 0L,
                totalStorageOccupiedFormatted = "0 B",
                potentialSavingsBytes = 0L,
                potentialSavingsFormatted = "0 B",
                lastScanTimestamp = System.currentTimeMillis(),
                lastScanFormatted = formatTimestamp(System.currentTimeMillis()),
                isScanned = true
            )
            saveScanSummary(context, emptySummary)
            saveCachedGroups(context, emptyList())
            onProgress(
                DuplicateScanProgress(
                    isScanning = false,
                    stage = "Scan complete. No duplicate files found.",
                    filesScannedCount = discoveredFiles.size,
                    totalCandidateFiles = 0,
                    currentCandidateIndex = 0,
                    duplicateGroupsFound = 0,
                    progressPercent = 1.0f
                )
            )
            return@withContext Pair(emptySummary, emptyList())
        }

        // =========================================================================
        // STAGE 2: Content Verification using streaming SHA-256 chunk reading.
        // Compute full SHA-256 hash without loading entire files into memory.
        // Files with identical SHA-256 hashes and sizes are verified identical duplicates.
        // =========================================================================
        fun calculateSha256(path: String, uriString: String): String? {
            val digest = try {
                MessageDigest.getInstance("SHA-256")
            } catch (e: Exception) {
                return null
            }

            var inputStream: InputStream? = null
            return try {
                val file = if (path.isNotBlank()) File(path) else null
                if (file != null && file.exists() && file.canRead()) {
                    inputStream = FileInputStream(file)
                } else if (uriString.isNotBlank()) {
                    inputStream = context.contentResolver.openInputStream(Uri.parse(uriString))
                }

                if (inputStream == null) return null

                val buffer = ByteArray(64 * 1024) // 64 KB streaming buffer
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    if (cancellationFlag.get()) return null
                    digest.update(buffer, 0, bytesRead)
                }

                val hashBytes = digest.digest()
                hashBytes.joinToString("") { "%02x".format(it) }
            } catch (e: Exception) {
                null
            } finally {
                try { inputStream?.close() } catch (_: Exception) {}
            }
        }

        var candidateIndex = 0
        var verifiedGroupsFound = 0
        val duplicateGroups = mutableListOf<DuplicateGroup>()

        val sdf = SimpleDateFormat("MMM dd, yyyy · hh:mm a", Locale.getDefault())

        for ((sizeBytes, fileGroup) in sizeCandidates) {
            if (cancellationFlag.get() || !currentCoroutineContext().isActive) break

            // Calculate hashes for this size bucket
            val hashedFiles = mutableListOf<Pair<DiscoveredFile, String>>()

            for (file in fileGroup) {
                if (cancellationFlag.get() || !currentCoroutineContext().isActive) break
                candidateIndex++

                val hash = calculateSha256(file.path, file.uriString)
                if (hash != null) {
                    hashedFiles.add(Pair(file, hash))
                }

                val percent = 0.25f + (0.70f * (candidateIndex.toFloat() / candidateFilesCount.toFloat())).coerceIn(0f, 0.70f)
                onProgress(
                    DuplicateScanProgress(
                        isScanning = true,
                        stage = "Verifying candidate contents (${candidateIndex}/$candidateFilesCount)...",
                        filesScannedCount = discoveredFiles.size,
                        totalCandidateFiles = candidateFilesCount,
                        currentCandidateIndex = candidateIndex,
                        duplicateGroupsFound = verifiedGroupsFound,
                        progressPercent = percent
                    )
                )
            }

            // Group by verified SHA-256 hash
            val exactDuplicates = hashedFiles
                .groupBy { it.second }
                .filter { it.value.size >= 2 }

            for ((hash, matches) in exactDuplicates) {
                verifiedGroupsFound++

                // Sort copies to designate the best copy to retain (original)
                // Priority: oldest date modified (earliest creation/download timestamp)
                val sortedMatches = matches.map { it.first }.sortedWith(
                    compareBy<DiscoveredFile> { it.dateModified }
                        .thenBy { it.path.length }
                        .thenBy { it.name }
                )

                // First copy is recommended to keep (Original)
                val duplicateItems = sortedMatches.mapIndexed { index, file ->
                    val isOrig = (index == 0)
                    DuplicateFileItem(
                        id = file.id,
                        name = file.name,
                        path = file.path,
                        uriString = file.uriString,
                        sizeBytes = file.sizeBytes,
                        sizeFormatted = formatBytes(file.sizeBytes),
                        dateModified = file.dateModified,
                        dateModifiedFormatted = if (file.dateModified > 0) sdf.format(Date(file.dateModified)) else "Unknown date",
                        extension = file.extension,
                        parentFolder = file.parentFolder,
                        sha256Hash = hash,
                        isOriginal = isOrig,
                        isSelected = false // By default, user selects or can use convenience actions
                    )
                }

                val representative = duplicateItems.first()
                val totalCopies = duplicateItems.size
                val removableCopies = totalCopies - 1
                val potentialSavings = removableCopies * sizeBytes

                val category = resolveCategory(representative.extension)

                val group = DuplicateGroup(
                    groupId = "${hash}_$sizeBytes",
                    representativeName = representative.name,
                    extension = representative.extension.uppercase(Locale.US),
                    category = category,
                    fileSizePerItem = sizeBytes,
                    fileSizeFormatted = formatBytes(sizeBytes),
                    totalCopiesCount = totalCopies,
                    removableCopiesCount = removableCopies,
                    potentialSavingsBytes = potentialSavings,
                    potentialSavingsFormatted = formatBytes(potentialSavings),
                    copies = duplicateItems,
                    isExpanded = false
                )
                duplicateGroups.add(group)
            }
        }

        if (cancellationFlag.get() || !currentCoroutineContext().isActive) {
            return@withContext Pair(getSavedScanSummary(context), getCachedGroups(context))
        }

        // =========================================================================
        // STAGE 3: Summary Construction & Persistence
        // =========================================================================
        val totalGroupsCount = duplicateGroups.size
        val totalRemovableCopies = duplicateGroups.sumOf { it.removableCopiesCount }
        val totalOccupiedBytes = duplicateGroups.sumOf { it.totalCopiesCount * it.fileSizePerItem }
        val totalPotentialSavings = duplicateGroups.sumOf { it.potentialSavingsBytes }
        val now = System.currentTimeMillis()

        val summary = DuplicateScanSummary(
            totalGroups = totalGroupsCount,
            totalDuplicateCopies = totalRemovableCopies,
            totalStorageOccupiedBytes = totalOccupiedBytes,
            totalStorageOccupiedFormatted = formatBytes(totalOccupiedBytes),
            potentialSavingsBytes = totalPotentialSavings,
            potentialSavingsFormatted = formatBytes(totalPotentialSavings),
            lastScanTimestamp = now,
            lastScanFormatted = formatTimestamp(now),
            isScanned = true
        )

        saveScanSummary(context, summary)
        saveCachedGroups(context, duplicateGroups)

        onProgress(
            DuplicateScanProgress(
                isScanning = false,
                stage = "Scan complete. Found $totalGroupsCount duplicate groups.",
                filesScannedCount = discoveredFiles.size,
                totalCandidateFiles = candidateFilesCount,
                currentCandidateIndex = candidateFilesCount,
                duplicateGroupsFound = totalGroupsCount,
                progressPercent = 1.0f
            )
        )

        Pair(summary, duplicateGroups)
    }

    /**
     * Safely deletes selected duplicate copies.
     *
     * STRICT SAFETY ENFORCEMENT:
     * - Never deletes all copies in any group (at least one copy is always kept).
     * - Deletes only the files explicitly selected by the user.
     * - Recalculates storage savings and refreshes persistent results immediately.
     */
    suspend fun deleteSelectedFiles(
        context: Context,
        filesToDelete: List<DuplicateFileItem>
    ): DeletionResult = withContext(Dispatchers.IO) {
        val currentGroups = getCachedGroups(context)
        var deletedCount = 0
        var freedBytes = 0L
        var failedCount = 0
        val errorMessages = mutableListOf<String>()

        val deletedIds = mutableSetOf<String>()

        // Safety enforcement: Group items by sha256 to ensure no group loses ALL copies
        val filesByGroup = filesToDelete.groupBy { it.sha256Hash }

        for ((hash, deleteList) in filesByGroup) {
            val matchingGroup = currentGroups.firstOrNull { it.copies.firstOrNull()?.sha256Hash == hash }
            if (matchingGroup != null) {
                // If the user somehow tried to delete every copy in the group, protect the original!
                val totalCopiesInGroup = matchingGroup.copies.size
                val sanitizedDeleteList = if (deleteList.size >= totalCopiesInGroup) {
                    deleteList.filter { !it.isOriginal }.ifEmpty {
                        deleteList.drop(1)
                    }
                } else {
                    deleteList
                }

                for (item in sanitizedDeleteList) {
                    var success = false

                    // 1. Try file path deletion
                    if (item.path.isNotBlank()) {
                        try {
                            val f = File(item.path)
                            if (f.exists()) {
                                success = f.delete()
                            }
                        } catch (e: Exception) {
                            // MediaStore fallback
                        }
                    }

                    // 2. Try MediaStore content resolver deletion if file delete did not succeed
                    if (!success && item.uriString.isNotBlank()) {
                        try {
                            val uri = Uri.parse(item.uriString)
                            val rows = context.contentResolver.delete(uri, null, null)
                            success = (rows > 0)
                        } catch (e: Exception) {
                            errorMessages.add("Could not delete ${item.name}: ${e.localizedMessage}")
                        }
                    }

                    if (success) {
                        deletedCount++
                        freedBytes += item.sizeBytes
                        deletedIds.add(item.id)
                    } else {
                        failedCount++
                    }
                }
            }
        }

        // Update cached duplicate groups after deletion
        val updatedGroups = mutableListOf<DuplicateGroup>()
        for (group in currentGroups) {
            val remainingCopies = group.copies.filter { !deletedIds.contains(it.id) }
            if (remainingCopies.size >= 2) {
                // Still has duplicates
                val hasOriginal = remainingCopies.any { it.isOriginal }
                val updatedCopies = if (!hasOriginal) {
                    remainingCopies.mapIndexed { idx, item -> item.copy(isOriginal = (idx == 0)) }
                } else {
                    remainingCopies
                }

                val totalCopies = updatedCopies.size
                val removableCopies = totalCopies - 1
                val potentialSavings = removableCopies * group.fileSizePerItem

                updatedGroups.add(
                    group.copy(
                        totalCopiesCount = totalCopies,
                        removableCopiesCount = removableCopies,
                        potentialSavingsBytes = potentialSavings,
                        potentialSavingsFormatted = formatBytes(potentialSavings),
                        copies = updatedCopies
                    )
                )
            }
            // If remaining copies <= 1, group is resolved and no longer contains duplicates!
        }

        val totalGroupsCount = updatedGroups.size
        val totalRemovableCopies = updatedGroups.sumOf { it.removableCopiesCount }
        val totalOccupiedBytes = updatedGroups.sumOf { it.totalCopiesCount * it.fileSizePerItem }
        val totalPotentialSavings = updatedGroups.sumOf { it.potentialSavingsBytes }

        val newSummary = DuplicateScanSummary(
            totalGroups = totalGroupsCount,
            totalDuplicateCopies = totalRemovableCopies,
            totalStorageOccupiedBytes = totalOccupiedBytes,
            totalStorageOccupiedFormatted = formatBytes(totalOccupiedBytes),
            potentialSavingsBytes = totalPotentialSavings,
            potentialSavingsFormatted = formatBytes(totalPotentialSavings),
            lastScanTimestamp = System.currentTimeMillis(),
            lastScanFormatted = formatTimestamp(System.currentTimeMillis()),
            isScanned = true
        )

        saveScanSummary(context, newSummary)
        saveCachedGroups(context, updatedGroups)

        DeletionResult(
            deletedCount = deletedCount,
            freedBytes = freedBytes,
            freedFormatted = formatBytes(freedBytes),
            failedCount = failedCount,
            errorMessages = errorMessages
        )
    }
}
