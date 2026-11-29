package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device ML Kit OCR engine that converts scanned images or non-selectable PDF pages
 * into fully searchable, text-selectable PDFs by embedding an invisible positioned text layer (RenderingMode.NEITHER).
 */
@Singleton
class PdfOcrEngine @Inject constructor(
    private val tileRenderer: PdfTileRenderer,
) {
    /**
     * Runs ML Kit OCR across a PDF and injects an invisible searchable text layer directly into every page.
     */
    suspend fun makePdfSearchable(
        sourcePdf: File,
        outputPdf: File,
        password: String? = null,
        onProgress: (currentPage: Int, totalPages: Int, wordsSoFar: Int) -> Unit = { _, _, _ -> },
    ): OcrResult = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        var totalWords = 0
        var pagesProcessed = 0

        try {
            PDDocument.load(sourcePdf, password ?: "").use { doc ->
                val pageCount = doc.numberOfPages
                for (pageIndex in 0 until pageCount) {
                    val bmp = tileRenderer.renderStandalonePageForExport(sourcePdf, pageIndex, dpi = 200, password = password)
                        ?: continue
                    try {
                        val recognized = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                        val page = doc.getPage(pageIndex)
                        val wordsOnPage = writeInvisibleTextLayer(doc, page, bmp.width, bmp.height, recognized)
                        totalWords += wordsOnPage
                        pagesProcessed++
                        onProgress(pageIndex + 1, pageCount, totalWords)
                    } finally {
                        bmp.recycle()
                    }
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, outputPdf, verifyPassword = password)
            }
        } finally {
            recognizer.close()
        }

        OcrResult(
            pagesProcessed = pagesProcessed,
            totalWordsRecognized = totalWords,
            outputFile = outputPdf,
        )
    }

    /**
     * Converts a batch of scanned images into a single searchable OCR PDF with invisible text layer.
     */
    suspend fun createSearchablePdfFromImages(
        imageFiles: List<File>,
        outputPdf: File,
        onProgress: (currentPage: Int, totalPages: Int, wordsSoFar: Int) -> Unit = { _, _, _ -> },
    ): OcrResult = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        var totalWords = 0
        var pagesProcessed = 0

        try {
            PDDocument().use { doc ->
                for ((idx, imgFile) in imageFiles.withIndex()) {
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

                        val recognized = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                        totalWords += writeInvisibleTextLayer(doc, page, bmp.width, bmp.height, recognized)
                        pagesProcessed++
                        onProgress(idx + 1, imageFiles.size, totalWords)
                    } finally {
                        bmp.recycle()
                    }
                }
                if (doc.numberOfPages == 0) {
                    doc.addPage(PDPage(PDRectangle.A4))
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, outputPdf)
            }
        } finally {
            recognizer.close()
        }

        OcrResult(
            pagesProcessed = pagesProcessed,
            totalWordsRecognized = totalWords,
            outputFile = outputPdf,
        )
    }

    suspend fun recognizeTextFromBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text
        } finally {
            recognizer.close()
        }
    }

    private fun writeInvisibleTextLayer(
        doc: PDDocument,
        page: PDPage,
        imgWidth: Int,
        imgHeight: Int,
        visionText: com.google.mlkit.vision.text.Text,
    ): Int {
        val box = page.cropBox ?: page.mediaBox
        val scaleX = box.width / imgWidth.toFloat().coerceAtLeast(1f)
        val scaleY = box.height / imgHeight.toFloat().coerceAtLeast(1f)
        val font = PDType1Font.HELVETICA
        var wordCount = 0

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.saveGraphicsState()
            cs.setRenderingMode(RenderingMode.NEITHER) // Invisible, selectable & searchable PDF text layer

            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    val safeLine = PdfAnnotationAndEditEngine.filterEncodableForFont(
                        PdfAnnotationAndEditEngine.sanitizePdfText(line.text),
                        font,
                    ).replace('\n', ' ').trim()
                    if (safeLine.isEmpty()) continue
                    wordCount += line.elements.size
                    val rect = line.boundingBox ?: continue
                    val pdfX = box.lowerLeftX + rect.left * scaleX
                    val pdfH = (rect.height() * scaleY).coerceIn(6f, 48f)
                    val pdfY = box.upperRightY - rect.bottom * scaleY
                    val targetW = (rect.width() * scaleX).coerceAtLeast(8f)
                    val naturalW = PdfAnnotationAndEditEngine.safeStringWidth(font, safeLine, pdfH).coerceAtLeast(1f)
                    val hScalePercent = ((targetW / naturalW) * 100f).coerceIn(30f, 300f)

                    cs.beginText()
                    cs.setFont(font, pdfH)
                    cs.setHorizontalScaling(hScalePercent)
                    cs.newLineAtOffset(pdfX, pdfY)
                    runCatching { cs.showText(safeLine) }
                    cs.endText()
                }
            }
            cs.restoreGraphicsState()
        }
        return wordCount
    }
}
