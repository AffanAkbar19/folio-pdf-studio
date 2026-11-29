package com.foliopdf.feature.reader

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.foliopdf.core.data.model.AutofillProfile
import com.foliopdf.core.data.model.BookmarkItem
import com.foliopdf.core.data.model.PageViewMode
import com.foliopdf.core.data.model.ReadingTheme
import com.foliopdf.core.data.model.ReflowFontFamily
import com.foliopdf.core.data.model.SavedSignature
import com.foliopdf.core.data.model.UserPreferences
import com.foliopdf.core.designsystem.components.FolioActionRow
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.tabular
import com.foliopdf.core.pdfengine.CompressionPreset
import com.foliopdf.core.pdfengine.CompressionResult
import com.foliopdf.core.pdfengine.DiffLineType
import com.foliopdf.core.pdfengine.DocumentDiffReport
import com.foliopdf.core.pdfengine.EncryptionPermissions
import com.foliopdf.core.pdfengine.PdfDocumentMetadata
import com.foliopdf.core.pdfengine.PdfFieldType
import com.foliopdf.core.pdfengine.PdfFormFieldInfo
import com.foliopdf.core.pdfengine.PdfOutlineNode
import com.foliopdf.core.pdfengine.PdfPageDimension
import com.foliopdf.core.pdfengine.PdfReflowPage
import com.foliopdf.core.pdfengine.PdfSignatureInfo
import com.foliopdf.core.pdfengine.PdfTileRenderer
import com.foliopdf.feature.editor.MeasurementScale
import com.foliopdf.feature.editor.StampPreset
import com.foliopdf.feature.reader.tts.ReadAloudState
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =========================================================================
// 1. DISPLAY, VIEWING MODES & EYE COMFORT SHEET
// =========================================================================

@Composable
fun DisplayComfortSheetContent(
    prefs: UserPreferences,
    isReflowMode: Boolean,
    isAutoScrolling: Boolean,
    onSetViewMode: (PageViewMode) -> Unit,
    onSetCoverPage: (Boolean) -> Unit,
    onSetAppThemeMode: (String) -> Unit,
    onSetReadingTheme: (ReadingTheme) -> Unit,
    onSetBrightness: (Float) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onToggleReflow: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onSetAutoScrollSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Reading & Display", subtitle = "Layout, theme & reading comfort", onDismiss = onDismiss)
        LazyColumn(
            modifier = Modifier.heightIn(max = 460.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text("Page Layout", style = MaterialTheme.typography.labelLarge, color = FolioTheme.colors.inkSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FolioSegmentedControl(
                    options = listOf(
                        PageViewMode.CONTINUOUS_VERTICAL to "Scroll",
                        PageViewMode.SINGLE_PAGE to "Single",
                        PageViewMode.HORIZONTAL_SWIPE to "Slide",
                        PageViewMode.TWO_PAGE_SPREAD to "2-Page",
                    ),
                    selected = prefs.pageViewMode,
                    onSelect = onSetViewMode,
                )
            }
            if (prefs.pageViewMode == PageViewMode.TWO_PAGE_SPREAD) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Cover Page Alone", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = prefs.twoPageCoverPage, onCheckedChange = onSetCoverPage)
                    }
                }
            }
            item {
                Text("App Theme", style = MaterialTheme.typography.labelLarge, color = FolioTheme.colors.inkSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                FolioSegmentedControl(
                    options = listOf("SYSTEM" to "Auto", "LIGHT" to "Light", "DARK" to "Dark", "AMOLED" to "Black"),
                    selected = prefs.appThemeMode,
                    onSelect = onSetAppThemeMode,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Documents always stay in their original colors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FolioTheme.colors.inkSecondary,
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reading View", style = MaterialTheme.typography.bodyLarge)
                        Text("Reflows text to fit your screen", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    }
                    Switch(checked = isReflowMode, onCheckedChange = { onToggleReflow() })
                }
            }
            item {
                val brightLabel = if (prefs.readerBrightness < 0f) "Auto" else "${(prefs.readerBrightness * 100).toInt()}%"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Brightness", style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FolioTabularPill(text = brightLabel)
                        if (prefs.readerBrightness >= 0f) {
                            TextButton(onClick = { onSetBrightness(-1f) }) { Text("Auto") }
                        }
                    }
                }
                Slider(
                    value = if (prefs.readerBrightness < 0f) 0.5f else prefs.readerBrightness,
                    onValueChange = onSetBrightness,
                    valueRange = 0.05f..1f,
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep Screen On", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = prefs.keepScreenOn, onCheckedChange = onSetKeepScreenOn)
                }
            }
            item {
                val speedLabel = when {
                    prefs.autoScrollSpeedPxPerSec <= 28f -> "0.5x · Gentle"
                    prefs.autoScrollSpeedPxPerSec <= 56f -> "1x · Comfortable"
                    prefs.autoScrollSpeedPxPerSec <= 88f -> "1.5x · Brisk"
                    prefs.autoScrollSpeedPxPerSec <= 125f -> "2x · Fast"
                    else -> "3x · Rapid"
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Scroll", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isAutoScrolling, onCheckedChange = { onToggleAutoScroll() })
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Scroll Pace", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                    Text(speedLabel, style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.accent)
                }
                Slider(
                    value = prefs.autoScrollSpeedPxPerSec.coerceIn(18f, 160f),
                    onValueChange = onSetAutoScrollSpeed,
                    valueRange = 18f..160f,
                )
            }
        }
    }
}

// =========================================================================
// 2. LIQUID / REFLOW READER VIEW
// =========================================================================

