package com.foliopdf.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Approval
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Hexagon
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SquareFoot
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.designsystem.components.FolioHairlineDivider
import com.foliopdf.core.designsystem.components.FolioPrimaryButton
import com.foliopdf.core.designsystem.components.FolioSecondaryButton
import com.foliopdf.core.designsystem.components.FolioSegmentedControl
import com.foliopdf.core.designsystem.components.FolioSheetHeader
import com.foliopdf.core.designsystem.components.FolioSurfaceCard
import com.foliopdf.core.designsystem.components.FolioTabularPill
import com.foliopdf.core.designsystem.components.folioPressScale
import com.foliopdf.core.designsystem.theme.FolioPalette
import com.foliopdf.core.designsystem.theme.FolioTheme
import com.foliopdf.core.designsystem.theme.tabular
import com.foliopdf.core.pdfengine.BatesConfig
import com.foliopdf.core.pdfengine.HeaderFooterConfig
import com.foliopdf.core.pdfengine.HyperlinkInfo
import com.foliopdf.core.pdfengine.PageBackgroundConfig
import com.foliopdf.core.pdfengine.PdfEmbeddedImage
import com.foliopdf.core.pdfengine.PdfRectF
import com.foliopdf.core.pdfengine.PdfStandardFont
import com.foliopdf.core.pdfengine.PdfTextBlock
import com.foliopdf.core.pdfengine.RedactionTarget
import com.foliopdf.core.pdfengine.TextAlignOption
import com.foliopdf.core.pdfengine.WatermarkConfig

private val annotationToolSpecs = listOf(
    Triple(AnnotationKind.HIGHLIGHT, "Highlight", Icons.Outlined.Highlight),
    Triple(AnnotationKind.UNDERLINE, "Underline", Icons.Outlined.FormatUnderlined),
    Triple(AnnotationKind.STRIKETHROUGH, "Strike", Icons.Outlined.FormatStrikethrough),
    Triple(AnnotationKind.SQUIGGLY, "Squiggly", Icons.Outlined.Waves),
    Triple(AnnotationKind.INK, "Pen", Icons.Outlined.Create),
    Triple(AnnotationKind.INK_HIGHLIGHTER, "Marker", Icons.Outlined.Brush),
    Triple(AnnotationKind.STICKY_NOTE, "Note", Icons.AutoMirrored.Outlined.Comment),
    Triple(AnnotationKind.CALLOUT, "Callout", Icons.Outlined.EditNote),
    Triple(AnnotationKind.FREE_TEXT, "Text", Icons.Outlined.TextFields),
    Triple(AnnotationKind.RECTANGLE, "Rect", Icons.Outlined.CropSquare),
    Triple(AnnotationKind.OVAL, "Oval", Icons.Outlined.Circle),
    Triple(AnnotationKind.LINE, "Line", Icons.Outlined.HorizontalRule),
    Triple(AnnotationKind.ARROW, "Arrow", Icons.Outlined.NorthEast),
    Triple(AnnotationKind.POLYGON, "Polygon", Icons.Outlined.Hexagon),
    Triple(AnnotationKind.CLOUD, "Cloud", Icons.Outlined.CloudQueue),
    Triple(AnnotationKind.STAMP, "Stamp", Icons.Outlined.Approval),
    Triple(AnnotationKind.AUDIO_ATTACHMENT, "Audio", Icons.Outlined.Mic),
    Triple(AnnotationKind.FILE_ATTACHMENT, "Attach", Icons.Outlined.AttachFile),
    Triple(AnnotationKind.MEASURE_DISTANCE, "Distance", Icons.Outlined.Straighten),
    Triple(AnnotationKind.MEASURE_PERIMETER, "Perimeter", Icons.Outlined.SquareFoot),
    Triple(AnnotationKind.MEASURE_AREA, "Area", Icons.Outlined.Layers),
)

