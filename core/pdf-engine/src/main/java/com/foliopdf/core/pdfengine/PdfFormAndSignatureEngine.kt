package com.foliopdf.core.pdfengine

import android.graphics.BitmapFactory
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDListBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Interactive AcroForms engine, Fill & Sign signature placement, and cryptographic PKCS#12 (.p12/.pfx)
 * digital signature creation & validity verification using BouncyCastle + PDFBox incremental signing.
 */
@Singleton
class PdfFormAndSignatureEngine @Inject constructor() {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    private fun ensureBouncyCastleProvider(): java.security.Provider =
        PdfCryptoBootstrap.ensureFullBouncyCastle()

    // =========================================================================
    // 1. INTERACTIVE ACROFORMS
    // =========================================================================

    suspend fun readFormFields(file: File, password: String? = null): List<PdfFormFieldInfo> =
        withContext(Dispatchers.IO) {
            PDDocument.load(file, password ?: "").use { doc ->
                val acroForm = doc.documentCatalog?.acroForm ?: return@withContext emptyList()
                val fields = mutableListOf<PdfFormFieldInfo>()
                for (field in acroForm.fieldTree) {
                    if (field.widgets.isEmpty()) continue
                    val widget = field.widgets.firstOrNull()
                    val pageIdx = widget?.page?.let { doc.pages.indexOf(it).coerceAtLeast(0) } ?: 0
                    val pageBox = widget?.page?.let { it.cropBox ?: it.mediaBox }
                    val bounds = if (widget?.rectangle != null && pageBox != null) {
                        PdfAnnotationAndEditEngine.fromPdfRect(widget.rectangle, pageBox)
                    } else null

                    val type = when (field) {
                        is PDTextField -> PdfFieldType.TEXT
                        is PDCheckBox -> PdfFieldType.CHECKBOX
                        is PDRadioButton -> PdfFieldType.RADIO
                        is PDComboBox -> PdfFieldType.DROPDOWN
                        is PDListBox -> PdfFieldType.LIST
                        is PDSignatureField -> PdfFieldType.SIGNATURE
                        else -> PdfFieldType.OTHER
                    }

                    val options = when (field) {
                        is PDChoice -> field.options ?: emptyList()
                        is PDRadioButton -> field.onValues?.toList() ?: emptyList()
                        else -> emptyList()
                    }

                    val currentValue = when (field) {
                        is PDCheckBox -> if (field.isChecked) "Yes" else "Off"
                        else -> field.valueAsString.orEmpty()
                    }

                    fields.add(
                        PdfFormFieldInfo(
                            fullyQualifiedName = field.fullyQualifiedName,
                            displayLabel = field.alternateFieldName?.takeIf { it.isNotBlank() } ?: field.partialName ?: field.fullyQualifiedName,
                            type = type,
                            value = currentValue,
                            options = options,
                            isReadOnly = field.isReadOnly,
                            pageIndex = pageIdx,
                            boundsNormalized = bounds,
                        )
                    )
                }
                fields
            }
        }

