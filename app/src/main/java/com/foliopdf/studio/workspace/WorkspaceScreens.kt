package com.foliopdf.studio.workspace

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tour
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.designsystem.components.FolioActionRow
import com.foliopdf.core.designsystem.components.FolioEmptyState
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioIconButton
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioProgressDialog
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSkeletonBox
import com.foliopdf.core.designsystem.components.FolioSnackbarHost
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.components.FolioTextButton
import com.foliopdf.core.designsystem.components.LocalSaveFeedbackController
import com.foliopdf.core.designsystem.components.folioBouncyClick
import com.foliopdf.core.designsystem.icons.FolioSymbols
import com.foliopdf.core.designsystem.theme.FolioMotion
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import com.foliopdf.core.designsystem.theme.tabular
import com.foliopdf.core.pdfengine.PdfConversionAndCompressionEngine
import com.foliopdf.feature.reader.ReaderViewModel
import com.foliopdf.feature.scanner.StudioModeTab
import com.foliopdf.studio.onboarding.FolioTermsDialog
import com.foliopdf.studio.onboarding.extractInitials
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private object OpenUniversalDocumentContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

private enum class OfficeNavTab(val label: String, val icon: ImageVector) {
    HOME("Home", FolioSymbols.NavHome),
    FILES("Files", FolioSymbols.NavFiles),
    FOLIO_AI("Folio AI", FolioSymbols.NavFolioAi),
    TOOLS("Tools", FolioSymbols.NavTools),
}

private enum class HomeFilter(val label: String) {
    ALL("All"),
    PDF("PDF"),
    WORD("Word"),
    SHEETS("Sheets"),
    SLIDES("Slides"),
    STARRED("Starred"),
}

private enum class LibrarySection(val label: String) {
    FOLDERS("Folders"),
    SPACES("Spaces"),
    TRASH("Trash"),
}

private data class StudioToolRow(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

private data class OfficeToolTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val onClick: () -> Unit,
)

private data class PendingDocumentTool(
    val title: String,
    val subtitle: String,
    val actionCode: String,
)

