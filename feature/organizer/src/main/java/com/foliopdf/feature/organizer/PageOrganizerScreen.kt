package com.foliopdf.feature.organizer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.designsystem.components.FolioActionRow
import com.foliopdf.core.designsystem.components.FolioEmptyState
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioProgressDialog
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import com.foliopdf.core.designsystem.theme.tabular
import com.foliopdf.core.pdfengine.CropScope
import com.foliopdf.core.pdfengine.PdfRectF
import com.foliopdf.core.pdfengine.SplitMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageOrganizerScreen(
    documentId: String,
    password: String? = null,
    onNavigateBack: () -> Unit,
    onOpenDocument: (DocumentItem) -> Unit,
    viewModel: PageOrganizerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = rememberFolioHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var showInsertSheet by remember { mutableStateOf(false) }
    var showSplitSheet by remember { mutableStateOf(false) }
    var showCropSheet by remember { mutableStateOf(false) }

    val pickImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) viewModel.insertImageFromUri(uri)
    }
    val pickPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.insertPdfFromUri(uri)
    }

    LaunchedEffect(documentId) {
        viewModel.loadDocument(documentId, password)
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotices()
        }
    }

    Scaffold(
        containerColor = FolioTheme.colors.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = FolioTheme.colors.surface),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (state.selectedIndices.isNotEmpty()) "${state.selectedIndices.size} Selected" else "Organize Pages",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = FolioTheme.colors.inkPrimary,
                            )
                            Text(
                                text = "${state.documentTitle} · ${state.pages.size} pages",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = FolioTheme.colors.inkSecondary,
                                maxLines = 1,
                            )
                        }
                    },
                    actions = {
                        if (state.hasOrderChanges) {
                            TextButton(onClick = {
                                haptics.confirm()
                                viewModel.commitReorder()
                            }) {
                                Text("Save Order", color = FolioTheme.colors.accent)
                            }
                        } else if (state.selectedIndices.size == state.pages.size && state.pages.isNotEmpty()) {
                            TextButton(onClick = viewModel::clearSelection) {
                                Text("Clear", color = FolioTheme.colors.inkSecondary)
                            }
                        } else {
                            TextButton(onClick = viewModel::selectAll) {
                                Text("Select All", color = FolioTheme.colors.accent)
                            }
                        }
                    },
                )
                FolioHairlineDivider()
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FolioTheme.colors.surface)
                    .navigationBarsPadding(),
            ) {
                FolioHairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    OrganizerToolButton(Icons.Outlined.Add, "Insert", true) { showInsertSheet = true }
                    OrganizerToolButton(Icons.Outlined.RotateLeft, "Left", state.selectedIndices.isNotEmpty()) {
                        haptics.selection(); viewModel.rotateSelected(-90)
                    }
                    OrganizerToolButton(Icons.Outlined.RotateRight, "Right", state.selectedIndices.isNotEmpty()) {
                        haptics.selection(); viewModel.rotateSelected(90)
                    }
                    OrganizerToolButton(Icons.Outlined.ContentCopy, "Duplicate", state.selectedIndices.isNotEmpty()) {
                        haptics.selection(); viewModel.duplicateSelected()
                    }
                    OrganizerToolButton(Icons.Outlined.Crop, "Crop", true) { showCropSheet = true }
                    OrganizerToolButton(Icons.Outlined.CallSplit, "Split", true) { showSplitSheet = true }
                    OrganizerToolButton(Icons.Outlined.Output, "Extract", state.selectedIndices.isNotEmpty()) {
                        viewModel.extractSelectedToNewPdf(onOpenDocument)
                    }
                    OrganizerToolButton(
                        Icons.Outlined.DeleteOutline,
                        "Delete",
                        state.selectedIndices.isNotEmpty() && state.selectedIndices.size < state.pages.size,
                        destructive = true,
                    ) {
                        haptics.snap(); viewModel.deleteSelected()
                    }
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 112.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(state.pages, key = { idx, p -> "${p.originalIndex}_$idx" }) { index, page ->
                val isSelected = index in state.selectedIndices
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                shape = RoundedCornerShape(10.dp),
                            )
                            .clickable {
                                haptics.selection()
                                viewModel.toggleSelection(index)
                            },
                    ) {
                        if (page.thumbnail != null && !page.thumbnail.isRecycled) {
                            Image(
                                bitmap = page.thumbnail.asImageBitmap(),
                                contentDescription = "Page ${page.displayNumber}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.surface.copy(alpha = 0.85f))
                                .border(1.dp, if (isSelected) FolioTheme.colors.accent else FolioTheme.colors.hairline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(Icons.Outlined.Check, contentDescription = null, tint = FolioTheme.colors.onAccent, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = { haptics.reorder(); viewModel.movePage(index, index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Move Earlier", modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "${page.displayNumber}",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = FolioTheme.colors.inkSecondary,
                        )
                        IconButton(
                            onClick = { haptics.reorder(); viewModel.movePage(index, index + 1) },
                            enabled = index < state.pages.lastIndex,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Move Later", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    if (state.isBusy) {
        FolioProgressDialog(title = "Processing PDF", message = state.busyMessage)
    }

    if (showInsertSheet) {
        ModalBottomSheet(onDismissRequest = { showInsertSheet = false }, containerColor = FolioTheme.colors.surface) {
            FolioSheetHeader(title = "Insert Pages", onDismiss = { showInsertSheet = false })
            FolioActionRow(
                title = "Insert Blank A4 Page",
                subtitle = "Adds an empty archival sheet after the selected page",
                icon = Icons.Outlined.NoteAdd,
                onClick = { showInsertSheet = false; viewModel.insertBlankPage() },
            )
            FolioHairlineDivider()
            FolioActionRow(
                title = "Insert From Image",
                subtitle = "Import a photo or diagram as a new PDF page",
                icon = Icons.Outlined.Image,
                onClick = { showInsertSheet = false; pickImageLauncher.launch("image/*") },
            )
            FolioHairlineDivider()
            FolioActionRow(
                title = "Insert From Another PDF",
                subtitle = "Append all pages from another PDF document",
                icon = Icons.Outlined.Description,
                onClick = { showInsertSheet = false; pickPdfLauncher.launch(arrayOf("application/pdf")) },
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSplitSheet) {
        SplitPdfSheet(
            totalPages = state.pages.size,
            onDismiss = { showSplitSheet = false },
            onSplit = { mode, range, fixed, maxMb ->
                showSplitSheet = false
                viewModel.splitDocument(mode, range, fixed, maxMb)
            },
        )
    }

    if (showCropSheet) {
        CropPagesSheet(
            onDismiss = { showCropSheet = false },
            onAutoDetect = { onReady -> viewModel.autoDetectMargins(onReady) },
            onApplyCrop = { rect, scope ->
                showCropSheet = false
                viewModel.applyCrop(rect, scope)
            },
        )
    }
}

@Composable
private fun OrganizerToolButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> FolioTheme.colors.inkTertiary
        destructive -> FolioTheme.colors.destructive
        else -> FolioTheme.colors.inkPrimary
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitPdfSheet(
    totalPages: Int,
    onDismiss: () -> Unit,
    onSplit: (SplitMode, String, Int, Float) -> Unit,
) {
    var mode by remember { mutableStateOf(SplitMode.BY_RANGE) }
    var rangeText by remember { mutableStateOf("1-${(totalPages / 2).coerceAtLeast(1)}, ${((totalPages / 2) + 1).coerceAtMost(totalPages.coerceAtLeast(1))}-${totalPages.coerceAtLeast(1)}") }
    var fixedPages by remember { mutableIntStateOf(2) }
    var maxSizeMb by remember { mutableFloatStateOf(5f) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FolioTheme.colors.surface) {
        FolioSheetHeader(title = "Split Document", subtitle = "$totalPages pages total", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FolioSegmentedControl(
                options = SplitMode.entries.map { it to it.label },
                selected = mode,
                onSelect = { mode = it },
            )
            when (mode) {
                SplitMode.BY_RANGE -> {
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        label = { Text("Page ranges (e.g. 1-3, 4-6)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                SplitMode.FIXED_PAGE_COUNT -> {
                    Text("Pages per split file: $fixedPages", style = MaterialTheme.typography.bodyMedium.tabular())
                    Slider(
                        value = fixedPages.toFloat(),
                        onValueChange = { fixedPages = it.toInt().coerceAtLeast(1) },
                        valueRange = 1f..totalPages.coerceAtLeast(2).toFloat(),
                    )
                }
                SplitMode.MAX_FILE_SIZE_MB -> {
                    Text("Max target size: ${"%.1f".format(maxSizeMb)} MB", style = MaterialTheme.typography.bodyMedium.tabular())
                    Slider(
                        value = maxSizeMb,
                        onValueChange = { maxSizeMb = it },
                        valueRange = 0.5f..25f,
                    )
                }
            }
            FolioPrimaryButton(
                text = "Split PDF",
                icon = Icons.Outlined.CallSplit,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSplit(mode, rangeText, fixedPages, maxSizeMb) },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CropPagesSheet(
    onDismiss: () -> Unit,
    onAutoDetect: ((PdfRectF) -> Unit) -> Unit,
    onApplyCrop: (PdfRectF, CropScope) -> Unit,
) {
    var left by remember { mutableFloatStateOf(0.05f) }
    var top by remember { mutableFloatStateOf(0.05f) }
    var right by remember { mutableFloatStateOf(0.95f) }
    var bottom by remember { mutableFloatStateOf(0.95f) }
    var scope by remember { mutableStateOf(CropScope.CURRENT_PAGE) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = FolioTheme.colors.surface) {
        FolioSheetHeader(title = "Crop Pages", subtitle = "Adjust crop box or auto-trim white margins", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FolioSecondaryButton(
                text = "Auto-Detect White Margins",
                icon = Icons.Outlined.AutoFixHigh,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onAutoDetect { detected ->
                        left = detected.left
                        top = detected.top
                        right = detected.right
                        bottom = detected.bottom
                    }
                },
            )
            FolioSegmentedControl(
                options = CropScope.entries.map { it to it.label },
                selected = scope,
                onSelect = { scope = it },
            )
            Text("Left margin: ${(left * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.tabular())
            Slider(value = left, onValueChange = { left = it.coerceAtMost(right - 0.15f) }, valueRange = 0f..0.45f)
            Text("Top margin: ${(top * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.tabular())
            Slider(value = top, onValueChange = { top = it.coerceAtMost(bottom - 0.15f) }, valueRange = 0f..0.45f)
            Text("Right edge: ${(right * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.tabular())
            Slider(value = right, onValueChange = { right = it.coerceAtLeast(left + 0.15f) }, valueRange = 0.55f..1f)
            Text("Bottom edge: ${(bottom * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.tabular())
            Slider(value = bottom, onValueChange = { bottom = it.coerceAtLeast(top + 0.15f) }, valueRange = 0.55f..1f)

            FolioPrimaryButton(
                text = "Apply Crop",
                icon = Icons.Outlined.Crop,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onApplyCrop(PdfRectF(left, top, right, bottom), scope) },
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MergeDocumentsScreen(
    onNavigateBack: () -> Unit,
    onMergedDocumentReady: (DocumentItem) -> Unit,
    viewModel: PageOrganizerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val queue = remember { mutableStateListOf<Triple<Uri, String, Boolean>>() }
    var outputTitle by remember { mutableStateOf("Combined_Document") }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearNotices()
        }
    }

    val pickPdfs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEachIndexed { idx, uri ->
            queue.add(Triple(uri, uri.lastPathSegment?.substringAfterLast('/') ?: "PDF ${queue.size + idx + 1}", false))
        }
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        uris.forEachIndexed { idx, uri ->
            queue.add(Triple(uri, "Image ${queue.size + idx + 1}", true))
        }
    }

    Scaffold(
        containerColor = FolioTheme.colors.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = FolioTheme.colors.surface),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Combine PDFs & Images", style = MaterialTheme.typography.titleLarge) },
                )
                FolioHairlineDivider()
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FolioTheme.colors.surface)
                    .navigationBarsPadding()
                    .padding(16.dp),
            ) {
                OutlinedTextField(
                    value = outputTitle,
                    onValueChange = { outputTitle = it },
                    label = { Text("Output filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                FolioPrimaryButton(
                    text = "Combine ${queue.size} File(s)",
                    icon = Icons.Outlined.MergeType,
                    enabled = queue.size >= 2 && !state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { viewModel.mergeDocuments(queue.toList(), outputTitle, onMergedDocumentReady) },
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FolioSecondaryButton(
                    text = "Add PDFs",
                    icon = Icons.Outlined.Description,
                    modifier = Modifier.weight(1f),
                    onClick = { pickPdfs.launch(arrayOf("application/pdf")) },
                )
                FolioSecondaryButton(
                    text = "Add Images",
                    icon = Icons.Outlined.Image,
                    modifier = Modifier.weight(1f),
                    onClick = { pickImages.launch("image/*") },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (queue.isEmpty()) {
                FolioEmptyState(
                    icon = Icons.Outlined.MergeType,
                    title = "Select files to combine",
                    subtitle = "Add two or more PDFs or images, reorder them below, and merge into a single archival PDF.",
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(queue) { index, item ->
                        FolioSurfaceCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FolioTabularPill(text = "${index + 1}")
                                Spacer(modifier = Modifier.width(12.dp))
                                Icon(
                                    imageVector = if (item.third) Icons.Outlined.Image else Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = FolioTheme.colors.inkSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = item.second,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FolioTheme.colors.inkPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                )
                                IconButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val moved = queue.removeAt(index)
                                        queue.add(index - 1, moved)
                                    },
                                ) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    enabled = index < queue.lastIndex,
                                    onClick = {
                                        val moved = queue.removeAt(index)
                                        queue.add(index + 1, moved)
                                    },
                                ) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { queue.removeAt(index) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = FolioTheme.colors.destructive, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.isBusy) {
        FolioProgressDialog(title = "Combining Files", message = state.busyMessage)
    }
}
