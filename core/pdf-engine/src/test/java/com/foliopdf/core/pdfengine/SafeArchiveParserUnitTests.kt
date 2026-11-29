package com.foliopdf.core.pdfengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SafeArchiveParserUnitTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun validateZipEntryName_blocksZipSlipAndTraversal() {
        val malicious = listOf(
            "../../etc/passwd",
            "word/../../../evil.xml",
            "/absolute/path.xml",
            "\\windows\\system32\\cmd.exe",
            "bad\u0000name.xml",
            "",
        )
        for (bad in malicious) {
            try {
                SafeArchiveParser.validateZipEntryName(bad)
                fail("Expected SecurityException for malicious ZIP entry: $bad")
            } catch (_: SecurityException) {
                // Expected
            }
        }
        assertEquals("word/document.xml", SafeArchiveParser.validateZipEntryName("word/document.xml"))
    }

    @Test
    fun readZipEntriesSafely_blocksDecompressionBombLimits() {
        val zipFile = File(tempFolder.root, "bomb.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("word/big.xml"))
            zos.write(ByteArray(4096) { 'A'.code.toByte() })
            zos.closeEntry()
        }

        // Strict tiny limit triggers SecurityException
        try {
            SafeArchiveParser.readZipEntriesSafely(
                file = zipFile,
                maxEntries = 10,
                maxSingleEntryBytes = 1024L,
                maxTotalBytes = 2048L,
            )
            fail("Expected SecurityException when entry exceeds maxSingleEntryBytes")
        } catch (_: SecurityException) {
            // Expected
        }

        // Reasonable limit succeeds
        val entries = SafeArchiveParser.readZipEntriesSafely(zipFile)
        assertTrue(entries.containsKey("word/big.xml"))
        assertEquals(4096, entries["word/big.xml"]?.size)
    }

    @Test
    fun newSafeXmlPullParser_rejectsDoctypeAndXxe() {
        val xxe = """<?xml version="1.0"?><!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]><root>&xxe;</root>""".toByteArray()
        try {
            SafeArchiveParser.newSafeXmlPullParser(xxe)
            fail("Expected SecurityException on XML DOCTYPE/ENTITY")
        } catch (_: SecurityException) {
            // Expected
        }
    }

    @Test
    fun sanitizeFilename_stripsTraversalAndControlChars() {
        assertEquals("report.pdf", SafeArchiveParser.sanitizeFilename("../../secret/report.pdf"))
        assertEquals("clean_name", SafeArchiveParser.sanitizeFilename("clean\u0000\nname"))
        assertEquals("Document", SafeArchiveParser.sanitizeFilename("...///", fallback = "Document"))
    }
}
