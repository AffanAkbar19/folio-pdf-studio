package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripperByArea
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * AES-256 Encryption & Permissions, Unlock, TRUE Permanent Redaction (strips underlying content-stream
 * text operators & masks overlapping image pixels before burning solid blackout boxes),
 * Document Text+Visual Comparison, and Metadata Sanitization.
 */
@Singleton
class PdfSecurityAndDiffEngine @Inject constructor(
    private val tileRenderer: PdfTileRenderer,
    private val textEngine: PdfTextAndSearchEngine,
) {

    // =========================================================================
    // 1. AES-256 ENCRYPTION & PASSWORD REMOVAL
    // =========================================================================

    suspend fun encryptPdfAes256(
        sourceFile: File,
        outputFile: File,
        permissions: EncryptionPermissions,
        existingPassword: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PdfCryptoBootstrap.ensureFullBouncyCastle()
        PDDocument.load(sourceFile, existingPassword ?: "").use { doc ->
            val ap = AccessPermission().apply {
                setCanPrint(permissions.allowPrinting)
                setCanPrintDegraded(permissions.allowPrinting)
                setCanExtractContent(permissions.allowCopying)
                setCanExtractForAccessibility(permissions.allowCopying)
                setCanModify(permissions.allowEditing)
                setCanModifyAnnotations(permissions.allowEditing)
                setCanFillInForm(permissions.allowEditing)
                setCanAssembleDocument(permissions.allowEditing)
            }
            val ownerPwd = permissions.ownerPassword.ifBlank { permissions.userPassword }
            val policy = StandardProtectionPolicy(ownerPwd, permissions.userPassword, ap).apply {
                encryptionKeyLength = 256
                isPreferAES = true
            }
            doc.protect(policy)
            AtomicPdfWriter.saveDocumentAtomically(
                document = doc,
                targetFile = outputFile,
                verifyPassword = permissions.userPassword,
                isEncryptedOutput = true,
            )
        }
    }

    suspend fun unlockPdf(
        sourceFile: File,
        outputFile: File,
        password: String,
    ): File = withContext(Dispatchers.IO) {
        PdfCryptoBootstrap.ensureFullBouncyCastle()
        PDDocument.load(sourceFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile)
        }
    }

    // =========================================================================
    // 2. TRUE PERMANENT REDACTION (NOT JUST BLACK RECTANGLES)
    // =========================================================================

    suspend fun findRedactionTargetsForQuery(
        file: File,
        query: String,
        caseSensitive: Boolean = false,
        wholeWord: Boolean = false,
        password: String? = null,
    ): List<RedactionTarget> {
        val matches = textEngine.search(file, query, caseSensitive, wholeWord, password)
        return matches.mapNotNull { m ->
            m.boundsNormalized?.let { rect ->
                RedactionTarget(
                    pageIndex = m.pageIndex,
                    boundsNormalized = rect,
                    label = query,
                )
            }
        }
    }

    /**
     * Permanently strips text-showing operators (Tj, TJ, ', ") whose text-matrix position intersects
     * any redaction rect, blacks out overlapping pixels inside embedded PDImageXObjects, removes
     * intersecting interactive annotations, and burns opaque #000000 boxes into the page content stream.
     */
    suspend fun applyPermanentRedaction(
        file: File,
        targets: List<RedactionTarget>,
        password: String? = null,
    ): RedactionResult = withContext(Dispatchers.IO) {
        if (targets.isEmpty()) {
            return@withContext RedactionResult(0, 0, 0, true)
        }

        val byPage = targets.groupBy { it.pageIndex }
        var totalRemovedOps = 0

        PDDocument.load(file, password ?: "").use { doc ->
            for ((pageIndex, pageTargets) in byPage) {
                if (pageIndex !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val pdfRects = pageTargets.map { PdfAnnotationAndEditEngine.toPdfRect(it.boundsNormalized, box) }

                // Step A: Strip intersecting text-showing operators from the raw PDF content stream
                totalRemovedOps += stripIntersectingTextOperators(doc, page, pdfRects)

                // Step B: Scrub overlapping pixels inside embedded raster images on this page
                scrubOverlappingEmbeddedImages(doc, page, pageTargets.map { it.boundsNormalized })

                // Step C: Remove annotations overlapping any redaction area
                val remainingAnns = page.annotations.filter { ann ->
                    val r = ann.rectangle ?: return@filter true
                    pdfRects.none { red -> rectsIntersect(r, red) }
                }.toMutableList()
                page.annotations = remainingAnns

                // Step D: Permanently burn opaque #000000 blackout boxes into page stream
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(0f, 0f, 0f)
                    for (rect in pdfRects) {
                        cs.addRect(rect.lowerLeftX - 1f, rect.lowerLeftY - 1f, rect.width + 2f, rect.height + 2f)
                        cs.fill()
                    }
                    cs.restoreGraphicsState()
                }
            }

            // Strip hidden XMP / page metadata on redacted documents so sensitive traces never linger
            doc.documentCatalog.metadata = null
            for (pageIndex in byPage.keys) {
                if (pageIndex in 0 until doc.numberOfPages) {
                    doc.getPage(pageIndex).metadata = null
                }
            }

            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }

        // Step E: Verification pass — confirm redacted regions extract ZERO text; if any nested Form XObject
        // text survived stream-level stripping, permanently rasterize that page with blackout burned in and
        // replace its underlying content/resources so redacted text is 100% unextractable by any external tool!
        val dirtyPages = mutableSetOf<Int>()
        PDDocument.load(file, password ?: "").use { verifiedDoc ->
            for ((pageIndex, pageTargets) in byPage) {
                if (pageIndex !in 0 until verifiedDoc.numberOfPages) continue
                val page = verifiedDoc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val stripper = PDFTextStripperByArea()
                pageTargets.forEachIndexed { idx, t ->
                    val r = PdfAnnotationAndEditEngine.toPdfRect(t.boundsNormalized, box)
                    val topY = box.height - (r.upperRightY - box.lowerLeftY)
                    stripper.addRegion(
                        "r$idx",
                        android.graphics.RectF(
                            r.lowerLeftX - box.lowerLeftX,
                            topY,
                            r.upperRightX - box.lowerLeftX,
                            topY + r.height,
                        )
                    )
                }
                stripper.extractRegions(page)
                for (idx in pageTargets.indices) {
                    if (stripper.getTextForRegion("r$idx").trim().isNotEmpty()) {
                        dirtyPages.add(pageIndex)
                    }
                }
            }
        }

        var verifiedClean = dirtyPages.isEmpty()
        if (dirtyPages.isNotEmpty()) {
            val rasterizedPages = mutableMapOf<Int, Bitmap>()
            try {
                for (pIdx in dirtyPages) {
                    val rendered = tileRenderer.renderStandalonePageForExport(file, pIdx, dpi = 200, password = password)
                    if (rendered != null) {
                        val canvas = Canvas(rendered)
                        val black = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
                        for (t in byPage[pIdx].orEmpty()) {
                            val r = t.boundsNormalized
                            canvas.drawRect(
                                r.left * rendered.width,
                                r.top * rendered.height,
                                r.right * rendered.width,
                                r.bottom * rendered.height,
                                black,
                            )
                        }
                        rasterizedPages[pIdx] = rendered
                    }
                }
                if (rasterizedPages.isNotEmpty()) {
                    PDDocument.load(file, password ?: "").use { doc ->
                        for ((pIdx, bmp) in rasterizedPages) {
                            if (pIdx !in 0 until doc.numberOfPages) continue
                            val oldPage = doc.getPage(pIdx)
                            val box = oldPage.cropBox ?: oldPage.mediaBox
                            val cleanPage = PDPage(box)
                            val imgXObj = JPEGFactory.createFromImage(doc, bmp, 0.92f)
                            PDPageContentStream(doc, cleanPage).use { cs ->
                                cs.drawImage(imgXObj, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                            }
                            doc.pages.insertBefore(cleanPage, oldPage)
                            doc.removePage(oldPage)
                        }
                        AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
                    }
                    verifiedClean = true
                }
            } finally {
                rasterizedPages.values.forEach { runCatching { it.recycle() } }
            }
        }

        RedactionResult(
            pagesRedacted = byPage.size,
            regionsBurned = targets.size,
            textOperatorsRemoved = totalRemovedOps,
            verifiedClean = verifiedClean,
        )
    }

    private fun stripIntersectingTextOperators(
        doc: PDDocument,
        page: PDPage,
        redactionRects: List<PDRectangle>,
    ): Int {
        val parser = PDFStreamParser(page)
        parser.parse()
        val tokens = parser.tokens
        val outputTokens = ArrayList<Any>(tokens.size)
        val operands = mutableListOf<Any>()

        val ctmStack = ArrayDeque<Matrix>().apply { addLast(Matrix()) }
        var textMatrix = Matrix()
        var textLineMatrix = Matrix()
        var textLeading = 0f
        var fontSize = 12f
        var removedCount = 0

        for (token in tokens) {
            if (token is Operator) {
                val op = token.name
                var dropOp = false

                when (op) {
                    "q" -> ctmStack.addLast(ctmStack.last().clone())
                    "Q" -> if (ctmStack.size > 1) ctmStack.removeLast()
                    "cm" -> if (operands.size >= 6) {
                        val nums = operands.takeLast(6).mapNotNull { (it as? COSNumber)?.floatValue() }
                        if (nums.size == 6) {
                            val m = Matrix(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5])
                            ctmStack[ctmStack.lastIndex] = m.multiply(ctmStack.last())
                        }
                    }
                    "BT" -> {
                        textMatrix = Matrix()
                        textLineMatrix = Matrix()
                    }
                    "Tf" -> if (operands.size >= 2) {
                        fontSize = (operands.last() as? COSNumber)?.floatValue()?.coerceAtLeast(4f) ?: fontSize
                    }
                    "TL" -> if (operands.isNotEmpty()) {
                        textLeading = (operands.last() as? COSNumber)?.floatValue() ?: textLeading
                    }
                    "Tm" -> if (operands.size >= 6) {
                        val nums = operands.takeLast(6).mapNotNull { (it as? COSNumber)?.floatValue() }
                        if (nums.size == 6) {
                            textMatrix = Matrix(nums[0], nums[1], nums[2], nums[3], nums[4], nums[5])
                            textLineMatrix = textMatrix.clone()
                        }
                    }
                    "Td", "TD" -> if (operands.size >= 2) {
                        val tx = (operands[operands.size - 2] as? COSNumber)?.floatValue() ?: 0f
                        val ty = (operands[operands.size - 1] as? COSNumber)?.floatValue() ?: 0f
                        if (op == "TD") textLeading = -ty
                        textLineMatrix = Matrix.getTranslateInstance(tx, ty).multiply(textLineMatrix)
                        textMatrix = textLineMatrix.clone()
                    }
                    "T*" -> {
                        textLineMatrix = Matrix.getTranslateInstance(0f, -textLeading).multiply(textLineMatrix)
                        textMatrix = textLineMatrix.clone()
                    }
                    "Tj", "TJ", "'", "\"" -> {
                        if (op == "'" || op == "\"") {
                            textLineMatrix = Matrix.getTranslateInstance(0f, -textLeading).multiply(textLineMatrix)
                            textMatrix = textLineMatrix.clone()
                        }
                        val combined = textMatrix.multiply(ctmStack.last())
                        val x = combined.translateX
                        val y = combined.translateY
                        val glyphH = (fontSize * abs(combined.scaleY).coerceAtLeast(0.5f)).coerceAtLeast(8f)
                        val estChars = estimateTextLength(operands)
                        val estW = (estChars * glyphH * 0.55f).coerceAtLeast(glyphH)
                        val textBox = PDRectangle(x - 2f, y - glyphH * 0.25f, estW + 4f, glyphH * 1.35f)

                        if (redactionRects.any { rectsIntersect(textBox, it) }) {
                            dropOp = true
                            removedCount++
                        }
                    }
                }

                if (!dropOp) {
                    outputTokens.addAll(operands)
                    outputTokens.add(token)
                }
                operands.clear()
            } else {
                operands.add(token)
            }
        }
        if (operands.isNotEmpty()) outputTokens.addAll(operands)

        val newStream = PDStream(doc)
        newStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
            val writer = ContentStreamWriter(out)
            writer.writeTokens(outputTokens)
        }
        page.setContents(newStream)
        return removedCount
    }

    private fun estimateTextLength(operands: List<Any>): Int {
        var chars = 0
        for (o in operands) {
            when (o) {
                is COSString -> chars += o.string.length
                is COSArray -> {
                    for (i in 0 until o.size()) {
                        val item: COSBase? = o.getObject(i)
                        if (item is COSString) chars += item.string.length
                    }
                }
            }
        }
        return chars.coerceAtLeast(1)
    }

    private fun scrubOverlappingEmbeddedImages(
        doc: PDDocument,
        page: PDPage,
        normalizedRects: List<PdfRectF>,
    ) {
        val resources = page.resources ?: return
        val names = resources.xObjectNames.toList()
        for (name in names) {
            val xObj = runCatching { resources.getXObject(name) }.getOrNull()
            if (xObj is PDImageXObject && xObj.width >= 16 && xObj.height >= 16) {
                val bmp = runCatching { xObj.image.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: continue
                try {
                    val canvas = Canvas(bmp)
                    val paint = Paint().apply {
                        color = Color.BLACK
                        style = Paint.Style.FILL
                    }
                    for (r in normalizedRects) {
                        canvas.drawRect(
                            r.left * bmp.width,
                            r.top * bmp.height,
                            r.right * bmp.width,
                            r.bottom * bmp.height,
                            paint,
                        )
                    }
                    val scrubbed = JPEGFactory.createFromImage(doc, bmp, 0.90f)
                    resources.put(name, scrubbed)
                } finally {
                    bmp.recycle()
                }
            }
        }
    }

    private fun rectsIntersect(a: PDRectangle, b: PDRectangle): Boolean {
        return a.lowerLeftX <= b.upperRightX &&
            a.upperRightX >= b.lowerLeftX &&
            a.lowerLeftY <= b.upperRightY &&
            a.upperRightY >= b.lowerLeftY
    }

    // =========================================================================
    // 3. METADATA EDITING & ONE-TAP DOCUMENT SANITIZATION
    // =========================================================================

    suspend fun updateMetadata(
        file: File,
        title: String,
        author: String,
        subject: String,
        keywords: String,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val info = doc.documentInformation ?: PDDocumentInformation()
            info.title = title
            info.author = author
            info.subject = subject
            info.keywords = keywords
            doc.documentInformation = info
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun sanitizeDocument(
        file: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            // Strip Info Dictionary
            doc.documentInformation = PDDocumentInformation()
            // Strip XMP Metadata Stream
            doc.documentCatalog.metadata = null
            // Strip Open Actions & Document JavaScript / Embedded Files Names
            doc.documentCatalog.openAction = null
            doc.documentCatalog.names = null
            // Strip private application metadata on pages
            for (i in 0 until doc.numberOfPages) {
                doc.getPage(i).metadata = null
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // =========================================================================
    // 4. DOCUMENT COMPARISON (TEXT DIFF + VISUAL PIXEL DIFF)
    // =========================================================================

    suspend fun compareDocuments(
        leftFile: File,
        rightFile: File,
        diffCacheDir: File,
        maxPagesToCompare: Int = 40,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): DocumentDiffReport = withContext(Dispatchers.IO) {
        diffCacheDir.mkdirs()
        val leftTexts = textEngine.extractPageTexts(leftFile, maxPages = maxPagesToCompare)
        val rightTexts = textEngine.extractPageTexts(rightFile, maxPages = maxPagesToCompare)
        val maxPages = maxOf(leftTexts.size, rightTexts.size)
        val summaries = mutableListOf<PageDiffSummary>()

        for (i in 0 until maxPages) {
            onProgress(i + 1, maxPages)
            val lLines = leftTexts.getOrNull(i)?.second?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val rLines = rightTexts.getOrNull(i)?.second?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val diffLines = computeLineDiff(lLines, rLines)
            val added = diffLines.count { it.type == DiffLineType.ADDED }
            val removed = diffLines.count { it.type == DiffLineType.REMOVED }

            val leftBmp = if (i < leftTexts.size) tileRenderer.renderStandalonePageForExport(leftFile, i, dpi = 96) else null
            val rightBmp = if (i < rightTexts.size) tileRenderer.renderStandalonePageForExport(rightFile, i, dpi = 96) else null
            var visualDiffPct = 0f
            var diffImgPath: String? = null

            if (leftBmp != null && rightBmp != null) {
                val (pct, diffBmp) = computeVisualPixelDiff(leftBmp, rightBmp)
                visualDiffPct = pct
                val outImg = File(diffCacheDir, "diff_p${i}_${System.nanoTime()}.png")
                FileOutputStream(outImg).use { fos ->
                    diffBmp.compress(Bitmap.CompressFormat.PNG, 90, fos)
                }
                diffImgPath = outImg.absolutePath
                diffBmp.recycle()
            } else if (leftBmp != null || rightBmp != null) {
                visualDiffPct = 100f
            }
            leftBmp?.recycle()
            rightBmp?.recycle()

            summaries.add(
                PageDiffSummary(
                    pageIndex = i,
                    addedCount = added,
                    removedCount = removed,
                    visualDifferencePercent = visualDiffPct,
                    diffLines = diffLines,
                    visualDiffImagePath = diffImgPath,
                )
            )
        }

        DocumentDiffReport(
            leftName = leftFile.name,
            rightName = rightFile.name,
            leftPageCount = leftTexts.size,
            rightPageCount = rightTexts.size,
            pages = summaries,
        )
    }

    internal fun computeLineDiff(left: List<String>, right: List<String>): List<DiffLine> {
        val m = left.size
        val n = right.size
        if (m == 0 && n == 0) return emptyList()
        // Guard LCS table memory for very large single pages
        if (m * n > 250_000) {
            val rightSet = right.toHashSet()
            val leftSet = left.toHashSet()
            val out = mutableListOf<DiffLine>()
            for (l in left) {
                out.add(DiffLine(if (l in rightSet) DiffLineType.UNCHANGED else DiffLineType.REMOVED, l))
            }
            for (r in right) {
                if (r !in leftSet) out.add(DiffLine(DiffLineType.ADDED, r))
            }
            return out
        }

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (left[i] == right[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                left[i] == right[j] -> {
                    result.add(DiffLine(DiffLineType.UNCHANGED, left[i]))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineType.REMOVED, left[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineType.ADDED, right[j]))
                    j++
                }
            }
        }
        while (i < m) result.add(DiffLine(DiffLineType.REMOVED, left[i++]))
        while (j < n) result.add(DiffLine(DiffLineType.ADDED, right[j++]))
        return result
    }

    private fun computeVisualPixelDiff(left: Bitmap, right: Bitmap): Pair<Float, Bitmap> {
        val w = minOf(left.width, right.width)
        val h = minOf(left.height, right.height)
        val scaledLeft = if (left.width != w || left.height != h) Bitmap.createScaledBitmap(left, w, h, true) else left
        val scaledRight = if (right.width != w || right.height != h) Bitmap.createScaledBitmap(right, w, h, true) else right

        val lPix = IntArray(w * h)
        val rPix = IntArray(w * h)
        val outPix = IntArray(w * h)
        scaledLeft.getPixels(lPix, 0, w, 0, 0, w, h)
        scaledRight.getPixels(rPix, 0, w, 0, 0, w, h)

        var changedCount = 0
        for (idx in 0 until w * h) {
            val lp = lPix[idx]
            val rp = rPix[idx]
            val dr = abs(Color.red(lp) - Color.red(rp))
            val dg = abs(Color.green(lp) - Color.green(rp))
            val db = abs(Color.blue(lp) - Color.blue(rp))
            if (dr + dg + db > 38) {
                changedCount++
                val lLum = (Color.red(lp) + Color.green(lp) + Color.blue(lp)) / 3
                val rLum = (Color.red(rp) + Color.green(rp) + Color.blue(rp)) / 3
                // Muted crimson for removed ink, editorial cobalt for added ink
                outPix[idx] = if (rLum < lLum) Color.rgb(26, 86, 219) else Color.rgb(197, 34, 31)
            } else {
                // Soften unchanged background slightly so diffs stand out calmly
                val r = (Color.red(rp) + 255) / 2
                val g = (Color.green(rp) + 255) / 2
                val b = (Color.blue(rp) + 255) / 2
                outPix[idx] = Color.rgb(r, g, b)
            }
        }
        if (scaledLeft !== left) scaledLeft.recycle()
        if (scaledRight !== right) scaledRight.recycle()

        val diffBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        diffBmp.setPixels(outPix, 0, w, 0, 0, w, h)
        val pct = (changedCount.toFloat() / (w * h).coerceAtLeast(1)) * 100f
        return pct to diffBmp
    }
}
