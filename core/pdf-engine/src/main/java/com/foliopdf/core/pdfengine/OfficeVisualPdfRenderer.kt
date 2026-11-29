package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Html
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * High-Fidelity Visual Office & HTML -> Archival PDF Renderer backed by Android's native
 * PdfDocument Canvas engine. Preserves embedded images, tables, shapes, slide backgrounds,
 * gradients, theme colors, headers/footers, typography, and layout structure instead of
 * stripping documents down to plain text.
 */
object OfficeVisualPdfRenderer {

    private const val EMU_PER_PT = 12700f
    private const val TWIP_PER_PT = 20f

    // =========================================================================
    // 1. POWERPOINT (.PPTX) — FULL VISUAL SLIDE CANVAS RENDERER
    // =========================================================================

    suspend fun renderPptxToPdf(pptxFile: File, outputFile: File): Boolean {
        return runCatching {
            val entries = readZipEntries(pptxFile)
            val themeColors = parseThemeColors(entries["ppt/theme/theme1.xml"])

            // Resolve slide dimensions from ppt/presentation.xml (default 16:9 960x540pt)
            var slideW = 960f
            var slideH = 540f
            entries["ppt/presentation.xml"]?.let { presXml ->
                val p = newParser(presXml)
                var ev = p.eventType
                while (ev != XmlPullParser.END_DOCUMENT) {
                    if (ev == XmlPullParser.START_TAG && p.localName() == "sldSz") {
                        val cx = p.attr("cx")?.toLongOrNull()
                        val cy = p.attr("cy")?.toLongOrNull()
                        if (cx != null && cy != null && cx > 0 && cy > 0) {
                            slideW = (cx / EMU_PER_PT).coerceIn(360f, 1600f)
                            slideH = (cy / EMU_PER_PT).coerceIn(240f, 1200f)
                        }
                    }
                    ev = p.next()
                }
            }

            // Master slide fallback background
            val masterXml = entries.entries.firstOrNull { it.key.startsWith("ppt/slideMasters/slideMaster") && it.key.endsWith(".xml") }?.value
            val masterRels = entries.entries.firstOrNull { it.key.startsWith("ppt/slideMasters/_rels/slideMaster") && it.key.endsWith(".rels") }?.value?.let(::parseRels).orEmpty()
            val masterBg = masterXml?.let { parseSlideBackground(it, themeColors, masterRels, "ppt/slideMasters") }

            val slideKeys = entries.keys
                .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
                .sortedBy { Regex("\\d+").find(it.substringAfterLast('/'))?.value?.toIntOrNull() ?: 0 }
            if (slideKeys.isEmpty()) return false

            val pdfDoc = PdfDocument()
            try {
                val pageW = slideW.roundToInt().coerceAtLeast(360)
                val pageH = slideH.roundToInt().coerceAtLeast(240)

                slideKeys.forEachIndexed { idx, slideKey ->
                    val slideBytes = entries[slideKey] ?: return@forEachIndexed
                    val slideFileName = slideKey.substringAfterLast('/')
                    val rels = parseRels(entries["ppt/slides/_rels/$slideFileName.rels"])

                    // Resolve optional slideLayout fallback background
                    val layoutTarget = rels.values.firstOrNull { it.contains("slideLayouts/") }
                    val layoutPath = layoutTarget?.let { resolveZipPath("ppt/slides", it) }
                    val layoutRelsPath = layoutPath?.let {
                        val dir = it.substringBeforeLast('/')
                        val fn = it.substringAfterLast('/')
                        "$dir/_rels/$fn.rels"
                    }
                    val layoutRels = parseRels(layoutRelsPath?.let { entries[it] })
                    val layoutBg = layoutPath?.let { entries[it] }?.let { parseSlideBackground(it, themeColors, layoutRels, "ppt/slideLayouts") }
                    val slideBg = parseSlideBackground(slideBytes, themeColors, rels, "ppt/slides") ?: layoutBg ?: masterBg

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = pdfDoc.startPage(pageInfo)
                    val canvas = page.canvas

                    // 1. Paint slide background (solid color, linear gradient, or full-bleed background image)
                    drawFillOnRect(
                        canvas = canvas,
                        rect = RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                        fill = slideBg ?: VisualFill.Solid(Color.WHITE),
                        entries = entries,
                        cornerRadius = 0f,
                    )

                    // 2. Parse & render all visual elements in z-order (shapes, pictures, tables, groups)
                    val elements = parsePptxElements(slideBytes, themeColors, rels, "ppt/slides")
                    val isDarkBg = (slideBg as? VisualFill.Solid)?.let { isColorDark(it.color) } ?: false
                    for (el in elements) {
                        drawPptxElement(canvas, el, entries, isDarkBg)
                    }

                    pdfDoc.finishPage(page)
                }

                writePdfDocumentAtomically(pdfDoc, outputFile)
            } finally {
                runCatching { pdfDoc.close() }
            }
        }.getOrDefault(false)
    }

    // =========================================================================
    // 2. WORD (.DOCX) — RICH STYLES, COLORS, TABLES, BORDERS & INLINE IMAGES
    // =========================================================================

