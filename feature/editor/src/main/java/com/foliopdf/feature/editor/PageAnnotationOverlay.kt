package com.foliopdf.feature.editor

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.CachedAnnotation
import com.foliopdf.core.data.model.NormalizedPoint
import com.foliopdf.core.data.model.NormalizedRect
import com.foliopdf.core.pdfengine.PdfRectF
import java.util.UUID
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Interactive hardware-accelerated annotation, stylus ink (with pressure sensitivity & palm rejection),
 * shape, stamp, precision measurement, and redaction overlay for a single PDF page.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PageAnnotationOverlay(
    documentId: String,
    pageIndex: Int,
    pageWidthPt: Float,
    pageHeightPt: Float,
    workMode: StudioWorkMode,
    style: ActiveAnnotationStyle,
    measurementScale: MeasurementScale,
    authorName: String,
    annotations: List<CachedAnnotation>,
    searchHighlightBounds: List<PdfRectF>,
    activeSearchHighlightBound: PdfRectF? = null,
    redactionDrafts: List<PdfRectF>,
    onAnnotationCreated: (CachedAnnotation) -> Unit,
    onEraseAnnotation: (String) -> Unit,
    onRequestTextInput: (kind: AnnotationKind, bounds: NormalizedRect) -> Unit,
    onRequestAttachmentPin: (kind: AnnotationKind, bounds: NormalizedRect) -> Unit,
    onRedactionRegionMarked: (PdfRectF) -> Unit,
    onTapPlaceSignature: (NormalizedPoint) -> Unit,
    onTapAnnotationPin: (CachedAnnotation) -> Unit,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val activeStroke = remember { mutableStateListOf<NormalizedPoint>() }
    var dragStart by remember { mutableStateOf<NormalizedPoint?>(null) }
    var dragCurrent by remember { mutableStateOf<NormalizedPoint?>(null) }
    var stylusSeenInSession by remember { mutableStateOf(false) }

    val capturesTouch = workMode == StudioWorkMode.ANNOTATE || workMode == StudioWorkMode.REDACT || workMode == StudioWorkMode.FILL_SIGN

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
            .then(
                if (capturesTouch) {
                    Modifier.pointerInteropFilter { event ->
                        val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                        val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                        val toolType = event.getToolType(0)
                        val isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER
                        if (isStylus) stylusSeenInSession = true

                        // Palm rejection: ignore palm touches or finger touches while stylus is actively used
                        if (style.palmRejectionEnabled) {
                            val isLargePalm = event.touchMajor > 140f && !isStylus
                            val fingerBlockedByStylus = stylusSeenInSession && toolType == MotionEvent.TOOL_TYPE_FINGER &&
                                (style.tool == AnnotationKind.INK || style.tool == AnnotationKind.INK_HIGHLIGHTER)
                            if (isLargePalm || fingerBlockedByStylus) {
                                return@pointerInteropFilter false
                            }
                        }

                        val nx = (event.x / w).coerceIn(0f, 1f)
                        val ny = (event.y / h).coerceIn(0f, 1f)
                        val pressure = event.pressure.coerceIn(0.15f, 1.4f)
                        val pt = NormalizedPoint(nx, ny, pressure)

                        when (event.actionMasked) {
                            MotionEvent.ACTION_DOWN -> {
                                // Check if tapping existing interactive pin (Sticky Note / Audio / File)
                                val hitPin = annotations.firstOrNull { ann ->
                                    (ann.kind == AnnotationKind.STICKY_NOTE || ann.kind == AnnotationKind.AUDIO_ATTACHMENT || ann.kind == AnnotationKind.FILE_ATTACHMENT) &&
                                        hypot(nx - ann.bounds.left, ny - ann.bounds.top) < 0.055f
                                }
                                if (hitPin != null && !style.isEraserActive && workMode == StudioWorkMode.ANNOTATE) {
                                    onTapAnnotationPin(hitPin)
                                    return@pointerInteropFilter true
                                }

                                if (workMode == StudioWorkMode.FILL_SIGN) {
                                    onTapPlaceSignature(pt)
                                    return@pointerInteropFilter true
                                }

                                if (workMode == StudioWorkMode.ANNOTATE && (style.isEraserActive || toolType == MotionEvent.TOOL_TYPE_ERASER)) {
                                    val hit = findNearestAnnotation(annotations, nx, ny)
                                    if (hit != null) onEraseAnnotation(hit.id)
                                    return@pointerInteropFilter true
                                }

                                dragStart = pt
                                dragCurrent = pt
                                activeStroke.clear()
                                activeStroke.add(pt)
                                true
                            }
                            MotionEvent.ACTION_MOVE -> {
                                if (workMode == StudioWorkMode.ANNOTATE && (style.isEraserActive || toolType == MotionEvent.TOOL_TYPE_ERASER)) {
                                    val hit = findNearestAnnotation(annotations, nx, ny)
                                    if (hit != null) onEraseAnnotation(hit.id)
                                    return@pointerInteropFilter true
                                }
                                dragCurrent = pt
                                if (activeStroke.isEmpty() || hypot(nx - activeStroke.last().x, ny - activeStroke.last().y) > 0.004f) {
                                    activeStroke.add(pt)
                                }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                val start = dragStart
                                val end = pt
                                if (start != null) {
                                    val rect = NormalizedRect(
                                        left = minOf(start.x, end.x),
                                        top = minOf(start.y, end.y),
                                        right = maxOf(start.x, end.x).coerceAtLeast(minOf(start.x, end.x) + 0.04f),
                                        bottom = maxOf(start.y, end.y).coerceAtLeast(minOf(start.y, end.y) + 0.025f),
                                    )
                                    if (workMode == StudioWorkMode.REDACT) {
                                        onRedactionRegionMarked(PdfRectF(rect.left, rect.top, rect.right, rect.bottom))
                                    } else if (workMode == StudioWorkMode.ANNOTATE && !style.isEraserActive) {
                                        commitAnnotationGesture(
                                            documentId = documentId,
                                            pageIndex = pageIndex,
                                            pageWidthPt = pageWidthPt,
                                            pageHeightPt = pageHeightPt,
                                            style = style,
                                            scale = measurementScale,
                                            author = authorName,
                                            start = start,
                                            end = end,
                                            rect = rect,
                                            points = activeStroke.toList(),
                                            onCreated = onAnnotationCreated,
                                            onRequestText = onRequestTextInput,
                                            onRequestAttachment = onRequestAttachmentPin,
                                        )
                                    }
                                }
                                dragStart = null
                                dragCurrent = null
                                activeStroke.clear()
                                true
                            }
                            MotionEvent.ACTION_CANCEL -> {
                                dragStart = null
                                dragCurrent = null
                                activeStroke.clear()
                                false
                            }
                            else -> false
                        }
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        val w = size.width
        val h = size.height

        // 1. Search match highlight boxes (subtle warm yellow for all matches, vivid orange/accent for active match!)
        for (sr in searchHighlightBounds) {
            val isActive = activeSearchHighlightBound != null && sr == activeSearchHighlightBound
            val topLeft = Offset(sr.left * w, sr.top * h)
            val boxSize = Size(
                ((sr.right - sr.left) * w).coerceAtLeast(12f),
                ((sr.bottom - sr.top) * h).coerceAtLeast(10f),
            )
            drawRoundRect(
                color = if (isActive) Color(0x88FF7A00) else Color(0x66FACC15),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            )
            drawRoundRect(
                color = if (isActive) Color(0xFFFF6D00) else Color(0xAAF59E0B),
                topLeft = topLeft,
                size = boxSize,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
                style = Stroke(width = if (isActive) 2.5f else 1.25f),
            )
        }

        // 2. Persisted / cached annotations
        for (ann in annotations) {
            drawAnnotation(ann, w, h)
        }

        // 3. Redaction preview marks (before permanent burn-in)
        for (red in redactionDrafts) {
            val tl = Offset(red.left * w, red.top * h)
            val sz = Size((red.right - red.left) * w, (red.bottom - red.top) * h)
            drawRect(color = Color(0x55C5221F), topLeft = tl, size = sz)
            drawRect(
                color = Color(0xFFC5221F),
                topLeft = tl,
                size = sz,
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))),
            )
        }

        // 4. Live gesture preview
        val s = dragStart
        val e = dragCurrent
        if (s != null && e != null) {
            val previewColor = if (workMode == StudioWorkMode.REDACT) Color(0xFFC5221F) else Color(style.colorArgb.toInt())
            if (workMode == StudioWorkMode.ANNOTATE && (style.tool == AnnotationKind.INK || style.tool == AnnotationKind.INK_HIGHLIGHTER || style.tool == AnnotationKind.POLYGON || style.tool == AnnotationKind.MEASURE_PERIMETER || style.tool == AnnotationKind.MEASURE_AREA)) {
                drawPolyline(
                    points = activeStroke,
                    w = w,
                    h = h,
                    color = previewColor.copy(alpha = style.opacity),
                    strokeWidth = if (style.tool == AnnotationKind.INK_HIGHLIGHTER) style.strokeWidth * 3.5f else style.strokeWidth,
                )
            } else {
                val left = minOf(s.x, e.x) * w
                val top = minOf(s.y, e.y) * h
                val right = maxOf(s.x, e.x) * w
                val bottom = maxOf(s.y, e.y) * h
                if (style.tool == AnnotationKind.LINE || style.tool == AnnotationKind.ARROW || style.tool == AnnotationKind.MEASURE_DISTANCE) {
                    drawLine(
                        color = previewColor,
                        start = Offset(s.x * w, s.y * h),
                        end = Offset(e.x * w, e.y * h),
                        strokeWidth = style.strokeWidth,
                        cap = StrokeCap.Round,
                    )
                } else {
                    drawRect(
                        color = previewColor.copy(alpha = 0.22f),
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(8f), (bottom - top).coerceAtLeast(8f)),
                    )
                    drawRect(
                        color = previewColor,
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(8f), (bottom - top).coerceAtLeast(8f)),
                        style = Stroke(width = 2f),
                    )
                }
            }
        }
    }
}

