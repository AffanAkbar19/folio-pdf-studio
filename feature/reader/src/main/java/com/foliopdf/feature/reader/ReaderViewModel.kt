package com.foliopdf.feature.reader

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.foliopdf.core.data.model.AutofillProfile
import com.foliopdf.core.data.model.BookmarkItem
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.data.model.OpenTabItem
import com.foliopdf.core.data.model.PageViewMode
import com.foliopdf.core.data.model.ReadingTheme
import com.foliopdf.core.data.model.ReflowFontFamily
import com.foliopdf.core.data.model.SavedSignature
import com.foliopdf.core.data.model.UserPreferences
import com.foliopdf.core.data.prefs.UserPreferencesRepository
import com.foliopdf.core.data.repository.DocumentEditDraft
import com.foliopdf.core.data.repository.DocumentRepository
import com.foliopdf.core.data.repository.DraftRecoveryStore
import com.foliopdf.core.data.repository.VaultLockRepository
import com.foliopdf.core.data.security.SharedExportStager
import com.foliopdf.core.designsystem.components.SaveFeedbackEvent
import com.foliopdf.core.designsystem.components.SaveSealKind
import com.foliopdf.core.pdfengine.BatesConfig
import com.foliopdf.core.pdfengine.CompressionPreset
import com.foliopdf.core.pdfengine.CompressionResult
import com.foliopdf.core.pdfengine.DocumentDiffReport
import com.foliopdf.core.pdfengine.EncryptionPermissions
import com.foliopdf.core.pdfengine.FolioPdfPrintManager
import com.foliopdf.core.pdfengine.HeaderFooterConfig
import com.foliopdf.core.pdfengine.HyperlinkInfo
import com.foliopdf.core.pdfengine.PageBackgroundConfig
import com.foliopdf.core.pdfengine.PdfAnnotationAndEditEngine
import com.foliopdf.core.pdfengine.PdfAnnotationPayload
import com.foliopdf.core.pdfengine.PdfConversionAndCompressionEngine
import com.foliopdf.core.pdfengine.PdfDocumentMetadata
import com.foliopdf.core.pdfengine.PdfEmbeddedImage
import com.foliopdf.core.pdfengine.PdfFormAndSignatureEngine
import com.foliopdf.core.pdfengine.PdfFormFieldInfo
import com.foliopdf.core.pdfengine.PdfOcrEngine
import com.foliopdf.core.pdfengine.PdfOutlineNode
import com.foliopdf.core.pdfengine.PdfPageDimension
import com.foliopdf.core.pdfengine.PdfPasswordRequiredException
import com.foliopdf.core.pdfengine.PdfRectF
import com.foliopdf.core.pdfengine.PdfSearchMatch
import com.foliopdf.core.pdfengine.PdfSecurityAndDiffEngine
import com.foliopdf.core.pdfengine.PdfSignatureInfo
import com.foliopdf.core.pdfengine.PdfStandardFont
import com.foliopdf.core.pdfengine.PdfTextAndSearchEngine
import com.foliopdf.core.pdfengine.PdfTextBlock
import com.foliopdf.core.pdfengine.PdfTileRenderer
import com.foliopdf.core.pdfengine.RedactionTarget
import com.foliopdf.core.pdfengine.TextAlignOption
import com.foliopdf.core.pdfengine.WatermarkConfig
import com.foliopdf.feature.ai.AiDocumentService
import com.foliopdf.feature.editor.ActiveAnnotationStyle
import com.foliopdf.feature.editor.MeasurementScale
import com.foliopdf.feature.editor.StudioWorkMode
import com.foliopdf.feature.reader.tts.ReadAloudBus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class ReaderUiState(
    val document: DocumentItem? = null,
    val pageDimensions: List<PdfPageDimension> = emptyList(),
    val currentPageIndex: Int = 0,
    val zoomScale: Float = 1f,
    val chromeVisible: Boolean = true,
    val workMode: StudioWorkMode = StudioWorkMode.READ,
    val annotationStyle: ActiveAnnotationStyle = ActiveAnnotationStyle(),
    val isReflowMode: Boolean = false,
    val reflowPages: List<com.foliopdf.core.pdfengine.PdfReflowPage> = emptyList(),
    val isAutoScrolling: Boolean = false,
    val passwordRequired: Boolean = false,
    val activePassword: String? = null,
    val metadata: PdfDocumentMetadata? = null,
    val outline: List<PdfOutlineNode> = emptyList(),
    val searchQuery: String = "",
    val searchCaseSensitive: Boolean = false,
    val searchWholeWord: Boolean = false,
    val searchMatches: List<PdfSearchMatch> = emptyList(),
    val activeSearchMatchIdx: Int = 0,
    val isSearching: Boolean = false,
    val pageTextBlocks: List<PdfTextBlock> = emptyList(),
    val pageEmbeddedImages: List<PdfEmbeddedImage> = emptyList(),
    val pageHyperlinks: List<HyperlinkInfo> = emptyList(),
    val formFields: List<PdfFormFieldInfo> = emptyList(),
    val digitalSignatures: List<PdfSignatureInfo> = emptyList(),
    val redactionQueue: List<RedactionTarget> = emptyList(),
    val activeSignatureToPlace: SavedSignature? = null,
    val activeAutofillTextToPlace: String? = null,
    val lastCompressionResult: CompressionResult? = null,
    val diffReport: DocumentDiffReport? = null,
    val renderRevision: Int = 0,
    val isBusy: Boolean = false,
    val busyTitle: String = "",
    val busyMessage: String = "",
    val busyProgress: Float? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedSubstantiveChanges: Boolean = false,
    val editRevision: Int = 0,
    val pendingRecoveryDraft: DocumentEditDraft? = null,
    val isVaultLockedDocument: Boolean = false,
)

