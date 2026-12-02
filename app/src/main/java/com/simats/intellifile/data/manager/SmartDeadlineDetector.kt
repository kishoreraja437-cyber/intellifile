package com.simats.intellifile.data.manager

import android.content.Context
import android.text.Html
import com.simats.intellifile.data.model.ConfidenceLevel
import com.simats.intellifile.data.model.DeadlineCategory
import com.simats.intellifile.data.model.ReminderStatus
import com.simats.intellifile.data.model.SmartDeadlineItem
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import java.util.zip.ZipInputStream

/**
 * Intelligent Document Understanding Engine for automatic deadline detection.
 * Extracts textual content page-by-page or slide-by-slide across PDF, Word, PowerPoint,
 * Excel, CSV, HTML, RTF, Markdown, and Text files, and applies contextual NLP heuristics
 * to detect deadlines, dates, times, categories, and titles.
 */
object SmartDeadlineDetector {

    private data class PageContent(
        val pageOrSlide: String,
        val text: String
    )

    private data class TimeMatch(
        val hourOfDay: Int,
        val minute: Int
    )

    private val MONTH_NAMES = listOf(
        "january", "february", "march", "april", "may", "june",
        "july", "august", "september", "october", "november", "december"
    )

    private val MONTH_ABBR = listOf(
        "jan", "feb", "mar", "apr", "may", "jun",
        "jul", "aug", "sep", "oct", "nov", "dec"
    )

    // Regex 1: DD Month YYYY (e.g., "15 November 2026", "05-Dec-2026", "2nd of December, 2026", "15 Sept 2026")
    private val PATTERN_DD_MONTH_YYYY = Pattern.compile(
        """\b(\d{1,2})(?:st|nd|rd|th)?(?:\s+of)?[\s\-_/.]+(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\.?(?:,)?[\s\-_/.]+(\d{2,4})\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Regex 2: Month DD, YYYY (e.g., "November 15, 2026", "Dec 25 2026", "Dec. 2nd, 2026")
    private val PATTERN_MONTH_DD_YYYY = Pattern.compile(
        """\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:,)?\s+(\d{2,4})\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Regex 3: DD/MM/YYYY or DD-MM-YYYY or DD.MM.YYYY
    private val PATTERN_NUMERIC_SLASH = Pattern.compile(
        """\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})\b"""
    )

    // Regex 4: YYYY-MM-DD (ISO format)
    private val PATTERN_ISO_DATE = Pattern.compile(
        """\b(\d{4})[/\-.](\d{1,2})[/\-.](\d{1,2})\b"""
    )