private fun commitAnnotationGesture(
    documentId: String,
    pageIndex: Int,
    pageWidthPt: Float,
    pageHeightPt: Float,
    style: ActiveAnnotationStyle,
    scale: MeasurementScale,
    author: String,
    start: NormalizedPoint,
    end: NormalizedPoint,
    rect: NormalizedRect,
    points: List<NormalizedPoint>,
    onCreated: (CachedAnnotation) -> Unit,
    onRequestText: (AnnotationKind, NormalizedRect) -> Unit,
    onRequestAttachment: (AnnotationKind, NormalizedRect) -> Unit,
) {
    when (style.tool) {
        AnnotationKind.STICKY_NOTE, AnnotationKind.CALLOUT, AnnotationKind.FREE_TEXT -> {
            onRequestText(style.tool, rect)
        }
        AnnotationKind.AUDIO_ATTACHMENT, AnnotationKind.FILE_ATTACHMENT -> {
            onRequestAttachment(style.tool, rect)
        }
        AnnotationKind.STAMP -> {
            val stampRect = NormalizedRect(
                left = start.x.coerceIn(0.02f, 0.72f),
                top = start.y.coerceIn(0.02f, 0.88f),
                right = (start.x + 0.24f).coerceAtMost(0.98f),
                bottom = (start.y + 0.08f).coerceAtMost(0.98f),
            )
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = AnnotationKind.STAMP,
                    author = author,
                    colorArgb = style.stampPreset.colorArgb,
                    opacity = 0.92f,
                    strokeWidth = 2.5f,
                    textContent = style.stampPreset.resolveStampText(author),
                    bounds = stampRect,
                    attachmentPath = style.customStampPath,
                )
            )
        }
        AnnotationKind.MEASURE_DISTANCE -> {
            val dist = scale.measureDistance(start, end, pageWidthPt, pageHeightPt)
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = AnnotationKind.MEASURE_DISTANCE,
                    author = author,
                    colorArgb = 0xFF1A56DBL,
                    opacity = 0.95f,
                    strokeWidth = 2.5f,
                    bounds = NormalizedRect(start.x, start.y, end.x, end.y),
                    points = listOf(start, end),
                    measurementLabel = scale.formatDistance(dist),
                )
            )
        }
        AnnotationKind.MEASURE_PERIMETER -> {
            val perim = scale.measurePerimeter(points, pageWidthPt, pageHeightPt, closed = false)
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = AnnotationKind.MEASURE_PERIMETER,
                    author = author,
                    colorArgb = 0xFF1A56DBL,
                    opacity = 0.95f,
                    strokeWidth = 2.5f,
                    bounds = rect,
                    points = points,
                    measurementLabel = "P: ${scale.formatDistance(perim)}",
                )
            )
        }
        AnnotationKind.MEASURE_AREA -> {
            val area = scale.measureArea(points, pageWidthPt, pageHeightPt)
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = AnnotationKind.MEASURE_AREA,
                    author = author,
                    colorArgb = 0xFF1A56DBL,
                    opacity = 0.90f,
                    strokeWidth = 2.5f,
                    bounds = rect,
                    points = points,
                    measurementLabel = "A: ${scale.formatArea(area)}",
                )
            )
        }
        AnnotationKind.LINE, AnnotationKind.ARROW -> {
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = style.tool,
                    author = author,
                    colorArgb = style.colorArgb,
                    opacity = style.opacity.coerceAtLeast(0.75f),
                    strokeWidth = style.strokeWidth,
                    bounds = NormalizedRect(start.x, start.y, end.x, end.y),
                    points = listOf(start, end),
                )
            )
        }
        else -> {
            onCreated(
                CachedAnnotation(
                    id = UUID.randomUUID().toString(),
                    documentId = documentId,
                    pageIndex = pageIndex,
                    kind = style.tool,
                    author = author,
                    colorArgb = style.colorArgb,
                    opacity = if (style.tool == AnnotationKind.HIGHLIGHT || style.tool == AnnotationKind.INK_HIGHLIGHTER) {
                        style.opacity.coerceIn(0.20f, 0.55f)
                    } else {
                        style.opacity.coerceAtLeast(0.75f)
                    },
                    strokeWidth = style.strokeWidth,
                    bounds = rect,
                    points = if (style.tool == AnnotationKind.INK || style.tool == AnnotationKind.INK_HIGHLIGHTER || style.tool == AnnotationKind.POLYGON) points else emptyList(),
                )
            )
        }
    }
}