@HiltViewModel
class ReaderViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val documentRepo: DocumentRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val vaultLockRepo: VaultLockRepository,
    private val draftRecoveryStore: DraftRecoveryStore,
    val tileRenderer: PdfTileRenderer,
    private val textEngine: PdfTextAndSearchEngine,
    private val editEngine: PdfAnnotationAndEditEngine,
    private val conversionEngine: PdfConversionAndCompressionEngine,
    private val formSigEngine: PdfFormAndSignatureEngine,
    private val securityDiffEngine: PdfSecurityAndDiffEngine,
    private val ocrEngine: PdfOcrEngine,
    val aiService: AiDocumentService,
) : ViewModel() {

    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    private val _saveFeedbackEvents = MutableSharedFlow<SaveFeedbackEvent>(extraBufferCapacity = 4)
    val saveFeedbackEvents: SharedFlow<SaveFeedbackEvent> = _saveFeedbackEvents.asSharedFlow()

    private val editHistory = EditHistoryManager()
    private val undoSnapshotsDir: File
        get() = File(context.cacheDir, "undo_snapshots").apply { mkdirs() }
    private var vaultSessionFile: File? = null
    private var activeDocumentId: String? = null

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    val openTabs: StateFlow<List<OpenTabItem>> = documentRepo.observeOpenTabs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSignatures: StateFlow<List<SavedSignature>> = documentRepo.observeSignatures()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val autofillProfile: StateFlow<AutofillProfile> = documentRepo.observeAutofillProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutofillProfile())

    private val _bookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkItem>> = _bookmarks.asStateFlow()

    private val _annotations = MutableStateFlow<List<CachedAnnotation>>(emptyList())
    val annotations: StateFlow<List<CachedAnnotation>> = _annotations.asStateFlow()

    private var docObserversJob: Job? = null
    private var activeOperationJob: Job? = null

    fun openDocument(documentId: String, password: String? = null) {
        viewModelScope.launch {
            if (activeDocumentId != null && activeDocumentId != documentId) {
                wipeActiveVaultSession()
            }
            activeDocumentId = documentId
            editHistory.clearAll()
            clearUndoSnapshots()

            val doc = documentRepo.getDocumentById(documentId)
            if (doc == null) {
                _state.update { it.copy(errorMessage = "Document not found") }
                return@launch
            }
            val isVaultDoc = vaultLockRepo.isLocked(documentId)
            val resolvedFile: File? = if (isVaultDoc) {
                vaultLockRepo.getActiveVaultSessionFile(documentId)
                    ?: runCatching { vaultLockRepo.openVaultSession(documentId) }.getOrNull()
                    ?: File(doc.filePath).takeIf { it.exists() }
            } else {
                File(doc.filePath).takeIf { it.exists() }
            }
            vaultSessionFile = if (isVaultDoc) resolvedFile else null

            if (resolvedFile == null || !resolvedFile.exists() || resolvedFile.length() == 0L) {
                _state.update {
                    it.copy(
                        isVaultLockedDocument = isVaultDoc,
                        errorMessage = if (resolvedFile != null && resolvedFile.exists()) "This file is empty (0 bytes) and cannot be opened." else "Document file is missing on storage.",
                    )
                }
                return@launch
            }
            val file = resolvedFile

            _state.update {
                it.copy(
                    document = doc,
                    isVaultLockedDocument = isVaultDoc,
                    isBusy = true,
                    busyTitle = "Opening Document",
                    busyMessage = doc.title,
                    busyProgress = null,
                    passwordRequired = false,
                    errorMessage = null,
                    diffReport = null,
                    lastCompressionResult = null,
                    canUndo = false,
                    canRedo = false,
                    hasUnsavedSubstantiveChanges = false,
                    editRevision = 0,
                    pendingRecoveryDraft = null,
                )
            }

            try {
                val dims = tileRenderer.openDocument(file, password, forceReload = true)
                val meta = runCatching { textEngine.inspectMetadata(file, password) }.getOrNull()
                val outline = runCatching { textEngine.extractOutline(file, password) }.getOrDefault(emptyList())
                val forms = runCatching { formSigEngine.readFormFields(file, password) }.getOrDefault(emptyList())
                val sigs = runCatching { formSigEngine.inspectDigitalSignatures(file, password) }.getOrDefault(emptyList())

                documentRepo.updateDocumentMetadata(
                    documentId = doc.id,
                    pageCount = dims.size,
                    fileSizeBytes = file.length(),
                    isEncrypted = meta?.isEncrypted ?: !password.isNullOrEmpty(),
                )
                documentRepo.openTab(doc)

                startDocumentObservers(doc.id)

                // Check for silently auto-saved crash recovery draft
                val existingDraft = runCatching { draftRecoveryStore.loadDraft(doc.id) }.getOrNull()
                    ?.takeIf { it.annotations.isNotEmpty() }

                val resumePage = doc.lastReadPage.coerceIn(0, (dims.size - 1).coerceAtLeast(0))
                _state.update {
                    it.copy(
                        document = doc.copy(pageCount = dims.size, fileSizeBytes = file.length()),
                        pageDimensions = dims,
                        currentPageIndex = resumePage,
                        activePassword = password,
                        metadata = meta,
                        outline = outline,
                        formFields = forms,
                        digitalSignatures = sigs,
                        passwordRequired = false,
                        isBusy = false,
                        renderRevision = it.renderRevision + 1,
                        pendingRecoveryDraft = existingDraft,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: PdfPasswordRequiredException) {
                _state.update { it.copy(isBusy = false, passwordRequired = true, errorMessage = null) }
            } catch (err: Throwable) {
                if (err.message?.contains("password", ignoreCase = true) == true || err.message?.contains("decrypt", ignoreCase = true) == true) {
                    _state.update { it.copy(isBusy = false, passwordRequired = true, errorMessage = "Incorrect password. Please try again.") }
                } else {
                    _state.update { it.copy(isBusy = false, errorMessage = "This file appears damaged or unsupported (${err.message ?: "unreadable PDF"}).")}
                }
            }
        }
    }

    fun wipeActiveVaultSession() {
        val docId = activeDocumentId ?: return
        if (vaultLockRepo.isLocked(docId)) {
            runCatching { vaultLockRepo.wipeVaultSession(docId) }
        }
        vaultSessionFile = null
    }

    override fun onCleared() {
        wipeActiveVaultSession()
        clearUndoSnapshots()
        super.onCleared()
    }

    fun setDefaultDocumentOpenMode(mode: String) = viewModelScope.launch {
        prefsRepo.setDefaultDocumentOpenMode(mode)
    }

    private fun syncEditHistoryState() {
        _state.update {
            it.copy(
                canUndo = editHistory.canUndo,
                canRedo = editHistory.canRedo,
                hasUnsavedSubstantiveChanges = editHistory.hasUnsavedSubstantiveChanges,
                editRevision = editHistory.editRevision,
            )
        }
    }

    private fun saveDraftSilently() {
        val docId = _state.value.document?.id ?: return
        val pageIdx = _state.value.currentPageIndex
        val currentAnns = _annotations.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { draftRecoveryStore.saveDraftSilently(docId, pageIdx, currentAnns) }
        }
    }

    fun restorePendingDraft() {
        val draft = _state.value.pendingRecoveryDraft ?: return
        val restored = draftRecoveryStore.toCachedAnnotations(draft)
        viewModelScope.launch {
            runCatching {
                documentRepo.clearAnnotationsForDocument(draft.documentId)
                restored.forEach { documentRepo.saveAnnotation(it) }
                editHistory.markHasUnsavedChanges()
                syncEditHistoryState()
                _state.update {
                    it.copy(
                        pendingRecoveryDraft = null,
                        currentPageIndex = draft.lastPageIndex.coerceIn(0, (it.pageDimensions.size - 1).coerceAtLeast(0)),
                        statusBanner = "Restored ${restored.size} unsaved edit(s)",
                    )
                }
            }
        }
    }

    fun discardPendingDraft() {
        val draft = _state.value.pendingRecoveryDraft ?: return
        viewModelScope.launch {
            runCatching {
                draftRecoveryStore.clearDraft(draft.documentId)
                documentRepo.clearAnnotationsForDocument(draft.documentId)
            }
            _state.update { it.copy(pendingRecoveryDraft = null) }
        }
    }

    fun undoLastEdit() {
        val action = editHistory.popUndo() ?: return
        viewModelScope.launch {
            when (action) {
                is EditorUndoAction.AddAnnotation -> {
                    runCatching { documentRepo.deleteAnnotation(action.annotation.id) }
                }
                is EditorUndoAction.DeleteAnnotation -> {
                    runCatching { documentRepo.saveAnnotation(action.annotation) }
                }
                is EditorUndoAction.PdfFileChange -> {
                    val file = activeFile()
                    val snap = File(action.beforeSnapshotPath)
                    if (file != null && snap.exists()) {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                tileRenderer.close()
                                snap.copyTo(file, overwrite = true)
                                if (_state.value.isVaultLockedDocument) {
                                    _state.value.document?.id?.let { vaultLockRepo.commitVaultSessionChanges(it) }
                                }
                            }
                            reloadAfterMutation(file)
                        }
                    }
                }
            }
            syncEditHistoryState()
            saveDraftSilently()
        }
    }

    fun redoLastEdit() {
        val action = editHistory.popRedo() ?: return
        viewModelScope.launch {
            when (action) {
                is EditorUndoAction.AddAnnotation -> {
                    runCatching { documentRepo.saveAnnotation(action.annotation) }
                }
                is EditorUndoAction.DeleteAnnotation -> {
                    runCatching { documentRepo.deleteAnnotation(action.annotation.id) }
                }
                is EditorUndoAction.PdfFileChange -> {
                    val file = activeFile()
                    val snap = File(action.afterSnapshotPath)
                    if (file != null && snap.exists()) {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                tileRenderer.close()
                                snap.copyTo(file, overwrite = true)
                                if (_state.value.isVaultLockedDocument) {
                                    _state.value.document?.id?.let { vaultLockRepo.commitVaultSessionChanges(it) }
                                }
                            }
                            reloadAfterMutation(file)
                        }
                    }
                }
            }
            syncEditHistoryState()
            saveDraftSilently()
        }
    }

    /**
     * Discards uncommitted markup edits when leaving Editor Mode via "Discard".
     */
    fun discardUnsavedEdits(onComplete: () -> Unit) {
        val docId = _state.value.document?.id
        viewModelScope.launch {
            if (docId != null) {
                runCatching {
                    documentRepo.clearAnnotationsForDocument(docId)
                    draftRecoveryStore.clearDraft(docId)
                }
            }
            editHistory.clearAll()
            syncEditHistoryState()
            _state.update { it.copy(workMode = StudioWorkMode.READ, redactionQueue = emptyList()) }
            onComplete()
        }
    }

    /**
     * Finishes an editing session cleanly: commits any pending markup into the PDF, clears silent drafts,
     * marks changes saved, and emits the Folio Seal ONLY when substantive edits actually occurred!
     */
    fun saveAndFinishEditingSession(onFinished: () -> Unit) {
        val doc = _state.value.document
        val file = activeFile()
        val payloads = _annotations.value.toPayloads()
        val hadChanges = editHistory.hasUnsavedSubstantiveChanges || payloads.isNotEmpty()
        val currentRev = editHistory.editRevision

        if (!hadChanges || file == null || doc == null) {
            // Zero changes -> exit silently (or emit duplicate-guard check if explicit save tapped)
            onFinished()
            return
        }

        if (payloads.isNotEmpty()) {
            runInPlacePdfMutation(
                title = "Saving Changes",
                message = "Embedding ${payloads.size} edit(s) into PDF...",
                file = file,
                recordUndoSnapshot = false,
                onAfterSuccess = {
                    runCatching { draftRecoveryStore.clearDraft(doc.id) }
                    editHistory.markSaved()
                    syncEditHistoryState()
                    _saveFeedbackEvents.tryEmit(
                        SaveFeedbackEvent(
                            kind = SaveSealKind.SAVED,
                            subtitle = doc.title,
                            documentKey = doc.id,
                            editRevision = currentRev,
                            requiresSubstantiveChanges = true,
                            hasSubstantiveChanges = true,
                        )
                    )
                    onFinished()
                },
            ) {
                editEngine.persistAnnotationsToPdf(file, payloads, _state.value.activePassword)
                documentRepo.clearAnnotationsForDocument(doc.id)
                "Saved changes to ${doc.title}"
            }
        } else {
            // In-place edits (e.g., text blocks, signatures, images) were already written on-disk during the session
            viewModelScope.launch {
                runCatching {
                    draftRecoveryStore.clearDraft(doc.id)
                    if (_state.value.isVaultLockedDocument) {
                        vaultLockRepo.commitVaultSessionChanges(doc.id)
                    }
                }
                editHistory.markSaved()
                syncEditHistoryState()
                _saveFeedbackEvents.tryEmit(
                    SaveFeedbackEvent(
                        kind = SaveSealKind.SAVED,
                        subtitle = doc.title,
                        documentKey = doc.id,
                        editRevision = currentRev,
                        requiresSubstantiveChanges = true,
                        hasSubstantiveChanges = true,
                    )
                )
                onFinished()
            }
        }
    }

    /**
     * Native Android System Printing via PrintManager.
     */
    fun printCurrentDocument(activityContext: Context) {
        val file = activeFile()
        val title = _state.value.document?.title ?: "Document"
        if (file == null) {
            _state.update { it.copy(errorMessage = "Document is not ready to print") }
            return
        }
        val started = runCatching {
            FolioPdfPrintManager.printPdf(activityContext, file, title, _state.value.activePassword)
        }.getOrDefault(false)
        if (!started) {
            _state.update { it.copy(errorMessage = "System print service is unavailable on this device") }
        }
    }

    private fun clearUndoSnapshots() {
        runCatching {
            undoSnapshotsDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun startDocumentObservers(documentId: String) {
        docObserversJob?.cancel()
        docObserversJob = viewModelScope.launch {
            launch {
                documentRepo.observeBookmarks(documentId).collect { _bookmarks.value = it }
            }
            launch {
                documentRepo.observeAnnotations(documentId).collect { _annotations.value = it }
            }
        }
    }

    fun closeTab(documentId: String, onAllClosed: () -> Unit) {
        viewModelScope.launch {
            runCatching { documentRepo.closeTab(documentId) }
            val remaining = openTabs.value.filterNot { it.documentId == documentId }
            if (remaining.isEmpty()) {
                onAllClosed()
            } else if (_state.value.document?.id == documentId) {
                openDocument(remaining.last().documentId)
            }
        }
    }

    fun setCurrentPage(pageIndex: Int) {
        val maxIdx = (_state.value.pageDimensions.size - 1).coerceAtLeast(0)
        val clamped = pageIndex.coerceIn(0, maxIdx)
        if (clamped == _state.value.currentPageIndex) return
        _state.update { it.copy(currentPageIndex = clamped) }
        val docId = _state.value.document?.id ?: return
        viewModelScope.launch { runCatching { documentRepo.updateReadProgress(docId, clamped) } }
    }

    fun toggleChromeVisibility() {
        _state.update { it.copy(chromeVisible = !it.chromeVisible) }
    }

    fun setZoomScale(scale: Float) {
        _state.update { it.copy(zoomScale = scale.coerceIn(1f, 5f)) }
    }

    fun setWorkMode(mode: StudioWorkMode) {
        _state.update { it.copy(workMode = mode, isReflowMode = false) }
        if (mode == StudioWorkMode.EDIT_PDF) {
            refreshCurrentPageEditInspection()
        }
    }

    fun updateAnnotationStyle(style: ActiveAnnotationStyle) {
        _state.update { it.copy(annotationStyle = style) }
    }

    fun toggleAutoScroll() {
        _state.update { it.copy(isAutoScrolling = !it.isAutoScrolling) }
    }

    fun setReadingTheme(theme: ReadingTheme) = viewModelScope.launch { runCatching { prefsRepo.setReadingTheme(theme) } }

    fun setAppThemeMode(mode: String) = viewModelScope.launch {
        runCatching {
            // Strictly styles app UI chrome & viewer canvas backdrop ONLY — NEVER inverts document page colors!
            prefsRepo.setAppThemeMode(mode)
        }
    }

    fun toggleAppAndReadingTheme(currentlyDark: Boolean) = viewModelScope.launch {
        runCatching {
            val nextAppMode = if (currentlyDark) "LIGHT" else "DARK"
            // Decoupled: changes app chrome & viewer backdrop ONLY; document pages stay 100% authentic original colors!
            prefsRepo.setAppThemeMode(nextAppMode)
            _state.update {
                it.copy(statusBanner = if (currentlyDark) "Light mode" else "Dark mode")
            }
        }
    }
    fun setPageViewMode(mode: PageViewMode) = viewModelScope.launch { prefsRepo.setPageViewMode(mode) }
    fun setTwoPageCoverPage(enabled: Boolean) = viewModelScope.launch { prefsRepo.setTwoPageCoverPage(enabled) }
    fun setKeepScreenOn(enabled: Boolean) = viewModelScope.launch { prefsRepo.setKeepScreenOn(enabled) }
    fun setReaderBrightness(value: Float) = viewModelScope.launch { prefsRepo.setReaderBrightness(value) }
    fun setAutoScrollSpeed(speed: Float) = viewModelScope.launch { prefsRepo.setAutoScrollSpeed(speed) }
    fun setMeasurementCalibration(scale: MeasurementScale) = viewModelScope.launch {
        prefsRepo.setMeasurementCalibration(scale.pageCm, scale.realWorldPerPageCm, scale.unit)
    }

    fun updateReflowTypography(fontSize: Float, family: ReflowFontFamily, lineHeight: Float, letterSpacing: Float) =
        viewModelScope.launch {
            prefsRepo.updateReflowSettings(fontSize, family, lineHeight, letterSpacing)
        }

    fun toggleReflowMode() {
        val next = !_state.value.isReflowMode
        _state.update { it.copy(isReflowMode = next, workMode = StudioWorkMode.READ) }
        if (next) {
            val file = activeFile() ?: return
            val pwd = _state.value.activePassword
            val currentIdx = _state.value.currentPageIndex
            viewModelScope.launch {
                runCatching {
                    val start = (currentIdx - 2).coerceAtLeast(0)
                    val end = (currentIdx + 8).coerceAtMost((_state.value.pageDimensions.size - 1).coerceAtLeast(0))
                    (start..end).map { idx -> textEngine.extractReflowPage(file, idx, pwd) }
                }.onSuccess { pages ->
                    _state.update { it.copy(reflowPages = pages) }
                }.onFailure { err ->
                    _state.update { it.copy(isReflowMode = false, errorMessage = err.message ?: "Unable to reflow this PDF") }
                }
            }
        }
    }

    // --- Bookmarks ---
    fun addBookmark(pageIndex: Int, title: String) {
        val docId = _state.value.document?.id ?: return
        viewModelScope.launch {
            runCatching {
                documentRepo.addOrUpdateBookmark(
                    BookmarkItem(
                        id = UUID.randomUUID().toString(),
                        documentId = docId,
                        pageIndex = pageIndex,
                        title = title.trim().ifBlank { "Page ${pageIndex + 1}" },
                        sortOrder = _bookmarks.value.size,
                    )
                )
            }.onSuccess {
                _state.update { it.copy(statusBanner = "Bookmark saved for Page ${pageIndex + 1}") }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Failed to save bookmark") }
            }
        }
    }

    fun editBookmark(bookmark: BookmarkItem, newTitle: String) {
        viewModelScope.launch {
            runCatching {
                documentRepo.addOrUpdateBookmark(bookmark.copy(title = newTitle.trim().ifBlank { bookmark.title }))
            }
        }
    }

    fun deleteBookmark(id: String) = viewModelScope.launch { runCatching { documentRepo.deleteBookmark(id) } }

    fun moveBookmark(fromIndex: Int, toIndex: Int) {
        val list = _bookmarks.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        viewModelScope.launch { runCatching { documentRepo.reorderBookmarks(list) } }
    }

    // --- Full-Text Search ---
    fun performSearch(query: String, caseSensitive: Boolean = _state.value.searchCaseSensitive, wholeWord: Boolean = _state.value.searchWholeWord) {
        val file = activeFile() ?: return
        _state.update {
            it.copy(
                searchQuery = query,
                searchCaseSensitive = caseSensitive,
                searchWholeWord = wholeWord,
                isSearching = query.isNotBlank(),
            )
        }
        if (query.isBlank()) {
            _state.update { it.copy(searchMatches = emptyList(), activeSearchMatchIdx = 0, isSearching = false) }
            return
        }
        viewModelScope.launch {
            val matches = runCatching {
                textEngine.search(file, query, caseSensitive, wholeWord, _state.value.activePassword)
            }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    searchMatches = matches,
                    activeSearchMatchIdx = 0,
                    isSearching = false,
                    currentPageIndex = matches.firstOrNull()?.pageIndex ?: it.currentPageIndex,
                )
            }
        }
    }

    fun jumpSearchMatch(delta: Int): PdfSearchMatch? {
        val matches = _state.value.searchMatches
        if (matches.isEmpty()) return null
        val next = (_state.value.activeSearchMatchIdx + delta + matches.size) % matches.size
        val target = matches[next]
        _state.update { it.copy(activeSearchMatchIdx = next, currentPageIndex = target.pageIndex) }
        return target
    }

    fun selectSearchMatchIndex(index: Int): PdfSearchMatch? {
        val matches = _state.value.searchMatches
        if (index !in matches.indices) return null
        val target = matches[index]
        _state.update { it.copy(activeSearchMatchIdx = index, currentPageIndex = target.pageIndex) }
        return target
    }

    fun clearSearch() {
        _state.update {
            it.copy(
                searchQuery = "",
                searchMatches = emptyList(),
                activeSearchMatchIdx = 0,
                isSearching = false,
            )
        }
    }

    // --- Read Aloud (TTS) ---
    fun startReadAloudFromCurrentPage() {
        val file = activeFile() ?: return
        val docTitle = _state.value.document?.title ?: "Document"
        val pageIdx = _state.value.currentPageIndex
        val prefs = preferences.value
        viewModelScope.launch {
            runCatching {
                textEngine.extractTtsSentences(file, pageIdx, _state.value.activePassword)
            }.onSuccess { sentences ->
                if (sentences.isEmpty()) {
                    _state.update { it.copy(statusBanner = "No readable text on Page ${pageIdx + 1}. Run OCR first for scanned pages.") }
                } else {
                    ReadAloudBus.startReading(
                        context = context,
                        title = docTitle,
                        sentences = sentences,
                        startIndex = 0,
                        rate = prefs.ttsSpeechRate,
                        voiceName = prefs.ttsVoiceName,
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Unable to start Read Aloud") }
            }
        }
    }

    // --- Annotations ---
    fun saveAnnotation(annotation: CachedAnnotation) {
        viewModelScope.launch {
            runCatching {
                documentRepo.saveAnnotation(annotation)
                editHistory.record(EditorUndoAction.AddAnnotation(annotation))
                syncEditHistoryState()
                val updated = _annotations.value.filterNot { it.id == annotation.id } + annotation
                draftRecoveryStore.saveDraftSilently(annotation.documentId, _state.value.currentPageIndex, updated)
            }.onFailure { err -> _state.update { it.copy(errorMessage = err.message ?: "Unable to save annotation") } }
        }
    }

    fun toggleAnnotationResolved(id: String, resolved: Boolean) {
        viewModelScope.launch { runCatching { documentRepo.setAnnotationResolved(id, resolved) } }
    }

    fun deleteAnnotation(id: String) {
        val existing = _annotations.value.firstOrNull { it.id == id }
        viewModelScope.launch {
            runCatching {
                documentRepo.deleteAnnotation(id)
                if (existing != null) {
                    editHistory.record(EditorUndoAction.DeleteAnnotation(existing))
                    syncEditHistoryState()
                    val remaining = _annotations.value.filterNot { it.id == id }
                    draftRecoveryStore.saveDraftSilently(existing.documentId, _state.value.currentPageIndex, remaining)
                }
            }
        }
    }

    fun commitAnnotationsIntoPdf() {
        val file = activeFile() ?: return
        val doc = _state.value.document ?: return
        val payloads = _annotations.value.toPayloads()
        if (payloads.isEmpty()) {
            _saveFeedbackEvents.tryEmit(
                SaveFeedbackEvent(
                    kind = SaveSealKind.SAVED,
                    subtitle = doc.title,
                    documentKey = doc.id,
                    editRevision = editHistory.editRevision,
                    requiresSubstantiveChanges = false,
                )
            )
            return
        }
        val rev = editHistory.editRevision
        runInPlacePdfMutation(
            title = "Saving Annotations",
            message = "Embedding ${payloads.size} edit(s) into PDF...",
            file = file,
            recordUndoSnapshot = false,
            onAfterSuccess = {
                runCatching { draftRecoveryStore.clearDraft(doc.id) }
                editHistory.markSaved()
                syncEditHistoryState()
                _saveFeedbackEvents.tryEmit(
                    SaveFeedbackEvent(
                        kind = SaveSealKind.SAVED,
                        subtitle = doc.title,
                        documentKey = doc.id,
                        editRevision = rev,
                    )
                )
            },
        ) {
            editEngine.persistAnnotationsToPdf(file, payloads, _state.value.activePassword)
            documentRepo.clearAnnotationsForDocument(doc.id)
            "Saved ${payloads.size} edit(s) into PDF"
        }
    }

    fun flattenAnnotationsCopy(onShareFile: ((File) -> Unit)? = null) {
        val file = activeFile() ?: return
        val docTitle = _state.value.document?.title ?: "Document"
        val payloads = _annotations.value.toPayloads()
        runPdfMutation("Locking Edits", "Saving a locked copy of your document...") {
            val outFile = documentRepo.uniqueFile(documentRepo.exportsDir, "${docTitle}_locked.pdf")
            editEngine.flattenAnnotationsToCopy(file, outFile, payloads, _state.value.activePassword)
            documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension)
            onShareFile?.let { withContext(Dispatchers.Main) { it(outFile) } }
            "Locked copy saved: ${outFile.name}"
        }
    }

    // --- Full PDF Editing ---
    fun refreshCurrentPageEditInspection() {
        val file = activeFile() ?: return
        val pageIdx = _state.value.currentPageIndex
        val pwd = _state.value.activePassword
        viewModelScope.launch {
            val blocks = runCatching { textEngine.extractTextBlocks(file, pageIdx, pwd) }.getOrDefault(emptyList())
            val imgs = runCatching { editEngine.listEmbeddedImages(file, pageIdx, pwd) }.getOrDefault(emptyList())
            val links = runCatching { editEngine.listHyperlinks(file, pageIdx, pwd) }.getOrDefault(emptyList())
            _state.update { it.copy(pageTextBlocks = blocks, pageEmbeddedImages = imgs, pageHyperlinks = links) }
        }
    }

    fun editOrAddTextBlock(
        replaceBounds: PdfRectF?,
        newText: String,
        targetRect: PdfRectF,
        font: PdfStandardFont,
        fontSizePt: Float,
        colorArgb: Long,
        bold: Boolean,
        italic: Boolean,
        align: TextAlignOption,
    ) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Editing PDF Text", "Updating content stream...", file) {
            editEngine.editOrAddTextBlock(
                file = file,
                pageIndex = _state.value.currentPageIndex,
                replaceBoundsNormalized = replaceBounds,
                newText = newText,
                targetPositionNormalized = targetRect,
                fontOption = font,
                fontSizePt = fontSizePt,
                colorArgb = colorArgb,
                bold = bold,
                italic = italic,
                alignment = align,
                password = _state.value.activePassword,
            )
            refreshCurrentPageEditInspection()
            "Updated page text"
        }
    }

    fun insertImageFromUri(uri: Uri, rect: PdfRectF, rotation: Float, opacity: Float) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Inserting Image", "Embedding image onto page...", file) {
            val tmp = copyUriToCache(uri, "edit_img.png")
            try {
                editEngine.insertImageOnPage(file, _state.value.currentPageIndex, tmp, rect, rotation, opacity, null, _state.value.activePassword)
                refreshCurrentPageEditInspection()
                "Inserted image onto Page ${_state.value.currentPageIndex + 1}"
            } finally {
                tmp.delete()
            }
        }
    }

    fun replaceImageFromUri(resourceName: String, uri: Uri) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Replacing Image", "Updating embedded image object...", file) {
            val tmp = copyUriToCache(uri, "rep_img.jpg")
            try {
                editEngine.replaceEmbeddedImage(file, _state.value.currentPageIndex, resourceName, tmp, _state.value.activePassword)
                refreshCurrentPageEditInspection()
                "Replaced image $resourceName"
            } finally {
                tmp.delete()
            }
        }
    }

    fun addHyperlink(url: String, label: String, rect: PdfRectF) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Adding Hyperlink", "Writing link annotation...", file) {
            editEngine.addHyperlink(file, _state.value.currentPageIndex, url, label, rect, _state.value.activePassword)
            refreshCurrentPageEditInspection()
            "Hyperlink added"
        }
    }

    fun removeHyperlink(annotationIndex: Int) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Removing Hyperlink", "Updating page annotations...", file) {
            editEngine.removeHyperlink(file, _state.value.currentPageIndex, annotationIndex, _state.value.activePassword)
            refreshCurrentPageEditInspection()
            "Hyperlink removed"
        }
    }

    fun applyWatermark(config: WatermarkConfig) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Applying Watermark", "Stamping watermark across pages...", file) {
            editEngine.addWatermark(file, config, _state.value.activePassword)
            "Watermark applied"
        }
    }

    fun applyHeaderFooter(config: HeaderFooterConfig) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Headers & Footers", "Applying headers, footers, and page numbers...", file) {
            editEngine.applyHeadersAndFooters(file, config, _state.value.activePassword)
            "Headers & footers applied"
        }
    }

    fun applyBatesNumbering(config: BatesConfig) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Bates Numbering", "Applying sequential Bates stamps...", file) {
            editEngine.applyBatesNumbering(file, config, _state.value.activePassword)
            "Bates numbering applied"
        }
    }

    fun applyPageBackground(config: PageBackgroundConfig) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Page Background", "Updating archival page backgrounds...", file) {
            editEngine.applyPageBackground(file, config, _state.value.activePassword)
            "Page background updated"
        }
    }

    // --- True Permanent Redaction ---
    fun addRedactionRegion(pageIndex: Int, rect: PdfRectF) {
        _state.update {
            it.copy(redactionQueue = it.redactionQueue + RedactionTarget(pageIndex, rect, "Manual Region"))
        }
    }

    fun searchAndQueueRedactions(query: String, caseSensitive: Boolean, wholeWord: Boolean) {
        val file = activeFile() ?: return
        viewModelScope.launch {
            runCatching {
                securityDiffEngine.findRedactionTargetsForQuery(file, query, caseSensitive, wholeWord, _state.value.activePassword)
            }.onSuccess { found ->
                _state.update {
                    it.copy(
                        redactionQueue = it.redactionQueue + found,
                        statusBanner = if (found.isEmpty()) "No matches found for \"$query\"" else "Queued ${found.size} redaction mark(s)",
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Redaction search failed") }
            }
        }
    }

    fun removeQueuedRedaction(index: Int) {
        _state.update { st ->
            if (index !in st.redactionQueue.indices) st
            else st.copy(redactionQueue = st.redactionQueue.filterIndexed { i, _ -> i != index })
        }
    }

    fun clearRedactionQueue() = _state.update { it.copy(redactionQueue = emptyList()) }

    fun applyPermanentRedaction() {
        val file = activeFile() ?: return
        val doc = _state.value.document ?: return
        val targets = _state.value.redactionQueue
        if (targets.isEmpty()) return
        runInPlacePdfMutation(
            title = "Applying Permanent Redaction",
            message = "Stripping underlying text & image streams...",
            file = file,
            recordUndoSnapshot = false,
            onAfterSuccess = {
                _saveFeedbackEvents.tryEmit(
                    SaveFeedbackEvent(
                        kind = SaveSealKind.FILE_LOCKED,
                        subtitle = "Redacted · ${doc.title}",
                        documentKey = "${doc.id}_redact",
                    )
                )
            },
        ) {
            val result = securityDiffEngine.applyPermanentRedaction(file, targets, _state.value.activePassword)
            _state.update { it.copy(redactionQueue = emptyList(), workMode = StudioWorkMode.READ) }
            "Redacted ${result.regionsBurned} region(s) across ${result.pagesRedacted} page(s)."
        }
    }

    // --- Forms, Fill & Sign, Digital Certificates ---
    fun saveFormValues(values: Map<String, String>) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Saving Form Data", "Updating form fields...", file) {
            formSigEngine.fillFormFields(file, values, _state.value.activePassword)
            "Form fields saved"
        }
    }

    fun resetFormFields() {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Resetting Form", "Clearing form values...", file) {
            formSigEngine.resetFormFields(file, _state.value.activePassword)
            "Form fields reset"
        }
    }

    fun exportFormDataJson() {
        val file = activeFile() ?: return
        val title = sanitizeFileBase(_state.value.document?.title ?: "form")
        runPdfMutation("Exporting Form Data", "Writing form data export...") {
            val out = documentRepo.uniqueFile(documentRepo.exportsDir, "${title}_formdata.json")
            formSigEngine.exportFormDataJson(file, out, _state.value.activePassword)
            "Exported form data to ${out.name}"
        }
    }

    fun importFormDataJson(uri: Uri) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Importing Form Data", "Filling form fields...", file) {
            val tmp = copyUriToCache(uri, "form_import.json")
            try {
                formSigEngine.importFormDataJson(file, tmp, _state.value.activePassword)
                "Imported form data"
            } finally {
                tmp.delete()
            }
        }
    }

    fun createSavedSignature(label: String, isInitials: Boolean, pngBytes: ByteArray) {
        viewModelScope.launch {
            runCatching {
                documentRepo.saveSignature(label, isInitials, pngBytes)
            }.onSuccess { sig ->
                _state.update {
                    it.copy(
                        activeSignatureToPlace = sig,
                        activeAutofillTextToPlace = null,
                        workMode = StudioWorkMode.FILL_SIGN,
                        statusBanner = "Tap anywhere on the page to place ${sig.label}",
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Unable to save signature") }
            }
        }
    }

    fun deleteSavedSignature(sig: SavedSignature) {
        viewModelScope.launch { runCatching { documentRepo.deleteSignature(sig.id, sig.imagePath) } }
    }

    fun saveAutofillProfile(profile: AutofillProfile) {
        viewModelScope.launch { runCatching { documentRepo.saveAutofillProfile(profile) } }
    }

    fun armSignaturePlacement(sig: SavedSignature) {
        _state.update {
            it.copy(
                activeSignatureToPlace = sig,
                activeAutofillTextToPlace = null,
                workMode = StudioWorkMode.FILL_SIGN,
                statusBanner = "Tap on the page to place \"${sig.label}\"",
            )
        }
    }

    fun armAutofillPlacement(text: String) {
        _state.update {
            it.copy(
                activeSignatureToPlace = null,
                activeAutofillTextToPlace = text,
                workMode = StudioWorkMode.FILL_SIGN,
                statusBanner = "Tap on the page to place \"$text\"",
            )
        }
    }

    fun placeArmedFillAndSignItem(pageIndex: Int, nx: Float, ny: Float) {
        val file = activeFile() ?: return
        val sig = _state.value.activeSignatureToPlace
        val autofill = _state.value.activeAutofillTextToPlace
        if (sig != null) {
            val w = if (sig.isInitials) 0.14f else 0.28f
            val h = if (sig.isInitials) 0.065f else 0.09f
            val rect = PdfRectF(
                left = (nx - w / 2f).coerceIn(0.02f, 1f - w),
                top = (ny - h / 2f).coerceIn(0.02f, 1f - h),
                right = (nx + w / 2f).coerceIn(w, 0.98f),
                bottom = (ny + h / 2f).coerceIn(h, 0.98f),
            )
            runInPlacePdfMutation("Placing Signature", "Embedding signature into page...", file) {
                formSigEngine.stampVisualSignature(file, pageIndex, File(sig.imagePath), rect, _state.value.activePassword)
                _state.update { it.copy(activeSignatureToPlace = null, workMode = StudioWorkMode.READ) }
                "Signature placed on Page ${pageIndex + 1}"
            }
        } else if (!autofill.isNullOrBlank()) {
            runInPlacePdfMutation("Placing Autofill Text", "Writing text onto page...", file) {
                formSigEngine.stampAutofillText(file, pageIndex, autofill, nx, ny, 11f, _state.value.activePassword)
                _state.update { it.copy(activeAutofillTextToPlace = null, workMode = StudioWorkMode.READ) }
                "Placed \"$autofill\" on Page ${pageIndex + 1}"
            }
        }
    }

    fun signWithPkcs12Certificate(
        certUri: Uri?,
        certPassword: String,
        signerName: String,
        reason: String,
        location: String,
        generateSelfSignedIfNull: Boolean,
    ) {
        val file = activeFile() ?: return
        val title = sanitizeFileBase(_state.value.document?.title ?: "Document")
        runPdfMutation("Digital Certificate Signing", "Computing CMS/PKCS#7 RSA-SHA256 signature...") {
            val certFile = if (certUri != null) {
                copyUriToCache(certUri, "cert.p12")
            } else if (generateSelfSignedIfNull) {
                val generated = File(documentRepo.signaturesDir, "folio_self_signed.p12")
                formSigEngine.generateSelfSignedPkcs12(generated, signerName.ifBlank { "Folio Signer" }, "Folio Studio", certPassword.ifBlank { "folio1234" })
            } else {
                throw IllegalArgumentException("Select a .p12/.pfx certificate or enable local certificate generation")
            }
            val effectivePwd = certPassword.ifBlank { "folio1234" }
            val signedOut = documentRepo.uniqueFile(documentRepo.documentsDir, "${title}_signed.pdf")
            formSigEngine.signPdfWithPkcs12(file, signedOut, certFile, effectivePwd, signerName, reason, location, _state.value.activePassword)
            val newDoc = documentRepo.registerLocalPdf(signedOut, title = signedOut.nameWithoutExtension)
            val sigs = formSigEngine.inspectDigitalSignatures(signedOut, _state.value.activePassword)
            _state.update { it.copy(digitalSignatures = sigs) }
            "Cryptographically signed copy saved: ${newDoc.title}.pdf"
        }
    }

    // --- Security, Metadata & Sanitization ---
    fun encryptDocument(permissions: EncryptionPermissions) {
        val file = activeFile() ?: return
        val doc = _state.value.document
        val title = sanitizeFileBase(doc?.title ?: "Document")
        runPdfMutation("AES-256 Encryption", "Applying 256-bit AES encryption & permissions...") {
            val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "${title}_protected.pdf")
            securityDiffEngine.encryptPdfAes256(file, outFile, permissions, _state.value.activePassword)
            documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension, isEncrypted = true)
            _saveFeedbackEvents.tryEmit(
                SaveFeedbackEvent(
                    kind = SaveSealKind.FILE_LOCKED,
                    subtitle = outFile.name,
                    documentKey = outFile.name,
                )
            )
            "Encrypted AES-256 PDF saved: ${outFile.name}"
        }
    }

    fun unlockAndRemovePassword(password: String) {
        val file = activeFile() ?: return
        val title = sanitizeFileBase(_state.value.document?.title ?: "Document")
        runPdfMutation("Removing Encryption", "Decrypting PDF with supplied password...") {
            val outFile = documentRepo.uniqueFile(documentRepo.documentsDir, "${title}_unlocked.pdf")
            securityDiffEngine.unlockPdf(file, outFile, password)
            documentRepo.registerLocalPdf(outFile, title = outFile.nameWithoutExtension, isEncrypted = false)
            "Unlocked copy saved: ${outFile.name}"
        }
    }

    fun updateMetadata(title: String, author: String, subject: String, keywords: String) {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Updating Properties", "Writing PDF metadata dictionary...", file) {
            securityDiffEngine.updateMetadata(file, title, author, subject, keywords, _state.value.activePassword)
            "Document properties updated"
        }
    }

    fun sanitizeDocument() {
        val file = activeFile() ?: return
        runInPlacePdfMutation("Sanitizing Document", "Stripping hidden metadata, XMP, and scripts...", file) {
            securityDiffEngine.sanitizeDocument(file, _state.value.activePassword)
            "Document sanitized: metadata, XMP, and embedded actions removed"
        }
    }

    // --- Export, Compression, OCR, Comparison & Share ---
    fun exportDocument(format: String) {
        val file = activeFile() ?: return
        val base = _state.value.document?.title?.replace(Regex("[^a-zA-Z0-9._-]"), "_") ?: "export"
        runPdfMutation("Exporting to $format", "Converting document...") {
            when (format) {
                "DOCX" -> {
                    val out = documentRepo.uniqueFile(documentRepo.exportsDir, "$base.docx")
                    conversionEngine.exportToDocx(file, out, _state.value.activePassword)
                    _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.EXPORTED, out.name, out.name))
                    "Exported Word document: ${out.name}"
                }
                "XLSX" -> {
                    val out = documentRepo.uniqueFile(documentRepo.exportsDir, "$base.xlsx")
                    conversionEngine.exportToXlsx(file, out, _state.value.activePassword)
                    _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.EXPORTED, out.name, out.name))
                    "Exported Excel workbook: ${out.name}"
                }
                "PPTX" -> {
                    val out = documentRepo.uniqueFile(documentRepo.exportsDir, "$base.pptx")
                    conversionEngine.exportToPptx(file, out, _state.value.activePassword) { cur, tot ->
                        _state.update { it.copy(busyMessage = "Rendering slide $cur of $tot...", busyProgress = cur.toFloat() / tot.coerceAtLeast(1)) }
                    }
                    _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.EXPORTED, out.name, out.name))
                    "Exported PowerPoint deck: ${out.name}"
                }
                "PNG", "JPEG" -> {
                    val dir = File(documentRepo.exportsDir, "${base}_images").apply { mkdirs() }
                    val imgs = conversionEngine.exportToImages(file, dir, base, asPng = format == "PNG", dpi = 200, password = _state.value.activePassword) { cur, tot ->
                        _state.update { it.copy(busyMessage = "Rendering page $cur of $tot...", busyProgress = cur.toFloat() / tot.coerceAtLeast(1)) }
                    }
                    _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.EXPORTED, "${imgs.size} $format image(s)", "${base}_$format"))
                    "Exported ${imgs.size} high-DPI $format image(s)"
                }
                else -> {
                    val out = documentRepo.uniqueFile(documentRepo.exportsDir, "$base.txt")
                    conversionEngine.exportToPlainText(file, out, _state.value.activePassword)
                    _saveFeedbackEvents.tryEmit(SaveFeedbackEvent(SaveSealKind.EXPORTED, out.name, out.name))
                    "Exported plain text: ${out.name}"
                }
            }
        }
    }

    fun compressDocument(preset: CompressionPreset, shareAfter: Boolean = false) {
        val file = activeFile() ?: return
        val base = sanitizeFileBase(_state.value.document?.title ?: "Document")
        runPdfMutation("Optimizing PDF", "Compressing images and streams (${preset.label})...") {
            val out = documentRepo.uniqueFile(documentRepo.exportsDir, "${base}_${preset.name.lowercase()}.pdf")
            val result = conversionEngine.compressPdf(file, out, preset, _state.value.activePassword) { cur, tot ->
                _state.update { it.copy(busyMessage = "Optimizing page $cur of $tot...", busyProgress = cur.toFloat() / tot.coerceAtLeast(1)) }
            }
            documentRepo.registerLocalPdf(out, title = out.nameWithoutExtension)
            _state.update { it.copy(lastCompressionResult = result) }
            if (shareAfter) {
                shareFileIntent(out, "application/pdf")
            } else {
                _saveFeedbackEvents.tryEmit(
                    SaveFeedbackEvent(
                        kind = SaveSealKind.SAVED,
                        subtitle = "Saved ${result.savedPercent}% · ${out.name}",
                        documentKey = out.name,
                    )
                )
            }
            "Compressed: saved ${result.savedPercent}% (${formatSize(result.originalBytes)} → ${formatSize(result.compressedBytes)})"
        }
    }

    fun runOcrOnCurrentDocument() {
        val file = activeFile() ?: return
        runInPlacePdfMutation("On-Device OCR", "Recognizing text and embedding searchable layer...", file) {
            val res = ocrEngine.makePdfSearchable(file, file, _state.value.activePassword) { cur, tot, words ->
                _state.update { it.copy(busyMessage = "Page $cur of $tot · $words words", busyProgress = cur.toFloat() / tot.coerceAtLeast(1)) }
            }
            "OCR complete: ${res.totalWordsRecognized} searchable words embedded"
        }
    }

    fun compareWithOtherPdf(otherUri: Uri) {
        val file = activeFile() ?: return
        runPdfMutation("Comparing Documents", "Computing text & visual diff...") {
            val otherTmp = copyUriToCache(otherUri, "compare_right.pdf")
            try {
                val diffDir = File(context.cacheDir, "diffs").apply { mkdirs() }
                val report = securityDiffEngine.compareDocuments(file, otherTmp, diffDir) { cur, tot ->
                    _state.update { it.copy(busyMessage = "Comparing page $cur of $tot...", busyProgress = cur.toFloat() / tot.coerceAtLeast(1)) }
                }
                _state.update { it.copy(diffReport = report) }
                "Compared ${report.pages.size} page(s)"
            } finally {
                otherTmp.delete()
            }
        }
    }

    fun shareOriginal() {
        val file = activeFile() ?: return
        shareFileIntent(file, "application/pdf")
    }

    /**
     * Saves the active PDF (or a flattened copy with pending annotations burned in) directly to
     * any device folder / Downloads / Drive destination picked via SAF CreateDocument.
     */
    fun saveCopyToUri(destUri: Uri, flattenAnnotations: Boolean = false) {
        val file = activeFile() ?: return
        val doc = _state.value.document
        val payloads = _annotations.value.toPayloads()
        runPdfMutation(
            title = if (flattenAnnotations) "Saving Locked PDF" else "Saving PDF to Device",
            message = "Writing PDF file to selected folder...",
        ) {
            withContext(Dispatchers.IO) {
                var tempFlat: File? = null
                try {
                    val sourceToWrite = if (flattenAnnotations || payloads.isNotEmpty()) {
                        File(context.cacheDir, "save_flat_${System.nanoTime()}.pdf").also { out ->
                            tempFlat = out
                            editEngine.flattenAnnotationsToCopy(file, out, payloads, _state.value.activePassword)
                        }
                    } else {
                        file
                    }
                    context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                        sourceToWrite.inputStream().buffered().use { inp ->
                            inp.copyTo(out)
                        }
                        out.flush()
                    } ?: throw IllegalStateException("Could not open destination for saving")
                } finally {
                    tempFlat?.let { runCatching { it.delete() } }
                }
            }
            _saveFeedbackEvents.tryEmit(
                SaveFeedbackEvent(
                    kind = SaveSealKind.SAVED,
                    subtitle = "${doc?.title ?: "Document"}.pdf",
                    documentKey = "${doc?.id.orEmpty()}_copy",
                    editRevision = editHistory.editRevision,
                )
            )
            if (flattenAnnotations) "Saved locked PDF copy to device" else "Saved PDF copy to device"
        }
    }

    fun shareFileIntent(file: File, mimeType: String) {
        runCatching {
            // Stage strictly inside cacheDir/shared_exports/ (matching narrowed FileProvider paths)
            val staged = SharedExportStager.stageForSharing(context, file)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = "Could not share file: ${err.message ?: "no handler available"}") }
        }
    }

    fun cancelActiveOperation() {
        activeOperationJob?.cancel()
        _state.update { it.copy(isBusy = false, busyProgress = null, statusBanner = "Operation cancelled") }
    }

    fun clearNotices() = _state.update { it.copy(statusBanner = null, errorMessage = null) }

    fun activeFile(): File? {
        vaultSessionFile?.takeIf { it.exists() }?.let { return it }
        return _state.value.document?.filePath?.let(::File)?.takeIf { it.exists() }
    }

    private suspend fun reloadAfterMutation(file: File) {
        val pwd = _state.value.activePassword
        tileRenderer.clearCache()
        val dims = tileRenderer.openDocument(file, pwd, forceReload = true)
        val meta = runCatching { textEngine.inspectMetadata(file, pwd) }.getOrNull()
        val forms = runCatching { formSigEngine.readFormFields(file, pwd) }.getOrDefault(emptyList())
        val sigs = runCatching { formSigEngine.inspectDigitalSignatures(file, pwd) }.getOrDefault(emptyList())
        _state.value.document?.let { doc ->
            documentRepo.updateDocumentMetadata(doc.id, dims.size, file.length(), meta?.isEncrypted ?: false)
        }
        _state.update {
            it.copy(
                pageDimensions = dims,
                metadata = meta,
                formFields = forms,
                digitalSignatures = sigs,
                renderRevision = it.renderRevision + 1,
            )
        }
    }

    private fun sanitizeFileBase(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').ifBlank { "Document" }

    private fun runInPlacePdfMutation(
        title: String,
        message: String,
        file: File,
        recordUndoSnapshot: Boolean = true,
        onAfterSuccess: (suspend () -> Unit)? = null,
        block: suspend () -> String,
    ) {
        activeOperationJob?.cancel()
        activeOperationJob = viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = title, busyMessage = message, busyProgress = null, errorMessage = null) }
            val beforeSnap = if (recordUndoSnapshot && file.exists() && file.length() <= 30L * 1024L * 1024L) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        File(undoSnapshotsDir, "undo_before_${System.nanoTime()}.pdf").also { file.copyTo(it, overwrite = true) }
                    }
                }.getOrNull()
            } else null

            // Release native PdfRenderer mmap handle before mutating the PDF file in-place
            runCatching { tileRenderer.close() }
            val result = runCatching { block() }
            if (result.isSuccess && _state.value.isVaultLockedDocument) {
                _state.value.document?.id?.let { docId ->
                    runCatching { vaultLockRepo.commitVaultSessionChanges(docId) }
                }
            }
            if (result.isSuccess && beforeSnap != null && file.exists()) {
                val afterSnap = runCatching {
                    withContext(Dispatchers.IO) {
                        File(undoSnapshotsDir, "undo_after_${System.nanoTime()}.pdf").also { file.copyTo(it, overwrite = true) }
                    }
                }.getOrNull()
                if (afterSnap != null) {
                    editHistory.record(EditorUndoAction.PdfFileChange(beforeSnap.absolutePath, afterSnap.absolutePath, title))
                    syncEditHistoryState()
                }
            } else if (result.isFailure) {
                beforeSnap?.delete()
            }

            runCatching { if (file.exists()) reloadAfterMutation(file) }
            result
                .onSuccess { msg ->
                    _state.update { it.copy(isBusy = false, busyProgress = null, statusBanner = msg) }
                    onAfterSuccess?.invoke()
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _state.update { it.copy(isBusy = false, busyProgress = null, errorMessage = err.message ?: "Operation failed") }
                }
        }
    }

    private fun runPdfMutation(title: String, message: String, block: suspend () -> String) {
        activeOperationJob?.cancel()
        activeOperationJob = viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyTitle = title, busyMessage = message, busyProgress = null, errorMessage = null) }
            runCatching { block() }
                .onSuccess { msg ->
                    _state.update { it.copy(isBusy = false, busyProgress = null, statusBanner = msg) }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _state.update { it.copy(isBusy = false, busyProgress = null, errorMessage = err.message ?: "Operation failed") }
                }
        }
    }

    private suspend fun copyUriToCache(uri: Uri, suffix: String): File = withContext(Dispatchers.IO) {
        val f = File(context.cacheDir, "rdr_${System.nanoTime()}_$suffix")
        context.contentResolver.openInputStream(uri)?.use { input ->
            f.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot read selected file")
        f
    }

    private fun List<CachedAnnotation>.toPayloads(): List<PdfAnnotationPayload> = map { ann ->
        PdfAnnotationPayload(
            pageIndex = ann.pageIndex,
            kind = ann.kind.name,
            author = ann.author,
            colorArgb = ann.colorArgb,
            opacity = ann.opacity,
            strokeWidth = ann.strokeWidth,
            textContent = ann.textContent,
            bounds = PdfRectF(ann.bounds.left, ann.bounds.top, ann.bounds.right, ann.bounds.bottom),
            points = ann.points.map { it.x to it.y },
            attachmentPath = ann.attachmentPath,
            measurementLabel = ann.measurementLabel,
        )
    }

    companion object {
        fun formatSize(bytes: Long): String = when {
            bytes >= 1024L * 1024L -> "${"%.2f".format(bytes / (1024f * 1024f))} MB"
            bytes >= 1024L -> "${"%.1f".format(bytes / 1024f)} KB"
            else -> "$bytes B"
        }
    }
}
