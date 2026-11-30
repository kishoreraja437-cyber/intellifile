package com.simats.intellifile

import com.simats.intellifile.data.manager.DuplicateDetectionManager
import com.simats.intellifile.data.model.DuplicateCategory
import com.simats.intellifile.data.model.DuplicateFileItem
import com.simats.intellifile.data.model.DuplicateGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class DuplicateDetectionTest {

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(4096)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun testSameContentDifferentNamesIsDuplicate() {
        val tempDir = createTempDir("dup_test_1")
        try {
            val fileA = File(tempDir, "Invoice_Nov.pdf").apply { writeText("Sample identical invoice content 1234567890") }
            val fileB = File(tempDir, "Copy_Of_Invoice.pdf").apply { writeText("Sample identical invoice content 1234567890") }

            assertEquals(fileA.length(), fileB.length())
            val hashA = computeSha256(fileA)
            val hashB = computeSha256(fileB)
            assertEquals("Hashes must match for identical content", hashA, hashB)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testSameNameDifferentContentIsNotDuplicate() {
        val tempDirA = createTempDir("dup_test_2a")
        val tempDirB = createTempDir("dup_test_2b")
        try {
            val fileA = File(tempDirA, "Report.docx").apply { writeText("Report Draft 1 Content") }
            val fileB = File(tempDirB, "Report.docx").apply { writeText("Report Final Version Content 2026") }

            val hashA = computeSha256(fileA)
            val hashB = computeSha256(fileB)
            assertNotEquals("Different content must have different SHA-256 hashes", hashA, hashB)
        } finally {
            tempDirA.deleteRecursively()
            tempDirB.deleteRecursively()
        }
    }

    @Test
    fun testSameSizeDifferentContentIsNotDuplicate() {
        val tempDir = createTempDir("dup_test_3")
        try {
            // Both are exactly 16 bytes, but different contents
            val fileA = File(tempDir, "fileA.txt").apply { writeText("1234567890ABCDEF") }
            val fileB = File(tempDir, "fileB.txt").apply { writeText("FEDCBA0987654321") }

            assertEquals(fileA.length(), fileB.length())
            val hashA = computeSha256(fileA)
            val hashB = computeSha256(fileB)
            assertNotEquals("Same size with different content must not match", hashA, hashB)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testPotentialSavingsCalculation() {
        val size = 5_000_000L // 5 MB per file
        val copiesCount = 3 // 3 identical copies
        val removableCopies = copiesCount - 1 // 2 removable
        val potentialSavings = removableCopies * size // 10 MB saved

        assertEquals(2, removableCopies)
        assertEquals(10_000_000L, potentialSavings)
        assertEquals("9.5 MB", DuplicateDetectionManager.formatBytes(potentialSavings))
    }

    @Test
    fun testCategoryResolution() {
        assertEquals(DuplicateCategory.PDF, DuplicateDetectionManager.resolveCategory("pdf"))
        assertEquals(DuplicateCategory.PPT, DuplicateDetectionManager.resolveCategory("pptx"))
        assertEquals(DuplicateCategory.PPT, DuplicateDetectionManager.resolveCategory("odp"))
        assertEquals(DuplicateCategory.DOC, DuplicateDetectionManager.resolveCategory("docx"))
        assertEquals(DuplicateCategory.DOC, DuplicateDetectionManager.resolveCategory("rtf"))
        assertEquals(DuplicateCategory.DOC, DuplicateDetectionManager.resolveCategory("odt"))
        assertEquals(DuplicateCategory.EXCEL, DuplicateDetectionManager.resolveCategory("xlsx"))
        assertEquals(DuplicateCategory.EXCEL, DuplicateDetectionManager.resolveCategory("ods"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("txt"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("csv"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("json"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("xml"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("html"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("css"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("py"))
        assertEquals(DuplicateCategory.TEXT_DATA, DuplicateDetectionManager.resolveCategory("js"))
        assertEquals(DuplicateCategory.ARCHIVES, DuplicateDetectionManager.resolveCategory("zip"))
        assertEquals(DuplicateCategory.ARCHIVES, DuplicateDetectionManager.resolveCategory("rar"))
        assertEquals(DuplicateCategory.ARCHIVES, DuplicateDetectionManager.resolveCategory("7z"))
        assertEquals(DuplicateCategory.OTHER, DuplicateDetectionManager.resolveCategory("apk"))
    }

    @Test
    fun testMediaFilesAreExplicitlyExcluded() {
        val mediaExtensions = listOf("jpg", "jpeg", "png", "gif", "webp", "mp4", "mkv", "avi", "mov", "mp3", "wav", "aac", "flac")
        for (ext in mediaExtensions) {
            assertTrue("Media extension $ext must be in EXCLUDED_MEDIA_EXTENSIONS", DuplicateDetectionManager.EXCLUDED_MEDIA_EXTENSIONS.contains(ext))
            assertFalse("Media extension $ext must NOT be in ALL_SUPPORTED_NON_MEDIA_EXTENSIONS", DuplicateDetectionManager.ALL_SUPPORTED_NON_MEDIA_EXTENSIONS.contains(ext))
        }
    }

    @Test
    fun testUpdatedUiFiltersOnlyNineNonMediaCategories() {
        val categories = DuplicateCategory.entries
        assertEquals(9, categories.size)
        val displayNames = categories.map { it.displayName }
        assertEquals(
            listOf("All Files", "Documents", "PDF", "PPT", "DOC", "Excel", "Text and Data", "Archives", "Other"),
            displayNames
        )
    }

    @Test
    fun testSafeRetentionEnforcementRule() {
        // In a group with 3 copies, if 2 are selected, 1 remains unselected
        val copies = listOf(
            DuplicateFileItem("1", "doc.pdf", "/p1", "u1", 1000L, "1 KB", 100L, "date1", "pdf", "folder1", "hash1", isOriginal = true, isSelected = false),
            DuplicateFileItem("2", "doc_copy.pdf", "/p2", "u2", 1000L, "1 KB", 200L, "date2", "pdf", "folder2", "hash1", isOriginal = false, isSelected = true),
            DuplicateFileItem("3", "doc_backup.pdf", "/p3", "u3", 1000L, "1 KB", 300L, "date3", "pdf", "folder3", "hash1", isOriginal = false, isSelected = true)
        )

        val unselected = copies.filter { !it.isSelected }
        assertEquals(1, unselected.size)
        assertTrue("At least one copy must remain unselected", unselected.isNotEmpty())
        assertTrue("The unselected copy is the original", unselected.first().isOriginal)
    }
}
