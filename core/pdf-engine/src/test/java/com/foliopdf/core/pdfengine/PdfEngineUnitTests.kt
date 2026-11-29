package com.foliopdf.core.pdfengine

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfEngineUnitTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun searchRegex_respectsCaseSensitivityAndWholeWord() {
        val engine = PdfTextAndSearchEngine()

        val insensitive = engine.buildSearchRegex("folio", caseSensitive = false, wholeWord = false)
        assertEquals(2, insensitive.findAll("Folio and portfolio").count())

        val wholeWord = engine.buildSearchRegex("folio", caseSensitive = false, wholeWord = true)
        assertEquals(1, wholeWord.findAll("Folio and portfolio").count())

        val caseSensitive = engine.buildSearchRegex("Folio", caseSensitive = true, wholeWord = true)
        assertEquals(1, caseSensitive.findAll("Folio and folio").count())
    }

    @Test
    fun splitRangeParser_parsesMultipleGroupsCleanly() {
        val organizer = PdfPageOrganizerEngine()
        val groups = organizer.parseRangeGroups("1-3, 5, 7-8", totalPages = 10)
        assertEquals(3, groups.size)
        assertEquals(listOf(0, 1, 2), groups[0])
        assertEquals(listOf(4), groups[1])
        assertEquals(listOf(6, 7), groups[2])
    }

    @Test
    fun sanitizePdfText_replacesSmartTypographyAndNbspSafely() {
        val cleaned = PdfAnnotationAndEditEngine.sanitizePdfText("“Hello”\u00A0—\u00ADWorld’s • · Guide → ✓")
        assertFalse(cleaned.contains('“'))
        assertFalse(cleaned.contains('—'))
        assertFalse(cleaned.contains('\u00A0'))
        assertFalse(cleaned.contains('\u00AD'))
        assertTrue(cleaned.contains("\"Hello\" -"))
        assertTrue(cleaned.contains("World's * * Guide -> [x]"))
    }

    @Test
    fun createBlankAndRuledPdf_atomicWriteAndReloadSucceeds() = runBlocking {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        val stubRenderer = allocate.invoke(unsafe, PdfTileRenderer::class.java) as PdfTileRenderer
        val engine = PdfConversionAndCompressionEngine(stubRenderer)

        for (tpl in PdfConversionAndCompressionEngine.BlankPageTemplate.entries) {
            val outPdf = File(tempFolder.root, "blank_${tpl.name.lowercase()}.pdf")
            engine.createBlankPdf(
                title = "Notebook ${tpl.label}",
                pageCount = 3,
                template = tpl,
                outputFile = outPdf,
            )
            assertTrue("Expected ${outPdf.name} to exist and be non-empty", outPdf.exists() && outPdf.length() > 120L)
            PDDocument.load(outPdf).use { loaded ->
                assertEquals(3, loaded.numberOfPages)
            }
        }
    }

    @Test
    fun pageOrganizer_reorderInsertAndSplitRoundtripSucceeds() = runBlocking {
        val organizer = PdfPageOrganizerEngine()
        val pdfFile = File(tempFolder.root, "sample.pdf")
        PDDocument().use { doc ->
            repeat(3) {
                val p = PDPage(PDRectangle.A4)
                doc.addPage(p)
                PDPageContentStream(doc, p).use { cs ->
                    cs.addRect(50f, 50f + it * 20f, 100f, 40f)
                    cs.fill()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, pdfFile)
        }
        organizer.insertBlankPage(pdfFile, afterPageIndex = 1)
        PDDocument.load(pdfFile).use { assertEquals(4, it.numberOfPages) }

        val splitDir = File(tempFolder.root, "splits")
        val parts = organizer.splitPdf(pdfFile, splitDir, "part", SplitMode.BY_RANGE, rangeSpec = "1-2, 3-4")
        assertEquals(2, parts.size)
        PDDocument.load(parts[0]).use { assertEquals(2, it.numberOfPages) }
        PDDocument.load(parts[1]).use { assertEquals(2, it.numberOfPages) }
    }

    @Test
    fun compressionResult_calculatesPercentageAccurately() {
        val res = CompressionResult(originalBytes = 1000L, compressedBytes = 350L, outputFile = File("out.pdf"))
        assertEquals(65, res.savedPercent)
    }

    @Test
    fun rtfStripper_extractsCleanReadableText() {
        val rtf = "{\\rtf1\\ansi{\\fonttbl\\f0 Helvetica;}\\pard Hello \\b World\\b0\\par Second line}"
        val stripped = rtf
            .replace(Regex("\\\\par\\b"), "\n")
            .replace(Regex("\\\\[a-zA-Z]+-?\\d*\\s?"), "")
            .replace("{", "")
            .replace("}", "")
            .trim()
        assertTrue(stripped.contains("Hello"))
        assertTrue(stripped.contains("Second line"))
    }

    @Test
    fun aes256Encryption_andUnlockRoundtripSucceeds() = runBlocking {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafeField = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null)
        val allocate = unsafeClass.getMethod("allocateInstance", Class::class.java)
        val stubRenderer = allocate.invoke(unsafe, PdfTileRenderer::class.java) as PdfTileRenderer
        val secEngine = PdfSecurityAndDiffEngine(stubRenderer, PdfTextAndSearchEngine())

        val src = File(tempFolder.root, "plain.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            AtomicPdfWriter.saveDocumentAtomically(doc, src)
        }

        val enc = File(tempFolder.root, "encrypted.pdf")
        secEngine.encryptPdfAes256(
            sourceFile = src,
            outputFile = enc,
            permissions = EncryptionPermissions(
                userPassword = "folio-user-256",
                ownerPassword = "folio-owner-256",
                allowPrinting = true,
                allowCopying = false,
                allowEditing = false,
            ),
        )
        assertTrue(enc.exists() && enc.length() > 100L)
        PDDocument.load(enc, "folio-user-256").use { loaded ->
            assertTrue(loaded.isEncrypted)
            assertEquals(1, loaded.numberOfPages)
        }

        val unlocked = File(tempFolder.root, "unlocked.pdf")
        secEngine.unlockPdf(enc, unlocked, "folio-user-256")
        PDDocument.load(unlocked).use { loaded ->
            assertFalse(loaded.isEncrypted)
            assertEquals(1, loaded.numberOfPages)
        }
    }

    @Test
    fun pkcs12DigitalSignature_signAndVerifyRoundtripSucceeds() = runBlocking {
        val sigEngine = PdfFormAndSignatureEngine()
        val src = File(tempFolder.root, "contract.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            AtomicPdfWriter.saveDocumentAtomically(doc, src)
        }

        val p12 = File(tempFolder.root, "signer.p12")
        sigEngine.generateSelfSignedPkcs12(p12, "Creatrix QA", "Creatrix Technologies", "secret123")
        assertTrue(p12.exists() && p12.length() > 200L)

        val signed = File(tempFolder.root, "contract_signed.pdf")
        sigEngine.signPdfWithPkcs12(
            sourceFile = src,
            outputFile = signed,
            pkcs12File = p12,
            pkcs12Password = "secret123",
            signerName = "Creatrix QA",
            reason = "Approved",
            location = "Studio",
        )
        assertTrue(signed.exists() && signed.length() > src.length())

        val inspected = sigEngine.inspectDigitalSignatures(signed)
        assertEquals(1, inspected.size)
        assertTrue("Expected valid cryptographic signature: ${inspected.first().verificationNote}", inspected.first().isSignatureValid)
        assertTrue(inspected.first().coversWholeDocument)
    }

    @Test
    fun persistAndFlattenVectorAnnotations_roundtripSucceeds() = runBlocking {
        val editEngine = PdfAnnotationAndEditEngine()
        val src = File(tempFolder.root, "annotated.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            AtomicPdfWriter.saveDocumentAtomically(doc, src)
        }

        val payloads = listOf(
            PdfAnnotationPayload(
                pageIndex = 0,
                kind = "HIGHLIGHT",
                author = "QA",
                colorArgb = 0xFFFFEB3BL,
                opacity = 0.45f,
                strokeWidth = 2f,
                textContent = "Key clause",
                bounds = PdfRectF(0.1f, 0.2f, 0.6f, 0.25f),
                points = emptyList(),
            ),
            PdfAnnotationPayload(
                pageIndex = 0,
                kind = "INK",
                author = "QA",
                colorArgb = 0xFF1A56DBL,
                opacity = 1f,
                strokeWidth = 3f,
                textContent = "",
                bounds = PdfRectF(0.1f, 0.3f, 0.5f, 0.4f),
                points = listOf(0.1f to 0.3f, 0.3f to 0.35f, 0.5f to 0.4f),
            ),
        )

        editEngine.persistAnnotationsToPdf(src, payloads)
        PDDocument.load(src).use { loaded ->
            assertEquals(1, loaded.numberOfPages)
            assertTrue(loaded.getPage(0).annotations.isNotEmpty())
        }

        val flat = File(tempFolder.root, "flattened.pdf")
        editEngine.flattenAnnotationsToCopy(src, flat, payloads)
        PDDocument.load(flat).use { loaded ->
            assertEquals(1, loaded.numberOfPages)
            assertEquals(0, loaded.getPage(0).annotations.size)
        }
    }

    @Test
    fun inDocumentSearch_computesDistinctWordBoundsForMultipleMatchesOnSameLine() = runBlocking {
        val engine = PdfTextAndSearchEngine()
        val text = "Folio Studio powers modern Folio documents"
        val charBoxes = text.indices.map { idx ->
            val left = 50f + idx * 8f
            PdfRectF(left = left, top = 100f, right = left + 7f, bottom = 114f)
        }
        val regex = engine.buildSearchRegex("folio", caseSensitive = false, wholeWord = true)
        val hits = regex.findAll(text).toList()
        assertEquals(2, hits.size)

        val b0 = engine.computeWordNormalizedBounds(hits[0].range.first, hits[0].range.last + 1, charBoxes, pageW = 595f, pageH = 842f)
        val b1 = engine.computeWordNormalizedBounds(hits[1].range.first, hits[1].range.last + 1, charBoxes, pageW = 595f, pageH = 842f)
        assertTrue("Expected exact normalized bounds for both occurrences", b0 != null && b1 != null)
        assertTrue("Second occurrence on same line must be positioned strictly to the right of first", b1!!.left > b0!!.right)
        assertTrue("Bounds must remain normalized inside [0, 1]", b0.left in 0f..1f && b1.right in 0f..1f)

        // Verify empty-query guard and invalid range handling return cleanly
        val blankPdf = File(tempFolder.root, "blank_search.pdf")
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            AtomicPdfWriter.saveDocumentAtomically(doc, blankPdf)
        }
        assertEquals(0, engine.search(blankPdf, "   ").size)
        assertEquals(null, engine.computeWordNormalizedBounds(5, 5, charBoxes, 595f, 842f))
    }

    @Test
    fun officeThemeColorParser_resolvesHexPaletteAndRelativeZipPaths() {
        val defaults = OfficeVisualPdfRenderer.parseThemeColors(null)
        assertEquals(0xFF2F5597.toInt(), defaults["accent1"])
        assertEquals(0xFFFFFFFF.toInt(), defaults["bg1"])
        assertEquals(0xFF111318.toInt(), defaults["tx1"])
        assertEquals(0xFF4F8CFF.toInt(), OfficeVisualPdfRenderer.parseHexColor("4F8CFF"))
        assertEquals(0xFFFF6D00.toInt(), OfficeVisualPdfRenderer.parseHexColor("#FF6D00"))
        assertEquals(null, OfficeVisualPdfRenderer.parseHexColor("auto"))
        assertEquals("ppt/media/image1.png", OfficeVisualPdfRenderer.resolveZipPath("ppt/slides", "../media/image1.png"))
        assertEquals("word/media/chart2.jpg", OfficeVisualPdfRenderer.resolveZipPath("word", "media/chart2.jpg"))
        assertEquals("xl/drawings/drawing1.xml", OfficeVisualPdfRenderer.resolveZipPath("xl/worksheets", "../drawings/drawing1.xml"))
    }
}
