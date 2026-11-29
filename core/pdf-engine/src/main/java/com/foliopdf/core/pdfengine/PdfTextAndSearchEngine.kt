package com.foliopdf.core.pdfengine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PdfTextAndSearchEngine @Inject constructor() {

    suspend fun inspectMetadata(file: File, password: String? = null): PdfDocumentMetadata =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val info = doc.documentInformation
                val firstBox = if (doc.numberOfPages > 0) {
                    val p = doc.getPage(0)
                    p.cropBox ?: p.mediaBox
                } else null
                PdfDocumentMetadata(
                    pageCount = doc.numberOfPages,
                    isEncrypted = doc.isEncrypted,
                    title = info?.title.orEmpty(),
                    author = info?.author.orEmpty(),
                    subject = info?.subject.orEmpty(),
                    keywords = info?.keywords.orEmpty(),
                    creator = info?.creator.orEmpty(),
                    producer = info?.producer.orEmpty(),
                    fileSizeBytes = file.length(),
                    pdfVersion = doc.version,
                    createdAtMs = runCatching { info?.creationDate?.timeInMillis }.getOrNull(),
                    modifiedAtMs = runCatching { info?.modificationDate?.timeInMillis }.getOrNull() ?: file.lastModified().takeIf { it > 0L },
                    pageWidthPt = firstBox?.width ?: 0f,
                    pageHeightPt = firstBox?.height ?: 0f,
                )
            }
        }

    suspend fun isPasswordProtected(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            PDDocument.load(file).use { it.isEncrypted }
        } catch (_: Exception) {
            true
        }
    }

    suspend fun extractAllText(file: File, password: String? = null, maxPages: Int = Int.MAX_VALUE): String =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = 1
                    endPage = doc.numberOfPages.coerceAtMost(maxPages)
                }
                stripper.getText(doc)
            }
        }

    suspend fun extractPageText(file: File, pageIndex: Int, password: String? = null): String =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@withContext ""
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = pageIndex + 1
                    endPage = pageIndex + 1
                }
                stripper.getText(doc).trim()
            }
        }

    suspend fun extractPageTexts(file: File, password: String? = null, maxPages: Int = 200): List<Pair<Int, String>> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val count = doc.numberOfPages.coerceAtMost(maxPages)
                val result = ArrayList<Pair<Int, String>>(count)
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                for (i in 0 until count) {
                    stripper.startPage = i + 1
                    stripper.endPage = i + 1
                    result.add(i to stripper.getText(doc).trim())
                }
                result
            }
        }

    /**
     * Full-text search with case-sensitivity, whole-word matching, snippets, and normalized bounding boxes.
     */
    suspend fun search(
        file: File,
        query: String,
        caseSensitive: Boolean = false,
        wholeWord: Boolean = false,
        password: String? = null,
    ): List<PdfSearchMatch> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val matches = mutableListOf<PdfSearchMatch>()
        PDDocument.load(file, password ?: "").use { doc ->
            val pattern = buildSearchRegex(trimmed, caseSensitive, wholeWord)
            for (pageIndex in 0 until doc.numberOfPages) {
                val page = doc.getPage(pageIndex)
                val mediaBox = page.cropBox ?: page.mediaBox
                val pageW = mediaBox.width.coerceAtLeast(1f)
                val pageH = mediaBox.height.coerceAtLeast(1f)

                val tracker = PositionalLineCollector(pageIndex + 1)
                tracker.collect(doc)
                val fullText = tracker.trackedText.toString()
                val charBoxes = tracker.charPositions.map { pos ->
                    pos?.let {
                        val x = it.xDirAdj
                        val y = it.yDirAdj
                        val h = it.heightDir.coerceAtLeast(it.fontSizeInPt).coerceAtLeast(6f)
                        val w = it.widthDirAdj.coerceAtLeast(1f)
                        PdfRectF(left = x, top = y - h, right = x + w, bottom = y)
                    }
                }

                var matchCounter = 0
                pattern.findAll(fullText).forEach { result ->
                    val start = result.range.first
                    val end = (result.range.last + 1).coerceAtMost(fullText.length)
                    val snippetStart = (start - 36).coerceAtLeast(0)
                    val snippetEnd = (end + 56).coerceAtMost(fullText.length)
                    val rawSnippet = fullText.substring(snippetStart, snippetEnd).replace('\n', ' ').replace('\r', ' ')
                    val relStart = (start - snippetStart).coerceIn(0, rawSnippet.length)
                    val relEnd = (end - snippetStart).coerceIn(relStart, rawSnippet.length)

                    // Compute exact character-range bounding box for this specific match!
                    val normRect = computeWordNormalizedBounds(start, end, charBoxes, pageW, pageH) ?: run {
                        tracker.lineBounds.firstOrNull { lb ->
                            lb.text.contains(result.value, ignoreCase = !caseSensitive)
                        }?.let { lb ->
                            PdfRectF(
                                left = (lb.minX / pageW).coerceIn(0f, 1f),
                                top = (lb.minY / pageH).coerceIn(0f, 1f),
                                right = (lb.maxX / pageW).coerceIn(0f, 1f),
                                bottom = (lb.maxY / pageH).coerceIn(0f, 1f),
                            )
                        }
                    }

                    matches.add(
                        PdfSearchMatch(
                            pageIndex = pageIndex,
                            matchIndexOnPage = matchCounter++,
                            snippet = rawSnippet,
                            matchStartInSnippet = relStart,
                            matchEndInSnippet = relEnd,
                            boundsNormalized = normRect,
                        )
                    )
                }
            }
        }
        matches
    }

    /**
     * Extracts structured Table of Contents / Outline hierarchy.
     */
    suspend fun extractOutline(file: File, password: String? = null): List<PdfOutlineNode> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val outline = doc.documentCatalog?.documentOutline ?: return@withContext emptyList()
                val nodes = mutableListOf<PdfOutlineNode>()
                var item = outline.firstChild
                while (item != null) {
                    nodes.add(mapOutlineNode(doc, item))
                    item = item.nextSibling
                }
                nodes
            }
        }

    private fun mapOutlineNode(doc: PDDocument, item: PDOutlineItem): PdfOutlineNode {
        val pageIndex = runCatching {
            val page = item.findDestinationPage(doc)
            if (page != null) doc.pages.indexOf(page).coerceAtLeast(0) else 0
        }.getOrDefault(0)

        val children = mutableListOf<PdfOutlineNode>()
        var child = item.firstChild
        while (child != null) {
            children.add(mapOutlineNode(doc, child))
            child = child.nextSibling
        }
        return PdfOutlineNode(
            title = item.title?.trim().orEmpty().ifBlank { "Untitled Section" },
            pageIndex = pageIndex,
            children = children,
        )
    }

    /**
     * Liquid / Reflow Mode extractor: converts fixed-layout multi-column PDF text into structured responsive blocks.
     */
    suspend fun extractReflowPage(file: File, pageIndex: Int, password: String? = null): PdfReflowPage =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) {
                    return@withContext PdfReflowPage(pageIndex, emptyList())
                }
                val collector = PositionalLineCollector(pageIndex + 1)
                collector.collect(doc)
                val lines = collector.lineBounds.filter { it.text.isNotBlank() }
                if (lines.isEmpty()) {
                    return@withContext PdfReflowPage(pageIndex, emptyList())
                }

                val medianFontSize = lines.map { it.avgFontSize }.sorted()[lines.size / 2].coerceAtLeast(8f)
                val blocks = mutableListOf<ReflowBlock>()
                val paragraphBuf = StringBuilder()

                fun flushParagraph() {
                    val str = paragraphBuf.toString().trim()
                    if (str.isNotEmpty()) {
                        blocks.add(ReflowBlock(text = str, isHeading = false))
                    }
                    paragraphBuf.clear()
                }

                var previousBottomY = -1f
                for (line in lines) {
                    val trimmed = line.text.trim()
                    val isHeading = line.avgFontSize >= medianFontSize * 1.22f && trimmed.length <= 120
                    val largeVerticalGap = previousBottomY > 0f && (line.minY - previousBottomY) > medianFontSize * 1.35f

                    if (isHeading) {
                        flushParagraph()
                        val level = if (line.avgFontSize >= medianFontSize * 1.55f) 1 else 2
                        blocks.add(ReflowBlock(text = trimmed, isHeading = true, headingLevel = level))
                    } else {
                        if (largeVerticalGap) {
                            flushParagraph()
                        }
                        if (paragraphBuf.isNotEmpty()) {
                            if (paragraphBuf.endsWith("-")) {
                                paragraphBuf.deleteCharAt(paragraphBuf.length - 1)
                            } else {
                                paragraphBuf.append(' ')
                            }
                        }
                        paragraphBuf.append(trimmed)
                    }
                    previousBottomY = line.maxY
                }
                flushParagraph()
                PdfReflowPage(pageIndex, blocks)
            }
        }

    /**
     * Extracts positioned text blocks on a page for in-place text editing and text selection.
     */
    suspend fun extractTextBlocks(file: File, pageIndex: Int, password: String? = null): List<PdfTextBlock> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width.coerceAtLeast(1f)
                val pageH = box.height.coerceAtLeast(1f)

                val collector = PositionalLineCollector(pageIndex + 1)
                collector.collect(doc)
                collector.lineBounds.filter { it.text.isNotBlank() }.map { line ->
                    PdfTextBlock(
                        id = UUID.randomUUID().toString(),
                        pageIndex = pageIndex,
                        text = line.text.trim(),
                        boundsNormalized = PdfRectF(
                            left = (line.minX / pageW).coerceIn(0f, 1f),
                            top = (line.minY / pageH).coerceIn(0f, 1f),
                            right = (line.maxX / pageW).coerceIn(0f, 1f),
                            bottom = (line.maxY / pageH).coerceIn(0f, 1f),
                        ),
                        fontSizePt = line.avgFontSize.coerceIn(6f, 72f),
                        fontName = line.fontName,
                        isBold = line.fontName.contains("Bold", ignoreCase = true),
                        isItalic = line.fontName.contains("Italic", ignoreCase = true) ||
                            line.fontName.contains("Oblique", ignoreCase = true),
                    )
                }
            }
        }

    suspend fun extractTtsSentences(file: File, pageIndex: Int, password: String? = null): List<TtsSentence> {
        val text = extractPageText(file, pageIndex, password)
        if (text.isBlank()) return emptyList()
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        val rawSentences = normalized.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return rawSentences.mapIndexed { idx, s ->
            TtsSentence(pageIndex = pageIndex, sentenceIndex = idx, text = s)
        }
    }

    internal fun buildSearchRegex(query: String, caseSensitive: Boolean, wholeWord: Boolean): Regex {
        val escaped = Regex.escape(query)
        val pattern = if (wholeWord) "\\b$escaped\\b" else escaped
        val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return Regex(pattern, options)
    }

    internal fun computeWordNormalizedBounds(
        start: Int,
        end: Int,
        charBoxes: List<PdfRectF?>,
        pageW: Float,
        pageH: Float,
    ): PdfRectF? {
        if (pageW <= 0f || pageH <= 0f || start >= end) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        var maxY = Float.MIN_VALUE
        for (ci in start until end) {
            val box = charBoxes.getOrNull(ci) ?: continue
            if (box.left < minX) minX = box.left
            if (box.top < minY) minY = box.top
            if (box.right > maxX) maxX = box.right
            if (box.bottom > maxY) maxY = box.bottom
        }
        if (minX >= maxX || minY >= maxY) return null
        val pad = 2f
        return PdfRectF(
            left = ((minX - pad) / pageW).coerceIn(0f, 1f),
            top = ((minY - pad) / pageH).coerceIn(0f, 1f),
            right = ((maxX + pad) / pageW).coerceIn(0f, 1f),
            bottom = ((maxY + pad) / pageH).coerceIn(0f, 1f),
        )
    }

    private data class LineBounds(
        val text: String,
        val minX: Float,
        val minY: Float,
        val maxX: Float,
        val maxY: Float,
        val avgFontSize: Float,
        val fontName: String,
    )

    private class PositionalLineCollector(pageNum1Based: Int) : PDFTextStripper() {
        val lineBounds = mutableListOf<LineBounds>()
        val trackedText = StringBuilder()
        val charPositions = ArrayList<TextPosition?>()

        init {
            sortByPosition = true
            startPage = pageNum1Based
            endPage = pageNum1Based
        }

        fun collect(doc: PDDocument): String = getText(doc)

        override fun writeLineSeparator() {
            super.writeLineSeparator()
            trackedText.append('\n')
            charPositions.add(null)
        }

        override fun writeWordSeparator() {
            super.writeWordSeparator()
            trackedText.append(' ')
            charPositions.add(null)
        }

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            super.writeString(text, textPositions)
            if (text.isNullOrEmpty() || textPositions.isNullOrEmpty()) return

            // Record exact per-character TextPosition mapping for accurate word-level search highlights
            for (idx in text.indices) {
                trackedText.append(text[idx])
                charPositions.add(textPositions.getOrNull(idx) ?: textPositions.lastOrNull())
            }

            if (text.isBlank()) return
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = Float.MIN_VALUE
            var maxY = Float.MIN_VALUE
            var fontSum = 0f
            val firstFont = textPositions.firstOrNull()?.font?.name ?: "Helvetica"

            for (pos in textPositions) {
                val x = pos.xDirAdj
                val y = pos.yDirAdj
                val h = pos.heightDir.coerceAtLeast(pos.fontSizeInPt).coerceAtLeast(6f)
                val w = pos.widthDirAdj.coerceAtLeast(1f)
                if (x < minX) minX = x
                if (y - h < minY) minY = y - h
                if (x + w > maxX) maxX = x + w
                if (y > maxY) maxY = y
                fontSum += pos.fontSizeInPt.coerceAtLeast(6f)
            }
            if (minX < maxX && minY < maxY) {
                lineBounds.add(
                    LineBounds(
                        text = text,
                        minX = minX,
                        minY = minY,
                        maxX = maxX,
                        maxY = maxY,
                        avgFontSize = fontSum / textPositions.size,
                        fontName = firstFont,
                    )
                )
            }
        }
    }
}