private fun findNearestAnnotation(annotations: List<CachedAnnotation>, nx: Float, ny: Float): CachedAnnotation? {
    return annotations.firstOrNull { ann ->
        val insideBounds = nx in (ann.bounds.left - 0.03f)..(ann.bounds.right + 0.03f) &&
            ny in (ann.bounds.top - 0.03f)..(ann.bounds.bottom + 0.03f)
        val nearPoint = ann.points.any { hypot(it.x - nx, it.y - ny) < 0.04f }
        insideBounds || nearPoint
    }
}

private fun DrawScope.drawAnnotation(ann: CachedAnnotation, w: Float, h: Float) {
    val baseColor = Color(ann.colorArgb.toInt()).copy(alpha = ann.opacity.coerceIn(0.15f, 1f))
    val left = ann.bounds.left * w
    val top = ann.bounds.top * h
    val right = ann.bounds.right * w
    val bottom = ann.bounds.bottom * h
    val width = (right - left).coerceAtLeast(6f)
    val height = (bottom - top).coerceAtLeast(6f)

    when (ann.kind) {
        AnnotationKind.HIGHLIGHT -> {
            drawRect(color = baseColor, topLeft = Offset(left, top), size = Size(width, height))
        }
        AnnotationKind.UNDERLINE -> {
            drawLine(color = baseColor, start = Offset(left, bottom), end = Offset(right, bottom), strokeWidth = 3f)
        }
        AnnotationKind.STRIKETHROUGH -> {
            val midY = (top + bottom) / 2f
            drawLine(color = baseColor, start = Offset(left, midY), end = Offset(right, midY), strokeWidth = 3f)
        }
        AnnotationKind.SQUIGGLY -> {
            val path = Path()
            var x = left
            var up = true
            path.moveTo(x, bottom)
            while (x < right) {
                x = (x + 8f).coerceAtMost(right)
                path.lineTo(x, bottom + if (up) -4f else 2f)
                up = !up
            }
            drawPath(path, color = baseColor, style = Stroke(width = 2.5f))
        }
        AnnotationKind.INK -> {
            drawPolyline(ann.points, w, h, baseColor, ann.strokeWidth)
        }
        AnnotationKind.INK_HIGHLIGHTER -> {
            drawPolyline(ann.points, w, h, baseColor, ann.strokeWidth * 3.5f)
        }
        AnnotationKind.RECTANGLE -> {
            drawRect(color = baseColor, topLeft = Offset(left, top), size = Size(width, height), style = Stroke(width = ann.strokeWidth))
        }
        AnnotationKind.CLOUD -> {
            val path = Path()
            val step = 18f
            var x = left
            while (x < right) {
                val nx = (x + step).coerceAtMost(right)
                path.moveTo(x, top)
                path.quadraticTo((x + nx) / 2f, top - 10f, nx, top)
                x = nx
            }
            var y = top
            while (y < bottom) {
                val ny = (y + step).coerceAtMost(bottom)
                path.moveTo(right, y)
                path.quadraticTo(right + 10f, (y + ny) / 2f, right, ny)
                y = ny
            }
            x = right
            while (x > left) {
                val nx = (x - step).coerceAtLeast(left)
                path.moveTo(x, bottom)
                path.quadraticTo((x + nx) / 2f, bottom + 10f, nx, bottom)
                x = nx
            }
            y = bottom
            while (y > top) {
                val ny = (y - step).coerceAtLeast(top)
                path.moveTo(left, y)
                path.quadraticTo(left - 10f, (y + ny) / 2f, left, ny)
                y = ny
            }
            drawPath(path, color = baseColor, style = Stroke(width = ann.strokeWidth, cap = StrokeCap.Round))
        }
        AnnotationKind.OVAL -> {
            drawOval(color = baseColor, topLeft = Offset(left, top), size = Size(width, height), style = Stroke(width = ann.strokeWidth))
        }
        AnnotationKind.LINE, AnnotationKind.ARROW, AnnotationKind.MEASURE_DISTANCE -> {
            val p1 = Offset(ann.bounds.left * w, ann.bounds.top * h)
            val p2 = Offset(ann.bounds.right * w, ann.bounds.bottom * h)
            drawLine(color = baseColor, start = p1, end = p2, strokeWidth = ann.strokeWidth, cap = StrokeCap.Round)
            if (ann.kind == AnnotationKind.ARROW) {
                val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
                val head = 20.0
                drawLine(color = baseColor, start = p2, end = Offset((p2.x - head * cos(angle - PI / 6)).toFloat(), (p2.y - head * sin(angle - PI / 6)).toFloat()), strokeWidth = ann.strokeWidth)
                drawLine(color = baseColor, start = p2, end = Offset((p2.x - head * cos(angle + PI / 6)).toFloat(), (p2.y - head * sin(angle + PI / 6)).toFloat()), strokeWidth = ann.strokeWidth)
            }
            if (ann.kind == AnnotationKind.MEASURE_DISTANCE) {
                drawCircle(color = baseColor, radius = 6f, center = p1)
                drawCircle(color = baseColor, radius = 6f, center = p2)
            }
        }
        AnnotationKind.POLYGON, AnnotationKind.MEASURE_PERIMETER, AnnotationKind.MEASURE_AREA -> {
            if (ann.points.size >= 2) {
                val path = Path().apply {
                    moveTo(ann.points.first().x * w, ann.points.first().y * h)
                    for (i in 1 until ann.points.size) {
                        lineTo(ann.points[i].x * w, ann.points[i].y * h)
                    }
                    if (ann.kind == AnnotationKind.MEASURE_AREA || ann.kind == AnnotationKind.POLYGON) close()
                }
                if (ann.kind == AnnotationKind.MEASURE_AREA) {
                    drawPath(path, color = baseColor.copy(alpha = 0.16f))
                }
                drawPath(path, color = baseColor, style = Stroke(width = ann.strokeWidth, join = StrokeJoin.Round))
            }
        }
        AnnotationKind.STICKY_NOTE, AnnotationKind.AUDIO_ATTACHMENT, AnnotationKind.FILE_ATTACHMENT -> {
            val pinCenter = Offset(left, top)
            drawCircle(color = baseColor, radius = 18f, center = pinCenter)
            drawCircle(color = Color.White, radius = 18f, center = pinCenter, style = Stroke(width = 3f))
        }
        AnnotationKind.CALLOUT, AnnotationKind.FREE_TEXT, AnnotationKind.STAMP -> {
            drawRect(color = baseColor.copy(alpha = 0.14f), topLeft = Offset(left, top), size = Size(width.coerceAtLeast(84f), height.coerceAtLeast(32f)))
            drawRect(color = baseColor, topLeft = Offset(left, top), size = Size(width.coerceAtLeast(84f), height.coerceAtLeast(32f)), style = Stroke(width = 2.5f))
        }
        AnnotationKind.REDACTION_MARK -> {
            drawRect(color = Color.Black, topLeft = Offset(left, top), size = Size(width, height))
        }
    }
}

private fun DrawScope.drawPolyline(
    points: List<NormalizedPoint>,
    w: Float,
    h: Float,
    color: Color,
    strokeWidth: Float,
) {
    if (points.size < 2) return
    for (i in 0 until points.lastIndex) {
        val p1 = points[i]
        val p2 = points[i + 1]
        val avgPressure = ((p1.pressure + p2.pressure) * 0.5f).coerceIn(0.35f, 1.5f)
        drawLine(
            color = color,
            start = Offset(p1.x * w, p1.y * h),
            end = Offset(p2.x * w, p2.y * h),
            strokeWidth = strokeWidth * avgPressure,
            cap = StrokeCap.Round,
        )
    }
}