private data class FormatBadgeStyle(
    val label: String,
    val icon: ImageVector,
    val color: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceRootScreen(
    viewModel: WorkspaceViewModel,
    onOpenDocument: (documentId: String, initialAction: String?) -> Unit,
    onOpenOrganizer: (String) -> Unit,
    onOpenScannerStudio: (StudioModeTab) -> Unit,
    onOpenMerge: () -> Unit,
    onReplayIntro: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recents by viewModel.recentDocuments.collectAsStateWithLifecycle()
    val starred by viewModel.starredDocuments.collectAsStateWithLifecycle()
    val trashed by viewModel.trashedDocuments.collectAsStateWithLifecycle()
    val spaces by viewModel.spaces.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val vaultLocks by viewModel.vaultLocks.collectAsStateWithLifecycle()
    val contentIndex by viewModel.contentIndex.collectAsStateWithLifecycle()

    val haptics = rememberFolioHaptics()
    val saveFeedback = LocalSaveFeedbackController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val cfg = LocalConfiguration.current
    val isWideScreen = cfg.screenWidthDp >= 640
    val isTabletGrid = cfg.screenWidthDp >= 720
    val isDarkNow = FolioTheme.colors.isDark

    LaunchedEffect(viewModel, saveFeedback) {
        viewModel.saveFeedbackEvents.collect { event ->
            saveFeedback.trigger(event)
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(OfficeNavTab.HOME) }
    var homeFilter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    var isGridView by rememberSaveable { mutableStateOf(false) }
    var librarySection by rememberSaveable { mutableStateOf(LibrarySection.FOLDERS) }

    // Library Batch Multi-Select State (Long-press any document -> Merge, Share, Star, Lock, Delete)
    var selectedDocIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedDocIds.isNotEmpty()
    val selectedDocs = remember(selectedDocIds, recents, state.activeSpaceDocs) {
        val pool = (recents + state.activeSpaceDocs).associateBy { it.id }
        selectedDocIds.mapNotNull { pool[it] }
    }
    var batchLockTargets by remember { mutableStateOf<List<DocumentItem>?>(null) }

    fun toggleDocSelection(docId: String) {
        haptics.selection()
        selectedDocIds = if (docId in selectedDocIds) selectedDocIds - docId else selectedDocIds + docId
    }

    // Compact expanding squircle '+' FAB state + sub-sheets
    var fabExpanded by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showBlankPdfDialog by remember { mutableStateOf(false) }
    var showWriteDocDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }
    var forceShowTour by remember { mutableStateOf(false) }
    var pendingDocTool by remember { mutableStateOf<PendingDocumentTool?>(null) }

    // Vault Lock, One-Time Recovery Key & Unlock States
    var lockSetupTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var createdRecoveryKeyBanner by remember { mutableStateOf<Pair<String, String>?>(null) }
    var unlockChallengeTarget by remember { mutableStateOf<Pair<DocumentItem, () -> Unit>?>(null) }

    // Live root bounds for pixel-accurate Shadow-Light Tour
    val tourBounds = remember { mutableStateMapOf<HomeTourTarget, Rect>() }

    // Home & Tools Scroll States -> drive smooth collapsible large titles!
    val homeListState = rememberLazyListState()
    val toolsListState = rememberLazyListState()
    val headerCollapsedFraction by remember {
        derivedStateOf {
            if (activeTab != OfficeNavTab.HOME) 1f
            else if (homeListState.firstVisibleItemIndex > 0) 1f
            else (homeListState.firstVisibleItemScrollOffset / 110f).coerceIn(0f, 1f)
        }
    }
    val smoothHeaderCollapse by animateFloatAsState(
        targetValue = headerCollapsedFraction,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "home_header_collapse",
    )
    val toolsCollapsedFraction by remember {
        derivedStateOf {
            if (activeTab != OfficeNavTab.TOOLS) 1f
            else if (toolsListState.firstVisibleItemIndex > 0) 1f
            else (toolsListState.firstVisibleItemScrollOffset / 96f).coerceIn(0f, 1f)
        }
    }
    val smoothToolsCollapse by animateFloatAsState(
        targetValue = toolsCollapsedFraction,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
        label = "tools_header_collapse",
    )

    var themeSpin by remember { mutableFloatStateOf(0f) }
    val animatedThemeSpin by animateFloatAsState(
        targetValue = themeSpin,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 240f),
        label = "home_theme_spin",
    )
    val fabRotation by animateFloatAsState(
        targetValue = if (fabExpanded) 45f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "fab_rot",
    )

    var menuDocument by remember { mutableStateOf<DocumentItem?>(null) }
    var pendingSaveCopyDoc by remember { mutableStateOf<DocumentItem?>(null) }
    var renameTarget by remember { mutableStateOf<DocumentItem?>(null) }
    var addToSpaceDoc by remember { mutableStateOf<DocumentItem?>(null) }
    var showCreateSpaceDialog by remember { mutableStateOf(false) }

    fun requestAccessToDocument(doc: DocumentItem, onGranted: () -> Unit) {
        if (vaultLocks.containsKey(doc.id)) {
            unlockChallengeTarget = doc to onGranted
        } else {
            onGranted()
        }
    }

    fun launchDocumentTool(doc: DocumentItem, actionCode: String) {
        if (actionCode == "VAULT_LOCK") {
            lockSetupTarget = doc
            return
        }
        requestAccessToDocument(doc) {
            if (actionCode == "ORGANIZE") onOpenOrganizer(doc.id)
            else onOpenDocument(doc.id, actionCode)
        }
    }

    fun moveToTrashWithUndo(doc: DocumentItem) {
        haptics.snap()
        viewModel.moveToTrash(doc.id)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val res = snackbarHostState.showSnackbar(
                message = "Moved \"${doc.title}\" to Trash",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.restoreFromTrash(doc.id)
            }
        }
    }

    // Universal Document Pickers + Save Copy + Profile Photo + SAF Folder
    val openAnyDocPicker = rememberLauncherForActivityResult(OpenUniversalDocumentContract) { uri: Uri? ->
        if (uri != null) {
            viewModel.importAnyDocumentUri(uri) { doc -> onOpenDocument(doc.id, null) }
        }
    }
    val openAnyDocForTool = rememberLauncherForActivityResult(OpenUniversalDocumentContract) { uri: Uri? ->
        val tool = pendingDocTool
        pendingDocTool = null
        if (uri != null) {
            viewModel.importAnyDocumentUri(uri) { doc ->
                if (tool != null) launchDocumentTool(doc, tool.actionCode)
                else onOpenDocument(doc.id, null)
            }
        }
    }
    val pickProfileAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) viewModel.saveProfileAvatarUri(uri)
    }
    val openSafFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri != null) viewModel.connectSafFolder(treeUri)
    }
    val saveDocumentCopyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { destUri: Uri? ->
        val doc = pendingSaveCopyDoc
        pendingSaveCopyDoc = null
        if (destUri != null && doc != null) {
            viewModel.saveDocumentCopyToUri(doc, destUri)
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotices()
        }
    }

    // Fast, forgiving global library filter across Title, Format/Extension, and Indexed Content!
    val matchDocument: (DocumentItem, String) -> Boolean = { doc, rawQuery ->
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) true
        else {
            val badge = detectFormatBadge(doc.title)
            val titleMatch = doc.title.lowercase().contains(q)
            val extMatch = badge.label.lowercase().contains(q) ||
                (q == "word" && badge.label == "DOCX") ||
                (q == "excel" && badge.label == "XLSX") ||
                (q == "sheets" && badge.label == "XLSX") ||
                (q == "slides" && badge.label == "PPTX") ||
                (q == "powerpoint" && badge.label == "PPTX") ||
                (q == "image" && badge.label == "IMG")
            val contentMatch = contentIndex[doc.id]?.contains(q) == true
            titleMatch || extMatch || contentMatch
        }
    }

    val isContentOnlyMatch: (DocumentItem, String) -> Boolean = { doc, rawQuery ->
        val q = rawQuery.trim().lowercase()
        q.isNotEmpty() && !doc.title.lowercase().contains(q) && (contentIndex[doc.id]?.contains(q) == true)
    }

    val userInitials = remember(prefs.userFullName) { extractInitials(prefs.userFullName) }
    val firstName = remember(prefs.userFullName) {
        prefs.userFullName.trim().substringBefore(' ').takeIf { it.isNotBlank() }
    }
    val avatarBitmap = remember(prefs.userAvatarPath) {
        if (prefs.userAvatarPath.isNotBlank() && File(prefs.userAvatarPath).exists()) {
            runCatching { BitmapFactory.decodeFile(prefs.userAvatarPath) }.getOrNull()
        } else null
    }

    // Greeting clock (editable in Profile & Settings — no cluttered status pill on Home!)
    val nowCal = Calendar.getInstance()
    val effectiveHour = if (prefs.customGreetingHour in 0..23) prefs.customGreetingHour else nowCal.get(Calendar.HOUR_OF_DAY)
    val effectiveMinute = if (prefs.customGreetingHour in 0..23) prefs.customGreetingMinute else nowCal.get(Calendar.MINUTE)
    val isLateNight = effectiveHour >= 22 || effectiveHour < 5

    val greetingPrefix = remember(effectiveHour) {
        when {
            effectiveHour in 5..11 -> "Good morning"
            effectiveHour in 12..16 -> "Good afternoon"
            effectiveHour in 17..21 -> "Good evening"
            else -> "Working late"
        }
    }
    val formattedClockBadge = remember(prefs.customGreetingHour, effectiveHour, effectiveMinute) {
        val amPm = if (effectiveHour >= 12) "PM" else "AM"
        val h12 = when (val h = effectiveHour % 12) { 0 -> 12; else -> h }
        val timeStr = String.format(Locale.US, "%d:%02d %s", h12, effectiveMinute, amPm)
        if (prefs.customGreetingHour < 0) "Auto · $timeStr" else timeStr
    }

    // Only surface format chips that are relevant to the user's documents (or when searching)
    val availableHomeFilters = remember(recents, starred, state.searchQuery) {
        val hasWord = recents.any { detectFormatBadge(it.title).label == "DOCX" }
        val hasSheets = recents.any { detectFormatBadge(it.title).label == "XLSX" }
        val hasSlides = recents.any { detectFormatBadge(it.title).label == "PPTX" }
        val hasPdf = recents.any { detectFormatBadge(it.title).label == "PDF" }
        val searching = state.searchQuery.isNotBlank()
        buildList {
            add(HomeFilter.ALL)
            if (hasPdf || searching) add(HomeFilter.PDF)
            if (hasWord || searching) add(HomeFilter.WORD)
            if (hasSheets || searching) add(HomeFilter.SHEETS)
            if (hasSlides || searching) add(HomeFilter.SLIDES)
            if (starred.isNotEmpty() || homeFilter == HomeFilter.STARRED) add(HomeFilter.STARRED)
        }
    }

    val bodyContent: @Composable (PaddingValues) -> Unit = { padding ->
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(FolioMotion.chromeFade()) togetherWith fadeOut(FolioMotion.chromeFade()) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            label = "office_tab_switch",
        ) { tab ->
            when (tab) {
                // === FLAGSHIP HOME SCREEN ===
                OfficeNavTab.HOME -> {
                    val baseDocs = when (homeFilter) {
                        HomeFilter.ALL -> recents
                        HomeFilter.PDF -> recents.filter { detectFormatBadge(it.title).label == "PDF" }
                        HomeFilter.WORD -> recents.filter { detectFormatBadge(it.title).label == "DOCX" }
                        HomeFilter.SHEETS -> recents.filter { detectFormatBadge(it.title).label == "XLSX" }
                        HomeFilter.SLIDES -> recents.filter { detectFormatBadge(it.title).label == "PPTX" }
                        HomeFilter.STARRED -> starred
                    }
                    val displayedDocs = baseDocs.filter { matchDocument(it, state.searchQuery) }
                    val showContinueShelf = recents.size >= 3 && state.searchQuery.isBlank() && homeFilter == HomeFilter.ALL

                    LazyColumn(
                        state = homeListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // 1. Flagship Editorial Collapsible Greeting Header (Zero Marketing Tagline, Zero Status Pill!)
                        item(key = "home_greeting") {
                            val greetingAlpha = (1f - smoothHeaderCollapse * 1.25f).coerceIn(0f, 1f)
                            val greetingShift = -smoothHeaderCollapse * 16f
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 4.dp)
                                    .graphicsLayer {
                                        alpha = greetingAlpha
                                        translationY = greetingShift
                                    },
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        if (firstName != null) {
                                            withStyle(
                                                SpanStyle(
                                                    color = FolioTheme.colors.inkSecondary,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            ) {
                                                append("$greetingPrefix, ")
                                            }
                                            withStyle(
                                                SpanStyle(
                                                    color = FolioTheme.colors.inkPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            ) {
                                                append(firstName)
                                            }
                                        } else {
                                            withStyle(
                                                SpanStyle(
                                                    color = FolioTheme.colors.inkPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            ) {
                                                append(greetingPrefix)
                                            }
                                        }
                                    },
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = 27.sp,
                                        lineHeight = 33.sp,
                                        letterSpacing = (-0.6).sp,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Special Animated Late-Night Card (10:00 PM - 4:59 AM)
                        if (isLateNight) {
                            item(key = "late_night") {
                                LateNightFocusCard(
                                    firstName = firstName,
                                    isDarkNow = isDarkNow,
                                    onDimToNightMode = {
                                        themeSpin += 180f
                                        viewModel.setAppThemeMode("AMOLED")
                                    },
                                )
                            }
                        }

                        // 2. Clean Borderless Tonal Search Bar
                        item(key = "home_search") {
                            OfficeSearchBar(
                                query = state.searchQuery,
                                placeholder = "Search titles, formats, or text...",
                                onQueryChange = viewModel::updateSearchQuery,
                            )
                        }

                        // 3. Smart Contextual Filter Chips (shown cleanly when > 1 relevant filter exists)
                        if (availableHomeFilters.size > 1) {
                            item(key = "home_filters") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    availableHomeFilters.forEach { f ->
                                        val selected = homeFilter == f
                                        val bg by animateColorAsState(
                                            if (selected) FolioTheme.colors.inkPrimary else FolioTheme.colors.surfaceSecondary,
                                            animationSpec = FolioMotion.crispSpring(),
                                            label = "home_chip_bg",
                                        )
                                        val fg by animateColorAsState(
                                            if (selected) FolioTheme.colors.canvas else FolioTheme.colors.inkSecondary,
                                            animationSpec = FolioMotion.crispSpring(),
                                            label = "home_chip_fg",
                                        )
                                        val label = if (f == HomeFilter.STARRED && starred.isNotEmpty()) "${f.label} (${starred.size})" else f.label
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(bg)
                                                .folioBouncyClick(pressedScale = 0.94f) { homeFilter = f }
                                                .padding(horizontal = 16.dp, vertical = 9.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(label, style = MaterialTheme.typography.labelMedium.tabular(), color = fg)
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Visual "Continue Reading" Shelf (ONLY when >= 3 documents, large 3:4 previews + progress bar!)
                        if (showContinueShelf) {
                            item(key = "continue_reading") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Continue Reading",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = FolioTheme.colors.inkSecondary,
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(recents.take(5), key = { "cr_${it.id}" }) { doc ->
                                            ContinueReadingCard(
                                                doc = doc,
                                                isVaultLocked = vaultLocks.containsKey(doc.id),
                                                viewModel = viewModel,
                                                onClick = { requestAccessToDocument(doc) { onOpenDocument(doc.id, null) } },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Section Label
                        if (displayedDocs.isNotEmpty()) {
                            item(key = "docs_section_hdr") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = when {
                                            state.searchQuery.isNotBlank() -> "${displayedDocs.size} match(es)"
                                            homeFilter == HomeFilter.STARRED -> "Starred Documents"
                                            homeFilter != HomeFilter.ALL -> "${homeFilter.label} Documents"
                                            else -> "Documents"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = FolioTheme.colors.inkSecondary,
                                    )
                                    Text(
                                        text = "${displayedDocs.size} ${if (displayedDocs.size == 1) "file" else "files"}",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = FolioTheme.colors.inkTertiary,
                                    )
                                }
                            }
                        }

                        // 5. Empty State OR Visual Grid View OR Swipeable List View
                        if (displayedDocs.isEmpty()) {
                            item(key = "home_empty") {
                                val searching = state.searchQuery.isNotBlank()
                                FolioEmptyState(
                                    icon = if (searching) Icons.Outlined.Search else if (homeFilter == HomeFilter.STARRED) Icons.Outlined.StarBorder else Icons.Outlined.Description,
                                    title = when {
                                        searching -> "No matching documents"
                                        homeFilter == HomeFilter.STARRED -> "No starred files yet"
                                        else -> "Your library is ready"
                                    },
                                    subtitle = when {
                                        searching -> "No files match \"${state.searchQuery}\". Try another title, format (PDF, Word, Slides), or keyword."
                                        homeFilter == HomeFilter.STARRED -> "Swipe right on any document to pin it to Starred."
                                        else -> "Tap + below to open PDF, Word, Excel, Slides & Images, scan pages, or create a document."
                                    },
                                    actionLabel = when {
                                        searching -> "Clear Search"
                                        homeFilter == HomeFilter.STARRED -> null
                                        else -> "Open File"
                                    },
                                    onActionClick = when {
                                        searching -> { { viewModel.updateSearchQuery(""); homeFilter = HomeFilter.ALL } }
                                        homeFilter == HomeFilter.STARRED -> null
                                        else -> { { openAnyDocPicker.launch(Unit) } }
                                    },
                                )
                            }
                        } else if (isGridView || isTabletGrid) {
                            val gridCols = if (isTabletGrid && isGridView) 3 else 2
                            items(displayedDocs.chunked(gridCols), key = { row -> row.joinToString("_") { it.id } }) { rowDocs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    rowDocs.forEach { doc ->
                                        val selected = doc.id in selectedDocIds
                                        DocumentGridCard(
                                            doc = doc,
                                            isVaultLocked = vaultLocks.containsKey(doc.id),
                                            contentMatched = isContentOnlyMatch(doc, state.searchQuery),
                                            isSelected = selected,
                                            selectionMode = inSelectionMode,
                                            viewModel = viewModel,
                                            onClick = {
                                                if (inSelectionMode) toggleDocSelection(doc.id)
                                                else requestAccessToDocument(doc) { onOpenDocument(doc.id, null) }
                                            },
                                            onLongClick = {
                                                haptics.reorder()
                                                selectedDocIds = selectedDocIds + doc.id
                                            },
                                            onOpenMenu = { menuDocument = doc },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    repeat(gridCols - rowDocs.size) { Spacer(modifier = Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            items(displayedDocs, key = { it.id }) { doc ->
                                val selected = doc.id in selectedDocIds
                                SwipeableDocumentRowCard(
                                    doc = doc,
                                    isVaultLocked = vaultLocks.containsKey(doc.id),
                                    contentMatched = isContentOnlyMatch(doc, state.searchQuery),
                                    isSelected = selected,
                                    selectionMode = inSelectionMode,
                                    viewModel = viewModel,
                                    onClick = {
                                        if (inSelectionMode) toggleDocSelection(doc.id)
                                        else requestAccessToDocument(doc) { onOpenDocument(doc.id, null) }
                                    },
                                    onLongClick = {
                                        haptics.reorder()
                                        selectedDocIds = selectedDocIds + doc.id
                                    },
                                    onToggleStar = {
                                        haptics.confirm()
                                        viewModel.toggleStar(doc)
                                    },
                                    onMoveToTrash = { moveToTrashWithUndo(doc) },
                                    onOpenMenu = { menuDocument = doc },
                                )
                            }
                        }
                    }
                }

                // === FILES LIBRARY (SEARCH + FOLDERS / SPACES / TRASH) ===
                OfficeNavTab.FILES -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OfficeSearchBar(
                                query = state.searchQuery,
                                placeholder = "Filter folders, spaces, or files...",
                                onQueryChange = viewModel::updateSearchQuery,
                            )
                            FolioSegmentedControl(
                                options = LibrarySection.entries.map { it to it.label },
                                selected = librarySection,
                                onSelect = { librarySection = it },
                            )
                        }

                        AnimatedContent(
                            targetState = librarySection,
                            transitionSpec = { fadeIn(FolioMotion.chromeFade()) togetherWith fadeOut(FolioMotion.chromeFade()) },
                            modifier = Modifier.weight(1f),
                            label = "library_section",
                        ) { section ->
                            val q = state.searchQuery.trim()
                            when (section) {
                                LibrarySection.FOLDERS -> {
                                    val filteredSaf = if (q.isEmpty()) state.safEntries else state.safEntries.filter { it.name.contains(q, ignoreCase = true) }
                                    LazyColumn(
                                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 104.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        item {
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                FolioPrimaryButton("Link Folder", icon = Icons.Outlined.CloudQueue, modifier = Modifier.weight(1f), onClick = { openSafFolderPicker.launch(null) })
                                                FolioSecondaryButton("Browse File", icon = Icons.Outlined.FolderOpen, modifier = Modifier.weight(1f), onClick = { openAnyDocPicker.launch(Unit) })
                                            }
                                        }
                                        if (filteredSaf.isEmpty()) {
                                            item {
                                                FolioEmptyState(
                                                    icon = if (q.isNotEmpty()) Icons.Outlined.Search else Icons.Outlined.FolderOpen,
                                                    title = if (q.isNotEmpty()) "No matching folder files" else "No folder connected",
                                                    subtitle = if (q.isNotEmpty()) "No linked files match \"$q\"." else "Link a Drive, OneDrive, or device folder to browse all files here.",
                                                )
                                            }
                                        } else {
                                            items(filteredSaf, key = { it.uriString }) { entry ->
                                                val ext = entry.name.substringAfterLast('.', "").uppercase()
                                                val badge = styleForExtension(ext)
                                                FolioSurfaceCard(
                                                    onClick = {
                                                        if (!entry.isDirectory) {
                                                            viewModel.importAnyDocumentUri(Uri.parse(entry.uriString)) { doc -> onOpenDocument(doc.id, null) }
                                                        }
                                                    },
                                                ) {
                                                    FolioActionRow(
                                                        title = entry.name,
                                                        subtitle = if (entry.isDirectory) "Folder" else "$ext · ${ReaderViewModel.formatSize(entry.sizeBytes)}",
                                                        icon = if (entry.isDirectory) Icons.Outlined.Folder else badge.icon,
                                                        iconTint = if (entry.isDirectory) FolioTheme.colors.inkSecondary else badge.color,
                                                        showChevron = !entry.isDirectory,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                LibrarySection.SPACES -> {
                                    val selectedSpace = spaces.firstOrNull { it.id == state.activeSpaceId }
                                    if (selectedSpace != null) {
                                        val spaceDocs = state.activeSpaceDocs.filter { matchDocument(it, q) }
                                        Column(modifier = Modifier.fillMaxSize()) {
                                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                FolioIconButton(onClick = { viewModel.openSpace(null) }) {
                                                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = FolioTheme.colors.inkPrimary)
                                                }
                                                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                                                    Text(selectedSpace.name, style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                                                    Text("${spaceDocs.size} file(s)", style = MaterialTheme.typography.bodySmall.tabular(), color = FolioTheme.colors.inkSecondary)
                                                }
                                            }
                                            FolioHairlineDivider()
                                            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                if (spaceDocs.isEmpty()) {
                                                    item { FolioEmptyState(Icons.Outlined.Workspaces, "Space is empty", "Open any file's menu to add it here.") }
                                                } else {
                                                    items(spaceDocs, key = { it.id }) { doc ->
                                                        val selected = doc.id in selectedDocIds
                                                        SwipeableDocumentRowCard(
                                                            doc = doc,
                                                            isVaultLocked = vaultLocks.containsKey(doc.id),
                                                            contentMatched = isContentOnlyMatch(doc, q),
                                                            isSelected = selected,
                                                            selectionMode = inSelectionMode,
                                                            viewModel = viewModel,
                                                            onClick = {
                                                                if (inSelectionMode) toggleDocSelection(doc.id)
                                                                else requestAccessToDocument(doc) { onOpenDocument(doc.id, null) }
                                                            },
                                                            onLongClick = {
                                                                haptics.reorder()
                                                                selectedDocIds = selectedDocIds + doc.id
                                                            },
                                                            onToggleStar = { haptics.confirm(); viewModel.toggleStar(doc) },
                                                            onMoveToTrash = { moveToTrashWithUndo(doc) },
                                                            onOpenMenu = { menuDocument = doc },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        val filteredSpaces = if (q.isEmpty()) spaces else spaces.filter { it.name.contains(q, true) || it.description.contains(q, true) }
                                        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 104.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            item {
                                                FolioPrimaryButton("New Space", icon = Icons.Outlined.CreateNewFolder, modifier = Modifier.fillMaxWidth(), onClick = { showCreateSpaceDialog = true })
                                            }
                                            if (filteredSpaces.isEmpty()) {
                                                item { FolioEmptyState(Icons.Outlined.Workspaces, "Group files in Spaces", "Collect related documents into neat workspaces.") }
                                            } else {
                                                items(filteredSpaces, key = { it.id }) { space ->
                                                    FolioSurfaceCard(onClick = { viewModel.openSpace(space.id) }) {
                                                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(Icons.Outlined.Workspaces, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(22.dp))
                                                            Spacer(modifier = Modifier.width(12.dp))
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(space.name, style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                                                                if (space.description.isNotBlank()) Text(space.description, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary, maxLines = 1)
                                                            }
                                                            FolioTabularPill(text = "${space.documentCount}")
                                                            FolioIconButton(onClick = { viewModel.deleteSpace(space.id) }) {
                                                                Icon(Icons.Outlined.DeleteOutline, "Delete", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(18.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                LibrarySection.TRASH -> {
                                    val filteredTrash = trashed.filter { matchDocument(it, q) }
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        if (trashed.isNotEmpty()) {
                                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text("Kept for 30 days", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                                                FolioTextButton("Empty Trash", color = FolioTheme.colors.destructive, onClick = viewModel::emptyTrash)
                                            }
                                        }
                                        if (filteredTrash.isEmpty()) {
                                            FolioEmptyState(Icons.Outlined.DeleteOutline, "Trash is empty", "Deleted documents stay recoverable for 30 days.")
                                        } else {
                                            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                items(filteredTrash, key = { it.id }) { doc ->
                                                    val daysLeft = computeTrashDaysLeft(doc.deletedAt)
                                                    FolioSurfaceCard {
                                                        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(doc.title, style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                Text("${daysLeft}d left · ${ReaderViewModel.formatSize(doc.fileSizeBytes)}", style = MaterialTheme.typography.bodySmall.tabular(), color = FolioTheme.colors.inkSecondary)
                                                            }
                                                            FolioIconButton(onClick = { viewModel.restoreFromTrash(doc.id) }) {
                                                                Icon(Icons.Outlined.RestoreFromTrash, "Restore", tint = FolioTheme.colors.accent)
                                                            }
                                                            FolioIconButton(onClick = { viewModel.deletePermanently(doc.id) }) {
                                                                Icon(Icons.Outlined.DeleteOutline, "Delete Forever", tint = FolioTheme.colors.destructive)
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
                    }
                }

                // === FOLIO AI — GOOGLE ANTIGRAVITY-INSPIRED MINIMAL GRAPHIC EXPERIENCE ===
                OfficeNavTab.FOLIO_AI -> {
                    FolioAiComingSoonPage(
                        isSubscribed = prefs.folioAiNotifySubscribed,
                        onToggleNotify = { joined ->
                            viewModel.setFolioAiNotifySubscribed(joined)
                        },
                    )
                }

                // === FLAGSHIP UTILITY TOOLS HUB (MONOCHROME BENTO + NATIVE INSET GROUPED LISTS) ===
                OfficeNavTab.TOOLS -> {
                    fun triggerDocTool(title: String, subtitle: String, actionCode: String) {
                        val tool = PendingDocumentTool(title, subtitle, actionCode)
                        if (recents.isEmpty()) {
                            pendingDocTool = tool
                            openAnyDocForTool.launch(Unit)
                        } else {
                            pendingDocTool = tool
                        }
                    }

                    val organizeAndEditTools = listOf(
                        StudioToolRow("Merge", "Combine multiple files", FolioSymbols.ToolMerge) {
                            onOpenMerge()
                        },
                        StudioToolRow("Organize Pages", "Reorder, rotate & split", Icons.Outlined.GridView) {
                            triggerDocTool("Organize Pages", "Reorder, rotate, split or crop pages", "ORGANIZE")
                        },
                        StudioToolRow("Markup & Highlight", "Highlight, draw, notes & stamps", Icons.Outlined.Draw) {
                            triggerDocTool("Markup & Highlight", "Opens directly in the markup toolbar", "ANNOTATE")
                        },
                        StudioToolRow("Edit Text & Images", "Modify text, images & links", Icons.Outlined.Edit) {
                            triggerDocTool("Edit Text & Images", "Opens directly in PDF editing", "EDIT")
                        },
                        StudioToolRow("Sign", "Add signatures & initials", FolioSymbols.ToolSign) {
                            triggerDocTool("Sign Document", "Opens directly in Forms & Signatures", "SIGN")
                        },
                    )

                    val convertAndExtractTools = listOf(
                        StudioToolRow("OCR", "Extract text from scans", Icons.Outlined.TextFields) {
                            onOpenScannerStudio(StudioModeTab.OCR)
                        },
                        StudioToolRow("Export", "Convert to Word, images & more", Icons.Outlined.IosShare) {
                            triggerDocTool("Export Document", "Convert to DOCX, XLSX, PPTX, PNG or TXT", "EXPORT")
                        },
                        StudioToolRow("Compress", "Reduce PDF file size", FolioSymbols.ToolCompress) {
                            triggerDocTool("Compress & Optimize", "Reduce PDF file size with presets", "COMPRESS")
                        },
                        StudioToolRow("Compare", "Visual & text differences", Icons.Outlined.Compare) {
                            triggerDocTool("Compare Documents", "Compare two PDF versions side by side", "COMPARE")
                        },
                    )

                    val securityTools = listOf(
                        StudioToolRow("Lock File", "AES-256 Vault · Recovery Key & Biometrics", FolioSymbols.ToolVaultLock) {
                            triggerDocTool("Lock File in Vault", "Encrypt on-device with Recovery Key & Biometrics", "VAULT_LOCK")
                        },
                        StudioToolRow("Protect & Redact", "AES-256 encryption & redaction", Icons.Outlined.Security) {
                            triggerDocTool("Protect & Redact", "Encrypt with AES-256 or scrub hidden metadata", "PROTECT")
                        },
                    )

                    LazyColumn(
                        state = toolsListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // 1. Clean Collapsible Large Title "Tools"
                        item(key = "tools_large_title") {
                            val titleAlpha = (1f - smoothToolsCollapse * 1.25f).coerceIn(0f, 1f)
                            val titleShift = -smoothToolsCollapse * 14f
                            Text(
                                text = "Tools",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 28.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.6).sp,
                                ),
                                color = FolioTheme.colors.inkPrimary,
                                modifier = Modifier
                                    .padding(top = 6.dp, bottom = 2.dp)
                                    .graphicsLayer {
                                        alpha = titleAlpha
                                        translationY = titleShift
                                    },
                            )
                        }

                        // 2. Primary Quick Actions — 2-Column Elevated Bento (Scan + Create PDF)
                        item(key = "tools_primary_bento") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                ToolsPrimaryBentoCard(
                                    title = "Scan",
                                    subtitle = "Camera & auto-crop",
                                    icon = FolioSymbols.ToolScan,
                                    useAccentTint = true,
                                    onClick = { onOpenScannerStudio(StudioModeTab.SCAN) },
                                    modifier = Modifier.weight(1f),
                                )
                                ToolsPrimaryBentoCard(
                                    title = "Create PDF",
                                    subtitle = "Blank, Notes & Office",
                                    icon = FolioSymbols.ToolCreate,
                                    useAccentTint = false,
                                    onClick = { onOpenScannerStudio(StudioModeTab.CREATE) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        // 3. Structured Inset Grouped Studio Categories (All visible, zero truncated text!)
                        item(key = "tools_cat_organize") {
                            ToolsGroupedSection(
                                header = "ORGANIZE & EDIT",
                                items = organizeAndEditTools,
                            )
                        }

                        item(key = "tools_cat_convert") {
                            ToolsGroupedSection(
                                header = "CONVERT & EXTRACT",
                                items = convertAndExtractTools,
                            )
                        }

                        item(key = "tools_cat_security") {
                            ToolsGroupedSection(
                                header = "SECURITY",
                                items = securityTools,
                            )
                        }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = FolioTheme.colors.canvas,
            snackbarHost = { FolioSnackbarHost(snackbarHostState) },
            topBar = {
                val aiFullBleedBg = if (isDarkNow) Color(0xFF08090C) else Color(0xFFFFFFFF)
                val barBg by animateColorAsState(
                    targetValue = when {
                        activeTab == OfficeNavTab.FOLIO_AI -> aiFullBleedBg
                        activeTab == OfficeNavTab.HOME && smoothHeaderCollapse < 0.25f -> FolioTheme.colors.canvas
                        activeTab == OfficeNavTab.TOOLS && smoothToolsCollapse < 0.25f -> FolioTheme.colors.canvas
                        else -> FolioTheme.colors.surface.copy(alpha = 0.94f)
                    },
                    animationSpec = tween(220),
                    label = "topbar_bg",
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(barBg)
                        .statusBarsPadding(),
                ) {
                    if (inSelectionMode) {
                        // Contextual Batch Multi-Select Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FolioIconButton(onClick = { selectedDocIds = emptySet() }) {
                                Icon(Icons.Outlined.Close, "Exit Selection", tint = FolioTheme.colors.inkPrimary)
                            }
                            Text(
                                text = "${selectedDocIds.size} selected",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = FolioTheme.colors.inkPrimary,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            )
                            val allIds = remember(recents, state.activeSpaceDocs, activeTab) {
                                if (activeTab == OfficeNavTab.FILES && state.activeSpaceId != null) {
                                    state.activeSpaceDocs.map { it.id }.toSet()
                                } else {
                                    recents.map { it.id }.toSet()
                                }
                            }
                            FolioTextButton(
                                text = if (selectedDocIds.size >= allIds.size && allIds.isNotEmpty()) "Clear" else "Select All",
                                color = FolioTheme.colors.accent,
                                onClick = {
                                    selectedDocIds = if (selectedDocIds.size >= allIds.size) emptySet() else allIds
                                },
                            )
                        }
                    } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left: Minimal Profile Avatar (48x48dp touch target, zero harsh border)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .onGloballyPositioned { coords -> tourBounds[HomeTourTarget.AVATAR] = coords.boundsInRoot() }
                                .clip(CircleShape)
                                .folioBouncyClick(pressedScale = 0.88f, bounceOvershoot = 1.04f) {
                                    showAccountSheet = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(FolioTheme.colors.accentSubtle),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarBitmap != null) {
                                    Image(bitmap = avatarBitmap.asImageBitmap(), contentDescription = "Profile", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else if (userInitials.isNotEmpty()) {
                                    Text(userInitials, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = FolioTheme.colors.accent)
                                } else {
                                    Icon(Icons.Outlined.PersonOutline, "Profile & Settings", tint = FolioTheme.colors.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Center/Start Title:
                        // - Home & Tools smoothly collapse their large editorial titles into this bar
                        // - Folio AI keeps the header completely clean so the hero graphic breathes!
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            when (activeTab) {
                                OfficeNavTab.FOLIO_AI -> {
                                    // Intentionally minimal — headline & single attribution live on the full-bleed canvas
                                }
                                OfficeNavTab.HOME -> {
                                    Text(
                                        text = "Folio",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = FolioTheme.colors.inkPrimary,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = smoothHeaderCollapse
                                            translationY = (1f - smoothHeaderCollapse) * 10f
                                        },
                                    )
                                }
                                OfficeNavTab.TOOLS -> {
                                    Text(
                                        text = "Tools",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = FolioTheme.colors.inkPrimary,
                                        modifier = Modifier.graphicsLayer {
                                            alpha = smoothToolsCollapse
                                            translationY = (1f - smoothToolsCollapse) * 10f
                                        },
                                    )
                                }
                                OfficeNavTab.FILES -> {
                                    Text(
                                        text = "Files",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = FolioTheme.colors.inkPrimary,
                                    )
                                }
                            }
                        }

                        // Right: Minimal Balanced Actions (List/Grid View Toggle on Home + Theme Toggle)
                        if (activeTab == OfficeNavTab.HOME && !isTabletGrid) {
                            FolioIconButton(
                                onClick = {
                                    haptics.selection()
                                    isGridView = !isGridView
                                },
                            ) {
                                Icon(
                                    imageVector = if (isGridView) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                                    contentDescription = if (isGridView) "Switch to List View" else "Switch to Grid View",
                                    tint = FolioTheme.colors.inkPrimary,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }

                        FolioIconButton(
                            onClick = {
                                themeSpin += 180f
                                viewModel.cycleQuickTheme(isDarkNow)
                            },
                            modifier = Modifier.onGloballyPositioned { coords -> tourBounds[HomeTourTarget.THEME] = coords.boundsInRoot() },
                        ) {
                            Icon(
                                imageVector = if (isDarkNow) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (isDarkNow) "Switch to Light Mode" else "Switch to Dark Mode",
                                tint = FolioTheme.colors.inkPrimary,
                                modifier = Modifier.size(21.dp).graphicsLayer { rotationZ = animatedThemeSpin },
                            )
                        }
                    }
                    }
                    val showTopDivider = inSelectionMode || when (activeTab) {
                        OfficeNavTab.FOLIO_AI -> false
                        OfficeNavTab.HOME -> smoothHeaderCollapse > 0.35f
                        OfficeNavTab.TOOLS -> smoothToolsCollapse > 0.35f
                        OfficeNavTab.FILES -> true
                    }
                    if (showTopDivider) {
                        FolioHairlineDivider()
                    }
                }
            },
            bottomBar = {
                if (!isWideScreen) {
                    OfficeBottomBar(
                        activeTab = activeTab,
                        onSelectTab = {
                            fabExpanded = false
                            activeTab = it
                        },
                        onReportBounds = { target, rect -> tourBounds[target] = rect },
                    )
                }
            },
        ) { padding ->
            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                    NavigationRail(containerColor = FolioTheme.colors.surface) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OfficeNavTab.entries.forEach { tab ->
                            val railMod = when (tab) {
                                OfficeNavTab.FOLIO_AI -> Modifier.onGloballyPositioned { tourBounds[HomeTourTarget.TAB_AI] = it.boundsInRoot() }
                                OfficeNavTab.TOOLS -> Modifier.onGloballyPositioned { tourBounds[HomeTourTarget.TAB_TOOLS] = it.boundsInRoot() }
                                else -> Modifier
                            }
                            NavigationRailItem(
                                selected = activeTab == tab,
                                onClick = { haptics.selection(); fabExpanded = false; activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(21.dp)) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = FolioTheme.colors.accent,
                                    selectedTextColor = FolioTheme.colors.accent,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = FolioTheme.colors.inkSecondary,
                                    unselectedTextColor = FolioTheme.colors.inkSecondary,
                                ),
                                modifier = railMod,
                            )
                        }
                    }
                    Box(modifier = Modifier.width(0.6.dp).fillMaxSize().background(FolioTheme.colors.hairline.copy(alpha = 0.55f)))
                    Box(modifier = Modifier.weight(1f)) { bodyContent(PaddingValues(0.dp)) }
                }
            } else {
                bodyContent(padding)
            }
        }

        // === SLEEK CONTEXTUAL BATCH MULTI-SELECT ACTION BAR ===
        AnimatedVisibility(
            visible = inSelectionMode,
            enter = fadeIn(tween(180)) + slideInVertically(FolioMotion.crispSpring()) { it },
            exit = fadeOut(tween(150)) + slideOutVertically(FolioMotion.crispSpring()) { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (isWideScreen) 20.dp else 76.dp),
        ) {
            val unlockedSelected = selectedDocs.filterNot { vaultLocks.containsKey(it.id) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(14.dp, RoundedCornerShape(20.dp), ambientColor = Color.Black.copy(alpha = 0.22f))
                    .clip(RoundedCornerShape(20.dp))
                    .background(FolioTheme.colors.surface)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BatchBarAction(
                    icon = Icons.Outlined.MergeType,
                    label = "Merge",
                    enabled = unlockedSelected.size >= 2,
                ) {
                    val toMerge = unlockedSelected
                    selectedDocIds = emptySet()
                    viewModel.mergeSelectedDocuments(toMerge) { merged -> onOpenDocument(merged.id, null) }
                }
                BatchBarAction(
                    icon = Icons.Outlined.Share,
                    label = "Share",
                    enabled = unlockedSelected.isNotEmpty(),
                ) {
                    val toShare = unlockedSelected
                    selectedDocIds = emptySet()
                    viewModel.shareMultipleDocuments(toShare)
                }
                BatchBarAction(
                    icon = Icons.Outlined.StarBorder,
                    label = "Star",
                    enabled = selectedDocs.isNotEmpty(),
                ) {
                    haptics.confirm()
                    viewModel.batchStarDocuments(selectedDocs)
                    selectedDocIds = emptySet()
                }
                BatchBarAction(
                    icon = Icons.Outlined.Lock,
                    label = "Lock",
                    enabled = unlockedSelected.isNotEmpty(),
                ) {
                    batchLockTargets = unlockedSelected
                    selectedDocIds = emptySet()
                }
                BatchBarAction(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Delete",
                    enabled = selectedDocIds.isNotEmpty(),
                    destructive = true,
                ) {
                    haptics.snap()
                    viewModel.batchMoveToTrash(selectedDocIds)
                    selectedDocIds = emptySet()
                }
            }
        }

        // === REFINED EXPANDING COMPACT SQUIRCLE '+' FAB SPEED-DIAL ===
        // Shown on Home & populated Files views (hidden on Tools, Folio AI, multi-select, and empty Files Folders state!)
        val showFloatingAddFab = !inSelectionMode && (activeTab == OfficeNavTab.HOME ||
            (activeTab == OfficeNavTab.FILES && !(librarySection == LibrarySection.FOLDERS && state.safEntries.isEmpty())))
        if (showFloatingAddFab) {
            // Soft dismissible backdrop when expanded
            AnimatedVisibility(
                visible = fabExpanded,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(160)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.30f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { fabExpanded = false },
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 20.dp, bottom = if (isWideScreen) 24.dp else 82.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn(tween(180)) + slideInVertically(FolioMotion.crispSpring()) { it / 2 } + scaleIn(FolioMotion.crispSpring(), initialScale = 0.88f),
                    exit = fadeOut(tween(140)) + slideOutVertically(FolioMotion.crispSpring()) { it / 2 } + scaleOut(FolioMotion.crispSpring(), targetScale = 0.90f),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FabSpeedDialAction(
                            label = "Open File",
                            icon = Icons.Outlined.FolderOpen,
                            onClick = {
                                fabExpanded = false
                                openAnyDocPicker.launch(Unit)
                            },
                        )
                        FabSpeedDialAction(
                            label = "Scan Document",
                            icon = FolioSymbols.ToolScan,
                            onClick = {
                                fabExpanded = false
                                onOpenScannerStudio(StudioModeTab.SCAN)
                            },
                        )
                        FabSpeedDialAction(
                            label = "Create New",
                            icon = FolioSymbols.ToolCreate,
                            onClick = {
                                fabExpanded = false
                                showCreateSheet = true
                            },
                        )
                    }
                }

                // Compact Squircle '+' Button (56x56dp, 18dp radius)
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords -> tourBounds[HomeTourTarget.FAB_OPEN] = coords.boundsInRoot() }
                        .size(56.dp)
                        .shadow(
                            elevation = 10.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = FolioTheme.colors.accent.copy(alpha = 0.35f),
                            spotColor = FolioTheme.colors.accent.copy(alpha = 0.35f),
                        )
                        .clip(RoundedCornerShape(18.dp))
                        .background(FolioTheme.colors.accent)
                        .folioBouncyClick(pressedScale = 0.90f, bounceOvershoot = 1.04f) {
                            haptics.snap()
                            fabExpanded = !fabExpanded
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = if (fabExpanded) "Close Menu" else "Open, Scan or Create",
                        tint = FolioTheme.colors.onAccent,
                        modifier = Modifier
                            .size(26.dp)
                            .graphicsLayer { rotationZ = fabRotation },
                    )
                }
            }
        }

        // === PIXEL-ACCURATE SHADOW-LIGHT SPOTLIGHT TOUR ===
        val showTour = forceShowTour || (state.prefsLoaded && prefs.hasCompletedIntro && !prefs.hasCompletedHomeTour)
        if (showTour && activeTab == OfficeNavTab.HOME) {
            HomeSpotlightTourOverlay(
                targets = tourBounds.toMap(),
                onFinish = {
                    forceShowTour = false
                    viewModel.completeHomeTour()
                },
            )
        }
    }

    if (state.isImporting) {
        FolioProgressDialog(title = "Preparing Document", message = state.importMessage.ifBlank { "Rendering visual fidelity..." })
    }

    // === GREETING TIME PICKER DIALOG (Accessed cleanly in Profile & Settings) ===
    if (showTimePickerDialog) {
        val tpState = rememberTimePickerState(initialHour = effectiveHour, initialMinute = effectiveMinute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            containerColor = FolioTheme.colors.surface,
            title = {
                Column {
                    Text("Greeting Clock", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                    Text("Adjust greeting for Morning, Afternoon, Evening, or Late Night (10 PM–5 AM)", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = tpState)
                }
            },
            confirmButton = {
                FolioTextButton(
                    text = "Set Time",
                    color = FolioTheme.colors.accent,
                    onClick = {
                        viewModel.setCustomGreetingTime(tpState.hour, tpState.minute)
                        showTimePickerDialog = false
                    },
                )
            },
            dismissButton = {
                FolioTextButton(
                    text = "Use Auto Clock",
                    color = FolioTheme.colors.inkSecondary,
                    onClick = {
                        viewModel.setCustomGreetingTime(-1, 0)
                        showTimePickerDialog = false
                    },
                )
            },
        )
    }

    if (showTermsDialog) {
        FolioTermsDialog(onDismiss = { showTermsDialog = false })
    }

    // === LOCK DOCUMENT WITH VAULT ENCRYPTION & OFFLINE RECOVERY SHEET ===
    val activeLockSingle = lockSetupTarget
    val activeLockBatch = batchLockTargets
    if (activeLockSingle != null || !activeLockBatch.isNullOrEmpty()) {
        val previewDoc = activeLockSingle ?: activeLockBatch!!.first().copy(
            title = "${activeLockBatch.size} Selected Documents",
        )
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { lockSetupTarget = null; batchLockTargets = null },
            sheetState = sheetState,
            containerColor = FolioTheme.colors.surface,
        ) {
            LockDocumentSheetContent(
                doc = previewDoc,
                onLockConfirmed = { pwd, hint, q, ans, bioEnabled ->
                    if (activeLockSingle != null) {
                        viewModel.lockDocument(activeLockSingle, pwd, hint, q, ans, bioEnabled) { created ->
                            createdRecoveryKeyBanner = activeLockSingle.title to created.oneTimeRecoveryKey
                        }
                    } else if (!activeLockBatch.isNullOrEmpty()) {
                        viewModel.lockBatchDocuments(activeLockBatch, pwd, hint, q, ans, bioEnabled) { label, key ->
                            createdRecoveryKeyBanner = label to key
                        }
                    }
                    lockSetupTarget = null
                    batchLockTargets = null
                },
                onDismiss = { lockSetupTarget = null; batchLockTargets = null },
            )
        }
    }

    // === ONE-TIME OFFLINE RECOVERY KEY CONFIRMATION DIALOG (FLAG_SECURE + EXTRA_IS_SENSITIVE COPY) ===
    createdRecoveryKeyBanner?.let { (docTitle, recoveryKey) ->
        RecoveryKeyCreatedDialog(
            documentTitle = docTitle,
            recoveryKey = recoveryKey,
            onDismiss = { createdRecoveryKeyBanner = null },
        )
    }

    // === UNLOCK DOCUMENT / OFFLINE RECOVERY DIALOG (Password, Biometrics, Recovery Key, Question, Reset) ===
    unlockChallengeTarget?.let { (doc, onGranted) ->
        val rec = vaultLocks[doc.id]
        if (rec != null) {
            UnlockDocumentDialog(
                doc = doc,
                lockRecord = rec,
                viewModel = viewModel,
                onUnlocked = { shouldRemoveLock ->
                    unlockChallengeTarget = null
                    if (shouldRemoveLock) {
                        viewModel.removeDocumentLock(doc)
                        onGranted()
                    } else {
                        // Decrypt into private tracked session cache before opening!
                        viewModel.openVaultSessionAndRun(doc) { onGranted() }
                    }
                },
                onResetVaultDocument = {
                    unlockChallengeTarget = null
                    viewModel.resetAndDeleteLockedDocument(doc.id)
                },
                onDismiss = { unlockChallengeTarget = null },
            )
        } else {
            unlockChallengeTarget = null
        }
    }

    // === PICK DOCUMENT FOR LIVE STUDIO TOOL SHEET ===
    pendingDocTool?.let { tool ->
        ModalBottomSheet(onDismissRequest = { pendingDocTool = null }, containerColor = FolioTheme.colors.surface) {
            FolioSheetHeader(title = tool.title, subtitle = tool.subtitle, onDismiss = { pendingDocTool = null })
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioPrimaryButton("Pick File from Device", icon = Icons.Outlined.FolderOpen, modifier = Modifier.fillMaxWidth(), onClick = { openAnyDocForTool.launch(Unit) })
                if (recents.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Choose from library", style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.inkSecondary)
                    recents.take(8).forEach { doc ->
                        val badge = detectFormatBadge(doc.title)
                        FolioSurfaceCard(
                            containerColor = FolioTheme.colors.surfaceSecondary,
                            onClick = {
                                pendingDocTool = null
                                launchDocumentTool(doc, tool.actionCode)
                            },
                        ) {
                            FolioActionRow(
                                title = doc.title,
                                subtitle = "${badge.label} · ${doc.pageCount.coerceAtLeast(1)} page(s)",
                                icon = if (vaultLocks.containsKey(doc.id)) Icons.Outlined.Lock else badge.icon,
                                iconTint = if (vaultLocks.containsKey(doc.id)) FolioTheme.colors.accent else badge.color,
                                showChevron = true,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // === CREATE NEW DOCUMENT SHEET (Triggered from '+' -> Create New) ===
    if (showCreateSheet) {
        val createSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = createSheetState,
            containerColor = FolioTheme.colors.surface,
        ) {
            FolioSheetHeader(title = "Create New", subtitle = "Choose a starting point", onDismiss = { showCreateSheet = false })
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val monoInk = if (isDarkNow) Color(0xFFF2F4F8) else Color(0xFF14161A)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTileCard(
                        tile = OfficeToolTile("Blank PDF", "Plain, Lined & Grid", Icons.AutoMirrored.Outlined.NoteAdd, FolioTheme.colors.accent) {
                            showCreateSheet = false
                            showBlankPdfDialog = true
                        },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    ToolTileCard(
                        tile = OfficeToolTile("Write Note", "Formatted text", Icons.Outlined.Edit, monoInk) {
                            showCreateSheet = false
                            showWriteDocDialog = true
                        },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTileCard(
                        tile = OfficeToolTile("Convert to PDF", "Images, Office, HTML", FolioSymbols.ToolCreate, monoInk) {
                            showCreateSheet = false
                            onOpenScannerStudio(StudioModeTab.CREATE)
                        },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    ToolTileCard(
                        tile = OfficeToolTile("Merge Files", "Combine PDFs & Img", FolioSymbols.ToolMerge, monoInk) {
                            showCreateSheet = false
                            onOpenMerge()
                        },
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // === 1-TAP NEW BLANK / LINED / GRID PDF DIALOG ===
    if (showBlankPdfDialog) {
        var docName by remember { mutableStateOf("Untitled Document") }
        var pageCount by remember { mutableIntStateOf(1) }
        var template by remember { mutableStateOf(PdfConversionAndCompressionEngine.BlankPageTemplate.PLAIN) }

        AlertDialog(
            onDismissRequest = { showBlankPdfDialog = false },
            containerColor = FolioTheme.colors.surface,
            title = { Text("New Blank PDF", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = docName,
                        onValueChange = { docName = it },
                        label = { Text("Document name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FolioSegmentedControl(
                        options = listOf(
                            PdfConversionAndCompressionEngine.BlankPageTemplate.PLAIN to "Blank",
                            PdfConversionAndCompressionEngine.BlankPageTemplate.RULED to "Lined",
                            PdfConversionAndCompressionEngine.BlankPageTemplate.GRID to "Grid",
                            PdfConversionAndCompressionEngine.BlankPageTemplate.DOT_GRID to "Dots",
                        ),
                        selected = template,
                        onSelect = { template = it },
                    )
                    FolioSegmentedControl(
                        options = listOf(1 to "1 Page", 3 to "3 Pages", 5 to "5 Pages", 10 to "10 Pages"),
                        selected = pageCount,
                        onSelect = { pageCount = it },
                    )
                }
            },
            confirmButton = {
                FolioPrimaryButton(
                    text = "Create & Open",
                    height = 42.dp,
                    onClick = {
                        showBlankPdfDialog = false
                        viewModel.createBlankDocument(docName, pageCount, template) { doc ->
                            onOpenDocument(doc.id, "ANNOTATE")
                        }
                    },
                )
            },
            dismissButton = {
                FolioTextButton("Cancel", onClick = { showBlankPdfDialog = false })
            },
        )
    }

    // === QUICK WRITE DOCUMENT COMPOSER DIALOG ===
    if (showWriteDocDialog) {
        var docTitle by remember { mutableStateOf("Meeting Notes") }
        var docBody by remember {
            mutableStateOf("# Meeting Notes\n\n## Agenda\n- Key discussion points\n- Action items & owners\n\n## Summary\nWrite your document text here...")
        }

        AlertDialog(
            onDismissRequest = { showWriteDocDialog = false },
            containerColor = FolioTheme.colors.surface,
            title = { Text("Write New Document", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = docTitle,
                        onValueChange = { docTitle = it },
                        label = { Text("Document title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = docBody,
                        onValueChange = { docBody = it },
                        label = { Text("Document content (# Headings & - Bullets)") },
                        minLines = 6,
                        maxLines = 11,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                FolioPrimaryButton(
                    text = "Create PDF",
                    height = 42.dp,
                    onClick = {
                        showWriteDocDialog = false
                        viewModel.createWrittenDocument(docTitle, docBody) { doc ->
                            onOpenDocument(doc.id, null)
                        }
                    },
                )
            },
            dismissButton = {
                FolioTextButton("Cancel", onClick = { showWriteDocDialog = false })
            },
        )
    }

    // === PROFILE, PHOTO, TIME PICKER, TERMS & SETTINGS SHEET ===
    if (showAccountSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showAccountSheet = false }, sheetState = sheetState, containerColor = FolioTheme.colors.surface) {
            AccountAndSettingsSheetBody(
                viewModel = viewModel,
                avatarBitmap = avatarBitmap,
                formattedClock = formattedClockBadge,
                onPickAvatar = {
                    pickProfileAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemoveAvatar = viewModel::removeProfileAvatar,
                onOpenTimePicker = { showTimePickerDialog = true },
                onOpenTerms = { showTermsDialog = true },
                onDismiss = { showAccountSheet = false },
                onReplayIntro = { showAccountSheet = false; onReplayIntro() },
                onReplayButtonTour = { showAccountSheet = false; activeTab = OfficeNavTab.HOME; forceShowTour = true },
            )
        }
    }

    // Document Overflow Sheet
    menuDocument?.let { doc ->
        val isLocked = vaultLocks.containsKey(doc.id)
        ModalBottomSheet(onDismissRequest = { menuDocument = null }, containerColor = FolioTheme.colors.surface) {
            FolioSheetHeader(title = doc.title, subtitle = "${doc.pageCount.coerceAtLeast(1)} pages · ${ReaderViewModel.formatSize(doc.fileSizeBytes)}", onDismiss = { menuDocument = null })
            FolioActionRow("Open Document", icon = Icons.Outlined.Description) {
                menuDocument = null
                requestAccessToDocument(doc) { onOpenDocument(doc.id, null) }
            }
            FolioHairlineDivider()
            FolioActionRow(
                title = if (doc.isStarred) "Remove Star" else "Star Document",
                icon = if (doc.isStarred) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                iconTint = if (doc.isStarred) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
            ) {
                menuDocument = null
                haptics.confirm()
                viewModel.toggleStar(doc)
            }
            FolioHairlineDivider()
            FolioActionRow("Share PDF", icon = Icons.Outlined.Share) {
                menuDocument = null
                requestAccessToDocument(doc) { viewModel.shareDocument(doc) }
            }
            FolioHairlineDivider()
            FolioActionRow("Save Copy to Device", subtitle = "Save to Downloads, Documents, or Drive", icon = Icons.Outlined.Save, iconTint = FolioTheme.colors.accent) {
                menuDocument = null
                requestAccessToDocument(doc) {
                    pendingSaveCopyDoc = doc
                    val suggested = doc.title.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { "Document" } + ".pdf"
                    saveDocumentCopyLauncher.launch(suggested)
                }
            }
            FolioHairlineDivider()
            if (isLocked) {
                FolioActionRow("Unlock & Remove Vault Lock", icon = Icons.Outlined.LockOpen, iconTint = FolioTheme.colors.accent) {
                    menuDocument = null
                    unlockChallengeTarget = doc to { viewModel.removeDocumentLock(doc) }
                }
            } else {
                FolioActionRow("Lock in Vault", subtitle = "AES-256 encryption · Recovery Key & Biometrics", icon = FolioSymbols.ToolVaultLock, iconTint = FolioTheme.colors.accent) {
                    menuDocument = null
                    lockSetupTarget = doc
                }
            }
            FolioHairlineDivider()
            FolioActionRow("Organize Pages", icon = Icons.Outlined.GridView) {
                menuDocument = null
                requestAccessToDocument(doc) { onOpenOrganizer(doc.id) }
            }
            FolioHairlineDivider()
            FolioActionRow("Add to Space", icon = Icons.Outlined.Workspaces) { menuDocument = null; addToSpaceDoc = doc }
            FolioHairlineDivider()
            FolioActionRow("Rename", icon = Icons.Outlined.Edit) { menuDocument = null; renameTarget = doc }
            FolioHairlineDivider()
            FolioActionRow("Move to Trash", icon = Icons.Outlined.DeleteOutline, destructive = true) { menuDocument = null; moveToTrashWithUndo(doc) }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    renameTarget?.let { doc ->
        var titleDraft by remember(doc) { mutableStateOf(doc.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = FolioTheme.colors.surface,
            title = { Text("Rename Document", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = { OutlinedTextField(value = titleDraft, onValueChange = { titleDraft = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { FolioTextButton(text = "Save", color = FolioTheme.colors.accent, onClick = { viewModel.renameDocument(doc.id, titleDraft); renameTarget = null }) },
            dismissButton = { FolioTextButton(text = "Cancel", onClick = { renameTarget = null }) },
        )
    }

    addToSpaceDoc?.let { doc ->
        ModalBottomSheet(onDismissRequest = { addToSpaceDoc = null }, containerColor = FolioTheme.colors.surface) {
            FolioSheetHeader(title = "Add to Space", subtitle = doc.title, onDismiss = { addToSpaceDoc = null })
            if (spaces.isEmpty()) {
                Column(modifier = Modifier.padding(20.dp)) {
                    FolioPrimaryButton("Create First Space", modifier = Modifier.fillMaxWidth(), onClick = { addToSpaceDoc = null; showCreateSpaceDialog = true })
                }
            } else {
                spaces.forEach { sp ->
                    FolioActionRow(title = sp.name, subtitle = "${sp.documentCount} files", icon = Icons.Outlined.Workspaces) {
                        viewModel.addDocumentToSpace(sp.id, doc.id)
                        addToSpaceDoc = null
                    }
                    FolioHairlineDivider()
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showCreateSpaceDialog) {
        var spName by remember { mutableStateOf("") }
        var spDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateSpaceDialog = false },
            containerColor = FolioTheme.colors.surface,
            title = { Text("Create Space", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = spName, onValueChange = { spName = it }, label = { Text("Space name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = spDesc, onValueChange = { spDesc = it }, label = { Text("Description (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { FolioTextButton(text = "Create", color = FolioTheme.colors.accent, onClick = { viewModel.createSpace(spName, spDesc); showCreateSpaceDialog = false }) },
            dismissButton = { FolioTextButton(text = "Cancel", onClick = { showCreateSpaceDialog = false }) },
        )
    }
}

@Composable
private fun FabSpeedDialAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = Color.Black.copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.14f),
            )
            .clip(RoundedCornerShape(16.dp))
            .background(FolioTheme.colors.surface)
            .folioBouncyClick(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = FolioTheme.colors.inkPrimary,
        )
    }
}

/**
 * Large 3:4 visual preview card for the "Continue Reading" shelf (only shown with >= 3 docs).
 */
@Composable
private fun ContinueReadingCard(
    doc: DocumentItem,
    isVaultLocked: Boolean,
    viewModel: WorkspaceViewModel,
    onClick: () -> Unit,
) {
    var thumb by remember(doc.id, doc.modifiedAt) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(doc.id, doc.modifiedAt) { mutableStateOf(false) }

    LaunchedEffect(doc.id, doc.modifiedAt) {
        val f = File(doc.filePath)
        if (f.exists() && !doc.isEncrypted && !isVaultLocked) {
            thumb = runCatching { viewModel.tileRenderer.renderThumbnail(f, doc.lastReadPage.coerceAtLeast(0), maxWidthPx = 260) }.getOrNull()
        }
        loaded = true
    }

    val badge = remember(doc.title) { detectFormatBadge(doc.title) }
    val progress = remember(doc.lastReadPage, doc.pageCount) {
        if (doc.pageCount <= 1) 0.12f
        else ((doc.lastReadPage + 1).toFloat() / doc.pageCount.toFloat()).coerceIn(0.08f, 1f)
    }

    FolioSurfaceCard(
        modifier = Modifier.width(124.dp),
        shape = RoundedCornerShape(14.dp),
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f) // Crisp 3:4 portrait preview
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (isVaultLocked) FolioTheme.colors.accentSubtle else Color.White),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumb
                if (bmp != null && !bmp.isRecycled && !isVaultLocked) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else if (!loaded && !isVaultLocked && !doc.isEncrypted) {
                    FolioSkeletonBox(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(9.dp))
                } else {
                    Icon(
                        imageVector = if (doc.isEncrypted || isVaultLocked) FolioSymbols.ToolVaultLock else badge.icon,
                        contentDescription = null,
                        tint = if (isVaultLocked) FolioTheme.colors.accent else badge.color,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = doc.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = FolioTheme.colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            // Thin reading progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(FolioTheme.colors.surfaceSecondary),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(FolioTheme.colors.accent),
                )
            }
        }
    }
}

@Composable
private fun BatchBarAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> FolioTheme.colors.inkTertiary.copy(alpha = 0.45f)
        destructive -> FolioTheme.colors.destructive
        else -> FolioTheme.colors.inkPrimary
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

/**
 * Swipeable Flagship List Card:
 * - Portrait 3:4 page thumbnail (54x72dp, 8dp radius, async shimmer skeleton)
 * - Long-press enters Library Batch Multi-Select mode
 * - Swipe Right -> Star/Pin (haptic + spring snap-back)
 * - Swipe Left -> Move to Trash (haptic + Undo snackbar)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableDocumentRowCard(
    doc: DocumentItem,
    isVaultLocked: Boolean,
    contentMatched: Boolean,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    viewModel: WorkspaceViewModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onToggleStar: () -> Unit,
    onMoveToTrash: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    if (selectionMode) {
        DocumentRowCard(
            doc = doc,
            isVaultLocked = isVaultLocked,
            contentMatched = contentMatched,
            isSelected = isSelected,
            selectionMode = true,
            viewModel = viewModel,
            onClick = onClick,
            onLongClick = onLongClick,
            onOpenMenu = onOpenMenu,
        )
        return
    }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onToggleStar()
                    false // Snap cleanly back after starring!
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onMoveToTrash()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        positionalThreshold = { it * 0.30f },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (dir) {
                    SwipeToDismissBoxValue.StartToEnd -> FolioTheme.colors.accent.copy(alpha = 0.16f)
                    SwipeToDismissBoxValue.EndToStart -> FolioTheme.colors.destructive.copy(alpha = 0.16f)
                    else -> Color.Transparent
                },
                label = "swipe_bg",
            )
            val icon = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> if (doc.isStarred) Icons.Outlined.StarBorder else Icons.Outlined.Star
                SwipeToDismissBoxValue.EndToStart -> Icons.Outlined.DeleteOutline
                else -> null
            }
            val tint = if (dir == SwipeToDismissBoxValue.StartToEnd) FolioTheme.colors.accent else FolioTheme.colors.destructive
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .padding(horizontal = 22.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                }
            }
        },
    ) {
        DocumentRowCard(
            doc = doc,
            isVaultLocked = isVaultLocked,
            contentMatched = contentMatched,
            isSelected = isSelected,
            selectionMode = false,
            viewModel = viewModel,
            onClick = onClick,
            onLongClick = onLongClick,
            onOpenMenu = onOpenMenu,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentRowCard(
    doc: DocumentItem,
    isVaultLocked: Boolean,
    contentMatched: Boolean,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    viewModel: WorkspaceViewModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var thumb by remember(doc.id, doc.modifiedAt) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(doc.id, doc.modifiedAt) { mutableStateOf(false) }

    LaunchedEffect(doc.id, doc.modifiedAt) {
        val f = File(doc.filePath)
        if (f.exists() && !doc.isEncrypted && !isVaultLocked) {
            thumb = runCatching { viewModel.tileRenderer.renderThumbnail(f, 0, maxWidthPx = 180) }.getOrNull()
        }
        loaded = true
    }

    val dateStr = remember(doc.lastOpenedAt) { SimpleDateFormat("MMM d", Locale.US).format(Date(doc.lastOpenedAt)) }
    val badge = remember(doc.title) { detectFormatBadge(doc.title) }

    FolioSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isSelected) Modifier.border(1.8.dp, FolioTheme.colors.accent, RoundedCornerShape(16.dp))
                else Modifier
            )
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(16.dp),
        containerColor = if (isSelected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) FolioTheme.colors.accent else Color.Transparent)
                        .border(1.5.dp, if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.inkTertiary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = FolioTheme.colors.onAccent, modifier = Modifier.size(14.dp))
                    }
                }
            }
            // Crisp 3:4 Portrait First-Page Preview (54x72dp, 8dp corners, zero harsh border)
            Box(
                modifier = Modifier
                    .width(54.dp)
                    .height(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isVaultLocked -> FolioTheme.colors.accentSubtle
                            thumb != null -> Color.White
                            else -> badge.color.copy(alpha = 0.12f)
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumb
                if (bmp != null && !bmp.isRecycled && !isVaultLocked) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else if (!loaded && !isVaultLocked && !doc.isEncrypted) {
                    FolioSkeletonBox(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(8.dp))
                } else {
                    Icon(
                        imageVector = if (doc.isEncrypted || isVaultLocked) FolioSymbols.ToolVaultLock else badge.icon,
                        contentDescription = null,
                        tint = if (isVaultLocked) FolioTheme.colors.accent else badge.color,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = FolioTheme.colors.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (doc.isStarred) {
                        Icon(Icons.Outlined.Star, contentDescription = "Starred", tint = FolioTheme.colors.accent, modifier = Modifier.size(13.dp))
                    }
                    if (isVaultLocked) {
                        Icon(FolioSymbols.ToolVaultLock, contentDescription = "Locked", tint = FolioTheme.colors.accent, modifier = Modifier.size(13.dp))
                    }
                    Text(
                        text = "${badge.label} · ${ReaderViewModel.formatSize(doc.fileSizeBytes)} · $dateStr",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = FolioTheme.colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (contentMatched) {
                    Text(
                        text = "Matched in document text",
                        style = MaterialTheme.typography.labelSmall,
                        color = FolioTheme.colors.accent,
                    )
                }
            }
            if (!selectionMode) {
                FolioIconButton(onClick = onOpenMenu, size = 48.dp) {
                    Icon(Icons.Outlined.MoreVert, "Options", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/**
 * Visual 2-Column Apple Files / Google Drive Grid Card with crisp 3:4 portrait first-page preview
 * and long-press multi-select support!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentGridCard(
    doc: DocumentItem,
    isVaultLocked: Boolean,
    contentMatched: Boolean,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    viewModel: WorkspaceViewModel,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var thumb by remember(doc.id, doc.modifiedAt) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(doc.id, doc.modifiedAt) { mutableStateOf(false) }

    LaunchedEffect(doc.id, doc.modifiedAt) {
        val f = File(doc.filePath)
        if (f.exists() && !doc.isEncrypted && !isVaultLocked) {
            thumb = runCatching { viewModel.tileRenderer.renderThumbnail(f, 0, maxWidthPx = 320) }.getOrNull()
        }
        loaded = true
    }

    val badge = remember(doc.title) { detectFormatBadge(doc.title) }

    FolioSurfaceCard(
        modifier = modifier
            .then(
                if (isSelected) Modifier.border(1.8.dp, FolioTheme.colors.accent, RoundedCornerShape(16.dp))
                else Modifier
            )
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(16.dp),
        containerColor = if (isSelected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f) // 3:4 portrait visual preview
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            isVaultLocked -> FolioTheme.colors.accentSubtle
                            thumb != null -> Color.White
                            else -> badge.color.copy(alpha = 0.12f)
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumb
                if (bmp != null && !bmp.isRecycled && !isVaultLocked) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = doc.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else if (!loaded && !isVaultLocked && !doc.isEncrypted) {
                    FolioSkeletonBox(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(10.dp))
                } else {
                    Icon(
                        imageVector = if (doc.isEncrypted || isVaultLocked) FolioSymbols.ToolVaultLock else badge.icon,
                        contentDescription = null,
                        tint = if (isVaultLocked) FolioTheme.colors.accent else badge.color,
                        modifier = Modifier.size(34.dp),
                    )
                }
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.surface.copy(alpha = 0.9f))
                            .border(1.5.dp, if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.inkTertiary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = FolioTheme.colors.onAccent, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium, fontSize = 14.5.sp),
                        color = FolioTheme.colors.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${badge.label} · ${ReaderViewModel.formatSize(doc.fileSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = FolioTheme.colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (contentMatched) {
                        Text("Matched in text", style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.accent)
                    }
                }
                if (!selectionMode) {
                    FolioIconButton(onClick = onOpenMenu, size = 38.dp) {
                        Icon(Icons.Outlined.MoreVert, "Options", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LateNightFocusCard(
    firstName: String?,
    isDarkNow: Boolean,
    onDimToNightMode: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "night_card")
    val twinkle by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart), label = "twinkle")
    val moonFloat by infinite.animateFloat(-3f, 3f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "moon_y")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF0A1B44), Color(0xFF123278), Color(0xFF1A46A8)),
                )
            ),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val stars = listOf(
                Triple(0.12f, 0.25f, 0.0f), Triple(0.38f, 0.18f, 0.3f), Triple(0.62f, 0.24f, 0.6f),
                Triple(0.84f, 0.20f, 0.15f), Triple(0.75f, 0.72f, 0.5f), Triple(0.92f, 0.56f, 0.8f),
            )
            stars.forEach { (sx, sy, off) ->
                val a = 0.22f + 0.72f * (0.5f + 0.5f * sin((twinkle + off) * 2f * PI.toFloat()))
                drawCircle(Color(0xFFE0F2FE).copy(alpha = a), 2.2f + 1.8f * a, Offset(w * sx, h * sy))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer { translationY = moonFloat }
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(FolioSymbols.NightCrescent, contentDescription = null, tint = Color(0xFFDBEAFE), modifier = Modifier.size(23.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (firstName != null) "Late-night focus, $firstName" else "Late-night studio focus",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Text(
                    text = "Calm dark chrome with true original document colors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBFDBFE),
                )
            }
            if (!isDarkNow) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .folioBouncyClick(onClick = onDimToNightMode)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("Night", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF0A1B44))
                }
            }
        }
    }
}

@Composable
private fun OfficeSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
) {
    val fill = if (FolioTheme.colors.isDark) FolioTheme.colors.surface else FolioTheme.colors.surfaceSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, null, tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = FolioTheme.colors.inkPrimary),
                cursorBrush = SolidColor(FolioTheme.colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            FolioIconButton(onClick = { onQueryChange("") }, size = 40.dp) {
                Icon(Icons.Outlined.Close, "Clear search", tint = FolioTheme.colors.inkSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Polished Translucent Bottom Navigation Bar:
 * - Zero heavy capsule pills; crisp custom-weight FolioSymbols icons, subtle active accent + spring lift
 */
@Composable
private fun OfficeBottomBar(
    activeTab: OfficeNavTab,
    onSelectTab: (OfficeNavTab) -> Unit,
    onReportBounds: (HomeTourTarget, Rect) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FolioTheme.colors.surface.copy(alpha = 0.94f))
            .navigationBarsPadding(),
    ) {
        FolioHairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OfficeNavTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val fg by animateColorAsState(
                    if (selected) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary,
                    FolioMotion.crispSpring(),
                    label = "nav_fg",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1.0f,
                    animationSpec = FolioMotion.crispSpring(),
                    label = "nav_scale",
                )
                val tourModifier = when (tab) {
                    OfficeNavTab.FOLIO_AI -> Modifier.onGloballyPositioned { onReportBounds(HomeTourTarget.TAB_AI, it.boundsInRoot()) }
                    OfficeNavTab.TOOLS -> Modifier.onGloballyPositioned { onReportBounds(HomeTourTarget.TAB_TOOLS, it.boundsInRoot()) }
                    else -> Modifier
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .then(tourModifier)
                        .clip(RoundedCornerShape(14.dp))
                        .folioBouncyClick(pressedScale = 0.92f, bounceOvershoot = 1.03f) { onSelectTab(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = fg,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Elevated Primary Quick-Action Bento Card for the Tools Hub:
 * - Zero pastel rainbow squares; crisp monochrome or restrained brand-accent icon well
 * - Generous whitespace & smooth 0.97 press-scale feedback
 */
@Composable
private fun ToolsPrimaryBentoCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    useAccentTint: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = FolioTheme.colors.isDark
    val wellBg = when {
        useAccentTint -> FolioTheme.colors.accentSubtle
        isDark -> Color(0xFF1D2028)
        else -> Color(0xFFF2F4F7)
    }
    val iconTint = when {
        useAccentTint -> FolioTheme.colors.accent
        isDark -> Color(0xFFF2F4F8)
        else -> Color(0xFF14161A)
    }

    FolioSurfaceCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(wellBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    ),
                    color = FolioTheme.colors.inkPrimary,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = FolioTheme.colors.inkSecondary,
                    maxLines = 2,
                )
            }
        }
    }
}

/**
 * Native Inset Grouped Studio Category (Apple Settings / iOS Files utility architecture):
 * - Cohesive monochrome outline iconography inside subtle tonal icon wells
 * - 58-60dp comfortable touch rows, ultra-fine 0.5dp (6% alpha) inset hairline dividers, trailing chevrons
 * - Zero text truncation across every row title and subtitle
 */
@Composable
private fun ToolsGroupedSection(
    header: String,
    items: List<StudioToolRow>,
) {
    val isDark = FolioTheme.colors.isDark
    val iconWellBg = if (isDark) Color(0xFF1D2028) else Color(0xFFF2F4F7)
    val iconMonoTint = if (isDark) Color(0xFFF2F4F8) else Color(0xFF14161A)
    val dividerColor = FolioTheme.colors.inkPrimary.copy(alpha = 0.06f)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = header,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.1.sp,
            ),
            color = FolioTheme.colors.inkSecondary,
            modifier = Modifier.padding(start = 6.dp),
        )

        FolioSurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                items.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .folioBouncyClick(pressedScale = 0.985f, onClick = row.onClick)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(iconWellBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = row.icon,
                                contentDescription = row.title,
                                tint = iconMonoTint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = FolioTheme.colors.inkPrimary,
                            )
                            Text(
                                text = row.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                ),
                                color = FolioTheme.colors.inkSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = FolioTheme.colors.inkTertiary.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (idx < items.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 68.dp)
                                .height(0.5.dp)
                                .background(dividerColor),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTileCard(
    tile: OfficeToolTile,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isDark = FolioTheme.colors.isDark
    val wellBg = if (tile.tint == FolioTheme.colors.accent) {
        FolioTheme.colors.accentSubtle
    } else if (isDark) {
        Color(0xFF1D2028)
    } else {
        Color(0xFFF2F4F7)
    }
    FolioSurfaceCard(modifier = modifier, onClick = tile.onClick) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 14.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 38.dp else 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(wellBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(tile.icon, tile.title, tint = tile.tint, modifier = Modifier.size(if (compact) 20.dp else 22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tile.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = FolioTheme.colors.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tile.subtitle, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun styleForExtension(ext: String): FormatBadgeStyle = when (ext.uppercase()) {
    "DOCX", "DOC", "RTF" -> FormatBadgeStyle("DOCX", Icons.AutoMirrored.Outlined.Article, Color(0xFF1A56DB))
    "XLSX", "XLS", "CSV" -> FormatBadgeStyle("XLSX", Icons.Outlined.TableChart, Color(0xFF15803D))
    "PPTX", "PPT" -> FormatBadgeStyle("PPTX", Icons.Outlined.Slideshow, Color(0xFFD9651E))
    "JPG", "JPEG", "PNG", "WEBP", "BMP" -> FormatBadgeStyle("IMG", Icons.Outlined.Image, Color(0xFF0E7490))
    "TXT", "MD", "HTML", "HTM" -> FormatBadgeStyle("TXT", Icons.AutoMirrored.Outlined.Article, Color(0xFF646975))
    else -> FormatBadgeStyle("PDF", Icons.Outlined.Description, Color(0xFFD93025))
}

private fun detectFormatBadge(title: String): FormatBadgeStyle = when {
    title.contains("(DOCX)", true) || title.contains("(DOC)", true) || title.contains("(RTF)", true) -> styleForExtension("DOCX")
    title.contains("(XLSX)", true) || title.contains("(XLS)", true) || title.contains("(CSV)", true) -> styleForExtension("XLSX")
    title.contains("(PPTX)", true) || title.contains("(PPT)", true) -> styleForExtension("PPTX")
    title.contains("(PNG)", true) || title.contains("(JPG)", true) || title.contains("(JPEG)", true) || title.contains("(WEBP)", true) -> styleForExtension("PNG")
    title.contains("(TXT)", true) || title.contains("(MD)", true) || title.contains("(HTML)", true) -> styleForExtension("TXT")
    else -> styleForExtension("PDF")
}

private fun computeTrashDaysLeft(deletedAt: Long?): Int {
    if (deletedAt == null) return 30
    val elapsedDays = ((System.currentTimeMillis() - deletedAt) / (24L * 60L * 60L * 1000L)).toInt()
    return (30 - elapsedDays).coerceIn(0, 30)
}

@Composable
private fun AccountAndSettingsSheetBody(
    viewModel: WorkspaceViewModel,
    avatarBitmap: Bitmap?,
    formattedClock: String,
    onPickAvatar: () -> Unit,
    onRemoveAvatar: () -> Unit,
    onOpenTimePicker: () -> Unit,
    onOpenTerms: () -> Unit,
    onDismiss: () -> Unit,
    onReplayIntro: () -> Unit,
    onReplayButtonTour: () -> Unit,
) {
    val context = LocalContext.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val savedSignatures by viewModel.savedSignatures.collectAsStateWithLifecycle()
    val vaultLocks by viewModel.vaultLocks.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    var fullName by remember(prefs.userFullName) { mutableStateOf(prefs.userFullName) }
    var email by remember(prefs.userEmail) { mutableStateOf(prefs.userEmail) }
    var phone by remember(prefs.userPhone) { mutableStateOf(prefs.userPhone) }
    var role by remember(prefs.userRole) { mutableStateOf(prefs.userRole) }
    var organization by remember(prefs.userOrganization) { mutableStateOf(prefs.userOrganization) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showSignaturesManager by remember { mutableStateOf(false) }

    val biometricSupported = remember(context) { isBiometricAvailable(context) }
    val allVaultBiometricsOn = remember(vaultLocks) {
        vaultLocks.isNotEmpty() && vaultLocks.values.all { it.biometricEnabled }
    }
    val initials = remember(prefs.userFullName) { extractInitials(prefs.userFullName) }

    Column(modifier = Modifier.fillMaxWidth()) {
        FolioSheetHeader(
            title = "Profile & Settings",
            subtitle = "Folio v2.3.0 · by Creatrix Technologies",
            onDismiss = onDismiss,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Profile Card
            item {
                FolioSurfaceCard(
                    containerColor = FolioTheme.colors.surfaceSecondary,
                    onClick = { showProfileEditor = !showProfileEditor },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(FolioTheme.colors.accent)
                                    .folioBouncyClick(onClick = onPickAvatar),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarBitmap != null) {
                                    Image(bitmap = avatarBitmap.asImageBitmap(), contentDescription = "Profile Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else if (initials.isNotEmpty()) {
                                    Text(initials, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = FolioTheme.colors.onAccent)
                                } else {
                                    Icon(Icons.Outlined.PersonOutline, null, tint = FolioTheme.colors.onAccent)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prefs.userFullName.ifBlank { "Set up your profile" }, style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    listOf(prefs.userEmail, prefs.userPhone, prefs.userRole).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Tap to edit profile details" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(if (showProfileEditor) Icons.Outlined.ExpandLess else Icons.Outlined.Edit, "Edit Profile", tint = FolioTheme.colors.accent, modifier = Modifier.size(19.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FolioSecondaryButton(
                                text = if (avatarBitmap != null) "Change Photo" else "Add Profile Photo",
                                icon = Icons.Outlined.AddAPhoto,
                                height = 40.dp,
                                modifier = Modifier.weight(1f),
                                onClick = onPickAvatar,
                            )
                            if (avatarBitmap != null) {
                                FolioTextButton("Remove", color = FolioTheme.colors.destructive, onClick = onRemoveAvatar)
                            }
                        }

                        AnimatedVisibility(visible = showProfileEditor) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FolioHairlineDivider()
                                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, leadingIcon = { Icon(Icons.Outlined.PersonOutline, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, leadingIcon = { Icon(Icons.Outlined.Email, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, leadingIcon = { Icon(Icons.Outlined.Phone, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role / Title") }, leadingIcon = { Icon(Icons.Outlined.Badge, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = organization, onValueChange = { organization = it }, label = { Text("Organization") }, leadingIcon = { Icon(Icons.Outlined.Business, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                FolioPrimaryButton(
                                    text = "Save Profile",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        viewModel.saveUserProfile(fullName, email, phone, role, organization)
                                        showProfileEditor = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // 2. Default Open Mode (Viewer / Ask / Editor)
            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Open Documents In", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                        FolioSegmentedControl(
                            options = listOf("VIEWER" to "Viewer", "ASK" to "Ask Each Time", "EDITOR" to "Editor"),
                            selected = prefs.defaultDocumentOpenMode,
                            onSelect = viewModel::setDefaultDocumentOpenMode,
                        )
                    }
                }
            }

            // 3. Appearance & Haptics
            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                        FolioSegmentedControl(
                            options = listOf("SYSTEM" to "Auto", "LIGHT" to "Light", "DARK" to "Dark", "AMOLED" to "Black"),
                            selected = prefs.appThemeMode,
                            onSelect = viewModel::setAppThemeMode,
                        )
                        Text(
                            text = "Documents always stay in their original colors.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FolioTheme.colors.inkSecondary,
                        )
                        FolioHairlineDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Vibration, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Haptic Feedback", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                    Text("Subtle tactile response on controls & saves", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                                }
                            }
                            Switch(checked = prefs.hapticsEnabled, onCheckedChange = viewModel::setHapticsEnabled)
                        }
                    }
                }
            }

            // 4. Saved Signatures Manager
            item {
                FolioSurfaceCard(
                    containerColor = FolioTheme.colors.surfaceSecondary,
                    onClick = { showSignaturesManager = !showSignaturesManager },
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Draw, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Saved Signatures", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    if (savedSignatures.isEmpty()) "No saved signatures yet" else "${savedSignatures.size} saved signature(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                )
                            }
                            Icon(if (showSignaturesManager) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = FolioTheme.colors.inkSecondary)
                        }
                        AnimatedVisibility(visible = showSignaturesManager) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FolioHairlineDivider()
                                if (savedSignatures.isEmpty()) {
                                    Text(
                                        "Create a signature inside any document using Edit → Sign.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FolioTheme.colors.inkSecondary,
                                    )
                                } else {
                                    savedSignatures.forEach { sig ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AsyncImage(
                                                model = File(sig.imagePath),
                                                contentDescription = sig.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .width(84.dp)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White),
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(sig.label, style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary, modifier = Modifier.weight(1f))
                                            FolioIconButton(onClick = { viewModel.deleteSavedSignature(sig) }, size = 36.dp) {
                                                Icon(Icons.Outlined.DeleteOutline, "Delete signature", tint = FolioTheme.colors.destructive, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Vault Security Settings
            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Shield, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Vault Security", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    "${vaultLocks.size} encrypted Vault file(s) · AES-256 + Keystore",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = FolioTheme.colors.inkSecondary,
                                )
                            }
                        }
                        if (biometricSupported && vaultLocks.isNotEmpty()) {
                            FolioHairlineDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric Vault Unlock", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                    Text("Allow fingerprint or face unlock across locked files", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                                }
                                Switch(
                                    checked = allVaultBiometricsOn,
                                    onCheckedChange = viewModel::setVaultBiometricForAll,
                                )
                            }
                        }
                        if (vaultLocks.isNotEmpty()) {
                            FolioSecondaryButton(
                                text = "Lock Active Vault Sessions",
                                icon = Icons.Outlined.Lock,
                                height = 40.dp,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = viewModel::wipeActiveVaultSessions,
                            )
                        }
                    }
                }
            }

            // 6. Storage & Cache Manager
            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Storage, null, tint = FolioTheme.colors.accent, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Storage & Cache", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    "Temporary cache: ${ReaderViewModel.formatSize(cacheSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = FolioTheme.colors.inkSecondary,
                                )
                            }
                            FolioSecondaryButton(
                                text = "Clear Cache",
                                icon = Icons.Outlined.CleaningServices,
                                height = 38.dp,
                                onClick = viewModel::clearAppCacheSafe,
                            )
                        }
                        Text(
                            text = "Clears page thumbnails and temporary files safely. Your documents and Vault files are never deleted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FolioTheme.colors.inkSecondary,
                        )
                    }
                }
            }

            // 7. Personalization, Tour & Legal
            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column {
                        FolioActionRow(
                            title = "Greeting Clock & Time Picker",
                            subtitle = "Active: $formattedClock",
                            icon = Icons.Outlined.AccessTime,
                            iconTint = FolioTheme.colors.accent,
                            showChevron = true,
                            onClick = onOpenTimePicker,
                        )
                        FolioHairlineDivider()
                        FolioActionRow(
                            title = "Replay Button Tour",
                            subtitle = "Highlight main Home controls",
                            icon = Icons.Outlined.Tour,
                            iconTint = FolioTheme.colors.accent,
                            showChevron = true,
                            onClick = onReplayButtonTour,
                        )
                        FolioHairlineDivider()
                        FolioActionRow(
                            title = "Replay Full Intro & Welcome",
                            subtitle = "Theme setup, name & glossy welcome",
                            icon = Icons.Outlined.PlayCircleOutline,
                            iconTint = FolioTheme.colors.accent,
                            showChevron = true,
                            onClick = onReplayIntro,
                        )
                        FolioHairlineDivider()
                        FolioActionRow(
                            title = "Terms & Privacy",
                            subtitle = "On-device privacy & Vault encryption",
                            icon = Icons.Outlined.Gavel,
                            iconTint = FolioTheme.colors.accent,
                            showChevron = true,
                            onClick = onOpenTerms,
                        )
                    }
                }
            }

            item {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("Folio Document Studio", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = FolioTheme.colors.inkPrimary)
                        Text("Creatrix Technologies · v2.3.0", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