    suspend fun renderDocxToPdf(docxFile: File, outputFile: File): Boolean {
        return runCatching {
            val entries = readZipEntries(docxFile)
            val docXml = entries["word/document.xml"] ?: return false
            val themeColors = parseThemeColors(entries["word/theme/theme1.xml"])
            val rels = parseRels(entries["word/_rels/document.xml.rels"])
            val styles = parseDocxStyles(entries["word/styles.xml"], themeColors)
            val docModel = parseDocxDocument(docXml, themeColors, rels, styles)
            val headerText = entries.entries
                .firstOrNull { it.key.startsWith("word/header") && it.key.endsWith(".xml") }
                ?.value?.let { extractSimpleXmlText(it) }.orEmpty()
            val footerText = entries.entries
                .firstOrNull { it.key.startsWith("word/footer") && it.key.endsWith(".xml") }
                ?.value?.let { extractSimpleXmlText(it) }.orEmpty()

            val pageW = docModel.pageWidthPt.roundToInt().coerceIn(420, 900)
            val pageH = docModel.pageHeightPt.roundToInt().coerceIn(540, 1250)
            val marginL = docModel.marginLeftPt.coerceIn(32f, 110f)
            val marginR = docModel.marginRightPt.coerceIn(32f, 110f)
            val marginT = docModel.marginTopPt.coerceIn(36f, 110f)
            val marginB = docModel.marginBottomPt.coerceIn(36f, 110f)
            val usableW = (pageW - marginL - marginR).coerceAtLeast(160f)

            val pdfDoc = PdfDocument()
            try {
                var pageNum = 1
                var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                var canvas = page.canvas

                fun paintPageChrome(c: Canvas, num: Int) {
                    c.drawColor(docModel.pageBackgroundColor ?: Color.WHITE)
                    val hfPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(115, 122, 134)
                        textSize = 8.5f
                        typeface = Typeface.SANS_SERIF
                    }
                    if (headerText.isNotBlank()) {
                        c.drawText(headerText.take(90), marginL, (marginT * 0.58f).coerceAtLeast(18f), hfPaint)
                    }
                    if (footerText.isNotBlank()) {
                        c.drawText(footerText.take(90), marginL, pageH - (marginB * 0.42f).coerceAtLeast(16f), hfPaint)
                    } else {
                        val pn = "$num"
                        val w = hfPaint.measureText(pn)
                        c.drawText(pn, pageW - marginR - w, pageH - (marginB * 0.42f).coerceAtLeast(16f), hfPaint)
                    }
                }

                paintPageChrome(canvas, pageNum)
                var curY = marginT

                fun newPage() {
                    pdfDoc.finishPage(page)
                    pageNum++
                    page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    paintPageChrome(canvas, pageNum)
                    curY = marginT
                }

                for (block in docModel.blocks) {
                    when (block) {
                        is DocxBlock.PageBreak -> newPage()
                        is DocxBlock.Paragraph -> {
                            curY += block.spaceBeforePt.coerceIn(0f, 36f)
                            val indentL = block.leftIndentPt.coerceIn(0f, usableW * 0.4f)
                            val paraW = (usableW - indentL).coerceAtLeast(100f)

                            // Render styled text if non-empty
                            if (block.runs.isNotEmpty() || block.listPrefix.isNotEmpty()) {
                                val (spanned, basePaint) = buildSpannable(block.runs, block.listPrefix, defaultSizePt = block.defaultSizePt, defaultColor = block.defaultColor)
                                if (spanned.isNotEmpty()) {
                                    val padH = if (block.shadingColor != null || block.leftBorderColor != null) 8f else 0f
                                    val padV = if (block.shadingColor != null) 6f else 0f
                                    val layoutW = (paraW - padH * 2).toInt().coerceAtLeast(60)
                                    val layout = buildStaticLayout(spanned, basePaint, layoutW, block.alignment, 1.24f)
                                    val blockH = layout.height + padV * 2

                                    if (curY + blockH > pageH - marginB && curY > marginT + 8f) {
                                        newPage()
                                    }

                                    // Paragraph background shading (callout cards, colored section headers, resume banners!)
                                    block.shadingColor?.let { bg ->
                                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg; style = Paint.Style.FILL }
                                        canvas.drawRoundRect(
                                            RectF(marginL + indentL, curY, marginL + usableW, curY + blockH),
                                            4f,
                                            4f,
                                            p,
                                        )
                                    }
                                    // Left accent bar border
                                    block.leftBorderColor?.let { bCol ->
                                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; style = Paint.Style.FILL }
                                        canvas.drawRect(marginL + indentL, curY, marginL + indentL + 3.2f, curY + blockH, p)
                                    }

                                    // Paginate very long paragraphs cleanly line-by-line if taller than a single page
                                    if (blockH > pageH - marginT - marginB) {
                                        for (li in 0 until layout.lineCount) {
                                            val lh = (layout.getLineBottom(li) - layout.getLineTop(li)).toFloat().coerceAtLeast(12f)
                                            if (curY + lh > pageH - marginB) newPage()
                                            canvas.save()
                                            canvas.translate(marginL + indentL + padH, curY - layout.getLineTop(li))
                                            canvas.clipRect(0f, layout.getLineTop(li).toFloat(), layoutW.toFloat(), layout.getLineBottom(li).toFloat())
                                            layout.draw(canvas)
                                            canvas.restore()
                                            curY += lh
                                        }
                                    } else {
                                        canvas.save()
                                        canvas.translate(marginL + indentL + padH, curY + padV)
                                        layout.draw(canvas)
                                        canvas.restore()
                                        curY += blockH
                                    }

                                    // Bottom paragraph rule / divider
                                    block.bottomBorderColor?.let { bCol ->
                                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bCol; strokeWidth = 1.2f; style = Paint.Style.STROKE }
                                        canvas.drawLine(marginL + indentL, curY + 2f, marginL + usableW, curY + 2f, p)
                                        curY += 4f
                                    }
                                }
                            } else if (block.images.isEmpty()) {
                                curY += 8f
                            }

                            // Render inline/anchored embedded images right in place with exact aspect ratio!
                            for (img in block.images) {
                                val bytes = entries[img.zipPath] ?: continue
                                val bmp = decodeScaledBitmap(bytes, maxDim = 1800) ?: continue
                                try {
                                    val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                                    var drawW = (img.widthPt ?: (usableW * 0.85f)).coerceIn(36f, usableW)
                                    var drawH = img.heightPt?.takeIf { it > 10f } ?: (drawW * aspect)
                                    val maxH = (pageH - marginT - marginB) * 0.82f
                                    if (drawH > maxH) {
                                        val s = maxH / drawH
                                        drawH *= s
                                        drawW *= s
                                    }
                                    if (curY + drawH > pageH - marginB && curY > marginT + 10f) {
                                        newPage()
                                    }
                                    val leftX = when (block.alignment) {
                                        Layout.Alignment.ALIGN_CENTER -> marginL + (usableW - drawW) / 2f
                                        Layout.Alignment.ALIGN_OPPOSITE -> marginL + usableW - drawW
                                        else -> marginL + indentL
                                    }
                                    canvas.drawBitmap(bmp, null, RectF(leftX, curY + 3f, leftX + drawW, curY + 3f + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                                    curY += drawH + 8f
                                } finally {
                                    bmp.recycle()
                                }
                            }
                            curY += block.spaceAfterPt.coerceIn(2f, 24f)
                        }
                        is DocxBlock.Table -> {
                            curY += 6f
                            val colCount = maxOf(
                                block.colWidthsPt.size,
                                block.rows.maxOfOrNull { row -> row.cells.sumOf { it.gridSpan } } ?: 1,
                            ).coerceAtLeast(1)
                            val rawWidths = if (block.colWidthsPt.size == colCount && block.colWidthsPt.sum() > 1f) {
                                block.colWidthsPt
                            } else {
                                List(colCount) { usableW / colCount }
                            }
                            val scale = usableW / rawWidths.sum().coerceAtLeast(1f)
                            val colWidths = rawWidths.map { it * scale }
                            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = block.borderColor ?: Color.rgb(203, 210, 220)
                                style = Paint.Style.STROKE
                                strokeWidth = 0.75f
                            }

                            for (row in block.rows) {
                                // Measure row height across all cells
                                val cellLayouts = ArrayList<Triple<RectF, DocxTableCell, StaticLayout?>>()
                                var colIdx = 0
                                var maxRowH = 22f
                                val cellPad = 6f
                                for (cell in row.cells) {
                                    val span = cell.gridSpan.coerceAtLeast(1)
                                    var w = 0f
                                    for (s in 0 until span) {
                                        w += colWidths.getOrElse(colIdx + s) { usableW / colCount }
                                    }
                                    val x = colWidths.take(colIdx).sum()
                                    colIdx += span

                                    val (spanned, tp) = buildSpannable(cell.runs, "", defaultSizePt = 9.5f, defaultColor = Color.rgb(24, 28, 36))
                                    val layout = if (spanned.isNotEmpty()) {
                                        buildStaticLayout(spanned, tp, (w - cellPad * 2).toInt().coerceAtLeast(24), cell.alignment, 1.18f)
                                    } else null
                                    var cellH = (layout?.height?.toFloat() ?: 12f) + cellPad * 2
                                    if (cell.imageZipPath != null) cellH += 56f
                                    if (cellH > maxRowH) maxRowH = cellH
                                    cellLayouts.add(Triple(RectF(marginL + x, 0f, marginL + x + w, 0f), cell, layout))
                                }
                                maxRowH = maxRowH.coerceAtMost(pageH - marginT - marginB - 12f)
                                if (curY + maxRowH > pageH - marginB && curY > marginT + 10f) {
                                    newPage()
                                }
                                for ((box, cell, layout) in cellLayouts) {
                                    val r = RectF(box.left, curY, box.right, curY + maxRowH)
                                    cell.shadingColor?.let { fill ->
                                        canvas.drawRect(r, Paint().apply { color = fill; style = Paint.Style.FILL })
                                    }
                                    canvas.drawRect(r, borderPaint)
                                    if (layout != null) {
                                        canvas.save()
                                        canvas.clipRect(r.left + cellPad, r.top + cellPad, r.right - cellPad, r.bottom - cellPad)
                                        canvas.translate(r.left + cellPad, r.top + cellPad)
                                        layout.draw(canvas)
                                        canvas.restore()
                                    }
                                    cell.imageZipPath?.let { imgPath ->
                                        entries[imgPath]?.let { decodeScaledBitmap(it, 600) }?.let { bmp ->
                                            try {
                                                val iw = (r.width() - cellPad * 2).coerceAtMost(90f)
                                                val ih = (iw * bmp.height / bmp.width.coerceAtLeast(1)).coerceAtMost(48f)
                                                val topImg = r.bottom - ih - cellPad
                                                canvas.drawBitmap(bmp, null, RectF(r.left + cellPad, topImg, r.left + cellPad + iw, topImg + ih), Paint(Paint.FILTER_BITMAP_FLAG))
                                            } finally {
                                                bmp.recycle()
                                            }
                                        }
                                    }
                                }
                                curY += maxRowH
                            }
                            curY += 10f
                        }
                    }
                }

