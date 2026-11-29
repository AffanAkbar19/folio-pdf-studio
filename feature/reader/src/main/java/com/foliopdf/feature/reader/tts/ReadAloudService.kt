package com.foliopdf.feature.reader.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.foliopdf.core.pdfengine.TtsSentence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ReadAloudState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val documentTitle: String = "",
    val sentences: List<TtsSentence> = emptyList(),
    val currentIndex: Int = 0,
    val speechRate: Float = 1.0f,
    val selectedVoiceName: String = "",
    val availableVoices: List<String> = emptyList(),
) {
    val currentSentence: TtsSentence?
        get() = sentences.getOrNull(currentIndex)
}

object ReadAloudBus {
    private val _state = MutableStateFlow(ReadAloudState())
    val state: StateFlow<ReadAloudState> = _state.asStateFlow()

    internal var pendingSentences: List<TtsSentence> = emptyList()
    internal var pendingTitle: String = ""
    internal var pendingStartIndex: Int = 0
    internal var pendingRate: Float = 1.0f
    internal var pendingVoice: String = ""

    internal fun updateState(transform: (ReadAloudState) -> ReadAloudState) {
        _state.update(transform)
    }

    fun startReading(
        context: Context,
        title: String,
        sentences: List<TtsSentence>,
        startIndex: Int = 0,
        rate: Float = 1.0f,
        voiceName: String = "",
    ) {
        if (sentences.isEmpty()) return
        pendingTitle = title
        pendingSentences = sentences
        pendingStartIndex = startIndex.coerceIn(0, sentences.lastIndex)
        pendingRate = rate
        pendingVoice = voiceName
        val intent = Intent(context, ReadAloudService::class.java).apply {
            action = ReadAloudService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }.onFailure {
            runCatching { context.startService(intent) }
        }
    }

    fun togglePlayPause(context: Context) {
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_TOGGLE }) }
    }

    fun nextSentence(context: Context) {
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_NEXT }) }
    }

    fun prevSentence(context: Context) {
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_PREV }) }
    }

    fun updateRate(context: Context, rate: Float) {
        pendingRate = rate.coerceIn(0.5f, 2.5f)
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_RATE }) }
    }

    fun updateVoice(context: Context, voiceName: String) {
        pendingVoice = voiceName
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_VOICE }) }
    }

    fun stop(context: Context) {
        runCatching { context.startService(Intent(context, ReadAloudService::class.java).apply { action = ReadAloudService.ACTION_STOP }) }
    }
}

