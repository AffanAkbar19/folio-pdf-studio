package com.foliopdf.core.pdfengine

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

/**
 * Hardened archive, XML, and filename sanitizer:
 * - Blocks Zip Slip path traversal (`../`, leading slashes, null bytes, canonical root escape)
 * - Blocks decompression bombs (caps entry count, per-entry uncompressed size, and total inflated bytes)
 * - Blocks XXE & entity expansion attacks (`<!DOCTYPE` / `<!ENTITY` rejection + safe XmlPullParser features)
 */
object SafeArchiveParser {

    const val MAX_ZIP_ENTRIES = 1_500
    const val MAX_SINGLE_ENTRY_BYTES = 20L * 1024L * 1024L // 20 MB per entry
    const val MAX_TOTAL_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L // 64 MB total archive

    private val DOCTYPE_OR_ENTITY_REGEX = Regex("<!\\s*(DOCTYPE|ENTITY)\\b", RegexOption.IGNORE_CASE)

    /**
     * Validates a ZIP entry name against Zip Slip / path traversal attacks using both lexical checks
     * and canonical path containment against a virtual extraction root.
     */
    fun validateZipEntryName(rawName: String): String {
        if (rawName.isBlank()) throw SecurityException("Empty archive entry name")
        if (rawName.indexOf('\u0000') >= 0) throw SecurityException("Null byte in archive entry")
        val normalized = rawName.replace('\\', '/')
        if (normalized.startsWith("/") || normalized.startsWith("~")) {
            throw SecurityException("Absolute path not permitted in archive entry: $rawName")
        }
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw SecurityException("Path traversal not permitted in archive entry: $rawName")
        }
        val virtualRoot = File(System.getProperty("java.io.tmpdir") ?: ".", "folio_zip_guard").canonicalFile
        val resolved = File(virtualRoot, normalized).canonicalFile
        val rootPath = virtualRoot.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
        if (!resolved.path.startsWith(rootPath) && resolved.path != virtualRoot.path) {
            throw SecurityException("Archive entry escapes extraction root: $rawName")
        }
        return normalized
    }

    /**
     * Safely inflates ZIP entries into memory with strict Zip Slip and decompression bomb limits.
     */
    fun readZipEntriesSafely(
        file: File,
        maxEntries: Int = MAX_ZIP_ENTRIES,
        maxSingleEntryBytes: Long = MAX_SINGLE_ENTRY_BYTES,
        maxTotalBytes: Long = MAX_TOTAL_UNCOMPRESSED_BYTES,
    ): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(8192)

        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > maxEntries) {
                    throw SecurityException("Archive exceeds safe entry count limit ($maxEntries)")
                }
                val safeName = validateZipEntryName(entry.name)
                if (!entry.isDirectory) {
                    val declaredSize = entry.size
                    if (declaredSize > maxSingleEntryBytes) {
                        throw SecurityException("Archive entry exceeds safe size limit: $safeName")
                    }
                    val baos = ByteArrayOutputStream()
                    var entryBytes = 0L
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        entryBytes += read
                        totalBytes += read
                        if (entryBytes > maxSingleEntryBytes) {
                            throw SecurityException("Decompression limit exceeded for entry: $safeName")
                        }
                        if (totalBytes > maxTotalBytes) {
                            throw SecurityException("Archive total uncompressed size limit exceeded")
                        }
                        baos.write(buffer, 0, read)
                    }
                    map[safeName] = baos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    /**
     * Safely peeks ZIP entry names (for OOXML magic detection) with strict entry count & Zip Slip guards.
     */
    fun peekZipEntryNamesSafely(file: File, maxEntries: Int = 256): List<String> {
        val names = mutableListOf<String>()
        var count = 0
        ZipInputStream(file.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && count < maxEntries) {
                count++
                names.add(validateZipEntryName(entry.name))
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return names
    }

    /**
     * Creates an XXE-hardened XmlPullParser. Rejects XML containing external DTD/ENTITY declarations
     * and disables external entity processing features.
     */
    fun newSafeXmlPullParser(xmlBytes: ByteArray): XmlPullParser {
        val headSample = String(xmlBytes, 0, minOf(xmlBytes.size, 4096), Charsets.UTF_8)
        if (DOCTYPE_OR_ENTITY_REGEX.containsMatchIn(headSample)) {
            throw SecurityException("XML DOCTYPE/ENTITY declarations are forbidden")
        }
        val parser = runCatching { Xml.newPullParser() }.getOrElse {
            XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = false
                isValidating = false
            }.newPullParser()
        }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_VALIDATION, false) }
        runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false) }
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        return parser
    }

    /**
     * Sanitizes untrusted external filenames/display names against path traversal, null bytes,
     * control characters, and excessive length.
     */
    fun sanitizeFilename(raw: String?, fallback: String = "Document", maxLength: Int = 96): String {
        if (raw.isNullOrBlank()) return fallback
        val stripped = raw
            .replace("\u0000", "")
            .replace(Regex("[\\x00-\\x1F\\x7F]+"), "_")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .replace(Regex("_+"), "_")
            .trim(' ', '.', '_')
            .take(maxLength)
        return stripped.ifBlank { fallback }
    }
}
