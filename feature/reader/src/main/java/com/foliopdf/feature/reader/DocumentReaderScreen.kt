package com.foliopdf.feature.reader

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.data.model.NormalizedRect
import com.foliopdf.core.data.model.PageViewMode
import com.foliopdf.core.designsystem.components.FolioActionRow
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioIconButton
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioProgressDialog
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSkeletonBox
import com.foliopdf.core.designsystem.components.FolioSnackbarHost
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.components.FolioTextButton
import com.foliopdf.core.designsystem.components.LocalSaveFeedbackController
import com.foliopdf.core.designsystem.components.SaveFeedbackEvent
import com.foliopdf.core.designsystem.components.SaveSealKind
import com.foliopdf.core.designsystem.components.folioPressScale
import com.foliopdf.core.designsystem.theme.FolioMotion
import com.foliopdf.core.designsystem.theme.FolioPalette
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.folioSharedDocumentBounds
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import com.foliopdf.core.designsystem.theme.tabular
import com.foliopdf.core.pdfengine.CompressionPreset
import com.foliopdf.core.pdfengine.PdfPageDimension
import com.foliopdf.core.pdfengine.PdfRectF
import com.foliopdf.core.pdfengine.PdfSearchMatch
import com.foliopdf.feature.ai.AiAssistantSheetContent
import com.foliopdf.feature.editor.AnnotationContextualToolbar
import com.foliopdf.feature.editor.CommentsReviewSheetContent
import com.foliopdf.feature.editor.FullPdfEditSheetContent
import com.foliopdf.feature.editor.MeasurementScale
import com.foliopdf.feature.editor.PageAnnotationOverlay
import com.foliopdf.feature.editor.RedactionSheetContent
import com.foliopdf.feature.editor.StudioWorkMode
import com.foliopdf.feature.reader.tts.ReadAloudBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private enum class SimpleEditorTool(val label: String) {
    NONE("None"),
    HIGHLIGHT("Highlight"),
    DRAW("Draw"),
    TEXT("Text"),
    SIGN("Sign"),
}

