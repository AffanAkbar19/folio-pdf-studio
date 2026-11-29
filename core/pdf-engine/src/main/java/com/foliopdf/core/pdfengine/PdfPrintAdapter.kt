package com.foliopdf.core.pdfengine

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Native Android System Printing (`PrintManager` + `PrintDocumentAdapter`) for printing any PDF
 * directly to wireless/network printers or "Save as PDF". Transparently handles password-protected
 * PDFs via an ephemeral cache copy that is immediately deleted in [onFinish].
 */
object FolioPdfPrintManager {

    fun printPdf(
        context: Context,
        pdfFile: File,
        jobName: String,
        password: String? = null,
    ): Boolean {
        if (!pdfFile.exists() || pdfFile.length() == 0L) return false
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val cleanName = SafeArchiveParser.sanitizeFilename(jobName, "Folio_Document")
        val adapter = FolioPdfPrintDocumentAdapter(
            context = context.applicationContext,
            sourcePdf = pdfFile,
            documentName = "$cleanName.pdf",
            password = password,
        )
        printManager.print("Folio — $cleanName", adapter, PrintAttributes.Builder().build())
        return true
    }

    private class FolioPdfPrintDocumentAdapter(
        private val context: Context,
        private val sourcePdf: File,
        private val documentName: String,
        private val password: String?,
    ) : PrintDocumentAdapter() {

        private var tempUnlocked: File? = null
        private var resolvedFile: File = sourcePdf

        override fun onStart() {
            super.onStart()
            if (!password.isNullOrEmpty()) {
                runCatching {
                    PdfCryptoBootstrap.ensureFullBouncyCastle()
                    val tmp = File(context.cacheDir, "print_tmp_${System.nanoTime()}.pdf")
                    PDDocument.load(sourcePdf, password).use { doc ->
                        doc.isAllSecurityToBeRemoved = true
                        doc.save(tmp)
                    }
                    tempUnlocked = tmp
                    resolvedFile = tmp
                }
            }
        }

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            if (!resolvedFile.exists() || resolvedFile.length() == 0L) {
                callback.onLayoutFailed("Document is unavailable for printing.")
                return
            }
            val info = PrintDocumentInfo.Builder(documentName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                .build()
            callback.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            try {
                FileInputStream(resolvedFile).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback.onWriteCancelled()
                                return
                            }
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (t: Throwable) {
                callback.onWriteFailed(t.message ?: "Unable to stream PDF to printer")
            }
        }

        override fun onFinish() {
            tempUnlocked?.let { runCatching { it.delete() } }
            tempUnlocked = null
            super.onFinish()
        }
    }
}