    suspend fun fillFormFields(
        file: File,
        valuesByFieldName: Map<String, String>,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val acroForm = doc.documentCatalog?.acroForm
                ?: throw IllegalStateException("This PDF does not contain interactive AcroForm fields")
            acroForm.needAppearances = true

            for ((name, rawValue) in valuesByFieldName) {
                val field = acroForm.getField(name) ?: continue
                if (field.isReadOnly) continue
                runCatching {
                    when (field) {
                        is PDCheckBox -> {
                            val checked = rawValue.equals("true", true) || rawValue.equals("yes", true) || rawValue == "1"
                            if (checked) field.check() else field.unCheck()
                        }
                        is PDRadioButton -> {
                            if (rawValue.isNotBlank()) field.value = rawValue
                        }
                        is PDChoice -> {
                            if (rawValue.isNotBlank()) field.setValue(rawValue)
                        }
                        else -> {
                            field.setValue(rawValue)
                        }
                    }
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun resetFormFields(file: File, password: String? = null): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val acroForm = doc.documentCatalog?.acroForm ?: return@withContext file
            for (field in acroForm.fieldTree) {
                if (field.isReadOnly) continue
                runCatching {
                    when (field) {
                        is PDCheckBox -> field.unCheck()
                        is PDTextField -> field.value = ""
                        is PDChoice -> field.setValue(emptyList<String>())
                        else -> field.setValue("")
                    }
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    suspend fun exportFormDataJson(file: File, outputFile: File, password: String? = null): File {
        val fields = readFormFields(file, password)
        val map = fields.associate { it.fullyQualifiedName to it.value }
        return AtomicPdfWriter.writeBytesAtomically(json.encodeToString(map).toByteArray(Charsets.UTF_8), outputFile)
    }

    suspend fun importFormDataJson(file: File, jsonFile: File, password: String? = null): File {
        val map = json.decodeFromString<Map<String, String>>(jsonFile.readText(Charsets.UTF_8))
        return fillFormFields(file, map, password)
    }

    // =========================================================================
    // 2. FILL & SIGN VISUAL SIGNATURE / AUTOFILL STAMPING
    // =========================================================================

    suspend fun stampVisualSignature(
        file: File,
        pageIndex: Int,
        signatureImageFile: File,
        boundsNormalized: PdfRectF,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val bmp = BitmapFactory.decodeFile(signatureImageFile.absolutePath)
            ?: throw IllegalArgumentException("Signature image could not be decoded")
        try {
            PDDocument.load(file, password ?: "").use { doc ->
                val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
                val box = page.cropBox ?: page.mediaBox
                val rect = PdfAnnotationAndEditEngine.toPdfRect(boundsNormalized, box)
                val pdImg = LosslessFactory.createFromImage(doc, bmp)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.drawImage(pdImg, rect.lowerLeftX, rect.lowerLeftY, rect.width.coerceAtLeast(48f), rect.height.coerceAtLeast(20f))
                }
                AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
            }
        } finally {
            bmp.recycle()
        }
    }

    suspend fun stampAutofillText(
        file: File,
        pageIndex: Int,
        text: String,
        normalizedX: Float,
        normalizedY: Float,
        fontSizePt: Float = 11f,
        password: String? = null,
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(file, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1))
            val box = page.cropBox ?: page.mediaBox
            val x = box.lowerLeftX + normalizedX.coerceIn(0.02f, 0.92f) * box.width
            val y = box.upperRightY - normalizedY.coerceIn(0.04f, 0.96f) * box.height
            val font = PDType1Font.HELVETICA
            val safeText = PdfAnnotationAndEditEngine.filterEncodableForFont(
                PdfAnnotationAndEditEngine.sanitizePdfText(text),
                font,
            ).replace('\n', ' ').trim()
            if (safeText.isNotEmpty()) {
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.beginText()
                    cs.setFont(font, fontSizePt)
                    cs.setNonStrokingColor(0.08f, 0.10f, 0.14f)
                    cs.newLineAtOffset(x, y)
                    runCatching { cs.showText(safeText) }
                    cs.endText()
                }
            }
            AtomicPdfWriter.saveDocumentAtomically(doc, file, verifyPassword = password)
        }
    }

    // =========================================================================
    // 3. CRYPTOGRAPHIC PKCS#12 (.p12 / .pfx) DIGITAL SIGNATURES & VERIFICATION
    // =========================================================================

    suspend fun signPdfWithPkcs12(
        sourceFile: File,
        outputFile: File,
        pkcs12File: File,
        pkcs12Password: String,
        signerName: String,
        reason: String,
        location: String,
        pdfPassword: String? = null,
    ): File = withContext(Dispatchers.IO) {
        val bcProvider = ensureBouncyCastleProvider()
        val ks = KeyStore.getInstance("PKCS12")
        pkcs12File.inputStream().use { ks.load(it, pkcs12Password.toCharArray()) }
        val alias = ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
            ?: throw IllegalArgumentException("No private key entry found in PKCS#12 certificate")
        val privateKey = ks.getKey(alias, pkcs12Password.toCharArray()) as PrivateKey
        val chain = ks.getCertificateChain(alias).map { it as X509Certificate }
        val signingCert = chain.first()

        val signerInterface = SignatureInterface { content: InputStream ->
            val dataBytes = content.readBytes()
            val gen = CMSSignedDataGenerator()
            val sigAlg = if (privateKey.algorithm.equals("EC", ignoreCase = true)) "SHA256withECDSA" else "SHA256withRSA"
            val contentSigner = JcaContentSignerBuilder(sigAlg).setProvider(bcProvider).build(privateKey)
            gen.addSignerInfoGenerator(
                JcaSignerInfoGeneratorBuilder(JcaDigestCalculatorProviderBuilder().setProvider(bcProvider).build())
                    .build(contentSigner, signingCert)
            )
            gen.addCertificates(JcaCertStore(chain))
            val signedData = gen.generate(CMSProcessableByteArray(dataBytes), false)
            signedData.encoded
        }

        val tempOut = File(outputFile.parentFile, ".signed_${System.nanoTime()}.tmp")
        try {
            PDDocument.load(sourceFile, pdfPassword ?: "").use { doc ->
                val pdSig = PDSignature().apply {
                    setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
                    setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED)
                    name = signerName.ifBlank { signingCert.subjectX500Principal.name }
                    setReason(reason.ifBlank { "Digitally signed in Folio PDF Studio" })
                    setLocation(location.ifBlank { "Mobile Device" })
                    signDate = Calendar.getInstance()
                }
                doc.addSignature(pdSig, signerInterface)
                FileOutputStream(tempOut).use { fos ->
                    doc.saveIncremental(fos)
                }
            }
            if (!tempOut.renameTo(outputFile)) {
                tempOut.copyTo(outputFile, overwrite = true)
                tempOut.delete()
            }
            outputFile
        } catch (t: Throwable) {
            tempOut.delete()
            throw t
        }
    }

