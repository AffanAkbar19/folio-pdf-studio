package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles PDF creation (from Images, Markdown/Text, HTML, DOCX, XLSX, PPTX),
 * Export (to DOCX, XLSX, PPTX, High-DPI PNG/JPEG, Plain Text), and Multi-Level Compression.
 */
@Singleton
class PdfConversionAndCompressionEngine @Inject constructor(
    private val tileRenderer: PdfTileRenderer,
) {
    // =========================================================================
    // 1. CREATE PDF FROM SOURCES (BLANK / LINED / GRID / IMAGES / MARKDOWN / HTML / OFFICE)
    // =========================================================================

    enum class BlankPageTemplate(val label: String) {
        PLAIN("Blank White"),
        RULED("Lined Notes"),
        GRID("Square Grid"),
        DOT_GRID("Dot Grid"),
    }

    suspend fun createBlankPdf(
        title: String,
        pageCount: Int = 1,
        template: BlankPageTemplate = BlankPageTemplate.PLAIN,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val totalPages = pageCount.coerceIn(1, 100)
        PDDocument().use { doc ->
            doc.documentInformation.title = title
            doc.documentInformation.producer = "Folio Document Studio"
            val pageSize = PDRectangle.A4
            val w = pageSize.width
            val h = pageSize.height
            val margin = 48f

            repeat(totalPages) {
                val page = PDPage(pageSize)
                doc.addPage(page)
                if (template != BlankPageTemplate.PLAIN) {
                    PDPageContentStream(doc, page).use { cs ->
                        when (template) {
                            BlankPageTemplate.RULED -> {
                                cs.setStrokingColor(0.84f, 0.87f, 0.92f)
                                cs.setLineWidth(0.6f)
                                var y = h - 72f
                                while (y >= margin) {
                                    cs.moveTo(margin, y)
                                    cs.lineTo(w - margin, y)
                                    cs.stroke()
                                    y -= 24f
                                }
                                // Subtle left margin rule
                                cs.setStrokingColor(0.92f, 0.68f, 0.68f)
                                cs.moveTo(76f, margin)
                                cs.lineTo(76f, h - margin)
                                cs.stroke()
                            }
                            BlankPageTemplate.GRID -> {
                                cs.setStrokingColor(0.88f, 0.90f, 0.93f)
                                cs.setLineWidth(0.5f)
                                var x = margin
                                while (x <= w - margin + 0.5f) {
                                    cs.moveTo(x, margin)
                                    cs.lineTo(x, h - margin)
                                    cs.stroke()
                                    x += 20f
                                }
                                var y = margin
                                while (y <= h - margin + 0.5f) {
                                    cs.moveTo(margin, y)
                                    cs.lineTo(w - margin, y)
                                    cs.stroke()
                                    y += 20f
                                }
                            }
                            BlankPageTemplate.DOT_GRID -> {
                                cs.setNonStrokingColor(0.76f, 0.80f, 0.86f)
                                var x = margin
                                while (x <= w - margin + 0.5f) {
                                    var y = margin
                                    while (y <= h - margin + 0.5f) {
                                        cs.addRect(x - 0.7f, y - 0.7f, 1.4f, 1.4f)
                                        cs.fill()
                                        y += 18f
                                    }
                                    x += 18f
                                }
                            }
                            BlankPageTemplate.PLAIN -> Unit
                        }
                    }
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile)
        }
    }

    suspend fun createPdfFromImages(
        imageFiles: List<File>,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        if (imageFiles.isEmpty()) throw IllegalArgumentException("No images provided")
        PDDocument().use { doc ->
            for (imgFile in imageFiles) {
                val bmp = PdfPageOrganizerEngine.decodeExifOrientedBitmap(imgFile) ?: continue
                try {
                    val pageW = PDRectangle.A4.width
                    val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                    val pageH = (pageW * aspect).coerceIn(240f, 1600f)
                    val page = PDPage(PDRectangle(pageW, pageH))
                    doc.addPage(page)
                    val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            if (doc.numberOfPages == 0) {
                doc.addPage(PDPage(PDRectangle.A4))
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile)
        }
    }

    suspend fun createPdfFromTextOrMarkdown(
        title: String,
        content: String,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val lines = parseMarkdownLines(content)
        writeStyledLinesToPdf(title, lines, outputFile)
    }

    suspend fun createPdfFromHtml(
        title: String,
        html: String,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        // Primary path: rich visual HTML renderer preserving colors, formatting, tables & embedded images
        if (OfficeVisualPdfRenderer.renderHtmlToPdf(title, html, outputFile)) {
            return@withContext outputFile
        }
        val cleaned = html
            .replace(Regex("(?is)<script.*?</script>"), "")
            .replace(Regex("(?is)<style.*?</style>"), "")
            .replace(Regex("(?i)<h1[^>]*>"), "\n# ")
            .replace(Regex("(?i)<h2[^>]*>"), "\n## ")
            .replace(Regex("(?i)<h[3-6][^>]*>"), "\n### ")
            .replace(Regex("(?i)<li[^>]*>"), "\n- ")
            .replace(Regex("(?i)<(p|div|tr|br|section|article)[^>]*>"), "\n")
            .replace(Regex("(?i)</(h[1-6]|p|div|tr|li|table)>"), "\n")
            .replace(Regex("(?i)<td[^>]*>"), "   |   ")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
        createPdfFromTextOrMarkdown(title, cleaned, outputFile)
    }

    /**
     * Converts Office OOXML (.docx, .xlsx, .pptx), spreadsheets (.csv), web (.html/.htm),
     * rich text (.rtf), plain text/markdown/code (.txt, .md, .json, .xml, .log), or images
     * (.jpg, .jpeg, .png, .webp) into visually faithful archival PDFs preserving images,
     * graphics, tables, shapes, slide backgrounds, and original color themes.
     */
    suspend fun createPdfFromOfficeDocument(
        officeFile: File,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val ext = officeFile.extension.lowercase()
        when (ext) {
            "jpg", "jpeg", "png", "webp", "bmp" -> return@withContext createPdfFromImages(listOf(officeFile), outputFile)
            "html", "htm" -> return@withContext createPdfFromHtml(officeFile.nameWithoutExtension, officeFile.readText(Charsets.UTF_8), outputFile)
            "docx" -> if (OfficeVisualPdfRenderer.renderDocxToPdf(officeFile, outputFile)) return@withContext outputFile
            "pptx" -> if (OfficeVisualPdfRenderer.renderPptxToPdf(officeFile, outputFile)) return@withContext outputFile
            "xlsx" -> if (OfficeVisualPdfRenderer.renderXlsxToPdf(officeFile, outputFile)) return@withContext outputFile
        }
        val styledLines = when (ext) {
            "docx" -> extractDocxLines(officeFile)
            "xlsx" -> extractXlsxLines(officeFile)
            "pptx" -> extractPptxLines(officeFile)
            "csv" -> extractCsvLines(officeFile)
            "rtf" -> parseMarkdownLines(stripRtfToPlainText(officeFile.readText(Charsets.UTF_8)))
            "doc", "xls", "ppt" -> extractLegacyBinaryOfficeText(officeFile)
            else -> parseMarkdownLines(officeFile.readText(Charsets.UTF_8))
        }
        writeStyledLinesToPdf(officeFile.nameWithoutExtension, styledLines, outputFile)
    }

    private fun extractCsvLines(file: File): List<StyledLine> {
        val result = mutableListOf<StyledLine>()
        result.add(StyledLine(file.nameWithoutExtension, fontSize = 16f, bold = true, spaceBefore = 8f))
        file.readLines(Charsets.UTF_8).forEachIndexed { idx, row ->
            if (row.isBlank()) return@forEachIndexed
            val cells = row.split(',').map { it.trim().trim('"') }
            result.add(
                StyledLine(
                    text = cells.joinToString("  |  "),
                    fontSize = if (idx == 0) 10.5f else 9.5f,
                    bold = idx == 0,
                    mono = idx > 0,
                    spaceBefore = if (idx == 0) 6f else 1f,
                )
            )
        }
        return result
    }

    internal fun stripRtfToPlainText(rtf: String): String {
        return rtf
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\line\\b"), "\n")
            .replace(Regex("\\\\tab\\b"), "    ")
            .replace(Regex("\\\\'[0-9a-fA-F]{2}"), "")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d*\\s?"), "")
            .replace("{", "")
            .replace("}", "")
            .trim()
    }

    private fun extractLegacyBinaryOfficeText(file: File): List<StyledLine> {
        // Safely extracts readable printable runs from legacy binary .doc/.xls/.ppt files
        val bytes = file.readBytes()
        val runs = mutableListOf<String>()
        val sb = StringBuilder()
        for (b in bytes) {
            val ch = (b.toInt() and 0xFF).toChar()
            if (ch in ' '..'~' || ch == '\n' || ch == '\t') {
                sb.append(ch)
            } else {
                if (sb.length >= 12) {
                    val text = sb.toString().trim()
                    if (text.count(Char::isLetter) >= 6) runs.add(text)
                }
                sb.clear()
            }
        }
        if (sb.length >= 12) runs.add(sb.toString().trim())
        val cleaned = runs.distinct().take(400)
        return if (cleaned.isEmpty()) {
            listOf(StyledLine("Opened ${file.name} (Legacy binary Office format; convert to DOCX/XLSX/PPTX for full layout fidelity)."))
        } else {
            listOf(StyledLine(file.nameWithoutExtension, fontSize = 16f, bold = true, spaceBefore = 8f)) +
                cleaned.map { StyledLine(it, fontSize = 10.5f, spaceBefore = 2f) }
        }
    }

    // =========================================================================
    // 2. EXPORT / CONVERT FROM PDF
    // =========================================================================

    suspend fun exportToPlainText(
        sourcePdf: File,
        outputFile: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourcePdf, password ?: "").use { doc ->
            val sb = StringBuilder()
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (i in 1..doc.numberOfPages) {
                stripper.startPage = i
                stripper.endPage = i
                sb.append("--- Page ").append(i).append(" ---\n")
                sb.append(stripper.getText(doc).trim()).append("\n\n")
            }
            AtomicPdfWriter.writeBytesAtomically(sb.toString().toByteArray(Charsets.UTF_8), outputFile)
        }
    }

    suspend fun exportToImages(
        sourcePdf: File,
        outputDir: File,
        baseName: String,
        asPng: Boolean = true,
        dpi: Int = 200,
        password: String? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val pageCount = PDDocument.load(sourcePdf, password ?: "").use { it.numberOfPages }
        val ext = if (asPng) "png" else "jpg"
        val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (asPng) 100 else 92
        val results = mutableListOf<File>()

        for (i in 0 until pageCount) {
            onProgress(i + 1, pageCount)
            val bmp = tileRenderer.renderStandalonePageForExport(sourcePdf, i, dpi, password) ?: continue
            try {
                val outFile = File(outputDir, "${baseName}_page_${i + 1}.$ext")
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(format, quality, fos)
                }
                results.add(outFile)
            } finally {
                bmp.recycle()
            }
        }
        results
    }

    /**
     * Exports a PDF to a valid OOXML Microsoft Word (.docx) document preserving pages and paragraphs.
     */
    suspend fun exportToDocx(
        sourcePdf: File,
        outputFile: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val pages = PDDocument.load(sourcePdf, password ?: "").use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            (1..doc.numberOfPages).map { p ->
                stripper.startPage = p
                stripper.endPage = p
                stripper.getText(doc)
            }
        }

        val bodyXml = StringBuilder()
        pages.forEachIndexed { idx, pageText ->
            val paragraphs = pageText.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
            for (para in paragraphs) {
                bodyXml.append("<w:p><w:r><w:t xml:space=\"preserve\">")
                    .append(escapeXml(para))
                    .append("</w:t></w:r></w:p>")
            }
            if (idx < pages.lastIndex) {
                bodyXml.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>")
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$bodyXml<w:sectPr/></w:body>
</w:document>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            putZipString(zos, "[Content_Types].xml", contentTypesXml)
            putZipString(zos, "_rels/.rels", relsXml)
            putZipString(zos, "word/document.xml", documentXml)
        }
        AtomicPdfWriter.writeBytesAtomically(baos.toByteArray(), outputFile)
    }

    /**
     * Exports extracted PDF text rows/tables into a valid OOXML Microsoft Excel (.xlsx) workbook.
     */
    suspend fun exportToXlsx(
        sourcePdf: File,
        outputFile: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val allRows = mutableListOf<List<String>>()
        PDDocument.load(sourcePdf, password ?: "").use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (p in 1..doc.numberOfPages) {
                stripper.startPage = p
                stripper.endPage = p
                val text = stripper.getText(doc)
                allRows.add(listOf("Page $p"))
                for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
                    val cols = line.split(Regex("\\s{2,}|\\t|\\|")).map { it.trim() }.filter { it.isNotEmpty() }
                    allRows.add(if (cols.isNotEmpty()) cols else listOf(line))
                }
            }
        }

        val sheetData = StringBuilder()
        allRows.forEachIndexed { rIdx, cols ->
            val rowNum = rIdx + 1
            sheetData.append("<row r=\"$rowNum\">")
            cols.take(26).forEachIndexed { cIdx, cellVal ->
                val colLetter = ('A' + cIdx)
                sheetData.append("<c r=\"$colLetter$rowNum\" t=\"inlineStr\"><is><t>")
                    .append(escapeXml(cellVal))
                    .append("</t></is></c>")
            }
            sheetData.append("</row>")
        }

        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$sheetData</sheetData>
</worksheet>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="PDF Export" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val wbRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            putZipString(zos, "[Content_Types].xml", contentTypesXml)
            putZipString(zos, "_rels/.rels", rootRelsXml)
            putZipString(zos, "xl/workbook.xml", workbookXml)
            putZipString(zos, "xl/_rels/workbook.xml.rels", wbRelsXml)
            putZipString(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
        AtomicPdfWriter.writeBytesAtomically(baos.toByteArray(), outputFile)
    }

    /**
     * Exports a PDF into a valid OOXML Microsoft PowerPoint (.pptx) deck where each PDF page becomes a high-DPI slide.
     */
    suspend fun exportToPptx(
        sourcePdf: File,
        outputFile: File,
        password: String? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        val pageCount = PDDocument.load(sourcePdf, password ?: "").use { it.numberOfPages }
        val baos = ByteArrayOutputStream()

        val slideListXml = StringBuilder()
        val presRelsXml = StringBuilder()
        val slideOverridesXml = StringBuilder()

        ZipOutputStream(baos).use { zos ->
            for (i in 0 until pageCount) {
                val slideNum = i + 1
                onProgress(slideNum, pageCount)
                val bmp = tileRenderer.renderStandalonePageForExport(sourcePdf, i, dpi = 150, password = password)
                val jpegBytes = ByteArrayOutputStream().also { out ->
                    bmp?.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    bmp?.recycle()
                }.toByteArray()

                putZipBytes(zos, "ppt/media/image$slideNum.jpg", jpegBytes)

                val slideXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree>
    <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
    <p:grpSpPr/>
    <p:pic>
      <p:nvPicPr><p:cNvPr id="2" name="Page $slideNum"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
      <p:blipFill><a:blip r:embed="rId1"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
      <p:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="9144000" cy="6858000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
    </p:pic>
  </p:spTree></p:cSld>
</p:sld>"""
                putZipString(zos, "ppt/slides/slide$slideNum.xml", slideXml)

                val slideRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image$slideNum.jpg"/>
</Relationships>"""
                putZipString(zos, "ppt/slides/_rels/slide$slideNum.xml.rels", slideRels)

                val rId = "rId$slideNum"
                slideListXml.append("<p:sldId id=\"${255 + slideNum}\" r:id=\"$rId\"/>")
                presRelsXml.append("<Relationship Id=\"$rId\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$slideNum.xml\"/>")
                slideOverridesXml.append("<Override PartName=\"/ppt/slides/slide$slideNum.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
            }

            val presentationXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldIdLst>$slideListXml</p:sldIdLst>
  <p:sldSz cx="9144000" cy="6858000" type="screen4x3"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""

            val presRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $presRelsXml
</Relationships>"""

            val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""

            val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  $slideOverridesXml
</Types>"""

            putZipString(zos, "[Content_Types].xml", contentTypes)
            putZipString(zos, "_rels/.rels", rootRels)
            putZipString(zos, "ppt/presentation.xml", presentationXml)
            putZipString(zos, "ppt/_rels/presentation.xml.rels", presRels)
        }
        AtomicPdfWriter.writeBytesAtomically(baos.toByteArray(), outputFile)
    }

    // =========================================================================
    // 3. COMPRESSION & OPTIMIZATION
    // =========================================================================

    suspend fun compressPdf(
        sourceFile: File,
        outputFile: File,
        preset: CompressionPreset,
        password: String? = null,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): CompressionResult = withContext(Dispatchers.IO) {
        val originalBytes = sourceFile.length()
        PDDocument.load(sourceFile, password ?: "").use { doc ->
            val totalPages = doc.numberOfPages
            val qualityF = preset.jpegQuality / 100f

            for (i in 0 until totalPages) {
                onProgress(i + 1, totalPages)
                val page = doc.getPage(i)
                val resources = page.resources ?: continue
                val names = resources.xObjectNames.toList()
                for (name in names) {
                    val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        val rawBmp = runCatching { xObj.image }.getOrNull() ?: continue
                        try {
                            val maxDim = preset.maxImageDimension
                            val scale = minOf(
                                1f,
                                maxDim.toFloat() / rawBmp.width.coerceAtLeast(1),
                                maxDim.toFloat() / rawBmp.height.coerceAtLeast(1),
                            )
                            val targetBmp = if (scale < 0.99f) {
                                Bitmap.createScaledBitmap(
                                    rawBmp,
                                    (rawBmp.width * scale).toInt().coerceAtLeast(1),
                                    (rawBmp.height * scale).toInt().coerceAtLeast(1),
                                    true,
                                )
                            } else {
                                rawBmp
                            }
                            val reencoded = JPEGFactory.createFromImage(doc, targetBmp, qualityF)
                            resources.put(name, reencoded)
                            if (targetBmp !== rawBmp) targetBmp.recycle()
                        } finally {
                            rawBmp.recycle()
                        }
                    }
                }
            }

            if (preset.stripMetadata) {
                doc.documentCatalog.metadata = null
                doc.documentInformation.apply {
                    creator = ""
                    producer = "Folio PDF Studio"
                }
            }

            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile, verifyPassword = password)
        }
        CompressionResult(
            originalBytes = originalBytes,
            compressedBytes = outputFile.length(),
            outputFile = outputFile,
        )
    }

    // =========================================================================
    // INTERNAL HELPERS
    // =========================================================================

    private data class StyledLine(
        val text: String,
        val fontSize: Float = 11f,
        val bold: Boolean = false,
        val mono: Boolean = false,
        val spaceBefore: Float = 0f,
    )

    private fun parseMarkdownLines(raw: String): List<StyledLine> {
        val result = mutableListOf<StyledLine>()
        var inCode = false
        for (line in raw.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                inCode = !inCode
                continue
            }
            when {
                inCode -> result.add(StyledLine(line, fontSize = 9.5f, mono = true))
                trimmed.startsWith("### ") -> result.add(StyledLine(trimmed.removePrefix("### "), fontSize = 13f, bold = true, spaceBefore = 8f))
                trimmed.startsWith("## ") -> result.add(StyledLine(trimmed.removePrefix("## "), fontSize = 15f, bold = true, spaceBefore = 12f))
                trimmed.startsWith("# ") -> result.add(StyledLine(trimmed.removePrefix("# "), fontSize = 18f, bold = true, spaceBefore = 14f))
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> result.add(StyledLine("  •  ${trimmed.drop(2)}", fontSize = 11f))
                else -> result.add(StyledLine(trimmed.replace("**", "").replace("__", ""), fontSize = 11f))
            }
        }
        return result
    }

    private suspend fun writeStyledLinesToPdf(title: String, lines: List<StyledLine>, outputFile: File): File = withContext(Dispatchers.IO) {
        val safeLines = lines.ifEmpty { listOf(StyledLine(title.ifBlank { "Document" }, fontSize = 16f, bold = true)) }

        // Primary path on Android: native PdfDocument + StaticLayout (100% full Unicode, zero AFM/glyph crashes)
        val nativeSucceeded = runCatching {
            val pageW = 595 // A4 width in pt (72 dpi)
            val pageH = 842 // A4 height in pt (72 dpi)
            val margin = 50f
            val usableW = (pageW - margin * 2).toInt().coerceAtLeast(100)

            val pdfDoc = PdfDocument()
            try {
                var pageNum = 1
                var pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                var page = pdfDoc.startPage(pageInfo)
                var canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                var curY = margin

                fun finishAndStartNextPage() {
                    pdfDoc.finishPage(page)
                    pageNum += 1
                    pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create()
                    page = pdfDoc.startPage(pageInfo)
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    curY = margin
                }

                for (styled in safeLines) {
                    curY += styled.spaceBefore
                    val text = styled.text.replace("\t", "    ")
                    if (text.isBlank()) {
                        curY += styled.fontSize * 0.85f
                        if (curY > pageH - margin) finishAndStartNextPage()
                        continue
                    }

                    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                        color = Color.rgb(20, 23, 28)
                        textSize = styled.fontSize
                        typeface = when {
                            styled.mono -> Typeface.MONOSPACE
                            styled.bold -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                            else -> Typeface.SANS_SERIF
                        }
                    }

                    val layout = StaticLayout.Builder
                        .obtain(text, 0, text.length, paint, usableW)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(0f, 1.32f)
                        .setIncludePad(false)
                        .build()

                    for (lineIdx in 0 until layout.lineCount) {
                        val lineTop = layout.getLineTop(lineIdx).toFloat()
                        val lineBottom = layout.getLineBottom(lineIdx).toFloat()
                        val lineH = (lineBottom - lineTop).coerceAtLeast(styled.fontSize * 1.2f)
                        if (curY + lineH > pageH - margin) {
                            finishAndStartNextPage()
                        }
                        val lineStart = layout.getLineStart(lineIdx)
                        val lineEnd = layout.getLineEnd(lineIdx)
                        val lineStr = text.substring(lineStart, lineEnd).trimEnd('\n', '\r')
                        if (lineStr.isNotEmpty()) {
                            val baselineOffset = -paint.fontMetrics.ascent
                            canvas.drawText(lineStr, margin, curY + baselineOffset, paint)
                        }
                        curY += lineH
                    }
                    curY += 2f
                }

                pdfDoc.finishPage(page)
                val baos = ByteArrayOutputStream()
                pdfDoc.writeTo(baos)
                val bytes = baos.toByteArray()
                if (bytes.size < 64) throw IllegalStateException("Native PdfDocument produced empty output")
                AtomicPdfWriter.writeBytesAtomically(bytes, outputFile)
                true
            } finally {
                runCatching { pdfDoc.close() }
            }
        }.getOrDefault(false)

        if (nativeSucceeded && outputFile.exists() && outputFile.length() >= 64L) {
            return@withContext outputFile
        }

        // Fallback path (host JVM unit tests & non-Android environments): hardened PDFBox writer
        PDDocument().use { doc ->
            doc.documentInformation.title = PdfAnnotationAndEditEngine.sanitizePdfText(title)
            doc.documentInformation.producer = "Folio Document Studio"

            val margin = 52f
            val pageSize = PDRectangle.A4
            val usableWidth = pageSize.width - margin * 2

            var page = PDPage(pageSize)
            doc.addPage(page)
            var cs = PDPageContentStream(doc, page)
            var y = pageSize.height - margin

            fun nextPage() {
                cs.close()
                page = PDPage(pageSize)
                doc.addPage(page)
                cs = PDPageContentStream(doc, page)
                y = pageSize.height - margin
            }

            try {
                for (styled in safeLines) {
                    val font = when {
                        styled.mono -> PDType1Font.COURIER
                        styled.bold -> PDType1Font.HELVETICA_BOLD
                        else -> PDType1Font.HELVETICA
                    }
                    y -= styled.spaceBefore
                    val safeText = PdfAnnotationAndEditEngine.filterEncodableForFont(
                        PdfAnnotationAndEditEngine.sanitizePdfText(styled.text),
                        font,
                    )
                    val wrapped = if (safeText.isBlank()) listOf("") else PdfAnnotationAndEditEngine.wrapText(safeText, font, styled.fontSize, usableWidth)
                    val leading = styled.fontSize * 1.42f

                    for (wLine in wrapped) {
                        if (y - leading < margin) {
                            nextPage()
                        }
                        if (wLine.isNotEmpty()) {
                            cs.beginText()
                            cs.setFont(font, styled.fontSize)
                            cs.setNonStrokingColor(0.08f, 0.09f, 0.11f)
                            cs.newLineAtOffset(margin, y)
                            cs.showText(wLine)
                            cs.endText()
                        }
                        y -= leading
                    }
                }
            } finally {
                cs.close()
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile)
        }
    }

    private fun extractDocxLines(file: File): List<StyledLine> {
        val entries = SafeArchiveParser.readZipEntriesSafely(file)
        val docXml = entries["word/document.xml"] ?: return listOf(StyledLine("Empty Word document"))
        val lines = mutableListOf<StyledLine>()
        val parser = SafeArchiveParser.newSafeXmlPullParser(docXml)
        var event = parser.eventType
        val paraBuf = StringBuilder()
        var isHeading = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name.substringAfter(':')
                    if (local == "p") {
                        paraBuf.clear()
                        isHeading = false
                    } else if (local == "pStyle") {
                        val styleVal = parser.getAttributeValue(null, "w:val") ?: parser.getAttributeValue(null, "val") ?: ""
                        if (styleVal.contains("Heading", ignoreCase = true) || styleVal.contains("Title", ignoreCase = true)) {
                            isHeading = true
                        }
                    } else if (local == "t") {
                        paraBuf.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.substringAfter(':') == "p") {
                        val txt = paraBuf.toString().trim()
                        if (txt.isNotEmpty()) {
                            lines.add(
                                StyledLine(
                                    text = txt,
                                    fontSize = if (isHeading) 15f else 11f,
                                    bold = isHeading,
                                    spaceBefore = if (isHeading) 10f else 3f,
                                )
                            )
                        }
                    }
                }
            }
            event = parser.next()
        }
        return lines.ifEmpty { listOf(StyledLine("No readable text found in DOCX")) }
    }

    private fun extractXlsxLines(file: File): List<StyledLine> {
        val entries = SafeArchiveParser.readZipEntriesSafely(file)
        val sharedStrings = mutableListOf<String>()
        entries["xl/sharedStrings.xml"]?.let { xmlBytes ->
            val p = SafeArchiveParser.newSafeXmlPullParser(xmlBytes)
            var ev = p.eventType
            val siBuf = StringBuilder()
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.name.substringAfter(':') == "si") siBuf.clear()
                if (ev == XmlPullParser.START_TAG && p.name.substringAfter(':') == "t") siBuf.append(p.nextText())
                if (ev == XmlPullParser.END_TAG && p.name.substringAfter(':') == "si") sharedStrings.add(siBuf.toString())
                ev = p.next()
            }
        }

        val lines = mutableListOf<StyledLine>()
        val sheetKeys = entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.sorted()
        for ((idx, key) in sheetKeys.withIndex()) {
            lines.add(StyledLine("Sheet ${idx + 1}", fontSize = 15f, bold = true, spaceBefore = 12f))
            val p = SafeArchiveParser.newSafeXmlPullParser(entries[key]!!)
            var ev = p.eventType
            val rowCells = mutableListOf<String>()
            var cellType = ""
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        val tag = p.name.substringAfter(':')
                        if (tag == "row") rowCells.clear()
                        if (tag == "c") cellType = p.getAttributeValue(null, "t") ?: ""
                        if (tag == "v") {
                            val rawVal = p.nextText()
                            val resolved = if (cellType == "s") {
                                rawVal.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: rawVal
                            } else rawVal
                            rowCells.add(resolved)
                        }
                        if (tag == "t") {
                            rowCells.add(p.nextText())
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name.substringAfter(':') == "row" && rowCells.isNotEmpty()) {
                            lines.add(StyledLine(rowCells.joinToString("   |   "), fontSize = 10f, mono = true))
                        }
                    }
                }
                ev = p.next()
            }
        }
        return lines.ifEmpty { listOf(StyledLine("No worksheet cells found in XLSX")) }
    }

    private fun extractPptxLines(file: File): List<StyledLine> {
        val entries = SafeArchiveParser.readZipEntriesSafely(file)
        val slideKeys = entries.keys.filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: 0 }
        val lines = mutableListOf<StyledLine>()
        for ((idx, key) in slideKeys.withIndex()) {
            lines.add(StyledLine("Slide ${idx + 1}", fontSize = 16f, bold = true, spaceBefore = 14f))
            val p = SafeArchiveParser.newSafeXmlPullParser(entries[key]!!)
            var ev = p.eventType
            val slideParagraph = StringBuilder()
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        val tag = p.name.substringAfter(':')
                        if (tag == "p") slideParagraph.clear()
                        if (tag == "t") slideParagraph.append(p.nextText())
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.name.substringAfter(':') == "p") {
                            val txt = slideParagraph.toString().trim()
                            if (txt.isNotEmpty()) lines.add(StyledLine(txt, fontSize = 11.5f, spaceBefore = 4f))
                        }
                    }
                }
                ev = p.next()
            }
        }
        return lines.ifEmpty { listOf(StyledLine("No slide text found in PPTX")) }
    }

    private fun readZipEntries(file: File): Map<String, ByteArray> =
        SafeArchiveParser.readZipEntriesSafely(file)

    private fun putZipString(zos: ZipOutputStream, name: String, content: String) {
        putZipBytes(zos, name, content.toByteArray(Charsets.UTF_8))
    }

    private fun putZipBytes(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
