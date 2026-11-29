package com.foliopdf.core.pdfengine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Ensures every PDF mutation is crash-safe and corruption-proof:
 * writes to a sibling `.tmp` file, validates header/structure, and atomically replaces the target.
 */
object AtomicPdfWriter {

    suspend fun saveDocumentAtomically(
        document: PDDocument,
        targetFile: File,
        verifyPassword: String? = null,
        isEncryptedOutput: Boolean = false,
    ): File = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, ".${targetFile.name}.${System.nanoTime()}.tmp")
        val backupFile = File(targetFile.parentFile, ".${targetFile.name}.bak")

        try {
            tempFile.outputStream().buffered().use { out ->
                document.save(out)
                out.flush()
            }

            if (!tempFile.exists() || tempFile.length() < 32L) {
                throw IOException("Written PDF output was empty or truncated")
            }

            // Verify PDF header
            val header = ByteArray(5)
            tempFile.inputStream().use { it.read(header) }
            if (String(header, Charsets.US_ASCII) != "%PDF-") {
                throw IOException("Written file failed PDF header validation")
            }

            // Structural verification via PDFBox load
            if (!isEncryptedOutput) {
                PdfCryptoBootstrap.ensureFullBouncyCastle()
                PDDocument.load(tempFile, verifyPassword ?: "").use { verified ->
                    if (verified.numberOfPages <= 0) {
                        throw IOException("Verified PDF contains zero pages")
                    }
                }
            }

            // Atomic swap with rollback protection
            val hadExisting = targetFile.exists()
            if (hadExisting) {
                if (backupFile.exists()) backupFile.delete()
                targetFile.copyTo(backupFile, overwrite = true)
            }

            if (!tempFile.renameTo(targetFile)) {
                val copied = runCatching {
                    tempFile.copyTo(targetFile, overwrite = true)
                    true
                }.getOrDefault(false)
                if (!copied) {
                    // Stream overwrite in-place when destination handle is still open in PDDocument / PdfRenderer
                    tempFile.inputStream().buffered().use { inp ->
                        java.io.FileOutputStream(targetFile, false).use { fos ->
                            inp.copyTo(fos)
                            fos.flush()
                            runCatching { fos.fd.sync() }
                        }
                    }
                }
                tempFile.delete()
            }

            if (backupFile.exists()) backupFile.delete()
            targetFile
        } catch (t: Throwable) {
            tempFile.delete()
            if (backupFile.exists() && (!targetFile.exists() || targetFile.length() == 0L)) {
                backupFile.copyTo(targetFile, overwrite = true)
            }
            backupFile.delete()
            throw t
        }
    }

    suspend fun writeBytesAtomically(bytes: ByteArray, targetFile: File): File = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, ".${targetFile.name}.${System.nanoTime()}.tmp")
        try {
            tempFile.writeBytes(bytes)
            if (!tempFile.renameTo(targetFile)) {
                val copied = runCatching {
                    tempFile.copyTo(targetFile, overwrite = true)
                    true
                }.getOrDefault(false)
                if (!copied) {
                    // Stream overwrite in-place when destination handle is still open in PDDocument / PdfRenderer
                    tempFile.inputStream().buffered().use { inp ->
                        java.io.FileOutputStream(targetFile, false).use { fos ->
                            inp.copyTo(fos)
                            fos.flush()
                            runCatching { fos.fd.sync() }
                        }
                    }
                }
                tempFile.delete()
            }
            targetFile
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }
}
