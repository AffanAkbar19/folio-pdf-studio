package com.foliopdf.studio.workspace

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foliopdf.core.data.model.AiProviderType
import com.foliopdf.core.data.model.AutofillProfile
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.model.OpenTabItem
import com.foliopdf.core.data.model.SafFileEntry
import com.foliopdf.core.data.model.SavedSignature
import com.foliopdf.core.data.model.SpaceCollection
import com.foliopdf.core.data.model.UserPreferences
import com.foliopdf.core.data.prefs.UserPreferencesRepository
import com.foliopdf.core.data.repository.DocumentRepository
import com.foliopdf.core.data.repository.DocumentVaultLockRecord
import com.foliopdf.core.data.repository.VaultLockCreationResult
import com.foliopdf.core.data.repository.VaultLockRepository
import com.foliopdf.core.data.repository.VaultVerifyResult
import com.foliopdf.core.data.security.SharedExportStager
import com.foliopdf.core.designsystem.components.SaveFeedbackEvent
import com.foliopdf.core.designsystem.components.SaveSealKind
import com.foliopdf.core.pdfengine.MergeSource
import com.foliopdf.core.pdfengine.PdfConversionAndCompressionEngine
import com.foliopdf.core.pdfengine.PdfPageOrganizerEngine
import com.foliopdf.core.pdfengine.PdfTextAndSearchEngine
import com.foliopdf.core.pdfengine.PdfTileRenderer
import com.foliopdf.core.pdfengine.SafeArchiveParser
import com.foliopdf.feature.ai.AiDocumentService
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject

data class WorkspaceUiState(
    val searchQuery: String = "",
    val safEntries: List<SafFileEntry> = emptyList(),
    val activeSpaceId: String? = null,
    val activeSpaceDocs: List<DocumentItem> = emptyList(),
    val isImporting: Boolean = false,
    val importMessage: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val prefsLoaded: Boolean = false,
)