@Composable
fun AnnotationContextualToolbar(
    style: ActiveAnnotationStyle,
    measurementScale: MeasurementScale,
    onUpdateStyle: (ActiveAnnotationStyle) -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenStampPicker: () -> Unit,
    onOpenReviewPanel: () -> Unit,
    onSaveAnnotationsToPdf: () -> Unit,
) {
    var showStyleControls by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FolioTheme.colors.surface),
    ) {
        FolioHairlineDivider()
        if (showStyleControls) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioPalette.AnnotationSwatches.forEach { swatch ->
                        val argb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                        val selected = style.colorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                    shape = CircleShape,
                                )
                                .clickable { onUpdateStyle(style.copy(colorArgb = argb, isEraserActive = false)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Width ${"%.1f".format(style.strokeWidth)}", style = MaterialTheme.typography.labelSmall.tabular(), color = FolioTheme.colors.inkSecondary)
                    Slider(
                        value = style.strokeWidth,
                        onValueChange = { onUpdateStyle(style.copy(strokeWidth = it)) },
                        valueRange = 1f..16f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Opacity ${(style.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.tabular(), color = FolioTheme.colors.inkSecondary)
                    Slider(
                        value = style.opacity,
                        onValueChange = { onUpdateStyle(style.copy(opacity = it)) },
                        valueRange = 0.15f..1f,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Stylus Palm Rejection", style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.inkPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(checked = style.palmRejectionEnabled, onCheckedChange = { onUpdateStyle(style.copy(palmRejectionEnabled = it)) })
                    }
                    TextButton(onClick = onOpenCalibration) {
                        Text("Scale: ${measurementScale.formatRatio()}", style = MaterialTheme.typography.labelSmall.tabular(), color = FolioTheme.colors.accent)
                    }
                }
            }
            FolioHairlineDivider()
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolChip(
                icon = Icons.Outlined.Palette,
                label = "Style",
                active = showStyleControls,
                onClick = { showStyleControls = !showStyleControls },
            )
            ToolChip(
                icon = Icons.Outlined.BorderColor,
                label = "Eraser",
                active = style.isEraserActive,
                onClick = { onUpdateStyle(style.copy(isEraserActive = !style.isEraserActive)) },
            )
            annotationToolSpecs.forEach { (kind, label, icon) ->
                ToolChip(
                    icon = icon,
                    label = label,
                    active = !style.isEraserActive && style.tool == kind,
                    onClick = {
                        onUpdateStyle(style.copy(tool = kind, isEraserActive = false))
                        if (kind == AnnotationKind.STAMP) onOpenStampPicker()
                        if (kind == AnnotationKind.MEASURE_DISTANCE || kind == AnnotationKind.MEASURE_PERIMETER || kind == AnnotationKind.MEASURE_AREA) {
                            // Keep scale visible via style toggle or direct action
                        }
                    },
                )
            }
            ToolChip(
                icon = Icons.AutoMirrored.Outlined.Comment,
                label = "Review",
                active = false,
                onClick = onOpenReviewPanel,
            )
            ToolChip(
                icon = Icons.Outlined.Save,
                label = "Commit",
                active = false,
                onClick = onSaveAnnotationsToPdf,
            )
        }
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg = if (active) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary
    val fg = if (active) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary
    val borderCol = if (active) FolioTheme.colors.accent else FolioTheme.colors.hairline

    Column(
        modifier = Modifier
            .folioPressScale(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1)
    }
}

// =========================================================================
// COMMENTS & REVIEW MANAGEMENT SHEET
// =========================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommentsReviewSheetContent(
    annotations: List<CachedAnnotation>,
    onJumpToPage: (Int) -> Unit,
    onToggleResolved: (String, Boolean) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onFlattenExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var filterAuthor by remember { mutableStateOf<String?>(null) }
    var filterKind by remember { mutableStateOf<AnnotationKind?>(null) }

    val authors = remember(annotations) { annotations.map { it.author }.distinct().sorted() }
    val filtered = remember(annotations, search, filterAuthor, filterKind) {
        annotations.filter { ann ->
            val matchQuery = search.isBlank() ||
                ann.textContent.contains(search, true) ||
                ann.kind.label.contains(search, true) ||
                ann.author.contains(search, true) ||
                (ann.measurementLabel?.contains(search, true) == true)
            val matchAuthor = filterAuthor == null || ann.author == filterAuthor
            val matchKind = filterKind == null || ann.kind == filterKind
            matchQuery && matchAuthor && matchKind
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        FolioSheetHeader(
            title = "Comments",
            subtitle = "${annotations.size} note(s)",
            onDismiss = onDismiss,
            trailingAction = {
                TextButton(onClick = onFlattenExport) {
                    Text("Save Locked Copy", color = FolioTheme.colors.accent)
                }
            },
        )
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter comments, measurements, authors...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
            )
            if (authors.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterTag("All Authors", filterAuthor == null) { filterAuthor = null }
                    authors.forEach { a -> FilterTag(a, filterAuthor == a) { filterAuthor = a } }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterTag("All Types", filterKind == null) { filterKind = null }
                annotations.map { it.kind }.distinct().take(6).forEach { kind ->
                    FilterTag(kind.label, filterKind == kind) { filterKind = kind }
                }
            }
            LazyColumn(
                modifier = Modifier.heightIn(min = 120.dp, max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            "No matching annotations in this document.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FolioTheme.colors.inkSecondary,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                items(filtered, key = { it.id }) { ann ->
                    FolioSurfaceCard(
                        containerColor = FolioTheme.colors.surfaceSecondary,
                        onClick = { onJumpToPage(ann.pageIndex) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(ann.colorArgb.toInt())),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ann.kind.label, style = MaterialTheme.typography.titleSmall, color = FolioTheme.colors.inkPrimary)
                                    FolioTabularPill(text = "P.${ann.pageIndex + 1}")
                                    if (ann.resolved) FolioTabularPill(text = "Resolved", highlighted = true)
                                }
                                val body = ann.measurementLabel?.takeIf { it.isNotBlank() } ?: ann.textContent.ifBlank { "By ${ann.author}" }
                                Text(body, style = MaterialTheme.typography.bodySmall, color = FolioTheme.colors.inkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(
                                checked = ann.resolved,
                                onCheckedChange = { onToggleResolved(ann.id, it) },
                            )
                            IconButton(onClick = { onDeleteAnnotation(ann.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = FolioTheme.colors.destructive, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTag(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary)
            .border(1.dp, if (selected) FolioTheme.colors.accent else FolioTheme.colors.hairline, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) FolioTheme.colors.accent else FolioTheme.colors.inkPrimary,
        )
    }
}

// =========================================================================
// FULL PDF EDITING STUDIO SHEET (Text, Images, Hyperlinks, Watermark, Headers, Bates, Background)
// =========================================================================

enum class PdfEditCategory(val label: String) {
    TEXT("Text"),
    IMAGES("Images"),
    LINKS("Links"),
    WATERMARK("Watermark"),
    HEADERS("Headers"),
    BATES("Bates"),
    BACKGROUND("Background"),
}

@Composable
fun FullPdfEditSheetContent(
    currentPageIndex: Int,
    textBlocks: List<PdfTextBlock>,
    embeddedImages: List<PdfEmbeddedImage>,
    hyperlinks: List<HyperlinkInfo>,
    onEditTextBlock: (
        replaceBounds: PdfRectF?,
        newText: String,
        targetRect: PdfRectF,
        font: PdfStandardFont,
        fontSizePt: Float,
        colorArgb: Long,
        bold: Boolean,
        italic: Boolean,
        align: TextAlignOption,
    ) -> Unit,
    onPickImageToInsert: (PdfRectF, Float, Float) -> Unit,
    onPickImageToReplace: (String) -> Unit,
    onAddHyperlink: (url: String, label: String, rect: PdfRectF) -> Unit,
    onRemoveHyperlink: (Int) -> Unit,
    onApplyWatermark: (WatermarkConfig) -> Unit,
    onApplyHeaderFooter: (HeaderFooterConfig) -> Unit,
    onApplyBates: (BatesConfig) -> Unit,
    onApplyBackground: (PageBackgroundConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var category by remember { mutableStateOf(PdfEditCategory.TEXT) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(
            title = "Edit PDF Studio",
            subtitle = "Page ${currentPageIndex + 1} · In-place editing & page enhancements",
            onDismiss = onDismiss,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PdfEditCategory.entries.forEach { cat ->
                FilterTag(cat.label, category == cat) { category = cat }
            }
        }
        FolioHairlineDivider()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (category) {
                PdfEditCategory.TEXT -> {
                    var selectedBlock by remember { mutableStateOf<PdfTextBlock?>(null) }
                    var textValue by remember { mutableStateOf("") }
                    var fontOption by remember { mutableStateOf(PdfStandardFont.HELVETICA) }
                    var fontSize by remember { mutableFloatStateOf(12f) }
                    var bold by remember { mutableStateOf(false) }
                    var italic by remember { mutableStateOf(false) }
                    var align by remember { mutableStateOf(TextAlignOption.LEFT) }
                    var colorArgb by remember { mutableStateOf(0xFF111315L) }
                    var posY by remember { mutableFloatStateOf(0.18f) }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (textBlocks.isNotEmpty()) {
                            item {
                                Text("Detected Text Blocks (Tap to Edit In-Place)", style = MaterialTheme.typography.labelMedium, color = FolioTheme.colors.inkSecondary)
                            }
                            items(textBlocks.take(15), key = { it.id }) { block ->
                                val isPicked = selectedBlock?.id == block.id
                                FolioSurfaceCard(
                                    containerColor = if (isPicked) FolioTheme.colors.accentSubtle else FolioTheme.colors.surfaceSecondary,
                                    onClick = {
                                        selectedBlock = block
                                        textValue = block.text
                                        fontSize = block.fontSizePt
                                        bold = block.isBold
                                        italic = block.isItalic
                                    },
                                ) {
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = textValue,
                                onValueChange = { textValue = it },
                                label = { Text(if (selectedBlock != null) "Edit selected block (leave blank to delete)" else "New text block content") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            FolioSegmentedControl(
                                options = PdfStandardFont.entries.map { it to it.label },
                                selected = fontOption,
                                onSelect = { fontOption = it },
                            )
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterTag("Bold", bold) { bold = !bold }
                                FilterTag("Italic", italic) { italic = !italic }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("${fontSize.toInt()} pt", style = MaterialTheme.typography.labelMedium.tabular())
                                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 8f..36f, modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            FolioSegmentedControl(
                                options = TextAlignOption.entries.map { it to it.label },
                                selected = align,
                                onSelect = { align = it },
                            )
                        }
                        if (selectedBlock == null) {
                            item {
                                Text("Vertical position on page: ${(posY * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.tabular())
                                Slider(value = posY, onValueChange = { posY = it }, valueRange = 0.08f..0.88f)
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (selectedBlock != null) {
                                    FolioSecondaryButton(
                                        text = "Delete Block",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val blk = selectedBlock!!
                                            onEditTextBlock(blk.boundsNormalized, "", blk.boundsNormalized, fontOption, fontSize, colorArgb, bold, italic, align)
                                            selectedBlock = null
                                            textValue = ""
                                        },
                                    )
                                }
                                FolioPrimaryButton(
                                    text = if (selectedBlock != null) "Update Text" else "Add Text Block",
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val target = selectedBlock?.boundsNormalized ?: PdfRectF(0.10f, posY, 0.90f, (posY + 0.14f).coerceAtMost(0.95f))
                                        onEditTextBlock(selectedBlock?.boundsNormalized, textValue, target, fontOption, fontSize, colorArgb, bold, italic, align)
                                    },
                                )
                            }
                        }
                    }
                }

                PdfEditCategory.IMAGES -> {
                    var rotation by remember { mutableFloatStateOf(0f) }
                    var opacity by remember { mutableFloatStateOf(1f) }
                    var scaleFrac by remember { mutableFloatStateOf(0.45f) }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text("Insert Image Settings", style = MaterialTheme.typography.titleSmall)
                            Text("Size ${(scaleFrac * 100).toInt()}% · Rotation ${rotation.toInt()}° · Opacity ${(opacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall.tabular())
                            Slider(value = scaleFrac, onValueChange = { scaleFrac = it }, valueRange = 0.15f..0.90f)
                            Slider(value = rotation, onValueChange = { rotation = it }, valueRange = 0f..270f, steps = 2)
                            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.15f..1f)
                            FolioPrimaryButton(
                                text = "Choose Image to Insert",
                                icon = Icons.Outlined.Image,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val half = scaleFrac / 2f
                                    onPickImageToInsert(PdfRectF(0.5f - half, 0.5f - half, 0.5f + half, 0.5f + half), rotation, opacity)
                                },
                            )
                        }
                        if (embeddedImages.isNotEmpty()) {
                            item {
                                Text("Embedded Images on Page (${embeddedImages.size})", style = MaterialTheme.typography.titleSmall)
                            }
                            items(embeddedImages, key = { it.id }) { img ->
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Object ${img.resourceName}", style = MaterialTheme.typography.titleSmall)
                                            Text("${img.widthPx} × ${img.heightPx} px", style = MaterialTheme.typography.bodySmall.tabular(), color = FolioTheme.colors.inkSecondary)
                                        }
                                        TextButton(onClick = { onPickImageToReplace(img.resourceName) }) {
                                            Text("Replace", color = FolioTheme.colors.accent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PdfEditCategory.LINKS -> {
                    var url by remember { mutableStateOf("https://") }
                    var label by remember { mutableStateOf("Reference Link") }
                    var yPos by remember { mutableFloatStateOf(0.82f) }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Target URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Link Label Text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Vertical Position: ${(yPos * 100).toInt()}%", style = MaterialTheme.typography.labelSmall.tabular())
                            Slider(value = yPos, onValueChange = { yPos = it }, valueRange = 0.08f..0.92f)
                            FolioPrimaryButton(
                                text = "Insert Hyperlink",
                                icon = Icons.Outlined.Link,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onAddHyperlink(url, label, PdfRectF(0.10f, yPos, 0.58f, (yPos + 0.045f).coerceAtMost(0.98f))) },
                            )
                        }
                        if (hyperlinks.isNotEmpty()) {
                            item { Text("Existing Links on Page", style = MaterialTheme.typography.titleSmall) }
                            items(hyperlinks, key = { it.index }) { link ->
                                FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(link.uri, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        IconButton(onClick = { onRemoveHyperlink(link.index) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = FolioTheme.colors.destructive, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PdfEditCategory.WATERMARK -> {
                    var text by remember { mutableStateOf("CONFIDENTIAL") }
                    var opacity by remember { mutableFloatStateOf(0.22f) }
                    var angle by remember { mutableFloatStateOf(45f) }
                    var tiled by remember { mutableStateOf(false) }
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val pickWatermarkImg = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.GetContent()
                    ) { uri ->
                        if (uri != null) {
                            runCatching {
                                val f = java.io.File(ctx.cacheDir, "wm_${System.nanoTime()}.png")
                                ctx.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { out -> inp.copyTo(out) } }
                                onApplyWatermark(WatermarkConfig(text = "", imagePath = f.absolutePath, opacity = opacity, angleDegrees = angle, tiled = tiled))
                            }
                        }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Watermark text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("Opacity: ${(opacity * 100).toInt()}% · Angle: ${angle.toInt()}°", style = MaterialTheme.typography.bodySmall.tabular())
                            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.06f..0.75f)
                            Slider(value = angle, onValueChange = { angle = it }, valueRange = -90f..90f)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Tile across page", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = tiled, onCheckedChange = { tiled = it })
                            }
                            FolioPrimaryButton(
                                text = "Apply Text Watermark",
                                icon = Icons.Outlined.WaterDrop,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onApplyWatermark(WatermarkConfig(text = text, opacity = opacity, angleDegrees = angle, tiled = tiled))
                                },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FolioSecondaryButton(
                                text = "Apply Image Watermark",
                                icon = Icons.Outlined.Image,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { pickWatermarkImg.launch("image/*") },
                            )
                        }
                    }
                }

                PdfEditCategory.HEADERS -> {
                    var hLeft by remember { mutableStateOf("") }
                    var hCenter by remember { mutableStateOf("") }
                    var hRight by remember { mutableStateOf("") }
                    var fLeft by remember { mutableStateOf("") }
                    var includeNums by remember { mutableStateOf(true) }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            OutlinedTextField(value = hLeft, onValueChange = { hLeft = it }, label = { Text("Header Left") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = hCenter, onValueChange = { hCenter = it }, label = { Text("Header Center") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = hRight, onValueChange = { hRight = it }, label = { Text("Header Right") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(value = fLeft, onValueChange = { fLeft = it }, label = { Text("Footer Left") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Include Page Numbers (Page X of Y)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = includeNums, onCheckedChange = { includeNums = it })
                            }
                            FolioPrimaryButton(
                                text = "Apply Headers, Footers & Numbers",
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onApplyHeaderFooter(
                                        HeaderFooterConfig(
                                            headerLeft = hLeft,
                                            headerCenter = hCenter,
                                            headerRight = hRight,
                                            footerLeft = fLeft,
                                            includePageNumbers = includeNums,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }

                PdfEditCategory.BATES -> {
                    var prefix by remember { mutableStateOf("FOLIO-") }
                    var startNum by remember { mutableStateOf("1") }
                    var digits by remember { mutableIntStateOf(6) }
                    var suffix by remember { mutableStateOf("") }
                    var topRight by remember { mutableStateOf(false) }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Bates Prefix") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = startNum, onValueChange = { startNum = it.filter(Char::isDigit) }, label = { Text("Start #") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("Suffix") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Zero-padding digits: $digits (Preview: $prefix${(startNum.toIntOrNull() ?: 1).toString().padStart(digits, '0')}$suffix)", style = MaterialTheme.typography.bodySmall.tabular())
                            Slider(value = digits.toFloat(), onValueChange = { digits = it.toInt() }, valueRange = 3f..10f)
                            FolioSegmentedControl(
                                options = listOf(false to "Bottom Right", true to "Top Right"),
                                selected = topRight,
                                onSelect = { topRight = it },
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FolioPrimaryButton(
                                text = "Apply Bates Numbering",
                                icon = Icons.Outlined.Numbers,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onApplyBates(BatesConfig(prefix = prefix, startNumber = startNum.toIntOrNull() ?: 1, digitCount = digits, suffix = suffix, topRight = topRight))
                                },
                            )
                        }
                    }
                }

                PdfEditCategory.BACKGROUND -> {
                    val tints = listOf(
                        "Archival Ivory" to 0xFFFAF6ECL,
                        "Warm Sepia" to 0xFFF2E6CEL,
                        "Cool Slate" to 0xFFF1F4F8L,
                        "Pure White" to 0xFFFFFFFFL,
                        "Soft Sage" to 0xFFEDF4EEL,
                    )
                    var selectedTint by remember { mutableStateOf(tints.first().second) }
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val pickBgImg = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.GetContent()
                    ) { uri ->
                        if (uri != null) {
                            runCatching {
                                val f = java.io.File(ctx.cacheDir, "bg_${System.nanoTime()}.jpg")
                                ctx.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { out -> inp.copyTo(out) } }
                                onApplyBackground(PageBackgroundConfig(colorArgb = null, imagePath = f.absolutePath, opacity = 0.35f))
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Select archival page paper background tint:", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            tints.forEach { (name, argb) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(argb.toInt()))
                                            .border(
                                                if (selectedTint == argb) 2.5.dp else 1.dp,
                                                if (selectedTint == argb) FolioTheme.colors.accent else FolioTheme.colors.hairline,
                                                RoundedCornerShape(8.dp),
                                            )
                                            .clickable { selectedTint = argb },
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(name.substringBefore(' '), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        FolioPrimaryButton(
                            text = "Apply Solid Background",
                            icon = Icons.Outlined.Wallpaper,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onApplyBackground(PageBackgroundConfig(colorArgb = selectedTint)) },
                        )
                        FolioSecondaryButton(
                            text = "Apply Image Background",
                            icon = Icons.Outlined.Image,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { pickBgImg.launch("image/*") },
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// PERMANENT REDACTION SHEET
// =========================================================================

@Composable
fun RedactionSheetContent(
    queuedTargets: List<RedactionTarget>,
    onSearchAndMark: (query: String, caseSensitive: Boolean, wholeWord: Boolean) -> Unit,
    onRemoveTarget: (Int) -> Unit,
    onClearTargets: () -> Unit,
    onApplyPermanentRedaction: () -> Unit,
    onDismiss: () -> Unit,
) {
    var searchTerm by remember { mutableStateOf("") }
    var caseSensitive by remember { mutableStateOf(false) }
    var wholeWord by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        FolioSheetHeader(
            title = "Permanent Redaction",
            subtitle = "Strips underlying text & image data permanently",
            onDismiss = onDismiss,
        )
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Drag on any page in Redact mode to mark regions, or search text across the entire document to queue matches.",
                style = MaterialTheme.typography.bodySmall,
                color = FolioTheme.colors.inkSecondary,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchTerm,
                    onValueChange = { searchTerm = it },
                    placeholder = { Text("Search sensitive text to redact...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FolioSecondaryButton(
                    text = "Mark",
                    enabled = searchTerm.isNotBlank(),
                    onClick = {
                        onSearchAndMark(searchTerm.trim(), caseSensitive, wholeWord)
                        searchTerm = ""
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterTag("Case Sensitive", caseSensitive) { caseSensitive = !caseSensitive }
                FilterTag("Whole Word", wholeWord) { wholeWord = !wholeWord }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Queued Redactions", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FolioTabularPill(text = "${queuedTargets.size} mark(s)", highlighted = queuedTargets.isNotEmpty())
                    if (queuedTargets.isNotEmpty()) {
                        TextButton(onClick = onClearTargets) { Text("Clear", color = FolioTheme.colors.inkSecondary) }
                    }
                }
            }

            LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(queuedTargets.indices.toList()) { idx ->
                    val t = queuedTargets[idx]
                    FolioSurfaceCard(containerColor = FolioTheme.colors.surfaceSecondary) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            FolioTabularPill(text = "Page ${t.pageIndex + 1}")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(t.label.ifBlank { "Selected Region" }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveTarget(idx) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = FolioTheme.colors.destructive, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            FolioPrimaryButton(
                text = "Burn In Permanent Redaction (${queuedTargets.size})",
                icon = Icons.Outlined.Security,
                enabled = queuedTargets.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                onClick = onApplyPermanentRedaction,
            )
        }
    }
}
