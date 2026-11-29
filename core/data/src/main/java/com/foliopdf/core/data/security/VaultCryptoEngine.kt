package com.foliopdf.core.data.security

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Production cryptographic engine backed by Google Tink (`tink-android`) + hardware Android Keystore
 * (`AndroidKeysetManager`), plus PBKDF2WithHmacSHA256 (>= 210,000 iterations) key derivation,
 * constant-time digest comparison, memory zeroing, and secure temp-file wiping.
 */
@Singleton
class VaultCryptoEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val vaultDir: File
        get() = File(context.filesDir, "vault").apply { mkdirs() }

    private val sessionDir: File
        get() = File(context.cacheDir, "vault_session").apply { mkdirs() }

    private val activeSessions = ConcurrentHashMap<String, File>()

    @Volatile
    private var tinkRegistered = false

    @Volatile
    private var cachedAead: Aead? = null

    @Volatile
    private var cachedStreamingAead: StreamingAead? = null

    private fun ensureTinkRegistered() {
        if (!tinkRegistered) {
            synchronized(this) {
                if (!tinkRegistered) {
                    AeadConfig.register()
                    StreamingAeadConfig.register()
                    tinkRegistered = true
                }
            }
        }
    }

    private fun getAead(): Aead {
        cachedAead?.let { return it }
        return synchronized(this) {
            cachedAead?.let { return it }
            ensureTinkRegistered()
            val handle = runCatching {
                AndroidKeysetManager.Builder()
                    .withSharedPref(context, AEAD_KEYSET_NAME, TINK_PREF_FILE)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(KEYSTORE_MASTER_URI)
                    .build()
                    .keysetHandle
            }.getOrElse {
                // Fallback if Android Keystore master key was invalidated (e.g. lockscreen reset)
                context.getSharedPreferences(TINK_PREF_FILE, Context.MODE_PRIVATE).edit().remove(AEAD_KEYSET_NAME).apply()
                AndroidKeysetManager.Builder()
                    .withSharedPref(context, AEAD_KEYSET_NAME, TINK_PREF_FILE)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(KEYSTORE_MASTER_URI)
                    .build()
                    .keysetHandle
            }
            handle.getPrimitive(Aead::class.java).also { cachedAead = it }
        }
    }

    private fun getStreamingAead(): StreamingAead {
        cachedStreamingAead?.let { return it }
        return synchronized(this) {
            cachedStreamingAead?.let { return it }
            ensureTinkRegistered()
            val handle = runCatching {
                AndroidKeysetManager.Builder()
                    .withSharedPref(context, STREAMING_KEYSET_NAME, TINK_PREF_FILE)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
                    .withMasterKeyUri(KEYSTORE_MASTER_URI)
                    .build()
                    .keysetHandle
            }.getOrElse {
                context.getSharedPreferences(TINK_PREF_FILE, Context.MODE_PRIVATE).edit().remove(STREAMING_KEYSET_NAME).apply()
                AndroidKeysetManager.Builder()
                    .withSharedPref(context, STREAMING_KEYSET_NAME, TINK_PREF_FILE)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
                    .withMasterKeyUri(KEYSTORE_MASTER_URI)
                    .build()
                    .keysetHandle
            }
            handle.getPrimitive(StreamingAead::class.java).also { cachedStreamingAead = it }
        }
    }

    fun encryptMetadataBytes(plaintext: ByteArray, associatedData: ByteArray): ByteArray =
        getAead().encrypt(plaintext, associatedData)

    fun decryptMetadataBytes(ciphertext: ByteArray, associatedData: ByteArray): ByteArray =
        getAead().decrypt(ciphertext, associatedData)

    /**
     * Encrypts [sourceFile] at rest into private `filesDir/vault/<docId>.fvault` using Tink
     * `StreamingAead` (`AES256_GCM_HKDF_4KB`) with document-bound associated data.
     */
    fun encryptFileToVault(documentId: String, sourceFile: File): File {
        require(sourceFile.exists() && sourceFile.length() > 0L) { "Source file missing or empty" }
        val safeId = documentId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val dest = File(vaultDir, "$safeId.fvault")
        val tmp = File(vaultDir, "$safeId.fvault.tmp")
        val aad = "folio_vault_v1:$documentId".toByteArray(Charsets.UTF_8)
        val streaming = getStreamingAead()

        try {
            FileOutputStream(tmp).use { fos ->
                streaming.newEncryptingStream(fos, aad).use { encOut ->
                    FileInputStream(sourceFile).buffered().use { fis ->
                        fis.copyTo(encOut)
                    }
                    encOut.flush()
                }
            }
            if (!tmp.exists() || tmp.length() == 0L) {
                throw IllegalStateException("Vault encryption produced empty file")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                secureWipeAndDelete(tmp)
            }
            return dest
        } catch (t: Throwable) {
            secureWipeAndDelete(tmp)
            throw t
        }
    }

    /**
     * Decrypts a vault file into a caller-specified destination file (e.g. restoring plaintext on permanent unlock).
     */
    fun decryptVaultFileTo(documentId: String, encryptedVaultFile: File, targetFile: File): File {
        require(encryptedVaultFile.exists()) { "Encrypted vault file not found" }
        targetFile.parentFile?.mkdirs()
        val tmp = File(targetFile.parentFile, "${targetFile.name}.dec.tmp")
        val aad = "folio_vault_v1:$documentId".toByteArray(Charsets.UTF_8)
        val streaming = getStreamingAead()

        try {
            FileInputStream(encryptedVaultFile).use { fis ->
                streaming.newDecryptingStream(fis, aad).use { decIn ->
                    FileOutputStream(tmp).buffered().use { fos ->
                        decIn.copyTo(fos)
                        fos.flush()
                    }
                }
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmp.renameTo(targetFile)) {
                tmp.copyTo(targetFile, overwrite = true)
                secureWipeAndDelete(tmp)
            }
            return targetFile
        } catch (t: Throwable) {
            secureWipeAndDelete(tmp)
            throw t
        }
    }

    /**
     * Decrypts a Vault file into a tracked ephemeral file inside private `cacheDir/vault_session/`
     * so the viewer can render it safely. Caller / lifecycle wipes it immediately when done.
     */
    fun openDecryptedSession(documentId: String, encryptedVaultFile: File): File {
        wipeSession(documentId)
        val safeId = documentId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val sessionFile = File(sessionDir, "sess_${safeId}_${System.nanoTime()}.pdf")
        decryptVaultFileTo(documentId, encryptedVaultFile, sessionFile)
        activeSessions[documentId] = sessionFile
        return sessionFile
    }

    fun getActiveSessionFile(documentId: String): File? =
        activeSessions[documentId]?.takeIf { it.exists() }

    /**
     * Re-encrypts any edits made in a decrypted session back into the Vault file.
     */
    fun commitSessionBackToVault(documentId: String): File? {
        val sess = activeSessions[documentId]?.takeIf { it.exists() && it.length() > 0L } ?: return null
        return encryptFileToVault(documentId, sess)
    }

    fun wipeSession(documentId: String) {
        activeSessions.remove(documentId)?.let { secureWipeAndDelete(it) }
    }

    fun wipeAllSessions() {
        val keys = activeSessions.keys.toList()
        for (k in keys) {
            activeSessions.remove(k)?.let { secureWipeAndDelete(it) }
        }
        // Sweep any orphan files in cacheDir/vault_session/
        runCatching {
            sessionDir.listFiles()?.forEach { secureWipeAndDelete(it) }
        }
    }

    fun vaultFileFor(documentId: String): File {
        val safeId = documentId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(vaultDir, "$safeId.fvault")
    }

    companion object {
        const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val PBKDF2_ITERATIONS = 210_000
        const val PBKDF2_KEY_BITS = 256
        const val SALT_BYTES = 16

        private const val TINK_PREF_FILE = "folio_tink_keyset_prefs"
        private const val AEAD_KEYSET_NAME = "folio_vault_aead_keyset"
        private const val STREAMING_KEYSET_NAME = "folio_vault_streaming_keyset"
        private const val KEYSTORE_MASTER_URI = "android-keystore://folio_vault_master_key_v1"

        // Unambiguous Crockford-like uppercase alphabet (no O/0/I/1/L confusion)
        private const val RECOVERY_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

        private val secureRandom = SecureRandom()

        fun generateSaltBytes(count: Int = SALT_BYTES): ByteArray {
            val out = ByteArray(count.coerceAtLeast(16))
            secureRandom.nextBytes(out)
            return out
        }

        fun generateSaltHex(byteCount: Int = SALT_BYTES): String =
            bytesToHex(generateSaltBytes(byteCount))

        /**
         * Generates a cryptographically strong 16-character grouped offline Recovery Key (XXXX-XXXX-XXXX-XXXX)
         * providing ~79 bits of entropy from [SecureRandom].
         */
        fun generateOfflineRecoveryKey(): String {
            val chars = CharArray(16)
            for (i in chars.indices) {
                chars[i] = RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.length)]
            }
            return buildString(19) {
                for (i in chars.indices) {
                    if (i > 0 && i % 4 == 0) append('-')
                    append(chars[i])
                }
            }.also { Arrays.fill(chars, '\u0000') }
        }

        /**
         * Normalizes a user-typed recovery key (strips hyphens/spaces, uppercases) for comparison.
         */
        fun normalizeRecoveryKey(raw: CharArray): CharArray {
            val filtered = ArrayList<Char>(raw.size)
            for (c in raw) {
                if (c != '-' && !c.isWhitespace()) {
                    filtered.add(c.uppercaseChar())
                }
            }
            return CharArray(filtered.size) { filtered[it] }
        }

        /**
         * Derives a 256-bit key using PBKDF2WithHmacSHA256 (>= 210,000 iterations) and immediately
         * zeroes the PBEKeySpec password buffer in `finally`.
         */
        fun derivePbkdf2HashHex(
            secretChars: CharArray,
            saltHex: String,
            domainTag: String,
            iterations: Int = PBKDF2_ITERATIONS,
        ): String {
            val saltBytes = hexToBytes(saltHex)
            val taggedSalt = domainTag.toByteArray(Charsets.UTF_8) + saltBytes
            val spec = PBEKeySpec(secretChars, taggedSalt, iterations.coerceAtLeast(PBKDF2_ITERATIONS), PBKDF2_KEY_BITS)
            var derived: ByteArray? = null
            return try {
                val skf = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
                derived = skf.generateSecret(spec).encoded
                bytesToHex(derived)
            } finally {
                spec.clearPassword()
                derived?.let { Arrays.fill(it, 0.toByte()) }
                Arrays.fill(saltBytes, 0.toByte())
                Arrays.fill(taggedSalt, 0.toByte())
            }
        }

        /**
         * Constant-time verification backed by [MessageDigest.isEqual].
         */
        fun constantTimeEqualsHex(expectedHex: String, candidateHex: String): Boolean {
            if (expectedHex.isBlank() || candidateHex.isBlank()) return false
            val a = expectedHex.toByteArray(Charsets.UTF_8)
            val b = candidateHex.toByteArray(Charsets.UTF_8)
            return try {
                MessageDigest.isEqual(a, b)
            } finally {
                Arrays.fill(a, 0.toByte())
                Arrays.fill(b, 0.toByte())
            }
        }

        /**
         * Exponential backoff lockout schedule:
         * 1-2 fails -> 0ms
         * 3 fails   -> 15s
         * 4 fails   -> 30s
         * 5 fails   -> 60s
         * 6 fails   -> 120s
         * 7+ fails  -> 300s (5 minutes)
         */
        fun computeBackoffLockoutMs(failedAttempts: Int): Long = when {
            failedAttempts < 3 -> 0L
            failedAttempts == 3 -> 15_000L
            failedAttempts == 4 -> 30_000L
            failedAttempts == 5 -> 60_000L
            failedAttempts == 6 -> 120_000L
            else -> 300_000L
        }

        /**
         * Overwrites file content with zeros before unlinking to minimize plaintext remnants on flash storage.
         */
        fun secureWipeAndDelete(file: File) {
            if (!file.exists()) return
            runCatching {
                if (file.isFile && file.length() > 0L) {
                    val len = file.length()
                    val zeros = ByteArray(8192)
                    RandomAccessFile(file, "rw").use { raf ->
                        raf.seek(0L)
                        var remaining = len
                        while (remaining > 0L) {
                            val chunk = minOf(remaining, zeros.size.toLong()).toInt()
                            raf.write(zeros, 0, chunk)
                            remaining -= chunk
                        }
                        raf.fd.sync()
                    }
                }
            }
            runCatching { file.delete() }
        }

        fun bytesToHex(bytes: ByteArray): String {
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                sb.append(HEX_CHARS[v ushr 4])
                sb.append(HEX_CHARS[v and 0x0F])
            }
            return sb.toString()
        }

        fun hexToBytes(hex: String): ByteArray {
            val clean = hex.trim()
            val len = clean.length / 2
            val out = ByteArray(len)
            for (i in 0 until len) {
                val hi = Character.digit(clean[i * 2], 16)
                val lo = Character.digit(clean[i * 2 + 1], 16)
                out[i] = (((hi and 0xF) shl 4) or (lo and 0xF)).toByte()
            }
            return out
        }

        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}

/**
 * Stages files strictly inside `cacheDir/shared_exports/` so `FileProvider` exposes ONLY explicitly
 * prepared outbound exports and never private documents, signatures, or Vault files.
 */
object SharedExportStager {
    fun sharedExportsDir(context: Context): File =
        File(context.cacheDir, "shared_exports").apply { mkdirs() }

    fun stageForSharing(context: Context, sourceFile: File, preferredFileName: String = sourceFile.name): File {
        val dir = sharedExportsDir(context)
        pruneOldExports(dir)
        val safeName = preferredFileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifBlank { "Folio_Export.pdf" }
        val staged = File(dir, "${System.currentTimeMillis()}_$safeName")
        sourceFile.inputStream().buffered().use { inp ->
            staged.outputStream().buffered().use { out ->
                inp.copyTo(out)
                out.flush()
            }
        }
        return staged
    }

    private fun pruneOldExports(dir: File) {
        val cutoff = System.currentTimeMillis() - 2L * 60L * 60L * 1000L
        runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
        }
    }
}
