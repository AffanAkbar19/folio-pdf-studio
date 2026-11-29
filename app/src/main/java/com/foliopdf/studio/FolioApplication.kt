package com.foliopdf.studio

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.foliopdf.core.data.security.VaultCryptoEngine
import com.foliopdf.core.pdfengine.PdfCryptoBootstrap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class FolioApplication : Application() {

    @Inject
    lateinit var vaultCryptoEngine: VaultCryptoEngine

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backgroundWipeJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        runCatching {
            PDFBoxResourceLoader.init(applicationContext)
        }
        runCatching {
            PdfCryptoBootstrap.ensureFullBouncyCastle()
        }

        // Automatically wipe decrypted Vault session cache files after background timeout
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                backgroundWipeJob?.cancel()
                backgroundWipeJob = null
            }

            override fun onStop(owner: LifecycleOwner) {
                backgroundWipeJob?.cancel()
                backgroundWipeJob = appScope.launch {
                    delay(15_000L)
                    runCatching { vaultCryptoEngine.wipeAllSessions() }
                }
            }
        })
    }
}