    // Time Regex 1: 12-hour format with AM/PM (e.g. "5:00 PM", "11:59 p.m.", "10 AM")
    private val PATTERN_TIME_12H = Pattern.compile(
        """\b(1[0-2]|0?[1-9])(?::([0-5]\d))?\s*(a\.?m\.?|p\.?m\.?)\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Time Regex 2: 24-hour format with time cue or hrs/hours (e.g. "at 17:00", "Time: 14:30", "23:59 hrs")
    private val PATTERN_TIME_24H_CUED = Pattern.compile(
        """(?:(?:at|by|before|till|until|from|timing|time\s*:|@|,)\s*([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?(?:\s*(?:hrs?|hours?))?|\b([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?\s*(?:hrs?|hours?))\b""",
        Pattern.CASE_INSENSITIVE
    )

    // Time Regex 3: Plain HH:MM on the same line as a date
    private val PATTERN_TIME_24H_PLAIN = Pattern.compile(
        """\b([01]?\d|2[0-3]):([0-5]\d)(?::[0-5]\d)?\b"""
    )

    // Assigned / Release / Creation / Header dates - NOT deadlines
    private val ASSIGNED_OR_CREATION_TERMS = listOf(
        "created on", "date of issue", "issued on", "published on",
        "released on", "release date", "printed on", "version date",
        "upload date", "uploaded on", "assigned on", "date assigned",
        "date of assignment", "given on", "commencement", "start date",
        "effective from", "received on", "announced on", "copyright",
        "all rights reserved", "invoice date", "bill date", "notice date",
        "document date", "date of birth", "dob", "generated on",
        "modified on", "last updated"
    )

    // Explicit submission / due deadline indicators
    private val EXPLICIT_DEADLINE_TERMS = listOf(
        "deadline", "due date", "due on", "due by", "last date", "final date",
        "submission date", "submission deadline", "submit by", "submit before",
        "submit on or before", "hand in by", "turn in by", "cutoff date",
        "closing date", "last date for submission", "last date to submit",
        "expires on", "expiry date", "expiration date", "valid till", "valid until",
        "valid upto", "valid up to", "pay by", "payment due", "register by",
        "last date to apply", "application deadline", "scheduled on", "scheduled for",
        "held on", "exam date", "meeting date", "event date", "interview date",
        "ends on", "closing on"
    )

    /**
     * Analyzes a document and detects important deadlines, dates, times, categories, and titles.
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

        // Prefer HIGH confidence and upcoming dates
        val todayStart = getTodayStartMillis()
        return results.sortedWith(
            compareByDescending<SmartDeadlineItem> { it.detectedDateMillis >= todayStart }
                .thenByDescending { it.confidence == ConfidenceLevel.HIGH }
                .thenBy { it.detectedDateMillis }
        )
    }

    /**
     * Extracts text page-by-page or slide-by-slide across all supported document formats.
     */
    private fun extractDocumentPages(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String
    ): List<PageContent> {
        val bytes = loadDocumentBytes(context, uriString, filePath, fileName)
            ?: return emptyList()

        if (bytes.isEmpty()) return emptyList()

        val ext = fileName.substringAfterLast('.', "").lowercase().trim()
        val pathExt = filePath.substringAfterLast('.', "").lowercase().trim()

        // If resolveVaultDocumentAccess saved a .txt fallback of content_text, read as plain text
        if (pathExt == "txt" && !looksLikePdf(bytes) && !looksLikeZip(bytes) && !looksLikeOle(bytes)) {
            val text = bytes.toString(Charsets.UTF_8).trim()
            if (text.isNotBlank()) return listOf(PageContent("Page 1", text))
        }

        // 1. PDF check via magic bytes or extension
        if (looksLikePdf(bytes)) {
            val pdfPages = extractFromPdfBytes(context, bytes)
            if (pdfPages.isNotEmpty()) return pdfPages
            return emptyList()
        }

        // 2. Non-PDF: write to temp file if needed and parse with DocumentContentParser
        var tempFile: File? = null
        try {
            val localExisting = filePath.takeIf {
                it.isNotBlank() &&
                    !it.startsWith("http://") &&
                    !it.startsWith("https://") &&
                    !it.startsWith("uploads/") &&
                    File(it).let { f -> f.exists() && f.canRead() }
            }

            val parsePath = if (localExisting != null) {
                localExisting
            } else {
                val safeName = "scan_${System.currentTimeMillis()}_${fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                tempFile = File(context.cacheDir, safeName)
                tempFile.writeBytes(bytes)
                tempFile.absolutePath
            }

            val parsed = DocumentContentParser.parse(
                context = context,
                uriString = "",
                path = parsePath,
                format = ext,
                fileName = fileName
            )

            val parsedPages = convertParsedContentToPages(parsed)
            if (parsedPages.isNotEmpty()) {
                return parsedPages
            }
        } catch (_: Exception) {
        } finally {
            try { tempFile?.delete() } catch (_: Exception) {}
        }

        // 3. OpenDocument (.odt, .ods, .odp) fallback via content.xml
        if (looksLikeZip(bytes) && ext in listOf("odt", "ods", "odp")) {
            val odPages = extractFromOpenDocument(bytes)
            if (odPages.isNotEmpty()) return odPages
        }

        // 4. Plain text fallback (only if content is readable text, not binary archive/OLE)
        if (!looksLikeZip(bytes) && !looksLikeOle(bytes)) {
            val text = bytes.toString(Charsets.UTF_8).trim()
            if (text.isNotBlank()) {
                return listOf(PageContent("Document", text))
            }
        }

        return emptyList()
    }

    private fun convertParsedContentToPages(parsed: ParsedDocumentContent): List<PageContent> {
        return when (parsed) {
            is ParsedDocumentContent.RichDocument -> {
                val pages = parsed.pages.mapNotNull { page ->
                    val sb = StringBuilder()
                    if (page.elements.isNotEmpty()) {
                        for (el in page.elements) {
                            if (el.text.isNotBlank()) {
                                sb.appendLine(el.text.trim())
                            }
                            el.table?.let { tbl ->
                                for (row in tbl.rows) {
                                    val line = row.filter { it.isNotBlank() }.joinToString(" | ")
                                    if (line.isNotBlank()) sb.appendLine(line)
                                }
                            }
                        }
                    } else {
                        for (p in page.paragraphs) {
                            if (p.isNotBlank()) sb.appendLine(p.trim())
                        }
                        for (tbl in page.tables) {
                            for (row in tbl.rows) {
                                val line = row.filter { it.isNotBlank() }.joinToString(" | ")
                                if (line.isNotBlank()) sb.appendLine(line)
                            }
                        }
                    }
                    val txt = sb.toString().trim()
                    if (txt.isNotBlank()) PageContent("Page ${page.pageNumber}", txt) else null
                }
                if (pages.isNotEmpty()) pages
                else if (parsed.fullText.isNotBlank()) listOf(PageContent("Page 1", parsed.fullText.trim()))
                else emptyList()
            }

            is ParsedDocumentContent.Presentation -> {
                parsed.slides.mapNotNull { slide ->
                    val sb = StringBuilder()
                    if (slide.title.isNotBlank()) sb.appendLine(slide.title.trim())
                    if (slide.subtitle.isNotBlank()) sb.appendLine(slide.subtitle.trim())
                    for (pt in slide.points) {
                        if (pt.isNotBlank()) sb.appendLine(pt.trim())
                    }
                    for (sec in slide.sections) {
                        if (sec.heading.isNotBlank()) sb.appendLine(sec.heading.trim())
                        if (sec.content.isNotBlank()) sb.appendLine(sec.content.trim())
                        for (it in sec.items) {
                            if (it.isNotBlank()) sb.appendLine(it.trim())
                        }
                    }
                    for (tbl in slide.tables) {
                        for (row in tbl.rows) {
                            val line = row.filter { it.isNotBlank() }.joinToString(" | ")
                            if (line.isNotBlank()) sb.appendLine(line)
                        }
                    }
                    if (slide.rawContent.isNotBlank()) sb.appendLine(slide.rawContent.trim())
                    if (slide.notes.isNotBlank()) sb.appendLine(slide.notes.trim())
                    val txt = sb.toString().trim()
                    if (txt.isNotBlank()) PageContent("Slide ${slide.slideNumber}", txt) else null
                }
            }

            is ParsedDocumentContent.Spreadsheet -> {
                val pages = mutableListOf<PageContent>()
                if (parsed.sheets.isNotEmpty()) {
                    for (sheet in parsed.sheets) {
                        val sb = StringBuilder()
                        if (sheet.headers.isNotEmpty()) {
                            sb.appendLine(sheet.headers.joinToString(" | "))
                        }
                        for (row in sheet.rows) {
                            val line = row.filter { it.isNotBlank() }.joinToString(" | ")
                            if (line.isNotBlank()) sb.appendLine(line)
                        }
                        val txt = sb.toString().trim()
                        if (txt.isNotBlank()) pages.add(PageContent("Sheet: ${sheet.name}", txt))
                    }
                } else {
                    val sb = StringBuilder()
                    if (parsed.headers.isNotEmpty()) sb.appendLine(parsed.headers.joinToString(" | "))
                    for (row in parsed.rows) {
                        val line = row.filter { it.isNotBlank() }.joinToString(" | ")
                        if (line.isNotBlank()) sb.appendLine(line)
                    }
                    val txt = sb.toString().trim()
                    if (txt.isNotBlank()) pages.add(PageContent("Sheet 1", txt))
                }
                pages
            }

            is ParsedDocumentContent.HtmlDocument -> {
                val plain = Html.fromHtml(parsed.htmlContent, Html.FROM_HTML_MODE_LEGACY).toString().trim()
                val text = plain.ifBlank { parsed.rawSource.trim() }
                if (text.isNotBlank()) listOf(PageContent("Page 1", text)) else emptyList()
            }

            is ParsedDocumentContent.MarkdownDocument -> {
                val text = parsed.markdownText.ifBlank { parsed.rawSource }.trim()
                if (text.isNotBlank()) listOf(PageContent("Page 1", text)) else emptyList()
            }

            is ParsedDocumentContent.StructuredData -> {
                val text = parsed.formattedContent.ifBlank { parsed.rawContent }.trim()
                if (text.isNotBlank()) listOf(PageContent("Document", text)) else emptyList()
            }

            is ParsedDocumentContent.LogDocument -> {
                val text = parsed.rawContent.trim()
                if (text.isNotBlank()) listOf(PageContent("Document", text)) else emptyList()
            }

            is ParsedDocumentContent.PlainText -> {
                val text = parsed.text.trim()
                if (text.isNotBlank()) listOf(PageContent("Page 1", text)) else emptyList()
            }

            else -> emptyList()
        }
    }

    private fun looksLikePdf(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val limit = minOf(bytes.size, 1024)
        val header = String(bytes, 0, limit, Charsets.ISO_8859_1)
        return header.contains("%PDF-")
    }

    private fun looksLikeZip(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
    }

    private fun looksLikeOle(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
    }

    /**
     * Extracts text page-by-page using PDFBox, stripping any BOM/offset before %PDF-.
     */
    private fun extractFromPdfBytes(context: Context, bytes: ByteArray): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        var pdDoc: PDDocument? = null
        try {
            if (!PDFBoxResourceLoader.isReady()) {
                PDFBoxResourceLoader.init(context)
            }
            val headerStr = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
            val pdfOffset = headerStr.indexOf("%PDF-")
            val cleanBytes = if (pdfOffset > 0) bytes.copyOfRange(pdfOffset, bytes.size) else bytes

            pdDoc = PDDocument.load(ByteArrayInputStream(cleanBytes))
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
        } catch (_: Exception) {
        } finally {
            try { pdDoc?.close() } catch (_: Exception) {}
        }
        return pages
    }

    /**
     * Extracts text from OpenDocument files (.odt, .ods, .odp) via content.xml.
     */
    private fun extractFromOpenDocument(bytes: ByteArray): List<PageContent> {
        val pages = mutableListOf<PageContent>()
        try {
            val zis = ZipInputStream(ByteArrayInputStream(bytes))
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals("content.xml", ignoreCase = true)) {
                    val xml = zis.readBytes().toString(Charsets.UTF_8)
                    val textBuilder = StringBuilder()
                    val factory = XmlPullParserFactory.newInstance()
                    factory.isNamespaceAware = true
                    val parser = factory.newPullParser()
                    parser.setInput(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), "UTF-8")

                    var eventType = parser.eventType
                    var inText = false
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                if (parser.name.equals("p", true) || parser.name.equals("h", true) || parser.name.equals("span", true)) {
                                    inText = true
                                }
                            }
                            XmlPullParser.TEXT -> {
                                if (inText) textBuilder.append(parser.text)
                            }
                            XmlPullParser.END_TAG -> {
                                if (parser.name.equals("p", true) || parser.name.equals("h", true)) {
                                    textBuilder.append("\n")
                                    inText = false
                                }
                            }
                        }
                        eventType = parser.next()
                    }
                    val txt = textBuilder.toString().trim()
                    if (txt.isNotBlank()) pages.add(PageContent("Page 1", txt))
                    break
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        } catch (_: Exception) {}
        return pages
    }

    /**
     * Candidate match with contextual relevance score and extracted metadata.
     */
    private data class ScoredDateCandidate(
        val match: DateMatch,
        val extractedTime: TimeMatch?,
        val category: DeadlineCategory,
        val purpose: String,
        val confidence: ConfidenceLevel,
        val snippet: String,
        val score: Int,
        val isAssignedDate: Boolean
    )

    /**
     * Parses dates, times, categories, and reminder titles from document text.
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
        val textHeader = text.take(800).lowercase()

        // Document-level contextual clues (avoid false-positive "test" in filenames)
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
            fileNameLower.contains("midterm") ||
            fileNameLower.contains("viva") ||
            textHeader.contains("examination") ||
            textHeader.contains("midterm") ||
            textHeader.contains("exam schedule")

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

            val (day, month) = when {
                p1 > 12 -> Pair(p1, p2)
                p2 > 12 -> Pair(p2, p1)
                else -> Pair(p1, p2)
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

        // Deduplicate overlapping regex matches on the same span
        val uniqueMatches = deduplicateOverlappingMatches(matches)

        val candidates = mutableListOf<ScoredDateCandidate>()
        val nowMillis = System.currentTimeMillis()
        val todayStart = getTodayStartMillis()

        for (match in uniqueMatches) {
            val lineStart = text.lastIndexOf('\n', (match.startIndex - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
            val lineEnd = text.indexOf('\n', match.endIndex).let { if (it == -1) text.length else it }
            val lineText = text.substring(lineStart, lineEnd).replace(Regex("""\s+"""), " ").trim()

            val startIdx = (match.startIndex - 140).coerceAtLeast(0)
            val endIdx = (match.endIndex + 80).coerceAtMost(text.length)
            val contextSnippet = text.substring(startIdx, endIdx).replace(Regex("""\s+"""), " ").trim()
            val lowerLine = lineText.lowercase()
            val lowerContext = contextSnippet.lowercase()

            // Check if this date represents an Assigned Date or Issue Date
            val isAssigned = ASSIGNED_OR_CREATION_TERMS.any { lowerLine.contains(it) } ||
                (ASSIGNED_OR_CREATION_TERMS.any { lowerContext.contains(it) } &&
                    EXPLICIT_DEADLINE_TERMS.none { lowerLine.contains(it) })

            // Check for explicit deadline indicators (prioritize same-line cues)
            val hasExplicitDeadlineOnLine = EXPLICIT_DEADLINE_TERMS.any { lowerLine.contains(it) }
            val hasExplicitDeadline = hasExplicitDeadlineOnLine || EXPLICIT_DEADLINE_TERMS.any { lowerContext.contains(it) }

            val isUpcoming = match.millis >= todayStart
            val isPast = match.millis < todayStart

            var score = 0
            if (isAssigned) score -= 1000
            if (hasExplicitDeadlineOnLine) score += 450
            else if (hasExplicitDeadline) score += 250
            if (isUpcoming) score += 200 else score -= 150
            if (isAssignmentDoc) score += 100
            if (isProjectDoc) score += 80
            if (isExamDoc) score += 80

            // Extract time associated with this date
            val extractedTime = extractTimeNearMatch(text, match, lineStart, lineEnd)
            if (extractedTime != null) score += 50

            // Determine category, confidence, and contextual title
            val (category, fallbackPurpose, confidence) = classifyCandidate(
                lowerLine = lowerLine,
                lowerContext = lowerContext,
                documentName = documentName,
                isAssignmentDoc = isAssignmentDoc,
                isProjectDoc = isProjectDoc,
                isExamDoc = isExamDoc,
                hasExplicitDeadline = hasExplicitDeadline,
                isAssigned = isAssigned,
                isPast = isPast
            )

            val extractedTitle = extractContextualTitle(
                text = text,
                match = match,
                lineStart = lineStart,
                lineEnd = lineEnd,
                category = category,
                documentName = documentName,
                fallbackPurpose = fallbackPurpose
            )

            val displaySnippet = formatDisplaySnippet(contextSnippet, match.rawMatchedText)

            candidates.add(
                ScoredDateCandidate(
                    match = match,
                    extractedTime = extractedTime,
                    category = category,
                    purpose = extractedTitle,
                    confidence = confidence,
                    snippet = displaySnippet,
                    score = score,
                    isAssignedDate = isAssigned
                )
            )
        }

        // Prefer non-assigned candidates with positive score, fallback to all non-assigned candidates
        val positiveCandidates = candidates.filter { !it.isAssignedDate && it.score > 0 }
        val nonAssigned = candidates.filter { !it.isAssignedDate }
        val finalCandidates = when {
            positiveCandidates.isNotEmpty() -> positiveCandidates
            nonAssigned.isNotEmpty() -> nonAssigned
            else -> candidates
        }

        if (finalCandidates.isEmpty()) return emptyList()

        val sortedCandidates = finalCandidates.sortedWith(
            compareByDescending<ScoredDateCandidate> { it.score }
                .thenBy { it.match.millis }
        )

        val items = mutableListOf<SmartDeadlineItem>()
        val seenDates = mutableSetOf<Long>()

        for (cand in sortedCandidates) {
            if (cand.match.millis in seenDates) continue
            seenDates.add(cand.match.millis)

            // Set reminder notification time:
            // Use the exact time extracted from the document if present, otherwise default to 09:00 AM
            val remindCal = Calendar.getInstance().apply {
                timeInMillis = cand.match.millis
                if (cand.extractedTime != null) {
                    set(Calendar.HOUR_OF_DAY, cand.extractedTime.hourOfDay)
                    set(Calendar.MINUTE, cand.extractedTime.minute)
                } else {
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                }
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val dateStr = sdf.format(Date(cand.match.millis))

            val status = if (cand.confidence == ConfidenceLevel.HIGH) {
                ReminderStatus.ACCEPTED
            } else {
                ReminderStatus.PENDING_REVIEW
            }

            val noteDesc = if (cand.snippet.isNotBlank()) {
                "Scanned from $pageOrSlide: \"${cand.snippet}\""
            } else {
                ""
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
                    description = noteDesc,
                    pageOrSlide = pageOrSlide,
                    confidence = cand.confidence,
                    status = status,
                    remindAtMillis = remindCal.timeInMillis,
                    notificationSchedule = "AI_9_16",
                    isCompleted = false
                )
            )

            // Up to 5 primary deadlines so user can review/choose if document has multiple
            if (items.size >= 5) break
        }

        return items
    }

    private fun deduplicateOverlappingMatches(matches: List<DateMatch>): List<DateMatch> {
        val sorted = matches.sortedWith(compareBy<DateMatch> { it.startIndex }.thenByDescending { it.endIndex - it.startIndex })
        val kept = mutableListOf<DateMatch>()
        for (m in sorted) {
            val overlaps = kept.any { k -> m.startIndex < k.endIndex && m.endIndex > k.startIndex }
            if (!overlaps) kept.add(m)
        }
        return kept
    }

    /**
     * Extracts time (hour & minute) near the matched date.
     * Checks same line (after date first, then before date), then adjacent next line for cued times.
     */
    private fun extractTimeNearMatch(
        text: String,
        match: DateMatch,
        lineStart: Int,
        lineEnd: Int
    ): TimeMatch? {
        val afterOnLine = text.substring(match.endIndex, lineEnd)
        val beforeOnLine = text.substring(lineStart, match.startIndex)

        // 1. Check same line after date, then before date
        parseTimeFromSegment(afterOnLine, allowPlain24h = true)?.let { return it }
        parseTimeFromSegment(beforeOnLine, allowPlain24h = true)?.let { return it }

        // 2. Check next 1-2 lines within +160 chars for explicit time cues (e.g. "Time: 10:30 AM")
        val nextWindowEnd = (lineEnd + 160).coerceAtMost(text.length)
        if (lineEnd < nextWindowEnd) {
            val nextWindow = text.substring(lineEnd, nextWindowEnd)
            val nextLines = nextWindow.trimStart('\r', '\n').lines().take(2).joinToString(" ")
            val lowerNext = nextLines.lowercase()
            if (lowerNext.contains("time") || lowerNext.contains("at ") || lowerNext.contains("before ") || lowerNext.contains("by ") || lowerNext.contains("hrs")) {
                parseTimeFromSegment(nextLines, allowPlain24h = false)?.let { return it }
            }
        }

        return null
    }

    private fun parseTimeFromSegment(segment: String, allowPlain24h: Boolean): TimeMatch? {
        if (segment.isBlank()) return null

        // 1. 12-hour AM/PM match (highest accuracy)
        val m12 = PATTERN_TIME_12H.matcher(segment)
        if (m12.find()) {
            val rawHour = m12.group(1)?.toIntOrNull() ?: return null
            val minute = m12.group(2)?.toIntOrNull() ?: 0
            val amPm = m12.group(3)?.lowercase()?.replace(".", "") ?: ""
            val hour24 = when {
                amPm.startsWith("p") && rawHour < 12 -> rawHour + 12
                amPm.startsWith("a") && rawHour == 12 -> 0
                else -> rawHour
            }
            if (hour24 in 0..23 && minute in 0..59) {
                return TimeMatch(hour24, minute)
            }
        }

        // 2. 24-hour cued match
        val m24Cued = PATTERN_TIME_24H_CUED.matcher(segment)
        if (m24Cued.find()) {
            val h = (m24Cued.group(1) ?: m24Cued.group(3))?.toIntOrNull()
            val min = (m24Cued.group(2) ?: m24Cued.group(4))?.toIntOrNull()
            if (h != null && min != null && h in 0..23 && min in 0..59) {
                return TimeMatch(h, min)
            }
        }

        // 3. Plain 24-hour HH:MM on the same line as date
        if (allowPlain24h) {
            val m24Plain = PATTERN_TIME_24H_PLAIN.matcher(segment)
            if (m24Plain.find()) {
                val h = m24Plain.group(1)?.toIntOrNull()
                val min = m24Plain.group(2)?.toIntOrNull()
                if (h != null && min != null && h in 0..23 && min in 0..59) {
                    return TimeMatch(h, min)
                }
            }
        }

        // 4. Word-based times
        val lower = segment.lowercase()
        if (lower.contains("midnight")) return TimeMatch(23, 59)
        if (lower.contains("noon") || lower.contains("midday")) return TimeMatch(12, 0)
        if (lower.contains("end of day") || Regex("""\beod\b""").containsMatchIn(lower)) return TimeMatch(17, 0)

        return null
    }

    /**
     * Classifies into all supported DeadlineCategory types using line context first, then broader context.
     */
    private fun classifyCandidate(
        lowerLine: String,
        lowerContext: String,
        documentName: String,
        isAssignmentDoc: Boolean,
        isProjectDoc: Boolean,
        isExamDoc: Boolean,
        hasExplicitDeadline: Boolean,
        isAssigned: Boolean,
        isPast: Boolean
    ): Triple<DeadlineCategory, String, ConfidenceLevel> {
        val docBaseName = cleanDocBaseName(documentName)

        fun classifyText(textToCheck: String): Triple<DeadlineCategory, String, ConfidenceLevel>? {
            // 1. Exam
            if (textToCheck.containsAny("exam", "examination", "midterm", "mid-term", "quiz", "viva", "hall ticket", "class test", "unit test", "mock test", "practical exam", "assessment")) {
                val purpose = when {
                    textToCheck.contains("midterm") || textToCheck.contains("mid-term") -> "Midterm Exam"
                    textToCheck.contains("final exam") -> "Final Exam"
                    textToCheck.contains("quiz") -> "Quiz Date"
                    textToCheck.contains("viva") -> "Viva Examination"
                    else -> "Exam Date"
                }
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.EXAM, purpose, conf)
            }

            // 2. Payment / Fees
            if (textToCheck.containsAny("payment", "pay by", "pay before", "fee", "fees", "invoice", "bill", "tuition", "installment", "emi", "rent", "amount due", "due amount", "late fee", "tax")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.PAYMENT, "Payment Due Date", conf)
            }

            // 3. Expiry
            if (textToCheck.containsAny("expiry", "expire", "expires", "expiration", "valid till", "valid until", "valid upto", "valid up to", "validity", "renew", "renewal", "warranty", "insurance", "passport", "license", "subscription")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.EXPIRY, "Expiry Date", conf)
            }

            // 4. Registration
            if (textToCheck.containsAny("registration", "register", "enroll", "enrollment", "enrolment", "apply by", "application deadline", "last date to apply", "nomination", "sign up")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.REGISTRATION, "Registration Deadline", conf)
            }

            // 5. Meeting
            if (textToCheck.containsAny("meeting", "appointment", "interview", "standup", "briefing", "consultation", "zoom", "google meet", "teams meeting", "review call", "parent-teacher", "ptm")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.MEETING, "Meeting Schedule", conf)
            }

            // 6. Event
            if (textToCheck.containsAny("event", "conference", "seminar", "workshop", "webinar", "hackathon", "symposium", "ceremony", "convocation", "orientation", "festival", "annual day", "exhibition")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.EVENT, "Event Date", conf)
            }

            // 7. Project
            if (textToCheck.containsAny("project", "capstone", "milestone", "deliverable", "thesis", "dissertation", "prototype", "demo day")) {
                val purpose = if (textToCheck.contains("milestone")) "Project Milestone Deadline" else "Project Deadline"
                val conf = if ((hasExplicitDeadline || !isPast)) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.PROJECT, purpose, conf)
            }

            // 8. Assignment
            if (textToCheck.containsAny("assignment", "homework", "coursework", "lab report", "problem set", "worksheet", "practical record", "record submission")) {
                val purpose = if (docBaseName.contains("assign", ignoreCase = true)) {
                    "$docBaseName Deadline"
                } else {
                    "Assignment Submission Deadline"
                }
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.ASSIGNMENT, purpose, conf)
            }

            // 9. Submission
            if (textToCheck.containsAny("submission", "submit", "hand in", "turn in", "upload by", "report due", "final draft", "paper due")) {
                val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
                return Triple(DeadlineCategory.SUBMISSION, "Document Submission Deadline", conf)
            }

            return null
        }

        // First try exact line around date, then surrounding context
        classifyText(lowerLine)?.let { return it }
        classifyText(lowerContext)?.let { return it }

        // Document-level fallbacks
        if (isExamDoc) {
            return Triple(DeadlineCategory.EXAM, "Exam Date", if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM)
        }
        if (isAssignmentDoc) {
            val purpose = if (docBaseName.contains("assign", true)) "$docBaseName Deadline" else "Assignment Submission Deadline"
            return Triple(DeadlineCategory.ASSIGNMENT, purpose, if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM)
        }
        if (isProjectDoc) {
            return Triple(DeadlineCategory.PROJECT, "$docBaseName Deadline", if (hasExplicitDeadline && !isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM)
        }

        if (hasExplicitDeadline) {
            val conf = if (!isPast) ConfidenceLevel.HIGH else ConfidenceLevel.MEDIUM
            return Triple(DeadlineCategory.OTHER, "Important Deadline", conf)
        }

        val conf = if (isAssigned || isPast) ConfidenceLevel.LOW else ConfidenceLevel.MEDIUM
        return Triple(DeadlineCategory.OTHER, "Important Date", conf)
    }

    /**
     * Extracts a clean, specific Reminder Title from the line containing the deadline date.
     */
    private fun extractContextualTitle(
        text: String,
        match: DateMatch,
        lineStart: Int,
        lineEnd: Int,
        category: DeadlineCategory,
        documentName: String,
        fallbackPurpose: String
    ): String {
        val rawBeforeDate = text.substring(lineStart, match.startIndex).trim()
        val rawLine = text.substring(lineStart, lineEnd).trim()

        // Strip time/date fragments and trailing connector words from rawBeforeDate
        val cleanedPrefix = cleanTitleCandidate(rawBeforeDate)
        if (isDescriptiveTitle(cleanedPrefix)) {
            return cleanedPrefix.take(60)
        }

        // Try taking the whole line minus the date and time
        val lineWithoutDate = rawLine.replace(match.rawMatchedText, " ")
        val lineWithoutTime = PATTERN_TIME_12H.matcher(lineWithoutDate).replaceAll(" ")
        val cleanedLine = cleanTitleCandidate(lineWithoutTime)
        if (isDescriptiveTitle(cleanedLine)) {
            return cleanedLine.take(60)
        }

        // Check previous 1-2 non-empty lines for a section heading or title
        if (lineStart > 0) {
            val precedingLines = text.substring(0, lineStart).lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .takeLast(2)
                .reversed()
            for (prevLine in precedingLines) {
                // Skip if previous line itself contains a date or is too long
                if (prevLine.length in 5..65 && !PATTERN_NUMERIC_SLASH.matcher(prevLine).find()) {
                    val cleanedPrev = cleanTitleCandidate(prevLine)
                    if (isDescriptiveTitle(cleanedPrev)) {
                        return cleanedPrev.take(60)
                    }
                }
            }
        }

        // Fallback to clean document name + category if filename is meaningful
        val docBase = cleanDocBaseName(documentName)
        if (docBase.length in 3..40 && !docBase.matches(Regex("""^(doc|img|file|scan|document|wa\d+|untitled).*""", RegexOption.IGNORE_CASE))) {
            return "$docBase - ${category.title}".take(60)
        }

        return fallbackPurpose
    }

    private fun cleanTitleCandidate(raw: String): String {
        var s = raw
            .replace(Regex("""^[•\-*–—|:\d.)\s]+"""), "") // leading bullets/numbering
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Remove trailing time cues or prepositions left right before the date
        val trailingNoise = Regex(
            """(?i)\s*(?:is\s+)?(?:scheduled\s+for|scheduled\s+on|held\s+on|conducted\s+on|due\s+on|due\s+by|due\s+before|last\s+date\s*(?:is|for|:)?|submit\s+by|submit\s+before|submitted\s+by|expires\s+on|valid\s+till|valid\s+until|on\s+or\s+before|on|by|before|till|until|at|from|for|:|-|–|—|,|\.)+\s*$"""
        )
        var prev: String
        do {
            prev = s
            s = trailingNoise.replace(s, "").trim()
        } while (s != prev && s.isNotEmpty())

        return s.trim(':', '-', '–', '—', ',', '.', '|', ' ')
    }

    private fun isDescriptiveTitle(candidate: String): Boolean {
        if (candidate.length < 5) return false
        val lower = candidate.lowercase()
        val genericOnly = setOf(
            "date", "due", "due date", "deadline", "last date", "submission",
            "submission date", "submission deadline", "time", "timing", "exam date",
            "payment date", "event date", "meeting date", "expiry date", "dated",
            "important date", "important deadline", "schedule", "note", "notice",
            "page", "slide", "sno", "s.no", "sr no"
        )
        if (lower in genericOnly) return false
        // Require at least 2 letters
        if (candidate.count { it.isLetter() } < 4) return false
        return true
    }

    private fun cleanDocBaseName(documentName: String): String {
        return documentName.substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun String.containsAny(vararg terms: String): Boolean {
        return terms.any { this.contains(it) }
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
        val s = monthStr.lowercase().trim().trimEnd('.')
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
        if (year < 2020 || year > 2040) return null
        if (month < 1 || month > 12) return null
        if (day < 1 || day > 31) return null

        return try {
            val cal = Calendar.getInstance().apply {
                isLenient = false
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

    private fun getTodayStartMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun loadDocumentBytes(
        context: Context,
        uriString: String,
        filePath: String,
        fileName: String
    ): ByteArray? {
        // 1. Primary: LocalFileManager stream (supports local paths, content URIs, http/https, uploads/)
        try {
            LocalFileManager.openInputStream(context, uriString, filePath)?.use {
                val bytes = it.readBytes()
                if (bytes.isNotEmpty()) return bytes
            }
        } catch (_: Exception) {}

        // 2. Fallback: Search cacheDir, filesDir, and device files by fileName
        if (fileName.isNotBlank()) {
            try {
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val baseSafe = fileName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")

                val cacheCandidates = context.cacheDir.listFiles()?.filter { f ->
                    f.isFile && f.length() > 0 && (
                        f.name.equals(fileName, ignoreCase = true) ||
                            f.name.endsWith("_$safeName", ignoreCase = true) ||
                            (baseSafe.length >= 3 && f.name.contains(baseSafe, ignoreCase = true))
                        )
                }.orEmpty()
                cacheCandidates.firstOrNull()?.let { return it.readBytes() }

                val filesFile = File(context.filesDir, fileName)
                if (filesFile.exists() && filesFile.canRead() && filesFile.length() > 0) {
                    return filesFile.readBytes()
                }

                val found = LocalFileManager.getDeviceFiles(context).firstOrNull {
                    it.title.equals(fileName, ignoreCase = true) ||
                        it.title.substringBeforeLast('.').equals(fileName.substringBeforeLast('.'), ignoreCase = true)
                }
                if (found != null) {
                    LocalFileManager.openInputStream(context, found.uri.toString(), found.path)?.use {
                        val bytes = it.readBytes()
                        if (bytes.isNotEmpty()) return bytes
                    }
                }
            } catch (_: Exception) {}
        }

        return null
    }

    private data class DateMatch(
        val startIndex: Int,
        val endIndex: Int,
        val millis: Long,
        val rawMatchedText: String
    )
}
