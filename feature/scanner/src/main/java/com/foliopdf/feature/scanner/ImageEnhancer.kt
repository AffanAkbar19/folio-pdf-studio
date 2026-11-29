package com.foliopdf.feature.scanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import kotlin.math.hypot

enum class ScanFilterMode(val label: String) {
    ORIGINAL("Original"),
    MAGIC_COLOR("Auto"),
    GRAYSCALE("Grayscale"),
    BLACK_WHITE("B&W"),
}

object ScanImageEnhancer {

    /**
     * Applies 4-point perspective warp correction (TL, TR, BR, BL in normalized 0..1 coordinates).
     */
    fun applyPerspectiveWarp(
        source: Bitmap,
        cornersNormalized: List<PointF>,
    ): Bitmap {
        if (cornersNormalized.size != 4) return source.copy(Bitmap.Config.ARGB_8888, false)
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val tl = PointF(cornersNormalized[0].x * w, cornersNormalized[0].y * h)
        val tr = PointF(cornersNormalized[1].x * w, cornersNormalized[1].y * h)
        val br = PointF(cornersNormalized[2].x * w, cornersNormalized[2].y * h)
        val bl = PointF(cornersNormalized[3].x * w, cornersNormalized[3].y * h)

        val outW = maxOf(hypot(tr.x - tl.x, tr.y - tl.y), hypot(br.x - bl.x, br.y - bl.y)).toInt().coerceIn(300, 2400)
        val outH = maxOf(hypot(bl.x - tl.x, bl.y - tl.y), hypot(br.x - tr.x, br.y - tr.y)).toInt().coerceIn(300, 3200)

        val src = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
        val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())

        val matrix = Matrix()
        matrix.setPolyToPoly(src, 0, dst, 0, 4)

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Automatically estimates document edges based on luminance gradient inset from image borders.
     */
    fun detectDocumentCorners(source: Bitmap): List<PointF> {
        val w = source.width
        val h = source.height
        if (w < 64 || h < 64) {
            return defaultCorners()
        }
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val borderSamples = mutableListOf<Int>()
        for (x in 0 until w step (w / 24).coerceAtLeast(1)) {
            borderSamples.add(luminance(pixels[x]))
            borderSamples.add(luminance(pixels[(h - 1) * w + x]))
        }
        val borderAvg = borderSamples.average().toInt()
        val threshold = (borderAvg + 28).coerceAtMost(235)

        var minX = (w * 0.04f).toInt()
        var maxX = (w * 0.96f).toInt()
        var minY = (h * 0.04f).toInt()
        var maxY = (h * 0.96f).toInt()

        val stepX = (w / 120).coerceAtLeast(1)
        val stepY = (h / 160).coerceAtLeast(1)
        var foundMinX = w
        var foundMaxX = 0
        var foundMinY = h
        var foundMaxY = 0
        var brightCount = 0

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                if (luminance(pixels[y * w + x]) > threshold) {
                    brightCount++
                    if (x < foundMinX) foundMinX = x
                    if (x > foundMaxX) foundMaxX = x
                    if (y < foundMinY) foundMinY = y
                    if (y > foundMaxY) foundMaxY = y
                }
                x += stepX
            }
            y += stepY
        }

        if (brightCount > 60 && foundMaxX - foundMinX > w * 0.35f && foundMaxY - foundMinY > h * 0.35f) {
            minX = foundMinX
            maxX = foundMaxX
            minY = foundMinY
            maxY = foundMaxY
        }

        val lx = (minX.toFloat() / w).coerceIn(0.01f, 0.35f)
        val rx = (maxX.toFloat() / w).coerceIn(0.65f, 0.99f)
        val ty = (minY.toFloat() / h).coerceIn(0.01f, 0.35f)
        val by = (maxY.toFloat() / h).coerceIn(0.65f, 0.99f)

        return listOf(PointF(lx, ty), PointF(rx, ty), PointF(rx, by), PointF(lx, by))
    }

    fun defaultCorners(): List<PointF> = listOf(
        PointF(0.04f, 0.04f),
        PointF(0.96f, 0.04f),
        PointF(0.96f, 0.96f),
        PointF(0.04f, 0.96f),
    )

    fun applyFilter(source: Bitmap, filter: ScanFilterMode): Bitmap {
        if (filter == ScanFilterMode.ORIGINAL) return source.copy(Bitmap.Config.ARGB_8888, false)
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        when (filter) {
            ScanFilterMode.MAGIC_COLOR -> {
                val contrast = 1.38f
                val brightness = -26f
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                val sat = ColorMatrix().apply { setSaturation(1.18f) }
                cm.postConcat(sat)
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(source, 0f, 0f, paint)
            }
            ScanFilterMode.GRAYSCALE -> {
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.25f
                val shift = -18f
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, shift,
                            0f, contrast, 0f, 0f, shift,
                            0f, 0f, contrast, 0f, shift,
                            0f, 0f, 0f, 1f, 0f,
                        )
                    )
                )
                paint.colorFilter = ColorMatrixColorFilter(cm)
                canvas.drawBitmap(source, 0f, 0f, paint)
            }
            ScanFilterMode.BLACK_WHITE -> {
                val w = source.width
                val h = source.height
                val pixels = IntArray(w * h)
                source.getPixels(pixels, 0, w, 0, 0, w, h)
                var sum = 0L
                for (p in pixels) sum += luminance(p)
                val mean = (sum / pixels.size.coerceAtLeast(1)).toInt()
                val threshold = (mean * 0.86f).toInt().coerceIn(75, 195)
                for (i in pixels.indices) {
                    val lum = luminance(pixels[i])
                    pixels[i] = if (lum >= threshold) Color.WHITE else Color.rgb(18, 20, 24)
                }
                out.setPixels(pixels, 0, w, 0, 0, w, h)
            }
            ScanFilterMode.ORIGINAL -> Unit
        }
        return out
    }

    private fun luminance(color: Int): Int {
        return (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
    }
}