private enum class ReaderSheet {
    NONE,
    DISPLAY,
    OUTLINE,
    SEARCH,
    TTS,
    REVIEW,
    EDIT_PDF,
    REDACT,
    FORMS_SIGN,
    SECURITY,
    EXPORT,
    STAMP_PICKER,
    CALIBRATION,
    AI_ASSISTANT,
    DIFF_REPORT,
    MORE_MENU,
    UNSAVED_GUARD,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentReaderScreen(
    documentId: String,
    initialAction: String? = null,
    onNavigateBack: () -> Unit,
    onOpenOrganizer: (documentId: String, password: String?) -> Unit,
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val haptics = rememberFolioHaptics()
    val saveFeedback = LocalSaveFeedbackController.current
    val snackbarHostState = remember { SnackbarHostState() }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val openTabs by viewModel.openTabs.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val annotations by viewModel.annotations.collectAsStateWithLifecycle()
    val savedSignatures by viewModel.savedSignatures.collectAsStateWithLifecycle()
    val autofillProfile by viewModel.autofillProfile.collectAsStateWithLifecycle()
    val ttsState by ReadAloudBus.state.collectAsStateWithLifecycle()

    var activeSheet by remember { mutableStateOf(ReaderSheet.NONE) }
    var isEditorMode by rememberSaveable(documentId) { mutableStateOf(false) }
    var activeSimpleTool by rememberSaveable(documentId) { mutableStateOf(SimpleEditorTool.NONE) }
    var showOpenModePrompt by rememberSaveable(documentId) { mutableStateOf(false) }
    var appliedDefaultOpenMode by rememberSaveable(documentId) { mutableStateOf(false) }
    var exitTargetAfterGuard by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showThumbnailScrubber by remember { mutableStateOf(false) }
    var isSearchBarOpen by remember { mutableStateOf(false) }
    var searchInput by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    // Forward intentional save/export/lock completions to centralized Folio Seal overlay
    LaunchedEffect(viewModel, saveFeedback) {
        viewModel.saveFeedbackEvents.collect { event ->
            saveFeedback.trigger(event)
        }
    }

    // Apply Default Open Mode preference (Viewer / Ask each time / Editor) when no explicit tool action was requested
    LaunchedEffect(state.document?.id, state.pageDimensions.size, prefs.defaultDocumentOpenMode, initialAction) {
        if (!appliedDefaultOpenMode && state.document != null && state.pageDimensions.isNotEmpty() && initialAction.isNullOrBlank()) {
            appliedDefaultOpenMode = true
            when (prefs.defaultDocumentOpenMode.uppercase()) {
                "EDITOR" -> {
                    isEditorMode = true
                    activeSimpleTool = SimpleEditorTool.HIGHLIGHT
                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.HIGHLIGHT, isEraserActive = false))
                    viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                }
                "ASK" -> showOpenModePrompt = true
                else -> isEditorMode = false
            }
        }
    }

    // Dynamically enable FLAG_SECURE on Vault documents & password dialogs; wipe decrypted session on exit!
    DisposableEffect(activity, state.isVaultLockedDocument, state.passwordRequired) {
        val win = activity?.window
        val secure = state.isVaultLockedDocument || state.passwordRequired
        if (secure && win != null) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            if (secure && win != null) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
    DisposableEffect(documentId) {
        onDispose {
            viewModel.wipeActiveVaultSession()
        }
    }

    fun requestExitEditorOrReader(exitAction: () -> Unit) {
        val hasUnsaved = state.hasUnsavedSubstantiveChanges || annotations.isNotEmpty()
        if (isEditorMode && hasUnsaved) {
            exitTargetAfterGuard = exitAction
            activeSheet = ReaderSheet.UNSAVED_GUARD
        } else {
            exitAction()
        }
    }

    BackHandler(enabled = isEditorMode && (state.hasUnsavedSubstantiveChanges || annotations.isNotEmpty())) {
        requestExitEditorOrReader {
            isEditorMode = false
            activeSimpleTool = SimpleEditorTool.NONE
            viewModel.setWorkMode(StudioWorkMode.READ)
        }
    }

    // Measured Top & Bottom Chrome heights so Page 1 NEVER clips under header & NEVER jumps in immersive mode!
    val density = LocalDensity.current
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var measuredTopChromePx by remember { mutableIntStateOf(0) }
    var measuredBottomChromePx by remember { mutableIntStateOf(0) }
    val stableTopPadding = maxOf(
        statusBarTopDp + 60.dp,
        with(density) { measuredTopChromePx.toDp() },
    ) + 14.dp
    val stableBottomPadding = maxOf(
        navBarBottomDp + 76.dp,
        with(density) { measuredBottomChromePx.toDp() },
    ) + 18.dp

    // Pending interactive annotation dialogs
    var pendingTextAnn by remember { mutableStateOf<Triple<Int, AnnotationKind, NormalizedRect>?>(null) }
    var pendingTextInput by remember { mutableStateOf("") }
    var pendingAudioPin by remember { mutableStateOf<Pair<Int, NormalizedRect>?>(null) }
    var pendingFilePin by remember { mutableStateOf<Pair<Int, NormalizedRect>?>(null) }
    var activePinViewer by remember { mutableStateOf<CachedAnnotation?>(null) }

    // Pending image insert/replace params
    var pendingInsertImgSpec by remember { mutableStateOf<Triple<PdfRectF, Float, Float>?>(null) }
    var pendingReplaceImgName by remember { mutableStateOf<String?>(null) }

    val pickInsertImg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val spec = pendingInsertImgSpec
        if (uri != null && spec != null) {
            viewModel.insertImageFromUri(uri, spec.first, spec.second, spec.third)
        }
        pendingInsertImgSpec = null
    }
    val pickReplaceImg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val name = pendingReplaceImgName
        if (uri != null && name != null) {
            viewModel.replaceImageFromUri(name, uri)
        }
        pendingReplaceImgName = null
    }
    val pickCustomStampImg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    runCatching {
                        val dest = File(context.filesDir, "signatures/stamp_${System.nanoTime()}.png").apply { parentFile?.mkdirs() }
                        context.contentResolver.openInputStream(uri)?.use { input -> dest.outputStream().use { input.copyTo(it) } }
                        dest.takeIf { it.exists() && it.length() > 0L }?.absolutePath
                    }.getOrNull()
                }
                if (savedPath != null) {
                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(customStampPath = savedPath))
                }
            }
        }
    }
    val pickAttachmentFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val pin = pendingFilePin
        val docId = state.document?.id
        if (uri != null && pin != null && docId != null) {
            scope.launch {
                val dest = withContext(Dispatchers.IO) {
                    runCatching {
                        val safeTail = (uri.lastPathSegment?.substringAfterLast('/') ?: "file").replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        val out = File(context.filesDir, "audio_notes/att_${System.nanoTime()}_$safeTail").apply { parentFile?.mkdirs() }
                        context.contentResolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } }
                        out.takeIf { it.exists() && it.length() > 0L }
                    }.getOrNull()
                }
                if (dest != null) {
                    viewModel.saveAnnotation(
                        CachedAnnotation(
                            id = UUID.randomUUID().toString(),
                            documentId = docId,
                            pageIndex = pin.first,
                            kind = AnnotationKind.FILE_ATTACHMENT,
                            author = prefs.defaultAuthorName,
                            colorArgb = 0xFF1A56DBL,
                            textContent = dest.name,
                            bounds = pin.second,
                            attachmentPath = dest.absolutePath,
                        )
                    )
                }
            }
        }
        pendingFilePin = null
    }
    val pickComparePdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.compareWithOtherPdf(uri)
        }
    }
    val saveCopyToDeviceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) viewModel.saveCopyToUri(uri, flattenAnnotations = false)
    }
    val saveFlattenedToDeviceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        if (uri != null) viewModel.saveCopyToUri(uri, flattenAnnotations = true)
    }
    val readAloudNotificationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        // Proceed gracefully even if notification permission is denied on Android 13+;
        // ReadAloudService handles foreground playback and notification errors safely.
        viewModel.startReadAloudFromCurrentPage()
    }
    val startReadAloudWithNotificationCheck: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            readAloudNotificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startReadAloudFromCurrentPage()
        }
    }

    var handledInitialAction by remember(documentId, initialAction) { mutableStateOf(false) }

    LaunchedEffect(documentId) {
        viewModel.openDocument(documentId)
    }

    // Jump straight into the requested tool when launched from the Tools Hub or Folio AI!
    LaunchedEffect(state.document?.id, state.pageDimensions.size, initialAction, handledInitialAction) {
        if (!handledInitialAction && state.document != null && state.pageDimensions.isNotEmpty() && !initialAction.isNullOrBlank()) {
            handledInitialAction = true
            when (initialAction.uppercase()) {
                "ANNOTATE" -> {
                    isEditorMode = true
                    viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                }
                "EDIT" -> {
                    isEditorMode = true
                    viewModel.setWorkMode(StudioWorkMode.EDIT_PDF)
                    activeSheet = ReaderSheet.EDIT_PDF
                }
                "SIGN" -> {
                    isEditorMode = true
                    activeSheet = ReaderSheet.FORMS_SIGN
                }
                "EXPORT", "COMPRESS" -> {
                    isEditorMode = true
                    activeSheet = ReaderSheet.EXPORT
                }
                "PROTECT" -> {
                    isEditorMode = true
                    activeSheet = ReaderSheet.SECURITY
                }
                "COMPARE" -> {
                    isEditorMode = true
                    pickComparePdf.launch(arrayOf("application/pdf"))
                }
                "AI" -> activeSheet = ReaderSheet.AI_ASSISTANT
                "TTS" -> activeSheet = ReaderSheet.TTS
            }
        }
    }

    // Auto-reload if file was modified while visiting Page Organizer
    val lifecycleOwner = LocalLifecycleOwner.current
    var lastObservedModified by remember(documentId) { mutableStateOf(0L) }
    DisposableEffect(lifecycleOwner, documentId) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val f = viewModel.activeFile()
                if (f != null && lastObservedModified != 0L && f.lastModified() != lastObservedModified) {
                    viewModel.openDocument(documentId, state.activePassword)
                }
                if (f != null) lastObservedModified = f.lastModified()
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                viewModel.activeFile()?.let { lastObservedModified = it.lastModified() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.diffReport) {
        if (state.diffReport != null) activeSheet = ReaderSheet.DIFF_REPORT
    }

    LaunchedEffect(state.statusBanner, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotices()
        }
    }

    // Window Brightness & Keep Screen On management
    DisposableEffect(activity, prefs.keepScreenOn, prefs.readerBrightness) {
        val win = activity?.window
        if (win != null) {
            if (prefs.keepScreenOn) win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val lp = win.attributes
            lp.screenBrightness = if (prefs.readerBrightness < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else prefs.readerBrightness
            win.attributes = lp
        }
        onDispose {
            val w = activity?.window
            if (w != null) {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }

    // STRICT DECOUPLING: Viewer backdrop follows App Theme ONLY; rendered pages ALWAYS retain 100% authentic original colors!
    val isDarkUi = FolioTheme.colors.isDark
    val canvasBg = when {
        prefs.appThemeMode == "AMOLED" -> Color.Black
        isDarkUi -> FolioPalette.ViewerBackdropDark
        else -> FolioPalette.ViewerBackdropLight
    }

    val measurementScale = remember(prefs.measurementPageUnitsPerCm, prefs.measurementRealWorldPerCm, prefs.measurementUnit) {
        MeasurementScale(prefs.measurementPageUnitsPerCm, prefs.measurementRealWorldPerCm, prefs.measurementUnit)
    }

    val verticalListState = rememberLazyListState()
    val horizontalPagerState = rememberPagerState(pageCount = { state.pageDimensions.size.coerceAtLeast(1) })
    val spreadPages = remember(state.pageDimensions.size, prefs.twoPageCoverPage) {
        buildSpreadPairs(state.pageDimensions.size, prefs.twoPageCoverPage)
    }
    val spreadPagerState = rememberPagerState(pageCount = { spreadPages.size.coerceAtLeast(1) })

    // Live debounced in-document search while typing
    LaunchedEffect(searchInput, isSearchBarOpen) {
        if (!isSearchBarOpen) return@LaunchedEffect
        val q = searchInput.trim()
        if (q.isEmpty()) {
            viewModel.clearSearch()
            return@LaunchedEffect
        }
        delay(200L)
        viewModel.performSearch(q)
    }

    LaunchedEffect(isSearchBarOpen) {
        if (isSearchBarOpen) {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    // Floating Page Scrubber visibility (appears smoothly on scroll/drag, fades out when idle)
    var isDraggingScrubber by remember { mutableStateOf(false) }
    var showFloatingScrubber by remember { mutableStateOf(false) }
    val isAnyScrolling = verticalListState.isScrollInProgress || horizontalPagerState.isScrollInProgress || spreadPagerState.isScrollInProgress
    LaunchedEffect(isAnyScrolling, isDraggingScrubber, state.currentPageIndex) {
        if (state.pageDimensions.size > 1 && (isAnyScrolling || isDraggingScrubber)) {
            showFloatingScrubber = true
        } else if (showFloatingScrubber) {
            delay(1600L)
            showFloatingScrubber = false
        }
    }

    // Sync active page changes from scroll/pager
    LaunchedEffect(verticalListState, prefs.pageViewMode) {
        if (prefs.pageViewMode == PageViewMode.CONTINUOUS_VERTICAL) {
            snapshotFlow { verticalListState.firstVisibleItemIndex }.distinctUntilChanged().collect { idx ->
                if (state.pageDimensions.isNotEmpty()) viewModel.setCurrentPage(idx)
            }
        }
    }
    LaunchedEffect(horizontalPagerState, prefs.pageViewMode) {
        if (prefs.pageViewMode == PageViewMode.HORIZONTAL_SWIPE || prefs.pageViewMode == PageViewMode.SINGLE_PAGE) {
            snapshotFlow { horizontalPagerState.currentPage }.distinctUntilChanged().collect { idx ->
                if (state.pageDimensions.isNotEmpty()) viewModel.setCurrentPage(idx)
            }
        }
    }

    // Auto-scroll loop
    LaunchedEffect(state.isAutoScrolling, prefs.autoScrollSpeedPxPerSec, prefs.pageViewMode) {
        if (state.isAutoScrolling && prefs.pageViewMode == PageViewMode.CONTINUOUS_VERTICAL) {
            while (state.isAutoScrolling) {
                runCatching { verticalListState.dispatchRawDelta(prefs.autoScrollSpeedPxPerSec / 30f) }
                delay(33L)
            }
        }
    }

    fun jumpToPage(pageIdx: Int, normalizedYInPage: Float? = null) {
        val clamped = pageIdx.coerceIn(0, (state.pageDimensions.size - 1).coerceAtLeast(0))
        viewModel.setCurrentPage(clamped)
        scope.launch {
            when (prefs.pageViewMode) {
                PageViewMode.CONTINUOUS_VERTICAL -> {
                    val approxPagePx = verticalListState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1100
                    val viewportH = verticalListState.layoutInfo.viewportSize.height.coerceAtLeast(600)
                    val offsetPx = if (normalizedYInPage != null) {
                        ((normalizedYInPage * approxPagePx) - (viewportH * 0.35f)).toInt().coerceAtLeast(0)
                    } else 0
                    verticalListState.animateScrollToItem(clamped, scrollOffset = offsetPx)
                }
                PageViewMode.HORIZONTAL_SWIPE, PageViewMode.SINGLE_PAGE -> horizontalPagerState.animateScrollToPage(clamped)
                PageViewMode.TWO_PAGE_SPREAD -> {
                    val spreadIdx = spreadPages.indexOfFirst { it.first == clamped || it.second == clamped }.coerceAtLeast(0)
                    spreadPagerState.animateScrollToPage(spreadIdx)
                }
            }
        }
    }

    fun jumpToSearchMatch(match: PdfSearchMatch?) {
        if (match == null) return
        jumpToPage(match.pageIndex, match.boundsNormalized?.top)
    }

    // Auto-scroll to first search result whenever a new search completes
    LaunchedEffect(state.searchMatches, state.searchQuery) {
        val first = state.searchMatches.getOrNull(state.activeSearchMatchIdx)
        if (state.searchQuery.isNotBlank() && first != null) {
            jumpToSearchMatch(first)
        }
    }

    // === SYMMETRIC 1:1 PINCH-TO-ZOOM & DOUBLE-TAP ZOOM CONTROLLER ===
    // Driven via Animatable in UNTRANSFORMED viewport space so zooming OUT matches zooming IN 1:1
    // with focal-point tracking, elastic bounce-back at 1.0x, and ~250ms damped spring double-tap!
    val zoomAnim = remember { Animatable(1f) }
    val panXAnim = remember { Animatable(0f) }
    val panYAnim = remember { Animatable(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var isPinchActive by remember { mutableStateOf(false) }
    val liveZoom = zoomAnim.value
    val latestWorkMode by rememberUpdatedState(state.workMode)
    val latestViewportSize by rememberUpdatedState(viewportSize)

    // Keep ViewModel zoomScale synced cleanly when gestures settle so high-DPI tiles sharpen without stutter
    LaunchedEffect(liveZoom, isPinchActive) {
        if (!isPinchActive) {
            delay(140L)
            viewModel.setZoomScale(liveZoom.coerceIn(1f, 5f))
        }
    }

    var showZoomPill by remember { mutableStateOf(false) }
    LaunchedEffect(liveZoom, isPinchActive) {
        if (isPinchActive || liveZoom > 1.03f) {
            showZoomPill = true
            if (!isPinchActive) {
                delay(1050L)
                showZoomPill = false
            }
        } else {
            showZoomPill = false
        }
    }

    fun clampPan(x: Float, y: Float, scale: Float, vp: IntSize): Offset {
        if (scale <= 1.01f || vp.width <= 0 || vp.height <= 0) return Offset.Zero
        val maxX = (scale - 1f) * vp.width * 0.50f
        val maxY = (scale - 1f) * vp.height * 0.56f
        return Offset(x.coerceIn(-maxX, maxX), y.coerceIn(-maxY, maxY))
    }

    fun animateZoomTo(targetScale: Float, focalPoint: Offset? = null) {
        val clampedScale = targetScale.coerceIn(1f, 5f)
        val vp = latestViewportSize
        val targetPan = if (clampedScale <= 1.02f) {
            Offset.Zero
        } else if (focalPoint != null && vp.width > 0 && vp.height > 0) {
            val factor = clampedScale / zoomAnim.value.coerceAtLeast(0.01f)
            val fx = focalPoint.x - vp.width / 2f
            val fy = focalPoint.y - vp.height / 2f
            clampPan(
                x = (panXAnim.value - fx) * factor + fx,
                y = (panYAnim.value - fy) * factor + fy,
                scale = clampedScale,
                vp = vp,
            )
        } else {
            clampPan(panXAnim.value, panYAnim.value, clampedScale, vp)
        }
        val zoomSpring = spring<Float>(dampingRatio = 0.84f, stiffness = 520f)
        scope.launch { zoomAnim.animateTo(clampedScale, zoomSpring) }
        scope.launch { panXAnim.animateTo(targetPan.x, zoomSpring) }
        scope.launch { panYAnim.animateTo(targetPan.y, zoomSpring) }
        viewModel.setZoomScale(clampedScale)
    }

    Scaffold(
        containerColor = canvasBg,
        snackbarHost = { FolioSnackbarHost(snackbarHostState) },
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize().background(canvasBg)) {
            val activeFile = viewModel.activeFile()

            // === DOCUMENT VIEWPORT ===
            if (state.isReflowMode) {
                LiquidReflowReaderView(
                    reflowPages = state.reflowPages,
                    prefs = prefs,
                    onUpdateTypography = viewModel::updateReflowTypography,
                    onExitReflow = viewModel::toggleReflowMode,
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
                )
            } else if (activeFile != null && state.pageDimensions.isNotEmpty()) {
                // UNTRANSFORMED outer gesture container -> NEVER drops frames or distorts scaleFactor on zoom-out!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { viewportSize = it }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    if (latestWorkMode == StudioWorkMode.READ) {
                                        viewModel.toggleChromeVisibility()
                                    }
                                },
                                onDoubleTap = { tapOffset ->
                                    if (latestWorkMode == StudioWorkMode.READ) {
                                        haptics.snap()
                                        if (zoomAnim.value > 1.15f) {
                                            animateZoomTo(1f)
                                        } else {
                                            animateZoomTo(2.0f, focalPoint = tapOffset)
                                        }
                                    }
                                },
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var didPinch = false
                                do {
                                    val event = awaitPointerEvent()
                                    if (latestWorkMode != StudioWorkMode.READ) continue
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = true)
                                        if (zoomChange != 1f || panChange != Offset.Zero) {
                                            if (!didPinch) {
                                                didPinch = true
                                                isPinchActive = true
                                            }
                                            val oldZoom = zoomAnim.value
                                            // True symmetric multiplicative scaling with elastic under-pinch down to 0.88x
                                            val nextZoom = (oldZoom * zoomChange).coerceIn(0.88f, 5.0f)
                                            val factor = nextZoom / oldZoom.coerceAtLeast(0.01f)
                                            val vp = latestViewportSize
                                            val nextPan = if (nextZoom <= 1.0f) {
                                                Offset.Zero
                                            } else {
                                                val fx = if (centroid != Offset.Unspecified) centroid.x - vp.width / 2f else 0f
                                                val fy = if (centroid != Offset.Unspecified) centroid.y - vp.height / 2f else 0f
                                                clampPan(
                                                    x = (panXAnim.value - fx) * factor + fx + panChange.x,
                                                    y = (panYAnim.value - fy) * factor + fy + panChange.y,
                                                    scale = nextZoom,
                                                    vp = vp,
                                                )
                                            }
                                            scope.launch {
                                                zoomAnim.snapTo(nextZoom)
                                                panXAnim.snapTo(nextPan.x)
                                                panYAnim.snapTo(nextPan.y)
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } else if (pressedCount == 1 && zoomAnim.value > 1.04f) {
                                        val panChange = event.calculatePan()
                                        if (panChange != Offset.Zero) {
                                            val clamped = clampPan(
                                                x = panXAnim.value + panChange.x,
                                                y = panYAnim.value + panChange.y,
                                                scale = zoomAnim.value,
                                                vp = latestViewportSize,
                                            )
                                            scope.launch {
                                                panXAnim.snapTo(clamped.x)
                                                panYAnim.snapTo(clamped.y)
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                    // At 1.0x with 1 finger: do NOT consume -> LazyColumn & HorizontalPager scroll effortlessly!
                                } while (event.changes.any { it.pressed })

                                if (didPinch) {
                                    isPinchActive = false
                                    // Smooth damped spring bounce-back if pinched past 1.0x fit-width
                                    if (zoomAnim.value < 1.02f) {
                                        val bounce = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
                                        scope.launch { zoomAnim.animateTo(1f, bounce) }
                                        scope.launch { panXAnim.animateTo(0f, bounce) }
                                        scope.launch { panYAnim.animateTo(0f, bounce) }
                                    }
                                }
                            }
                        },
                ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = liveZoom
                            scaleY = liveZoom
                            translationX = panXAnim.value
                            translationY = panYAnim.value
                        },
                ) {
                    when (prefs.pageViewMode) {
                        PageViewMode.CONTINUOUS_VERTICAL -> {
                            LazyColumn(
                                state = verticalListState,
                                userScrollEnabled = state.workMode == StudioWorkMode.READ && liveZoom <= 1.04f && !isPinchActive,
                                contentPadding = PaddingValues(
                                    top = stableTopPadding,
                                    bottom = stableBottomPadding,
                                    start = 12.dp,
                                    end = 12.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(state.pageDimensions, key = { idx, _ -> "${idx}_${state.renderRevision}" }) { pageIdx, dim ->
                                    RenderedPdfPageFrame(
                                        file = activeFile,
                                        pageDim = dim,
                                        password = state.activePassword,
                                        renderRevision = state.renderRevision,
                                        zoomScale = state.zoomScale,
                                        isDarkBackdrop = isDarkUi,
                                        viewModel = viewModel,
                                        state = state,
                                        prefs = prefs,
                                        measurementScale = measurementScale,
                                        pageAnnotations = annotations.filter { it.pageIndex == pageIdx },
                                        onRequestTextInput = { kind, rect -> pendingTextAnn = Triple(pageIdx, kind, rect); pendingTextInput = "" },
                                        onRequestAttachmentPin = { kind, rect ->
                                            if (kind == AnnotationKind.AUDIO_ATTACHMENT) pendingAudioPin = pageIdx to rect
                                            else {
                                                pendingFilePin = pageIdx to rect
                                                pickAttachmentFile.launch(arrayOf("*/*"))
                                            }
                                        },
                                        onTapAnnotationPin = { activePinViewer = it },
                                    )
                                }
                            }
                        }

                        PageViewMode.HORIZONTAL_SWIPE, PageViewMode.SINGLE_PAGE -> {
                            HorizontalPager(
                                state = horizontalPagerState,
                                userScrollEnabled = state.workMode == StudioWorkMode.READ && liveZoom <= 1.04f && !isPinchActive,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = stableTopPadding, bottom = stableBottomPadding, start = 12.dp, end = 12.dp),
                            ) { pageIdx ->
                                val dim = state.pageDimensions.getOrNull(pageIdx) ?: return@HorizontalPager
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    RenderedPdfPageFrame(
                                        file = activeFile,
                                        pageDim = dim,
                                        password = state.activePassword,
                                        renderRevision = state.renderRevision,
                                        zoomScale = state.zoomScale,
                                        isDarkBackdrop = isDarkUi,
                                        viewModel = viewModel,
                                        state = state,
                                        prefs = prefs,
                                        measurementScale = measurementScale,
                                        pageAnnotations = annotations.filter { it.pageIndex == pageIdx },
                                        onRequestTextInput = { kind, rect -> pendingTextAnn = Triple(pageIdx, kind, rect); pendingTextInput = "" },
                                        onRequestAttachmentPin = { kind, rect ->
                                            if (kind == AnnotationKind.AUDIO_ATTACHMENT) pendingAudioPin = pageIdx to rect
                                            else {
                                                pendingFilePin = pageIdx to rect
                                                pickAttachmentFile.launch(arrayOf("*/*"))
                                            }
                                        },
                                        onTapAnnotationPin = { activePinViewer = it },
                                    )
                                }
                            }
                        }

                        PageViewMode.TWO_PAGE_SPREAD -> {
                            HorizontalPager(
                                state = spreadPagerState,
                                userScrollEnabled = state.workMode == StudioWorkMode.READ && liveZoom <= 1.04f && !isPinchActive,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = stableTopPadding, bottom = stableBottomPadding, start = 10.dp, end = 10.dp),
                            ) { spreadIdx ->
                                val (leftIdx, rightIdx) = spreadPages.getOrNull(spreadIdx) ?: return@HorizontalPager
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    state.pageDimensions.getOrNull(leftIdx)?.let { dim ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            RenderedPdfPageFrame(
                                                file = activeFile,
                                                pageDim = dim,
                                                password = state.activePassword,
                                                renderRevision = state.renderRevision,
                                                zoomScale = state.zoomScale,
                                                isDarkBackdrop = isDarkUi,
                                                viewModel = viewModel,
                                                state = state,
                                                prefs = prefs,
                                                measurementScale = measurementScale,
                                                pageAnnotations = annotations.filter { it.pageIndex == leftIdx },
                                                onRequestTextInput = { kind, rect -> pendingTextAnn = Triple(leftIdx, kind, rect); pendingTextInput = "" },
                                                onRequestAttachmentPin = { kind, rect ->
                                                    if (kind == AnnotationKind.AUDIO_ATTACHMENT) pendingAudioPin = leftIdx to rect
                                                    else { pendingFilePin = leftIdx to rect; pickAttachmentFile.launch(arrayOf("*/*")) }
                                                },
                                                onTapAnnotationPin = { activePinViewer = it },
                                            )
                                        }
                                    }
                                    if (rightIdx != null) {
                                        state.pageDimensions.getOrNull(rightIdx)?.let { dim ->
                                            Box(modifier = Modifier.weight(1f)) {
                                                RenderedPdfPageFrame(
                                                    file = activeFile,
                                                    pageDim = dim,
                                                    password = state.activePassword,
                                                    renderRevision = state.renderRevision,
                                                    zoomScale = state.zoomScale,
                                                    isDarkBackdrop = isDarkUi,
                                                    viewModel = viewModel,
                                                    state = state,
                                                    prefs = prefs,
                                                    measurementScale = measurementScale,
                                                    pageAnnotations = annotations.filter { it.pageIndex == rightIdx },
                                                    onRequestTextInput = { kind, rect -> pendingTextAnn = Triple(rightIdx, kind, rect); pendingTextInput = "" },
                                                    onRequestAttachmentPin = { kind, rect ->
                                                        if (kind == AnnotationKind.AUDIO_ATTACHMENT) pendingAudioPin = rightIdx to rect
                                                        else { pendingFilePin = rightIdx to rect; pickAttachmentFile.launch(arrayOf("*/*")) }
                                                    },
                                                    onTapAnnotationPin = { activePinViewer = it },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }

            // === ULTRA-MINIMAL TOP CHROME (Measured Dynamically -> Zero Page 1 Clipping!) ===
            AnimatedVisibility(
                visible = state.chromeVisible || isSearchBarOpen,
                enter = fadeIn(FolioMotion.chromeFade()) + slideInVertically(FolioMotion.intOffsetSpring) { -it },
                exit = fadeOut(FolioMotion.chromeFade()) + slideOutVertically(FolioMotion.intOffsetSpring) { -it },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FolioTheme.colors.surface.copy(alpha = 0.96f))
                        .statusBarsPadding()
                        .onGloballyPositioned { coords ->
                            if (coords.size.height > 0 && !isSearchBarOpen) {
                                measuredTopChromePx = coords.size.height
                            }
                        },
                ) {
                    if (isSearchBarOpen) {
                        // Sleek Floating Live In-Document Search Bar (Instant match counter + Prev/Next + Clear + Close)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(FolioTheme.colors.surfaceSecondary)
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchInput.isEmpty()) {
                                        Text("Find in document...", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkTertiary, maxLines = 1)
                                    }
                                    BasicTextField(
                                        value = searchInput,
                                        onValueChange = { searchInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = FolioTheme.colors.inkPrimary),
                                        cursorBrush = SolidColor(FolioTheme.colors.accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                if (searchInput.isNotBlank()) viewModel.performSearch(searchInput.trim())
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester),
                                    )
                                }
                                if (searchInput.isNotEmpty()) {
                                    Text(
                                        text = when {
                                            state.isSearching -> "..."
                                            state.searchMatches.isEmpty() -> "0 of 0"
                                            else -> "${state.activeSearchMatchIdx + 1} of ${state.searchMatches.size}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = if (state.searchMatches.isNotEmpty()) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    )
                                    FolioIconButton(
                                        onClick = {
                                            searchInput = ""
                                            viewModel.clearSearch()
                                        },
                                        size = 34.dp,
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            FolioIconButton(
                                enabled = state.searchMatches.isNotEmpty(),
                                onClick = {
                                    haptics.snap()
                                    jumpToSearchMatch(viewModel.jumpSearchMatch(-1))
                                },
                                size = 44.dp,
                            ) {
                                Icon(
                                    Icons.Outlined.KeyboardArrowUp,
                                    contentDescription = "Previous Match",
                                    tint = if (state.searchMatches.isNotEmpty()) FolioTheme.colors.inkPrimary else FolioTheme.colors.inkTertiary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            FolioIconButton(
                                enabled = state.searchMatches.isNotEmpty(),
                                onClick = {
                                    haptics.snap()
                                    jumpToSearchMatch(viewModel.jumpSearchMatch(1))
                                },
                                size = 44.dp,
                            ) {
                                Icon(
                                    Icons.Outlined.KeyboardArrowDown,
                                    contentDescription = "Next Match",
                                    tint = if (state.searchMatches.isNotEmpty()) FolioTheme.colors.inkPrimary else FolioTheme.colors.inkTertiary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            FolioIconButton(
                                onClick = {
                                    searchInput = ""
                                    viewModel.clearSearch()
                                    isSearchBarOpen = false
                                },
                                size = 44.dp,
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close Search", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else if (!isEditorMode) {
                        // === VIEWER MODE MINIMAL TOP BAR ===
                        // Back + Title | Pages/Outline, Search, Share, High-Contrast "Edit" Pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(start = 6.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolioIconButton(onClick = onNavigateBack) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = FolioTheme.colors.inkPrimary)
                            }
                            Text(
                                text = state.document?.title ?: "Document",
                                style = MaterialTheme.typography.titleMedium,
                                color = FolioTheme.colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            )
                            FolioIconButton(onClick = {
                                haptics.selection()
                                isSearchBarOpen = true
                            }, size = 42.dp) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(21.dp))
                            }
                            FolioIconButton(onClick = {
                                haptics.selection()
                                activeSheet = ReaderSheet.EXPORT
                            }, size = 42.dp) {
                                Icon(Icons.Outlined.IosShare, contentDescription = "Share", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(20.dp))
                            }
                            FolioIconButton(onClick = {
                                haptics.selection()
                                activeSheet = ReaderSheet.OUTLINE
                            }, size = 42.dp) {
                                Icon(Icons.AutoMirrored.Outlined.List, contentDescription = "Pages & Outline", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            // 1-Tap High-Contrast Mode Switcher Pill -> enters Tier 1 Editor Mode preserving exact scroll!
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(FolioTheme.colors.inkPrimary)
                                    .clickable {
                                        haptics.snap()
                                        if (state.isAutoScrolling) viewModel.toggleAutoScroll()
                                        isEditorMode = true
                                        activeSimpleTool = SimpleEditorTool.HIGHLIGHT
                                        viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.HIGHLIGHT, isEraserActive = false))
                                        viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                    }
                                    .padding(horizontal = 15.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = FolioTheme.colors.canvas,
                                    maxLines = 1,
                                )
                            }
                        }
                    } else {
                        // === EDITOR MODE MINIMAL TOP BAR ===
                        // Cancel/Back (with Unsaved Guard), Undo, Redo, High-Contrast "Save" / "Done" Pill
                        val hasPendingEdits = state.hasUnsavedSubstantiveChanges || annotations.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(start = 6.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolioIconButton(onClick = {
                                haptics.selection()
                                requestExitEditorOrReader {
                                    isEditorMode = false
                                    activeSimpleTool = SimpleEditorTool.NONE
                                    viewModel.setWorkMode(StudioWorkMode.READ)
                                }
                            }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Cancel", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(21.dp))
                            }
                            Text(
                                text = state.document?.title ?: "Editing",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = FolioTheme.colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                            )
                            FolioIconButton(
                                enabled = state.canUndo,
                                onClick = {
                                    haptics.selection()
                                    viewModel.undoLastEdit()
                                },
                                size = 42.dp,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = "Undo",
                                    tint = if (state.canUndo) FolioTheme.colors.inkPrimary else FolioTheme.colors.inkTertiary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            FolioIconButton(
                                enabled = state.canRedo,
                                onClick = {
                                    haptics.selection()
                                    viewModel.redoLastEdit()
                                },
                                size = 42.dp,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                                    contentDescription = "Redo",
                                    tint = if (state.canRedo) FolioTheme.colors.inkPrimary else FolioTheme.colors.inkTertiary.copy(alpha = 0.45f),
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(FolioTheme.colors.accent)
                                    .clickable {
                                        haptics.snap()
                                        if (hasPendingEdits) {
                                            viewModel.saveAndFinishEditingSession {
                                                isEditorMode = false
                                                activeSimpleTool = SimpleEditorTool.NONE
                                                viewModel.setWorkMode(StudioWorkMode.READ)
                                            }
                                        } else {
                                            // Check duplicate save policy gently without playing full Seal
                                            state.document?.let { doc ->
                                                saveFeedback.trigger(
                                                    SaveFeedbackEvent(
                                                        kind = SaveSealKind.SAVED,
                                                        subtitle = doc.title,
                                                        documentKey = doc.id,
                                                        editRevision = state.editRevision,
                                                        requiresSubstantiveChanges = true,
                                                        hasSubstantiveChanges = false,
                                                    )
                                                )
                                            }
                                            isEditorMode = false
                                            activeSimpleTool = SimpleEditorTool.NONE
                                            viewModel.setWorkMode(StudioWorkMode.READ)
                                        }
                                    }
                                    .padding(horizontal = 15.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (hasPendingEdits) "Save" else "Done",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = FolioTheme.colors.onAccent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Active TTS Sentence Highlight Banner
                    if (ttsState.isActive) {
                        FolioHairlineDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(FolioTheme.colors.accentSubtle)
                                .clickable { activeSheet = ReaderSheet.TTS }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = ttsState.currentSentence?.text ?: "Reading...",
                                style = MaterialTheme.typography.bodySmall,
                                color = FolioTheme.colors.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { ReadAloudBus.togglePlayPause(context) }, modifier = Modifier.size(34.dp)) {
                                Icon(if (ttsState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = "Play/Pause", tint = FolioTheme.colors.accent)
                            }
                            IconButton(onClick = { ReadAloudBus.stop(context) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    FolioHairlineDivider()
                }
            }

            // === FLOATING DRAGGABLE PAGE SCRUBBER PILL ("Page 2 of 12") ===
            if (state.pageDimensions.size > 1 && !state.isReflowMode) {
                var scrubAccumulator by remember { mutableFloatStateOf(0f) }
                AnimatedVisibility(
                    visible = showFloatingScrubber || isDraggingScrubber,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(260)),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .shadow(
                                elevation = 8.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.2f),
                                spotColor = Color.Black.copy(alpha = 0.2f),
                            )
                            .clip(CircleShape)
                            .background(FolioTheme.colors.surface.copy(alpha = 0.95f))
                            .pointerInput(state.pageDimensions.size) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        isDraggingScrubber = true
                                        scrubAccumulator = 0f
                                        haptics.selection()
                                    },
                                    onDragEnd = { isDraggingScrubber = false },
                                    onDragCancel = { isDraggingScrubber = false },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        scrubAccumulator += dragAmount
                                        val stepPx = 36f
                                        if (kotlin.math.abs(scrubAccumulator) >= stepPx) {
                                            val deltaPages = (scrubAccumulator / stepPx).toInt()
                                            scrubAccumulator -= deltaPages * stepPx
                                            val next = (state.currentPageIndex + deltaPages).coerceIn(0, state.pageDimensions.lastIndex)
                                            if (next != state.currentPageIndex) {
                                                haptics.selection()
                                                jumpToPage(next)
                                            }
                                        }
                                    },
                                )
                            }
                            .clickable { showThumbnailScrubber = !showThumbnailScrubber }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Page ${state.currentPageIndex + 1} of ${state.pageDimensions.size}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = FolioTheme.colors.inkPrimary,
                        )
                    }
                }
            }

            // === FLOATING ZOOM PILL ===
            AnimatedVisibility(
                visible = showZoomPill,
                enter = fadeIn(FolioMotion.chromeFade()),
                exit = fadeOut(FolioMotion.chromeFade()),
                modifier = Modifier.align(Alignment.Center),
            ) {
                FolioTabularPill(
                    text = "${(liveZoom.coerceAtLeast(0.88f) * 100).toInt()}%",
                    highlighted = true,
                )
            }

            // === DUAL-MODE BOTTOM CHROME ===
            // - Viewer Mode: Distraction-free floating capsule with only essential reading controls (Auto-Scroll, Display, Fit/Zoom)
            // - Editor Mode: Full editing dock animating in smoothly via spring physics
            AnimatedVisibility(
                visible = state.chromeVisible,
                enter = fadeIn(FolioMotion.chromeFade()) + slideInVertically(FolioMotion.intOffsetSpring) { it },
                exit = fadeOut(FolioMotion.chromeFade()) + slideOutVertically(FolioMotion.intOffsetSpring) { it },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                AnimatedContent(
                    targetState = isEditorMode,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(FolioMotion.intOffsetSpring) { it / 2 }) togetherWith
                            (fadeOut(tween(150)) + slideOutVertically(FolioMotion.intOffsetSpring) { it / 2 })
                    },
                    label = "viewer_editor_bottom_dock",
                ) { editing ->
                    if (!editing) {
                        // === VIEWER MODE FLOATING READING PILL (ONLY 2-3 ESSENTIAL READING TOOLS) ===
                        // Human speed labels: 0.5x, 1x, 1.5x, 2x, 3x — NEVER px/s!
                        val speedPresets = listOf(22f to "0.5x", 45f to "1x", 72f to "1.5x", 104f to "2x", 148f to "3x")
                        val currentSpeedIdx = speedPresets.indices.minByOrNull { idx ->
                            kotlin.math.abs(speedPresets[idx].first - prefs.autoScrollSpeedPxPerSec)
                        } ?: 1
                        val currentSpeedLabel = speedPresets[currentSpeedIdx].second

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                modifier = Modifier
                                    .shadow(
                                        elevation = 12.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.22f),
                                        spotColor = Color.Black.copy(alpha = 0.22f),
                                    )
                                    .clip(CircleShape)
                                    .background(FolioTheme.colors.surface.copy(alpha = 0.96f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                // 1. Auto-Scroll Play/Pause + Speed Nudge (Slow / Medium / Fast — zero px/s!)
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (state.isAutoScrolling) FolioTheme.colors.accentSubtle else Color.Transparent)
                                        .clickable {
                                            haptics.selection()
                                            if (prefs.pageViewMode != PageViewMode.CONTINUOUS_VERTICAL) {
                                                viewModel.setPageViewMode(PageViewMode.CONTINUOUS_VERTICAL)
                                            }
                                            viewModel.toggleAutoScroll()
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (state.isAutoScrolling) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                        contentDescription = "Auto-Scroll",
                                        tint = if (state.isAutoScrolling) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = if (state.isAutoScrolling) "Scrolling" else "Auto-Scroll",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = if (state.isAutoScrolling) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
                                        maxLines = 1,
                                    )
                                }

                                if (state.isAutoScrolling) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(FolioTheme.colors.surfaceSecondary)
                                            .clickable {
                                                haptics.selection()
                                                val next = speedPresets[(currentSpeedIdx + 1) % speedPresets.size]
                                                viewModel.setAutoScrollSpeed(next.first)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = currentSpeedLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = FolioTheme.colors.accent,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                // 2. Fit / Zoom Reset controls (only shown when zoomed > 1.04x!)
                                if (liveZoom > 1.04f) {
                                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(FolioTheme.colors.hairline))
                                    FolioIconButton(
                                        onClick = { haptics.selection(); animateZoomTo(liveZoom - 0.5f) },
                                        size = 36.dp,
                                    ) {
                                        Icon(Icons.Outlined.Remove, contentDescription = "Zoom Out", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(17.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(FolioTheme.colors.surfaceSecondary)
                                            .clickable { haptics.snap(); animateZoomTo(1f) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = "Fit",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = FolioTheme.colors.accent,
                                            maxLines = 1,
                                        )
                                    }
                                    FolioIconButton(
                                        onClick = { haptics.selection(); animateZoomTo(liveZoom + 0.5f) },
                                        size = 36.dp,
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = "Zoom In", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(17.dp))
                                    }
                                } else {
                                    // 3. Display & Reading Options (Layout, App Theme, Reading View, Brightness)
                                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(FolioTheme.colors.hairline))
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.selection()
                                                activeSheet = ReaderSheet.DISPLAY
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Outlined.Tune, contentDescription = "Display", tint = FolioTheme.colors.inkPrimary, modifier = Modifier.size(18.dp))
                                        Text("Display", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium), color = FolioTheme.colors.inkPrimary, maxLines = 1)
                                    }
                                    Box(modifier = Modifier.width(1.dp).height(20.dp).background(FolioTheme.colors.hairline))
                                    FolioIconButton(
                                        onClick = {
                                            haptics.selection()
                                            activeSheet = ReaderSheet.TTS
                                        },
                                        size = 38.dp,
                                    ) {
                                        Icon(
                                            Icons.Outlined.RecordVoiceOver,
                                            contentDescription = "Listen",
                                            tint = if (ttsState.isActive) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // === TIER 1 — SIMPLE EDITING DOCK (ONLY 4 UNIVERSAL TOOLS + SEPARATED ADVANCED PILL) ===
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(FolioTheme.colors.surface.copy(alpha = 0.97f))
                                .navigationBarsPadding()
                                .onGloballyPositioned { coords ->
                                    if (coords.size.height > 0 && !showThumbnailScrubber) {
                                        measuredBottomChromePx = coords.size.height
                                    }
                                },
                        ) {
                            // Compact Page Switcher when actively marking up multi-page PDFs
                            if (state.workMode != StudioWorkMode.READ && state.pageDimensions.size > 1) {
                                FolioHairlineDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(
                                        enabled = state.currentPageIndex > 0,
                                        onClick = { haptics.snap(); jumpToPage(state.currentPageIndex - 1) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous Page")
                                    }
                                    FolioTabularPill(text = "Page ${state.currentPageIndex + 1} / ${state.pageDimensions.size}", highlighted = true)
                                    IconButton(
                                        enabled = state.currentPageIndex < state.pageDimensions.lastIndex,
                                        onClick = { haptics.snap(); jumpToPage(state.currentPageIndex + 1) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next Page")
                                    }
                                }
                            }

                            // Contextual Redaction Bar when Redact is armed from Advanced Editing
                            if (state.workMode == StudioWorkMode.REDACT) {
                                FolioHairlineDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Drag to hide sensitive info (${state.redactionQueue.size} marked)",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = FolioTheme.colors.destructive,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { activeSheet = ReaderSheet.REDACT }) {
                                        Text("Review & Apply", color = FolioTheme.colors.accent)
                                    }
                                }
                            }

                            // Contextual Minimal Controls Tray for active Tier 1 tool (Highlight / Draw / Text / Sign)
                            val highlightSwatches = listOf(0xFFF6D55CL, 0xFF86EFACL, 0xFF93C5FDL, 0xFFFCA5A5L, 0xFFD8B4FEL)
                            val inkSwatches = listOf(0xFF14161AL, 0xFF1A56DBL, 0xFFD93025L, 0xFF15803DL, 0xFFD97706L)
                            val strokeDots = listOf(2f, 4.5f, 8.5f)

                            if (state.workMode != StudioWorkMode.REDACT && activeSimpleTool != SimpleEditorTool.NONE) {
                                FolioHairlineDivider()
                                when (activeSimpleTool) {
                                    SimpleEditorTool.HIGHLIGHT -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            highlightSwatches.forEach { argb ->
                                                val sel = state.annotationStyle.colorArgb == argb
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(argb.toInt()))
                                                        .border(
                                                            width = if (sel) 2.5.dp else 1.dp,
                                                            color = if (sel) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                                            shape = CircleShape,
                                                        )
                                                        .clickable {
                                                            haptics.selection()
                                                            viewModel.updateAnnotationStyle(
                                                                state.annotationStyle.copy(
                                                                    tool = AnnotationKind.HIGHLIGHT,
                                                                    colorArgb = argb,
                                                                    isEraserActive = false,
                                                                )
                                                            )
                                                            viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                                        },
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Slider(
                                                value = state.annotationStyle.opacity.coerceIn(0.2f, 0.85f),
                                                onValueChange = { op ->
                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(opacity = op))
                                                },
                                                valueRange = 0.2f..0.85f,
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }

                                    SimpleEditorTool.DRAW -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                val isPen = !state.annotationStyle.isEraserActive && state.annotationStyle.tool == AnnotationKind.INK
                                                val isMarker = !state.annotationStyle.isEraserActive && state.annotationStyle.tool == AnnotationKind.INK_HIGHLIGHTER
                                                val isEraser = state.annotationStyle.isEraserActive
                                                CompactSubToolPill("Pen", isPen) {
                                                    haptics.selection()
                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.INK, opacity = 0.95f, isEraserActive = false))
                                                    viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                                }
                                                CompactSubToolPill("Highlighter Ink", isMarker) {
                                                    haptics.selection()
                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.INK_HIGHLIGHTER, opacity = 0.42f, isEraserActive = false))
                                                    viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                                }
                                                CompactSubToolPill("Eraser", isEraser) {
                                                    haptics.selection()
                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(isEraserActive = true))
                                                    viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    inkSwatches.forEach { argb ->
                                                        val sel = !state.annotationStyle.isEraserActive && state.annotationStyle.colorArgb == argb
                                                        Box(
                                                            modifier = Modifier
                                                                .size(24.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(argb.toInt()))
                                                                .border(
                                                                    width = if (sel) 2.5.dp else 1.dp,
                                                                    color = if (sel) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                                                    shape = CircleShape,
                                                                )
                                                                .clickable {
                                                                    haptics.selection()
                                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(colorArgb = argb, isEraserActive = false))
                                                                },
                                                        )
                                                    }
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    strokeDots.forEachIndexed { idx, w ->
                                                        val sel = kotlin.math.abs(state.annotationStyle.strokeWidth - w) < 1.5f
                                                        val dotSize = when (idx) { 0 -> 8.dp; 1 -> 12.dp; else -> 16.dp }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(30.dp)
                                                                .clip(CircleShape)
                                                                .background(if (sel) FolioTheme.colors.accentSubtle else Color.Transparent)
                                                                .clickable {
                                                                    haptics.selection()
                                                                    viewModel.updateAnnotationStyle(state.annotationStyle.copy(strokeWidth = w))
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(dotSize)
                                                                    .clip(CircleShape)
                                                                    .background(if (sel) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    SimpleEditorTool.TEXT -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            val isNote = state.annotationStyle.tool == AnnotationKind.STICKY_NOTE
                                            CompactSubToolPill("Text", !isNote) {
                                                haptics.selection()
                                                viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.FREE_TEXT, isEraserActive = false))
                                                viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                            }
                                            CompactSubToolPill("Note", isNote) {
                                                haptics.selection()
                                                viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.STICKY_NOTE, isEraserActive = false))
                                                viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                            }
                                            Spacer(modifier = Modifier.weight(1f))
                                            inkSwatches.take(4).forEach { argb ->
                                                val sel = state.annotationStyle.colorArgb == argb
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(argb.toInt()))
                                                        .border(if (sel) 2.dp else 1.dp, if (sel) FolioTheme.colors.accent else FolioTheme.colors.hairline, CircleShape)
                                                        .clickable {
                                                            haptics.selection()
                                                            viewModel.updateAnnotationStyle(state.annotationStyle.copy(colorArgb = argb, isEraserActive = false))
                                                        },
                                                )
                                            }
                                        }
                                    }

                                    SimpleEditorTool.SIGN -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            savedSignatures.forEach { sig ->
                                                val armed = state.activeSignatureToPlace?.id == sig.id
                                                CompactSubToolPill(sig.label, armed) {
                                                    haptics.selection()
                                                    viewModel.armSignaturePlacement(sig)
                                                }
                                            }
                                            CompactSubToolPill(
                                                label = if (savedSignatures.isEmpty()) "Create Signature" else "+ New Signature",
                                                selected = false,
                                                accentBorder = true,
                                            ) {
                                                haptics.selection()
                                                activeSheet = ReaderSheet.FORMS_SIGN
                                            }
                                        }
                                    }

                                    SimpleEditorTool.NONE -> Unit
                                }
                            }

                            // === TIER 1 BOTTOM BAR: ONLY 4 UNIVERSAL TOOLS + HAIRLINE DIVIDER + ADVANCED PILL ===
                            FolioHairlineDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                ReaderDockItem(
                                    icon = Icons.Outlined.Highlight,
                                    label = "Highlight",
                                    active = activeSimpleTool == SimpleEditorTool.HIGHLIGHT,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    haptics.selection()
                                    if (activeSimpleTool == SimpleEditorTool.HIGHLIGHT) {
                                        activeSimpleTool = SimpleEditorTool.NONE
                                        viewModel.setWorkMode(StudioWorkMode.READ)
                                    } else {
                                        activeSimpleTool = SimpleEditorTool.HIGHLIGHT
                                        viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.HIGHLIGHT, isEraserActive = false))
                                        viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                    }
                                }
                                ReaderDockItem(
                                    icon = Icons.Outlined.Draw,
                                    label = "Draw",
                                    active = activeSimpleTool == SimpleEditorTool.DRAW,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    haptics.selection()
                                    if (activeSimpleTool == SimpleEditorTool.DRAW) {
                                        activeSimpleTool = SimpleEditorTool.NONE
                                        viewModel.setWorkMode(StudioWorkMode.READ)
                                    } else {
                                        activeSimpleTool = SimpleEditorTool.DRAW
                                        viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.INK, opacity = 0.95f, isEraserActive = false))
                                        viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                    }
                                }
                                ReaderDockItem(
                                    icon = Icons.Outlined.TextFields,
                                    label = "Text",
                                    active = activeSimpleTool == SimpleEditorTool.TEXT,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    haptics.selection()
                                    if (activeSimpleTool == SimpleEditorTool.TEXT) {
                                        activeSimpleTool = SimpleEditorTool.NONE
                                        viewModel.setWorkMode(StudioWorkMode.READ)
                                    } else {
                                        activeSimpleTool = SimpleEditorTool.TEXT
                                        viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.FREE_TEXT, isEraserActive = false))
                                        viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                                    }
                                }
                                ReaderDockItem(
                                    icon = Icons.Outlined.Create,
                                    label = "Sign",
                                    active = activeSimpleTool == SimpleEditorTool.SIGN,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    haptics.selection()
                                    if (activeSimpleTool == SimpleEditorTool.SIGN) {
                                        activeSimpleTool = SimpleEditorTool.NONE
                                        viewModel.setWorkMode(StudioWorkMode.READ)
                                    } else {
                                        activeSimpleTool = SimpleEditorTool.SIGN
                                        if (savedSignatures.isEmpty()) {
                                            activeSheet = ReaderSheet.FORMS_SIGN
                                        }
                                    }
                                }

                                // Delicate vertical hairline divider separating Tier 1 from Tier 2
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .width(1.dp)
                                        .height(26.dp)
                                        .background(FolioTheme.colors.hairline),
                                )

                                // Separated "Advanced" Pill Button -> opens Tier 2 Advanced Editing Wall
                                Row(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(FolioTheme.colors.surfaceSecondary)
                                        .clickable {
                                            haptics.snap()
                                            activeSheet = ReaderSheet.MORE_MENU
                                        }
                                        .padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Advanced",
                                        tint = FolioTheme.colors.inkPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = "Advanced",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = FolioTheme.colors.inkPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // === PASSWORD PROMPT DIALOG ===
    if (state.passwordRequired) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onNavigateBack,
            containerColor = FolioTheme.colors.surface,
            title = { Text("Password Protected PDF", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the document password to decrypt and open this file.", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.openDocument(documentId, pwd) }) {
                    Text("Unlock", color = FolioTheme.colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = onNavigateBack) { Text("Cancel") }
            },
        )
    }

    // === TEXT ANNOTATION INPUT DIALOG (Sticky Note / Callout / Typewriter) ===
    pendingTextAnn?.let { (pageIdx, kind, rect) ->
        AlertDialog(
            onDismissRequest = { pendingTextAnn = null },
            containerColor = FolioTheme.colors.surface,
            title = { Text(kind.label, style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = pendingTextInput,
                    onValueChange = { pendingTextInput = it },
                    label = { Text("Enter text") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val docId = state.document?.id
                    if (docId != null && pendingTextInput.isNotBlank()) {
                        viewModel.saveAnnotation(
                            CachedAnnotation(
                                id = UUID.randomUUID().toString(),
                                documentId = docId,
                                pageIndex = pageIdx,
                                kind = kind,
                                author = prefs.defaultAuthorName,
                                colorArgb = state.annotationStyle.colorArgb,
                                opacity = 0.95f,
                                textContent = pendingTextInput.trim(),
                                bounds = rect,
                            )
                        )
                    }
                    pendingTextAnn = null
                }) { Text("Save", color = FolioTheme.colors.accent) }
            },
            dismissButton = { TextButton(onClick = { pendingTextAnn = null }) { Text("Cancel") } },
        )
    }

    // === AUDIO NOTE RECORDER DIALOG ===
    pendingAudioPin?.let { (pageIdx, rect) ->
        AudioNoteRecorderDialog(
            onSaved = { audioFile ->
                val docId = state.document?.id
                if (docId != null) {
                    viewModel.saveAnnotation(
                        CachedAnnotation(
                            id = UUID.randomUUID().toString(),
                            documentId = docId,
                            pageIndex = pageIdx,
                            kind = AnnotationKind.AUDIO_ATTACHMENT,
                            author = prefs.defaultAuthorName,
                            colorArgb = 0xFF1A56DBL,
                            textContent = "Audio Note (${audioFile.name})",
                            bounds = rect,
                            attachmentPath = audioFile.absolutePath,
                        )
                    )
                }
                pendingAudioPin = null
            },
            onDismiss = { pendingAudioPin = null },
        )
    }

    // === PIN VIEWER / AUDIO PLAYER DIALOG ===
    activePinViewer?.let { pin ->
        AlertDialog(
            onDismissRequest = { activePinViewer = null },
            containerColor = FolioTheme.colors.surface,
            title = { Text(pin.kind.label, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Author: ${pin.author} · Page ${pin.pageIndex + 1}", style = MaterialTheme.typography.labelSmall.tabular(), color = FolioTheme.colors.inkSecondary)
                    Text(pin.textContent.ifBlank { "Attached item" }, style = MaterialTheme.typography.bodyMedium)
                    if (pin.kind == AnnotationKind.AUDIO_ATTACHMENT && !pin.attachmentPath.isNullOrBlank()) {
                        FolioPrimaryButton(
                            text = "Play Audio Note",
                            icon = Icons.Outlined.PlayArrow,
                            onClick = {
                                runCatching {
                                    MediaPlayer().apply {
                                        setDataSource(pin.attachmentPath)
                                        prepare()
                                        start()
                                        setOnCompletionListener { release() }
                                    }
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activePinViewer = null }) { Text("Done", color = FolioTheme.colors.accent) } },
            dismissButton = {
                TextButton(onClick = { viewModel.deleteAnnotation(pin.id); activePinViewer = null }) {
                    Text("Delete", color = FolioTheme.colors.destructive)
                }
            },
        )
    }

    // === MODAL SHEETS ===
    if (activeSheet != ReaderSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ReaderSheet.NONE },
            containerColor = FolioTheme.colors.surface,
        ) {
            when (activeSheet) {
                ReaderSheet.UNSAVED_GUARD -> {
                    FolioSheetHeader(
                        title = "Unsaved Changes",
                        subtitle = "Save your edits to ${state.document?.title ?: "this document"} before leaving?",
                        onDismiss = { activeSheet = ReaderSheet.NONE },
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FolioPrimaryButton(
                            text = "Save Changes",
                            icon = Icons.Outlined.Save,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val nextAction = exitTargetAfterGuard
                                exitTargetAfterGuard = null
                                activeSheet = ReaderSheet.NONE
                                viewModel.saveAndFinishEditingSession {
                                    nextAction?.invoke()
                                }
                            },
                        )
                        FolioSecondaryButton(
                            text = "Discard Edits",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val nextAction = exitTargetAfterGuard
                                exitTargetAfterGuard = null
                                activeSheet = ReaderSheet.NONE
                                viewModel.discardUnsavedEdits {
                                    nextAction?.invoke()
                                }
                            },
                        )
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            FolioTextButton(
                                text = "Keep Editing",
                                color = FolioTheme.colors.inkSecondary,
                                onClick = {
                                    exitTargetAfterGuard = null
                                    activeSheet = ReaderSheet.NONE
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                ReaderSheet.MORE_MENU -> {
                    // === TIER 2 — THE ADVANCED EDITING WALL (Plain-English, Monochrome Grouped Sheet) ===
                    FolioSheetHeader(
                        title = "Advanced Editing",
                        subtitle = state.document?.title,
                        onDismiss = { activeSheet = ReaderSheet.NONE },
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 520.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item {
                            AdvancedWallSectionHeader("PAGE & CONTENT")
                            FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                Column {
                                    FolioActionRow(
                                        title = "Edit PDF Content",
                                        subtitle = "Modify text, images & stamps",
                                        icon = Icons.Outlined.Edit,
                                        showChevron = true,
                                    ) {
                                        viewModel.setWorkMode(StudioWorkMode.EDIT_PDF)
                                        activeSheet = ReaderSheet.EDIT_PDF
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Organize Pages",
                                        subtitle = "Reorder, rotate, crop, split & insert",
                                        icon = Icons.Outlined.GridView,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.NONE
                                        state.document?.id?.let { onOpenOrganizer(it, state.activePassword) }
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Comments & Review",
                                        subtitle = "Browse, filter & resolve notes",
                                        icon = Icons.AutoMirrored.Outlined.Comment,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.REVIEW
                                    }
                                }
                            }
                        }

                        item {
                            AdvancedWallSectionHeader("SIGNING & PRIVACY")
                            FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                Column {
                                    FolioActionRow(
                                        title = "Forms & Certificates",
                                        subtitle = "Fill fields & digital signatures",
                                        icon = Icons.Outlined.Draw,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.FORMS_SIGN
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Redact",
                                        subtitle = "Permanently hide sensitive text & images",
                                        icon = Icons.Outlined.Security,
                                        showChevron = true,
                                    ) {
                                        viewModel.setWorkMode(StudioWorkMode.REDACT)
                                        activeSheet = ReaderSheet.REDACT
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Protect & Info",
                                        subtitle = "Password lock, encryption, metadata & file details",
                                        icon = Icons.Outlined.Security,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.SECURITY
                                    }
                                }
                            }
                        }

                        item {
                            AdvancedWallSectionHeader("CONVERT & OPTIMIZE")
                            FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                Column {
                                    FolioActionRow(
                                        title = "Export & Convert",
                                        subtitle = "Word, Excel, Slides, Images & Text",
                                        icon = Icons.Outlined.IosShare,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.EXPORT
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Compress",
                                        subtitle = "Reduce file size cleanly",
                                        icon = Icons.Outlined.Compress,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.EXPORT
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Make Searchable (OCR)",
                                        subtitle = "Recognize text inside scans",
                                        icon = Icons.Outlined.TextFields,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.NONE
                                        viewModel.runOcrOnCurrentDocument()
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Compare PDFs",
                                        subtitle = "Side-by-side visual & text diff",
                                        icon = Icons.Outlined.Compare,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.NONE
                                        pickComparePdf.launch(arrayOf("application/pdf"))
                                    }
                                    FolioHairlineDivider()
                                    FolioActionRow(
                                        title = "Print",
                                        subtitle = "Send to printer or Save as PDF",
                                        icon = Icons.Outlined.Print,
                                        showChevron = true,
                                    ) {
                                        activeSheet = ReaderSheet.NONE
                                        viewModel.printCurrentDocument(activity ?: context)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                ReaderSheet.DISPLAY -> DisplayComfortSheetContent(
                    prefs = prefs,
                    isReflowMode = state.isReflowMode,
                    isAutoScrolling = state.isAutoScrolling,
                    onSetViewMode = viewModel::setPageViewMode,
                    onSetCoverPage = viewModel::setTwoPageCoverPage,
                    onSetAppThemeMode = viewModel::setAppThemeMode,
                    onSetReadingTheme = viewModel::setReadingTheme,
                    onSetBrightness = viewModel::setReaderBrightness,
                    onSetKeepScreenOn = viewModel::setKeepScreenOn,
                    onToggleReflow = viewModel::toggleReflowMode,
                    onToggleAutoScroll = viewModel::toggleAutoScroll,
                    onSetAutoScrollSpeed = viewModel::setAutoScrollSpeed,
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.OUTLINE -> OutlineAndBookmarksSheetContent(
                    outline = state.outline,
                    bookmarks = bookmarks,
                    currentPageIndex = state.currentPageIndex,
                    pageDimensions = state.pageDimensions,
                    activeFile = viewModel.activeFile(),
                    password = state.activePassword,
                    tileRenderer = viewModel.tileRenderer,
                    onJumpToPage = { jumpToPage(it); activeSheet = ReaderSheet.NONE },
                    onAddBookmark = viewModel::addBookmark,
                    onEditBookmark = viewModel::editBookmark,
                    onDeleteBookmark = viewModel::deleteBookmark,
                    onMoveBookmark = viewModel::moveBookmark,
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.SEARCH -> SearchSheetContent(
                    state = state,
                    onSearch = viewModel::performSearch,
                    onSelectMatch = { pageIdx -> jumpToPage(pageIdx); activeSheet = ReaderSheet.NONE },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.TTS -> ReadAloudSheetContent(
                    ttsState = ttsState,
                    onStartFromCurrentPage = startReadAloudWithNotificationCheck,
                    onTogglePlayPause = { ReadAloudBus.togglePlayPause(context) },
                    onPrevSentence = { ReadAloudBus.prevSentence(context) },
                    onNextSentence = { ReadAloudBus.nextSentence(context) },
                    onUpdateRate = { rate -> ReadAloudBus.updateRate(context, rate) },
                    onSelectVoice = { v -> ReadAloudBus.updateVoice(context, v) },
                    onStop = { ReadAloudBus.stop(context) },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.REVIEW -> CommentsReviewSheetContent(
                    annotations = annotations,
                    onJumpToPage = { jumpToPage(it); activeSheet = ReaderSheet.NONE },
                    onToggleResolved = viewModel::toggleAnnotationResolved,
                    onDeleteAnnotation = viewModel::deleteAnnotation,
                    onFlattenExport = { viewModel.flattenAnnotationsCopy(); activeSheet = ReaderSheet.NONE },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.EDIT_PDF -> FullPdfEditSheetContent(
                    currentPageIndex = state.currentPageIndex,
                    textBlocks = state.pageTextBlocks,
                    embeddedImages = state.pageEmbeddedImages,
                    hyperlinks = state.pageHyperlinks,
                    onEditTextBlock = { rep, txt, tgt, fnt, sz, col, b, itl, al ->
                        viewModel.editOrAddTextBlock(rep, txt, tgt, fnt, sz, col, b, itl, al)
                        activeSheet = ReaderSheet.NONE
                    },
                    onPickImageToInsert = { rect, rot, op ->
                        pendingInsertImgSpec = Triple(rect, rot, op)
                        activeSheet = ReaderSheet.NONE
                        pickInsertImg.launch("image/*")
                    },
                    onPickImageToReplace = { resName ->
                        pendingReplaceImgName = resName
                        activeSheet = ReaderSheet.NONE
                        pickReplaceImg.launch("image/*")
                    },
                    onAddHyperlink = { url, lbl, rect -> viewModel.addHyperlink(url, lbl, rect) },
                    onRemoveHyperlink = viewModel::removeHyperlink,
                    onApplyWatermark = { viewModel.applyWatermark(it); activeSheet = ReaderSheet.NONE },
                    onApplyHeaderFooter = { viewModel.applyHeaderFooter(it); activeSheet = ReaderSheet.NONE },
                    onApplyBates = { viewModel.applyBatesNumbering(it); activeSheet = ReaderSheet.NONE },
                    onApplyBackground = { viewModel.applyPageBackground(it); activeSheet = ReaderSheet.NONE },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.REDACT -> RedactionSheetContent(
                    queuedTargets = state.redactionQueue,
                    onSearchAndMark = viewModel::searchAndQueueRedactions,
                    onRemoveTarget = viewModel::removeQueuedRedaction,
                    onClearTargets = viewModel::clearRedactionQueue,
                    onApplyPermanentRedaction = { viewModel.applyPermanentRedaction(); activeSheet = ReaderSheet.NONE },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.FORMS_SIGN -> FormsAndSignaturesSheetContent(
                    formFields = state.formFields,
                    savedSignatures = savedSignatures,
                    autofillProfile = autofillProfile,
                    digitalSignatures = state.digitalSignatures,
                    onSaveFormFields = viewModel::saveFormValues,
                    onResetForms = viewModel::resetFormFields,
                    onExportFormJson = viewModel::exportFormDataJson,
                    onImportFormJson = viewModel::importFormDataJson,
                    onCreateSignature = viewModel::createSavedSignature,
                    onDeleteSignature = viewModel::deleteSavedSignature,
                    onArmSignature = viewModel::armSignaturePlacement,
                    onArmAutofillText = viewModel::armAutofillPlacement,
                    onSaveAutofillProfile = viewModel::saveAutofillProfile,
                    onSignWithPkcs12 = viewModel::signWithPkcs12Certificate,
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.SECURITY -> SecurityAndPropertiesSheetContent(
                    metadata = state.metadata,
                    onEncrypt = viewModel::encryptDocument,
                    onUnlock = viewModel::unlockAndRemovePassword,
                    onUpdateMetadata = viewModel::updateMetadata,
                    onSanitize = viewModel::sanitizeDocument,
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.EXPORT -> ExportAndOptimizeSheetContent(
                    lastCompression = state.lastCompressionResult,
                    onSaveCopyToDevice = {
                        val suggested = (state.document?.title ?: "Document").replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "Document" } + ".pdf"
                        saveCopyToDeviceLauncher.launch(suggested)
                    },
                    onSaveLockedToDevice = {
                        val suggested = (state.document?.title ?: "Document").replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "Document" } + "_locked.pdf"
                        saveFlattenedToDeviceLauncher.launch(suggested)
                    },
                    onShareOriginal = viewModel::shareOriginal,
                    onShareLocked = { viewModel.flattenAnnotationsCopy { f -> viewModel.shareFileIntent(f, "application/pdf") } },
                    onShareCompressed = { viewModel.compressDocument(CompressionPreset.MEDIUM, shareAfter = true) },
                    onExportFormat = viewModel::exportDocument,
                    onCompress = { preset -> viewModel.compressDocument(preset, shareAfter = false) },
                    onPrint = { viewModel.printCurrentDocument(activity ?: context) },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.STAMP_PICKER -> StampPickerSheetContent(
                    selectedPreset = state.annotationStyle.stampPreset,
                    authorName = prefs.defaultAuthorName,
                    onSelectPreset = { preset -> viewModel.updateAnnotationStyle(state.annotationStyle.copy(stampPreset = preset, customStampPath = null)) },
                    onPickCustomImageStamp = { pickCustomStampImg.launch("image/*") },
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.CALIBRATION -> MeasurementCalibrationSheetContent(
                    current = measurementScale,
                    onSave = viewModel::setMeasurementCalibration,
                    onDismiss = { activeSheet = ReaderSheet.NONE },
                )

                ReaderSheet.AI_ASSISTANT -> {
                    val file = viewModel.activeFile()
                    if (file != null && prefs.aiAssistantEnabled) {
                        AiAssistantSheetContent(
                            aiService = viewModel.aiService,
                            documentFile = file,
                            documentTitle = state.document?.title ?: "Document",
                            currentPageIndex = state.currentPageIndex,
                            password = state.activePassword,
                            onJumpToPage = { jumpToPage(it); activeSheet = ReaderSheet.NONE },
                            onDismiss = { activeSheet = ReaderSheet.NONE },
                        )
                    }
                }

                ReaderSheet.DIFF_REPORT -> {
                    state.diffReport?.let { report ->
                        DocumentDiffSheetContent(report = report, onDismiss = { activeSheet = ReaderSheet.NONE })
                    }
                }

                ReaderSheet.NONE -> Unit
            }
        }
    }

    // === SILENT CRASH-RECOVERY DRAFT PROMPT ===
    state.pendingRecoveryDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { viewModel.discardPendingDraft() },
            containerColor = FolioTheme.colors.surface,
            title = { Text("Restore Unsaved Edits?", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = {
                Text(
                    text = "Folio saved a draft with ${draft.annotations.size} unsaved edit(s) from your previous session. Would you like to restore them?",
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                )
            },
            confirmButton = {
                FolioPrimaryButton(
                    text = "Restore",
                    height = 40.dp,
                    onClick = {
                        viewModel.restorePendingDraft()
                        isEditorMode = true
                        activeSimpleTool = SimpleEditorTool.HIGHLIGHT
                        viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                    },
                )
            },
            dismissButton = {
                FolioTextButton(
                    text = "Discard",
                    color = FolioTheme.colors.destructive,
                    onClick = { viewModel.discardPendingDraft() },
                )
            },
        )
    }

    // === SLEEK "ASK EACH TIME" DEFAULT OPEN MODE PROMPT ===
    if (showOpenModePrompt) {
        var rememberChoice by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showOpenModePrompt = false },
            containerColor = FolioTheme.colors.surface,
            title = { Text("Open Document In", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FolioPrimaryButton(
                        text = "Viewer Mode (Distraction-Free)",
                        icon = Icons.Outlined.Visibility,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (rememberChoice) viewModel.setDefaultDocumentOpenMode("VIEWER")
                            isEditorMode = false
                            showOpenModePrompt = false
                        },
                    )
                    FolioSecondaryButton(
                        text = "Editor Mode (Highlight, Draw & Sign)",
                        icon = Icons.Outlined.Edit,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (rememberChoice) viewModel.setDefaultDocumentOpenMode("EDITOR")
                            isEditorMode = true
                            activeSimpleTool = SimpleEditorTool.HIGHLIGHT
                            viewModel.updateAnnotationStyle(state.annotationStyle.copy(tool = AnnotationKind.HIGHLIGHT, isEraserActive = false))
                            viewModel.setWorkMode(StudioWorkMode.ANNOTATE)
                            showOpenModePrompt = false
                        },
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { rememberChoice = !rememberChoice },
                    ) {
                        Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                        Text("Remember my default", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    }
                }
            },
            confirmButton = {},
        )
    }

    if (state.isBusy) {
        FolioProgressDialog(
            title = state.busyTitle.ifBlank { "Working" },
            message = state.busyMessage,
            progress = state.busyProgress,
            onCancel = viewModel::cancelActiveOperation,
        )
    }
}

@Composable
private fun RenderedPdfPageFrame(
    file: File,
    pageDim: PdfPageDimension,
    password: String?,
    renderRevision: Int,
    zoomScale: Float,
    isDarkBackdrop: Boolean,
    viewModel: ReaderViewModel,
    state: ReaderUiState,
    prefs: com.foliopdf.core.data.model.UserPreferences,
    measurementScale: MeasurementScale,
    pageAnnotations: List<CachedAnnotation>,
    onRequestTextInput: (AnnotationKind, NormalizedRect) -> Unit,
    onRequestAttachmentPin: (AnnotationKind, NormalizedRect) -> Unit,
    onTapAnnotationPin: (CachedAnnotation) -> Unit,
) {
    val aspect = (pageDim.widthPt / pageDim.heightPt).coerceIn(0.4f, 2.2f)
    var renderedBitmap by remember(file.absolutePath, pageDim.pageIndex, renderRevision) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(file.absolutePath, pageDim.pageIndex, renderRevision) { mutableStateOf(false) }

    // Progressive high-DPI rendering: crisp preview first, then zoom-scaled ARGB_8888 full-color render
    LaunchedEffect(file.absolutePath, pageDim.pageIndex, renderRevision, (zoomScale * 2).toInt()) {
        renderFailed = false
        val targetW = (1120 * zoomScale.coerceIn(1f, 2.2f)).toInt()
        try {
            if (renderedBitmap == null) {
                val preview = viewModel.tileRenderer.renderPage(file, pageDim.pageIndex, targetWidthPx = 680, password = password, highQuality = false)
                if (preview != null) renderedBitmap = preview
            }
            val crisp = viewModel.tileRenderer.renderPage(file, pageDim.pageIndex, targetWidthPx = targetW, password = password, highQuality = true)
            if (crisp != null) {
                renderedBitmap = crisp
            } else if (renderedBitmap == null) {
                renderFailed = true
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            if (renderedBitmap == null) renderFailed = true
        }
    }

    val pageShape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .shadow(
                elevation = if (isDarkBackdrop) 10.dp else 4.dp,
                shape = pageShape,
                ambientColor = Color.Black.copy(alpha = if (isDarkBackdrop) 0.45f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (isDarkBackdrop) 0.45f else 0.08f),
            )
            .clip(pageShape)
            .background(Color.White),
    ) {
        val currentBmp = renderedBitmap?.takeIf { !it.isRecycled }
        if (currentBmp != null) {
            // 100% authentic original colors — NEVER inverted or tinted by app theme!
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "Page ${pageDim.pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                colorFilter = null,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (renderFailed) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Unable to display Page ${pageDim.pageIndex + 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF6B7280),
                )
            }
        } else {
            FolioSkeletonBox(modifier = Modifier.fillMaxSize(), shape = pageShape)
        }

        val pageMatches = remember(state.searchMatches, pageDim.pageIndex) {
            state.searchMatches.filter { it.pageIndex == pageDim.pageIndex }.mapNotNull { it.boundsNormalized }
        }
        val activeMatchBound = remember(state.searchMatches, state.activeSearchMatchIdx, pageDim.pageIndex) {
            state.searchMatches.getOrNull(state.activeSearchMatchIdx)
                ?.takeIf { it.pageIndex == pageDim.pageIndex }
                ?.boundsNormalized
        }
        val pageRedactions = remember(state.redactionQueue, pageDim.pageIndex) {
            state.redactionQueue.filter { it.pageIndex == pageDim.pageIndex }.map { it.boundsNormalized }
        }

        PageAnnotationOverlay(
            documentId = state.document?.id.orEmpty(),
            pageIndex = pageDim.pageIndex,
            pageWidthPt = pageDim.widthPt,
            pageHeightPt = pageDim.heightPt,
            workMode = state.workMode,
            style = state.annotationStyle,
            measurementScale = measurementScale,
            authorName = prefs.defaultAuthorName,
            annotations = pageAnnotations,
            searchHighlightBounds = pageMatches,
            activeSearchHighlightBound = activeMatchBound,
            redactionDrafts = pageRedactions,
            onAnnotationCreated = viewModel::saveAnnotation,
            onEraseAnnotation = viewModel::deleteAnnotation,
            onRequestTextInput = onRequestTextInput,
            onRequestAttachmentPin = onRequestAttachmentPin,
            onRedactionRegionMarked = { rect -> viewModel.addRedactionRegion(pageDim.pageIndex, rect) },
            onTapPlaceSignature = { pt -> viewModel.placeArmedFillAndSignItem(pageDim.pageIndex, pt.x, pt.y) },
            onTapAnnotationPin = onTapAnnotationPin,
        )
    }
}

@Composable
private fun AdvancedWallSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
        ),
        color = FolioTheme.colors.inkSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}

@Composable
private fun CompactSubToolPill(
    label: String,
    selected: Boolean,
    accentBorder: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (selected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary
    val fg = if (selected || accentBorder) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (selected || accentBorder) 1.dp else 0.dp,
                color = if (selected || accentBorder) FolioTheme.colors.accent else Color.Transparent,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun ReaderDockItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val color = if (active) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary
    Column(
        modifier = modifier
            .folioPressScale(interactionSource, pressedScale = 0.90f)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) FolioTheme.colors.accentSubtle else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = color, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun SearchSheetContent(
    state: ReaderUiState,
    onSearch: (String, Boolean, Boolean) -> Unit,
    onSelectMatch: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf(state.searchQuery) }
    var caseSens by remember { mutableStateOf(state.searchCaseSensitive) }
    var wholeWord by remember { mutableStateOf(state.searchWholeWord) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Find in Document", subtitle = "${state.searchMatches.size} match(es)", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search text...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FolioPrimaryButton(text = "Find", onClick = { onSearch(query, caseSens, wholeWord) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioTabularPill(text = "Case Sensitive", highlighted = caseSens, modifier = Modifier.clickable { caseSens = !caseSens; if (query.isNotBlank()) onSearch(query, caseSens, wholeWord) })
                FolioTabularPill(text = "Whole Word", highlighted = wholeWord, modifier = Modifier.clickable { wholeWord = !wholeWord; if (query.isNotBlank()) onSearch(query, caseSens, wholeWord) })
            }
            LazyColumn(modifier = Modifier.heightIn(min = 120.dp, max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(state.searchMatches) { _, match ->
                    FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary, onClick = { onSelectMatch(match.pageIndex) }) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            FolioTabularPill(text = "Page ${match.pageIndex + 1}")
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(match.snippet, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioNoteRecorderDialog(
    onSaved: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var isRecording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var hasAudioPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasAudioPerm = it }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FolioTheme.colors.surface,
        title = { Text("Attach Audio Note", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isRecording) "Recording voice note..." else "Record a voice annotation pinned to this page.", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                FolioPrimaryButton(
                    text = if (isRecording) "Stop & Attach" else "Start Recording",
                    icon = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!hasAudioPerm) {
                            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            return@FolioPrimaryButton
                        }
                        if (!isRecording) {
                            val f = File(context.filesDir, "audio_notes/note_${System.currentTimeMillis()}.m4a").apply { parentFile?.mkdirs() }
                            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                            runCatching {
                                mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                                mr.setOutputFile(f.absolutePath)
                                mr.prepare()
                                mr.start()
                                recorder = mr
                                outputFile = f
                                isRecording = true
                            }
                        } else {
                            runCatching { recorder?.stop() }
                            runCatching { recorder?.release() }
                            recorder = null
                            isRecording = false
                            outputFile?.let(onSaved)
                        }
                    },
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun buildSpreadPairs(pageCount: Int, coverPageAlone: Boolean): List<Pair<Int, Int?>> {
    if (pageCount <= 0) return emptyList()
    val pairs = mutableListOf<Pair<Int, Int?>>()
    var i = 0
    if (coverPageAlone) {
        pairs.add(0 to null)
        i = 1
    }
    while (i < pageCount) {
        val right = if (i + 1 < pageCount) i + 1 else null
        pairs.add(i to right)
        i += 2
    }
    return pairs
}
