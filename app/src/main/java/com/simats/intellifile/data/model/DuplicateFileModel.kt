package com.simats.intellifile.data.model

import java.io.Serializable

/**
 * Represents an individual copy of a duplicate file found on the device.
 */
data class DuplicateFileItem(
    val id: String, // Unique identifier (e.g. MediaStore ID or path)
    val name: String,
    val path: String,
    val uriString: String,
    val sizeBytes: Long,
    val sizeFormatted: String,
    val dateModified: Long, // Epoch millis
    val dateModifiedFormatted: String,
    val extension: String,
    val parentFolder: String,
    val sha256Hash: String,
    val isOriginal: Boolean = false, // Recommended copy to keep
    var isSelected: Boolean = false  // Selected by user for deletion
) : Serializable

/**
 * Represents a group of identical files sharing the exact same size and SHA-256 hash.
 */
data class DuplicateGroup(
    val groupId: String,
    val representativeName: String,
    val extension: String,
    val category: DuplicateCategory,
    val fileSizePerItem: Long,
    val fileSizeFormatted: String,
    val totalCopiesCount: Int,
    val removableCopiesCount: Int,
    val potentialSavingsBytes: Long,
    val potentialSavingsFormatted: String,
    val copies: List<DuplicateFileItem>,
    var isExpanded: Boolean = false
) : Serializable

/**
 * Filter categories for the Duplicate Files screen.
 * Exclusively for documents, archives, code/data, and non-media formats.
 */
enum class DuplicateCategory(val displayName: String) {
    ALL("All Files"),
    DOCUMENTS("Documents"),
    PDF("PDF"),
    PPT("PPT"),
    DOC("DOC"),
    EXCEL("Excel"),
    TEXT_DATA("Text and Data"),
    ARCHIVES("Archives"),
    OTHER("Other")
}

/**
 * Summary of the latest duplicate scan.
 */
data class DuplicateScanSummary(
    val totalGroups: Int = 0,
    val totalDuplicateCopies: Int = 0, // Removable copies
    val totalStorageOccupiedBytes: Long = 0L,
    val totalStorageOccupiedFormatted: String = "0 B",
    val potentialSavingsBytes: Long = 0L,
    val potentialSavingsFormatted: String = "0 B",
    val lastScanTimestamp: Long = 0L,
    val lastScanFormatted: String = "Never scanned",
    val isScanned: Boolean = false
) : Serializable

/**
 * Live progress state emitted during a background duplicate scan.
 */
data class DuplicateScanProgress(
    val isScanning: Boolean = false,
    val stage: String = "",
    val filesScannedCount: Int = 0,
    val totalCandidateFiles: Int = 0,
    val currentCandidateIndex: Int = 0,
    val duplicateGroupsFound: Int = 0,
    val progressPercent: Float = 0f,
    val canCancel: Boolean = true
)

/**
 * Outcome of a safe deletion operation.
 */
data class DeletionResult(
    val deletedCount: Int,
    val freedBytes: Long,
    val freedFormatted: String,
    val failedCount: Int,
    val errorMessages: List<String>
)