                pdfDoc.finishPage(page)
                writePdfDocumentAtomically(pdfDoc, outputFile)
            } finally {
                runCatching { pdfDoc.close() }
            }
        }.getOrDefault(false)
    }

    // =========================================================================
    // 3. EXCEL (.XLSX) — STYLED GRID, CELL FILLS, FONT COLORS & EMBEDDED CHARTS
    // =========================================================================

    suspend fun renderXlsxToPdf(xlsxFile: File, outputFile: File): Boolean {
        return runCatching {
            val entries = readZipEntries(xlsxFile)
            val themeColors = parseThemeColors(entries["xl/theme/theme1.xml"])
            val styles = parseXlsxStyles(entries["xl/styles.xml"], themeColors)
            val sharedStrings = parseXlsxSharedStrings(entries["xl/sharedStrings.xml"])
            val sheetNames = parseXlsxSheetNames(entries["xl/workbook.xml"])
            val sheetKeys = entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sortedBy { Regex("\\d+").find(it.substringAfterLast('/'))?.value?.toIntOrNull() ?: 0 }
            if (sheetKeys.isEmpty()) return false

            val pageW = 842 // A4 Landscape for wide spreadsheets
            val pageH = 595
            val margin = 32f
            val usableW = pageW - margin * 2

            val pdfDoc = PdfDocument()
            try {
                var pageNum = 1
                var startedAnyPage = false

                sheetKeys.forEachIndexed { sIdx, key ->
                    val sheetName = sheetNames.getOrElse(sIdx) { "Sheet ${sIdx + 1}" }
                    val rows = parseXlsxSheetRows(entries[key] ?: return@forEachIndexed, sharedStrings)
                    val maxCols = (rows.maxOfOrNull { r -> r.cells.maxOfOrNull { it.colIndex + 1 } ?: 1 } ?: 1).coerceIn(1, 14)

                    // Compute proportional column widths from actual text lengths
                    val charCounts = IntArray(maxCols) { 8 }
                    for (r in rows.take(120)) {
                        for (c in r.cells) {
                            if (c.colIndex in 0 until maxCols) {
                                charCounts[c.colIndex] = maxOf(charCounts[c.colIndex], c.value.length.coerceIn(6, 34))
                            }
                        }
                    }
                    val totalWeight = charCounts.sum().coerceAtLeast(1).toFloat()
                    val colWidths = charCounts.map { (it / totalWeight) * usableW }

                    var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum++).create())
                    startedAnyPage = true
                    var canvas = page.canvas

                    fun drawSheetHeader(c: Canvas, title: String) {
                        c.drawColor(Color.WHITE)
                        val banner = Paint().apply { color = Color.rgb(22, 101, 52); style = Paint.Style.FILL }
                        c.drawRoundRect(RectF(margin, margin, pageW - margin, margin + 28f), 6f, 6f, banner)
                        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.WHITE
                            textSize = 12f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        }
                        c.drawText(title, margin + 12f, margin + 18.5f, titlePaint)
                    }

                    drawSheetHeader(canvas, sheetName)
                    var curY = margin + 36f
                    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(218, 224, 232)
                        style = Paint.Style.STROKE
                        strokeWidth = 0.65f
                    }

                    for ((rIdx, row) in rows.withIndex()) {
                        val rowH = 21f
                        if (curY + rowH > pageH - margin) {
                            pdfDoc.finishPage(page)
                            page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum++).create())
                            canvas = page.canvas
                            drawSheetHeader(canvas, "$sheetName (cont.)")
                            curY = margin + 36f
                        }

                        var x = margin
                        val byCol = row.cells.associateBy { it.colIndex }
                        for (cIdx in 0 until maxCols) {
                            val w = colWidths[cIdx]
                            val cell = byCol[cIdx]
                            val cellStyle = cell?.styleIndex?.let { styles.getOrNull(it) }
                            val fillCol = cellStyle?.fillColor ?: when {
                                rIdx == 0 -> Color.rgb(241, 245, 249)
                                rIdx % 2 == 1 -> Color.WHITE
                                else -> Color.rgb(250, 251, 253)
                            }
                            canvas.drawRect(x, curY, x + w, curY + rowH, Paint().apply { color = fillCol; style = Paint.Style.FILL })
                            canvas.drawRect(x, curY, x + w, curY + rowH, gridPaint)

                            if (cell != null && cell.value.isNotEmpty()) {
                                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = cellStyle?.textColor ?: Color.rgb(20, 24, 31)
                                    textSize = (cellStyle?.fontSizePt ?: 9f).coerceIn(7.5f, 13f)
                                    typeface = when {
                                        cellStyle?.bold == true || rIdx == 0 -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                                        cellStyle?.italic == true -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                                        else -> Typeface.SANS_SERIF
                                    }
                                }
                                val isNum = cell.value.replace(",", "").replace("$", "").replace("%", "").toDoubleOrNull() != null
                                val align = if (isNum) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                                val layout = buildStaticLayout(cell.value, tp, (w - 8f).toInt().coerceAtLeast(16), align, 1.0f)
                                canvas.save()
                                canvas.clipRect(x + 4f, curY + 2f, x + w - 4f, curY + rowH - 2f)
                                canvas.translate(x + 4f, curY + 4f)
                                layout.draw(canvas)
                                canvas.restore()
                            }
                            x += w
                        }
                        curY += rowH
                    }

                    // Render any embedded chart/media images on the last sheet
                    if (sIdx == sheetKeys.lastIndex) {
                        val mediaImages = entries.entries.filter { it.key.startsWith("xl/media/") }
                        for ((_, imgBytes) in mediaImages) {
                            val bmp = decodeScaledBitmap(imgBytes, 1400) ?: continue
                            try {
                                val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                                val drawW = usableW.coerceAtMost(460f)
                                val drawH = (drawW * aspect).coerceAtMost(pageH - margin * 2 - 60f)
                                if (curY + drawH + 12f > pageH - margin) {
                                    pdfDoc.finishPage(page)
                                    page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum++).create())
                                    canvas = page.canvas
                                    drawSheetHeader(canvas, "$sheetName — Visuals")
                                    curY = margin + 38f
                                }
                                canvas.drawBitmap(bmp, null, RectF(margin, curY + 8f, margin + drawW, curY + 8f + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                                curY += drawH + 16f
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }

                    pdfDoc.finishPage(page)
                }

                if (!startedAnyPage) return false
                writePdfDocumentAtomically(pdfDoc, outputFile)
            } finally {
                runCatching { pdfDoc.close() }
            }
        }.getOrDefault(false)
    }

    // =========================================================================
    // 4. HTML (.HTML / .HTM) — RICH COLORED TYPOGRAPHY + DATA-URI IMAGES
    // =========================================================================

    suspend fun renderHtmlToPdf(title: String, html: String, outputFile: File): Boolean {
        return runCatching {
            val pageW = 595
            val pageH = 842
            val margin = 44f
            val usableW = (pageW - margin * 2).toInt()

            // Extract embedded base64 images if present
            val imgRegex = Regex("(?is)<img[^>]+src=[\"']data:image/[^;]+;base64,([^\"']+)[\"'][^>]*>")
            val embeddedImgs = imgRegex.findAll(html).mapNotNull { m ->
                runCatching { Base64.decode(m.groupValues[1], Base64.DEFAULT) }.getOrNull()
            }.toList()

            val cleanedHtml = html
                .replace(Regex("(?is)<script.*?</script>"), "")
                .replace(Regex("(?is)<style.*?</style>"), "")
                .replace(imgRegex, "<p>[Embedded Graphic]</p>")
            val spanned: Spanned = Html.fromHtml(cleanedHtml, Html.FROM_HTML_MODE_LEGACY)

            val pdfDoc = PdfDocument()
            try {
                var pageNum = 1
                var page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                var canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                var curY = margin

                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                    color = Color.rgb(22, 25, 31)
                    textSize = 11.5f
                    typeface = Typeface.SANS_SERIF
                }
                val htmlContent: CharSequence = if (spanned.isEmpty()) title else spanned
                val layout = buildStaticLayout(htmlContent, tp, usableW, Layout.Alignment.ALIGN_NORMAL, 1.32f)
                for (li in 0 until layout.lineCount) {
                    val lh = (layout.getLineBottom(li) - layout.getLineTop(li)).toFloat().coerceAtLeast(13f)
                    if (curY + lh > pageH - margin) {
                        pdfDoc.finishPage(page)
                        pageNum++
                        page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                        canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        curY = margin
                    }
                    canvas.save()
                    canvas.translate(margin, curY - layout.getLineTop(li))
                    canvas.clipRect(0f, layout.getLineTop(li).toFloat(), usableW.toFloat(), layout.getLineBottom(li).toFloat())
                    layout.draw(canvas)
                    canvas.restore()
                    curY += lh
                }

                for (imgBytes in embeddedImgs) {
                    val bmp = decodeScaledBitmap(imgBytes, 1600) ?: continue
                    try {
                        val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                        val drawW = usableW.toFloat()
                        val drawH = (drawW * aspect).coerceAtMost(pageH - margin * 2 - 24f)
                        if (curY + drawH > pageH - margin) {
                            pdfDoc.finishPage(page)
                            pageNum++
                            page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                            canvas = page.canvas
                            canvas.drawColor(Color.WHITE)
                            curY = margin
                        }
                        canvas.drawBitmap(bmp, null, RectF(margin, curY + 6f, margin + drawW, curY + 6f + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
                        curY += drawH + 14f
                    } finally {
                        bmp.recycle()
                    }
                }

                pdfDoc.finishPage(page)
                writePdfDocumentAtomically(pdfDoc, outputFile)
            } finally {
                runCatching { pdfDoc.close() }
            }
        }.getOrDefault(false)
    }

    // =========================================================================
    // INTERNAL MODELS & VISUAL DRAWING HELPERS
    // =========================================================================

    private sealed class VisualFill {
        data class Solid(val color: Int) : VisualFill()
        data class Gradient(val colors: IntArray, val positions: FloatArray, val angleDeg: Float) : VisualFill()
        data class Image(val zipPath: String) : VisualFill()
    }

    private data class StyledRun(
        val text: String,
        val fontSizePt: Float? = null,
        val color: Int? = null,
        val bgColor: Int? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
        val mono: Boolean = false,
        val serif: Boolean = false,
    )

    private data class StyledParagraph(
        val runs: List<StyledRun>,
        val alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        val bullet: String = "",
        val spaceBeforePt: Float = 0f,
        val spaceAfterPt: Float = 4f,
    )

    private sealed class PptxElement {
        data class Shape(
            val rect: RectF,
            val prstGeom: String,
            val fill: VisualFill?,
            val strokeColor: Int?,
            val strokeWidthPt: Float,
            val paragraphs: List<StyledParagraph>,
            val verticalCenter: Boolean,
        ) : PptxElement()

        data class Picture(
            val rect: RectF,
            val zipPath: String,
        ) : PptxElement()

        data class Table(
            val rect: RectF,
            val colWidthsPt: List<Float>,
            val rows: List<List<PptxTableCell>>,
        ) : PptxElement()
    }

    private data class PptxTableCell(
        val paragraphs: List<StyledParagraph>,
        val fillColor: Int?,
    )

    private data class DocxStyleDef(
        val fontSizePt: Float? = null,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val color: Int? = null,
        val shadingColor: Int? = null,
        val spaceBeforePt: Float = 0f,
        val spaceAfterPt: Float = 4f,
    )

    private data class DocxInlineImage(
        val zipPath: String,
        val widthPt: Float?,
        val heightPt: Float?,
    )

    private data class DocxTableCell(
        val runs: List<StyledRun>,
        val alignment: Layout.Alignment,
        val shadingColor: Int?,
        val gridSpan: Int,
        val imageZipPath: String?,
    )

    private data class DocxTableRow(val cells: List<DocxTableCell>)

    private sealed class DocxBlock {
        data object PageBreak : DocxBlock()
        data class Paragraph(
            val runs: List<StyledRun>,
            val images: List<DocxInlineImage>,
            val alignment: Layout.Alignment,
            val listPrefix: String,
            val shadingColor: Int?,
            val leftBorderColor: Int?,
            val bottomBorderColor: Int?,
            val leftIndentPt: Float,
            val spaceBeforePt: Float,
            val spaceAfterPt: Float,
            val defaultSizePt: Float,
            val defaultColor: Int,
        ) : DocxBlock()

        data class Table(
            val colWidthsPt: List<Float>,
            val rows: List<DocxTableRow>,
            val borderColor: Int?,
        ) : DocxBlock()
    }

    private data class DocxDocumentModel(
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val marginLeftPt: Float,
        val marginRightPt: Float,
        val marginTopPt: Float,
        val marginBottomPt: Float,
        val pageBackgroundColor: Int?,
        val blocks: List<DocxBlock>,
    )

    private data class XlsxCellStyle(
        val fillColor: Int? = null,
        val textColor: Int? = null,
        val fontSizePt: Float = 9.5f,
        val bold: Boolean = false,
        val italic: Boolean = false,
    )

    private data class XlsxCell(val colIndex: Int, val value: String, val styleIndex: Int?)
    private data class XlsxRow(val cells: List<XlsxCell>)

    private suspend fun writePdfDocumentAtomically(pdfDoc: PdfDocument, outputFile: File): Boolean {
        val baos = ByteArrayOutputStream()
        pdfDoc.writeTo(baos)
        val bytes = baos.toByteArray()
        if (bytes.size < 64) return false
        val head = String(bytes, 0, 5, Charsets.US_ASCII)
        if (head != "%PDF-") return false
        AtomicPdfWriter.writeBytesAtomically(bytes, outputFile)
        return outputFile.exists() && outputFile.length() >= 64L
    }

    private fun drawFillOnRect(
        canvas: Canvas,
        rect: RectF,
        fill: VisualFill,
        entries: Map<String, ByteArray>,
        cornerRadius: Float,
        isEllipse: Boolean = false,
    ) {
        when (fill) {
            is VisualFill.Solid -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill.color; style = Paint.Style.FILL }
                when {
                    isEllipse -> canvas.drawOval(rect, p)
                    cornerRadius > 0.5f -> canvas.drawRoundRect(rect, cornerRadius, cornerRadius, p)
                    else -> canvas.drawRect(rect, p)
                }
            }
            is VisualFill.Gradient -> {
                if (fill.colors.size >= 2) {
                    val rad = Math.toRadians(fill.angleDeg.toDouble())
                    val dx = cos(rad).toFloat() * rect.width() / 2f
                    val dy = sin(rad).toFloat() * rect.height() / 2f
                    val cx = rect.centerX()
                    val cy = rect.centerY()
                    val shader = LinearGradient(
                        cx - dx, cy - dy, cx + dx, cy + dy,
                        fill.colors,
                        fill.positions,
                        Shader.TileMode.CLAMP,
                    )
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader; style = Paint.Style.FILL }
                    when {
                        isEllipse -> canvas.drawOval(rect, p)
                        cornerRadius > 0.5f -> canvas.drawRoundRect(rect, cornerRadius, cornerRadius, p)
                        else -> canvas.drawRect(rect, p)
                    }
                }
            }
            is VisualFill.Image -> {
                val bytes = entries[fill.zipPath] ?: return
                val bmp = decodeScaledBitmap(bytes, 1800) ?: return
                try {
                    canvas.save()
                    if (isEllipse) {
                        val path = Path().apply { addOval(rect, Path.Direction.CW) }
                        canvas.clipPath(path)
                    } else if (cornerRadius > 0.5f) {
                        val path = Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) }
                        canvas.clipPath(path)
                    }
                    canvas.drawBitmap(bmp, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
                    canvas.restore()
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    private fun drawPptxElement(canvas: Canvas, el: PptxElement, entries: Map<String, ByteArray>, darkSlideBg: Boolean) {
        when (el) {
            is PptxElement.Picture -> {
                val bytes = entries[el.zipPath] ?: return
                val bmp = decodeScaledBitmap(bytes, 1800) ?: return
                try {
                    canvas.drawBitmap(bmp, null, el.rect, Paint(Paint.FILTER_BITMAP_FLAG))
                } finally {
                    bmp.recycle()
                }
            }
            is PptxElement.Shape -> {
                if (el.rect.width() <= 1f && el.rect.height() <= 1f) return
                val isEllipse = el.prstGeom.equals("ellipse", true) || el.prstGeom.equals("oval", true)
                val isLine = el.prstGeom.equals("line", true) || el.prstGeom.startsWith("straightConnector", true)
                val corner = if (el.prstGeom.contains("round", true)) (minOf(el.rect.width(), el.rect.height()) * 0.14f).coerceAtMost(20f) else 0f

                if (isLine) {
                    el.strokeColor?.let { col ->
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = col
                            strokeWidth = el.strokeWidthPt.coerceAtLeast(1f)
                            style = Paint.Style.STROKE
                        }
                        canvas.drawLine(el.rect.left, el.rect.top, el.rect.right, el.rect.bottom, p)
                    }
                    return
                }

                el.fill?.let { fill ->
                    drawFillOnRect(canvas, el.rect, fill, entries, corner, isEllipse)
                }
                el.strokeColor?.let { col ->
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = col
                        strokeWidth = el.strokeWidthPt.coerceIn(0.6f, 6f)
                        style = Paint.Style.STROKE
                    }
                    when {
                        isEllipse -> canvas.drawOval(el.rect, p)
                        corner > 0.5f -> canvas.drawRoundRect(el.rect, corner, corner, p)
                        else -> canvas.drawRect(el.rect, p)
                    }
                }

                if (el.paragraphs.isNotEmpty()) {
                    val shapeIsDark = (el.fill as? VisualFill.Solid)?.let { isColorDark(it.color) } ?: darkSlideBg
                    val fallbackTextColor = if (shapeIsDark) Color.WHITE else Color.rgb(24, 28, 36)
                    val padH = 8f
                    val padV = 6f
                    val availW = (el.rect.width() - padH * 2).toInt().coerceAtLeast(24)

                    val layouts = el.paragraphs.mapNotNull { para ->
                        val (spanned, tp) = buildSpannable(para.runs, para.bullet, defaultSizePt = 16f, defaultColor = fallbackTextColor)
                        if (spanned.isEmpty()) null else Triple(para, buildStaticLayout(spanned, tp, availW, para.alignment, 1.18f), para.spaceAfterPt)
                    }
                    val totalTextH = layouts.sumOf { (it.second.height + it.third).toDouble() }.toFloat()
                    var y = if (el.verticalCenter && totalTextH < el.rect.height() - padV * 2) {
                        el.rect.top + (el.rect.height() - totalTextH) / 2f
                    } else {
                        el.rect.top + padV
                    }

                    canvas.save()
                    canvas.clipRect(el.rect)
                    for ((_, layout, spaceAfter) in layouts) {
                        canvas.save()
                        canvas.translate(el.rect.left + padH, y)
                        layout.draw(canvas)
                        canvas.restore()
                        y += layout.height + spaceAfter
                    }
                    canvas.restore()
                }
            }
            is PptxElement.Table -> {
                if (el.rows.isEmpty()) return
                val colCount = maxOf(el.colWidthsPt.size, el.rows.maxOf { it.size }).coerceAtLeast(1)
                val rawW = if (el.colWidthsPt.size == colCount && el.colWidthsPt.sum() > 1f) el.colWidthsPt else List(colCount) { el.rect.width() / colCount }
                val scaleW = el.rect.width() / rawW.sum().coerceAtLeast(1f)
                val widths = rawW.map { it * scaleW }
                val rowH = (el.rect.height() / el.rows.size.coerceAtLeast(1)).coerceAtLeast(22f)
                val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(185, 194, 208); style = Paint.Style.STROKE; strokeWidth = 0.8f }

                var y = el.rect.top
                for (row in el.rows) {
                    var x = el.rect.left
                    for (ci in 0 until colCount) {
                        val w = widths[ci]
                        val cell = row.getOrNull(ci)
                        val r = RectF(x, y, x + w, y + rowH)
                        cell?.fillColor?.let { fill ->
                            canvas.drawRect(r, Paint().apply { color = fill; style = Paint.Style.FILL })
                        }
                        canvas.drawRect(r, borderP)
                        if (cell != null && cell.paragraphs.isNotEmpty()) {
                            val darkCell = cell.fillColor?.let(::isColorDark) ?: false
                            val defCol = if (darkCell) Color.WHITE else Color.rgb(24, 28, 36)
                            val allRuns = cell.paragraphs.flatMapIndexed { pi, p ->
                                if (pi == 0) p.runs else listOf(StyledRun("\n")) + p.runs
                            }
                            val (spanned, tp) = buildSpannable(allRuns, "", defaultSizePt = 11f, defaultColor = defCol)
                            if (spanned.isNotEmpty()) {
                                val layout = buildStaticLayout(spanned, tp, (w - 10f).toInt().coerceAtLeast(16), cell.paragraphs.first().alignment, 1.15f)
                                canvas.save()
                                canvas.clipRect(r.left + 5f, r.top + 3f, r.right - 5f, r.bottom - 3f)
                                canvas.translate(r.left + 5f, r.top + 4f)
                                layout.draw(canvas)
                                canvas.restore()
                            }
                        }
                        x += w
                    }
                    y += rowH
                }
            }
        }
    }

    private fun buildSpannable(
        runs: List<StyledRun>,
        prefix: String,
        defaultSizePt: Float,
        defaultColor: Int,
    ): Pair<SpannableStringBuilder, TextPaint> {
        val basePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = defaultColor
            textSize = defaultSizePt
            typeface = Typeface.SANS_SERIF
        }
        val sb = SpannableStringBuilder()
        if (prefix.isNotEmpty()) {
            sb.append(prefix)
        }
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val start = sb.length
            sb.append(run.text)
            val end = sb.length
            run.color?.let { sb.setSpan(ForegroundColorSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            run.bgColor?.let { sb.setSpan(BackgroundColorSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
            run.fontSizePt?.let { sz ->
                sb.setSpan(AbsoluteSizeSpan(sz.coerceIn(6f, 96f).roundToInt(), false), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val styleFlag = when {
                run.bold && run.italic -> Typeface.BOLD_ITALIC
                run.bold -> Typeface.BOLD
                run.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (styleFlag != Typeface.NORMAL) {
                sb.setSpan(StyleSpan(styleFlag), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (run.underline) sb.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.strike) sb.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.mono) sb.setSpan(TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            else if (run.serif) sb.setSpan(TypefaceSpan("serif"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb to basePaint
    }

    private fun buildStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        widthPx: Int,
        alignment: Layout.Alignment,
        lineMult: Float,
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(16))
        .setAlignment(alignment)
        .setLineSpacing(0f, lineMult)
        .setIncludePad(false)
        .build()

    // =========================================================================
    // OOXML PARSERS (THEME COLORS, RELS, PPTX, DOCX, XLSX)
    // =========================================================================

    internal fun parseThemeColors(themeXml: ByteArray?): Map<String, Int> {
        val map = mutableMapOf(
            "dk1" to 0xFF111318.toInt(),
            "tx1" to 0xFF111318.toInt(),
            "lt1" to 0xFFFFFFFF.toInt(),
            "bg1" to 0xFFFFFFFF.toInt(),
            "dk2" to 0xFF1F4E79.toInt(),
            "tx2" to 0xFF1F4E79.toInt(),
            "lt2" to 0xFFEEF2F7.toInt(),
            "bg2" to 0xFFEEF2F7.toInt(),
            "accent1" to 0xFF2F5597.toInt(),
            "accent2" to 0xFFED7D31.toInt(),
            "accent3" to 0xFFA5A5A5.toInt(),
            "accent4" to 0xFFFFC000.toInt(),
            "accent5" to 0xFF5B9BD5.toInt(),
            "accent6" to 0xFF70AD47.toInt(),
            "hlink" to 0xFF0563C1.toInt(),
            "folHlink" to 0xFF954F72.toInt(),
        )
        if (themeXml == null) return map
        runCatching {
            val p = newParser(themeXml)
            var ev = p.eventType
            var currentSlot: String? = null
            val slots = setOf("dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        val name = p.localName()
                        if (name in slots) currentSlot = name
                        else if (currentSlot != null && (name == "srgbClr" || name == "sysClr")) {
                            val hex = p.attr("val")?.takeIf { it.length == 6 } ?: p.attr("lastClr")
                            parseHexColor(hex)?.let { col ->
                                map[currentSlot!!] = col
                                if (currentSlot == "dk1") map["tx1"] = col
                                if (currentSlot == "lt1") map["bg1"] = col
                                if (currentSlot == "dk2") map["tx2"] = col
                                if (currentSlot == "lt2") map["bg2"] = col
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.localName() == currentSlot) currentSlot = null
                    }
                }
                ev = p.next()
            }
        }
        return map
    }

    private fun parseSlideBackground(
        xmlBytes: ByteArray,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        baseDir: String,
    ): VisualFill? {
        val p = newParser(xmlBytes)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.localName() == "bg") {
                val bgDepth = p.depth
                ev = p.next()
                while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == bgDepth)) {
                    if (ev == XmlPullParser.START_TAG) {
                        when (p.localName()) {
                            "solidFill" -> return parseSolidFill(p, themeColors)
                            "gradFill" -> return parseGradFill(p, themeColors)
                            "blipFill" -> return parseBlipFill(p, rels, baseDir)
                            "bgRef" -> {
                                val refCol = parseColorChildren(p, themeColors)
                                if (refCol != null) return VisualFill.Solid(refCol)
                            }
                        }
                    }
                    ev = p.next()
                }
                return null
            }
            ev = p.next()
        }
        return null
    }

    private fun parsePptxElements(
        slideXml: ByteArray,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        baseDir: String,
    ): List<PptxElement> {
        val out = mutableListOf<PptxElement>()
        val p = newParser(slideXml)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "sp" -> parsePptxShape(p, themeColors, rels, baseDir)?.let(out::add)
                    "pic" -> parsePptxPicture(p, rels, baseDir)?.let(out::add)
                    "graphicFrame" -> parsePptxGraphicFrameTable(p, themeColors)?.let(out::add)
                    "grpSp" -> parsePptxGroup(p, themeColors, rels, baseDir, out)
                }
            }
            ev = p.next()
        }
        return out
    }

    private fun parsePptxGroup(
        p: XmlPullParser,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        baseDir: String,
        out: MutableList<PptxElement>,
    ) {
        val groupDepth = p.depth
        var grpOffX = 0f; var grpOffY = 0f; var grpExtW = 0f; var grpExtH = 0f
        var chOffX = 0f; var chOffY = 0f; var chExtW = 0f; var chExtH = 0f
        val children = mutableListOf<PptxElement>()

        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == groupDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "grpSpPr" -> {
                        val d = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == d)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "off" -> { grpOffX = emuToPt(p.attr("x")); grpOffY = emuToPt(p.attr("y")) }
                                    "ext" -> { grpExtW = emuToPt(p.attr("cx")); grpExtH = emuToPt(p.attr("cy")) }
                                    "chOff" -> { chOffX = emuToPt(p.attr("x")); chOffY = emuToPt(p.attr("y")) }
                                    "chExt" -> { chExtW = emuToPt(p.attr("cx")); chExtH = emuToPt(p.attr("cy")) }
                                }
                            }
                            e2 = p.next()
                        }
                    }
                    "sp" -> parsePptxShape(p, themeColors, rels, baseDir)?.let(children::add)
                    "pic" -> parsePptxPicture(p, rels, baseDir)?.let(children::add)
                    "graphicFrame" -> parsePptxGraphicFrameTable(p, themeColors)?.let(children::add)
                    "grpSp" -> parsePptxGroup(p, themeColors, rels, baseDir, children)
                }
            }
            ev = p.next()
        }

        val sx = if (chExtW > 1f && grpExtW > 1f) grpExtW / chExtW else 1f
        val sy = if (chExtH > 1f && grpExtH > 1f) grpExtH / chExtH else 1f
        fun mapRect(r: RectF): RectF {
            if (grpExtW <= 1f || chExtW <= 1f) return r
            val nl = grpOffX + (r.left - chOffX) * sx
            val nt = grpOffY + (r.top - chOffY) * sy
            return RectF(nl, nt, nl + r.width() * sx, nt + r.height() * sy)
        }

        for (c in children) {
            out.add(
                when (c) {
                    is PptxElement.Shape -> c.copy(rect = mapRect(c.rect))
                    is PptxElement.Picture -> c.copy(rect = mapRect(c.rect))
                    is PptxElement.Table -> c.copy(rect = mapRect(c.rect))
                }
            )
        }
    }

    private fun parsePptxShape(
        p: XmlPullParser,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        baseDir: String,
    ): PptxElement.Shape? {
        val spDepth = p.depth
        var rect: RectF? = null
        var geom = "rect"
        var fill: VisualFill? = null
        var hasNoFill = false
        var strokeColor: Int? = null
        var strokeWidthPt = 1f
        var verticalCenter = false
        var phType = ""
        val paragraphs = mutableListOf<StyledParagraph>()

        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == spDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "ph" -> phType = p.attr("type").orEmpty()
                    "spPr" -> {
                        val d = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == d)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "xfrm" -> rect = parseXfrmRect(p)
                                    "prstGeom" -> geom = p.attr("prst") ?: "rect"
                                    "noFill" -> hasNoFill = true
                                    "solidFill" -> fill = parseSolidFill(p, themeColors)
                                    "gradFill" -> fill = parseGradFill(p, themeColors)
                                    "blipFill" -> fill = parseBlipFill(p, rels, baseDir)
                                    "ln" -> {
                                        strokeWidthPt = (p.attr("w")?.toLongOrNull()?.let { it / EMU_PER_PT } ?: 1f).coerceIn(0.6f, 6f)
                                        val ld = p.depth
                                        var e3 = p.next()
                                        while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == ld)) {
                                            if (e3 == XmlPullParser.START_TAG && p.localName() == "solidFill") {
                                                strokeColor = (parseSolidFill(p, themeColors) as? VisualFill.Solid)?.color
                                            }
                                            e3 = p.next()
                                        }
                                    }
                                }
                            }
                            e2 = p.next()
                        }
                    }
                    "style" -> {
                        val d = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == d)) {
                            if (e2 == XmlPullParser.START_TAG && p.localName() == "fillRef" && fill == null && !hasNoFill) {
                                val idx = p.attr("idx")?.toIntOrNull() ?: 0
                                if (idx > 0) parseColorChildren(p, themeColors)?.let { fill = VisualFill.Solid(it) }
                            }
                            e2 = p.next()
                        }
                    }
                    "txBody" -> {
                        val defaultPt = when {
                            phType.contains("title", true) -> 32f
                            phType.contains("subTitle", true) -> 20f
                            else -> 16f
                        }
                        val defaultBold = phType.contains("title", true) && !phType.contains("subTitle", true)
                        val bodyRes = parseDrawingTxBody(p, themeColors, defaultPt, defaultBold)
                        verticalCenter = bodyRes.first
                        paragraphs.addAll(bodyRes.second)
                    }
                }
            }
            ev = p.next()
        }

        // Sensible fallback placement for master-inherited title/body placeholders with omitted xfrm
        val finalRect = rect ?: when {
            paragraphs.isEmpty() -> return null
            phType.contains("title", true) && !phType.contains("subTitle", true) -> RectF(56f, 44f, 904f, 136f)
            phType.contains("subTitle", true) -> RectF(56f, 150f, 904f, 230f)
            else -> RectF(56f, 148f, 904f, 486f)
        }
        return PptxElement.Shape(
            rect = finalRect,
            prstGeom = geom,
            fill = if (hasNoFill) null else fill,
            strokeColor = strokeColor,
            strokeWidthPt = strokeWidthPt,
            paragraphs = paragraphs,
            verticalCenter = verticalCenter,
        )
    }

    private fun parsePptxPicture(p: XmlPullParser, rels: Map<String, String>, baseDir: String): PptxElement.Picture? {
        val picDepth = p.depth
        var rect: RectF? = null
        var zipPath: String? = null
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == picDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "blip" -> {
                        val rId = p.attr("embed") ?: p.attr("r:embed")
                        val target = rId?.let { rels[it] }
                        if (target != null) zipPath = resolveZipPath(baseDir, target)
                    }
                    "xfrm" -> rect = parseXfrmRect(p)
                }
            }
            ev = p.next()
        }
        if (rect == null || zipPath == null) return null
        return PptxElement.Picture(rect, zipPath)
    }

    private fun parsePptxGraphicFrameTable(p: XmlPullParser, themeColors: Map<String, Int>): PptxElement.Table? {
        val gfDepth = p.depth
        var rect: RectF? = null
        val colWidths = mutableListOf<Float>()
        val rows = mutableListOf<List<PptxTableCell>>()
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == gfDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "xfrm" -> rect = parseXfrmRect(p)
                    "gridCol" -> colWidths.add(emuToPt(p.attr("w")).coerceAtLeast(24f))
                    "tr" -> {
                        val rowDepth = p.depth
                        val cells = mutableListOf<PptxTableCell>()
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == rowDepth)) {
                            if (e2 == XmlPullParser.START_TAG && p.localName() == "tc") {
                                val tcDepth = p.depth
                                val paras = mutableListOf<StyledParagraph>()
                                var cellFill: Int? = null
                                var e3 = p.next()
                                while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == tcDepth)) {
                                    if (e3 == XmlPullParser.START_TAG) {
                                        when (p.localName()) {
                                            "txBody" -> paras.addAll(parseDrawingTxBody(p, themeColors, 11f, false).second)
                                            "tcPr" -> {
                                                val prd = p.depth
                                                var e4 = p.next()
                                                while (e4 != XmlPullParser.END_DOCUMENT && !(e4 == XmlPullParser.END_TAG && p.depth == prd)) {
                                                    if (e4 == XmlPullParser.START_TAG && p.localName() == "solidFill") {
                                                        cellFill = (parseSolidFill(p, themeColors) as? VisualFill.Solid)?.color
                                                    }
                                                    e4 = p.next()
                                                }
                                            }
                                        }
                                    }
                                    e3 = p.next()
                                }
                                cells.add(PptxTableCell(paras, cellFill))
                            }
                            e2 = p.next()
                        }
                        if (cells.isNotEmpty()) rows.add(cells)
                    }
                }
            }
            ev = p.next()
        }
        if (rect == null || rows.isEmpty()) return null
        return PptxElement.Table(rect, colWidths, rows)
    }

    private fun parseDrawingTxBody(
        p: XmlPullParser,
        themeColors: Map<String, Int>,
        defaultSizePt: Float,
        defaultBold: Boolean,
    ): Pair<Boolean, List<StyledParagraph>> {
        val bodyDepth = p.depth
        var vCenter = false
        val paragraphs = mutableListOf<StyledParagraph>()
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == bodyDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "bodyPr" -> {
                        val anchor = p.attr("anchor")
                        vCenter = anchor == "ctr"
                    }
                    "p" -> {
                        val pDepth = p.depth
                        var align = Layout.Alignment.ALIGN_NORMAL
                        var bullet = ""
                        val runs = mutableListOf<StyledRun>()
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == pDepth)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "pPr" -> {
                                        align = when (p.attr("algn")) {
                                            "ctr" -> Layout.Alignment.ALIGN_CENTER
                                            "r" -> Layout.Alignment.ALIGN_OPPOSITE
                                            else -> Layout.Alignment.ALIGN_NORMAL
                                        }
                                        val pPrDepth = p.depth
                                        var e3 = p.next()
                                        while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == pPrDepth)) {
                                            if (e3 == XmlPullParser.START_TAG) {
                                                when (p.localName()) {
                                                    "buChar" -> bullet = "${p.attr("char") ?: "•"}  "
                                                    "buAutoNum" -> bullet = "•  "
                                                    "buNone" -> bullet = ""
                                                }
                                            }
                                            e3 = p.next()
                                        }
                                    }
                                    "r" -> {
                                        val rDepth = p.depth
                                        var sz: Float? = defaultSizePt
                                        var bold = defaultBold
                                        var italic = false
                                        var underline = false
                                        var strike = false
                                        var col: Int? = null
                                        var txt = ""
                                        var e3 = p.next()
                                        while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == rDepth)) {
                                            if (e3 == XmlPullParser.START_TAG) {
                                                when (p.localName()) {
                                                    "rPr" -> {
                                                        p.attr("sz")?.toFloatOrNull()?.let { sz = (it / 100f).coerceIn(7f, 84f) }
                                                        p.attr("b")?.let { bold = it == "1" || it.equals("true", true) }
                                                        p.attr("i")?.let { italic = it == "1" || it.equals("true", true) }
                                                        p.attr("u")?.let { underline = it != "none" }
                                                        p.attr("strike")?.let { strike = it != "noStrike" }
                                                        val rPrD = p.depth
                                                        var e4 = p.next()
                                                        while (e4 != XmlPullParser.END_DOCUMENT && !(e4 == XmlPullParser.END_TAG && p.depth == rPrD)) {
                                                            if (e4 == XmlPullParser.START_TAG && p.localName() == "solidFill") {
                                                                col = (parseSolidFill(p, themeColors) as? VisualFill.Solid)?.color
                                                            }
                                                            e4 = p.next()
                                                        }
                                                    }
                                                    "t" -> txt += p.nextText()
                                                }
                                            }
                                            e3 = p.next()
                                        }
                                        if (txt.isNotEmpty()) {
                                            runs.add(StyledRun(txt, sz, col, null, bold, italic, underline, strike))
                                        }
                                    }
                                    "br" -> runs.add(StyledRun("\n", defaultSizePt))
                                }
                            }
                            e2 = p.next()
                        }
                        if (runs.isNotEmpty()) {
                            paragraphs.add(StyledParagraph(runs, align, bullet))
                        }
                    }
                }
            }
            ev = p.next()
        }
        return vCenter to paragraphs
    }

    private fun parseDocxStyles(stylesXml: ByteArray?, themeColors: Map<String, Int>): Map<String, DocxStyleDef> {
        val map = mutableMapOf<String, DocxStyleDef>()
        if (stylesXml == null) return map
        runCatching {
            val p = newParser(stylesXml)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.localName() == "style") {
                    val styleId = p.attr("styleId")
                    val d = p.depth
                    var sz: Float? = null
                    var bold = false
                    var italic = false
                    var col: Int? = null
                    var shd: Int? = null
                    var before = 0f
                    var after = 4f
                    var e2 = p.next()
                    while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == d)) {
                        if (e2 == XmlPullParser.START_TAG) {
                            when (p.localName()) {
                                "sz" -> p.attr("val")?.toFloatOrNull()?.let { sz = it / 2f }
                                "b" -> bold = p.attr("val") != "0" && !p.attr("val").equals("false", true)
                                "i" -> italic = p.attr("val") != "0" && !p.attr("val").equals("false", true)
                                "color" -> col = resolveWordColor(p, themeColors)
                                "shd" -> parseHexColor(p.attr("fill"))?.let { shd = it }
                                "spacing" -> {
                                    p.attr("before")?.toFloatOrNull()?.let { before = it / TWIP_PER_PT }
                                    p.attr("after")?.toFloatOrNull()?.let { after = it / TWIP_PER_PT }
                                }
                            }
                        }
                        e2 = p.next()
                    }
                    if (!styleId.isNullOrBlank()) {
                        map[styleId] = DocxStyleDef(sz, bold, italic, col, shd, before, after)
                    }
                }
                ev = p.next()
            }
        }
        return map
    }

    private fun parseDocxDocument(
        docXml: ByteArray,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        styles: Map<String, DocxStyleDef>,
    ): DocxDocumentModel {
        var pageW = 595f; var pageH = 842f
        var mL = 54f; var mR = 54f; var mT = 54f; var mB = 54f
        var pageBg: Int? = null
        val blocks = mutableListOf<DocxBlock>()

        val p = newParser(docXml)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "background" -> pageBg = parseHexColor(p.attr("color"))
                    "body" -> {
                        val bodyDepth = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == bodyDepth)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "p" -> {
                                        val (hasBreak, para) = parseDocxParagraph(p, themeColors, rels, styles)
                                        if (hasBreak) blocks.add(DocxBlock.PageBreak)
                                        blocks.add(para)
                                    }
                                    "tbl" -> blocks.add(parseDocxTable(p, themeColors, rels, styles))
                                    "sectPr" -> {
                                        val sd = p.depth
                                        var e3 = p.next()
                                        while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == sd)) {
                                            if (e3 == XmlPullParser.START_TAG) {
                                                when (p.localName()) {
                                                    "pgSz" -> {
                                                        p.attr("w")?.toFloatOrNull()?.let { pageW = it / TWIP_PER_PT }
                                                        p.attr("h")?.toFloatOrNull()?.let { pageH = it / TWIP_PER_PT }
                                                    }
                                                    "pgMar" -> {
                                                        p.attr("left")?.toFloatOrNull()?.let { mL = it / TWIP_PER_PT }
                                                        p.attr("right")?.toFloatOrNull()?.let { mR = it / TWIP_PER_PT }
                                                        p.attr("top")?.toFloatOrNull()?.let { mT = it / TWIP_PER_PT }
                                                        p.attr("bottom")?.toFloatOrNull()?.let { mB = it / TWIP_PER_PT }
                                                    }
                                                }
                                            }
                                            e3 = p.next()
                                        }
                                    }
                                }
                            }
                            e2 = p.next()
                        }
                    }
                }
            }
            ev = p.next()
        }
        return DocxDocumentModel(pageW, pageH, mL, mR, mT, mB, pageBg, blocks)
    }

    private fun parseDocxParagraph(
        p: XmlPullParser,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        styles: Map<String, DocxStyleDef>,
    ): Pair<Boolean, DocxBlock.Paragraph> {
        val pDepth = p.depth
        var styleId = ""
        var align = Layout.Alignment.ALIGN_NORMAL
        var listPrefix = ""
        var shadingColor: Int? = null
        var leftBorder: Int? = null
        var bottomBorder: Int? = null
        var leftIndentPt = 0f
        var spaceBefore: Float? = null
        var spaceAfter: Float? = null
        var pageBreakBefore = false
        val runs = mutableListOf<StyledRun>()
        val images = mutableListOf<DocxInlineImage>()

        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == pDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "pPr" -> {
                        val prd = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == prd)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "pStyle" -> styleId = p.attr("val").orEmpty()
                                    "jc" -> align = when (p.attr("val")) {
                                        "center" -> Layout.Alignment.ALIGN_CENTER
                                        "right", "end" -> Layout.Alignment.ALIGN_OPPOSITE
                                        else -> Layout.Alignment.ALIGN_NORMAL
                                    }
                                    "shd" -> parseHexColor(p.attr("fill"))?.let { shadingColor = it }
                                    "ind" -> p.attr("left")?.toFloatOrNull()?.let { leftIndentPt = it / TWIP_PER_PT }
                                    "spacing" -> {
                                        p.attr("before")?.toFloatOrNull()?.let { spaceBefore = it / TWIP_PER_PT }
                                        p.attr("after")?.toFloatOrNull()?.let { spaceAfter = it / TWIP_PER_PT }
                                    }
                                    "numPr" -> listPrefix = "•  "
                                    "pageBreakBefore" -> pageBreakBefore = true
                                    "left" -> parseHexColor(p.attr("color"))?.let { leftBorder = it }
                                    "bottom" -> parseHexColor(p.attr("color"))?.let { bottomBorder = it }
                                }
                            }
                            e2 = p.next()
                        }
                    }
                    "r" -> {
                        val styleDef = styles[styleId]
                        val rd = p.depth
                        var sz: Float? = styleDef?.fontSizePt
                        var bold = styleDef?.bold ?: false
                        var italic = styleDef?.italic ?: false
                        var underline = false
                        var strike = false
                        var col: Int? = styleDef?.color
                        var bg: Int? = null
                        var mono = false
                        var serif = false
                        var extentW: Float? = null
                        var extentH: Float? = null
                        val txtBuf = StringBuilder()

                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == rd)) {
                            if (e2 == XmlPullParser.START_TAG) {
                                when (p.localName()) {
                                    "b" -> bold = p.attr("val") != "0" && !p.attr("val").equals("false", true)
                                    "i" -> italic = p.attr("val") != "0" && !p.attr("val").equals("false", true)
                                    "u" -> underline = p.attr("val") != "none"
                                    "strike" -> strike = p.attr("val") != "0"
                                    "sz" -> p.attr("val")?.toFloatOrNull()?.let { sz = it / 2f }
                                    "color" -> resolveWordColor(p, themeColors)?.let { col = it }
                                    "highlight" -> parseWordHighlightColor(p.attr("val"))?.let { bg = it }
                                    "shd" -> parseHexColor(p.attr("fill"))?.let { bg = it }
                                    "rFonts" -> {
                                        val fn = (p.attr("ascii") ?: p.attr("hAnsi")).orEmpty().lowercase()
                                        if (fn.contains("courier") || fn.contains("consolas") || fn.contains("mono")) mono = true
                                        else if (fn.contains("times") || fn.contains("georgia") || fn.contains("cambria") || fn.contains("garamond")) serif = true
                                    }
                                    "br" -> {
                                        if (p.attr("type") == "page") pageBreakBefore = true
                                        else txtBuf.append('\n')
                                    }
                                    "tab" -> txtBuf.append("    ")
                                    "t" -> txtBuf.append(p.nextText())
                                    "extent" -> {
                                        p.attr("cx")?.toLongOrNull()?.let { if (it > 0) extentW = it / EMU_PER_PT }
                                        p.attr("cy")?.toLongOrNull()?.let { if (it > 0) extentH = it / EMU_PER_PT }
                                    }
                                    "blip" -> {
                                        val rId = p.attr("embed") ?: p.attr("r:embed")
                                        val target = rId?.let { rels[it] }
                                        if (target != null) {
                                            images.add(DocxInlineImage(resolveZipPath("word", target), extentW, extentH))
                                        }
                                    }
                                    "imagedata" -> {
                                        val rId = p.attr("id") ?: p.attr("r:id")
                                        val target = rId?.let { rels[it] }
                                        if (target != null) {
                                            images.add(DocxInlineImage(resolveZipPath("word", target), extentW, extentH))
                                        }
                                    }
                                }
                            }
                            e2 = p.next()
                        }
                        if (txtBuf.isNotEmpty()) {
                            runs.add(StyledRun(txtBuf.toString(), sz, col, bg, bold, italic, underline, strike, mono, serif))
                        }
                    }
                }
            }
            ev = p.next()
        }

        val stDef = styles[styleId]
        val isHeading = styleId.contains("Heading", true) || styleId.contains("Title", true)
        val defaultSz = stDef?.fontSizePt ?: when {
            styleId.equals("Title", true) -> 22f
            styleId.contains("Heading1", true) -> 17f
            styleId.contains("Heading2", true) -> 14.5f
            isHeading -> 13f
            else -> 11f
        }
        val finalRuns = if (isHeading && stDef == null) {
            runs.map { it.copy(bold = true, fontSizePt = it.fontSizePt ?: defaultSz) }
        } else runs

        return pageBreakBefore to DocxBlock.Paragraph(
            runs = finalRuns,
            images = images,
            alignment = align,
            listPrefix = listPrefix,
            shadingColor = shadingColor ?: stDef?.shadingColor,
            leftBorderColor = leftBorder,
            bottomBorderColor = bottomBorder,
            leftIndentPt = if (listPrefix.isNotEmpty()) maxOf(leftIndentPt, 14f) else leftIndentPt,
            spaceBeforePt = spaceBefore ?: stDef?.spaceBeforePt ?: if (isHeading) 10f else 0f,
            spaceAfterPt = spaceAfter ?: stDef?.spaceAfterPt ?: 5f,
            defaultSizePt = defaultSz,
            defaultColor = stDef?.color ?: Color.rgb(24, 28, 36),
        )
    }

    private fun parseDocxTable(
        p: XmlPullParser,
        themeColors: Map<String, Int>,
        rels: Map<String, String>,
        styles: Map<String, DocxStyleDef>,
    ): DocxBlock.Table {
        val tblDepth = p.depth
        val colWidths = mutableListOf<Float>()
        val rows = mutableListOf<DocxTableRow>()
        var borderColor: Int? = null

        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == tblDepth)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "gridCol" -> p.attr("w")?.toFloatOrNull()?.let { colWidths.add(it / TWIP_PER_PT) }
                    "tblBorders" -> {
                        val bd = p.depth
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == bd)) {
                            if (e2 == XmlPullParser.START_TAG && borderColor == null) {
                                parseHexColor(p.attr("color"))?.let { borderColor = it }
                            }
                            e2 = p.next()
                        }
                    }
                    "tr" -> {
                        val trDepth = p.depth
                        val cells = mutableListOf<DocxTableCell>()
                        var e2 = p.next()
                        while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == trDepth)) {
                            if (e2 == XmlPullParser.START_TAG && p.localName() == "tc") {
                                val tcDepth = p.depth
                                var shd: Int? = null
                                var gridSpan = 1
                                var align = Layout.Alignment.ALIGN_NORMAL
                                val cellRuns = mutableListOf<StyledRun>()
                                var cellImg: String? = null
                                var e3 = p.next()
                                while (e3 != XmlPullParser.END_DOCUMENT && !(e3 == XmlPullParser.END_TAG && p.depth == tcDepth)) {
                                    if (e3 == XmlPullParser.START_TAG) {
                                        when (p.localName()) {
                                            "tcPr" -> {
                                                val prd = p.depth
                                                var e4 = p.next()
                                                while (e4 != XmlPullParser.END_DOCUMENT && !(e4 == XmlPullParser.END_TAG && p.depth == prd)) {
                                                    if (e4 == XmlPullParser.START_TAG) {
                                                        when (p.localName()) {
                                                            "shd" -> parseHexColor(p.attr("fill"))?.let { shd = it }
                                                            "gridSpan" -> gridSpan = p.attr("val")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                                        }
                                                    }
                                                    e4 = p.next()
                                                }
                                            }
                                            "p" -> {
                                                val (_, para) = parseDocxParagraph(p, themeColors, rels, styles)
                                                align = para.alignment
                                                if (cellRuns.isNotEmpty() && para.runs.isNotEmpty()) {
                                                    cellRuns.add(StyledRun("\n"))
                                                }
                                                cellRuns.addAll(para.runs)
                                                if (cellImg == null && para.images.isNotEmpty()) {
                                                    cellImg = para.images.first().zipPath
                                                }
                                            }
                                        }
                                    }
                                    e3 = p.next()
                                }
                                cells.add(DocxTableCell(cellRuns, align, shd, gridSpan, cellImg))
                            }
                            e2 = p.next()
                        }
                        if (cells.isNotEmpty()) rows.add(DocxTableRow(cells))
                    }
                }
            }
            ev = p.next()
        }
        return DocxBlock.Table(colWidths, rows, borderColor)
    }

    private fun parseXlsxStyles(stylesXml: ByteArray?, themeColors: Map<String, Int>): List<XlsxCellStyle> {
        if (stylesXml == null) return emptyList()
        val fonts = mutableListOf<Triple<Int?, Float, Pair<Boolean, Boolean>>>() // color, size, bold/italic
        val fills = mutableListOf<Int?>()
        val xfs = mutableListOf<XlsxCellStyle>()
        val themeOrder = listOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6")

        runCatching {
            val p = newParser(stylesXml)
            var ev = p.eventType
            var section = ""
            while (ev != XmlPullParser.END_DOCUMENT) {
                when (ev) {
                    XmlPullParser.START_TAG -> {
                        when (val tag = p.localName()) {
                            "fonts", "fills", "cellXfs" -> section = tag
                            "font" -> if (section == "fonts") {
                                val fd = p.depth
                                var col: Int? = null; var sz = 9.5f; var b = false; var itl = false
                                var e2 = p.next()
                                while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == fd)) {
                                    if (e2 == XmlPullParser.START_TAG) {
                                        when (p.localName()) {
                                            "b" -> b = true
                                            "i" -> itl = true
                                            "sz" -> sz = p.attr("val")?.toFloatOrNull() ?: sz
                                            "color" -> {
                                                col = parseArgbHexColor(p.attr("rgb"))
                                                    ?: p.attr("theme")?.toIntOrNull()?.let { ti -> themeColors[themeOrder.getOrNull(ti) ?: "dk1"] }
                                            }
                                        }
                                    }
                                    e2 = p.next()
                                }
                                fonts.add(Triple(col, sz, b to itl))
                            }
                            "fill" -> if (section == "fills") {
                                val fd = p.depth
                                var fillCol: Int? = null
                                var isSolid = false
                                var e2 = p.next()
                                while (e2 != XmlPullParser.END_DOCUMENT && !(e2 == XmlPullParser.END_TAG && p.depth == fd)) {
                                    if (e2 == XmlPullParser.START_TAG) {
                                        when (p.localName()) {
                                            "patternFill" -> isSolid = p.attr("patternType") == "solid"
                                            "fgColor" -> if (isSolid) {
                                                fillCol = parseArgbHexColor(p.attr("rgb"))
                                                    ?: p.attr("theme")?.toIntOrNull()?.let { ti ->
                                                        val base = themeColors[themeOrder.getOrNull(ti) ?: "lt1"]
                                                        val tint = p.attr("tint")?.toFloatOrNull()
                                                        if (base != null && tint != null) applyTint(base, tint) else base
                                                    }
                                            }
                                        }
                                    }
                                    e2 = p.next()
                                }
                                fills.add(fillCol)
                            }
                            "xf" -> if (section == "cellXfs") {
                                val fontId = p.attr("fontId")?.toIntOrNull() ?: 0
                                val fillId = p.attr("fillId")?.toIntOrNull() ?: 0
                                val font = fonts.getOrNull(fontId)
                                val fill = fills.getOrNull(fillId)
                                xfs.add(
                                    XlsxCellStyle(
                                        fillColor = fill,
                                        textColor = font?.first,
                                        fontSizePt = font?.second ?: 9.5f,
                                        bold = font?.third?.first ?: false,
                                        italic = font?.third?.second ?: false,
                                    )
                                )
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (p.localName() == section) section = ""
                    }
                }
                ev = p.next()
            }
        }
        return xfs
    }

    private fun parseXlsxSharedStrings(xml: ByteArray?): List<String> {
        if (xml == null) return emptyList()
        val list = mutableListOf<String>()
        val p = newParser(xml)
        var ev = p.eventType
        val buf = StringBuilder()
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.localName() == "si") buf.clear()
            if (ev == XmlPullParser.START_TAG && p.localName() == "t") buf.append(p.nextText())
            if (ev == XmlPullParser.END_TAG && p.localName() == "si") list.add(buf.toString())
            ev = p.next()
        }
        return list
    }

    private fun parseXlsxSheetNames(workbookXml: ByteArray?): List<String> {
        if (workbookXml == null) return emptyList()
        val names = mutableListOf<String>()
        val p = newParser(workbookXml)
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.localName() == "sheet") {
                p.attr("name")?.let(names::add)
            }
            ev = p.next()
        }
        return names
    }

    private fun parseXlsxSheetRows(sheetXml: ByteArray, sharedStrings: List<String>): List<XlsxRow> {
        val rows = mutableListOf<XlsxRow>()
        val p = newParser(sheetXml)
        var ev = p.eventType
        val curCells = mutableListOf<XlsxCell>()
        var cellType = ""
        var styleIdx: Int? = null
        var colIdx = 0

        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    when (p.localName()) {
                        "row" -> curCells.clear()
                        "c" -> {
                            cellType = p.attr("t").orEmpty()
                            styleIdx = p.attr("s")?.toIntOrNull()
                            colIdx = parseExcelColIndex(p.attr("r")) ?: curCells.size
                        }
                        "v" -> {
                            val raw = p.nextText()
                            val value = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else raw
                            curCells.add(XlsxCell(colIdx, value, styleIdx))
                        }
                        "t" -> curCells.add(XlsxCell(colIdx, p.nextText(), styleIdx))
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (p.localName() == "row" && curCells.isNotEmpty()) {
                        rows.add(XlsxRow(curCells.toList()))
                    }
                }
            }
            ev = p.next()
        }
        return rows
    }

    private fun parseExcelColIndex(cellRef: String?): Int? {
        if (cellRef.isNullOrBlank()) return null
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return null
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseXfrmRect(p: XmlPullParser): RectF? {
        val d = p.depth
        var x = 0f; var y = 0f; var w = 0f; var h = 0f
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == d)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "off" -> { x = emuToPt(p.attr("x")); y = emuToPt(p.attr("y")) }
                    "ext" -> { w = emuToPt(p.attr("cx")); h = emuToPt(p.attr("cy")) }
                }
            }
            ev = p.next()
        }
        return if (w > 0.5f || h > 0.5f) RectF(x, y, x + w, y + h) else null
    }

    private fun parseSolidFill(p: XmlPullParser, themeColors: Map<String, Int>): VisualFill.Solid? {
        val col = parseColorChildren(p, themeColors) ?: return null
        return VisualFill.Solid(col)
    }

    private fun parseGradFill(p: XmlPullParser, themeColors: Map<String, Int>): VisualFill.Gradient? {
        val d = p.depth
        val colors = mutableListOf<Int>()
        val positions = mutableListOf<Float>()
        var angle = 0f
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == d)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "gs" -> {
                        val pos = (p.attr("pos")?.toFloatOrNull() ?: 0f) / 100000f
                        parseColorChildren(p, themeColors)?.let { col ->
                            colors.add(col)
                            positions.add(pos.coerceIn(0f, 1f))
                        }
                    }
                    "lin" -> angle = (p.attr("ang")?.toFloatOrNull() ?: 0f) / 60000f
                }
            }
            ev = p.next()
        }
        return if (colors.size >= 2) VisualFill.Gradient(colors.toIntArray(), positions.toFloatArray(), angle) else null
    }

    private fun parseBlipFill(p: XmlPullParser, rels: Map<String, String>, baseDir: String): VisualFill.Image? {
        val d = p.depth
        var targetPath: String? = null
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == d)) {
            if (ev == XmlPullParser.START_TAG && p.localName() == "blip") {
                val rId = p.attr("embed") ?: p.attr("r:embed")
                rId?.let { rels[it] }?.let { targetPath = resolveZipPath(baseDir, it) }
            }
            ev = p.next()
        }
        return targetPath?.let { VisualFill.Image(it) }
    }

    private fun parseColorChildren(p: XmlPullParser, themeColors: Map<String, Int>): Int? {
        val d = p.depth
        var baseColor: Int? = null
        var lumMod = 1f
        var lumOff = 0f
        var alpha = 255
        var ev = p.next()
        while (ev != XmlPullParser.END_DOCUMENT && !(ev == XmlPullParser.END_TAG && p.depth == d)) {
            if (ev == XmlPullParser.START_TAG) {
                when (p.localName()) {
                    "srgbClr" -> baseColor = parseHexColor(p.attr("val"))
                    "schemeClr" -> baseColor = themeColors[p.attr("val").orEmpty()]
                    "sysClr" -> baseColor = parseHexColor(p.attr("lastClr"))
                    "lumMod" -> lumMod = (p.attr("val")?.toFloatOrNull() ?: 100000f) / 100000f
                    "lumOff" -> lumOff = (p.attr("val")?.toFloatOrNull() ?: 0f) / 100000f
                    "alpha" -> alpha = (((p.attr("val")?.toFloatOrNull() ?: 100000f) / 100000f) * 255f).roundToInt().coerceIn(0, 255)
                }
            }
            ev = p.next()
        }
        val base = baseColor ?: return null
        val r = ((Color.red(base) * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
        val g = ((Color.green(base) * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
        val b = ((Color.blue(base) * lumMod) + (255f * lumOff)).roundToInt().coerceIn(0, 255)
        return Color.argb(alpha, r, g, b)
    }

    private fun resolveWordColor(p: XmlPullParser, themeColors: Map<String, Int>): Int? {
        val hex = p.attr("val")
        if (!hex.isNullOrBlank() && !hex.equals("auto", true)) {
            parseHexColor(hex)?.let { return it }
        }
        val themeSlot = p.attr("themeColor")
        if (!themeSlot.isNullOrBlank()) {
            return themeColors[themeSlot]
        }
        return null
    }

    private fun parseWordHighlightColor(name: String?): Int? = when (name?.lowercase()) {
        "yellow" -> Color.rgb(254, 240, 138)
        "green" -> Color.rgb(187, 247, 208)
        "cyan" -> Color.rgb(165, 243, 252)
        "magenta" -> Color.rgb(245, 208, 254)
        "red" -> Color.rgb(254, 202, 202)
        "blue" -> Color.rgb(191, 219, 254)
        "lightGray" -> Color.rgb(229, 231, 235)
        else -> null
    }

    private fun parseRels(relsXml: ByteArray?): Map<String, String> {
        if (relsXml == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        runCatching {
            val p = newParser(relsXml)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.localName() == "Relationship") {
                    val id = p.attr("Id")
                    val target = p.attr("Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        map[id] = target
                    }
                }
                ev = p.next()
            }
        }
        return map
    }

    internal fun resolveZipPath(baseDir: String, target: String): String {
        val cleanTarget = target.replace('\\', '/').removePrefix("/")
        if (target.startsWith("/")) return cleanTarget
        val parts = (baseDir.split('/') + cleanTarget.split('/')).filter { it.isNotEmpty() }
        val stack = ArrayDeque<String>()
        for (part in parts) {
            when (part) {
                "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(part)
            }
        }
        return stack.joinToString("/")
    }

    private fun extractSimpleXmlText(xml: ByteArray): String {
        val sb = StringBuilder()
        runCatching {
            val p = newParser(xml)
            var ev = p.eventType
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && p.localName() == "t") {
                    sb.append(p.nextText())
                }
                ev = p.next()
            }
        }
        return sb.toString().trim()
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun readZipEntries(file: File): Map<String, ByteArray> =
        SafeArchiveParser.readZipEntriesSafely(file)

    private fun newParser(bytes: ByteArray): XmlPullParser =
        SafeArchiveParser.newSafeXmlPullParser(bytes)

    private fun XmlPullParser.localName(): String = name.orEmpty().substringAfter(':')

    private fun XmlPullParser.attr(key: String): String? {
        getAttributeValue(null, key)?.let { return it }
        for (i in 0 until attributeCount) {
            val n = getAttributeName(i)
            if (n == key || n.substringAfter(':') == key) return getAttributeValue(i)
        }
        return null
    }

    private fun emuToPt(raw: String?): Float = (raw?.toLongOrNull() ?: 0L) / EMU_PER_PT

    internal fun parseHexColor(hex: String?): Int? {
        val clean = hex?.trim()?.removePrefix("#") ?: return null
        if (clean.length != 6) return null
        val rgb = clean.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    private fun parseArgbHexColor(hex: String?): Int? {
        val clean = hex?.trim()?.removePrefix("#") ?: return null
        return when (clean.length) {
            8 -> clean.toLongOrNull(16)?.toInt()
            6 -> parseHexColor(clean)
            else -> null
        }
    }

    private fun applyTint(color: Int, tint: Float): Int {
        val r = Color.red(color); val g = Color.green(color); val b = Color.blue(color)
        return if (tint >= 0f) {
            Color.rgb(
                (r + (255 - r) * tint).roundToInt().coerceIn(0, 255),
                (g + (255 - g) * tint).roundToInt().coerceIn(0, 255),
                (b + (255 - b) * tint).roundToInt().coerceIn(0, 255),
            )
        } else {
            val f = (1f + tint).coerceIn(0f, 1f)
            Color.rgb((r * f).roundToInt(), (g * f).roundToInt(), (b * f).roundToInt())
        }
    }

    private fun isColorDark(color: Int): Boolean {
        val lum = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
        return lum < 128
    }
}
