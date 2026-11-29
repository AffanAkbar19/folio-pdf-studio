package com.foliopdf.feature.scanner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.foliopdf.core.data.model.DocumentItem
import com.foliopdf.core.designsystem.components.FolioActionRow
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioProgressDialog
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSnackbarHost
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.rememberFolioHaptics
import com.foliopdf.core.pdfengine.PdfConversionAndCompressionEngine
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File

private object OpenAnyConvertibleDocumentContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

enum class StudioModeTab(val label: String) {
    SCAN("Scan"),
    CREATE("Create"),
    OCR("OCR"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerAndCreateScreen(
    initialTab: StudioModeTab = StudioModeTab.SCAN,
    onNavigateBack: () -> Unit,
    onDocumentCreated: (DocumentItem) -> Unit,
    viewModel: ScannerStudioViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = rememberFolioHaptics()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by rememberSaveable { mutableStateOf(initialTab) }
    var showCameraXView by remember { mutableStateOf(false) }
    var scanOutputName by rememberSaveable { mutableStateOf("Scanned_Document") }

    // Create PDF sub-states (saved across external file pickers!)
    var createTitle by rememberSaveable { mutableStateOf("Untitled Document") }
    var blankTemplate by rememberSaveable { mutableStateOf(PdfConversionAndCompressionEngine.BlankPageTemplate.PLAIN) }
    var blankPageCount by rememberSaveable { mutableIntStateOf(1) }
    var markdownContent by rememberSaveable { mutableStateOf("# Project Notes\n\nWrite clean Markdown or plain text here to typeset an archival PDF.\n\n- Crisp typography\n- Automatic pagination") }
    var htmlContent by rememberSaveable { mutableStateOf("<h1>Document Report</h1><p>Enter or paste HTML markup to convert into a clean paginated PDF.</p>") }
    var createSubTab by rememberSaveable { mutableIntStateOf(0) } // 0=Markdown, 1=HTML

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (granted) showCameraXView = true
    }

    // Google ML Kit Document Scanner Launcher
    val mlKitScannerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val result = GmsDocumentScanningResult.fromActivityResultIntent(res.data)
            val pdfUri = result?.pdf?.uri
            if (pdfUri != null) {
                viewModel.importMlKitScanPdf(pdfUri, runOcr = state.autoOcrOnSave, onSaved = onDocumentCreated)
            } else {
                result?.pages?.forEach { page ->
                    viewModel.addScannedUri(page.imageUri)
                }
            }
        }
    }

    val pickImagesForScan = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        uris.forEach { viewModel.addScannedUri(it) }
    }
    val pickImagesForCreate = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) viewModel.createFromImages(uris, createTitle, onDocumentCreated)
    }
    val pickOfficeFile = rememberLauncherForActivityResult(OpenAnyConvertibleDocumentContract) { uri: Uri? ->
        if (uri != null) viewModel.createFromOfficeFile(uri, onDocumentCreated)
    }
    val pickPdfForOcr = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.runOcrOnExistingPdfUri(uri, onDocumentCreated)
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
        snackbarHost = { FolioSnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = FolioTheme.colors.surface),
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Scan & Create", style = MaterialTheme.typography.titleLarge) },
                )
                FolioHairlineDivider()
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                FolioSegmentedControl(
                    options = StudioModeTab.entries.map { it to it.label },
                    selected = activeTab,
                    onSelect = { activeTab = it },
                )
            }

            when (activeTab) {
                StudioModeTab.SCAN -> {
                    item {
                        FolioSurfaceCard {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Document Scanner", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    "Auto-crops pages and enhances clarity.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                )
                                // Single confident primary CTA: automatically uses smart auto-crop scanner with built-in camera fallback
                                FolioPrimaryButton(
                                    text = if (showCameraXView) "Close Camera" else "Scan Document",
                                    icon = Icons.Outlined.DocumentScanner,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (showCameraXView) {
                                            showCameraXView = false
                                            return@FolioPrimaryButton
                                        }
                                        if (activity != null) {
                                            runCatching {
                                                val opts = GmsDocumentScannerOptions.Builder()
                                                    .setGalleryImportAllowed(true)
                                                    .setPageLimit(30)
                                                    .setResultFormats(
                                                        GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                                                        GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                                                    )
                                                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                                                    .build()
                                                GmsDocumentScanning.getClient(opts)
                                                    .getStartScanIntent(activity)
                                                    .addOnSuccessListener { intentSender ->
                                                        runCatching {
                                                            mlKitScannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                                        }.onFailure {
                                                            if (hasCameraPerm) showCameraXView = true
                                                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                                        }
                                                    }
                                                    .addOnFailureListener {
                                                        if (hasCameraPerm) showCameraXView = true
                                                        else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                                    }
                                            }.onFailure {
                                                if (hasCameraPerm) showCameraXView = true
                                                else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                        } else {
                                            if (hasCameraPerm) showCameraXView = true
                                            else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                )
                                FolioSecondaryButton(
                                    text = "Import from Photos",
                                    icon = Icons.Outlined.Image,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pickImagesForScan.launch("image/*") },
                                )
                            }
                        }
                    }

                    if (showCameraXView && hasCameraPerm) {
                        item {
                            BuiltInCameraCaptureCard(
                                onCaptured = { file ->
                                    haptics.confirm()
                                    viewModel.addCapturedScanFile(file)
                                },
                            )
                        }
                    }

                    item {
                        FolioSurfaceCard {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("Scan Filter", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                // Visual Filter Swatches — Zero Text Truncation!
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ScanFilterMode.entries.forEach { mode ->
                                        val selected = state.activeFilter == mode
                                        val swatchTop = when (mode) {
                                            ScanFilterMode.ORIGINAL -> Color(0xFF4F8CFF)
                                            ScanFilterMode.MAGIC_COLOR -> Color(0xFF1A56DB)
                                            ScanFilterMode.GRAYSCALE -> Color(0xFF8E93A0)
                                            ScanFilterMode.BLACK_WHITE -> Color(0xFF111318)
                                        }
                                        val swatchBg = when (mode) {
                                            ScanFilterMode.ORIGINAL -> Color(0xFFF6F7FA)
                                            ScanFilterMode.MAGIC_COLOR -> Color(0xFFFFFFFF)
                                            ScanFilterMode.GRAYSCALE -> Color(0xFFE5E7EB)
                                            ScanFilterMode.BLACK_WHITE -> Color(0xFFFFFFFF)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary)
                                                .border(
                                                    width = if (selected) 1.5.dp else 0.dp,
                                                    color = if (selected) FolioTheme.colors.accent else Color.Transparent,
                                                    shape = RoundedCornerShape(12.dp),
                                                )
                                                .clickable {
                                                    haptics.selection()
                                                    viewModel.applyFilterToAllScans(mode)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchBg)
                                                    .border(2.5.dp, swatchTop, CircleShape),
                                            )
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                ),
                                                color = if (selected) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Make text searchable", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                        Text("Find and copy text inside scans", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                                    }
                                    Switch(checked = state.autoOcrOnSave, onCheckedChange = viewModel::setAutoOcrOnSave)
                                }
                            }
                        }
                    }

                    if (state.scannedPages.isNotEmpty()) {
                        item {
                            FolioSurfaceCard {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("Scan Batch", style = MaterialTheme.typography.titleMedium)
                                        FolioTabularPill(text = "${state.scannedPages.size} page(s)", highlighted = true)
                                    }
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        itemsIndexed(state.scannedPages, key = { _, p -> p.id }) { idx, draft ->
                                            Box(
                                                modifier = Modifier
                                                    .width(96.dp)
                                                    .aspectRatio(0.72f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, FolioTheme.colors.hairline, RoundedCornerShape(8.dp)),
                                            ) {
                                                AsyncImage(
                                                    model = File(draft.processedPath),
                                                    contentDescription = "Scanned page ${idx + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(FolioTheme.colors.surface.copy(alpha = 0.9f))
                                                        .clickable { viewModel.removeScanPage(draft.id) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = scanOutputName,
                                        onValueChange = { scanOutputName = it },
                                        label = { Text("PDF document name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FolioPrimaryButton(
                                        text = if (state.autoOcrOnSave) "Save as Searchable PDF" else "Save Scan as PDF",
                                        icon = Icons.Outlined.Save,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.saveScannedBatchToPdf(scanOutputName, onDocumentCreated) },
                                    )
                                }
                            }
                        }
                    }
                }

                StudioModeTab.CREATE -> {
                    item {
                        FolioSurfaceCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("New Blank / Notebook PDF", style = MaterialTheme.typography.titleMedium, color = FolioTheme.colors.inkPrimary)
                                Text(
                                    "Create a clean A4 document immediately for writing, sketching, typing, or stamping.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                )
                                OutlinedTextField(
                                    value = createTitle,
                                    onValueChange = { createTitle = it },
                                    label = { Text("Document title") },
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
                                    selected = blankTemplate,
                                    onSelect = { blankTemplate = it },
                                )
                                FolioSegmentedControl(
                                    options = listOf(1 to "1 Page", 3 to "3 Pages", 5 to "5 Pages", 10 to "10 Pages"),
                                    selected = blankPageCount,
                                    onSelect = { blankPageCount = it },
                                )
                                FolioPrimaryButton(
                                    text = "Create ${blankTemplate.label} PDF",
                                    icon = Icons.AutoMirrored.Outlined.NoteAdd,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        viewModel.createBlankPdf(createTitle, blankPageCount, blankTemplate, onDocumentCreated)
                                    },
                                )
                            }
                        }
                    }

                    item {
                        FolioSurfaceCard {
                            FolioActionRow(
                                title = "Create PDF from Images",
                                subtitle = "Combine JPG, PNG, or WebP images into a clean PDF",
                                icon = Icons.Outlined.Image,
                                showChevron = true,
                                onClick = { pickImagesForCreate.launch("image/*") },
                            )
                            FolioHairlineDivider()
                            FolioActionRow(
                                title = "Convert Office Document to PDF",
                                subtitle = "Supports Word (.docx), Excel (.xlsx/.csv), PowerPoint (.pptx) & Text",
                                icon = Icons.Outlined.Description,
                                showChevron = true,
                                onClick = { pickOfficeFile.launch(Unit) },
                            )
                        }
                    }

                    item {
                        FolioSurfaceCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Compose & Convert", style = MaterialTheme.typography.titleMedium)
                                FolioSegmentedControl(
                                    options = listOf(0 to "Text / Markdown", 1 to "HTML Markup"),
                                    selected = createSubTab,
                                    onSelect = { createSubTab = it },
                                )
                                OutlinedTextField(
                                    value = createTitle,
                                    onValueChange = { createTitle = it },
                                    label = { Text("Document title") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (createSubTab == 0) {
                                    OutlinedTextField(
                                        value = markdownContent,
                                        onValueChange = { markdownContent = it },
                                        label = { Text("Markdown or plain text") },
                                        minLines = 6,
                                        maxLines = 12,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FolioPrimaryButton(
                                        text = "Generate PDF from Markdown",
                                        icon = Icons.AutoMirrored.Outlined.TextSnippet,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.createFromMarkdown(createTitle, markdownContent, onDocumentCreated) },
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = htmlContent,
                                        onValueChange = { htmlContent = it },
                                        label = { Text("HTML content") },
                                        minLines = 6,
                                        maxLines = 12,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FolioPrimaryButton(
                                        text = "Generate PDF from HTML",
                                        icon = Icons.Outlined.Code,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.createFromHtml(createTitle, htmlContent, onDocumentCreated) },
                                    )
                                }
                            }
                        }
                    }
                }

                StudioModeTab.OCR -> {
                    item {
                        FolioSurfaceCard {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Make Scanned PDFs Searchable", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Recognizes text inside scanned or image-only PDFs directly on your device so you can find and copy any word.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FolioTheme.colors.inkSecondary,
                                )
                                FolioPrimaryButton(
                                    text = "Select PDF to Make Searchable",
                                    icon = Icons.Outlined.TextFields,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pickPdfForOcr.launch(arrayOf("application/pdf")) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.isBusy) {
        FolioProgressDialog(
            title = state.busyTitle.ifBlank { "Working" },
            message = state.busyMessage,
            progress = state.progress,
        )
    }
}

@Composable
private fun BuiltInCameraCaptureCard(
    onCaptured: (File) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }

    FolioSurfaceCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(RoundedCornerShape(10.dp)),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener(
                            {
                                runCatching {
                                    val provider = future.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture,
                                    )
                                }
                            },
                            ContextCompat.getMainExecutor(ctx),
                        )
                        previewView
                    },
                )
            }
            FolioPrimaryButton(
                text = "Capture Page",
                icon = Icons.Outlined.CameraAlt,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val outFile = File(context.cacheDir, "camx_${System.nanoTime()}.jpg")
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    imageCapture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                onCaptured(outFile)
                            }

                            override fun onError(exception: ImageCaptureException) = Unit
                        },
                    )
                },
            )
        }
    }
}