@Composable
fun LiquidReflowReaderView(
    reflowPages: List<PdfReflowPage>,
    prefs: UserPreferences,
    onUpdateTypography: (fontSize: Float, family: ReflowFontFamily, lineHeight: Float, letterSpacing: Float) -> Unit,
    onExitReflow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTypographyBar by remember { mutableStateOf(true) }
    val bgColor = when (prefs.readingTheme) {
        ReadingTheme.SEPIA -> Color(0xFFF6EFE0)
        ReadingTheme.DARK, ReadingTheme.SMART_INVERT -> Color(0xFF14161A)
        ReadingTheme.AMOLED -> Color(0xFF000000)
        ReadingTheme.LIGHT -> Color(0xFFFFFFFF)
    }
    val fgColor = when (prefs.readingTheme) {
        ReadingTheme.SEPIA -> Color(0xFF342A1E)
        ReadingTheme.DARK, ReadingTheme.AMOLED, ReadingTheme.SMART_INVERT -> Color(0xFFEAECEF)
        ReadingTheme.LIGHT -> Color(0xFF111315)
    }
    val fontFamily = when (prefs.reflowFontFamily) {
        ReflowFontFamily.SANS -> FontFamily.SansSerif
        ReflowFontFamily.SERIF -> FontFamily.Serif
        ReflowFontFamily.MONO -> FontFamily.Monospace
    }

    Column(modifier = modifier.fillMaxSize().background(bgColor)) {
        if (showTypographyBar) {
            FolioSurfaceCard(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Liquid Reflow Typography", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onExitReflow) { Text("Exit Reflow", color = FolioTheme.colors.accent) }
                    }
                    FolioSegmentedControl(
                        options = ReflowFontFamily.entries.map { it to it.label },
                        selected = prefs.reflowFontFamily,
                        onSelect = { onUpdateTypography(prefs.reflowFontSizeSp, it, prefs.reflowLineHeightMultiplier, prefs.reflowLetterSpacingSp) },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Size ${prefs.reflowFontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelSmall.tabular(), modifier = Modifier.width(68.dp))
                        Slider(
                            value = prefs.reflowFontSizeSp,
                            onValueChange = { onUpdateTypography(it, prefs.reflowFontFamily, prefs.reflowLineHeightMultiplier, prefs.reflowLetterSpacingSp) },
                            valueRange = 13f..28f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Line ${"%.2f".format(prefs.reflowLineHeightMultiplier)}x", style = MaterialTheme.typography.labelSmall.tabular(), modifier = Modifier.width(68.dp))
                        Slider(
                            value = prefs.reflowLineHeightMultiplier,
                            onValueChange = { onUpdateTypography(prefs.reflowFontSizeSp, prefs.reflowFontFamily, it, prefs.reflowLetterSpacingSp) },
                            valueRange = 1.15f..2.2f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Track ${"%.1f".format(prefs.reflowLetterSpacingSp)}", style = MaterialTheme.typography.labelSmall.tabular(), modifier = Modifier.width(68.dp))
                        Slider(
                            value = prefs.reflowLetterSpacingSp,
                            onValueChange = { onUpdateTypography(prefs.reflowFontSizeSp, prefs.reflowFontFamily, prefs.reflowLineHeightMultiplier, it) },
                            valueRange = -0.5f..2.5f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .clickable { showTypographyBar = !showTypographyBar }
                .padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (page in reflowPages) {
                item(key = "hdr_${page.pageIndex}") {
                    FolioTabularPill(text = "Page ${page.pageIndex + 1}")
                }
                if (page.blocks.isEmpty()) {
                    item(key = "empty_${page.pageIndex}") {
                        Text(
                            text = "No reflowable text detected on Page ${page.pageIndex + 1}. Run OCR to extract text from scanned pages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = fgColor.copy(alpha = 0.65f),
                        )
                    }
                } else {
                    itemsIndexed(page.blocks, key = { idx, _ -> "${page.pageIndex}_$idx" }) { _, block ->
                        Text(
                            text = block.text,
                            color = fgColor,
                            fontFamily = fontFamily,
                            fontWeight = if (block.isHeading) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = if (block.isHeading) (prefs.reflowFontSizeSp + 4f).sp else prefs.reflowFontSizeSp.sp,
                            lineHeight = (prefs.reflowFontSizeSp * prefs.reflowLineHeightMultiplier).sp,
                            letterSpacing = prefs.reflowLetterSpacingSp.sp,
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// 3. OUTLINE (TOC) & REORDERABLE BOOKMARKS SHEET
// =========================================================================

@Composable
fun OutlineAndBookmarksSheetContent(
    outline: List<PdfOutlineNode>,
    bookmarks: List<BookmarkItem>,
    currentPageIndex: Int,
    pageDimensions: List<PdfPageDimension> = emptyList(),
    activeFile: File? = null,
    password: String? = null,
    tileRenderer: PdfTileRenderer? = null,
    onJumpToPage: (Int) -> Unit,
    onAddBookmark: (Int, String) -> Unit,
    onEditBookmark: (BookmarkItem, String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onMoveBookmark: (Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(if (pageDimensions.isNotEmpty()) 0 else 1) } // 0 = Pages Grid, 1 = Contents, 2 = Bookmarks
    var newBookmarkTitle by remember { mutableStateOf("Page ${currentPageIndex + 1}") }
    var editingBookmark by remember { mutableStateOf<BookmarkItem?>(null) }
    var editTitleText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Pages & Navigation", subtitle = "Thumbnails, Contents & Bookmarks", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FolioSegmentedControl(
                options = listOf(
                    0 to "Pages (${pageDimensions.size})",
                    1 to "Contents (${outline.size})",
                    2 to "Bookmarks (${bookmarks.size})",
                ),
                selected = tab,
                onSelect = { tab = it },
            )

            if (tab == 0) {
                if (pageDimensions.isEmpty() || activeFile == null || tileRenderer == null) {
                    Text(
                        "No page thumbnails available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FolioTheme.colors.inkSecondary,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.heightIn(min = 200.dp, max = 420.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        gridItemsIndexed(pageDimensions, key = { idx, _ -> "grid_p_$idx" }) { idx, _ ->
                            val isCur = idx == currentPageIndex
                            var bmp by remember(activeFile.absolutePath, idx) { mutableStateOf<Bitmap?>(null) }
                            LaunchedEffect(activeFile.absolutePath, idx) {
                                bmp = tileRenderer.renderThumbnail(activeFile, idx, maxWidthPx = 220, password = password)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable { onJumpToPage(idx) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.74f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .border(
                                            width = if (isCur) 2.dp else 1.dp,
                                            color = if (isCur) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                            shape = RoundedCornerShape(8.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    bmp?.takeIf { !it.isRecycled }?.let { loaded ->
                                        Image(
                                            bitmap = loaded.asImageBitmap(),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } ?: Text("${idx + 1}", style = MaterialTheme.typography.labelMedium.tabular(), color = Color(0xFF6B7280))
                                }
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(
                                        fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = if (isCur) FolioTheme.colors.accent else FolioTheme.colors.inkSecondary,
                                )
                            }
                        }
                    }
                }
            } else if (tab == 1) {
                val flatOutline = remember(outline) { flattenOutline(outline, 0) }
                LazyColumn(modifier = Modifier.heightIn(min = 160.dp, max = 360.dp)) {
                    if (flatOutline.isEmpty()) {
                        item {
                            Text(
                                "This PDF does not embed a Table of Contents outline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FolioTheme.colors.inkSecondary,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        items(flatOutline) { (depth, node) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToPage(node.pageIndex) }
                                    .padding(start = (depth * 16).dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = node.title,
                                    style = if (depth == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                                    color = FolioTheme.colors.inkPrimary,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                FolioTabularPill(text = "${node.pageIndex + 1}")
                            }
                            FolioHairlineDivider()
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newBookmarkTitle,
                        onValueChange = { newBookmarkTitle = it },
                        label = { Text("Bookmark label for Page ${currentPageIndex + 1}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    FolioPrimaryButton(
                        text = "Add",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            onAddBookmark(currentPageIndex, newBookmarkTitle)
                            newBookmarkTitle = "Page ${currentPageIndex + 1}"
                        },
                    )
                }

                if (editingBookmark != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editTitleText,
                            onValueChange = { editTitleText = it },
                            label = { Text("Rename bookmark") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            onEditBookmark(editingBookmark!!, editTitleText)
                            editingBookmark = null
                        }) { Text("Save", color = FolioTheme.colors.accent) }
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(min = 140.dp, max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(bookmarks, key = { _, b -> b.id }) { idx, bm ->
                        FolioSurfaceCard(
                            containerColor = FolioTheme.colors.surfaceSecondary,
                            onClick = { onJumpToPage(bm.pageIndex) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = FolioTheme.colors.accent, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("Page ${bm.pageIndex + 1}", style = MaterialTheme.typography.labelSmall.tabular(), color = FolioTheme.colors.inkSecondary)
                                }
                                IconButton(enabled = idx > 0, onClick = { onMoveBookmark(idx, idx - 1) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(enabled = idx < bookmarks.lastIndex, onClick = { onMoveBookmark(idx, idx + 1) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { editingBookmark = bm; editTitleText = bm.title }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onDeleteBookmark(bm.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = FolioTheme.colors.destructive, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun flattenOutline(nodes: List<PdfOutlineNode>, depth: Int): List<Pair<Int, PdfOutlineNode>> {
    val result = mutableListOf<Pair<Int, PdfOutlineNode>>()
    for (n in nodes) {
        result.add(depth to n)
        if (n.children.isNotEmpty()) {
            result.addAll(flattenOutline(n.children, (depth + 1).coerceAtMost(4)))
        }
    }
    return result
}

// =========================================================================
// 4. READ ALOUD (TTS) CONTROLS SHEET
// =========================================================================

@Composable
fun ReadAloudSheetContent(
    ttsState: ReadAloudState,
    onStartFromCurrentPage: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onUpdateRate: (Float) -> Unit,
    onSelectVoice: (String) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Read Aloud", subtitle = "On-device neural & system Text-to-Speech", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!ttsState.isActive) {
                FolioPrimaryButton(
                    text = "Start Reading From Current Page",
                    icon = Icons.Outlined.PlayArrow,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onStartFromCurrentPage,
                )
            } else {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FolioTabularPill(
                            text = "Sentence ${ttsState.currentIndex + 1} / ${ttsState.sentences.size}",
                            highlighted = true,
                        )
                        Text(
                            text = ttsState.currentSentence?.text.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = FolioTheme.colors.inkPrimary,
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevSentence) { Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous") }
                    FolioPrimaryButton(
                        text = if (ttsState.isPlaying) "Pause" else "Resume",
                        icon = if (ttsState.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        onClick = onTogglePlayPause,
                    )
                    IconButton(onClick = onNextSentence) { Icon(Icons.Outlined.SkipNext, contentDescription = "Next") }
                    IconButton(onClick = onStop) { Icon(Icons.Outlined.Stop, contentDescription = "Stop", tint = FolioTheme.colors.destructive) }
                }
            }

            Text("Playback Speed: ${"%.2f".format(ttsState.speechRate)}×", style = MaterialTheme.typography.bodyMedium.tabular())
            Slider(value = ttsState.speechRate, onValueChange = onUpdateRate, valueRange = 0.5f..2.5f)

            if (ttsState.availableVoices.isNotEmpty()) {
                Text("Voice Selection", style = MaterialTheme.typography.titleSmall)
                LazyColumn(modifier = Modifier.heightIn(max = 160.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(ttsState.availableVoices.take(20)) { voice ->
                        val active = voice == ttsState.selectedVoiceName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) FolioTheme.colors.accentSubtle else Color.Transparent)
                                .clickable { onSelectVoice(voice) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(voice, style = MaterialTheme.typography.bodySmall, color = if (active) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary)
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 5. FILL & SIGN, INTERACTIVE ACROFORMS & CRYPTOGRAPHIC CERTIFICATES SHEET
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormsAndSignaturesSheetContent(
    formFields: List<PdfFormFieldInfo>,
    savedSignatures: List<SavedSignature>,
    autofillProfile: AutofillProfile,
    digitalSignatures: List<PdfSignatureInfo>,
    onSaveFormFields: (Map<String, String>) -> Unit,
    onResetForms: () -> Unit,
    onExportFormJson: () -> Unit,
    onImportFormJson: (Uri) -> Unit,
    onCreateSignature: (label: String, isInitials: Boolean, pngBytes: ByteArray) -> Unit,
    onDeleteSignature: (SavedSignature) -> Unit,
    onArmSignature: (SavedSignature) -> Unit,
    onArmAutofillText: (String) -> Unit,
    onSaveAutofillProfile: (AutofillProfile) -> Unit,
    onSignWithPkcs12: (certUri: Uri?, pwd: String, signer: String, reason: String, location: String, autoGenerate: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Fill & Sign, 1 = AcroForms, 2 = PKCS#12 Certs
    val importFormLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFormJson(uri)
    }
    var pickedCertUri by remember { mutableStateOf<Uri?>(null) }
    val pickCertLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pickedCertUri = uri
    }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Fill & Sign", subtitle = "Signatures, forms & certificates", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FolioSegmentedControl(
                options = listOf(0 to "Fill & Sign", 1 to "Forms (${formFields.size})", 2 to "Certificates"),
                selected = tab,
                onSelect = { tab = it },
            )

            when (tab) {
                0 -> {
                    var createMode by remember { mutableIntStateOf(0) } // 0 = Draw, 1 = Type, 2 = Image
                    var isInitials by remember { mutableStateOf(false) }
                    var typedText by remember { mutableStateOf(autofillProfile.fullName.ifBlank { "A. Reader" }) }
                    val drawnStrokes = remember { mutableStateListOf<List<Offset>>() }
                    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
                    var padSize by remember { mutableStateOf(IntSize(600, 220)) }
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val pickSigImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
                        if (uri != null) {
                            runCatching {
                                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                if (bytes != null && bytes.isNotEmpty()) {
                                    onCreateSignature(if (isInitials) "Image Initials" else "Image Signature", isInitials, bytes)
                                    onDismiss()
                                }
                            }
                        }
                    }

                    var profileName by remember(autofillProfile) { mutableStateOf(autofillProfile.fullName) }
                    var profileEmail by remember(autofillProfile) { mutableStateOf(autofillProfile.email) }
                    var profileTitle by remember(autofillProfile) { mutableStateOf(autofillProfile.title) }

                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (savedSignatures.isNotEmpty()) {
                            item { Text("Saved Signatures (Tap to Place on Page)", style = MaterialTheme.typography.titleSmall) }
                            items(savedSignatures, key = { it.id }) { sig ->
                                FolioSurfaceCard(
                                    containerColor = FolioTheme.colors.surfaceSecondary,
                                    onClick = { onArmSignature(sig); onDismiss() },
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        AsyncImage(
                                            model = File(sig.imagePath),
                                            contentDescription = sig.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.width(96.dp).height(38.dp).background(Color.White, RoundedCornerShape(6.dp)),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(sig.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { onDeleteSignature(sig) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = FolioTheme.colors.destructive, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text("Create New Signature / Initials", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FolioSegmentedControl(
                                options = listOf(0 to "Draw", 1 to "Type", 2 to "Image"),
                                selected = createMode,
                                onSelect = { createMode = it },
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FolioSegmentedControl(
                                options = listOf(false to "Full Signature", true to "Initials"),
                                selected = isInitials,
                                onSelect = { isInitials = it },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (createMode == 0) {
                                var showDrawDialog by remember { mutableStateOf(false) }
                                FolioPrimaryButton(
                                    text = "Open Signature Drawing Pad",
                                    icon = Icons.Outlined.Draw,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { showDrawDialog = true },
                                )
                                if (showDrawDialog) {
                                    androidx.compose.ui.window.Dialog(onDismissRequest = { showDrawDialog = false }) {
                                        FolioSurfaceCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                Text(
                                                    text = if (isInitials) "Draw Your Initials" else "Draw Your Signature",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = FolioTheme.colors.inkPrimary,
                                                )
                                                Text(
                                                    text = "Sign smoothly with finger or stylus inside the archival pad below.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = FolioTheme.colors.inkSecondary,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(190.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White)
                                                        .border(1.dp, FolioTheme.colors.hairline, RoundedCornerShape(10.dp))
                                                        .onSizeChanged { padSize = it }
                                                        .pointerInput(Unit) {
                                                            detectDragGestures(
                                                                onDragStart = { off -> activePoints = listOf(off) },
                                                                onDrag = { change, _ ->
                                                                    change.consume()
                                                                    activePoints = activePoints + change.position
                                                                },
                                                                onDragEnd = {
                                                                    if (activePoints.size >= 2) drawnStrokes.add(activePoints)
                                                                    activePoints = emptyList()
                                                                },
                                                            )
                                                        },
                                                ) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        val all = drawnStrokes + listOf(activePoints)
                                                        all.forEach { stroke ->
                                                            if (stroke.size >= 2) {
                                                                val p = Path().apply {
                                                                    moveTo(stroke.first().x, stroke.first().y)
                                                                    for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
                                                                }
                                                                drawPath(p, color = Color(0xFF111315), style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                                            }
                                                        }
                                                    }
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    FolioSecondaryButton(text = "Clear", onClick = { drawnStrokes.clear() }, modifier = Modifier.weight(1f))
                                                    FolioPrimaryButton(
                                                        text = "Save & Place",
                                                        icon = Icons.Outlined.Draw,
                                                        enabled = drawnStrokes.isNotEmpty(),
                                                        modifier = Modifier.weight(1f),
                                                        onClick = {
                                                            val png = renderStrokesToPng(drawnStrokes, padSize.width.coerceAtLeast(360), padSize.height.coerceAtLeast(160))
                                                            onCreateSignature(if (isInitials) "Initials" else "Handwritten Signature", isInitials, png)
                                                            drawnStrokes.clear()
                                                            showDrawDialog = false
                                                            onDismiss()
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (createMode == 1) {
                                OutlinedTextField(
                                    value = typedText,
                                    onValueChange = { typedText = it },
                                    label = { Text("Type stylized signature") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                FolioPrimaryButton(
                                    text = "Generate Stylized Signature",
                                    enabled = typedText.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        val png = renderTypedSignatureToPng(typedText)
                                        onCreateSignature(typedText, isInitials, png)
                                        onDismiss()
                                    },
                                )
                            } else if (createMode == 2) {
                                FolioPrimaryButton(
                                    text = "Import Signature Image",
                                    icon = Icons.Outlined.Image,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pickSigImageLauncher.launch("image/*") },
                                )
                            }
                        }

                        item {
                            FolioHairlineDivider()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Personal Autofill Stamps", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOfNotNull(
                                    profileName.takeIf { it.isNotBlank() },
                                    profileEmail.takeIf { it.isNotBlank() },
                                    profileTitle.takeIf { it.isNotBlank() },
                                    today,
                                ).forEach { value ->
                                    FolioTabularPill(
                                        text = value,
                                        highlighted = true,
                                        modifier = Modifier.clickable { onArmAutofillText(value); onDismiss() },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = profileName, onValueChange = { profileName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = profileEmail, onValueChange = { profileEmail = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = profileTitle, onValueChange = { profileTitle = it }, label = { Text("Title / Role") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            FolioSecondaryButton(
                                text = "Save Autofill Profile",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onSaveAutofillProfile(autofillProfile.copy(fullName = profileName, email = profileEmail, title = profileTitle))
                                },
                            )
                        }
                    }
                }

                1 -> {
                    val draftValues = remember(formFields) {
                        mutableStateMapOf<String, String>().apply {
                            formFields.forEach { put(it.fullyQualifiedName, it.value) }
                        }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FolioSecondaryButton(text = "Reset", icon = Icons.Outlined.RestartAlt, onClick = onResetForms, modifier = Modifier.weight(1f))
                                FolioSecondaryButton(text = "Export JSON", onClick = onExportFormJson, modifier = Modifier.weight(1f))
                                FolioSecondaryButton(text = "Import", onClick = { importFormLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f))
                            }
                        }
                        if (formFields.isEmpty()) {
                            item {
                                Text(
                                    "No fillable form fields detected in this PDF. Use Fill & Sign or Text to complete static forms.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FolioTheme.colors.inkSecondary,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        } else {
                            items(formFields, key = { it.fullyQualifiedName }) { field ->
                                val curVal = draftValues[field.fullyQualifiedName] ?: ""
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("${field.displayLabel} (Page ${field.pageIndex + 1})", style = MaterialTheme.typography.labelMedium.tabular())
                                        when (field.type) {
                                            PdfFieldType.CHECKBOX -> {
                                                val checked = curVal.equals("Yes", true) || curVal.equals("true", true)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Checkbox(checked = checked, enabled = !field.isReadOnly, onCheckedChange = { draftValues[field.fullyQualifiedName] = if (it) "Yes" else "Off" })
                                                    Text(if (checked) "Checked" else "Unchecked", style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            PdfFieldType.RADIO, PdfFieldType.DROPDOWN, PdfFieldType.LIST -> {
                                                field.options.forEach { opt ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().clickable(enabled = !field.isReadOnly) { draftValues[field.fullyQualifiedName] = opt },
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        RadioButton(selected = curVal == opt, onClick = { if (!field.isReadOnly) draftValues[field.fullyQualifiedName] = opt })
                                                        Text(opt, style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                            }
                                            else -> {
                                                OutlinedTextField(
                                                    value = curVal,
                                                    onValueChange = { if (!field.isReadOnly) draftValues[field.fullyQualifiedName] = it },
                                                    enabled = !field.isReadOnly,
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                FolioPrimaryButton(
                                    text = "Save Form Values",
                                    icon = Icons.Outlined.Save,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onSaveFormFields(draftValues.toMap()); onDismiss() },
                                )
                            }
                        }
                    }
                }

                2 -> {
                    var certPassword by remember { mutableStateOf("folio1234") }
                    var signerName by remember { mutableStateOf(autofillProfile.fullName.ifBlank { "Folio Signer" }) }
                    var reason by remember { mutableStateOf("Document Approved & Verified") }
                    var location by remember { mutableStateOf("Mobile Studio") }
                    var useSelfSigned by remember { mutableStateOf(true) }

                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text("Digital Signature Validity (${digitalSignatures.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        if (digitalSignatures.isEmpty()) {
                            item {
                                Text("No cryptographic digital signatures found in this document.", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                            }
                        } else {
                            items(digitalSignatures) { sig ->
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(
                                                imageVector = if (sig.isSignatureValid) Icons.Outlined.VerifiedUser else Icons.Outlined.WarningAmber,
                                                contentDescription = null,
                                                tint = if (sig.isSignatureValid) FolioTheme.colors.success else FolioTheme.colors.warning,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(sig.signerName, style = MaterialTheme.typography.titleSmall)
                                        }
                                        Text(sig.verificationNote, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                                        Text("Subject: ${sig.certSubject}", style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkTertiary)
                                        Text("Issuer: ${sig.certIssuer}", style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkTertiary)
                                    }
                                }
                            }
                        }
                        item {
                            FolioHairlineDivider()
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Sign with Digital Certificate", style = MaterialTheme.typography.titleSmall)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Generate local certificate automatically", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = useSelfSigned, onCheckedChange = { useSelfSigned = it })
                            }
                            if (!useSelfSigned) {
                                FolioSecondaryButton(
                                    text = if (pickedCertUri != null) "Certificate Selected" else "Choose .p12 or .pfx Certificate",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pickCertLauncher.launch(arrayOf("application/x-pkcs12", "*/*")) },
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = signerName, onValueChange = { signerName = it }, label = { Text("Signer Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = certPassword, onValueChange = { certPassword = it }, label = { Text("Certificate Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Signing Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(10.dp))
                            FolioPrimaryButton(
                                text = "Apply Cryptographic Signature",
                                icon = Icons.Outlined.VerifiedUser,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onSignWithPkcs12(pickedCertUri, certPassword, signerName, reason, location, useSelfSigned)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderStrokesToPng(strokes: List<List<Offset>>, width: Int, height: Int): ByteArray {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(17, 19, 21)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 6f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    for (stroke in strokes) {
        if (stroke.size < 2) continue
        val path = AndroidPath().apply {
            moveTo(stroke.first().x, stroke.first().y)
            for (i in 1 until stroke.size) lineTo(stroke[i].x, stroke[i].y)
        }
        canvas.drawPath(path, paint)
    }
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    bmp.recycle()
    return out.toByteArray()
}

private fun renderTypedSignatureToPng(text: String): ByteArray {
    val bmp = Bitmap.createBitmap(640, 180, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(17, 19, 21)
        typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        textSize = 72f
    }
    canvas.drawText(text, 28f, 118f, paint)
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    bmp.recycle()
    return out.toByteArray()
}

// =========================================================================
// 6. SECURITY, ENCRYPTION & METADATA SANITIZATION SHEET
// =========================================================================

@Composable
fun SecurityAndPropertiesSheetContent(
    metadata: PdfDocumentMetadata?,
    onEncrypt: (EncryptionPermissions) -> Unit,
    onUnlock: (String) -> Unit,
    onUpdateMetadata: (String, String, String, String) -> Unit,
    onSanitize: () -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Protect/Unlock, 1 = Properties & Sanitize

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Protect & Info", subtitle = "Encryption, file details & privacy", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FolioSegmentedControl(
                options = listOf(0 to "Encryption", 1 to "Properties & Privacy"),
                selected = tab,
                onSelect = { tab = it },
            )

            if (tab == 0) {
                var openPwd by remember { mutableStateOf("") }
                var ownerPwd by remember { mutableStateOf("") }
                var allowPrint by remember { mutableStateOf(true) }
                var allowCopy by remember { mutableStateOf(true) }
                var allowEdit by remember { mutableStateOf(false) }
                var unlockPwd by remember { mutableStateOf("") }

                LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Text("Protect with AES-256 Encryption", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = openPwd, onValueChange = { openPwd = it }, label = { Text("Document Open Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = ownerPwd, onValueChange = { ownerPwd = it }, label = { Text("Permissions / Owner Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow Printing", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = allowPrint, onCheckedChange = { allowPrint = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow Copying Text & Images", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = allowCopy, onCheckedChange = { allowCopy = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow Editing & Annotations", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = allowEdit, onCheckedChange = { allowEdit = it })
                        }
                        FolioPrimaryButton(
                            text = "Encrypt PDF (AES-256)",
                            icon = Icons.Outlined.Lock,
                            enabled = openPwd.isNotBlank() || ownerPwd.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onEncrypt(EncryptionPermissions(openPwd, ownerPwd, allowPrint, allowCopy, allowEdit))
                                onDismiss()
                            },
                        )
                    }
                    item {
                        FolioHairlineDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Unlock / Remove Password", style = MaterialTheme.typography.titleSmall)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = unlockPwd, onValueChange = { unlockPwd = it }, label = { Text("Current Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        FolioSecondaryButton(
                            text = "Save Unlocked Copy",
                            icon = Icons.Outlined.LockOpen,
                            enabled = unlockPwd.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onUnlock(unlockPwd); onDismiss() },
                        )
                    }
                }
            } else {
                var title by remember(metadata) { mutableStateOf(metadata?.title.orEmpty()) }
                var author by remember(metadata) { mutableStateOf(metadata?.author.orEmpty()) }
                var subject by remember(metadata) { mutableStateOf(metadata?.subject.orEmpty()) }
                var keywords by remember(metadata) { mutableStateOf(metadata?.keywords.orEmpty()) }
                var scrubMetadataEnabled by remember { mutableStateOf(false) }
                val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US) }

                LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    metadata?.let { m ->
                        val dimsMm = if (m.pageWidthPt > 0f && m.pageHeightPt > 0f) {
                            val wMm = (m.pageWidthPt * 25.4f / 72f).toInt()
                            val hMm = (m.pageHeightPt * 25.4f / 72f).toInt()
                            "$wMm × $hMm mm"
                        } else "Standard"
                        val createdStr = m.createdAtMs?.let { dateFmt.format(Date(it)) } ?: "Not recorded"
                        val modifiedStr = m.modifiedAtMs?.let { dateFmt.format(Date(it)) } ?: "Not recorded"
                        val encStr = if (m.isEncrypted) "AES-256 Protected" else "Not Encrypted"
                        item {
                            FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Document Properties", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                    PropertyDetailRow("File Size", ReaderViewModel.formatSize(m.fileSizeBytes))
                                    PropertyDetailRow("Pages", "${m.pageCount} (PDF ${m.pdfVersion})")
                                    PropertyDetailRow("Page Size", dimsMm)
                                    PropertyDetailRow("Created", createdStr)
                                    PropertyDetailRow("Modified", modifiedStr)
                                    PropertyDetailRow("Encryption", encStr)
                                }
                            }
                        }
                    }
                    item {
                        FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Remove Hidden Metadata", style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                        Text(
                                            "Strips author, software history, XMP & hidden actions before sharing.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FolioTheme.colors.inkSecondary,
                                        )
                                    }
                                    Switch(
                                        checked = scrubMetadataEnabled,
                                        onCheckedChange = { checked ->
                                            scrubMetadataEnabled = checked
                                            if (checked) {
                                                onSanitize()
                                                onDismiss()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Author") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(value = keywords, onValueChange = { keywords = it }, label = { Text("Keywords") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(10.dp))
                        FolioPrimaryButton(
                            text = "Save Properties",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onUpdateMetadata(title, author, subject, keywords); onDismiss() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PropertyDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
        Text(value, style = MaterialTheme.typography.labelMedium.tabular(), color = FolioTheme.colors.inkPrimary)
    }
}

// =========================================================================
// 7. CLEAN SAVE, EXPORT & SHARE SHEET (COMPACT PROGRESSIVE DISCLOSURE)
// =========================================================================

@Composable
fun ExportAndOptimizeSheetContent(
    lastCompression: CompressionResult?,
    onSaveCopyToDevice: () -> Unit,
    onSaveLockedToDevice: () -> Unit,
    onShareOriginal: () -> Unit,
    onShareLocked: () -> Unit,
    onShareCompressed: () -> Unit,
    onExportFormat: (String) -> Unit,
    onCompress: (CompressionPreset) -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit,
) {
    var activePanel by remember { mutableIntStateOf(0) } // 0 = none, 1 = Share options, 2 = Compress presets, 3 = Image format
    var lockEdits by remember { mutableStateOf(false) }
    var smallerSize by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        FolioSheetHeader(title = "Save, Export & Share", onDismiss = onDismiss)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. QUICK ACTIONS (Top Row of 3 Clean Tactile Buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickExportTile(
                    icon = Icons.Outlined.Save,
                    label = "Save Copy",
                    selected = false,
                    accentPrimary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (lockEdits) onSaveLockedToDevice() else onSaveCopyToDevice()
                        onDismiss()
                    },
                )
                QuickExportTile(
                    icon = Icons.Outlined.Share,
                    label = "Share",
                    selected = activePanel == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { activePanel = if (activePanel == 1) 0 else 1 },
                )
                QuickExportTile(
                    icon = Icons.Outlined.Compress,
                    label = "Compress",
                    selected = activePanel == 2,
                    modifier = Modifier.weight(1f),
                    onClick = { activePanel = if (activePanel == 2) 0 else 2 },
                )
            }

            // Compact inline Share Options ("Lock edits" / "Smaller file size")
            AnimatedVisibility(
                visible = activePanel == 1,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lock edits", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                Text("Make notes and markup permanent", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                            }
                            Switch(checked = lockEdits, onCheckedChange = { lockEdits = it; if (it) smallerSize = false })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Smaller file size", style = MaterialTheme.typography.bodyMedium, color = FolioTheme.colors.inkPrimary)
                                Text("Optimize before sending", style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary)
                            }
                            Switch(checked = smallerSize, onCheckedChange = { smallerSize = it; if (it) lockEdits = false })
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        FolioPrimaryButton(
                            text = "Share PDF",
                            icon = Icons.Outlined.Share,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                when {
                                    lockEdits -> onShareLocked()
                                    smallerSize -> onShareCompressed()
                                    else -> onShareOriginal()
                                }
                                onDismiss()
                            },
                        )
                    }
                }
            }

            // Compact inline Compression Presets
            AnimatedVisibility(
                visible = activePanel == 2,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CompressionPreset.entries.forEach { preset ->
                            FolioSurfaceCard(
                                containerColor = FolioTheme.colors.surfaceSecondary,
                                modifier = Modifier.weight(1f),
                                onClick = { onCompress(preset) },
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = preset.label.substringBefore(' '),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = FolioTheme.colors.inkPrimary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = "Optimize",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FolioTheme.colors.accent,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    lastCompression?.let { res ->
                        FolioSurfaceCard(containerColor = FolioTheme.colors.accentSubtle) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${ReaderViewModel.formatSize(res.originalBytes)} → ${ReaderViewModel.formatSize(res.compressedBytes)}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = FolioTheme.colors.inkPrimary,
                                )
                                FolioTabularPill(text = "Saved ${res.savedPercent}%", highlighted = true)
                            }
                        }
                    }
                }
            }

            // 2. EXPORT AS (Compact 2-Row Visual Icon Grid — Zero Cluttered Lists!)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "EXPORT AS",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold),
                    color = FolioTheme.colors.inkSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExportFormatGridTile(Icons.Outlined.Description, "Word", Modifier.weight(1f)) {
                        onExportFormat("DOCX"); onDismiss()
                    }
                    ExportFormatGridTile(Icons.Outlined.TableChart, "Excel", Modifier.weight(1f)) {
                        onExportFormat("XLSX"); onDismiss()
                    }
                    ExportFormatGridTile(Icons.Outlined.Slideshow, "Slides", Modifier.weight(1f)) {
                        onExportFormat("PPTX"); onDismiss()
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExportFormatGridTile(
                        icon = Icons.Outlined.Image,
                        label = "Images",
                        modifier = Modifier.weight(1f),
                        selected = activePanel == 3,
                    ) {
                        activePanel = if (activePanel == 3) 0 else 3
                    }
                    ExportFormatGridTile(Icons.Outlined.TextFields, "Text", Modifier.weight(1f)) {
                        onExportFormat("TXT"); onDismiss()
                    }
                    ExportFormatGridTile(Icons.Outlined.Print, "Print", Modifier.weight(1f)) {
                        onDismiss()
                        onPrint()
                    }
                }

                // Inline PNG / JPEG selector when Images tile is tapped
                AnimatedVisibility(
                    visible = activePanel == 3,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FolioSecondaryButton(
                            text = "Export as PNG",
                            icon = Icons.Outlined.Image,
                            modifier = Modifier.weight(1f),
                            onClick = { onExportFormat("PNG"); onDismiss() },
                        )
                        FolioSecondaryButton(
                            text = "Export as JPEG",
                            icon = Icons.Outlined.Image,
                            modifier = Modifier.weight(1f),
                            onClick = { onExportFormat("JPEG"); onDismiss() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickExportTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accentPrimary: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        accentPrimary -> FolioTheme.colors.accent
        selected -> FolioTheme.colors.accentSubtle
        else -> FolioTheme.colors.surfaceSecondary
    }
    val fg = when {
        accentPrimary -> FolioTheme.colors.onAccent
        selected -> FolioTheme.colors.accent
        else -> FolioTheme.colors.inkPrimary
    }
    FolioSurfaceCard(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = bg,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(21.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = fg,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ExportFormatGridTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (selected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary
    val fg = if (selected) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary
    FolioSurfaceCard(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = bg,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// =========================================================================
// 8. DOCUMENT COMPARISON DIFF VIEWER SHEET
// =========================================================================

@Composable
fun DocumentDiffSheetContent(
    report: DocumentDiffReport,
    onDismiss: () -> Unit,
) {
    var selectedPage by remember { mutableIntStateOf(0) }
    var showVisual by remember { mutableStateOf(true) }
    val pageDiff = report.pages.getOrNull(selectedPage)

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(
            title = "Document Comparison",
            subtitle = "${report.leftName} vs ${report.rightName}",
            onDismiss = onDismiss,
        )
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                report.pages.forEachIndexed { idx, p ->
                    val changed = p.addedCount > 0 || p.removedCount > 0 || p.visualDifferencePercent > 0.2f
                    FolioTabularPill(
                        text = "P.${idx + 1}" + if (changed) " *" else "",
                        highlighted = idx == selectedPage,
                        modifier = Modifier.clickable { selectedPage = idx },
                    )
                }
            }
            FolioSegmentedControl(
                options = listOf(true to "Visual Diff Overlay", false to "Text Diff"),
                selected = showVisual,
                onSelect = { showVisual = it },
            )

            if (pageDiff != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FolioTabularPill(text = "+${pageDiff.addedCount} added", highlighted = true)
                    FolioTabularPill(text = "-${pageDiff.removedCount} removed")
                    FolioTabularPill(text = "${"%.1f".format(pageDiff.visualDifferencePercent)}% visual delta")
                }

                val visualPath = pageDiff.visualDiffImagePath
                if (showVisual && visualPath != null) {
                    FolioSurfaceCard(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                        AsyncImage(
                            model = File(visualPath),
                            contentDescription = "Visual diff for page ${selectedPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().background(Color.White),
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(min = 180.dp, max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(pageDiff.diffLines) { line ->
                            val bg = when (line.type) {
                                DiffLineType.ADDED -> FolioTheme.colors.accentSubtle
                                DiffLineType.REMOVED -> FolioTheme.colors.destructiveSubtle
                                DiffLineType.UNCHANGED -> Color.Transparent
                            }
                            val prefix = when (line.type) {
                                DiffLineType.ADDED -> "+ "
                                DiffLineType.REMOVED -> "- "
                                DiffLineType.UNCHANGED -> "  "
                            }
                            Text(
                                text = prefix + line.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = FolioTheme.colors.inkPrimary,
                                modifier = Modifier.fillMaxWidth().background(bg, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 9. STAMP PICKER & MEASUREMENT SCALE CALIBRATION SHEETS
// =========================================================================

@Composable
fun StampPickerSheetContent(
    selectedPreset: StampPreset,
    authorName: String,
    onSelectPreset: (StampPreset) -> Unit,
    onPickCustomImageStamp: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Select Stamp", subtitle = "Tap on the page to apply", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StampPreset.entries.forEach { preset ->
                FolioSurfaceCard(
                    containerColor = if (preset == selectedPreset) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary,
                    onClick = { onSelectPreset(preset); onDismiss() },
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(preset.label, style = MaterialTheme.typography.titleSmall, color = Color(preset.colorArgb.toInt()))
                        if (preset == StampPreset.DYNAMIC_DATED) {
                            Text("Auto date/time", style = MaterialTheme.typography.labelSmall, color = FolioTheme.colors.inkSecondary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            FolioSecondaryButton(
                text = "Choose Custom Image Stamp",
                icon = Icons.Outlined.Image,
                modifier = Modifier.fillMaxWidth(),
                onClick = { onPickCustomImageStamp(); onDismiss() },
            )
        }
    }
}

@Composable
fun MeasurementCalibrationSheetContent(
    current: MeasurementScale,
    onSave: (MeasurementScale) -> Unit,
    onDismiss: () -> Unit,
) {
    var pageCm by remember { mutableStateOf(current.pageCm.toString()) }
    var realVal by remember { mutableStateOf(current.realWorldPerPageCm.toString()) }
    var unit by remember { mutableStateOf(current.unit) }
    val units = listOf("mm", "cm", "m", "in", "ft")

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(title = "Measurement Scale Calibration", subtitle = "e.g., 1 cm on page = 1 m real-world", onDismiss = onDismiss)
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = pageCm, onValueChange = { pageCm = it }, label = { Text("Page (cm)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = realVal, onValueChange = { realVal = it }, label = { Text("Real World") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            FolioSegmentedControl(
                options = units.map { it to it },
                selected = unit,
                onSelect = { unit = it },
            )
            FolioPrimaryButton(
                text = "Save Scale Ratio",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onSave(
                        MeasurementScale(
                            pageCm = pageCm.toFloatOrNull()?.coerceAtLeast(0.01f) ?: 1f,
                            realWorldPerPageCm = realVal.toFloatOrNull()?.coerceAtLeast(0.01f) ?: 1f,
                            unit = unit,
                        )
                    )
                    onDismiss()
                },
            )
        }
    }
}