class ReadAloudService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaSession: MediaSessionCompat? = null
    private var sentences: List<TtsSentence> = emptyList()
    private var currentIndex: Int = 0
    private var isPlaying: Boolean = false
    private var speechRate: Float = 1.0f
    private var selectedVoice: String = ""
    private var docTitle: String = "Document"

    override fun onCreate() {
        super.onCreate()
        createChannel()
        mediaSession = MediaSessionCompat(this, "FolioReadAloud").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = speakCurrent()
                override fun onPause() = pauseSpeaking()
                override fun onSkipToNext() = skip(1)
                override fun onSkipToPrevious() = skip(-1)
                override fun onStop() = stopReading()
            })
            isActive = true
        }
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.getDefault()
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    if (isPlaying) {
                        if (currentIndex + 1 < sentences.size) {
                            currentIndex++
                            speakCurrent()
                        } else {
                            isPlaying = false
                            publishState()
                            updateNotification()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = Unit
            })
            val voices = runCatching {
                tts?.voices?.filter { !it.isNetworkConnectionRequired }?.map(Voice::getName)?.sorted().orEmpty()
            }.getOrDefault(emptyList())
            ReadAloudBus.updateState { it.copy(availableVoices = voices) }
            applyVoiceAndRate()
            if (isPlaying && sentences.isNotEmpty()) {
                speakCurrent()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                docTitle = ReadAloudBus.pendingTitle.ifBlank { "Document" }
                sentences = ReadAloudBus.pendingSentences
                currentIndex = ReadAloudBus.pendingStartIndex.coerceIn(0, (sentences.size - 1).coerceAtLeast(0))
                speechRate = ReadAloudBus.pendingRate
                selectedVoice = ReadAloudBus.pendingVoice
                isPlaying = true
                applyVoiceAndRate()
                runCatching {
                    val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    } else 0
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgType)
                }
                if (ttsReady) speakCurrent()
                publishState()
            }
            ACTION_TOGGLE -> {
                if (isPlaying) pauseSpeaking() else speakCurrent()
            }
            ACTION_NEXT -> skip(1)
            ACTION_PREV -> skip(-1)
            ACTION_RATE -> {
                speechRate = ReadAloudBus.pendingRate
                applyVoiceAndRate()
                if (isPlaying) speakCurrent()
                publishState()
            }
            ACTION_VOICE -> {
                selectedVoice = ReadAloudBus.pendingVoice
                applyVoiceAndRate()
                if (isPlaying) speakCurrent()
                publishState()
            }
            ACTION_STOP -> stopReading()
        }
        return START_NOT_STICKY
    }

    private fun applyVoiceAndRate() {
        tts?.setSpeechRate(speechRate.coerceIn(0.5f, 2.5f))
        if (selectedVoice.isNotBlank()) {
            val match = runCatching { tts?.voices?.firstOrNull { it.name == selectedVoice } }.getOrNull()
            if (match != null) tts?.voice = match
        }
    }

    private fun speakCurrent() {
        val sentence = sentences.getOrNull(currentIndex) ?: return
        isPlaying = true
        if (ttsReady) {
            tts?.speak(sentence.text, TextToSpeech.QUEUE_FLUSH, null, "utt_${currentIndex}_${System.nanoTime()}")
        }
        publishState()
        updateNotification()
    }

    private fun pauseSpeaking() {
        isPlaying = false
        tts?.stop()
        publishState()
        updateNotification()
    }

    private fun skip(delta: Int) {
        if (sentences.isEmpty()) return
        currentIndex = (currentIndex + delta).coerceIn(0, sentences.lastIndex)
        if (isPlaying) speakCurrent() else {
            publishState()
            updateNotification()
        }
    }

    private fun stopReading() {
        isPlaying = false
        runCatching { tts?.stop() }
        ReadAloudBus.updateState { it.copy(isActive = false, isPlaying = false) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun publishState() {
        val pbState = PlaybackStateCompat.Builder()
            .setActions(
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                    PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackStateCompat.ACTION_STOP
            )
            .setState(
                if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                currentIndex.toLong(),
                speechRate,
            )
            .build()
        mediaSession?.setPlaybackState(pbState)

        ReadAloudBus.updateState { st ->
            st.copy(
                isActive = sentences.isNotEmpty(),
                isPlaying = isPlaying,
                documentTitle = docTitle,
                sentences = sentences,
                currentIndex = currentIndex,
                speechRate = speechRate,
                selectedVoiceName = selectedVoice,
            )
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Read Aloud Playback",
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.notify(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun buildNotification(): Notification {
        val sentenceText = sentences.getOrNull(currentIndex)?.text ?: "Ready"
        val prevPi = actionIntent(ACTION_PREV, 1)
        val togglePi = actionIntent(ACTION_TOGGLE, 2)
        val nextPi = actionIntent(ACTION_NEXT, 3)
        val stopPi = actionIntent(ACTION_STOP, 4)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(docTitle)
            .setContentText(sentenceText)
            .setOngoing(isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevPi)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                togglePi,
            )
            .addAction(android.R.drawable.ic_media_next, "Next", nextPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession?.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, ReadAloudService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        mediaSession?.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "folio_read_aloud"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.foliopdf.tts.START"
        const val ACTION_TOGGLE = "com.foliopdf.tts.TOGGLE"
        const val ACTION_NEXT = "com.foliopdf.tts.NEXT"
        const val ACTION_PREV = "com.foliopdf.tts.PREV"
        const val ACTION_RATE = "com.foliopdf.tts.RATE"
        const val ACTION_VOICE = "com.foliopdf.tts.VOICE"
        const val ACTION_STOP = "com.foliopdf.tts.STOP"
    }
}
