package com.simats.intellifile.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.simats.intellifile.data.manager.LocalFileManager
import com.simats.intellifile.ui.home.PriorityLevel
import com.simats.intellifile.data.model.ExtractedFolderRecord
import com.simats.intellifile.data.model.DocumentDto
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.simats.intellifile.data.model.DeadlineCategory
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.ReminderFilter
import com.simats.intellifile.data.model.ReminderType
import java.io.File

/**
 * Metadata record for user customizations stored locally on device.
 * Priority is nullable by default: files only have a priority if the user
 * has explicitly assigned one.
 */
data class LocalFileMetadata(
    val uriOrPath: String,
    val fileName: String,
    val priority: PriorityLevel? = null,
    val category: String = "Document",
    val isBookmarked: Boolean = false,
    val isVaultSynced: Boolean = false,
    val vaultDocId: Int? = null,
    val notes: String = "",
    val lastAccessed: Long = System.currentTimeMillis(),
    val dateAdded: Long = 0L,
    val lastOpened: Long = 0L,
    val contentCountLabel: String? = null,
    val contentCountValue: String? = null
)

class LocalFileDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    companion object {
        private const val DATABASE_NAME = "intellifile_local.db"
        private const val DATABASE_VERSION = 5

        private const val TABLE_METADATA = "local_file_metadata"
        private const val COL_URI_OR_PATH = "uri_or_path"
        private const val COL_FILE_NAME = "file_name"
        private const val COL_PRIORITY = "priority"
        private const val COL_CATEGORY = "category"
        private const val COL_IS_BOOKMARKED = "is_bookmarked"
        private const val COL_IS_VAULT_SYNCED = "is_vault_synced"
        private const val COL_VAULT_DOC_ID = "vault_doc_id"
        private const val COL_NOTES = "notes"
        private const val COL_LAST_ACCESSED = "last_accessed"
        private const val COL_DATE_ADDED = "date_added"
        private const val COL_LAST_OPENED = "last_opened"
        private const val COL_CONTENT_COUNT_LABEL = "content_count_label"
        private const val COL_CONTENT_COUNT_VALUE = "content_count_value"

        // Extracted Folders Table
        private const val TABLE_EXTRACTED_FOLDERS = "extracted_folders"
        private const val COL_FOLDER_PATH = "folder_path"
        private const val COL_FOLDER_NAME = "folder_name"
        private const val COL_SOURCE_ZIP_PATH = "source_zip_path"
        private const val COL_SOURCE_ZIP_NAME = "source_zip_name"
        private const val COL_TOTAL_FILES = "total_files"
        private const val COL_TOTAL_SUBFOLDERS = "total_subfolders"
        private const val COL_TOTAL_SIZE_BYTES = "total_size_bytes"
        private const val COL_EXTRACTED_DATE_MS = "extracted_date_ms"

        // Smart Document Reminders Table
        private const val TABLE_SMART_REMINDERS = "smart_document_reminders"
        private const val COL_REMINDER_ID = "id"
        private const val COL_REMINDER_VAULT_DOC_ID = "vault_doc_id"
        private const val COL_REMINDER_DOC_NAME = "document_name"
        private const val COL_REMINDER_FILE_PATH = "file_path"
        private const val COL_REMINDER_FILE_URI = "file_uri"
        private const val COL_REMINDER_DETECTED_MILLIS = "detected_date_millis"
        private const val COL_REMINDER_DETECTED_STR = "detected_date_str"
        private const val COL_REMINDER_PURPOSE = "purpose"
        private const val COL_REMINDER_CATEGORY = "category"
        private const val COL_REMINDER_TYPE = "reminder_type"
        private const val COL_REMINDER_SNIPPET = "snippet"
        private const val COL_REMINDER_DESCRIPTION = "description"
        private const val COL_REMINDER_NOTIFICATION_SCHEDULE = "notification_schedule"
        private const val COL_REMINDER_PAGE_SLIDE = "page_or_slide"
        private const val COL_REMINDER_CONFIDENCE = "confidence"
        private const val COL_REMINDER_STATUS = "status"
        private const val COL_REMINDER_REMIND_AT = "remind_at_millis"
        private const val COL_REMINDER_IS_COMPLETED = "is_completed"
        private const val COL_REMINDER_IS_DELETED = "is_deleted"
        private const val COL_REMINDER_SCHEDULED_IDS = "scheduled_notification_ids"
        private const val COL_REMINDER_DELIVERY_STATUS = "delivery_status"
        private const val COL_REMINDER_CREATED_AT = "created_at"

        @Volatile
        private var instance: LocalFileDatabaseHelper? = null

