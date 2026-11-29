package com.foliopdf.core.data.repository

import android.content.Context
import com.foliopdf.core.data.security.VaultCryptoEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Arrays
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class DocumentVaultLockRecord(
    val documentId: String,
    val saltHex: String,
    val passwordHashHex: String,
    val passwordHint: String = "",
    val recoveryKeyHashHex: String = "",
    val securityQuestion: String = "",
    val securityAnswerHashHex: String = "",
    val biometricEnabled: Boolean = false,
    val kdfIterations: Int = VaultCryptoEngine.PBKDF2_ITERATIONS,
    val vaultEncryptedFilePath: String = "",
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val lockedAtEpochMs: Long = System.currentTimeMillis(),
)

data class VaultLockCreationResult(
    val record: DocumentVaultLockRecord,
    val oneTimeRecoveryKey: String,
)

sealed class VaultVerifyResult {
    data object Success : VaultVerifyResult()
    data class Invalid(val failedAttempts: Int, val lockoutMs: Long) : VaultVerifyResult()
    data class LockedOut(val remainingMs: Long) : VaultVerifyResult()
}

/**
 * Production Hardware-Keystore + Google Tink Vault Repository:
 * - Encrypts locked documents at rest inside private `filesDir/vault/<docId>.fvault` via Tink StreamingAead (AES256_GCM_HKDF_4KB)
 * - Encrypts the lock registry itself via Tink Aead (AES256_GCM) backed by Android Keystore
 * - Derives passwords, recovery keys, and security answers using PBKDF2WithHmacSHA256 (210,000 iterations) + 16-byte SecureRandom salt
 * - Enforces constant-time verification, memory buffer zeroing, and brute-force exponential backoff
 * - Purely offline recovery: Recovery Key, Biometric Unlock fallback, Security Question, and Reset Vault (NO email code verification)
 */
