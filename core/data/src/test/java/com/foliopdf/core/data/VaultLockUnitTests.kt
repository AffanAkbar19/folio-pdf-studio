package com.foliopdf.core.data

import com.foliopdf.core.data.security.VaultCryptoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VaultLockUnitTests {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pbkdf2Derivation_usesAtLeast210kIterationsAndConstantTimeVerify() {
        val salt = VaultCryptoEngine.generateSaltHex(16)
        assertEquals(32, salt.length)
        assertTrue(VaultCryptoEngine.PBKDF2_ITERATIONS >= 210_000)

        val h1 = VaultCryptoEngine.derivePbkdf2HashHex("StrongPass!".toCharArray(), salt, "PWD:")
        val h2 = VaultCryptoEngine.derivePbkdf2HashHex("StrongPass!".toCharArray(), salt, "PWD:")
        val hWrong = VaultCryptoEngine.derivePbkdf2HashHex("WrongPass!".toCharArray(), salt, "PWD:")

        assertEquals(64, h1.length)
        assertTrue(VaultCryptoEngine.constantTimeEqualsHex(h1, h2))
        assertFalse(VaultCryptoEngine.constantTimeEqualsHex(h1, hWrong))
    }

    @Test
    fun offlineRecoveryKey_formatAndNormalization() {
        val k1 = VaultCryptoEngine.generateOfflineRecoveryKey()
        val k2 = VaultCryptoEngine.generateOfflineRecoveryKey()
        assertEquals(19, k1.length) // XXXX-XXXX-XXXX-XXXX
        assertTrue(k1.matches(Regex("^[2-9A-Z]{4}-[2-9A-Z]{4}-[2-9A-Z]{4}-[2-9A-Z]{4}$")))
        assertNotEquals(k1, k2)

        val normalized = String(VaultCryptoEngine.normalizeRecoveryKey("  ${k1.lowercase()}  ".toCharArray()))
        assertEquals(k1.replace("-", ""), normalized)
    }

    @Test
    fun bruteForceBackoff_escalatesExponentially() {
        assertEquals(0L, VaultCryptoEngine.computeBackoffLockoutMs(1))
        assertEquals(0L, VaultCryptoEngine.computeBackoffLockoutMs(2))
        assertEquals(15_000L, VaultCryptoEngine.computeBackoffLockoutMs(3))
        assertEquals(30_000L, VaultCryptoEngine.computeBackoffLockoutMs(4))
        assertEquals(60_000L, VaultCryptoEngine.computeBackoffLockoutMs(5))
        assertEquals(120_000L, VaultCryptoEngine.computeBackoffLockoutMs(6))
        assertEquals(300_000L, VaultCryptoEngine.computeBackoffLockoutMs(7))
    }

    @Test
    fun secureWipeAndDelete_removesFileCleanly() {
        val f = File(tempFolder.root, "sensitive.pdf")
        f.writeText("TOP SECRET PAYLOAD")
        assertTrue(f.exists())
        VaultCryptoEngine.secureWipeAndDelete(f)
        assertFalse(f.exists())
    }
}
