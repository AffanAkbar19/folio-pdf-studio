package com.foliopdf.core.pdfengine

import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Provider
import java.security.Security

/**
 * Ensures the full BouncyCastle JCE provider is registered on Android 9+ devices,
 * replacing Android's stripped built-in "BC" stub while preserving Conscrypt/AndroidKeyStore priority.
 */
object PdfCryptoBootstrap {
    @Volatile
    private var cachedProvider: Provider? = null

    @Synchronized
    fun ensureFullBouncyCastle(): Provider {
        cachedProvider?.let { p ->
            val registered = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
            if (registered != null && registered.javaClass.name == BouncyCastleProvider::class.java.name) {
                return p
            }
        }
        val provider = BouncyCastleProvider()
        runCatching {
            val existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
            if (existing == null || existing.javaClass.name != BouncyCastleProvider::class.java.name) {
                Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
                Security.addProvider(provider)
            }
        }
        cachedProvider = provider
        return provider
    }
}
