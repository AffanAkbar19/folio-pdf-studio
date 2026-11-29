package com.foliopdf.feature.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.repository.DocumentRepository
import com.foliopdf.core.pdfengine.PdfConversionAndCompressionEngine
import com.foliopdf.core.pdfengine.PdfOcrEngine
import com.foliopdf.core.pdfengine.PdfPageOrganizerEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject

data class ScannedPageDraft(
    val id: String = UUID.randomUUID().toString(),
    val originalPath: String,
    val processedPath: String,
    val filter: ScanFilterMode = ScanFilterMode.MAGIC_COLOR,
    val corners: List<PointF> = ScanImageEnhancer.defaultCorners(),
)

data class ScannerStudioUiState(
    val scannedPages: List<ScannedPageDraft> = emptyList(),
    val activeFilter: ScanFilterMode = ScanFilterMode.MAGIC_COLOR,
    val autoOcrOnSave: Boolean = true,
    val isBusy: Boolean = false,
    val busyTitle: String = "",
    val busyMessage: String = "",
    val progress: Float? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

@HiltViewModel
class ScannerStudioViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentRepo: DocumentRepository,
    private val conversionEngine: PdfConversionAndCompressionEngine,
    private val ocrEngine: PdfOcrEngine,
) : ViewModel() {

    private val _state = MutableStateFlow(ScannerStudioUiState())
    val state: StateFlow<ScannerStudioUiState> = _state.asStateFlow()

    private val scanWorkDir: File
        get() = File(context.cacheDir, "scan_drafts").apply { mkdirs() }

    init {
        runCatching {
            if (!PDFBoxResourceLoader.isReady()) {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
        }
    }

    private fun sanitizeFileBase(raw: String, fallback: String): String =
        raw.trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifBlank { fallback }

    fun setAutoOcrOnSave(enabled: Boolean) {
        _state.update { it.copy(autoOcrOnSave = enabled) }
    }

    fun addCapturedScanFile(rawFile: File) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Enhancing Scan", busyMessage = "Detecting edges & applying filter...", progress = null) }
            runCatching {
                val filter = _state.value.activeFilter
                val draft = withContext(Dispatchers.IO) {
                    val bmp = PdfPageOrganizerEngine.decodeExifOrientedBitmap(rawFile, maxDimension = 2000)
                        ?: throw IllegalStateException("Unable to decode captured page")
                    try {
                        val corners = ScanImageEnhancer.detectDocumentCorners(bmp)
                        val warped = ScanImageEnhancer.applyPerspectiveWarp(bmp, corners)
                        val filtered = ScanImageEnhancer.applyFilter(warped, filter)
                        val outFile = File(scanWorkDir, "proc_${System.nanoTime()}.jpg")
                        FileOutputStream(outFile).use { filtered.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        warped.recycle()
                        filtered.recycle()
                        ScannedPageDraft(
                            originalPath = rawFile.absolutePath,
                            processedPath = outFile.absolutePath,
                            filter = filter,
                            corners = corners,
                        )
                    } finally {
                        bmp.recycle()
                    }
                }
                _state.update { it.copy(scannedPages = it.scannedPages + draft, isBusy = false) }
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Scan processing failed") }
            }
        }
    }

    fun addScannedUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                copyUriToWorkFile(uri, "cam_${System.nanoTime()}.jpg")
            }.onSuccess { file ->
                addCapturedScanFile(file)
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Unable to import selected image") }
            }
        }
    }

    fun applyFilterToAllScans(filter: ScanFilterMode) {
        _state.update { it.copy(activeFilter = filter) }
        val current = _state.value.scannedPages
        if (current.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Applying Filter", busyMessage = filter.label, progress = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    current.map { draft ->
                        val orig = PdfPageOrganizerEngine.decodeExifOrientedBitmap(File(draft.originalPath), maxDimension = 2000)
                            ?: return@map draft
                        try {
                            val warped = ScanImageEnhancer.applyPerspectiveWarp(orig, draft.corners)
                            val filtered = ScanImageEnhancer.applyFilter(warped, filter)
                            val outFile = File(scanWorkDir, "proc_${System.nanoTime()}.jpg")
                            FileOutputStream(outFile).use { filtered.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                            warped.recycle()
                            filtered.recycle()
                            draft.copy(processedPath = outFile.absolutePath, filter = filter)
                        } finally {
                            orig.recycle()
                        }
                    }
                }
            }.onSuccess { updated ->
                _state.update { it.copy(scannedPages = updated, isBusy = false) }
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Filter processing failed") }
            }
        }
    }

    fun removeScanPage(id: String) {
        _state.update { st -> st.copy(scannedPages = st.scannedPages.filterNot { it.id == id }) }
    }

    fun clearScanDrafts() {
        _state.update { it.copy(scannedPages = emptyList()) }
    }

    fun saveScannedBatchToPdf(
        outputTitle: String,
        onSaved: (DocumentItem) -> Unit,
    ) {
        val drafts = _state.value.scannedPages
        if (drafts.isEmpty()) return
        val runOcr = _state.value.autoOcrOnSave
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusy = true,
                    busyTitle = if (runOcr) "Building Searchable PDF" else "Creating PDF",
                    busyMessage = "Processing ${drafts.size} page(s)...",
                    progress = 0f,
                )
            }
            runCatching {
                val displayTitle = outputTitle.trim().removeSuffix(".pdf").ifBlank { "Scan_${System.currentTimeMillis()}" }
                val safeName = "${sanitizeFileBase(displayTitle, "Scan")}.pdf"
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, safeName)
                val imgFiles = drafts.map { File(it.processedPath) }

                val wordsFound = if (runOcr) {
                    val res = ocrEngine.createSearchablePdfFromImages(imgFiles, outFile) { cur, total, words ->
                        _state.update { st ->
                            st.copy(
                                busyMessage = "OCR Page $cur of $total · $words words recognized",
                                progress = cur.toFloat() / total.coerceAtLeast(1),
                            )
                        }
                    }
                    res.totalWordsRecognized
                } else {
                    conversionEngine.createPdfFromImages(imgFiles, outFile)
                    0
                }

                val doc = documentRepo.registerLocalPdf(outFile, title = displayTitle, pageCount = imgFiles.size)
                _state.update {
                    it.copy(
                        scannedPages = emptyList(),
                        isBusy = false,
                        progress = null,
                        statusMessage = if (runOcr) "Saved searchable PDF ($wordsFound words indexed)" else "Saved ${outFile.name}",
                    )
                }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, progress = null, errorMessage = err.message ?: "Failed to save scan") }
            }
        }
    }

    fun importMlKitScanPdf(pdfUri: Uri, runOcr: Boolean, onSaved: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Importing Scan", busyMessage = "Saving scanned PDF...", progress = null) }
            runCatching {
                val imported = documentRepo.importPdfFromUri(pdfUri)
                if (runOcr) {
                    val src = File(imported.filePath)
                    val ocrResult = ocrEngine.makePdfSearchable(src, src) { cur, total, words ->
                        _state.update { st ->
                            st.copy(
                                busyTitle = "Running On-Device OCR",
                                busyMessage = "Page $cur of $total · $words words",
                                progress = cur.toFloat() / total.coerceAtLeast(1),
                            )
                        }
                    }
                    _state.update { it.copy(isBusy = false, progress = null, statusMessage = "Imported & indexed ${ocrResult.totalWordsRecognized} words") }
                } else {
                    _state.update { it.copy(isBusy = false, progress = null, statusMessage = "Imported scanned PDF") }
                }
                onSaved(imported)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, progress = null, errorMessage = err.message ?: "Scan import failed") }
            }
        }
    }

    fun runOcrOnExistingPdfUri(pdfUri: Uri, onSaved: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "On-Device OCR", busyMessage = "Preparing document...", progress = 0f) }
            runCatching {
                val imported = documentRepo.importPdfFromUri(pdfUri)
                val source = File(imported.filePath)
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "${imported.title}_OCR.pdf")
                val res = ocrEngine.makePdfSearchable(source, outFile) { cur, total, words ->
                    _state.update { st ->
                        st.copy(
                            busyMessage = "Recognizing page $cur of $total · $words words",
                            progress = cur.toFloat() / total.coerceAtLeast(1),
                        )
                    }
                }
                val ocrDoc = documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension, pageCount = res.pagesProcessed)
                _state.update {
                    it.copy(
                        isBusy = false,
                        progress = null,
                        statusMessage = "OCR complete: ${res.totalWordsRecognized} searchable words embedded",
                    )
                }
                onSaved(ocrDoc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, progress = null, errorMessage = err.message ?: "OCR failed") }
            }
        }
    }

    fun createBlankPdf(
        title: String,
        pageCount: Int,
        template: PdfConversionAndCompressionEngine.BlankPageTemplate,
        onSaved: (DocumentItem) -> Unit,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Creating Blank PDF", busyMessage = "Preparing ${pageCount.coerceAtLeast(1)} ${template.label} page(s)...", progress = null) }
            runCatching {
                val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Untitled Document" }
                val safeBase = sanitizeFileBase(displayTitle, "Untitled_Document")
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                conversionEngine.createBlankPdf(displayTitle, pageCount.coerceIn(1, 100), template, outFile)
                val doc = documentRepo.registerLocalPdf(outFile, title = displayTitle, pageCount = pageCount.coerceIn(1, 100))
                _state.update { it.copy(isBusy = false, statusMessage = "Created $displayTitle") }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Failed to create blank PDF") }
            }
        }
    }

    fun createFromImages(uris: List<Uri>, title: String, onSaved: (DocumentItem) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Creating PDF", busyMessage = "Converting ${uris.size} image(s)...", progress = null) }
            runCatching {
                val copies = uris.mapIndexed { idx, uri -> copyUriToWorkFile(uri, "img_${idx}.jpg") }
                val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Images_${System.currentTimeMillis()}" }
                val safeName = "${sanitizeFileBase(displayTitle, "Images")}.pdf"
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, safeName)
                try {
                    conversionEngine.createPdfFromImages(copies, outFile)
                } finally {
                    copies.forEach { it.delete() }
                }
                val doc = documentRepo.registerLocalPdf(outFile, title = displayTitle, pageCount = uris.size)
                _state.update { it.copy(isBusy = false, statusMessage = "Created $displayTitle") }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Image conversion failed") }
            }
        }
    }

    fun createFromMarkdown(title: String, markdown: String, onSaved: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Creating PDF", busyMessage = "Typesetting document...", progress = null) }
            runCatching {
                val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Untitled Document" }
                val safeBase = sanitizeFileBase(displayTitle, "Document")
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                conversionEngine.createPdfFromTextOrMarkdown(displayTitle, markdown.ifBlank { displayTitle }, outFile)
                val doc = documentRepo.registerLocalPdf(outFile, title = displayTitle)
                _state.update { it.copy(isBusy = false, statusMessage = "Created $displayTitle") }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Document creation failed") }
            }
        }
    }

    fun createFromHtml(title: String, html: String, onSaved: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Creating PDF", busyMessage = "Rendering HTML to PDF...", progress = null) }
            runCatching {
                val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Web Document" }
                val safeBase = sanitizeFileBase(displayTitle, "WebExport")
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                conversionEngine.createPdfFromHtml(displayTitle, html.ifBlank { "<p>$displayTitle</p>" }, outFile)
                val doc = documentRepo.registerLocalPdf(outFile, title = displayTitle)
                _state.update { it.copy(isBusy = false, statusMessage = "Created $displayTitle") }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "HTML conversion failed") }
            }
        }
    }

    fun createFromOfficeFile(uri: Uri, onSaved: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = "Converting Document", busyMessage = "Parsing document structure...", progress = null) }
            runCatching {
                val displayName = documentRepo.resolveDisplayName(uri) ?: "OfficeDocument.docx"
                val tmp = copyUriToWorkFile(uri, displayName)
                val baseTitle = displayName.substringBeforeLast('.').ifBlank { "Document" }
                val safeBase = sanitizeFileBase(baseTitle, "Converted_Document")
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                try {
                    conversionEngine.createPdfFromOfficeDocument(tmp, outFile)
                } finally {
                    tmp.delete()
                }
                val doc = documentRepo.registerLocalPdf(outFile, title = baseTitle)
                _state.update { it.copy(isBusy = false, statusMessage = "Converted $displayName to PDF") }
                onSaved(doc)
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Office conversion failed") }
            }
        }
    }

    fun clearNotices() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private suspend fun copyUriToWorkFile(uri: Uri, name: String): File = withContext(Dispatchers.IO) {
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(scanWorkDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot open selected URI")
        file
    }
}