@HiltViewModel
class WorkspaceViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentRepo: DocumentRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val vaultLockRepo: VaultLockRepository,
    private val conversionEngine: PdfConversionAndCompressionEngine,
    private val organizerEngine: PdfPageOrganizerEngine,
    private val textEngine: PdfTextAndSearchEngine,
    val tileRenderer: PdfTileRenderer,
    val aiService: AiDocumentService,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()

    private val _saveFeedbackEvents = MutableSharedFlow<SaveFeedbackEvent>(extraBufferCapacity = 4)
    val saveFeedbackEvents: SharedFlow<SaveFeedbackEvent> = _saveFeedbackEvents.asSharedFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    val savedSignatures: StateFlow<List<SavedSignature>> = documentRepo.observeSignatures()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Lightweight asynchronous text index for fast global content search across Home & Files
    private val _contentIndex = MutableStateFlow<Map<String, String>>(emptyMap())
    val contentIndex: StateFlow<Map<String, String>> = _contentIndex.asStateFlow()

    val vaultLocks: StateFlow<Map<String, DocumentVaultLockRecord>> = vaultLockRepo.locks

    val recentDocuments: StateFlow<List<DocumentItem>> = documentRepo.observeRecentDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val starredDocuments: StateFlow<List<DocumentItem>> = documentRepo.observeStarredDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedDocuments: StateFlow<List<DocumentItem>> = documentRepo.observeTrashedDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val spaces: StateFlow<List<SpaceCollection>> = documentRepo.observeSpaces()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openTabs: StateFlow<List<OpenTabItem>> = documentRepo.observeOpenTabs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    init {
        runCatching {
            if (!PDFBoxResourceLoader.isReady()) {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
        }
        viewModelScope.launch {
            runCatching {
                val p = prefsRepo.preferences.first()
                _state.update { it.copy(prefsLoaded = true) }
                documentRepo.purgeExpiredTrash(retentionDays = 30)
                ensureStarterDocumentIfEmpty()
                if (p.safTreeUri.isNotBlank()) {
                    refreshSafFolder(p.safTreeUri)
                }
            }.onFailure {
                _state.update { it.copy(prefsLoaded = true) }
            }
        }
        // Background content indexer so global library search matches document text effortlessly
        viewModelScope.launch(Dispatchers.IO) {
            recentDocuments.collect { docs ->
                val lockedIds = vaultLocks.value.keys
                val current = _contentIndex.value
                val missing = docs.filter { !it.isEncrypted && it.id !in lockedIds && !current.containsKey(it.id) }
                if (missing.isNotEmpty()) {
                    val additions = mutableMapOf<String, String>()
                    for (doc in missing.take(30)) {
                        val f = File(doc.filePath)
                        if (f.exists() && f.length() >= 32L) {
                            val extracted = runCatching {
                                textEngine.extractAllText(f, maxPages = 3).take(6000)
                            }.getOrDefault("")
                            additions[doc.id] = extracted.lowercase()
                        }
                    }
                    if (additions.isNotEmpty()) {
                        _contentIndex.update { it + additions }
                    }
                }
            }
        }
    }

    private suspend fun ensureStarterDocumentIfEmpty() = withContext(Dispatchers.IO) {
        val existing = documentRepo.observeRecentDocuments().first()
        val trashed = documentRepo.observeTrashedDocuments().first()
        if (existing.isNotEmpty() || trashed.isNotEmpty()) return@withContext

        val welcomeFile = File(documentRepo.documentsDir, "Folio_Quick_Guide.pdf")
        runCatching {
            if (!welcomeFile.exists() || welcomeFile.length() < 64L) {
                val guideMarkdown = """
                    # Folio Document Studio - Quick Guide
                    by Creatrix Technologies

                    Open PDF, Word (DOCX), Excel (XLSX and CSV), PowerPoint (PPTX), Markdown, HTML, Rich Text, and Image files inside one unified, high-speed studio.

                    ## 1. Reading & Viewing
                    - Switch effortlessly between Light and Dark themes while every document keeps its authentic original colors.
                    - Scroll smoothly, pinch to zoom in or out with 1:1 responsiveness, or double-tap any page to zoom and fit.
                    - Tap once on any page to hide toolbars for distraction-free reading, or turn on Auto-Scroll and Reading View.

                    ## 2. Create, Markup, Edit & Sign
                    - Tap + anytime to open files, scan pages with auto-crop, or create blank, lined, grid, and note PDFs.
                    - Switch into Editor Mode with one tap to highlight, draw, edit text and images, fill forms, or add digital signatures.
                    - Reorder, rotate, split, compress, merge, make scanned pages searchable, or lock files with password recovery.
                """.trimIndent()
                conversionEngine.createPdfFromTextOrMarkdown(
                    title = "Folio Quick Guide",
                    content = guideMarkdown,
                    outputFile = welcomeFile,
                )
            }
            if (welcomeFile.exists() && welcomeFile.length() >= 64L) {
                documentRepo.registerLocalPdf(welcomeFile, title = "Folio Quick Guide", pageCount = 1)
            }
        }
    }

    private fun sanitizeFileBase(raw: String, fallback: String = "Document"): String =
        SafeArchiveParser.sanitizeFilename(
            raw.trim().removeSuffix(".pdf").removeSuffix(".PDF"),
            fallback = fallback,
        )

    private fun detectMagicFormat(file: File, declaredExt: String): String {
        val header = ByteArray(1024)
        val n = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(0)
        if (n <= 0) return declaredExt.ifBlank { "txt" }

        // 1. Check %PDF- anywhere in first 1024 bytes (handles BOM / leading whitespace in web PDFs)
        val asciiHead = String(header, 0, n, Charsets.ISO_8859_1)
        if (asciiHead.contains("%PDF-")) return "pdf"

        // 2. Check PNG (89 50 4E 47)
        if (n >= 4 && header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()) {
            return "png"
        }
        // 3. Check JPEG (FF D8 FF)
        if (n >= 3 && header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "jpg"
        }
        // 4. Check WebP (RIFF....WEBP)
        if (n >= 12 && asciiHead.startsWith("RIFF") && asciiHead.substring(8, 12) == "WEBP") {
            return "webp"
        }
        // 5. Check BMP (BM)
        if (n >= 2 && header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()) {
            return "bmp"
        }
        // 6. Check ZIP / OOXML (PK\x03\x04) -> inspect entries safely with Zip Slip & bomb limits!
        if (n >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
            runCatching {
                val names = SafeArchiveParser.peekZipEntryNamesSafely(file, maxEntries = 256)
                for (name in names) {
                    when {
                        name.startsWith("word/") -> return "docx"
                        name.startsWith("xl/") -> return "xlsx"
                        name.startsWith("ppt/") -> return "pptx"
                    }
                }
            }
            if (declaredExt in setOf("docx", "xlsx", "pptx")) return declaredExt
        }
        // 7. Check RTF / HTML signatures
        if (asciiHead.trimStart().startsWith("{\\rtf")) return "rtf"
        if (asciiHead.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) || asciiHead.trimStart().startsWith("<html", ignoreCase = true)) {
            return "html"
        }

        return declaredExt.ifBlank { "txt" }
    }

    /**
     * 1-Tap Blank / Lined / Grid PDF creation right from the Home workspace.
     */
    fun createBlankDocument(
        title: String,
        pageCount: Int,
        template: PdfConversionAndCompressionEngine.BlankPageTemplate,
        onReady: (DocumentItem) -> Unit,
    ) {
        viewModelScope.launch {
            val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Untitled Document" }
            _state.update { it.copy(isImporting = true, importMessage = "Creating $displayTitle...", errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val safeBase = sanitizeFileBase(displayTitle, "Untitled_Document")
                    val destPdf = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                    conversionEngine.createBlankPdf(
                        title = displayTitle,
                        pageCount = pageCount.coerceIn(1, 100),
                        template = template,
                        outputFile = destPdf,
                    )
                    documentRepo.registerLocalPdf(
                        file = destPdf,
                        title = displayTitle,
                        pageCount = pageCount.coerceIn(1, 100),
                    )
                }
            }.onSuccess { doc ->
                _state.update { it.copy(isImporting = false, importMessage = "") }
                _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.PDF_CREATED, doc.title, doc.id))
                onReady(doc)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isImporting = false,
                        importMessage = "",
                        errorMessage = "Could not create PDF: ${err.message ?: "unexpected error"}",
                    )
                }
            }
        }
    }

    /**
     * Quick Written Document -> Archival PDF creation directly from Home.
     */
    fun createWrittenDocument(
        title: String,
        content: String,
        onReady: (DocumentItem) -> Unit,
    ) {
        viewModelScope.launch {
            val displayTitle = title.trim().removeSuffix(".pdf").ifBlank { "Untitled Note" }
            _state.update { it.copy(isImporting = true, importMessage = "Typesetting $displayTitle...", errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val safeBase = sanitizeFileBase(displayTitle, "Untitled_Note")
                    val destPdf = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")
                    val body = content.ifBlank { "# $displayTitle\n\n" }
                    conversionEngine.createPdfFromTextOrMarkdown(
                        title = displayTitle,
                        content = body,
                        outputFile = destPdf,
                    )
                    documentRepo.registerLocalPdf(
                        file = destPdf,
                        title = displayTitle,
                    )
                }
            }.onSuccess { doc ->
                _state.update { it.copy(isImporting = false, importMessage = "") }
                _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.PDF_CREATED, doc.title, doc.id))
                onReady(doc)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isImporting = false,
                        importMessage = "",
                        errorMessage = "Could not create document: ${err.message ?: "unexpected error"}",
                    )
                }
            }
        }
    }

    /**
     * Universal Document Opener: inspects magic bytes & extensions to open PDFs natively AND
     * automatically convert DOCX, DOC, XLSX, XLS, CSV, PPTX, PPT, TXT, MD, RTF, HTML, and Images
     * (JPG/PNG/WebP/BMP) — even from Downloads/WhatsApp URIs without extensions!
     */
    fun importAnyDocumentUri(uri: Uri, onReady: (DocumentItem) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }
            val displayName = documentRepo.resolveDisplayName(uri)
                ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
                ?: "Document"
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
            val extFromName = if (displayName.contains('.')) displayName.substringAfterLast('.', "").lowercase() else ""
            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase().orEmpty()
            val declaredExt = extFromName.ifBlank { extFromMime }

            _state.update {
                it.copy(
                    isImporting = true,
                    importMessage = "Opening $displayName...",
                    errorMessage = null,
                )
            }

            runCatching {
                withContext(Dispatchers.IO) {
                    val rawTitle = if (displayName.contains('.')) displayName.substringBeforeLast('.') else displayName
                    val safeBase = sanitizeFileBase(rawTitle, "Document")
                    val tempRaw = File(context.cacheDir, "import_${System.nanoTime()}.tmp")
                    try {
                        context.contentResolver.openInputStream(uri)?.use { inp ->
                            tempRaw.outputStream().use { out -> inp.copyTo(out) }
                        } ?: throw IllegalStateException("Could not read selected file")

                        if (!tempRaw.exists() || tempRaw.length() == 0L) {
                            throw IllegalStateException("Selected file is empty (0 bytes)")
                        }

                        val actualFormat = detectMagicFormat(tempRaw, declaredExt)
                        val destPdf = documentRepo.uniqueFile(documentRepo.documentsDir, "$safeBase.pdf")

                        if (actualFormat == "pdf") {
                            // Strip any leading whitespace/BOM before %PDF- so native PdfRenderer never rejects it
                            val probe = ByteArray(1024.coerceAtMost(tempRaw.length().toInt()))
                            tempRaw.inputStream().use { it.read(probe) }
                            val offset = String(probe, Charsets.ISO_8859_1).indexOf("%PDF-")
                            if (offset > 0) {
                                tempRaw.inputStream().use { inp ->
                                    inp.skip(offset.toLong())
                                    destPdf.outputStream().use { out -> inp.copyTo(out) }
                                }
                            } else {
                                tempRaw.copyTo(destPdf, overwrite = true)
                            }
                            documentRepo.registerLocalPdf(
                                file = destPdf,
                                title = rawTitle.trim().ifBlank { safeBase },
                                sourceUri = uri.toString(),
                            )
                        } else {
                            val typedTemp = File(context.cacheDir, "conv_${System.nanoTime()}.$actualFormat")
                            try {
                                tempRaw.copyTo(typedTemp, overwrite = true)
                                conversionEngine.createPdfFromOfficeDocument(typedTemp, destPdf)
                            } finally {
                                typedTemp.delete()
                            }
                            val displayTitle = "${rawTitle.trim().ifBlank { safeBase }} (${actualFormat.uppercase()})"
                            documentRepo.registerLocalPdf(
                                file = destPdf,
                                title = displayTitle,
                                sourceUri = uri.toString(),
                            )
                        }
                    } finally {
                        tempRaw.delete()
                    }
                }
            }.onSuccess { doc ->
                _state.update { it.copy(isImporting = false, importMessage = "") }
                onReady(doc)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isImporting = false,
                        importMessage = "",
                        errorMessage = "Could not open file: ${err.message ?: "unsupported format"}",
                    )
                }
            }
        }
    }

    fun cycleQuickTheme(currentlyDark: Boolean) {
        viewModelScope.launch {
            runCatching {
                val next = if (currentlyDark) "LIGHT" else "DARK"
                // Strictly style app UI chrome only — NEVER alter or invert rendered document page colors!
                prefsRepo.setAppThemeMode(next)
                _state.update {
                    it.copy(statusMessage = if (next == "DARK") "Dark mode" else "Light mode")
                }
            }
        }
    }

    fun shareDocument(doc: DocumentItem) {
        viewModelScope.launch {
            runCatching {
                val staged = withContext(Dispatchers.IO) {
                    val source = resolveReadableFileForDoc(doc)
                        ?: throw IllegalStateException("Document file not found")
                    SharedExportStager.stageForSharing(context, source, "${sanitizeFileBase(doc.title)}.pdf")
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Share ${doc.title}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = "Unable to share: ${err.message ?: "no handler"}") }
            }
        }
    }

    fun shareMultipleDocuments(docs: List<DocumentItem>) {
        if (docs.isEmpty()) return
        if (docs.size == 1) {
            shareDocument(docs.first())
            return
        }
        viewModelScope.launch {
            runCatching {
                val uris = withContext(Dispatchers.IO) {
                    ArrayList(
                        docs.mapNotNull { doc ->
                            val src = resolveReadableFileForDoc(doc) ?: return@mapNotNull null
                            val staged = SharedExportStager.stageForSharing(context, src, "${sanitizeFileBase(doc.title)}.pdf")
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
                        }
                    )
                }
                if (uris.isEmpty()) throw IllegalStateException("No readable files selected")
                val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "application/pdf"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Share ${uris.size} documents").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = "Unable to share selection: ${err.message ?: "error"}") }
            }
        }
    }

    fun mergeSelectedDocuments(docs: List<DocumentItem>, onMerged: (DocumentItem) -> Unit) {
        if (docs.size < 2) return
        viewModelScope.launch {
            _state.update { it.copy(isImporting = true, importMessage = "Merging ${docs.size} documents...", errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val sources = docs.mapNotNull { doc ->
                        val src = resolveReadableFileForDoc(doc) ?: return@mapNotNull null
                        MergeSource.PdfFile(src, doc.title)
                    }
                    if (sources.size < 2) throw IllegalStateException("Select at least 2 unlocked documents to merge")
                    val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "Merged_${System.currentTimeMillis()}.pdf")
                    organizerEngine.mergeSources(sources, outFile, context.cacheDir)
                    documentRepo.registerLocalPdf(outFile, title = "Merged (${sources.size} files)")
                }
            }.onSuccess { merged ->
                _state.update { it.copy(isImporting = false, importMessage = "") }
                _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.PDF_CREATED, merged.title, merged.id))
                onMerged(merged)
            }.onFailure { err ->
                _state.update { it.copy(isImporting = false, importMessage = "", errorMessage = err.message ?: "Could not merge documents") }
            }
        }
    }

    fun batchStarDocuments(docs: List<DocumentItem>) = viewModelScope.launch {
        val targetStar = docs.any { !it.isStarred }
        docs.forEach { runCatching { documentRepo.toggleStarred(it.id, targetStar) } }
        _state.update { it.copy(statusMessage = if (targetStar) "Starred ${docs.size} file(s)" else "Removed star from ${docs.size} file(s)") }
    }

    fun batchMoveToTrash(docIds: Set<String>) = viewModelScope.launch {
        docIds.forEach { id -> runCatching { documentRepo.moveToTrash(id) } }
        _state.update { it.copy(statusMessage = "Moved ${docIds.size} file(s) to Trash") }
    }

    private fun resolveReadableFileForDoc(doc: DocumentItem): File? {
        if (vaultLockRepo.isLocked(doc.id)) {
            vaultLockRepo.getActiveVaultSessionFile(doc.id)?.let { return it }
        }
        return File(doc.filePath).takeIf { it.exists() && it.length() > 0L }
    }

    fun saveDocumentCopyToUri(doc: DocumentItem, destUri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(isImporting = true, importMessage = "Saving ${doc.title}...", errorMessage = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val src = resolveReadableFileForDoc(doc)
                        ?: throw IllegalStateException("Source PDF file is missing on storage")
                    context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                        src.inputStream().buffered().use { inp -> inp.copyTo(out) }
                        out.flush()
                    } ?: throw IllegalStateException("Could not write to selected destination")
                }
            }.onSuccess {
                _state.update { it.copy(isImporting = false, importMessage = "", statusMessage = "Saved ${doc.title}.pdf to device") }
                _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.SAVED, "${doc.title}.pdf", "${doc.id}_copy"))
            }.onFailure { err ->
                _state.update { it.copy(isImporting = false, importMessage = "", errorMessage = "Could not save file: ${err.message ?: "storage error"}") }
            }
        }
    }

    fun completeOnboarding(
        fullName: String,
        email: String,
        phone: String,
        role: String,
        organization: String,
    ) = viewModelScope.launch {
        runCatching {
            prefsRepo.saveUserProfile(fullName, email, phone, role, organization)
            if (fullName.isNotBlank() || email.isNotBlank() || phone.isNotBlank() || role.isNotBlank() || organization.isNotBlank()) {
                documentRepo.saveAutofillProfile(
                    AutofillProfile(
                        fullName = fullName.trim(),
                        email = email.trim(),
                        phone = phone.trim(),
                        title = role.trim(),
                        company = organization.trim(),
                    )
                )
            }
            prefsRepo.setHasAcceptedTerms(true)
            prefsRepo.setHasCompletedHomeTour(false)
            prefsRepo.setHasCompletedIntro(true)
        }
    }

    fun completeHomeTour() = viewModelScope.launch { runCatching { prefsRepo.setHasCompletedHomeTour(true) } }

    fun saveProfileAvatarUri(uri: Uri) = viewModelScope.launch {
        runCatching {
            val savedPath = withContext(Dispatchers.IO) {
                val dir = File(context.filesDir, "profile").apply { mkdirs() }
                val dest = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
                // Remove older avatar copies
                dir.listFiles()?.forEach { old -> if (old.name.startsWith("avatar_")) old.delete() }
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Unable to read image")
                val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                    ?: throw IllegalStateException("Unsupported image")
                val maxDim = 512
                val scale = minOf(maxDim.toFloat() / bmp.width.coerceAtLeast(1), maxDim.toFloat() / bmp.height.coerceAtLeast(1), 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
                } else bmp
                FileOutputStream(dest).use { fos -> scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos) }
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                dest.absolutePath
            }
            prefsRepo.setUserAvatarPath(savedPath)
            _state.update { it.copy(statusMessage = "Profile photo updated") }
        }.onFailure {
            _state.update { it.copy(errorMessage = "Could not load photo") }
        }
    }

    fun removeProfileAvatar() = viewModelScope.launch {
        val current = preferences.value.userAvatarPath
        if (current.isNotBlank()) runCatching { File(current).delete() }
        prefsRepo.setUserAvatarPath("")
        _state.update { it.copy(statusMessage = "Profile photo removed") }
    }

    fun setCustomGreetingTime(hour: Int, minute: Int) = viewModelScope.launch {
        prefsRepo.setCustomGreetingTime(hour, minute)
        _state.update {
            it.copy(statusMessage = if (hour < 0) "Using device clock" else "Greeting time updated")
        }
    }

    fun lockDocument(
        doc: DocumentItem,
        password: String,
        hint: String,
        question: String,
        answer: String,
        biometricEnabled: Boolean,
        onLocked: (VaultLockCreationResult) -> Unit,
    ) = viewModelScope.launch {
        _state.update { it.copy(isImporting = true, importMessage = "Encrypting in Vault...", errorMessage = null) }
        runCatching {
            val sourceFile = File(doc.filePath).takeIf { it.exists() && it.length() > 0L }
            vaultLockRepo.lockDocument(
                documentId = doc.id,
                sourcePlainFile = sourceFile,
                passwordChars = password.toCharArray(),
                passwordHint = hint,
                securityQuestion = question,
                securityAnswerChars = answer.toCharArray(),
                biometricEnabled = biometricEnabled,
            )
        }.onSuccess { creation ->
            _state.update { it.copy(isImporting = false, importMessage = "") }
            _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.FILE_LOCKED, doc.title, "${doc.id}_lock"))
            onLocked(creation)
        }.onFailure { err ->
            _state.update { it.copy(isImporting = false, importMessage = "", errorMessage = err.message ?: "Vault lock failed") }
        }
    }

    fun lockBatchDocuments(
        docs: List<DocumentItem>,
        password: String,
        hint: String,
        question: String,
        answer: String,
        biometricEnabled: Boolean,
        onFirstRecoveryKey: (String, String) -> Unit,
    ) = viewModelScope.launch {
        val unlockedDocs = docs.filterNot { vaultLockRepo.isLocked(it.id) }
        if (unlockedDocs.isEmpty()) return@launch
        _state.update { it.copy(isImporting = true, importMessage = "Encrypting ${unlockedDocs.size} file(s)...", errorMessage = null) }
        runCatching {
            var firstKey = ""
            for (d in unlockedDocs) {
                val res = vaultLockRepo.lockDocument(
                    documentId = d.id,
                    sourcePlainFile = File(d.filePath).takeIf { it.exists() && it.length() > 0L },
                    passwordChars = password.toCharArray(),
                    passwordHint = hint,
                    securityQuestion = question,
                    securityAnswerChars = answer.toCharArray(),
                    biometricEnabled = biometricEnabled,
                )
                if (firstKey.isEmpty()) firstKey = res.oneTimeRecoveryKey
            }
            firstKey
        }.onSuccess { key ->
            _state.update { it.copy(isImporting = false, importMessage = "") }
            _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.FILE_LOCKED, "${unlockedDocs.size} file(s) locked", "batch_${System.currentTimeMillis()}"))
            if (key.isNotEmpty()) onFirstRecoveryKey("${unlockedDocs.size} Vault Files", key)
        }.onFailure { err ->
            _state.update { it.copy(isImporting = false, importMessage = "", errorMessage = err.message ?: "Batch lock failed") }
        }
    }

    suspend fun verifyDocumentPassword(docId: String, passwordChars: CharArray): VaultVerifyResult =
        vaultLockRepo.verifyPassword(docId, passwordChars)

    suspend fun verifyRecoveryKey(docId: String, keyChars: CharArray): VaultVerifyResult =
        vaultLockRepo.verifyRecoveryKey(docId, keyChars)

    suspend fun verifySecurityAnswer(docId: String, answerChars: CharArray): VaultVerifyResult =
        vaultLockRepo.verifySecurityAnswer(docId, answerChars)

    suspend fun recordBiometricUnlockSuccess(docId: String) =
        vaultLockRepo.recordBiometricUnlockSuccess(docId)

    fun openVaultSessionAndRun(doc: DocumentItem, onReady: () -> Unit) = viewModelScope.launch {
        runCatching {
            vaultLockRepo.openVaultSession(doc.id)
        }.onSuccess {
            onReady()
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Could not decrypt Vault document") }
        }
    }

    fun removeDocumentLock(doc: DocumentItem) = viewModelScope.launch {
        runCatching {
            vaultLockRepo.removeLock(doc.id, targetPlainFile = File(doc.filePath))
            _state.update { it.copy(statusMessage = "Unlocked and restored ${doc.title}") }
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Could not remove Vault lock") }
        }
    }

    fun resetAndDeleteLockedDocument(docId: String) = viewModelScope.launch {
        runCatching {
            vaultLockRepo.destroyLockedVaultFile(docId)
            documentRepo.deletePermanently(docId)
            _state.update { it.copy(statusMessage = "Locked Vault file reset and permanently deleted") }
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Reset failed") }
        }
    }

    fun setVaultBiometricForAll(enabled: Boolean) = viewModelScope.launch {
        vaultLockRepo.setBiometricEnabledForAll(enabled)
        _state.update { it.copy(statusMessage = if (enabled) "Biometric unlock enabled for Vault" else "Biometric unlock disabled for Vault") }
    }

    fun wipeActiveVaultSessions() {
        vaultLockRepo.wipeAllVaultSessions()
        _state.update { it.copy(statusMessage = "Cleared temporary Vault cache") }
        refreshCacheSize()
    }

    fun setDefaultDocumentOpenMode(mode: String) = viewModelScope.launch {
        prefsRepo.setDefaultDocumentOpenMode(mode)
    }

    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setHapticsEnabled(enabled)
    }

    fun deleteSavedSignature(sig: SavedSignature) = viewModelScope.launch {
        runCatching { documentRepo.deleteSignature(sig.id, sig.imagePath) }
        _state.update { it.copy(statusMessage = "Removed signature \"${sig.label}\"") }
    }

    fun refreshCacheSize() = viewModelScope.launch(Dispatchers.IO) {
        val total = computeDirSizeBytes(context.cacheDir)
        _cacheSizeBytes.value = total
    }

    fun clearAppCacheSafe() = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            tileRenderer.clearCache()
            vaultLockRepo.wipeAllVaultSessions()
            context.cacheDir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
        refreshCacheSize()
        _state.update { it.copy(statusMessage = "Cache cleared safely") }
    }

    private fun computeDirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var sum = 0L
        dir.listFiles()?.forEach { f ->
            sum += if (f.isDirectory) computeDirSizeBytes(f) else f.length()
        }
        return sum
    }

    fun saveUserProfile(
        fullName: String,
        email: String,
        phone: String,
        role: String,
        organization: String,
    ) = viewModelScope.launch {
        prefsRepo.saveUserProfile(fullName, email, phone, role, organization)
        documentRepo.saveAutofillProfile(
            AutofillProfile(
                fullName = fullName.trim(),
                email = email.trim(),
                phone = phone.trim(),
                title = role.trim(),
                company = organization.trim(),
            )
        )
        _state.update { it.copy(statusMessage = "Profile saved") }
    }

    fun completeIntro() = viewModelScope.launch { prefsRepo.setHasCompletedIntro(true) }
    fun replayIntro() = viewModelScope.launch {
        prefsRepo.setHasCompletedHomeTour(false)
        prefsRepo.setHasCompletedIntro(false)
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun connectSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            prefsRepo.setSafTreeUri(treeUri.toString())
            refreshSafFolder(treeUri.toString())
        }
    }

    fun refreshSafFolder(treeUriString: String = preferences.value.safTreeUri) {
        viewModelScope.launch {
            val entries = runCatching { documentRepo.listSafDirectory(treeUriString) }.getOrDefault(emptyList())
            _state.update { it.copy(safEntries = entries) }
        }
    }

    fun toggleStar(doc: DocumentItem) = viewModelScope.launch {
        runCatching { documentRepo.toggleStarred(doc.id, !doc.isStarred) }
    }

    fun renameDocument(docId: String, newTitle: String) = viewModelScope.launch {
        if (newTitle.isNotBlank()) {
            runCatching { documentRepo.renameDocument(docId, newTitle) }
                .onSuccess { _state.update { it.copy(statusMessage = "Renamed document") } }
                .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Rename failed") } }
        }
    }

    fun moveToTrash(docId: String) = viewModelScope.launch {
        runCatching { documentRepo.moveToTrash(docId) }
            .onSuccess { _state.update { it.copy(statusMessage = "Moved to Trash (restorable for 30 days)") } }
            .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Move to Trash failed") } }
    }

    fun restoreFromTrash(docId: String) = viewModelScope.launch {
        runCatching { documentRepo.restoreFromTrash(docId) }
            .onSuccess { _state.update { it.copy(statusMessage = "Restored document") } }
            .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Restore failed") } }
    }

    fun deletePermanently(docId: String) = viewModelScope.launch {
        runCatching { documentRepo.deletePermanently(docId) }
            .onSuccess { _state.update { it.copy(statusMessage = "Deleted permanently") } }
            .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Delete failed") } }
    }

    fun emptyTrash() = viewModelScope.launch {
        runCatching { documentRepo.emptyTrash() }
            .onSuccess { _state.update { it.copy(statusMessage = "Trash emptied") } }
            .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Empty Trash failed") } }
    }

    fun createSpace(name: String, description: String) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        runCatching { documentRepo.createSpace(name, description) }
            .onSuccess { _state.update { it.copy(statusMessage = "Created Space \"$name\"") } }
            .onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Could not create Space") } }
    }

    fun deleteSpace(spaceId: String) = viewModelScope.launch {
        runCatching { documentRepo.deleteSpace(spaceId) }
        if (_state.value.activeSpaceId == spaceId) {
            _state.update { it.copy(activeSpaceId = null, activeSpaceDocs = emptyList()) }
        }
    }

    fun openSpace(spaceId: String?) {
        _state.update { it.copy(activeSpaceId = spaceId) }
        if (spaceId != null) {
            viewModelScope.launch {
                val docs = runCatching { documentRepo.getDocumentsInSpaceOnce(spaceId) }.getOrDefault(emptyList())
                _state.update { it.copy(activeSpaceDocs = docs) }
            }
        }
    }

    fun addDocumentToSpace(spaceId: String, docId: String) = viewModelScope.launch {
        runCatching {
            documentRepo.addDocumentToSpace(spaceId, docId)
            if (_state.value.activeSpaceId == spaceId) {
                _state.update { it.copy(activeSpaceDocs = documentRepo.getDocumentsInSpaceOnce(spaceId)) }
            }
        }.onSuccess {
            _state.update { it.copy(statusMessage = "Added to Space") }
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Could not add to Space") }
        }
    }

    fun setAppThemeMode(mode: String) = viewModelScope.launch {
        runCatching {
            // Strictly style app UI chrome only — document colors remain 100% authentic!
            prefsRepo.setAppThemeMode(mode)
        }
    }
    fun setAuthorName(name: String) = viewModelScope.launch { prefsRepo.setAuthorName(name) }
    fun setAiEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAiAssistantEnabled(enabled) }
    fun setFolioAiNotifySubscribed(subscribed: Boolean) = viewModelScope.launch {
        prefsRepo.setFolioAiNotifySubscribed(subscribed)
    }

    fun saveAiConfig(
        provider: AiProviderType,
        openAiKey: String,
        geminiKey: String,
        anthropicKey: String,
        localUrl: String,
        localKey: String,
        customModel: String,
    ) = viewModelScope.launch {
        prefsRepo.updateAiConfiguration(provider, openAiKey, geminiKey, anthropicKey, localUrl, localKey, customModel)
        _state.update { it.copy(statusMessage = "AI provider settings saved") }
    }

    fun clearNotices() = _state.update { it.copy(statusMessage = null, errorMessage = null) }
}
