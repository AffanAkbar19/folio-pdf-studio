package com.foliopdf.core.pdfengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * High-performance, OOM-safe, tile-capable PDF page renderer backed by Android native PdfRenderer (PDFium)
 * with LRU bitmap caching and transparent decryption support for password-protected PDFs.
 *
 * NOTE: Android's native PdfRenderer.Page.render() strictly requires Bitmap.Config.ARGB_8888;
 * passing RGB_565 throws IllegalArgumentException("Unsupported pixel format"). Every render
 * path below strictly allocates ARGB_8888 bitmaps.
 */
@Singleton
class PdfTileRenderer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val renderMutex = Mutex()
    private var currentFilePath: String? = null
    private var activeRenderFile: File? = null
    private var tempUnlockedFile: File? = null
    private var parcelFd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var cachedDimensions: List<PdfPageDimension> = emptyList()

    init {
        runCatching {
            if (!PDFBoxResourceLoader.isReady()) {
                PDFBoxResourceLoader.init(context.applicationContext)
            }
        }
    }

    // Cap tile & page bitmap cache to 1/8th of available heap (max 64MB) to guarantee OOM-free 1,000+ page browsing
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L).toInt().coerceIn(8 * 1024, 64 * 1024)

    private val pageCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun openDocument(
        file: File,
        password: String? = null,
        forceReload: Boolean = false,
    ): List<PdfPageDimension> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 16L) {
            throw IOException("PDF file is missing or empty")
        }
        renderMutex.withLock {
            if (!forceReload && currentFilePath == file.absolutePath && renderer != null && cachedDimensions.isNotEmpty()) {
                return@withLock cachedDimensions
            }
            closeLocked()

            val fileToRender = if (!password.isNullOrEmpty()) {
                PdfCryptoBootstrap.ensureFullBouncyCastle()
                val unlocked = File(context.cacheDir, "unlocked_${file.name.hashCode()}_${System.nanoTime()}.pdf")
                try {
                    PDDocument.load(file, password).use { doc ->
                        doc.isAllSecurityToBeRemoved = true
                        doc.save(unlocked)
                    }
                } catch (t: Throwable) {
                    runCatching { unlocked.delete() }
                    throw t
                }
                tempUnlockedFile = unlocked
                unlocked
            } else {
                file
            }

            val pfd = ParcelFileDescriptor.open(fileToRender, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = try {
                PdfRenderer(pfd)
            } catch (sec: SecurityException) {
                runCatching { pfd.close() }
                throw PdfPasswordRequiredException("Password required to open this PDF", sec)
            } catch (t: Throwable) {
                runCatching { pfd.close() }
                throw t
            }

            if (pdfRenderer.pageCount <= 0) {
                runCatching { pdfRenderer.close() }
                runCatching { pfd.close() }
                throw IOException("PDF contains no readable pages")
            }

            parcelFd = pfd
            renderer = pdfRenderer
            currentFilePath = file.absolutePath
            activeRenderFile = fileToRender

            val dims = ArrayList<PdfPageDimension>(pdfRenderer.pageCount)
            for (i in 0 until pdfRenderer.pageCount) {
                pdfRenderer.openPage(i).use { page ->
                    dims.add(
                        PdfPageDimension(
                            pageIndex = i,
                            widthPt = page.width.toFloat().coerceAtLeast(72f),
                            heightPt = page.height.toFloat().coerceAtLeast(72f),
                            rotation = 0,
                        )
                    )
                }
            }
            cachedDimensions = dims
            dims
        }
    }

    fun clearCache() {
        pageCache.evictAll()
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        password: String? = null,
        highQuality: Boolean = true,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 16L) return@withContext null
        val clampedWidth = targetWidthPx.coerceIn(96, if (highQuality) 2400 else 1080)
        val cacheKey = "${file.absolutePath}|${file.lastModified()}|p$pageIndex|w$clampedWidth"
        pageCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        try {
            renderMutex.withLock {
                if (currentFilePath != file.absolutePath || renderer == null) {
                    openDocumentInternal(file, password)
                }
                val r = renderer ?: return@withLock null
                if (pageIndex !in 0 until r.pageCount) return@withLock null

                r.openPage(pageIndex).use { page ->
                    val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val targetHeight = (clampedWidth * aspect).toInt().coerceIn(96, 3600)
                    // Android PdfRenderer.Page.render() strictly requires ARGB_8888
                    val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageCache.put(cacheKey, bitmap)
                    bitmap
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Tile-based progressive high-DPI region rendering for zoomed viewing without allocating giant bitmaps.
     */
    suspend fun renderTile(
        file: File,
        pageIndex: Int,
        zoomScale: Float,
        normalizedViewport: PdfRectF,
        outputWidthPx: Int,
        outputHeightPx: Int,
        password: String? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 16L) return@withContext null
        val w = outputWidthPx.coerceIn(128, 2048)
        val h = outputHeightPx.coerceIn(128, 2048)
        val tileKey = "${file.absolutePath}|${file.lastModified()}|t$pageIndex|z${"%.2f".format(zoomScale)}|${"%.3f".format(normalizedViewport.left)}_${"%.3f".format(normalizedViewport.top)}_${w}x$h"
        pageCache.get(tileKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        try {
            renderMutex.withLock {
                if (currentFilePath != file.absolutePath || renderer == null) {
                    openDocumentInternal(file, password)
                }
                val r = renderer ?: return@withLock null
                if (pageIndex !in 0 until r.pageCount) return@withLock null

                r.openPage(pageIndex).use { page ->
                    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)

                    val viewportWidthFrac = (normalizedViewport.right - normalizedViewport.left).coerceAtLeast(0.05f)
                    val viewportHeightFrac = (normalizedViewport.bottom - normalizedViewport.top).coerceAtLeast(0.05f)
                    val fullWidth = w / viewportWidthFrac
                    val fullHeight = h / viewportHeightFrac

                    val scaleX = fullWidth / page.width.toFloat().coerceAtLeast(1f)
                    val scaleY = fullHeight / page.height.toFloat().coerceAtLeast(1f)

                    val matrix = Matrix().apply {
                        postScale(scaleX, scaleY)
                        postTranslate(-normalizedViewport.left * fullWidth, -normalizedViewport.top * fullHeight)
                    }

                    page.render(
                        bitmap,
                        Rect(0, 0, w, h),
                        matrix,
                        PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                    )
                    pageCache.put(tileKey, bitmap)
                    bitmap
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun renderThumbnail(
        file: File,
        pageIndex: Int,
        maxWidthPx: Int = 260,
        password: String? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 32L) return@withContext null
        val clampedWidth = maxWidthPx.coerceIn(72, 480)
        val cacheKey = "thumb|${file.absolutePath}|${file.lastModified()}|p$pageIndex|w$clampedWidth"
        pageCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        // Isolated standalone PdfRenderer session so Workspace thumbnails NEVER close or corrupt an open Reader session!
        var tempUnlocked: File? = null
        try {
            val targetFile = if (!password.isNullOrEmpty()) {
                PdfCryptoBootstrap.ensureFullBouncyCastle()
                File(context.cacheDir, "thumb_unlock_${System.nanoTime()}.pdf").also { out ->
                    tempUnlocked = out
                    PDDocument.load(file, password).use { doc ->
                        doc.isAllSecurityToBeRemoved = true
                        doc.save(out)
                    }
                }
            } else {
                file
            }

            ParcelFileDescriptor.open(targetFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { isolatedRenderer ->
                    if (pageIndex !in 0 until isolatedRenderer.pageCount) return@withContext null
                    isolatedRenderer.openPage(pageIndex).use { page ->
                        val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                        val targetHeight = (clampedWidth * aspect).toInt().coerceIn(72, 720)
                        // Android PdfRenderer.Page.render() strictly requires ARGB_8888
                        val bitmap = Bitmap.createBitmap(clampedWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pageCache.put(cacheKey, bitmap)
                        bitmap
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            tempUnlocked?.let { runCatching { it.delete() } }
        }
    }

    suspend fun renderStandalonePageForExport(
        file: File,
        pageIndex: Int,
        dpi: Int = 200,
        password: String? = null,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() < 16L) return@withContext null
        val tempUnlocked = if (!password.isNullOrEmpty()) {
            PdfCryptoBootstrap.ensureFullBouncyCastle()
            File(context.cacheDir, "export_unlock_${System.nanoTime()}.pdf").also { out ->
                PDDocument.load(file, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(out)
                }
            }
        } else {
            null
        }
        try {
            val target = tempUnlocked ?: file
            ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { r ->
                    if (pageIndex !in 0 until r.pageCount) return@withContext null
                    r.openPage(pageIndex).use { page ->
                        val scale = dpi / 72f
                        val width = (page.width * scale).toInt().coerceIn(200, 3600)
                        val height = (page.height * scale).toInt().coerceIn(200, 4800)
                        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        bmp
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            tempUnlocked?.let { runCatching { it.delete() } }
        }
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            closeLocked()
        }
    }

    private fun openDocumentInternal(file: File, password: String?) {
        closeLocked()
        val fileToRender = if (!password.isNullOrEmpty()) {
            PdfCryptoBootstrap.ensureFullBouncyCastle()
            val unlocked = File(context.cacheDir, "unlocked_${file.name.hashCode()}_${System.nanoTime()}.pdf")
            try {
                PDDocument.load(file, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(unlocked)
                }
            } catch (t: Throwable) {
                runCatching { unlocked.delete() }
                throw t
            }
            tempUnlockedFile = unlocked
            unlocked
        } else {
            file
        }
        val pfd = ParcelFileDescriptor.open(fileToRender, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdfRenderer = try {
            PdfRenderer(pfd)
        } catch (t: Throwable) {
            runCatching { pfd.close() }
            throw t
        }
        parcelFd = pfd
        renderer = pdfRenderer
        currentFilePath = file.absolutePath
        activeRenderFile = fileToRender
    }

    private fun closeLocked() {
        runCatching { renderer?.close() }
        runCatching { parcelFd?.close() }
        renderer = null
        parcelFd = null
        currentFilePath = null
        activeRenderFile = null
        cachedDimensions = emptyList()
        tempUnlockedFile?.let { runCatching { it.delete() } }
        tempUnlockedFile = null
    }
}

class PdfPasswordRequiredException(message: String, cause: Throwable? = null) : Exception(message, cause)
