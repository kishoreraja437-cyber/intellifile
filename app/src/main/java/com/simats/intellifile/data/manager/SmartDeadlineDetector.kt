package com.simats.intellifile.data.manager

import android.content.Context
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.DeadlineCategory
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import java.util.zip.ZipInputStream

/**
 * Intelligent Document Understanding Engine for automatic deadline detection in IntelliSpace documents.
 * Extracts textual content page-by-page or slide-by-slide and applies contextual NLP heuristics
 * to discover deadlines, due dates, submission limits, and important dates.
 *
 * Handles:
 * - Multi-date documents (distinguishing Assigned/Creation dates from Due/Submission deadlines)
 * - Contextual unlabeled dates (e.g. Assignment.pdf with 01-12-2026 recognized as assignment deadline)
 * - One-day-before AI schedule at 10:00 AM & 04:00 PM
 */
object SmartDeadlineDetector {

    private data class PageContent(
        val pageOrSlide: String,
        val text: String
    )

    private val MONTH_NAMES = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december"
    )

    private val MONTH_ABBR = listOf(
        "jan", "feb", "mar", "apr", "may", "jun",
        "jul", "aug", "sep", "oct", "nov", "dec"
    )

    // Regex 1: DD Month YYYY (e.g., "15 November 2026", "05-Dec-2026", "25/Jan/2026")
    private val PATTERN_DD_MONTH_YYYY = Pattern.compile(
        """\b(\d{1,2})(?:st|nd|rd|th)?[\s\-_/.](Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember))[\s\-_/.](\d{2,4})\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Regex 2: Month DD, YYYY (e.g., "November 15, 2026", "Dec 25 2026")
    private val PATTERN_MONTH_DD_YYYY = Pattern.compile(
        """\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember))\s+(\d{1,2})(?:st|nd|rd|th)?(?:,)?\s+(\d{2,4})\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Regex 3: DD/MM/YYYY or DD-MM-YYYY (e.g., "15/12/2026", "30-11-2026", "01-12-2026")
    private val PATTERN_NUMERIC_SLASH = Pattern.compile(
        """\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})\b"""
    )

    // Regex 4: YYYY-MM-DD (ISO format)
    private val PATTERN_ISO_DATE = Pattern.compile(
        """\b(\d{4})[/\-](\d{1,2})[/\-](\d{1,2})\b"""
    )

    // Assigned / Release / Creation terms - NOT deadlines
    private val ASSIGNED_OR_CREATION_TERMS = listOf(
        "created on", "date of issue", "issued on", "published on",
        "released on", "release date", "printed on", "version date",
        "upload date", "uploaded on", "assigned on", "date assigned",
        "date of assignment", "given on", "commencement", "start date",
        "effective from", "received on", "announced on", "copyright",
        "all rights reserved"
    )

    // Explicit submission / due deadline indicators
    private val EXPLICIT_DEADLINE_TERMS = listOf(
        "deadline", "due date", "due on", "due by", "last date", "final date",
        "submission date", "submission deadline", "submit by", "submit before",
        "submit on or before", "hand in by", "turn in by", "cutoff date",
        "closing date", "last date for submission", "last date to submit"
    )

    /**
     * Analyzes an IntelliSpace document and detects important deadlines.
     * Evaluates multi-date documents to select actual submission/due deadlines over assigned dates.
     */
    fun analyzeDocument(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String,
        vaultDocId: Int? = null
    ): List<SmartDeadlineItem> {
        val pages = extractDocumentPages(context, uriString, filePath, fileName)
        if (pages.isEmpty()) return emptyList()

        val results = mutableListOf<SmartDeadlineItem>()
        val seenDates = mutableSetOf<String>()

        for (page in pages) {
            val itemsOnPage = parseDeadlinesFromText(
                context = context,
                text = page.text,
                pageOrSlide = page.pageOrSlide,
                documentName = fileName,
                filePath = filePath,
                fileUri = uriString,
                vaultDocId = vaultDocId
            )

            for (item in itemsOnPage) {
                val key = "${item.detectedDateStr}_${item.category.name}"
                if (key !in seenDates) {
                    seenDates.add(key)
                    results.add(item)
                }
            }
        }

        // If multiple items found, prefer HIGH confidence and sort by deadline date ascending
        return results.sortedWith(
            compareByDescending<SmartDeadlineItem> { it.confidence == ConfidenceLevel.HIGH }
                .thenBy { it.detectedDateMillis }
        )
    }

    /**
     * Extracts text page by page (or slide by slide).
     */
    private fun extractDocumentPages(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String
    ): List<PageContent> {
        val ext = fileName.substringAfterLast('.', "").lowercase().trim()

        return when {
            ext == "pdf" -> extractFromPdf(context, uriString, filePath)
            ext in listOf("pptx", "ppt", "pps", "ppsx") -> extractFromPpt(context, uriString, filePath)
            ext in listOf("docx", "doc") -> extractFromDocx(context, uriString, filePath)
            ext in listOf("txt", "md", "csv", "log", "json", "xml") -> extractFromPlainText(context, uriString, filePath)
            else -> extractFromPlainText(context, uriString, filePath)
        }
    }

    /**
     * Extracts pages using PDFBox.
     */
    private fun extractFromPdf(
        context: Context,
        uriString: String,
        filePath: String
    ): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        try {
            if (!PDFBoxResourceLoader.isReady()) {
                PDFBoxResourceLoader.init(context)
            }
            val inputStream = LocalFileManager.openInputStream(context, uriString, filePath) ?: return emptyList()
            val pdDoc = PDDocument.load(inputStream)

            try {
                if (pdDoc.isEncrypted) {
                    return emptyList()
                }
                val stripper = PDFTextStripper()
                val totalPages = pdDoc.numberOfPages
                for (pageNum in 1..totalPages) {
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    val pageText = stripper.getText(pdDoc)
                    if (!pageText.isNullOrBlank()) {
                        pages.add(PageContent("Page $pageNum", pageText))
                    }
                }
            } finally {
                try { pdDoc.close() } catch (_: Exception) {}
                try { inputStream.close() } catch (_: Exception) {}
            }
        } catch (_: Exception) {
            try {
                val rawBytes = readFileBytes(context, uriString, filePath)
                if (rawBytes != null && rawBytes.isNotEmpty()) {
                    val rawStr = String(rawBytes, Charsets.ISO_8859_1)
                    pages.add(PageContent("Page 1", rawStr))
                }
            } catch (_: Exception) {}
        }
        return pages
    }

    /**
     * Extracts slides from PPTX/PPT.
     */
    private fun extractFromPpt(
        context: Context,
        uriString: String,
        filePath: String
    ): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        try {
            val bytes = readFileBytes(context, uriString, filePath) ?: return emptyList()
            val zis = ZipInputStream(ByteArrayInputStream(bytes))
            var entry = zis.nextEntry
            var slideIndex = 1

            while (entry != null) {
                val name = entry.name.replace('\\', '/').lowercase()
                if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                    val slideXml = zis.readBytes().toString(Charsets.UTF_8)
                    val textBuilder = StringBuilder()

                    val factory = XmlPullParserFactory.newInstance()
                    factory.isNamespaceAware = true
                    val parser = factory.newPullParser()
                    parser.setInput(ByteArrayInputStream(slideXml.toByteArray(Charsets.UTF_8)), "UTF-8")

                    var eventType = parser.eventType
                    var inText = false
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                if (parser.name.equals("t", ignoreCase = true)) inText = true
                            }
                            XmlPullParser.TEXT -> {
                                if (inText) textBuilder.append(parser.text).append(" ")
                            }
                            XmlPullParser.END_TAG -> {
                                if (parser.name.equals("t", ignoreCase = true)) inText = false
                            }
                        }
                        eventType = parser.next()
                    }

                    val text = textBuilder.toString().trim()
                    if (text.isNotBlank()) {
                        pages.add(PageContent("Slide $slideIndex", text))
                    }
                    slideIndex++
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        } catch (_: Exception) {}
        return pages
    }

    /**
     * Extracts paragraphs from DOCX.
     */
    private fun extractFromDocx(
        context: Context,
        uriString: String,
        filePath: String
    ): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        try {
            val bytes = readFileBytes(context, uriString, filePath) ?: return emptyList()
            val zis = ZipInputStream(ByteArrayInputStream(bytes))
            var entry = zis.nextEntry
            var fullDocXml = ""

            while (entry != null) {
                if (entry.name.equals("word/document.xml", ignoreCase = true)) {
                    fullDocXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }

            if (fullDocXml.isNotBlank()) {
                val textBuilder = StringBuilder()
                val factory = XmlPullParserFactory.newInstance()
                factory.isNamespaceAware = true
                val parser = factory.newPullParser()
                parser.setInput(ByteArrayInputStream(fullDocXml.toByteArray(Charsets.UTF_8)), "UTF-8")

                var eventType = parser.eventType
                var inText = false
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name.equals("t", ignoreCase = true)) inText = true
                        }
                        XmlPullParser.TEXT -> {
                            if (inText) textBuilder.append(parser.text).append(" ")
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name.equals("t", ignoreCase = true)) {
                                inText = false
                            } else if (parser.name.equals("p", ignoreCase = true)) {
                                textBuilder.append("\n")
                            }
                        }
                    }
                    eventType = parser.next()
                }
                pages.add(PageContent("Page 1", textBuilder.toString().trim()))
            }
        } catch (_: Exception) {}
        return pages
    }

    /**
     * Extracts plain text from TXT, CSV, MD, JSON, etc.
     */
    private fun extractFromPlainText(
        context: Context,
        uriString: String,
        filePath: String
    ): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        try {
            val inputStream = LocalFileManager.openInputStream(context, uriString, filePath) ?: return emptyList()
            val reader = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
            val text = reader.readText()
            reader.close()
            if (text.isNotBlank()) {
                pages.add(PageContent("Document", text))
            }
        } catch (_: Exception) {}
        return pages
    }

    /**
     * Candidate match with contextual relevance score and metadata.
     */
    private data class ScoredDateCandidate(
        val match: DateMatch,
        val category: DeadlineCategory,
        val purpose: String,
        val confidence: ConfidenceLevel,
        val snippet: String,
        val score: Int,
        val isAssignedDate: Boolean
    )

    /**
     * Parses dates from raw text and classifies deadlines with confidence and multi-date distinction.
     */
    fun parseDeadlinesFromText(
        context: Context,
        text: String,
        pageOrSlide: String,
        documentName: String,
        filePath: String,
        fileUri: String,
        vaultDocId: Int? = null
    ): List<SmartDeadlineItem> {
        if (text.isBlank()) return emptyList()

        val fileNameLower = documentName.lowercase()
        val textHeader = text.take(600).lowercase()

        // Document-level contextual clues
        val isAssignmentDoc = fileNameLower.contains("assignment") ||
                fileNameLower.contains("hw") ||
                fileNameLower.contains("homework") ||
                fileNameLower.contains("coursework") ||
                fileNameLower.contains("lab report") ||
                fileNameLower.contains("problem set") ||
                textHeader.contains("assignment") ||
                textHeader.contains("coursework")

        val isProjectDoc = fileNameLower.contains("project") ||
                fileNameLower.contains("capstone") ||
                fileNameLower.contains("milestone") ||
                textHeader.contains("project")

        val isExamDoc = fileNameLower.contains("exam") ||
                fileNameLower.contains("quiz") ||
                fileNameLower.contains("test") ||
                fileNameLower.contains("midterm") ||
                fileNameLower.contains("viva") ||
                textHeader.contains("exam") ||
                textHeader.contains("examination")

        val matches = mutableListOf<DateMatch>()

        // 1. Scan Pattern 1: DD Month YYYY
        val m1 = PATTERN_DD_MONTH_YYYY.matcher(text)
        while (m1.find()) {
            val day = m1.group(1)?.toIntOrNull() ?: continue
            val monthStr = m1.group(2) ?: continue
            val year = normalizeYear(m1.group(3)?.toIntOrNull() ?: continue)
            val month = parseMonth(monthStr) ?: continue
            val millis = createDateMillis(year, month, day) ?: continue
            matches.add(DateMatch(m1.start(), m1.end(), millis, m1.group()))
        }

        // 2. Scan Pattern 2: Month DD, YYYY
        val m2 = PATTERN_MONTH_DD_YYYY.matcher(text)
        while (m2.find()) {
            val monthStr = m2.group(1) ?: continue
            val day = m2.group(2)?.toIntOrNull() ?: continue
            val year = normalizeYear(m2.group(3)?.toIntOrNull() ?: continue)
            val month = parseMonth(monthStr) ?: continue
            val millis = createDateMillis(year, month, day) ?: continue
            matches.add(DateMatch(m2.start(), m2.end(), millis, m2.group()))
        }

        // 3. Scan Pattern 3: DD/MM/YYYY or MM/DD/YYYY
        val m3 = PATTERN_NUMERIC_SLASH.matcher(text)
        while (m3.find()) {
            val p1 = m3.group(1)?.toIntOrNull() ?: continue
            val p2 = m3.group(2)?.toIntOrNull() ?: continue
            val year = normalizeYear(m3.group(3)?.toIntOrNull() ?: continue)

            val (day, month) = if (p1 > 12) {
                Pair(p1, p2)
            } else if (p2 > 12) {
                Pair(p2, p1)
            } else {
                Pair(p1, p2) // standard DD/MM
            }

            val millis = createDateMillis(year, month, day) ?: continue
            matches.add(DateMatch(m3.start(), m3.end(), millis, m3.group()))
        }

        // 4. Scan Pattern 4: YYYY-MM-DD
        val m4 = PATTERN_ISO_DATE.matcher(text)
        while (m4.find()) {
            val year = normalizeYear(m4.group(1)?.toIntOrNull() ?: continue)
            val month = m4.group(2)?.toIntOrNull() ?: continue
            val day = m4.group(3)?.toIntOrNull() ?: continue
            val millis = createDateMillis(year, month, day) ?: continue
            matches.add(DateMatch(m4.start(), m4.end(), millis, m4.group()))
        }

        if (matches.isEmpty()) return emptyList()

        val candidates = mutableListOf<ScoredDateCandidate>()
        val nowMillis = System.currentTimeMillis()

        for (match in matches) {
            val startIdx = (match.startIndex - 120).coerceAtLeast(0)
            val endIdx = (match.endIndex + 60).coerceAtMost(text.length)
            val contextSnippet = text.substring(startIdx, endIdx).replace(Regex("""\s+"""), " ").trim()
            val lowerContext = contextSnippet.lowercase()

            // Check if this date represents an Assigned Date or Issue Date
            val isAssigned = ASSIGNED_OR_CREATION_TERMS.any { lowerContext.contains(it) }

            // Check for explicit deadline indicators
            val hasExplicitDeadline = EXPLICIT_DEADLINE_TERMS.any { lowerContext.contains(it) }

            // Check for exam indicators
            val hasExamContext = lowerContext.contains("exam") ||
                    lowerContext.contains("midterm") ||
                    lowerContext.contains("quiz") ||
                    lowerContext.contains("viva") ||
                    lowerContext.contains("assessment")

            // Calculate context score
            var score = 0
            if (isAssigned) {
                score -= 1000 // strongly penalize assigned/creation dates
            }
            if (hasExplicitDeadline) {
                score += 300
            }
            if (hasExamContext) {
                score += 250
            }
            if (isAssignmentDoc) {
                score += 150 // Unlabeled date inside an assignment document is strongly considered
            }
            if (isProjectDoc) {
                score += 120
            }
            if (isExamDoc) {
                score += 120
            }

            // Determine classification
            val (category, purpose, confidence) = classifyCandidate(
                lowerContext = lowerContext,
                documentName = documentName,
                isAssignmentDoc = isAssignmentDoc,
                isProjectDoc = isProjectDoc,
                isExamDoc = isExamDoc,
                hasExplicitDeadline = hasExplicitDeadline,
                hasExamContext = hasExamContext,
                isAssigned = isAssigned,
                isPast = match.millis < (nowMillis - 24L * 60 * 60 * 1000)
            )

            val displaySnippet = formatDisplaySnippet(contextSnippet, match.rawMatchedText)

            candidates.add(
                ScoredDateCandidate(
                    match = match,
                    category = category,
                    purpose = purpose,
                    confidence = confidence,
                    snippet = displaySnippet,
                    score = score,
                    isAssignedDate = isAssigned
                )
            )
        }

        // Multi-Date Filtering: Exclude confirmed assigned/release dates when future deadlines exist
        val futureDeadlines = candidates.filter { !it.isAssignedDate && it.score > 0 }
        val finalCandidates = if (futureDeadlines.isNotEmpty()) {
            futureDeadlines
        } else {
            candidates.filter { !it.isAssignedDate }
        }

        if (finalCandidates.isEmpty()) return emptyList()

        // Sort: highest score first, then earliest date
        val sortedCandidates = finalCandidates.sortedWith(
            compareByDescending<ScoredDateCandidate> { it.score }
                .thenBy { it.match.millis }
        )

        val items = mutableListOf<SmartDeadlineItem>()
        val seenDates = mutableSetOf<Long>()

        for (cand in sortedCandidates) {
            if (cand.match.millis in seenDates) continue
            seenDates.add(cand.match.millis)

            // AI standard schedule: 1 day before at 10:00 AM
            val remindCal = Calendar.getInstance().apply {
                timeInMillis = cand.match.millis
                add(Calendar.DAY_OF_YEAR, -1)
                set(Calendar.HOUR_OF_DAY, 10)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }
            val remindMillis = if (remindCal.timeInMillis > nowMillis) {
                remindCal.timeInMillis
            } else {
                cand.match.millis
            }

            val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val dateStr = sdf.format(Date(cand.match.millis))

            val status = if (cand.confidence == ConfidenceLevel.HIGH) {
                ReminderStatus.ACCEPTED
            } else {
                ReminderStatus.PENDING_REVIEW
            }

            items.add(
                SmartDeadlineItem(
                    vaultDocId = vaultDocId,
                    documentName = documentName,
                    filePath = filePath,
                    fileUri = fileUri,
                    detectedDateMillis = cand.match.millis,
                    detectedDateStr = dateStr,
                    purpose = cand.purpose,
                    category = cand.category,
                    snippet = cand.snippet,
                    pageOrSlide = pageOrSlide,
                    confidence = cand.confidence,
                    status = status,
                    remindAtMillis = remindMillis,
                    notificationSchedule = "AI_10_16",
                    isCompleted = false
                )
            )

            // Typically 1-2 primary deadlines per document
            if (items.size >= 2) break
        }

        return items
    }

    /**
     * Contextual classifier handling both explicit deadlines and unlabeled dates in assignments/projects.
     */
    private fun classifyCandidate(
        lowerContext: String,
        documentName: String,
        isAssignmentDoc: Boolean,
        isProjectDoc: Boolean,
        isExamDoc: Boolean,
        hasExplicitDeadline: Boolean,
        hasExamContext: Boolean,
        isAssigned: Boolean,
        isPast: Boolean
    ): Triple<DeadlineCategory, String, ConfidenceLevel> {
        val docBaseName = documentName.substringBeforeLast('.')

        // 1. Exam
        if (hasExamContext || isExamDoc) {
            val purpose = if (lowerContext.contains("midterm")) "Midterm Exam"
            else if (lowerContext.contains("quiz")) "Quiz Date"
            else if (lowerContext.contains("viva")) "Viva Examination"
            else "Exam Date"
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.EXAM, purpose, conf)
        }

        // 2. Assignment & Coursework
        if (isAssignmentDoc || lowerContext.contains("assignment") || lowerContext.contains("homework") || lowerContext.contains("coursework")) {
            val purpose = if (docBaseName.contains("assign", ignoreCase = true)) {
                "$docBaseName Deadline"
            } else {
                "Assignment Submission Deadline"
            }
            val conf = if (hasExplicitDeadline || isAssignmentDoc) {
                if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            } else {
                ConfidenceLevel.MEDIUM
            }
            return Triple(DeadlineCategory.ASSIGNMENT, purpose, conf)
        }

        // 3. Project
        if (isProjectDoc || lowerContext.contains("project") || lowerContext.contains("milestone") || lowerContext.contains("deliverable")) {
            val purpose = if (lowerContext.contains("milestone")) "Project Milestone Deadline" else "$docBaseName Deadline"
            val conf = if (hasExplicitDeadline && !isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.PROJECT, purpose, conf)
        }

        // 4. Submission
        if (lowerContext.contains("submission") || lowerContext.contains("submit") || lowerContext.contains("hand in") || lowerContext.contains("turn in")) {
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.SUBMISSION, "Document Submission Deadline", conf)
        }

        // 5. Payment / Fees
        if (lowerContext.contains("payment") || lowerContext.contains("fee") || lowerContext.contains("invoice") || lowerContext.contains("tuition")) {
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.PAYMENT, "Payment Due Date", conf)
        }

        // 6. Registration
        if (lowerContext.contains("registration") || lowerContext.contains("register") || lowerContext.contains("enrollment")) {
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.REGISTRATION, "Registration Deadline", conf)
        }

        // 7. General explicit deadline
        if (hasExplicitDeadline) {
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.OTHER, "Important Deadline", conf)
        }

        // 8. General date
        val conf = if (isAssigned || isPast) ConfidenceLevel.LOW else ConfidenceLevel.MEDIUM
        return Triple(DeadlineCategory.OTHER, "Important Date", conf)
    }

    private fun formatDisplaySnippet(fullSnippet: String, matchedDate: String): String {
        var clean = fullSnippet.trim()
        if (clean.length > 150) {
            val idx = clean.indexOf(matchedDate)
            if (idx != -1) {
                val start = (idx - 50).coerceAtLeast(0)
                val end = (idx + matchedDate.length + 50).coerceAtMost(clean.length)
                clean = (if (start > 0) "..." else "") + clean.substring(start, end) + (if (end < clean.length) "..." else "")
            } else {
                clean = clean.take(150) + "..."
            }
        }
        return clean
    }

    private fun parseMonth(monthStr: String): Int? {
        val s = monthStr.lowercase().trim()
        for (i in MONTH_NAMES.indices) {
            if (s.startsWith(MONTH_ABBR[i])) {
                return i + 1
            }
        }
        return null
    }

    private fun normalizeYear(rawYear: Int): Int {
        return when {
            rawYear in 0..49 -> 2000 + rawYear
            rawYear in 50..99 -> 1900 + rawYear
            else -> rawYear
        }
    }

    private fun createDateMillis(year: Int, month: Int, day: Int): Long? {
        if (year < 2024 || year > 2035) return null
        if (month < 1 || month > 12) return null
        if (day < 1 || day > 31) return null

        return try {
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }
            cal.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    private fun readFileBytes(context: Context, uriString: String, filePath: String): ByteArray? {
        return try {
            LocalFileManager.openInputStream(context, uriString, filePath)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private data class DateMatch(
        val startIndex: Int,
        val endIndex: Int,
        val millis: Long,
        val rawMatchedText: String
    )
}
