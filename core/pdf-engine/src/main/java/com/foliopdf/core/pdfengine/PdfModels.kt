package com.foliopdf.core.pdfengine

import java.io.File

data class PdfRectF(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class PdfDocumentMetadata(
    val pageCount: Int,
    val isEncrypted: Boolean,
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val producer: String,
    val fileSizeBytes: Long,
    val pdfVersion: Float,
    val createdAtMs: Long? = null,
    val modifiedAtMs: Long? = null,
    val pageWidthPt: Float = 0f,
    val pageHeightPt: Float = 0f,
)

data class PdfPageDimension(
    val pageIndex: Int,
    val widthPt: Float,
    val heightPt: Float,
    val rotation: Int,
)

data class PdfOutlineNode(
    val title: String,
    val pageIndex: Int,
    val children: List<PdfOutlineNode> = emptyList(),
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val matchIndexOnPage: Int,
    val snippet: String,
    val matchStartInSnippet: Int,
    val matchEndInSnippet: Int,
    val boundsNormalized: PdfRectF?,
)

data class PdfTextBlock(
    val id: String,
    val pageIndex: Int,
    val text: String,
    val boundsNormalized: PdfRectF,
    val fontSizePt: Float,
    val fontName: String,
    val isBold: Boolean,
    val isItalic: Boolean,
)

data class PdfEmbeddedImage(
    val id: String,
    val pageIndex: Int,
    val resourceName: String,
    val widthPx: Int,
    val heightPx: Int,
)

data class ReflowBlock(
    val text: String,
    val isHeading: Boolean,
    val headingLevel: Int = 0,
)

data class PdfReflowPage(
    val pageIndex: Int,
    val blocks: List<ReflowBlock>,
)

data class TtsSentence(
    val pageIndex: Int,
    val sentenceIndex: Int,
    val text: String,
)

enum class PdfFieldType {
    TEXT,
    CHECKBOX,
    RADIO,
    DROPDOWN,
    LIST,
    SIGNATURE,
    OTHER,
}

data class PdfFormFieldInfo(
    val fullyQualifiedName: String,
    val displayLabel: String,
    val type: PdfFieldType,
    val value: String,
    val options: List<String>,
    val isReadOnly: Boolean,
    val pageIndex: Int,
    val boundsNormalized: PdfRectF?,
)

data class PdfSignatureInfo(
    val name: String,
    val signerName: String,
    val reason: String,
    val location: String,
    val signDateMs: Long?,
    val filter: String,
    val subFilter: String,
    val certSubject: String,
    val certIssuer: String,
    val certValidFromMs: Long?,
    val certValidToMs: Long?,
    val isSignatureValid: Boolean,
    val coversWholeDocument: Boolean,
    val verificationNote: String,
)

enum class CompressionPreset(
    val label: String,
    val description: String,
    val maxImageDimension: Int,
    val jpegQuality: Int,
    val stripMetadata: Boolean,
) {
    LOW("Low Compression", "High visual fidelity, light file reduction", 2048, 86, false),
    MEDIUM("Balanced", "Recommended for email and cloud sharing", 1440, 66, true),
    HIGH("Maximum Compression", "Smallest file size for quick delivery", 960, 44, true),
}

data class CompressionResult(
    val originalBytes: Long,
    val compressedBytes: Long,
    val outputFile: File,
) {
    val savedPercent: Int
        get() = if (originalBytes <= 0L) 0 else (((originalBytes - compressedBytes).coerceAtLeast(0L) * 100L) / originalBytes).toInt()
}

enum class SplitMode(val label: String) {
    BY_RANGE("Page Range"),
    FIXED_PAGE_COUNT("Fixed Pages"),
    MAX_FILE_SIZE_MB("Target Size (MB)"),
}

enum class CropScope(val label: String) {
    CURRENT_PAGE("Current Page"),
    ODD_PAGES("Odd Pages"),
    EVEN_PAGES("Even Pages"),
    ALL_PAGES("All Pages"),
}

enum class TextAlignOption(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class PdfStandardFont(val label: String) {
    HELVETICA("Helvetica"),
    TIMES("Times"),
    COURIER("Courier"),
}

data class WatermarkConfig(
    val text: String = "CONFIDENTIAL",
    val imagePath: String? = null,
    val fontSizePt: Float = 44f,
    val opacity: Float = 0.22f,
    val angleDegrees: Float = 45f,
    val colorArgb: Long = 0xFF5F6368L,
    val pageIndices: Set<Int>? = null, // null = all pages
    val tiled: Boolean = false,
)

data class HeaderFooterConfig(
    val headerLeft: String = "",
    val headerCenter: String = "",
    val headerRight: String = "",
    val footerLeft: String = "",
    val footerCenter: String = "",
    val footerRight: String = "",
    val includePageNumbers: Boolean = true,
    val pageNumberPrefix: String = "Page ",
    val includeTotalPages: Boolean = true,
    val fontSizePt: Float = 10f,
    val marginPt: Float = 28f,
)

data class BatesConfig(
    val prefix: String = "DOC-",
    val startNumber: Int = 1,
    val digitCount: Int = 6,
    val suffix: String = "",
    val fontSizePt: Float = 10f,
    val topRight: Boolean = false, // false = bottom-right
)

data class PageBackgroundConfig(
    val colorArgb: Long? = 0xFFF6EFE0L,
    val imagePath: String? = null,
    val opacity: Float = 1f,
    val pageIndices: Set<Int>? = null,
)

data class HyperlinkInfo(
    val index: Int,
    val pageIndex: Int,
    val uri: String,
    val boundsNormalized: PdfRectF,
)

data class RedactionTarget(
    val pageIndex: Int,
    val boundsNormalized: PdfRectF,
    val label: String = "",
)

data class RedactionResult(
    val pagesRedacted: Int,
    val regionsBurned: Int,
    val textOperatorsRemoved: Int,
    val verifiedClean: Boolean,
)

data class EncryptionPermissions(
    val userPassword: String,
    val ownerPassword: String,
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = true,
    val allowEditing: Boolean = false,
)

data class DiffLine(
    val type: DiffLineType,
    val text: String,
)

enum class DiffLineType {
    UNCHANGED,
    ADDED,
    REMOVED,
}

data class PageDiffSummary(
    val pageIndex: Int,
    val addedCount: Int,
    val removedCount: Int,
    val visualDifferencePercent: Float,
    val diffLines: List<DiffLine>,
    val visualDiffImagePath: String?,
)

data class DocumentDiffReport(
    val leftName: String,
    val rightName: String,
    val leftPageCount: Int,
    val rightPageCount: Int,
    val pages: List<PageDiffSummary>,
)

data class OcrResult(
    val pagesProcessed: Int,
    val totalWordsRecognized: Int,
    val outputFile: File,
)

sealed class MergeSource {
    data class PdfFile(val file: File, val label: String) : MergeSource()
    data class ImageFile(val file: File, val label: String) : MergeSource()
}

data class PdfAnnotationPayload(
    val pageIndex: Int,
    val kind: String,
    val author: String,
    val colorArgb: Long,
    val opacity: Float,
    val strokeWidth: Float,
    val textContent: String,
    val bounds: PdfRectF,
    val points: List<Pair<Float, Float>>,
    val attachmentPath: String? = null,
    val measurementLabel: String? = null,
)