        fun getInstance(context: Context): LocalFileDatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: LocalFileDatabaseHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createQuery = """
            CREATE TABLE $TABLE_METADATA (
                $COL_URI_OR_PATH TEXT PRIMARY KEY,
                $COL_FILE_NAME TEXT NOT NULL,
                $COL_PRIORITY TEXT DEFAULT NULL,
                $COL_CATEGORY TEXT NOT NULL DEFAULT 'Document',
                $COL_IS_BOOKMARKED INTEGER NOT NULL DEFAULT 0,
                $COL_IS_VAULT_SYNCED INTEGER NOT NULL DEFAULT 0,
                $COL_VAULT_DOC_ID INTEGER,
                $COL_NOTES TEXT DEFAULT '',
                $COL_LAST_ACCESSED INTEGER NOT NULL DEFAULT 0,
                $COL_DATE_ADDED INTEGER NOT NULL DEFAULT 0,
                $COL_LAST_OPENED INTEGER NOT NULL DEFAULT 0,
                $COL_CONTENT_COUNT_LABEL TEXT DEFAULT NULL,
                $COL_CONTENT_COUNT_VALUE TEXT DEFAULT NULL
            )
        """.trimIndent()
        db.execSQL(createQuery)
        createExtractedFoldersTable(db)
        createSmartRemindersTable(db)
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_DESCRIPTION TEXT DEFAULT ''")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_NOTIFICATION_SCHEDULE TEXT DEFAULT 'AI_9_16'")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_TYPE TEXT DEFAULT 'AI'")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_IS_DELETED INTEGER DEFAULT 0")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_SCHEDULED_IDS TEXT DEFAULT ''")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_DELIVERY_STATUS TEXT DEFAULT ''")
        } catch (_: Exception) {}
    }

    private fun createExtractedFoldersTable(db: SQLiteDatabase) {
        val query = """
            CREATE TABLE IF NOT EXISTS $TABLE_EXTRACTED_FOLDERS (
                $COL_FOLDER_PATH TEXT PRIMARY KEY,
                $COL_FOLDER_NAME TEXT NOT NULL,
                $COL_SOURCE_ZIP_PATH TEXT,
                $COL_SOURCE_ZIP_NAME TEXT,
                $COL_TOTAL_FILES INTEGER NOT NULL DEFAULT 0,
                $COL_TOTAL_SUBFOLDERS INTEGER NOT NULL DEFAULT 0,
                $COL_TOTAL_SIZE_BYTES INTEGER NOT NULL DEFAULT 0,
                $COL_EXTRACTED_DATE_MS INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent()
        try {
            db.execSQL(query)
        } catch (_: Exception) {}
    }

    private fun createSmartRemindersTable(db: SQLiteDatabase) {
        val query = """
            CREATE TABLE IF NOT EXISTS $TABLE_SMART_REMINDERS (
                $COL_REMINDER_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_REMINDER_VAULT_DOC_ID INTEGER,
                $COL_REMINDER_DOC_NAME TEXT NOT NULL,
                $COL_REMINDER_FILE_PATH TEXT DEFAULT '',
                $COL_REMINDER_FILE_URI TEXT DEFAULT '',
                $COL_REMINDER_DETECTED_MILLIS INTEGER NOT NULL,
                $COL_REMINDER_DETECTED_STR TEXT NOT NULL,
                $COL_REMINDER_PURPOSE TEXT NOT NULL,
                $COL_REMINDER_CATEGORY TEXT NOT NULL,
                $COL_REMINDER_TYPE TEXT DEFAULT 'AI',
                $COL_REMINDER_SNIPPET TEXT DEFAULT '',
                $COL_REMINDER_DESCRIPTION TEXT DEFAULT '',
                $COL_REMINDER_NOTIFICATION_SCHEDULE TEXT DEFAULT 'AI_9_16',
                $COL_REMINDER_PAGE_SLIDE TEXT DEFAULT 'Page 1',
                $COL_REMINDER_CONFIDENCE TEXT NOT NULL,
                $COL_REMINDER_STATUS TEXT NOT NULL,
                $COL_REMINDER_REMIND_AT INTEGER NOT NULL DEFAULT 0,
                $COL_REMINDER_IS_COMPLETED INTEGER NOT NULL DEFAULT 0,
                $COL_REMINDER_IS_DELETED INTEGER NOT NULL DEFAULT 0,
                $COL_REMINDER_SCHEDULED_IDS TEXT DEFAULT '',
                $COL_REMINDER_DELIVERY_STATUS TEXT DEFAULT '',
                $COL_REMINDER_CREATED_AT INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent()
        try {
            db.execSQL(query)
        } catch (_: Exception) {}
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) {
            try {
                db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_DATE_ADDED INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_LAST_OPENED INTEGER NOT NULL DEFAULT 0")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_CONTENT_COUNT_LABEL TEXT DEFAULT NULL")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_CONTENT_COUNT_VALUE TEXT DEFAULT NULL")
            } catch (_: Exception) {}
        }
        if (oldVersion < 4) {
            createExtractedFoldersTable(db)
        }
        if (oldVersion < 5) {
            createSmartRemindersTable(db)
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        try {
            db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_DATE_ADDED INTEGER NOT NULL DEFAULT 0")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_LAST_OPENED INTEGER NOT NULL DEFAULT 0")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_CONTENT_COUNT_LABEL TEXT DEFAULT NULL")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_METADATA ADD COLUMN $COL_CONTENT_COUNT_VALUE TEXT DEFAULT NULL")
        } catch (_: Exception) {}
        createExtractedFoldersTable(db)
        createSmartRemindersTable(db)
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_DESCRIPTION TEXT DEFAULT ''")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_NOTIFICATION_SCHEDULE TEXT DEFAULT 'AI_9_16'")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_TYPE TEXT DEFAULT 'AI'")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_IS_DELETED INTEGER DEFAULT 0")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_SCHEDULED_IDS TEXT DEFAULT ''")
        } catch (_: Exception) {}
        try {
            db.execSQL("ALTER TABLE $TABLE_SMART_REMINDERS ADD COLUMN $COL_REMINDER_DELIVERY_STATUS TEXT DEFAULT ''")
        } catch (_: Exception) {}
    }

    /**
     * Retrieves all metadata stored locally indexed by URI or file path.
     */
    fun getAllMetadata(): Map<String, LocalFileMetadata> {
        val resultMap = mutableMapOf<String, LocalFileMetadata>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_METADATA,
            null,
            null,
            null,
            null,
            null,
            null
        )

        cursor.use { c ->
            val colKey = c.getColumnIndexOrThrow(COL_URI_OR_PATH)
            val colName = c.getColumnIndexOrThrow(COL_FILE_NAME)
            val colPriority = c.getColumnIndexOrThrow(COL_PRIORITY)
            val colCategory = c.getColumnIndexOrThrow(COL_CATEGORY)
            val colBookmarked = c.getColumnIndexOrThrow(COL_IS_BOOKMARKED)
            val colVault = c.getColumnIndexOrThrow(COL_IS_VAULT_SYNCED)
            val colVaultDocId = c.getColumnIndexOrThrow(COL_VAULT_DOC_ID)
            val colNotes = c.getColumnIndexOrThrow(COL_NOTES)
            val colAccessed = c.getColumnIndexOrThrow(COL_LAST_ACCESSED)
            val colDateAdded = c.getColumnIndex(COL_DATE_ADDED)
            val colLastOpened = c.getColumnIndex(COL_LAST_OPENED)
            val colCountLabel = c.getColumnIndex(COL_CONTENT_COUNT_LABEL)
            val colCountValue = c.getColumnIndex(COL_CONTENT_COUNT_VALUE)

            while (c.moveToNext()) {
                val key = c.getString(colKey)
                val fileName = c.getString(colName) ?: ""
                val priorityStr = if (!c.isNull(colPriority)) c.getString(colPriority) else null
                val priority = priorityStr?.let {
                    try {
                        PriorityLevel.valueOf(it.uppercase())
                    } catch (e: Exception) {
                        null
                    }
                }

                val item = LocalFileMetadata(
                    uriOrPath = key,
                    fileName = fileName,
                    priority = priority,
                    category = c.getString(colCategory),
                    isBookmarked = c.getInt(colBookmarked) == 1,
                    isVaultSynced = c.getInt(colVault) == 1,
                    vaultDocId = if (c.isNull(colVaultDocId)) null else c.getInt(colVaultDocId),
                    notes = c.getString(colNotes) ?: "",
                    lastAccessed = c.getLong(colAccessed),
                    dateAdded = if (colDateAdded != -1 && !c.isNull(colDateAdded)) c.getLong(colDateAdded) else 0L,
                    lastOpened = if (colLastOpened != -1 && !c.isNull(colLastOpened)) c.getLong(colLastOpened) else 0L,
                    contentCountLabel = if (colCountLabel != -1 && !c.isNull(colCountLabel)) c.getString(colCountLabel) else null,
                    contentCountValue = if (colCountValue != -1 && !c.isNull(colCountValue)) c.getString(colCountValue) else null
                )

                resultMap[key] = item
                if (fileName.isNotBlank()) {
                    val existing = resultMap[fileName]
                    if (existing == null || (item.priority != null && existing.priority == null)) {
                        resultMap[fileName] = item
                        resultMap[fileName.lowercase()] = item
                    }
                }
            }
        }

        return resultMap
    }

    /**
     * Gets metadata for a specific file by uri or path or fileName.
     */
    fun getMetadata(key: String): LocalFileMetadata? {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_METADATA,
            null,
            "$COL_URI_OR_PATH = ? OR $COL_FILE_NAME = ? OR LOWER($COL_FILE_NAME) = LOWER(?)",
            arrayOf(key, key, key),
            null,
            null,
            null
        )

        cursor.use { c ->
            if (c.moveToFirst()) {
                val colPriority = c.getColumnIndexOrThrow(COL_PRIORITY)
                val priorityStr = if (!c.isNull(colPriority)) c.getString(colPriority) else null
                val priority = priorityStr?.let {
                    try {
                        PriorityLevel.valueOf(it.uppercase())
                    } catch (e: Exception) {
                        null
                    }
                }

                val colVaultDocId = c.getColumnIndexOrThrow(COL_VAULT_DOC_ID)
                val colDateAdded = c.getColumnIndex(COL_DATE_ADDED)
                val colLastOpened = c.getColumnIndex(COL_LAST_OPENED)
                val colCountLabel = c.getColumnIndex(COL_CONTENT_COUNT_LABEL)
                val colCountValue = c.getColumnIndex(COL_CONTENT_COUNT_VALUE)

                return LocalFileMetadata(
                    uriOrPath = c.getString(c.getColumnIndexOrThrow(COL_URI_OR_PATH)),
                    fileName = c.getString(c.getColumnIndexOrThrow(COL_FILE_NAME)),
                    priority = priority,
                    category = c.getString(c.getColumnIndexOrThrow(COL_CATEGORY)),
                    isBookmarked = c.getInt(c.getColumnIndexOrThrow(COL_IS_BOOKMARKED)) == 1,
                    isVaultSynced = c.getInt(c.getColumnIndexOrThrow(COL_IS_VAULT_SYNCED)) == 1,
                    vaultDocId = if (c.isNull(colVaultDocId)) null else c.getInt(colVaultDocId),
                    notes = c.getString(c.getColumnIndexOrThrow(COL_NOTES)) ?: "",
                    lastAccessed = c.getLong(c.getColumnIndexOrThrow(COL_LAST_ACCESSED)),
                    dateAdded = if (colDateAdded != -1 && !c.isNull(colDateAdded)) c.getLong(colDateAdded) else 0L,
                    lastOpened = if (colLastOpened != -1 && !c.isNull(colLastOpened)) c.getLong(colLastOpened) else 0L,
                    contentCountLabel = if (colCountLabel != -1 && !c.isNull(colCountLabel)) c.getString(colCountLabel) else null,
                    contentCountValue = if (colCountValue != -1 && !c.isNull(colCountValue)) c.getString(colCountValue) else null
                )
            }
        }
        return null
    }

    /**
     * Checks if a file is currently bookmarked.
     */
    fun isBookmarked(uriOrPath: String): Boolean {
        return getMetadata(uriOrPath)?.isBookmarked == true
    }

    /**
     * Explicitly sets bookmark status for a file without overwriting other columns.
     */
    fun setBookmarked(uriOrPath: String, fileName: String, isBookmarked: Boolean) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val updateValues = ContentValues().apply {
            put(COL_IS_BOOKMARKED, if (isBookmarked) 1 else 0)
            if (fileName.isNotBlank()) {
                put(COL_FILE_NAME, fileName)
            }
            put(COL_LAST_ACCESSED, now)
        }
        val rows = db.update(TABLE_METADATA, updateValues, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
        if (rows <= 0) {
            val insertValues = ContentValues().apply {
                put(COL_URI_OR_PATH, uriOrPath)
                put(COL_FILE_NAME, fileName)
                put(COL_IS_BOOKMARKED, if (isBookmarked) 1 else 0)
                put(COL_LAST_ACCESSED, now)
            }
            db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
        }
        if (fileName.isNotBlank() && fileName != uriOrPath) {
            db.update(TABLE_METADATA, updateValues, "$COL_FILE_NAME = ?", arrayOf(fileName))
        }
        LocalFileManager.invalidateCache()
    }

    /**
     * Updates or inserts a priority level explicitly set by the user without losing existing metadata.
     */
    fun setPriority(uriOrPath: String, fileName: String, priority: PriorityLevel?) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val updateValues = ContentValues().apply {
            if (priority != null) {
                put(COL_PRIORITY, priority.name)
            } else {
                putNull(COL_PRIORITY)
            }
            if (fileName.isNotBlank()) {
                put(COL_FILE_NAME, fileName)
            }
            put(COL_LAST_ACCESSED, now)
        }
        val rows = db.update(TABLE_METADATA, updateValues, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
        if (rows <= 0) {
            val insertValues = ContentValues().apply {
                put(COL_URI_OR_PATH, uriOrPath)
                put(COL_FILE_NAME, fileName)
                if (priority != null) {
                    put(COL_PRIORITY, priority.name)
                } else {
                    putNull(COL_PRIORITY)
                }
                put(COL_LAST_ACCESSED, now)
            }
            db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
        }
        if (fileName.isNotBlank() && fileName != uriOrPath) {
            db.update(TABLE_METADATA, updateValues, "$COL_FILE_NAME = ?", arrayOf(fileName))
        }
        LocalFileManager.invalidateCache()
    }

    /**
     * Toggles bookmark state for a file, returning the new bookmark status.
     */
    fun toggleBookmark(uriOrPath: String, fileName: String): Boolean {
        val isCurrentlyBookmarked = isBookmarked(uriOrPath)
        val newBookmarked = !isCurrentlyBookmarked
        setBookmarked(uriOrPath, fileName, newBookmarked)
        return newBookmarked
    }

    /**
     * Marks a file as synced to the IntelliSpace with an optional server document ID without destroying other columns.
     */
    fun setVaultStatus(uriOrPath: String, fileName: String, isSynced: Boolean, vaultDocId: Int? = null) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val updateValues = ContentValues().apply {
            put(COL_IS_VAULT_SYNCED, if (isSynced) 1 else 0)
            if (vaultDocId != null) {
                put(COL_VAULT_DOC_ID, vaultDocId)
            }
            if (fileName.isNotBlank()) {
                put(COL_FILE_NAME, fileName)
            }
            put(COL_LAST_ACCESSED, now)
        }
        val rows = db.update(TABLE_METADATA, updateValues, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
        if (rows <= 0) {
            val insertValues = ContentValues().apply {
                put(COL_URI_OR_PATH, uriOrPath)
                put(COL_FILE_NAME, fileName)
                put(COL_IS_VAULT_SYNCED, if (isSynced) 1 else 0)
                if (vaultDocId != null) {
                    put(COL_VAULT_DOC_ID, vaultDocId)
                }
                put(COL_LAST_ACCESSED, now)
            }
            db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
        }
        if (fileName.isNotBlank() && fileName != uriOrPath) {
            db.update(TABLE_METADATA, updateValues, "$COL_FILE_NAME = ?", arrayOf(fileName))
        }
        LocalFileManager.invalidateCache()
    }

    /**
     * Restores priorities, IntelliSpace vault sync state, and metadata
     * from verified server documents. Prevents priority loss across restarts.
     */
    fun restoreServerDocuments(documents: List<DocumentDto>) {
        if (documents.isEmpty()) return
        try {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val now = System.currentTimeMillis()
                for (doc in documents) {
                    val rawTitle = doc.title.trim()
                    if (rawTitle.isBlank()) continue

                    val serverPriority = doc.priority?.let {
                        try {
                            PriorityLevel.valueOf(it.uppercase())
                        } catch (_: Exception) {
                            null
                        }
                    }

                    val keysToCheck = mutableListOf(rawTitle)
                    if (!doc.location.isNullOrBlank() && doc.location != "Internal Storage") {
                        keysToCheck.add(doc.location)
                    }

                    for (k in keysToCheck) {
                        val cv = ContentValues().apply {
                            put(COL_FILE_NAME, rawTitle)
                            put(COL_IS_VAULT_SYNCED, 1)
                            put(COL_VAULT_DOC_ID, doc.id)
                            if (serverPriority != null) {
                                put(COL_PRIORITY, serverPriority.name)
                            }
                            if (doc.is_bookmarked) {
                                put(COL_IS_BOOKMARKED, 1)
                            }
                            if (!doc.category.isNullOrBlank()) {
                                put(COL_CATEGORY, doc.category)
                            }
                            if (doc.total_pages > 0) {
                                val label = when (doc.format?.uppercase()) {
                                    "PPT", "PPTX" -> "Total Slides"
                                    "XLS", "XLSX" -> "Total Sheets"
                                    "CSV" -> "Total Rows"
                                    else -> "Total Pages"
                                }
                                put(COL_CONTENT_COUNT_LABEL, label)
                                put(COL_CONTENT_COUNT_VALUE, doc.total_pages.toString())
                            }
                            put(COL_LAST_ACCESSED, now)
                        }

                        val updated = db.update(
                            TABLE_METADATA,
                            cv,
                            "$COL_URI_OR_PATH = ? OR (LOWER($COL_FILE_NAME) = LOWER(?) AND $COL_PRIORITY IS NULL)",
                            arrayOf(k, rawTitle)
                        )
                        if (updated <= 0) {
                            cv.put(COL_URI_OR_PATH, k)
                            db.insertWithOnConflict(TABLE_METADATA, null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            LocalFileManager.invalidateCache()
        } catch (e: Exception) {
            android.util.Log.e("LocalFileDB", "Error restoring server documents", e)
        }
    }

    /**
     * Removes IntelliSpace sync status for a deleted document.
     */
    fun removeVaultStatus(vaultDocId: Int, title: String = "") {
        try {
            val db = writableDatabase
            val cv = ContentValues().apply {
                put(COL_IS_VAULT_SYNCED, 0)
                putNull(COL_VAULT_DOC_ID)
            }
            if (title.isNotBlank()) {
                db.update(
                    TABLE_METADATA,
                    cv,
                    "$COL_VAULT_DOC_ID = ? OR LOWER($COL_FILE_NAME) = ?",
                    arrayOf(vaultDocId.toString(), title.trim().lowercase())
                )
            } else {
                db.update(
                    TABLE_METADATA,
                    cv,
                    "$COL_VAULT_DOC_ID = ?",
                    arrayOf(vaultDocId.toString())
                )
            }
            LocalFileManager.invalidateCache()
        } catch (e: Exception) {
            android.util.Log.e("LocalFileDB", "Error removing vault status", e)
        }
    }

    /**
     * Synchronizes local metadata with the server's IntelliSpace document list.
     * Any row where is_vault_synced = 1 that is no longer present on the server has its synced flag reset to 0.
     */
    fun syncVaultStatus(validVaultDocIds: Set<Int>, validTitles: Set<String>) {
        try {
            val db = writableDatabase
            val cursor = db.query(
                TABLE_METADATA,
                arrayOf(COL_URI_OR_PATH, COL_FILE_NAME, COL_VAULT_DOC_ID),
                "$COL_IS_VAULT_SYNCED = 1",
                null, null, null, null
            )
            val toReset = mutableListOf<String>()
            cursor.use { c ->
                val colKey = c.getColumnIndexOrThrow(COL_URI_OR_PATH)
                val colName = c.getColumnIndexOrThrow(COL_FILE_NAME)
                val colDocId = c.getColumnIndexOrThrow(COL_VAULT_DOC_ID)
                while (c.moveToNext()) {
                    val key = c.getString(colKey)
                    val name = c.getString(colName)?.trim()?.lowercase() ?: ""
                    val docId = if (c.isNull(colDocId)) null else c.getInt(colDocId)

                    val isValid = (docId != null && validVaultDocIds.contains(docId)) ||
                            (name.isNotBlank() && validTitles.contains(name))
                    if (!isValid) {
                        toReset.add(key)
                    }
                }
            }
            if (toReset.isNotEmpty()) {
                db.beginTransaction()
                try {
                    val cv = ContentValues().apply {
                        put(COL_IS_VAULT_SYNCED, 0)
                        putNull(COL_VAULT_DOC_ID)
                    }
                    for (k in toReset) {
                        db.update(TABLE_METADATA, cv, "$COL_URI_OR_PATH = ?", arrayOf(k))
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                LocalFileManager.invalidateCache()
            }
        } catch (e: Exception) {
            android.util.Log.e("LocalFileDB", "Error syncing vault status", e)
        }
    }

    /**
     * Records a file opening event inside IntelliFile.
     */
    fun recordFileOpened(uriOrPath: String, fileName: String, timestamp: Long = System.currentTimeMillis()) {
        try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_LAST_OPENED, timestamp)
                put(COL_LAST_ACCESSED, timestamp)
            }
            val updated = db.update(TABLE_METADATA, values, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
            if (updated <= 0) {
                val insertValues = ContentValues().apply {
                    put(COL_URI_OR_PATH, uriOrPath)
                    put(COL_FILE_NAME, fileName)
                    put(COL_LAST_OPENED, timestamp)
                    put(COL_LAST_ACCESSED, timestamp)
                }
                db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
            }
            if (fileName.isNotBlank() && fileName != uriOrPath) {
                db.update(TABLE_METADATA, values, "$COL_FILE_NAME = ? AND $COL_LAST_OPENED < ?", arrayOf(fileName, timestamp.toString()))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Retrieves the last opened timestamp from IntelliFile.
     * Returns null if never opened through IntelliFile.
     */
    fun getLastOpened(uriOrPath: String, fileName: String): Long? {
        try {
            val db = readableDatabase
            var cursor = db.query(
                TABLE_METADATA,
                arrayOf(COL_LAST_OPENED),
                "$COL_URI_OR_PATH = ?",
                arrayOf(uriOrPath),
                null, null, null
            )
            cursor.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(COL_LAST_OPENED)
                    if (idx != -1) {
                        val ts = c.getLong(idx)
                        if (ts > 0L) return ts
                    }
                }
            }
            if (fileName.isNotBlank() && fileName != uriOrPath) {
                cursor = db.query(
                    TABLE_METADATA,
                    arrayOf(COL_LAST_OPENED),
                    "$COL_FILE_NAME = ?",
                    arrayOf(fileName),
                    null, null, null
                )
                cursor.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(COL_LAST_OPENED)
                        if (idx != -1) {
                            val ts = c.getLong(idx)
                            if (ts > 0L) return ts
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Stores the MediaStore Date Added timestamp for persistent offline lookup.
     */
    fun setDateAdded(uriOrPath: String, fileName: String, dateAddedMs: Long) {
        if (dateAddedMs <= 0L) return
        try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_DATE_ADDED, dateAddedMs)
            }
            val updated = db.update(TABLE_METADATA, values, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
            if (updated <= 0) {
                val insertValues = ContentValues().apply {
                    put(COL_URI_OR_PATH, uriOrPath)
                    put(COL_FILE_NAME, fileName)
                    put(COL_DATE_ADDED, dateAddedMs)
                }
                db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Retrieves the cached Date Added timestamp.
     */
    fun getDateAdded(uriOrPath: String, fileName: String): Long? {
        try {
            val db = readableDatabase
            var cursor = db.query(
                TABLE_METADATA,
                arrayOf(COL_DATE_ADDED),
                "$COL_URI_OR_PATH = ?",
                arrayOf(uriOrPath),
                null, null, null
            )
            cursor.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(COL_DATE_ADDED)
                    if (idx != -1) {
                        val ts = c.getLong(idx)
                        if (ts > 0L) return ts
                    }
                }
            }
            if (fileName.isNotBlank() && fileName != uriOrPath) {
                cursor = db.query(
                    TABLE_METADATA,
                    arrayOf(COL_DATE_ADDED),
                    "$COL_FILE_NAME = ?",
                    arrayOf(fileName),
                    null, null, null
                )
                cursor.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(COL_DATE_ADDED)
                        if (idx != -1) {
                            val ts = c.getLong(idx)
                            if (ts > 0L) return ts
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Caches calculated content counts (pages, slides, sheets, rows, lines)
     * so subsequent opens load instantly without re-parsing files.
     */
    fun setCachedContentCount(uriOrPath: String, fileName: String, label: String, value: String) {
        try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_CONTENT_COUNT_LABEL, label)
                put(COL_CONTENT_COUNT_VALUE, value)
            }
            val updated = db.update(TABLE_METADATA, values, "$COL_URI_OR_PATH = ?", arrayOf(uriOrPath))
            if (updated <= 0) {
                val insertValues = ContentValues().apply {
                    put(COL_URI_OR_PATH, uriOrPath)
                    put(COL_FILE_NAME, fileName)
                    put(COL_CONTENT_COUNT_LABEL, label)
                    put(COL_CONTENT_COUNT_VALUE, value)
                }
                db.insertWithOnConflict(TABLE_METADATA, null, insertValues, SQLiteDatabase.CONFLICT_IGNORE)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Retrieves cached content count.
     */
    fun getCachedContentCount(uriOrPath: String, fileName: String): Pair<String, String>? {
        try {
            val db = readableDatabase
            var cursor = db.query(
                TABLE_METADATA,
                arrayOf(COL_CONTENT_COUNT_LABEL, COL_CONTENT_COUNT_VALUE),
                "$COL_URI_OR_PATH = ?",
                arrayOf(uriOrPath),
                null, null, null
            )
            cursor.use { c ->
                if (c.moveToFirst()) {
                    val lIdx = c.getColumnIndex(COL_CONTENT_COUNT_LABEL)
                    val vIdx = c.getColumnIndex(COL_CONTENT_COUNT_VALUE)
                    if (lIdx != -1 && vIdx != -1 && !c.isNull(lIdx) && !c.isNull(vIdx)) {
                        val label = c.getString(lIdx)
                        val value = c.getString(vIdx)
                        if (!label.isNullOrBlank() && !value.isNullOrBlank()) {
                            return Pair(label, value)
                        }
                    }
                }
            }
            if (fileName.isNotBlank() && fileName != uriOrPath) {
                cursor = db.query(
                    TABLE_METADATA,
                    arrayOf(COL_CONTENT_COUNT_LABEL, COL_CONTENT_COUNT_VALUE),
                    "$COL_FILE_NAME = ?",
                    arrayOf(fileName),
                    null, null, null
                )
                cursor.use { c ->
                    if (c.moveToFirst()) {
                        val lIdx = c.getColumnIndex(COL_CONTENT_COUNT_LABEL)
                        val vIdx = c.getColumnIndex(COL_CONTENT_COUNT_VALUE)
                        if (lIdx != -1 && vIdx != -1 && !c.isNull(lIdx) && !c.isNull(vIdx)) {
                            val label = c.getString(lIdx)
                            val value = c.getString(vIdx)
                            if (!label.isNullOrBlank() && !value.isNullOrBlank()) {
                                return Pair(label, value)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Records an extracted ZIP folder into the database.
     */
    fun recordExtractedFolder(record: ExtractedFolderRecord): Boolean {
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_FOLDER_PATH, record.folderPath)
                put(COL_FOLDER_NAME, record.folderName)
                put(COL_SOURCE_ZIP_PATH, record.sourceZipPath)
                put(COL_SOURCE_ZIP_NAME, record.sourceZipName)
                put(COL_TOTAL_FILES, record.totalFiles)
                put(COL_TOTAL_SUBFOLDERS, record.totalSubfolders)
                put(COL_TOTAL_SIZE_BYTES, record.totalSizeBytes)
                put(COL_EXTRACTED_DATE_MS, record.extractedDateMs)
            }
            db.insertWithOnConflict(TABLE_EXTRACTED_FOLDERS, null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Retrieves all recorded extracted folders, verifying they still exist on disk.
     */
    fun getAllExtractedFolders(): List<ExtractedFolderRecord> {
        val list = mutableListOf<ExtractedFolderRecord>()
        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_EXTRACTED_FOLDERS,
                null,
                null,
                null,
                null,
                null,
                "$COL_EXTRACTED_DATE_MS DESC"
            )
            cursor.use { c ->
                val pathIdx = c.getColumnIndex(COL_FOLDER_PATH)
                val nameIdx = c.getColumnIndex(COL_FOLDER_NAME)
                val zipPathIdx = c.getColumnIndex(COL_SOURCE_ZIP_PATH)
                val zipNameIdx = c.getColumnIndex(COL_SOURCE_ZIP_NAME)
                val filesIdx = c.getColumnIndex(COL_TOTAL_FILES)
                val subfoldersIdx = c.getColumnIndex(COL_TOTAL_SUBFOLDERS)
                val sizeIdx = c.getColumnIndex(COL_TOTAL_SIZE_BYTES)
                val dateIdx = c.getColumnIndex(COL_EXTRACTED_DATE_MS)

                while (c.moveToNext()) {
                    val path = c.getString(pathIdx) ?: continue
                    val folderFile = File(path)
                    // If the folder was deleted on disk by user or another app, clean it up
                    if (!folderFile.exists()) {
                        deleteExtractedFolderRecord(path)
                        continue
                    }
                    list.add(
                        ExtractedFolderRecord(
                            folderPath = path,
                            folderName = c.getString(nameIdx) ?: folderFile.name,
                            sourceZipPath = if (zipPathIdx != -1) c.getString(zipPathIdx) ?: "" else "",
                            sourceZipName = if (zipNameIdx != -1) c.getString(zipNameIdx) ?: "" else "",
                            totalFiles = if (filesIdx != -1) c.getInt(filesIdx) else 0,
                            totalSubfolders = if (subfoldersIdx != -1) c.getInt(subfoldersIdx) else 0,
                            totalSizeBytes = if (sizeIdx != -1) c.getLong(sizeIdx) else folderFile.length(),
                            extractedDateMs = if (dateIdx != -1) c.getLong(dateIdx) else folderFile.lastModified()
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    /**
     * Deletes an extracted folder record.
     */
    fun deleteExtractedFolderRecord(folderPath: String): Boolean {
        return try {
            val db = writableDatabase
            db.delete(TABLE_EXTRACTED_FOLDERS, "$COL_FOLDER_PATH = ?", arrayOf(folderPath)) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Checks if a ZIP file has already been extracted.
     */
    fun getExtractedFolderForZip(zipPathOrName: String): ExtractedFolderRecord? {
        if (zipPathOrName.isBlank()) return null
        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_EXTRACTED_FOLDERS,
                null,
                "$COL_SOURCE_ZIP_PATH = ? OR $COL_SOURCE_ZIP_NAME = ?",
                arrayOf(zipPathOrName, zipPathOrName),
                null,
                null,
                "$COL_EXTRACTED_DATE_MS DESC",
                "1"
            )
            cursor.use { c ->
                if (c.moveToFirst()) {
                    val pathIdx = c.getColumnIndex(COL_FOLDER_PATH)
                    val nameIdx = c.getColumnIndex(COL_FOLDER_NAME)
                    val zipPathIdx = c.getColumnIndex(COL_SOURCE_ZIP_PATH)
                    val zipNameIdx = c.getColumnIndex(COL_SOURCE_ZIP_NAME)
                    val filesIdx = c.getColumnIndex(COL_TOTAL_FILES)
                    val subfoldersIdx = c.getColumnIndex(COL_TOTAL_SUBFOLDERS)
                    val sizeIdx = c.getColumnIndex(COL_TOTAL_SIZE_BYTES)
                    val dateIdx = c.getColumnIndex(COL_EXTRACTED_DATE_MS)

                    val path = c.getString(pathIdx) ?: return null
                    if (File(path).exists()) {
                        return ExtractedFolderRecord(
                            folderPath = path,
                            folderName = c.getString(nameIdx) ?: File(path).name,
                            sourceZipPath = if (zipPathIdx != -1) c.getString(zipPathIdx) ?: "" else "",
                            sourceZipName = if (zipNameIdx != -1) c.getString(zipNameIdx) ?: "" else "",
                            totalFiles = if (filesIdx != -1) c.getInt(filesIdx) else 0,
                            totalSubfolders = if (subfoldersIdx != -1) c.getInt(subfoldersIdx) else 0,
                            totalSizeBytes = if (sizeIdx != -1) c.getLong(sizeIdx) else 0L,
                            extractedDateMs = if (dateIdx != -1) c.getLong(dateIdx) else 0L
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Purges metadata records (priority, bookmark, last opened, vault status, etc.)
     * for a deleted file from SQLite.
     */
    fun deleteFileMetadata(uriOrPath: String, fileName: String = ""): Boolean {
        if (uriOrPath.isBlank() && fileName.isBlank()) return false
        return try {
            val db = writableDatabase
            val where = when {
                uriOrPath.isNotBlank() && fileName.isNotBlank() ->
                    "$COL_URI_OR_PATH = ? OR $COL_FILE_NAME = ?"
                uriOrPath.isNotBlank() ->
                    "$COL_URI_OR_PATH = ?"
                else ->
                    "$COL_FILE_NAME = ?"
            }
            val args = when {
                uriOrPath.isNotBlank() && fileName.isNotBlank() ->
                    arrayOf(uriOrPath, fileName)
                uriOrPath.isNotBlank() ->
                    arrayOf(uriOrPath)
                else ->
                    arrayOf(fileName)
            }
            db.delete(TABLE_METADATA, where, args) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    // ==========================================
    // Smart AI Deadline & Reminder Operations
    // ==========================================

    /**
     * Inserts or updates a detected smart deadline in SQLite.
     * Prevents duplicate reminders for the same document and date.
     */
    fun insertSmartReminder(item: SmartDeadlineItem): Long {
        return try {
            val db = writableDatabase
            // Check for existing reminder
            val checkCursor = db.query(
                TABLE_SMART_REMINDERS,
                arrayOf(COL_REMINDER_ID),
                "$COL_REMINDER_DOC_NAME = ? AND $COL_REMINDER_DETECTED_STR = ? AND $COL_REMINDER_PURPOSE = ?",
                arrayOf(item.documentName, item.detectedDateStr, item.purpose),
                null, null, null
            )
            val existingId = checkCursor.use {
                if (it.moveToFirst()) it.getLong(0) else null
            }

            val values = ContentValues().apply {
                put(COL_REMINDER_VAULT_DOC_ID, item.vaultDocId)
                put(COL_REMINDER_DOC_NAME, item.documentName)
                put(COL_REMINDER_FILE_PATH, item.filePath)
                put(COL_REMINDER_FILE_URI, item.fileUri)
                put(COL_REMINDER_DETECTED_MILLIS, item.detectedDateMillis)
                put(COL_REMINDER_DETECTED_STR, item.detectedDateStr)
                put(COL_REMINDER_PURPOSE, item.purpose)
                put(COL_REMINDER_CATEGORY, item.category.name)
                put(COL_REMINDER_TYPE, item.reminderType.name)
                put(COL_REMINDER_SNIPPET, item.snippet)
                put(COL_REMINDER_DESCRIPTION, item.description)
                put(COL_REMINDER_NOTIFICATION_SCHEDULE, item.notificationSchedule)
                put(COL_REMINDER_PAGE_SLIDE, item.pageOrSlide)
                put(COL_REMINDER_CONFIDENCE, item.confidence.name)
                put(COL_REMINDER_STATUS, item.status.name)
                put(COL_REMINDER_REMIND_AT, item.remindAtMillis)
                put(COL_REMINDER_IS_COMPLETED, if (item.isCompleted) 1 else 0)
                put(COL_REMINDER_IS_DELETED, if (item.isDeleted) 1 else 0)
                put(COL_REMINDER_SCHEDULED_IDS, item.scheduledNotificationIds)
                put(COL_REMINDER_DELIVERY_STATUS, item.deliveryStatus)
                put(COL_REMINDER_CREATED_AT, item.createdAt)
            }

            if (existingId != null && existingId > 0) {
                db.update(
                    TABLE_SMART_REMINDERS,
                    values,
                    "$COL_REMINDER_ID = ?",
                    arrayOf(existingId.toString())
                )
                existingId
            } else {
                db.insert(TABLE_SMART_REMINDERS, null, values)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            -1L
        }
    }

    fun insertSmartReminders(items: List<SmartDeadlineItem>): List<Long> {
        return items.map { insertSmartReminder(it) }
    }

    /**
     * Retrieves upcoming uncompleted reminders for the Home Screen and widgets.
     */
    fun getUpcomingSmartReminders(limit: Int = 50): List<SmartDeadlineItem> {
        val list = mutableListOf<SmartDeadlineItem>()
        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                "$COL_REMINDER_IS_DELETED = 0 AND $COL_REMINDER_IS_COMPLETED = 0 AND $COL_REMINDER_STATUS != ?",
                arrayOf(ReminderStatus.REJECTED.name),
                null,
                null,
                "$COL_REMINDER_DETECTED_MILLIS ASC",
                limit.toString()
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToSmartDeadlineItem(it))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    /**
     * Retrieves all reminders matching a dashboard filter (All Reminders or Completed).
     */
    fun getAllSmartReminders(filter: ReminderFilter = ReminderFilter.ALL): List<SmartDeadlineItem> {
        val list = mutableListOf<SmartDeadlineItem>()
        try {
            val db = readableDatabase
            val selection = when (filter) {
                ReminderFilter.ALL -> "$COL_REMINDER_IS_DELETED = 0 AND $COL_REMINDER_IS_COMPLETED = 0 AND $COL_REMINDER_STATUS != '${ReminderStatus.REJECTED.name}'"
                ReminderFilter.COMPLETED -> "$COL_REMINDER_IS_DELETED = 0 AND $COL_REMINDER_IS_COMPLETED = 1"
            }
            val orderBy = when (filter) {
                ReminderFilter.ALL -> "$COL_REMINDER_DETECTED_MILLIS ASC"
                ReminderFilter.COMPLETED -> "$COL_REMINDER_DETECTED_MILLIS DESC"
            }
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                selection,
                null,
                null,
                null,
                orderBy
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToSmartDeadlineItem(it))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun isReminderDeletedForDocument(fileName: String, vaultDocId: Int?, filePath: String = ""): Boolean {
        try {
            val db = readableDatabase
            val conditions = mutableListOf<String>()
            val args = mutableListOf<String>()

            if (vaultDocId != null && vaultDocId > 0) {
                conditions.add("$COL_REMINDER_VAULT_DOC_ID = ?")
                args.add(vaultDocId.toString())
            }
            if (fileName.isNotBlank()) {
                conditions.add("$COL_REMINDER_DOC_NAME = ?")
                args.add(fileName)
            }
            if (filePath.isNotBlank()) {
                conditions.add("$COL_REMINDER_FILE_PATH = ?")
                args.add(filePath)
            }
            if (conditions.isEmpty()) return false

            val where = "($COL_REMINDER_IS_DELETED = 1 OR $COL_REMINDER_STATUS = '${ReminderStatus.DELETED.name}') AND (${conditions.joinToString(" OR ")})"
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                arrayOf(COL_REMINDER_ID),
                where,
                args.toTypedArray(),
                null, null, null
            )
            return cursor.use { it.moveToFirst() }
        } catch (_: Exception) {
            return false
        }
    }

    fun getSmartReminderById(id: Long): SmartDeadlineItem? {
        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString()),
                null, null, null
            )
            cursor.use {
                if (it.moveToFirst()) {
                    return cursorToSmartDeadlineItem(it)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    fun getRemindersForDocument(vaultDocId: Int?, fileName: String): List<SmartDeadlineItem> {
        val list = mutableListOf<SmartDeadlineItem>()
        try {
            val db = readableDatabase
            val selection = if (vaultDocId != null && vaultDocId > 0) {
                "$COL_REMINDER_IS_DELETED = 0 AND ($COL_REMINDER_VAULT_DOC_ID = ? OR $COL_REMINDER_DOC_NAME = ?)"
            } else {
                "$COL_REMINDER_IS_DELETED = 0 AND $COL_REMINDER_DOC_NAME = ?"
            }
            val args = if (vaultDocId != null && vaultDocId > 0) {
                arrayOf(vaultDocId.toString(), fileName)
            } else {
                arrayOf(fileName)
            }
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                selection,
                args,
                null, null,
                "$COL_REMINDER_DETECTED_MILLIS ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToSmartDeadlineItem(it))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun updateReminderStatus(id: Long, status: ReminderStatus): Boolean {
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_REMINDER_STATUS, status.name)
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun getRemindersForFile(
        uriOrPath: String,
        fileName: String,
        vaultDocId: Int? = null
    ): List<SmartDeadlineItem> {
        val list = mutableListOf<SmartDeadlineItem>()
        try {
            val db = readableDatabase
            val conditions = mutableListOf<String>()
            val args = mutableListOf<String>()

            if (vaultDocId != null && vaultDocId > 0) {
                conditions.add("$COL_REMINDER_VAULT_DOC_ID = ?")
                args.add(vaultDocId.toString())
            }
            if (fileName.isNotBlank()) {
                conditions.add("$COL_REMINDER_DOC_NAME = ?")
                args.add(fileName)
            }
            if (uriOrPath.isNotBlank()) {
                conditions.add("$COL_REMINDER_FILE_PATH = ?")
                args.add(uriOrPath)
                conditions.add("$COL_REMINDER_FILE_URI = ?")
                args.add(uriOrPath)
            }

            if (conditions.isEmpty()) return emptyList()

            val whereClause = "$COL_REMINDER_IS_DELETED = 0 AND (${conditions.joinToString(" OR ")})"
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                whereClause,
                args.toTypedArray(),
                null, null,
                "$COL_REMINDER_DETECTED_MILLIS ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToSmartDeadlineItem(it))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun updateReminderDeadline(
        id: Long,
        newDateMillis: Long,
        newDateStr: String,
        newRemindAtMillis: Long,
        purpose: String? = null,
        category: DeadlineCategory? = null,
        description: String? = null,
        notificationSchedule: String? = null,
        reminderType: ReminderType? = null
    ): Boolean {
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_REMINDER_DETECTED_MILLIS, newDateMillis)
                put(COL_REMINDER_DETECTED_STR, newDateStr)
                put(COL_REMINDER_REMIND_AT, newRemindAtMillis)
                purpose?.let { put(COL_REMINDER_PURPOSE, it) }
                category?.let { put(COL_REMINDER_CATEGORY, it.name) }
                description?.let { put(COL_REMINDER_DESCRIPTION, it) }
                notificationSchedule?.let { put(COL_REMINDER_NOTIFICATION_SCHEDULE, it) }
                reminderType?.let { put(COL_REMINDER_TYPE, it.name) }
                put(COL_REMINDER_STATUS, ReminderStatus.ACCEPTED.name)
                // Clear previous delivery status so updated schedule can alert properly
                put(COL_REMINDER_DELIVERY_STATUS, "")
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun toggleReminderCompleted(id: Long): Boolean {
        return try {
            val db = writableDatabase
            val item = getSmartReminderById(id) ?: return false
            val newCompleted = !item.isCompleted
            val values = ContentValues().apply {
                put(COL_REMINDER_IS_COMPLETED, if (newCompleted) 1 else 0)
                if (newCompleted) {
                    put(COL_REMINDER_STATUS, ReminderStatus.COMPLETED.name)
                } else {
                    put(COL_REMINDER_STATUS, ReminderStatus.ACCEPTED.name)
                }
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Marks a reminder as deleted, cancels its notifications, and ensures AI will not recreate it.
     */
    fun markReminderDeleted(id: Long): Boolean {
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_REMINDER_IS_DELETED, 1)
                put(COL_REMINDER_STATUS, ReminderStatus.DELETED.name)
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun deleteSmartReminder(id: Long): Boolean {
        return markReminderDeleted(id)
    }

    fun updateReminderDeliveryStatus(id: Long, slot: String): Boolean {
        return try {
            val db = writableDatabase
            val item = getSmartReminderById(id) ?: return false
            val current = item.deliveryStatus
            val newDeliv = if (current.isBlank()) slot else "$current,$slot"
            val values = ContentValues().apply {
                put(COL_REMINDER_DELIVERY_STATUS, newDeliv)
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun updateScheduledNotificationIds(id: Long, scheduledIds: String): Boolean {
        return try {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COL_REMINDER_SCHEDULED_IDS, scheduledIds)
            }
            db.update(
                TABLE_SMART_REMINDERS,
                values,
                "$COL_REMINDER_ID = ?",
                arrayOf(id.toString())
            ) > 0
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Active uncompleted alarms requiring reschedule on device reboot.
     */
    fun getActiveAlarmsToReschedule(): List<SmartDeadlineItem> {
        val list = mutableListOf<SmartDeadlineItem>()
        try {
            val db = readableDatabase
            val cursor = db.query(
                TABLE_SMART_REMINDERS,
                null,
                "$COL_REMINDER_IS_DELETED = 0 AND $COL_REMINDER_IS_COMPLETED = 0 AND $COL_REMINDER_STATUS != ?",
                arrayOf(ReminderStatus.REJECTED.name),
                null, null,
                "$COL_REMINDER_DETECTED_MILLIS ASC"
            )
            cursor.use {
                while (it.moveToNext()) {
                    list.add(cursorToSmartDeadlineItem(it))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun cursorToSmartDeadlineItem(cursor: android.database.Cursor): SmartDeadlineItem {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REMINDER_ID))
        val vaultDocIdIdx = cursor.getColumnIndexOrThrow(COL_REMINDER_VAULT_DOC_ID)
        val vaultDocId = if (cursor.isNull(vaultDocIdIdx)) null else cursor.getInt(vaultDocIdIdx)
        val docName = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_DOC_NAME))
        val filePath = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_FILE_PATH)) ?: ""
        val fileUri = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_FILE_URI)) ?: ""
        val detectedMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REMINDER_DETECTED_MILLIS))
        val detectedStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_DETECTED_STR))
        val purpose = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_PURPOSE))
        val categoryStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_CATEGORY))
        val snippet = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_SNIPPET)) ?: ""
        val descIdx = cursor.getColumnIndex(COL_REMINDER_DESCRIPTION)
        val description = if (descIdx != -1 && !cursor.isNull(descIdx)) cursor.getString(descIdx) else ""
        val schedIdx = cursor.getColumnIndex(COL_REMINDER_NOTIFICATION_SCHEDULE)
        val sched = if (schedIdx != -1 && !cursor.isNull(schedIdx)) cursor.getString(schedIdx) else "AI_9_16"
        val pageSlide = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_PAGE_SLIDE)) ?: "Page 1"
        val confidenceStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_CONFIDENCE))
        val statusStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_REMINDER_STATUS))
        val remindAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REMINDER_REMIND_AT))
        val isCompleted = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REMINDER_IS_COMPLETED)) == 1
        val createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REMINDER_CREATED_AT))

        val typeIdx = cursor.getColumnIndex(COL_REMINDER_TYPE)
        val reminderType = if (typeIdx != -1 && !cursor.isNull(typeIdx)) {
            ReminderType.fromString(cursor.getString(typeIdx))
        } else {
            ReminderType.AI
        }

        val isDelIdx = cursor.getColumnIndex(COL_REMINDER_IS_DELETED)
        val isDeleted = if (isDelIdx != -1 && !cursor.isNull(isDelIdx)) {
            cursor.getInt(isDelIdx) == 1
        } else {
            false
        }

        val schedIdsIdx = cursor.getColumnIndex(COL_REMINDER_SCHEDULED_IDS)
        val scheduledIds = if (schedIdsIdx != -1 && !cursor.isNull(schedIdsIdx)) {
            cursor.getString(schedIdsIdx)
        } else {
            ""
        }

        val delivIdx = cursor.getColumnIndex(COL_REMINDER_DELIVERY_STATUS)
        val deliveryStatus = if (delivIdx != -1 && !cursor.isNull(delivIdx)) {
            cursor.getString(delivIdx)
        } else {
            ""
        }

        return SmartDeadlineItem(
            id = id,
            vaultDocId = vaultDocId,
            documentName = docName,
            filePath = filePath,
            fileUri = fileUri,
            detectedDateMillis = detectedMillis,
            detectedDateStr = detectedStr,
            purpose = purpose,
            category = DeadlineCategory.fromString(categoryStr),
            reminderType = reminderType,
            snippet = snippet,
            description = description,
            pageOrSlide = pageSlide,
            confidence = ConfidenceLevel.fromString(confidenceStr),
            status = ReminderStatus.fromString(statusStr),
            remindAtMillis = remindAt,
            notificationSchedule = sched,
            isCompleted = isCompleted,
            isDeleted = isDeleted,
            scheduledNotificationIds = scheduledIds,
            deliveryStatus = deliveryStatus,
            createdAt = createdAt
        )
    }
}