    /**
     * Inspects all digital signatures embedded in a PDF and cryptographically verifies CMS integrity and byte ranges.
     */
    suspend fun inspectDigitalSignatures(file: File, password: String? = null): List<PdfSignatureInfo> =
        withContext(Dispatchers.IO) {
            val bcProvider = ensureBouncyCastleProvider()
            val fileBytes = file.readBytes()
            PDDocument.load(file, password ?: "").use { doc ->
                doc.signatureDictionaries.map { sig ->
                    var certSubject = "Unknown"
                    var certIssuer = "Unknown"
                    var validFrom: Long? = null
                    var validTo: Long? = null
                    var verified = false
                    var note = "Unverified"

                    val byteRange = sig.byteRange
                    val coversWhole = byteRange != null && byteRange.size == 4 &&
                        (byteRange[2] + byteRange[3]).toLong() >= fileBytes.size.toLong() - 8L

                    runCatching {
                        val signedContent = sig.getSignedContent(fileBytes)
                        val cmsBytes = sig.getContents(fileBytes)
                        val cms = CMSSignedData(CMSProcessableByteArray(signedContent), cmsBytes)
                        val certStore = cms.certificates
                        val signerInfo = cms.signerInfos.signers.firstOrNull()
                        if (signerInfo != null) {
                            @Suppress("UNCHECKED_CAST")
                            val matches = certStore.getMatches(signerInfo.sid as org.bouncycastle.util.Selector<X509CertificateHolder>)
                            val holder = matches.firstOrNull()
                            if (holder != null) {
                                val x509 = JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(holder)
                                certSubject = x509.subjectX500Principal.name
                                certIssuer = x509.issuerX500Principal.name
                                validFrom = x509.notBefore.time
                                validTo = x509.notAfter.time
                                val verifier = JcaSimpleSignerInfoVerifierBuilder().setProvider(bcProvider).build(x509)
                                verified = signerInfo.verify(verifier)
                                note = when {
                                    verified && coversWhole -> "Cryptographic digest verified; document unmodified since signing."
                                    verified -> "Cryptographic signature valid; subsequent incremental edits detected."
                                    else -> "Signature digest mismatch; document may have been altered."
                                }
                            }
                        }
                    }.onFailure { err ->
                        note = "Inspection error: ${err.message ?: "malformed CMS structure"}"
                    }

                    PdfSignatureInfo(
                        name = sig.name.orEmpty().ifBlank { certSubject },
                        signerName = sig.name.orEmpty().ifBlank { certSubject },
                        reason = sig.reason.orEmpty(),
                        location = sig.location.orEmpty(),
                        signDateMs = sig.signDate?.timeInMillis,
                        filter = sig.filter.orEmpty(),
                        subFilter = sig.subFilter.orEmpty(),
                        certSubject = certSubject,
                        certIssuer = certIssuer,
                        certValidFromMs = validFrom,
                        certValidToMs = validTo,
                        isSignatureValid = verified,
                        coversWholeDocument = coversWhole,
                        verificationNote = note,
                    )
                }
            }
        }

    /**
     * Generates a valid local PKCS#12 (.p12) RSA-2048 X.509 certificate so users can immediately sign PDFs.
     */
    suspend fun generateSelfSignedPkcs12(
        outputFile: File,
        commonName: String,
        organization: String,
        password: String,
    ): File = withContext(Dispatchers.IO) {
        val bcProvider = ensureBouncyCastleProvider()
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048)
        val keyPair = keyGen.generateKeyPair()

        val now = Date()
        val expiry = Date(now.time + 365L * 3L * 24L * 60L * 60L * 1000L)
        val subject = X500Name("CN=${commonName.ifBlank { "Folio Signer" }}, O=${organization.ifBlank { "Folio PDF Studio" }}")
        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            BigInteger.valueOf(System.currentTimeMillis()),
            now,
            expiry,
            subject,
            keyPair.public,
        )
        val contentSigner = JcaContentSignerBuilder("SHA256withRSA").setProvider(bcProvider).build(keyPair.private)
        val certHolder = certBuilder.build(contentSigner)
        val cert = JcaX509CertificateConverter().setProvider(bcProvider).getCertificate(certHolder)

        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, null)
        ks.setKeyEntry("folio-signer", keyPair.private, password.toCharArray(), arrayOf(cert))
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            ks.store(fos, password.toCharArray())
        }
        outputFile
    }
}
