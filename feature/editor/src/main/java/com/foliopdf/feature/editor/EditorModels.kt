package com.foliopdf.feature.editor

import com.foliopdf.core.data.model.AnnotationKind
import com.foliopdf.core.data.model.NormalizedPoint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

enum class StudioWorkMode(val label: String) {
    READ("Read"),
    ANNOTATE("Annotate"),
    EDIT_PDF("Edit PDF"),
    REDACT("Redact"),
    FILL_SIGN("Fill & Sign"),
}

enum class StampPreset(val label: String, val colorArgb: Long) {
    APPROVED("APPROVED", 0xFF137333L),
    CONFIDENTIAL("CONFIDENTIAL", 0xFFC5221FL),
    DRAFT("DRAFT", 0xFF5F6368L),
    REVIEWED("REVIEWED", 0xFF1A56DBL),
    DYNAMIC_DATED("REVIEWED (Dated)", 0xFF1A56DBL),
}

fun StampPreset.resolveStampText(author: String): String = when (this) {
    StampPreset.DYNAMIC_DATED -> {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        "REVIEWED BY $author · $dateStr"
    }
    else -> label
}

data class MeasurementScale(
    val pageCm: Float = 1.0f,
    val realWorldPerPageCm: Float = 1.0f,
    val unit: String = "m",
) {
    fun formatRatio(): String = "${"%.1f".format(pageCm)} cm = ${"%.2f".format(realWorldPerPageCm)} $unit"

    /**
     * Converts normalized PDF page distance into calibrated real-world length using PDF page dimensions in points (72 pt = 2.54 cm).
     */
    fun measureDistance(
        p1: NormalizedPoint,
        p2: NormalizedPoint,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): Float {
        val dxPt = (p2.x - p1.x) * pageWidthPt
        val dyPt = (p2.y - p1.y) * pageHeightPt
        val distPt = hypot(dxPt, dyPt)
        val distCm = (distPt / 72f) * 2.54f
        val scaleFactor = realWorldPerPageCm / pageCm.coerceAtLeast(0.01f)
        return distCm * scaleFactor
    }

    fun measurePerimeter(
        points: List<NormalizedPoint>,
        pageWidthPt: Float,
        pageHeightPt: Float,
        closed: Boolean = false,
    ): Float {
        if (points.size < 2) return 0f
        var sum = 0f
        for (i in 0 until points.lastIndex) {
            sum += measureDistance(points[i], points[i + 1], pageWidthPt, pageHeightPt)
        }
        if (closed && points.size >= 3) {
            sum += measureDistance(points.last(), points.first(), pageWidthPt, pageHeightPt)
        }
        return sum
    }

    /**
     * Shoelace polygon area in calibrated square units.
     */
    fun measureArea(
        points: List<NormalizedPoint>,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): Float {
        if (points.size < 3) return 0f
        val scaleFactor = realWorldPerPageCm / pageCm.coerceAtLeast(0.01f)
        val cmPerPt = 2.54f / 72f
        val scaled = points.map { pt ->
            (pt.x * pageWidthPt * cmPerPt * scaleFactor) to (pt.y * pageHeightPt * cmPerPt * scaleFactor)
        }
        var sum = 0.0
        for (i in scaled.indices) {
            val (x1, y1) = scaled[i]
            val (x2, y2) = scaled[(i + 1) % scaled.size]
            sum += (x1 * y2) - (x2 * y1)
        }
        return (abs(sum) * 0.5).toFloat()
    }

    fun formatDistance(value: Float): String = "${"%.2f".format(value)} $unit"
    fun formatArea(value: Float): String = "${"%.2f".format(value)} $unit²"
}

data class ActiveAnnotationStyle(
    val tool: AnnotationKind = AnnotationKind.HIGHLIGHT,
    val colorArgb: Long = 0xFFF6D55CL,
    val opacity: Float = 0.45f,
    val strokeWidth: Float = 3.5f,
    val isEraserActive: Boolean = false,
    val palmRejectionEnabled: Boolean = true,
    val stampPreset: StampPreset = StampPreset.APPROVED,
    val customStampPath: String? = null,
)