@Singleton
class VaultLockRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: VaultCryptoEngine,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val encryptedStoreFile: File
        get() = File(context.filesDir, "vault_locks.enc")
    private val legacyPlainStoreFile: File
        get() = File(context.filesDir, "vault_locks.json")

    private val _locks = MutableStateFlow<Map<String, DocumentVaultLockRecord>>(emptyMap())
    val locks: StateFlow<Map<String, DocumentVaultLockRecord>> = _locks.asStateFlow()

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        runCatching {
            val enc = encryptedStoreFile
            if (enc.exists() && enc.length() > 0L) {
                val decrypted = crypto.decryptMetadataBytes(enc.readBytes(), STORE_AAD)
                val text = String(decrypted, Charsets.UTF_8)
                Arrays.fill(decrypted, 0.toByte())
                val list = json.decodeFromString<List<DocumentVaultLockRecord>>(text)
                _locks.value = list.associateBy { it.documentId }
                return
            }
            // Transparent one-time migration from legacy unencrypted JSON file
            val legacy = legacyPlainStoreFile
            if (legacy.exists() && legacy.length() > 0L) {
                val list = json.decodeFromString<List<DocumentVaultLockRecord>>(legacy.readText(Charsets.UTF_8))
                val map = list.associateBy { it.documentId }
                _locks.value = map
                persistBlocking(map)
                VaultCryptoEngine.secureWipeAndDelete(legacy)
            }
        }
    }

    private fun persistBlocking(map: Map<String, DocumentVaultLockRecord>) {
        val raw = json.encodeToString(map.values.toList()).toByteArray(Charsets.UTF_8)
        try {
            val encrypted = crypto.encryptMetadataBytes(raw, STORE_AAD)
            val target = encryptedStoreFile
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(encrypted)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            Arrays.fill(raw, 0.toByte())
        }
    }

    private suspend fun persistToDisk(map: Map<String, DocumentVaultLockRecord>) = withContext(Dispatchers.IO) {
        persistBlocking(map)
    }

    fun isLocked(documentId: String): Boolean = _locks.value.containsKey(documentId)

    fun getLock(documentId: String): DocumentVaultLockRecord? = _locks.value[documentId]

    fun getRemainingLockoutMs(documentId: String, nowMs: Long = System.currentTimeMillis()): Long {
        val rec = _locks.value[documentId] ?: return 0L
        return (rec.lockoutUntilEpochMs - nowMs).coerceAtLeast(0L)
    }

    /**
     * Locks a document, encrypts its PDF file at rest inside private `filesDir/vault/` using Tink
     * StreamingAead, securely deletes the plaintext original, and returns the one-time offline Recovery Key.
     */
    suspend fun lockDocument(
        documentId: String,
        sourcePlainFile: File?,
        passwordChars: CharArray,
        passwordHint: String,
        securityQuestion: String,
        securityAnswerChars: CharArray,
        biometricEnabled: Boolean,
    ): VaultLockCreationResult = withContext(Dispatchers.IO) {
        require(passwordChars.size >= 4) { "Password must be at least 4 characters" }
        val oneTimeRecoveryKey = VaultCryptoEngine.generateOfflineRecoveryKey()
        val recoveryChars = VaultCryptoEngine.normalizeRecoveryKey(oneTimeRecoveryKey.toCharArray())
        val normalizedAnswerChars = String(securityAnswerChars).trim().lowercase().toCharArray()
        try {
            val salt = VaultCryptoEngine.generateSaltHex(VaultCryptoEngine.SALT_BYTES)
            val pwdHash = VaultCryptoEngine.derivePbkdf2HashHex(passwordChars, salt, "PWD:")
            val recKeyHash = VaultCryptoEngine.derivePbkdf2HashHex(recoveryChars, salt, "REC:")
            val answerHash = if (normalizedAnswerChars.isNotEmpty()) {
                VaultCryptoEngine.derivePbkdf2HashHex(normalizedAnswerChars, salt, "ANS:")
            } else ""

            // Truly encrypt file at rest into private filesDir/vault/ & wipe plaintext original
            var encryptedVaultPath = ""
            if (sourcePlainFile != null && sourcePlainFile.exists() && sourcePlainFile.length() > 0L) {
                val vaultFile = crypto.encryptFileToVault(documentId, sourcePlainFile)
                encryptedVaultPath = vaultFile.absolutePath
                VaultCryptoEngine.secureWipeAndDelete(sourcePlainFile)
            }

            val record = DocumentVaultLockRecord(
                documentId = documentId,
                saltHex = salt,
                passwordHashHex = pwdHash,
                passwordHint = passwordHint.trim(),
                recoveryKeyHashHex = recKeyHash,
                securityQuestion = if (normalizedAnswerChars.isNotEmpty()) securityQuestion.trim() else "",
                securityAnswerHashHex = answerHash,
                biometricEnabled = biometricEnabled,
                kdfIterations = VaultCryptoEngine.PBKDF2_ITERATIONS,
                vaultEncryptedFilePath = encryptedVaultPath,
                failedAttempts = 0,
                lockoutUntilEpochMs = 0L,
                lockedAtEpochMs = System.currentTimeMillis(),
            )
            val updated = _locks.value.toMutableMap().apply { put(documentId, record) }
            _locks.value = updated
            persistToDisk(updated)
            VaultLockCreationResult(record = record, oneTimeRecoveryKey = oneTimeRecoveryKey)
        } finally {
            Arrays.fill(passwordChars, '\u0000')
            Arrays.fill(securityAnswerChars, '\u0000')
            Arrays.fill(recoveryChars, '\u0000')
            Arrays.fill(normalizedAnswerChars, '\u0000')
        }
    }

    suspend fun verifyPassword(documentId: String, candidateChars: CharArray): VaultVerifyResult = withContext(Dispatchers.IO) {
        try {
            val rec = _locks.value[documentId] ?: return@withContext VaultVerifyResult.Success
            val remaining = getRemainingLockoutMs(documentId)
            if (remaining > 0L) return@withContext VaultVerifyResult.LockedOut(remaining)

            val ok = verifyRecordSecret(rec, candidateChars, domainTag = "PWD:", storedHash = rec.passwordHashHex, legacyPrefix = "${rec.saltHex}:")
            handleVerifyOutcome(documentId, rec, ok)
        } finally {
            Arrays.fill(candidateChars, '\u0000')
        }
    }

    suspend fun verifyRecoveryKey(documentId: String, candidateKeyChars: CharArray): VaultVerifyResult = withContext(Dispatchers.IO) {
        val normalized = VaultCryptoEngine.normalizeRecoveryKey(candidateKeyChars)
        try {
            val rec = _locks.value[documentId] ?: return@withContext VaultVerifyResult.Success
            val remaining = getRemainingLockoutMs(documentId)
            if (remaining > 0L) return@withContext VaultVerifyResult.LockedOut(remaining)
            if (rec.recoveryKeyHashHex.isBlank()) return@withContext handleVerifyOutcome(documentId, rec, false)

            val hash = VaultCryptoEngine.derivePbkdf2HashHex(normalized, rec.saltHex, "REC:", rec.kdfIterations)
            val ok = VaultCryptoEngine.constantTimeEqualsHex(rec.recoveryKeyHashHex, hash)
            handleVerifyOutcome(documentId, rec, ok)
        } finally {
            Arrays.fill(candidateKeyChars, '\u0000')
            Arrays.fill(normalized, '\u0000')
        }
    }

    suspend fun verifySecurityAnswer(documentId: String, candidateAnswerChars: CharArray): VaultVerifyResult = withContext(Dispatchers.IO) {
        val normalized = String(candidateAnswerChars).trim().lowercase().toCharArray()
        try {
            val rec = _locks.value[documentId] ?: return@withContext VaultVerifyResult.Success
            val remaining = getRemainingLockoutMs(documentId)
            if (remaining > 0L) return@withContext VaultVerifyResult.LockedOut(remaining)
            if (rec.securityAnswerHashHex.isBlank()) return@withContext handleVerifyOutcome(documentId, rec, false)

            val ok = verifyRecordSecret(rec, normalized, domainTag = "ANS:", storedHash = rec.securityAnswerHashHex, legacyPrefix = "${rec.saltHex}:ANS:")
            handleVerifyOutcome(documentId, rec, ok)
        } finally {
            Arrays.fill(candidateAnswerChars, '\u0000')
            Arrays.fill(normalized, '\u0000')
        }
    }

    suspend fun recordBiometricUnlockSuccess(documentId: String) = withContext(Dispatchers.IO) {
        val rec = _locks.value[documentId] ?: return@withContext
        if (rec.failedAttempts != 0 || rec.lockoutUntilEpochMs != 0L) {
            val reset = rec.copy(failedAttempts = 0, lockoutUntilEpochMs = 0L)
            val updated = _locks.value.toMutableMap().apply { put(documentId, reset) }
            _locks.value = updated
            persistToDisk(updated)
        }
    }

    suspend fun setBiometricEnabledForAll(enabled: Boolean) = withContext(Dispatchers.IO) {
        val updated = _locks.value.mapValues { (_, rec) -> rec.copy(biometricEnabled = enabled) }
        _locks.value = updated
        persistToDisk(updated)
    }

    /**
     * Opens a temporary decrypted session copy inside private `cacheDir/vault_session/` for viewing a
     * Vault-encrypted PDF. Returns the session File (or null if the document is not encrypted at rest).
     */
    suspend fun openVaultSession(documentId: String): File? = withContext(Dispatchers.IO) {
        val rec = _locks.value[documentId] ?: return@withContext null
        val vaultPath = rec.vaultEncryptedFilePath.takeIf { it.isNotBlank() } ?: return@withContext null
        val vaultFile = File(vaultPath)
        if (!vaultFile.exists()) return@withContext null
        crypto.openDecryptedSession(documentId, vaultFile)
    }

    fun getActiveVaultSessionFile(documentId: String): File? =
        crypto.getActiveSessionFile(documentId)

    /**
     * Re-encrypts any edits made during an active vault viewing session back into the Tink `.fvault` file.
     */
    suspend fun commitVaultSessionChanges(documentId: String) = withContext(Dispatchers.IO) {
        if (!_locks.value.containsKey(documentId)) return@withContext
        crypto.commitSessionBackToVault(documentId)
    }

    fun wipeVaultSession(documentId: String) {
        crypto.wipeSession(documentId)
    }

    fun wipeAllVaultSessions() {
        crypto.wipeAllSessions()
    }

    /**
     * Permanently removes the Vault lock and restores the decrypted PDF back to [targetPlainFile].
     */
    suspend fun removeLock(documentId: String, targetPlainFile: File? = null) = withContext(Dispatchers.IO) {
        val rec = _locks.value[documentId]
        crypto.wipeSession(documentId)
        if (rec != null && rec.vaultEncryptedFilePath.isNotBlank()) {
            val vaultFile = File(rec.vaultEncryptedFilePath)
            if (vaultFile.exists() && targetPlainFile != null) {
                crypto.decryptVaultFileTo(documentId, vaultFile, targetPlainFile)
            }
            VaultCryptoEngine.secureWipeAndDelete(vaultFile)
        }
        val updated = _locks.value.toMutableMap().apply { remove(documentId) }
        _locks.value = updated
        persistToDisk(updated)
    }

    /**
     * Destructive Vault Reset for a single locked document when all credentials & recovery keys are lost.
     * Securely wipes the encrypted `.fvault` file and removes its lock entry.
     */
    suspend fun destroyLockedVaultFile(documentId: String) = withContext(Dispatchers.IO) {
        val rec = _locks.value[documentId]
        crypto.wipeSession(documentId)
        if (rec != null && rec.vaultEncryptedFilePath.isNotBlank()) {
            VaultCryptoEngine.secureWipeAndDelete(File(rec.vaultEncryptedFilePath))
        }
        VaultCryptoEngine.secureWipeAndDelete(crypto.vaultFileFor(documentId))
        val updated = _locks.value.toMutableMap().apply { remove(documentId) }
        _locks.value = updated
        persistToDisk(updated)
    }

    private suspend fun handleVerifyOutcome(
        documentId: String,
        rec: DocumentVaultLockRecord,
        matched: Boolean,
    ): VaultVerifyResult {
        if (matched) {
            if (rec.failedAttempts != 0 || rec.lockoutUntilEpochMs != 0L) {
                val reset = rec.copy(failedAttempts = 0, lockoutUntilEpochMs = 0L)
                val updated = _locks.value.toMutableMap().apply { put(documentId, reset) }
                _locks.value = updated
                persistToDisk(updated)
            }
            return VaultVerifyResult.Success
        }
        val nextAttempts = rec.failedAttempts + 1
        val lockoutMs = VaultCryptoEngine.computeBackoffLockoutMs(nextAttempts)
        val updatedRec = rec.copy(
            failedAttempts = nextAttempts,
            lockoutUntilEpochMs = if (lockoutMs > 0L) System.currentTimeMillis() + lockoutMs else 0L,
        )
        val updated = _locks.value.toMutableMap().apply { put(documentId, updatedRec) }
        _locks.value = updated
        persistToDisk(updated)
        return VaultVerifyResult.Invalid(failedAttempts = nextAttempts, lockoutMs = lockoutMs)
    }

    private fun verifyRecordSecret(
        rec: DocumentVaultLockRecord,
        candidateChars: CharArray,
        domainTag: String,
        storedHash: String,
        legacyPrefix: String,
    ): Boolean {
        if (rec.kdfIterations >= VaultCryptoEngine.PBKDF2_ITERATIONS) {
            val derived = VaultCryptoEngine.derivePbkdf2HashHex(candidateChars, rec.saltHex, domainTag, rec.kdfIterations)
            return VaultCryptoEngine.constantTimeEqualsHex(storedHash, derived)
        }
        // Seamless backward verification for pre-v2.3.0 salted SHA-256 records
        val legacyBytes = (legacyPrefix + String(candidateChars)).toByteArray(Charsets.UTF_8)
        return try {
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(legacyBytes)
            val hex = VaultCryptoEngine.bytesToHex(digest)
            VaultCryptoEngine.constantTimeEqualsHex(storedHash, hex)
        } finally {
            Arrays.fill(legacyBytes, 0.toByte())
        }
    }

    companion object {
        private val STORE_AAD = "folio_vault_registry_v2".toByteArray(Charsets.UTF_8)

        val PRESET_SECURITY_QUESTIONS = listOf(
            "What was the name of your first school?",
            "In what city were you born?",
            "What is your favorite book or author?",
            "What was the name of your childhood pet?",
            "What is the name of your favorite teacher?",
        )
    }
}
