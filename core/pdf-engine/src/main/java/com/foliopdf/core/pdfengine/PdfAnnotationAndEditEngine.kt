package com.foliopdf.core.pdfengine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full PDF Editing, Annotation Persistence, Flattening, Watermarks, Headers/Footers,
 * Bates Numbering, Hyperlinks, Backgrounds, In-Place Text & Image Editing Engine.
 */
@Singleton
class PdfAnnotationAndEditEngine @Inject constructor() {

    /**
     * Flattens all cached overlay annotations + interactive PDF annotations permanently into page content streams.
     */
    suspend fun flattenAnnotationsToCopy(
        sourceFile: File,
        outputFile: File,
        annotations: List<PdfAnnotationPayload>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile, password ?: "").use { doc ->
            val byPage = annotations.groupBy { it.pageIndex }
            for ((pageIndex, pageAnnotations) in byPage) {
                if (pageIndex !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIndex)
                burnAnnotationsOntoPage(doc, page, pageAnnotations)
            }
            // Also flatten existing interactive annotations by removing editable wrappers after baking
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val nonLinks = page.annotations.filter { it !is PDAnnotationLink }
                if (nonLinks.isNotEmpty()) {
                    page.annotations = page.annotations.filterIsInstance<PDAnnotationLink>().toMutableList()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, outputFile, verifyPassword = password)
        }
    }

    /**
     * Persists annotations natively into PDF annotation objects + vector streams (non-destructive save).
     */
    suspend fun persistAnnotationsToPdf(
        file: File,
        annotations: List<PdfAnnotationPayload>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val byPage = annotations.groupBy { it.pageIndex }
            for ((pageIndex, pageAnnotations) in byPage) {
                if (pageIndex !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width
                val pageH = box.height

                val vectorPayloads = mutableListOf<PdfAnnotationPayload>()
                for (ann in pageAnnotations) {
                    when (ann.kind) {
                        "HIGHLIGHT", "UNDERLINE", "STRIKETHROUGH", "SQUIGGLY" -> {
                            val subType = when (ann.kind) {
                                "HIGHLIGHT" -> PDAnnotationTextMarkup.SUB_TYPE_HIGHLIGHT
                                "UNDERLINE" -> PDAnnotationTextMarkup.SUB_TYPE_UNDERLINE
                                "STRIKETHROUGH" -> PDAnnotationTextMarkup.SUB_TYPE_STRIKEOUT
                                else -> PDAnnotationTextMarkup.SUB_TYPE_SQUIGGLY
                            }
                            val pdfRect = toPdfRect(ann.bounds, box)
                            val markup = PDAnnotationTextMarkup(subType).apply {
                                rectangle = pdfRect
                                quadPoints = floatArrayOf(
                                    pdfRect.lowerLeftX, pdfRect.upperRightY,
                                    pdfRect.upperRightX, pdfRect.upperRightY,
                                    pdfRect.lowerLeftX, pdfRect.lowerLeftY,
                                    pdfRect.upperRightX, pdfRect.lowerLeftY,
                                )
                                color = argbToPdColor(ann.colorArgb)
                                constantOpacity = ann.opacity
                                titlePopup = ann.author
                                contents = ann.textContent
                            }
                            page.annotations.add(markup)
                            vectorPayloads.add(ann)
                        }
                        "STICKY_NOTE" -> {
                            val pdfRect = toPdfRect(ann.bounds, box)
                            val note = PDAnnotationText().apply {
                                rectangle = PDRectangle(pdfRect.lowerLeftX, pdfRect.lowerLeftY, 22f, 22f)
                                color = argbToPdColor(ann.colorArgb)
                                titlePopup = ann.author
                                contents = ann.textContent
                                name = PDAnnotationText.NAME_COMMENT
                            }
                            page.annotations.add(note)
                            vectorPayloads.add(ann)
                        }
                        else -> vectorPayloads.add(ann)
                    }
                }
                if (vectorPayloads.isNotEmpty() && pageW > 0 && pageH > 0) {
                    burnAnnotationsOntoPage(doc, page, vectorPayloads)
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    private fun burnAnnotationsOntoPage(
        doc: PDDocument,
        page: PDPage,
        annotations: List<PdfAnnotationPayload>,
    ) {
        val box = page.cropBox ?: page.mediaBox
        val pageW = box.width
        val pageH = box.height

        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            for (ann in annotations) {
                val r = ((ann.colorArgb shr 16) and 0xFF) / 255f
                val g = ((ann.colorArgb shr 8) and 0xFF) / 255f
                val b = (ann.colorArgb and 0xFF) / 255f

                cs.saveGraphicsState()
                val gs = PDExtendedGraphicsState().apply {
                    nonStrokingAlphaConstant = ann.opacity.coerceIn(0.05f, 1f)
                    strokingAlphaConstant = ann.opacity.coerceIn(0.05f, 1f)
                }
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(r, g, b)
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(ann.strokeWidth.coerceIn(0.5f, 36f))

                val rect = toPdfRect(ann.bounds, box)
                when (ann.kind) {
                    "HIGHLIGHT" -> {
                        cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width, rect.height)
                        cs.fill()
                    }
                    "UNDERLINE" -> {
                        cs.setLineWidth(1.5f)
                        cs.moveTo(rect.lowerLeftX, rect.lowerLeftY + 1f)
                        cs.lineTo(rect.upperRightX, rect.lowerLeftY + 1f)
                        cs.stroke()
                    }
                    "STRIKETHROUGH" -> {
                        val midY = rect.lowerLeftY + rect.height / 2f
                        cs.setLineWidth(1.5f)
                        cs.moveTo(rect.lowerLeftX, midY)
                        cs.lineTo(rect.upperRightX, midY)
                        cs.stroke()
                    }
                    "SQUIGGLY" -> {
                        cs.setLineWidth(1.2f)
                        val step = 4f
                        var x = rect.lowerLeftX
                        var up = true
                        cs.moveTo(x, rect.lowerLeftY)
                        while (x < rect.upperRightX) {
                            x = (x + step).coerceAtMost(rect.upperRightX)
                            val y = rect.lowerLeftY + if (up) 2.5f else 0f
                            cs.lineTo(x, y)
                            up = !up
                        }
                        cs.stroke()
                    }
                    "INK", "INK_HIGHLIGHTER" -> {
                        if (ann.points.size >= 2) {
                            val first = ann.points.first()
                            cs.moveTo(box.lowerLeftX + first.first * pageW, box.upperRightY - first.second * pageH)
                            for (i in 1 until ann.points.size) {
                                val pt = ann.points[i]
                                cs.lineTo(box.lowerLeftX + pt.first * pageW, box.upperRightY - pt.second * pageH)
                            }
                            cs.stroke()
                        }
                    }
                    "RECTANGLE", "CLOUD" -> {
                        cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width, rect.height)
                        cs.stroke()
                    }
                    "OVAL" -> {
                        drawEllipse(cs, rect.lowerLeftX, rect.lowerLeftY, rect.width, rect.height)
                        cs.stroke()
                    }
                    "LINE", "ARROW", "MEASURE_DISTANCE" -> {
                        val x1 = rect.lowerLeftX
                        val y1 = rect.upperRightY
                        val x2 = rect.upperRightX
                        val y2 = rect.lowerLeftY
                        cs.moveTo(x1, y1)
                        cs.lineTo(x2, y2)
                        cs.stroke()
                        if (ann.kind == "ARROW") {
                            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                            val head = 10.0
                            cs.moveTo(x2, y2)
                            cs.lineTo((x2 - head * cos(angle - PI / 6)).toFloat(), (y2 - head * sin(angle - PI / 6)).toFloat())
                            cs.moveTo(x2, y2)
                            cs.lineTo((x2 - head * cos(angle + PI / 6)).toFloat(), (y2 - head * sin(angle + PI / 6)).toFloat())
                            cs.stroke()
                        }
                        val label = ann.measurementLabel
                        if (!label.isNullOrBlank()) {
                            drawSingleLineText(cs, label, (x1 + x2) / 2f, (y1 + y2) / 2f + 6f, 9f, PDType1Font.HELVETICA_BOLD)
                        }
                    }
                    "POLYGON", "MEASURE_PERIMETER", "MEASURE_AREA" -> {
                        if (ann.points.size >= 2) {
                            val p0 = ann.points.first()
                            cs.moveTo(box.lowerLeftX + p0.first * pageW, box.upperRightY - p0.second * pageH)
                            for (i in 1 until ann.points.size) {
                                val pt = ann.points[i]
                                cs.lineTo(box.lowerLeftX + pt.first * pageW, box.upperRightY - pt.second * pageH)
                            }
                            if (ann.kind != "MEASURE_PERIMETER") cs.closePath()
                            cs.stroke()
                            ann.measurementLabel?.takeIf { it.isNotBlank() }?.let { lbl ->
                                drawSingleLineText(
                                    cs,
                                    lbl,
                                    box.lowerLeftX + p0.first * pageW,
                                    box.upperRightY - p0.second * pageH + 8f,
                                    9f,
                                    PDType1Font.HELVETICA_BOLD,
                                )
                            }
                        }
                    }
                    "FREE_TEXT", "CALLOUT", "STICKY_NOTE" -> {
                        if (ann.kind == "CALLOUT" || ann.kind == "STICKY_NOTE") {
                            cs.setNonStrokingColor(1f, 0.98f, 0.88f)
                            cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width.coerceAtLeast(90f), rect.height.coerceAtLeast(32f))
                            cs.fillAndStroke()
                            cs.setNonStrokingColor(0.07f, 0.07f, 0.08f)
                        }
                        val safeText = sanitizePdfText(ann.textContent)
                        if (safeText.isNotEmpty()) {
                            drawSingleLineText(
                                cs,
                                safeText.take(120),
                                rect.lowerLeftX + 6f,
                                rect.upperRightY - 14f,
                                11f,
                                PDType1Font.HELVETICA,
                            )
                        }
                    }
                    "STAMP" -> {
                        val imgPath = ann.attachmentPath
                        if (!imgPath.isNullOrBlank() && File(imgPath).exists()) {
                            val bmp = BitmapFactory.decodeFile(imgPath)
                            if (bmp != null) {
                                val pdImg = LosslessFactory.createFromImage(doc, bmp)
                                cs.drawImage(pdImg, rect.lowerLeftX, rect.lowerLeftY, rect.width.coerceAtLeast(60f), rect.height.coerceAtLeast(32f))
                                bmp.recycle()
                            }
                        } else {
                            cs.setLineWidth(2f)
                            cs.addRect(rect.lowerLeftX, rect.lowerLeftY, rect.width.coerceAtLeast(110f), rect.height.coerceAtLeast(36f))
                            cs.stroke()
                            drawSingleLineText(
                                cs,
                                sanitizePdfText(ann.textContent.ifBlank { "APPROVED" }),
                                rect.lowerLeftX + 10f,
                                rect.lowerLeftY + (rect.height.coerceAtLeast(36f) / 2f) - 4f,
                                12f,
                                PDType1Font.HELVETICA_BOLD,
                            )
                        }
                    }
                }
                cs.restoreGraphicsState()
            }
        }
    }

    // --- In-Place Text Editing ---
    suspend fun editOrAddTextBlock(
        file: File,
        pageIndex: Int,
        replaceBoundsNormalized: PdfRectF?,
        newText: String,
        targetPositionNormalized: PdfRectF,
        fontOption: PdfStandardFont,
        fontSizePt: Float,
        colorArgb: Long,
        bold: Boolean,
        italic: Boolean,
        alignment: TextAlignOption,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
            val box = page.cropBox ?: page.mediaBox
            val font = resolveStandardFont(fontOption, bold, italic)

            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                // If replacing existing text block, cleanly mask original region with archival page background
                if (replaceBoundsNormalized != null) {
                    val oldRect = toPdfRect(replaceBoundsNormalized, box)
                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(1f, 1f, 1f)
                    cs.addRect(oldRect.lowerLeftX - 2f, oldRect.lowerLeftY - 2f, oldRect.width + 4f, oldRect.height + 4f)
                    cs.fill()
                    cs.restoreGraphicsState()
                }

                if (newText.isNotBlank()) {
                    val targetRect = toPdfRect(targetPositionNormalized, box)
                    val r = ((colorArgb shr 16) and 0xFF) / 255f
                    val g = ((colorArgb shr 8) and 0xFF) / 255f
                    val b = (colorArgb and 0xFF) / 255f
                    val lineHeight = fontSizePt * 1.28f
                    val maxWidth = targetRect.width.coerceAtLeast(140f)
                    val lines = wrapText(sanitizePdfText(newText), font, fontSizePt, maxWidth)

                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(r, g, b)
                    var y = targetRect.upperRightY - fontSizePt
                    for (line in lines) {
                        val lineW = safeStringWidth(font, line, fontSizePt)
                        val x = when (alignment) {
                            TextAlignOption.LEFT -> targetRect.lowerLeftX
                            TextAlignOption.CENTER -> targetRect.lowerLeftX + ((maxWidth - lineW) / 2f).coerceAtLeast(0f)
                            TextAlignOption.RIGHT -> targetRect.lowerLeftX + (maxWidth - lineW).coerceAtLeast(0f)
                        }
                        drawSingleLineText(cs, line, x, y, fontSizePt, font)
                        y -= lineHeight
                    }
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // --- Image Editing ---
    suspend fun listEmbeddedImages(file: File, pageIndex: Int, password: String? = null): List<PdfEmbeddedImage> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
                val resources = doc.getPage(pageIndex).resources ?: return@withContext emptyList()
                val images = mutableListOf<PdfEmbeddedImage>()
                for (name in resources.xObjectNames) {
                    val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        images.add(
                            PdfEmbeddedImage(
                                id = "${pageIndex}_${name.name}",
                                pageIndex = pageIndex,
                                resourceName = name.name,
                                widthPx = xObj.width,
                                heightPx = xObj.height,
                            )
                        )
                    }
                }
                images
            }
        }

    suspend fun insertImageOnPage(
        file: File,
        pageIndex: Int,
        imageFile: File,
        boundsNormalized: PdfRectF,
        rotationDegrees: Float = 0f,
        opacity: Float = 1f,
        cropNormalized: PdfRectF? = null,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val original = BitmapFactory.decodeFile(imageFile.absolutePath)
            ?: throw IllegalArgumentException("Unable to decode selected image")
        val cropped = if (cropNormalized != null) {
            val l = (cropNormalized.left * original.width).toInt().coerceIn(0, original.width - 1)
            val t = (cropNormalized.top * original.height).toInt().coerceIn(0, original.height - 1)
            val w = ((cropNormalized.right - cropNormalized.left) * original.width).toInt().coerceIn(1, original.width - l)
            val h = ((cropNormalized.bottom - cropNormalized.top) * original.height).toInt().coerceIn(1, original.height - t)
            Bitmap.createBitmap(original, l, t, w, h)
        } else {
            original
        }
        val transformed = if (rotationDegrees % 360f != 0f) {
            val m = android.graphics.Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, m, true)
        } else {
            cropped
        }

        try {
            PDDocument.load(file, password ?: "").use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val box = page.cropBox ?: page.mediaBox
                val rect = toPdfRect(boundsNormalized, box)
                val pdImg = LosslessFactory.createFromImage(doc, transformed)

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    if (opacity < 0.99f) {
                        val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = opacity.coerceIn(0.05f, 1f) }
                        cs.setGraphicsStateParameters(gs)
                    }
                    cs.drawImage(pdImg, rect.lowerLeftX, rect.lowerLeftY, rect.width.coerceAtLeast(24f), rect.height.coerceAtLeast(24f))
                    cs.restoreGraphicsState()
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
            }
        } finally {
            if (transformed !== cropped) transformed.recycle()
            if (cropped !== original) cropped.recycle()
            original.recycle()
        }
    }

    suspend fun replaceEmbeddedImage(
        file: File,
        pageIndex: Int,
        resourceName: String,
        replacementImageFile: File,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val bmp = BitmapFactory.decodeFile(replacementImageFile.absolutePath)
            ?: throw IllegalArgumentException("Unable to decode replacement image")
        try {
            PDDocument.load(file, password ?: "").use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val resources = page.resources
                val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                resources.put(COSName.getPDFName(resourceName), pdImg)
                AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
            }
        } finally {
            bmp.recycle()
        }
    }

    // --- Hyperlinks ---
    suspend fun listHyperlinks(file: File, pageIndex: Int, password: String? = null): List<HyperlinkInfo> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
                val page = doc.getPage(pageIndex)
                val box = page.cropBox ?: page.mediaBox
                page.annotations.mapIndexedNotNull { idx, ann ->
                    if (ann is PDAnnotationLink) {
                        val uri = (ann.action as? PDActionURI)?.uri ?: return@mapIndexedNotNull null
                        val r = ann.rectangle ?: return@mapIndexedNotNull null
                        HyperlinkInfo(
                            index = idx,
                            pageIndex = pageIndex,
                            uri = uri,
                            boundsNormalized = fromPdfRect(r, box),
                        )
                    } else null
                }
            }
        }

    suspend fun addHyperlink(
        file: File,
        pageIndex: Int,
        url: String,
        labelText: String?,
        boundsNormalized: PdfRectF,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val normalizedUrl = if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) url else "https://$url"
        PDDocument.load(file, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
            val box = page.cropBox ?: page.mediaBox
            val rect = toPdfRect(boundsNormalized, box)

            val link = PDAnnotationLink().apply {
                rectangle = rect
                action = PDActionURI().apply { uri = normalizedUrl }
                borderStyle = PDBorderStyleDictionary().apply {
                    width = 0.75f
                    style = PDBorderStyleDictionary.STYLE_UNDERLINE
                }
                color = argbToPdColor(0xFF1A56DBL)
            }
            page.annotations.add(link)

            if (!labelText.isNullOrBlank()) {
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(0.10f, 0.34f, 0.86f)
                    drawSingleLineText(cs, sanitizePdfText(labelText), rect.lowerLeftX + 2f, rect.lowerLeftY + 4f, 11f, PDType1Font.HELVETICA)
                    cs.setStrokingColor(0.10f, 0.34f, 0.86f)
                    cs.setLineWidth(0.75f)
                    cs.moveTo(rect.lowerLeftX + 2f, rect.lowerLeftY + 2f)
                    cs.lineTo(rect.upperRightX - 2f, rect.lowerLeftY + 2f)
                    cs.stroke()
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun removeHyperlink(file: File, pageIndex: Int, annotationIndex: Int, password: String? = null): File =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val anns = page.annotations.toMutableList()
                if (annotationIndex in anns.indices) {
                    anns.removeAt(annotationIndex)
                    page.annotations = anns
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
            }
        }

    // --- Watermarks ---
    suspend fun addWatermark(
        file: File,
        config: WatermarkConfig,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val watermarkImg: PDImageXObject? = config.imagePath?.takeIf { File(it).exists() }?.let { path ->
                val bmp = BitmapFactory.decodeFile(path)
                bmp?.let {
                    val img = LosslessFactory.createFromImage(doc, it)
                    it.recycle()
                    img
                }
            }

            val r = ((config.colorArgb shr 16) and 0xFF) / 255f
            val g = ((config.colorArgb shr 8) and 0xFF) / 255f
            val b = (config.colorArgb and 0xFF) / 255f
            val rad = Math.toRadians(config.angleDegrees.toDouble())
            val font = PDType1Font.HELVETICA_BOLD
            val safeText = filterEncodableForFont(sanitizePdfText(config.text), font).trim()

            for (i in 0 until doc.numberOfPages) {
                if (config.pageIndices != null && i !in config.pageIndices) continue
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = config.opacity.coerceIn(0.04f, 1f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    if (watermarkImg != null) {
                        val w = box.width * 0.45f
                        val h = w * (watermarkImg.height.toFloat() / watermarkImg.width.toFloat().coerceAtLeast(1f))
                        val cx = box.lowerLeftX + box.width / 2f
                        val cy = box.lowerLeftY + box.height / 2f
                        cs.transform(Matrix.getTranslateInstance(cx, cy))
                        cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
                        cs.drawImage(watermarkImg, -w / 2f, -h / 2f, w, h)
                    } else if (safeText.isNotEmpty()) {
                        cs.setNonStrokingColor(r, g, b)
                        val textW = safeStringWidth(font, safeText, config.fontSizePt)
                        val positions = if (config.tiled) {
                            listOf(
                                0.25f to 0.25f, 0.75f to 0.25f,
                                0.50f to 0.50f,
                                0.25f to 0.75f, 0.75f to 0.75f,
                            )
                        } else {
                            listOf(0.50f to 0.50f)
                        }
                        for ((fx, fy) in positions) {
                            val cx = box.lowerLeftX + box.width * fx
                            val cy = box.lowerLeftY + box.height * fy
                            cs.beginText()
                            cs.setFont(font, config.fontSizePt)
                            val matrix = Matrix.getTranslateInstance(cx, cy)
                            matrix.concatenate(Matrix.getRotateInstance(rad, 0f, 0f))
                            matrix.concatenate(Matrix.getTranslateInstance(-textW / 2f, -config.fontSizePt / 3f))
                            cs.setTextMatrix(matrix)
                            runCatching { cs.showText(safeText) }
                            cs.endText()
                        }
                    }
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // --- Headers, Footers & Page Numbers ---
    suspend fun applyHeadersAndFooters(
        file: File,
        config: HeaderFooterConfig,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val total = doc.numberOfPages
            val font = PDType1Font.HELVETICA
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val topY = box.upperRightY - config.marginPt
                val bottomY = box.lowerLeftY + config.marginPt - config.fontSizePt / 2f

                val pageNumText = if (config.includePageNumbers) {
                    if (config.includeTotalPages) "${config.pageNumberPrefix}${i + 1} of $total"
                    else "${config.pageNumberPrefix}${i + 1}"
                } else ""

                val fCenter = config.footerCenter.ifBlank { pageNumText }

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(0.32f, 0.34f, 0.37f)
                    drawAlignedHeaderFooter(cs, font, config.fontSizePt, config.headerLeft, config.headerCenter, config.headerRight, box, config.marginPt, topY)
                    drawAlignedHeaderFooter(cs, font, config.fontSizePt, config.footerLeft, fCenter, config.footerRight, box, config.marginPt, bottomY)
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // --- Bates Numbering ---
    suspend fun applyBatesNumbering(
        file: File,
        config: BatesConfig,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val font = PDType1Font.COURIER_BOLD
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val seq = (config.startNumber + i).toString().padStart(config.digitCount.coerceIn(3, 12), '0')
                val stamp = filterEncodableForFont(sanitizePdfText("${config.prefix}$seq${config.suffix}"), font)
                val textW = safeStringWidth(font, stamp, config.fontSizePt)
                val x = box.upperRightX - 24f - textW
                val y = if (config.topRight) box.upperRightY - 24f else box.lowerLeftY + 18f

                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setNonStrokingColor(0.12f, 0.13f, 0.15f)
                    drawSingleLineText(cs, stamp, x, y, config.fontSizePt, font)
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // --- Page Background ---
    suspend fun applyPageBackground(
        file: File,
        config: PageBackgroundConfig,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val bgImg: PDImageXObject? = config.imagePath?.takeIf { File(it).exists() }?.let { path ->
                val bmp = BitmapFactory.decodeFile(path)
                bmp?.let {
                    val img = JPEGFactory.createFromImage(doc, it, 0.85f)
                    it.recycle()
                    img
                }
            }

            for (i in 0 until doc.numberOfPages) {
                if (config.pageIndices != null && i !in config.pageIndices) continue
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.PREPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = config.opacity.coerceIn(0.05f, 1f)
                    }
                    cs.setGraphicsStateParameters(gs)
                    if (bgImg != null) {
                        cs.drawImage(bgImg, box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                    } else if (config.colorArgb != null) {
                        val r = ((config.colorArgb shr 16) and 0xFF) / 255f
                        val g = ((config.colorArgb shr 8) and 0xFF) / 255f
                        val b = (config.colorArgb and 0xFF) / 255f
                        cs.setNonStrokingColor(r, g, b)
                        cs.addRect(box.lowerLeftX, box.lowerLeftY, box.width, box.height)
                        cs.fill()
                    }
                    cs.restoreGraphicsState()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    private fun drawAlignedHeaderFooter(
        cs: PDPageContentStream,
        font: PDType1Font,
        size: Float,
        left: String,
        center: String,
        right: String,
        box: PDRectangle,
        margin: Float,
        y: Float,
    ) {
        if (left.isNotBlank()) {
            drawSingleLineText(cs, left, box.lowerLeftX + margin, y, size, font)
        }
        if (center.isNotBlank()) {
            val s = filterEncodableForFont(sanitizePdfText(center), font)
            val w = safeStringWidth(font, s, size)
            drawSingleLineText(cs, s, box.lowerLeftX + (box.width - w) / 2f, y, size, font)
        }
        if (right.isNotBlank()) {
            val s = filterEncodableForFont(sanitizePdfText(right), font)
            val w = safeStringWidth(font, s, size)
            drawSingleLineText(cs, s, box.upperRightX - margin - w, y, size, font)
        }
    }

    private fun drawSingleLineText(
        cs: PDPageContentStream,
        text: String,
        x: Float,
        y: Float,
        fontSize: Float,
        font: PDType1Font,
    ) {
        val safe = filterEncodableForFont(sanitizePdfText(text), font).replace('\n', ' ').trim()
        if (safe.isEmpty()) return
        cs.beginText()
        cs.setFont(font, fontSize)
        cs.newLineAtOffset(x, y)
        runCatching { cs.showText(safe) }
        cs.endText()
    }

    private fun drawEllipse(cs: PDPageContentStream, x: Float, y: Float, w: Float, h: Float) {
        val magic = 0.55228475f
        val rx = w / 2f
        val ry = h / 2f
        val cx = x + rx
        val cy = y + ry
        val ox = rx * magic
        val oy = ry * magic
        cs.moveTo(cx - rx, cy)
        cs.curveTo(cx - rx, cy + oy, cx - ox, cy + ry, cx, cy + ry)
        cs.curveTo(cx + ox, cy + ry, cx + rx, cy + oy, cx + rx, cy)
        cs.curveTo(cx + rx, cy - oy, cx + ox, cy - ry, cx, cy - ry)
        cs.curveTo(cx - ox, cy - ry, cx - rx, cy - oy, cx - rx, cy)
        cs.closePath()
    }

    companion object {
        fun toPdfRect(norm: PdfRectF, box: PDRectangle): PDRectangle {
            val left = box.lowerLeftX + norm.left.coerceIn(0f, 1f) * box.width
            val right = box.lowerLeftX + norm.right.coerceIn(0f, 1f) * box.width
            val top = box.upperRightY - norm.top.coerceIn(0f, 1f) * box.height
            val bottom = box.upperRightY - norm.bottom.coerceIn(0f, 1f) * box.height
            val llx = minOf(left, right)
            val lly = minOf(top, bottom)
            val w = kotlin.math.abs(right - left).coerceAtLeast(4f)
            val h = kotlin.math.abs(top - bottom).coerceAtLeast(4f)
            return PDRectangle(llx, lly, w, h)
        }

        fun fromPdfRect(rect: PDRectangle, box: PDRectangle): PdfRectF {
            val w = box.width.coerceAtLeast(1f)
            val h = box.height.coerceAtLeast(1f)
            return PdfRectF(
                left = ((rect.lowerLeftX - box.lowerLeftX) / w).coerceIn(0f, 1f),
                top = ((box.upperRightY - rect.upperRightY) / h).coerceIn(0f, 1f),
                right = ((rect.upperRightX - box.lowerLeftX) / w).coerceIn(0f, 1f),
                bottom = ((box.upperRightY - rect.lowerLeftY) / h).coerceIn(0f, 1f),
            )
        }

        fun argbToPdColor(argb: Long): PDColor {
            val r = ((argb shr 16) and 0xFF) / 255f
            val g = ((argb shr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f
            return PDColor(floatArrayOf(r, g, b), PDDeviceRGB.INSTANCE)
        }

        fun resolveStandardFont(option: PdfStandardFont, bold: Boolean, italic: Boolean): PDType1Font =
            when (option) {
                PdfStandardFont.HELVETICA -> when {
                    bold && italic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
                    bold -> PDType1Font.HELVETICA_BOLD
                    italic -> PDType1Font.HELVETICA_OBLIQUE
                    else -> PDType1Font.HELVETICA
                }
                PdfStandardFont.TIMES -> when {
                    bold && italic -> PDType1Font.TIMES_BOLD_ITALIC
                    bold -> PDType1Font.TIMES_BOLD
                    italic -> PDType1Font.TIMES_ITALIC
                    else -> PDType1Font.TIMES_ROMAN
                }
                PdfStandardFont.COURIER -> when {
                    bold && italic -> PDType1Font.COURIER_BOLD_OBLIQUE
                    bold -> PDType1Font.COURIER_BOLD
                    italic -> PDType1Font.COURIER_OBLIQUE
                    else -> PDType1Font.COURIER
                }
            }

        fun sanitizePdfText(input: String): String {
            // Strictly map typography & whitespace to guaranteed Standard-14 AFM glyphs (never NBSP/softhyphen)
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when {
                    ch in '\u0020'..'\u007E' -> sb.append(ch)
                    ch == '\u00A0' || ch == '\u2007' || ch == '\u202F' -> sb.append(' ')
                    ch == '\u00AD' || ch == '\u2010' || ch == '\u2011' || ch == '\u2012' || ch == '\u2013' || ch == '\u2014' || ch == '\u2212' -> sb.append('-')
                    ch == '\u2018' || ch == '\u2019' || ch == '\u201A' || ch == '\u00B4' -> sb.append('\'')
                    ch == '\u201C' || ch == '\u201D' || ch == '\u201E' || ch == '\u00AB' || ch == '\u00BB' -> sb.append('"')
                    ch == '\u2022' || ch == '\u00B7' || ch == '\u25CF' || ch == '\u25AA' -> sb.append('*')
                    ch == '\u2026' -> sb.append("...")
                    ch == '\u2192' -> sb.append("->")
                    ch == '\u2190' -> sb.append("<-")
                    ch == '\u2713' || ch == '\u2714' -> sb.append("[x]")
                    ch == '\t' -> sb.append("    ")
                    ch == '\n' || ch == '\r' -> sb.append('\n')
                    ch in '\u00C0'..'\u00FF' && ch != '\u00D7' && ch != '\u00F7' && ch != '\u00D0' && ch != '\u00F0' && ch != '\u00DE' && ch != '\u00FE' -> sb.append(ch)
                    else -> sb.append(' ')
                }
            }
            return sb.toString()
        }

        fun safeStringWidth(font: PDType1Font, text: String, fontSize: Float): Float {
            return runCatching { (font.getStringWidth(text) / 1000f) * fontSize }
                .getOrElse { text.length * fontSize * 0.54f }
        }

        fun filterEncodableForFont(text: String, font: PDType1Font): String {
            if (text.isEmpty()) return ""
            if (runCatching { font.encode(text) }.isSuccess) return text
            val sb = StringBuilder(text.length)
            for (ch in text) {
                val s = ch.toString()
                if (runCatching { font.encode(s) }.isSuccess) sb.append(ch)
                else sb.append(' ')
            }
            return sb.toString()
        }

        fun wrapText(text: String, font: PDType1Font, fontSize: Float, maxWidthPt: Float): List<String> {
            val result = mutableListOf<String>()
            val cleanText = filterEncodableForFont(sanitizePdfText(text), font)
            for (rawParagraph in cleanText.split('\n')) {
                val words = rawParagraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.isEmpty()) {
                    result.add("")
                    continue
                }
                var current = StringBuilder()
                for (word in words) {
                    val candidate = if (current.isEmpty()) word else "$current $word"
                    val width = safeStringWidth(font, candidate, fontSize)
                    if (width <= maxWidthPt || current.isEmpty()) {
                        current = StringBuilder(candidate)
                    } else {
                        result.add(current.toString())
                        current = StringBuilder(word)
                    }
                }
                if (current.isNotEmpty()) result.add(current.toString())
            }
            return result
        }
    }
}
