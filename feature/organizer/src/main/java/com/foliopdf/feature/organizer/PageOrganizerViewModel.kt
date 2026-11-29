package com.foliopdf.feature.organizer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.repository.DocumentRepository
import com.foliopdf.core.pdfengine.CropScope
import com.foliopdf.core.pdfengine.MergeSource
import com.foliopdf.core.pdfengine.PdfPageOrganizerEngine
import com.foliopdf.core.pdfengine.PdfRectF
import com.foliopdf.core.pdfengine.PdfTileRenderer
import com.foliopdf.core.pdfengine.SplitMode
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
import javax.inject.Inject

data class OrganizerPageItem(
    val originalIndex: Int,
    val displayNumber: Int,
    val thumbnail: Bitmap? = null,
)

data class PageOrganizerUiState(
    val documentId: String = "",
    val documentTitle: String = "",
    val filePath: String = "",
    val pages: List<OrganizerPageItem> = emptyList(),
    val selectedIndices: Set<Int> = emptySet(),
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val hasOrderChanges: Boolean = false,
)

@HiltViewModel
class PageOrganizerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentRepo: DocumentRepository,
    private val organizerEngine: PdfPageOrganizerEngine,
    private val tileRenderer: PdfTileRenderer,
) : ViewModel() {

    private val _state = MutableStateFlow(PageOrganizerUiState())
    val state: StateFlow<PageOrganizerUiState> = _state.asStateFlow()

    private var activePassword: String? = null

    fun loadDocument(documentId: String, password: String? = null) {
        activePassword = password
        viewModelScope.launch {
            runCatching {
                val doc = documentRepo.getDocumentById(documentId)
                    ?: throw IllegalStateException("Document not found")
                _state.update {
                    it.copy(
                        documentId = doc.id,
                        documentTitle = doc.title,
                        filePath = doc.filePath,
                        isBusy = true,
                        busyMessage = "Loading pages...",
                        selectedIndices = emptySet(),
                        hasOrderChanges = false,
                    )
                }
                refreshPages(File(doc.filePath))
            }.onFailure { err ->
                _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Unable to load document") }
            }
        }
    }

    private suspend fun refreshPages(file: File) {
        runCatching {
            tileRenderer.clearCache()
            val dims = tileRenderer.openDocument(file, activePassword, forceReload = true)
            val placeholders = dims.indices.map { i -> OrganizerPageItem(originalIndex = i, displayNumber = i + 1) }
            _state.update { it.copy(pages = placeholders, isBusy = false, selectedIndices = emptySet(), hasOrderChanges = false) }
            documentRepo.updateDocumentMetadata(
                documentId = _state.value.documentId,
                pageCount = dims.size,
                fileSizeBytes = file.length(),
                isEncrypted = !activePassword.isNullOrEmpty(),
            )
            // Stream thumbnails progressively
            for (i in dims.indices) {
                val bmp = tileRenderer.renderThumbnail(file, i, maxWidthPx = 280, password = activePassword)
                _state.update { st ->
                    val updated = st.pages.map { item ->
                        if (item.originalIndex == i) item.copy(thumbnail = bmp) else item
                    }
                    st.copy(pages = updated)
                }
            }
        }.onFailure { err ->
            _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Unable to load pages") }
        }
    }

    fun toggleSelection(positionIndex: Int) {
        _state.update { st ->
            val next = if (positionIndex in st.selectedIndices) st.selectedIndices - positionIndex else st.selectedIndices + positionIndex
            st.copy(selectedIndices = next)
        }
    }

    fun selectAll() {
        _state.update { st ->
            st.copy(selectedIndices = st.pages.indices.toSet())
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedIndices = emptySet()) }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        _state.update { st ->
            if (fromIndex !in st.pages.indices || toIndex !in st.pages.indices || fromIndex == toIndex) return@update st
            val mutable = st.pages.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(toIndex, moved)
            st.copy(
                pages = mutable.mapIndexed { idx, item -> item.copy(displayNumber = idx + 1) },
                hasOrderChanges = true,
            )
        }
    }

    fun commitReorder() {
        val st = _state.value
        if (!st.hasOrderChanges) return
        val file = File(st.filePath)
        val newOrder = st.pages.map { it.originalIndex }
        runMutation("Saving new page order...") {
            runCatching { tileRenderer.close() }
            organizerEngine.reorderPages(file, newOrder, activePassword)
            refreshPages(file)
            "Page order updated"
        }
    }

    fun rotateSelected(deltaDegrees: Int) {
        val st = _state.value
        val targets = st.selectedIndices.mapNotNull { st.pages.getOrNull(it)?.originalIndex }.toSet()
        if (targets.isEmpty()) return
        val file = File(st.filePath)
        runMutation("Rotating ${targets.size} page(s)...") {
            runCatching { tileRenderer.close() }
            organizerEngine.rotatePages(file, targets, deltaDegrees, activePassword)
            refreshPages(file)
            "Rotated ${targets.size} page(s)"
        }
    }

    fun duplicateSelected() {
        val st = _state.value
        val targets = st.selectedIndices.mapNotNull { st.pages.getOrNull(it)?.originalIndex }.toSet()
        if (targets.isEmpty()) return
        val file = File(st.filePath)
        runMutation("Duplicating ${targets.size} page(s)...") {
            runCatching { tileRenderer.close() }
            organizerEngine.duplicatePages(file, targets, activePassword)
            refreshPages(file)
            "Duplicated ${targets.size} page(s)"
        }
    }

    fun deleteSelected() {
        val st = _state.value
        val targets = st.selectedIndices.mapNotNull { st.pages.getOrNull(it)?.originalIndex }.toSet()
        if (targets.isEmpty()) return
        val file = File(st.filePath)
        runMutation("Deleting ${targets.size} page(s)...") {
            runCatching { tileRenderer.close() }
            organizerEngine.deletePages(file, targets, activePassword)
            refreshPages(file)
            "Deleted ${targets.size} page(s)"
        }
    }

    fun insertBlankPage() {
        val st = _state.value
        val after = st.selectedIndices.maxOrNull()?.let { st.pages.getOrNull(it)?.originalIndex } ?: (st.pages.size - 1)
        val file = File(st.filePath)
        runMutation("Inserting blank page...") {
            runCatching { tileRenderer.close() }
            organizerEngine.insertBlankPage(file, afterPageIndex = after, password = activePassword)
            refreshPages(file)
            "Inserted blank A4 page"
        }
    }

    fun insertImageFromUri(uri: Uri) {
        val st = _state.value
        val after = st.selectedIndices.maxOrNull()?.let { st.pages.getOrNull(it)?.originalIndex } ?: (st.pages.size - 1)
        val file = File(st.filePath)
        runMutation("Inserting image page...") {
            val tmpImg = copyUriToCache(uri, "insert_img")
            try {
                runCatching { tileRenderer.close() }
                organizerEngine.insertImageAsPage(file, tmpImg, afterPageIndex = after, password = activePassword)
                refreshPages(file)
                "Inserted image as new page"
            } finally {
                tmpImg.delete()
            }
        }
    }

    fun insertPdfFromUri(uri: Uri) {
        val st = _state.value
        val after = st.selectedIndices.maxOrNull()?.let { st.pages.getOrNull(it)?.originalIndex } ?: (st.pages.size - 1)
        val file = File(st.filePath)
        runMutation("Inserting pages from PDF...") {
            val tmpPdf = copyUriToCache(uri, "insert_pdf.pdf")
            try {
                runCatching { tileRenderer.close() }
                organizerEngine.insertPagesFromPdf(file, tmpPdf, afterPageIndex = after, password = activePassword)
                refreshPages(file)
                "Inserted pages from selected PDF"
            } finally {
                tmpPdf.delete()
            }
        }
    }

    fun extractSelectedToNewPdf(onCreated: (DocumentItem) -> Unit = {}) {
        val st = _state.value
        val targets = st.selectedIndices.mapNotNull { st.pages.getOrNull(it)?.originalIndex }.sorted()
        if (targets.isEmpty()) return
        val source = File(st.filePath)
        runMutation("Extracting ${targets.size} page(s)...") {
            val safeBase = st.documentTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').ifBlank { "Document" }
            val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "${safeBase}_extracted.pdf")
            organizerEngine.extractPages(source, targets, outFile, activePassword)
            val created = documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension, pageCount = targets.size)
            withContext(Dispatchers.Main) { onCreated(created) }
            "Extracted ${targets.size} page(s) to ${outFile.name}"
        }
    }

    fun splitDocument(
        mode: SplitMode,
        rangeSpec: String,
        fixedPages: Int,
        maxSizeMb: Float,
    ) {
        val st = _state.value
        val source = File(st.filePath)
        runMutation("Splitting document...") {
            val files = organizerEngine.splitPdf(
                sourceFile = source,
                outputDir = documentRepo.documentsDir,
                baseName = st.documentTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_"),
                mode = mode,
                rangeSpec = rangeSpec,
                fixedPagesPerFile = fixedPages,
                maxFileSizeMb = maxSizeMb,
                password = activePassword,
            )
            files.forEach { f ->
                documentRepo.registerLocalPdf(f, title = f.nameWithoutExtension)
            }
            "Created ${files.size} split PDF file(s) in Files"
        }
    }

    fun applyCrop(cropRect: PdfRectF, scope: CropScope) {
        val st = _state.value
        val currentIdx = st.selectedIndices.firstOrNull()?.let { st.pages.getOrNull(it)?.originalIndex } ?: 0
        val file = File(st.filePath)
        runMutation("Cropping pages...") {
            runCatching { tileRenderer.close() }
            organizerEngine.cropPages(file, cropRect, scope, currentIdx, activePassword)
            refreshPages(file)
            "Applied crop (${scope.label})"
        }
    }

    fun autoDetectMargins(onDetected: (PdfRectF) -> Unit) {
        val st = _state.value
        val idx = st.selectedIndices.firstOrNull()?.let { st.pages.getOrNull(it)?.originalIndex } ?: 0
        val file = File(st.filePath)
        viewModelScope.launch {
            runCatching {
                val bmp = tileRenderer.renderPage(file, idx, targetWidthPx = 640, password = activePassword, highQuality = true)
                if (bmp != null) {
                    val rect = organizerEngine.detectAutoTrimBounds(bmp)
                    onDetected(rect)
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Auto-margin detection failed") }
            }
        }
    }

    fun mergeDocuments(
        urisWithLabels: List<Triple<Uri, String, Boolean>>, // uri, name, isImage
        outputName: String,
        onMerged: (DocumentItem) -> Unit,
    ) {
        runMutation("Combining ${urisWithLabels.size} file(s)...") {
            val tempCopies = mutableListOf<File>()
            try {
                val sources = urisWithLabels.mapIndexed { idx, (uri, name, isImg) ->
                    val ext = if (isImg) "img" else "pdf"
                    val f = copyUriToCache(uri, "merge_${idx}.$ext")
                    tempCopies.add(f)
                    if (isImg) MergeSource.ImageFile(f, name) else MergeSource.PdfFile(f, name)
                }
                val safeBase = outputName.trim()
                    .removeSuffix(".pdf")
                    .removeSuffix(".PDF")
                    .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                    .trim()
                    .ifBlank { "Combined_${System.currentTimeMillis()}" }
                val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                organizerEngine.mergeSources(sources, outFile, context.cacheDir)
                val doc = documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension)
                withContext(Dispatchers.Main) { onMerged(doc) }
                "Combined into ${outFile.name}"
            } finally {
                tempCopies.forEach { it.delete() }
            }
        }
    }

    fun clearNotices() {
        _state.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun runMutation(busyLabel: String, block: suspend () -> String) {
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyMessage = busyLabel, errorMessage = null, statusMessage = null) }
            runCatching { block() }
                .onSuccess { msg ->
                    _state.update { it.copy(isBusy = false, statusMessage = msg) }
                }
                .onFailure { err ->
                    _state.update { it.copy(isBusy = false, errorMessage = err.message ?: "Operation failed") }
                }
        }
    }

    private suspend fun copyUriToCache(uri: Uri, suffix: String): File = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "org_${System.nanoTime()}_$suffix")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Unable to read selected file")
        temp
    }
}
