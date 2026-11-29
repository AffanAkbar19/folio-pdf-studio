package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Page organization, manipulation, splitting, cropping (manual + auto white-margin detection),
 * and multi-PDF/image combining engine.
 */
@Singleton
class PdfPageOrganizerEngine @Inject constructor() {

    suspend fun reorderPages(
        file: File,
        newPageOrder: List<Int>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { source ->
            val target = PDDocument()
            try {
                for (index in newPageOrder) {
                    if (index in 0 until source.numberOfPages) {
                        target.importPage(source.getPage(index))
                    }
                }
                if (target.numberOfPages == 0) {
                    target.addPage(PDPage(PDRectangle.A4))
                }
                AtomicPdfWriter.saveDocumentAtomically(target, file, verifyPassword = password)
            } finally {
                target.close()
            }
        }
    }

    suspend fun rotatePages(
        file: File,
        pageIndices: Set<Int>,
        deltaDegrees: Int, // +90 CW or -90 CCW
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            for (idx in pageIndices) {
                if (idx in 0 until doc.numberOfPages) {
                    val page = doc.getPage(idx)
                    val next = ((page.rotation + deltaDegrees) % 360 + 360) % 360
                    page.rotation = next
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun deletePages(
        file: File,
        pageIndices: Set<Int>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            if (pageIndices.size >= doc.numberOfPages) {
                throw IllegalArgumentException("Cannot delete all pages from a PDF")
            }
            val descending = pageIndices.filter { it in 0 until doc.numberOfPages }.sortedDescending()
            for (idx in descending) {
                doc.removePage(idx)
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun duplicatePages(
        file: File,
        pageIndices: Set<Int>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { source ->
            val out = PDDocument()
            try {
                for (i in 0 until source.numberOfPages) {
                    out.importPage(source.getPage(i))
                    if (i in pageIndices) {
                        out.importPage(source.getPage(i))
                    }
                }
                AtomicPdfWriter.saveDocumentAtomically(out, file, verifyPassword = password)
            } finally {
                out.close()
            }
        }
    }

    suspend fun insertBlankPage(
        file: File,
        afterPageIndex: Int,
        pageSize: PDRectangle = PDRectangle.A4,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val blank = PDPage(pageSize)
            val tree = doc.pages
            if (afterPageIndex in 0 until doc.numberOfPages) {
                tree.insertAfter(blank, doc.getPage(afterPageIndex))
            } else {
                doc.addPage(blank)
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun insertImageAsPage(
        file: File,
        imageFile: File,
        afterPageIndex: Int,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val bmp = decodeExifOrientedBitmap(imageFile)
            ?: throw IllegalArgumentException("Could not decode image file")
        try {
            PDDocument.load(file, password ?: "").use { doc ->
                val pageW = PDRectangle.A4.width
                val aspect = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                val pageH = (pageW * aspect).coerceIn(200f, 1600f)
                val newPage = PDPage(PDRectangle(pageW, pageH))
                if (afterPageIndex in 0 until doc.numberOfPages) {
                    doc.pages.insertAfter(newPage, doc.getPage(afterPageIndex))
                } else {
                    doc.addPage(newPage)
                }
                val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                PDPageContentStream(doc, newPage).use { cs ->
                    cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
            }
        } finally {
            bmp.recycle()
        }
    }

    suspend fun insertPagesFromPdf(
        targetFile: File,
        sourcePdfFile: File,
        afterPageIndex: Int,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(targetFile, password ?: "").use { targetDoc ->
            PDDocument.load(sourcePdfFile).use { donorDoc ->
                val combined = PDDocument()
                try {
                    val splitPoint = (afterPageIndex + 1).coerceIn(0, targetDoc.numberOfPages)
                    for (i in 0 until splitPoint) {
                        combined.importPage(targetDoc.getPage(i))
                    }
                    for (i in 0 until donorDoc.numberOfPages) {
                        combined.importPage(donorDoc.getPage(i))
                    }
                    for (i in splitPoint until targetDoc.numberOfPages) {
                        combined.importPage(targetDoc.getPage(i))
                    }
                    AtomicPdfWriter.saveDocumentAtomically(combined, targetFile, verifyPassword = password)
                } finally {
                    combined.close()
                }
            }
        }
    }

    suspend fun extractPages(
        sourceFile: File,
        pageIndices: List<Int>,
        outputFile: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile, password ?: "").use { source ->
            val out = PDDocument()
            try {
                for (idx in pageIndices.sorted().distinct()) {
                    if (idx in 0 until source.numberOfPages) {
                        out.importPage(source.getPage(idx))
                    }
                }
                if (out.numberOfPages == 0) {
                    throw IllegalArgumentException("No valid pages selected for extraction")
                }
                AtomicPdfWriter.saveDocumentAtomically(out, outputFile)
            } finally {
                out.close()
            }
        }
    }

    /**
     * Splits a PDF by explicit page range string (e.g. "1-3, 5, 7-9"), fixed page count, or target max size in MB.
     */
    suspend fun splitPdf(
        sourceFile: File,
        outputDir: File,
        baseName: String,
        mode: SplitMode,
        rangeSpec: String = "1-1",
        fixedPagesPerFile: Int = 5,
        maxFileSizeMb: Float = 5f,
        password: String? = null,
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val outputs = mutableListOf<File>()

        PDDocument.load(sourceFile, password ?: "").use { source ->
            val total = source.numberOfPages
            when (mode) {
                SplitMode.BY_RANGE -> {
                    val chunks = parseRangeGroups(rangeSpec, total)
                    chunks.forEachIndexed { idx, pages ->
                        val outFile = File(outputDir, "${baseName}_part${idx + 1}.pdf")
                        val doc = PDDocument()
                        try {
                            pages.forEach { p -> doc.importPage(source.getPage(p)) }
                            if (doc.numberOfPages > 0) {
                                AtomicPdfWriter.saveDocumentAtomically(doc, outFile)
                                outputs.add(outFile)
                            }
                        } finally {
                            doc.close()
                        }
                    }
                }
                SplitMode.FIXED_PAGE_COUNT -> {
                    val step = fixedPagesPerFile.coerceAtLeast(1)
                    var start = 0
                    var part = 1
                    while (start < total) {
                        val end = (start + step).coerceAtMost(total)
                        val outFile = File(outputDir, "${baseName}_part${part++}.pdf")
                        val doc = PDDocument()
                        try {
                            for (p in start until end) doc.importPage(source.getPage(p))
                            AtomicPdfWriter.saveDocumentAtomically(doc, outFile)
                            outputs.add(outFile)
                        } finally {
                            doc.close()
                        }
                        start = end
                    }
                }
                SplitMode.MAX_FILE_SIZE_MB -> {
                    val limitBytes = (maxFileSizeMb.coerceAtLeast(0.25f) * 1024f * 1024f).toLong()
                    var part = 1
                    var currentDoc = PDDocument()
                    try {
                        for (p in 0 until total) {
                            currentDoc.importPage(source.getPage(p))
                            val probe = ByteArrayOutputStream()
                            currentDoc.save(probe)
                            val size = probe.size().toLong()
                            if (size >= limitBytes && currentDoc.numberOfPages > 1) {
                                // Roll back last page into next chunk
                                currentDoc.removePage(currentDoc.numberOfPages - 1)
                                val outFile = File(outputDir, "${baseName}_part${part++}.pdf")
                                AtomicPdfWriter.saveDocumentAtomically(currentDoc, outFile)
                                outputs.add(outFile)
                                currentDoc.close()
                                currentDoc = PDDocument()
                                currentDoc.importPage(source.getPage(p))
                            }
                        }
                        if (currentDoc.numberOfPages > 0) {
                            val outFile = File(outputDir, "${baseName}_part${part++}.pdf")
                            AtomicPdfWriter.saveDocumentAtomically(currentDoc, outFile)
                            outputs.add(outFile)
                        }
                    } finally {
                        currentDoc.close()
                    }
                }
            }
        }
        outputs
    }

    /**
     * Crops pages with manual crop box selection across single, odd, even, or all pages.
     */
    suspend fun cropPages(
        file: File,
        cropNormalized: PdfRectF,
        scope: CropScope,
        currentPageIndex: Int,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val apply = when (scope) {
                    CropScope.CURRENT_PAGE -> i == currentPageIndex
                    CropScope.ODD_PAGES -> (i + 1) % 2 == 1
                    CropScope.EVEN_PAGES -> (i + 1) % 2 == 0
                    CropScope.ALL_PAGES -> true
                }
                if (!apply) continue
                val page = doc.getPage(i)
                val base = page.cropBox ?: page.mediaBox
                val newBox = PdfAnnotationAndEditEngine.toPdfRect(cropNormalized, base)
                page.cropBox = newBox
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    /**
     * Automatic white-margin detection: scans rendered page bitmap luminance to detect tight content bounds.
     */
    fun detectAutoTrimBounds(bitmap: Bitmap, whiteThreshold: Int = 246, paddingFraction: Float = 0.02f): PdfRectF {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 4 || h <= 4) return PdfRectF(0f, 0f, 1f, 1f)

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0

        val stepX = (w / 320).coerceAtLeast(1)
        val stepY = (h / 420).coerceAtLeast(1)

        var y = 0
        while (y < h) {
            val rowOffset = y * w
            var x = 0
            while (x < w) {
                val c = pixels[rowOffset + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val lum = (r * 299 + g * 587 + b * 114) / 1000
                if (lum < whiteThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += stepX
            }
            y += stepY
        }

        if (minX >= maxX || minY >= maxY) {
            return PdfRectF(0f, 0f, 1f, 1f)
        }

        return PdfRectF(
            left = ((minX.toFloat() / w) - paddingFraction).coerceIn(0f, 0.45f),
            top = ((minY.toFloat() / h) - paddingFraction).coerceIn(0f, 0.45f),
            right = ((maxX.toFloat() / w) + paddingFraction).coerceIn(0.55f, 1f),
            bottom = ((maxY.toFloat() / h) + paddingFraction).coerceIn(0.55f, 1f),
        )
    }

    /**
     * Merges an ordered list of PDFs and images into a single clean output PDF.
     */
    suspend fun mergeSources(
        sources: List<MergeSource>,
        outputFile: File,
        tempDir: File,
    ): File = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) throw IllegalArgumentException("Select at least one file to combine")
        val tempPdfs = mutableListOf<File>()
        val merger = PDFMergerUtility()
        val tempMerged = File(tempDir, "merge_${System.nanoTime()}.pdf")
        try {
            merger.destinationFileName = tempMerged.absolutePath
            for (src in sources) {
                when (src) {
                    is MergeSource.PdfFile -> merger.addSource(src.file)
                    is MergeSource.ImageFile -> {
                        val imgPdf = File(tempDir, "img_tmp_${System.nanoTime()}.pdf")
                        convertSingleImageToPdf(src.file, imgPdf)
                        tempPdfs.add(imgPdf)
                        merger.addSource(imgPdf)
                    }
                }
            }
            merger.mergeDocuments(null)
            PDDocument.load(tempMerged).use { verified ->
                AtomicPdfWriter.saveDocumentAtomically(verified, outputFile)
            }
        } finally {
            tempMerged.delete()
            tempPdfs.forEach { it.delete() }
        }
    }

    private fun convertSingleImageToPdf(imageFile: File, outFile: File) {
        val bmp = decodeExifOrientedBitmap(imageFile)
            ?: throw IllegalArgumentException("Unable to decode image ${imageFile.name}")
        try {
            PDDocument().use { doc ->
                val pageW = PDRectangle.A4.width
                val pageH = (pageW * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))).coerceIn(200f, 1600f)
                val page = PDPage(PDRectangle(pageW, pageH))
                doc.addPage(page)
                val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImg, 0f, 0f, pageW, pageH)
                }
                doc.save(outFile)
            }
        } finally {
            bmp.recycle()
        }
    }

    fun parseRangeGroups(spec: String, totalPages: Int): List<List<Int>> {
        val groups = mutableListOf<List<Int>>()
        for (part in spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
            if (part.contains('-')) {
                val bounds = part.split('-').mapNotNull { it.trim().toIntOrNull() }
                if (bounds.size == 2) {
                    val start = (bounds[0] - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                    val end = (bounds[1] - 1).coerceIn(start, (totalPages - 1).coerceAtLeast(0))
                    groups.add((start..end).toList())
                }
            } else {
                val pageNum = part.toIntOrNull()
                if (pageNum != null && pageNum in 1..totalPages) {
                    groups.add(listOf(pageNum - 1))
                }
            }
        }
        if (groups.isEmpty() && totalPages > 0) {
            groups.add((0 until totalPages).toList())
        }
        return groups
    }

    companion object {
        fun decodeExifOrientedBitmap(file: File, maxDimension: Int = 2400): Bitmap? {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            var sample = 1
            while ((opts.outWidth / sample) > maxDimension || (opts.outHeight / sample) > maxDimension) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null
            val rotation = runCatching {
                val exif = ExifInterface(file.absolutePath)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            }.getOrDefault(0f)
            if (rotation == 0f) return raw
            val m = Matrix().apply { postRotate(rotation) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (rotated !== raw) raw.recycle()
            return rotated
        }
    }
}
