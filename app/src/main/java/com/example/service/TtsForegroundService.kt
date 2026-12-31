package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class TtsForegroundService : Service(), TextToSpeech.OnInitListener {

    private val binder = LocalBinder()
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private var tts: TextToSpeech? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var webKeepAliveJob: kotlinx.coroutines.Job? = null
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    private val _playbackState = MutableStateFlow(TtsPlaybackState())
    val playbackState: StateFlow<TtsPlaybackState> = _playbackState.asStateFlow()

    private val prefs by lazy { com.example.data.NovelPreferences(applicationContext) }

    enum class AudioSourceType {
        LOCAL_DOCUMENT,
        WEB_SPEECH_API,
        WEB_AUDIO_STREAM
    }

    private var currentAudioSourceType: AudioSourceType = AudioSourceType.LOCAL_DOCUMENT
    private var currentUtteranceId = 0L
    private var pendingSpeechAction: (() -> Unit)? = null
    @Volatile
    private var currentWebUtteranceId: String? = null
    private var isWebAudioPlaying: Boolean = false
    private var webIdleJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var isUserPaused: Boolean = false
    private var lastAppliedRate: Float? = null
    private var lastAppliedPitch: Float? = null
    @Volatile
    private var lastNotificationResumeMs: Long = 0L
    @Volatile
    private var activeSpeakingText: String? = null
    @Volatile
    private var activeSpeakingUtteranceId: String? = null
    @Volatile
    private var lastAliasUtteranceId: Pair<String, String>? = null

    private fun isPlaceholderSpeechText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return true
        return trimmed in PLACEHOLDER_SPEECH_STRINGS ||
            PLACEHOLDER_LOADING_REGEX.matches(trimmed)
    }

    private fun resolveEmittedUtteranceId(utteranceId: String?): String? {
        if (utteranceId.isNullOrBlank()) return utteranceId
        val alias = lastAliasUtteranceId
        return if (alias != null && utteranceId == alias.first) {
            "web_utt_${alias.second}"
        } else {
            utteranceId
        }
    }

    private fun applySpeechParamsIfNeeded(rate: Float, pitch: Float) {
        val cleanRate = rate.coerceIn(0.5f, 2.5f)
        val cleanPitch = pitch.coerceIn(0.5f, 1.8f)
        if (lastAppliedRate != cleanRate) {
            tts?.setSpeechRate(cleanRate)
            lastAppliedRate = cleanRate
        }
        if (lastAppliedPitch != cleanPitch) {
            tts?.setPitch(cleanPitch)
            lastAppliedPitch = cleanPitch
        }
    }

    data class WebSpeechHistoryItem(val text: String, val title: String, val utteranceId: String)
    private val webSpeechHistory = mutableListOf<WebSpeechHistoryItem>()
    private var webHistoryIndex: Int = -1

    var onUtteranceEvent: ((event: String, utteranceId: String) -> Unit)? = null

    inner class LocalBinder : Binder() {
        fun getService(): TtsForegroundService = this@TtsForegroundService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        acquireWakeLock()
        initTtsEngine()
        startAsForegroundService()
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld != true) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = powerManager.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "NovelAI::TtsForegroundWakeLock"
                ).apply {
                    setReferenceCounted(false)
                    acquire(10 * 60 * 60 * 1000L) // 10 hours safety window
                }
                Log.d(TAG, "WakeLock acquired for background reading")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error acquiring WakeLock", e)
        }

        try {
            if (wifiLock?.isHeld != true) {
                val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wifiManager?.createWifiLock(lockMode, "NovelAI::TtsWifiLock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
                Log.d(TAG, "WifiLock acquired for background online TTS streaming")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error acquiring WifiLock", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
                Log.d(TAG, "WakeLock released")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing WakeLock", e)
        }
        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
                Log.d(TAG, "WifiLock released")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing WifiLock", e)
        }
    }

    private fun startWebStreamKeepAlive() {
        acquireWakeLock()

        // Keep WebView JS timers awake in background without stealing AudioFocus from WebView
        if (webKeepAliveJob?.isActive != true) {
            webKeepAliveJob = serviceScope.launch {
                while (isWebAudioPlaying && !isUserPaused) {
                    com.example.bridge.NovelTtsBridge.keepWebAudioAliveFromService()
                    kotlinx.coroutines.delay(1500L)
                }
            }
        }
    }

    private fun stopWebStreamKeepAlive() {
        webKeepAliveJob?.cancel()
        webKeepAliveJob = null
    }

    fun getTtsVoices(): List<VoiceInfo> {
        val allVoices = try {
            tts?.voices?.toList() ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
        val thaiLocale = Locale("th", "TH")
        val thaiVoices = allVoices.filter {
            it.locale.language.equals("th", ignoreCase = true) || it.locale == thaiLocale
        }
        val targetList = if (thaiVoices.isNotEmpty()) thaiVoices else allVoices
        return targetList.map { voice ->
            VoiceInfo(
                name = voice.name,
                locale = voice.locale.toLanguageTag(),
                isNetworkConnectionRequired = voice.isNetworkConnectionRequired,
                quality = if (voice.quality >= Voice.QUALITY_HIGH) "High Quality" else "Normal"
            )
        }
    }

    private fun initTtsEngine() {
        tts = TextToSpeech(applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val thaiLocale = Locale("th", "TH")
            val langResult = tts?.setLanguage(thaiLocale)

            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Thai locale missing data or not supported, falling back to default")
                tts?.setLanguage(Locale.getDefault())
            }

            val defaultEngine = tts?.defaultEngine ?: "Android TTS"
            val voiceInfoList = getTtsVoices()

            val savedVoice = prefs.selectedVoice
            val allVoices = try { tts?.voices?.toList() ?: emptyList() } catch (e: Exception) { emptyList() }
            val targetVoice = if (!savedVoice.isNullOrBlank()) {
                allVoices.find { it.name == savedVoice }
            } else {
                allVoices.find { it.locale.language.equals("th", ignoreCase = true) } ?: allVoices.firstOrNull()
            }

            if (targetVoice != null) {
                try {
                    tts?.voice = targetVoice
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to set voice $targetVoice: ${e.message}")
                }
            }

            val initialRate = prefs.defaultRate.coerceIn(0.5f, 2.5f)
            val initialPitch = prefs.defaultPitch.coerceIn(0.5f, 1.8f)
            lastAppliedRate = null
            lastAppliedPitch = null
            applySpeechParamsIfNeeded(initialRate, initialPitch)

            _playbackState.update { current ->
                current.copy(
                    isInitialized = true,
                    engineName = defaultEngine,
                    availableVoices = voiceInfoList,
                    selectedVoiceName = targetVoice?.name ?: "ค่าเริ่มต้นของระบบ ROM",
                    speechRate = initialRate,
                    speechPitch = initialPitch
                )
            }

            setupUtteranceListener()
            updateForegroundNotification()
            Log.d(TAG, "TextToSpeech initialized with engine=$defaultEngine, voices=${voiceInfoList.size}")

            // Execute any pending speech requested before initialization was complete
            val pending = pendingSpeechAction
            pendingSpeechAction = null
            pending?.invoke()
        } else {
            Log.e(TAG, "Failed to initialize TextToSpeech engine, status=$status")
        }
    }

    private fun setupUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val emittedId = resolveEmittedUtteranceId(utteranceId)
                serviceScope.launch {
                    isUserPaused = false
                    _playbackState.update { it.copy(isPlaying = true, isPaused = false) }
                    updateForegroundNotification()
                    if (!emittedId.isNullOrBlank()) {
                        onUtteranceEvent?.invoke("onstart", emittedId)
                    }
                }
            }

            override fun onDone(utteranceId: String?) {
                if (isUserPaused || _playbackState.value.isPaused) {
                    Log.d(TAG, "Ignoring onDone because user is paused: $utteranceId")
                    return
                }
                val emittedId = resolveEmittedUtteranceId(utteranceId)
                val expectedRawId = activeSpeakingUtteranceId
                if (utteranceId == lastAliasUtteranceId?.first) {
                    lastAliasUtteranceId = null
                }
                // Dispatch ondone to WebView immediately with ZERO coroutine latency
                if (!emittedId.isNullOrBlank()) {
                    onUtteranceEvent?.invoke("ondone", emittedId)
                }
                serviceScope.launch {
                    if (emittedId?.startsWith("web_utt_") == true) {
                        val expectedId = "web_utt_$currentWebUtteranceId"
                        if (emittedId == expectedId || utteranceId == expectedRawId) {
                            activeSpeakingText = null
                            activeSpeakingUtteranceId = null
                            webIdleJob?.cancel()
                            webIdleJob = serviceScope.launch {
                                // Wait 8 seconds of continuous silence before marking as idle/stopped
                                kotlinx.coroutines.delay(8000L)
                                if (_playbackState.value.isPlaying && !isWebAudioPlaying && tts?.isSpeaking != true) {
                                    _playbackState.update { it.copy(isPlaying = false, isPaused = false) }
                                    updateForegroundNotification()
                                }
                            }
                        }
                    } else {
                        handleParagraphCompleted()
                    }
                }
            }

            override fun onError(utteranceId: String?) {
                val emittedId = resolveEmittedUtteranceId(utteranceId)
                val expectedRawId = activeSpeakingUtteranceId
                Log.w(TAG, "Utterance error: $utteranceId (emitted=$emittedId), currentWebUtteranceId=$currentWebUtteranceId, isUserPaused=$isUserPaused")
                // If the error was triggered by pausing the playback (tts.stop()), do NOT treat as fatal error!
                if (isUserPaused || _playbackState.value.isPaused) {
                    Log.d(TAG, "Ignoring onError for paused utterance: $utteranceId")
                    if (!emittedId.isNullOrBlank()) {
                        onUtteranceEvent?.invoke("onpause", emittedId)
                    }
                    return
                }

                if (emittedId?.startsWith("web_utt_") == true) {
                    val expectedId = "web_utt_$currentWebUtteranceId"
                    if (emittedId != expectedId && utteranceId != expectedRawId) {
                        Log.d(TAG, "Ignoring onError for flushed utterance: $utteranceId")
                        return
                    }
                }
                if (utteranceId == lastAliasUtteranceId?.first) {
                    lastAliasUtteranceId = null
                }
                activeSpeakingText = null
                activeSpeakingUtteranceId = null
                serviceScope.launch {
                    if (!emittedId.isNullOrBlank()) {
                        onUtteranceEvent?.invoke("onerror", emittedId)
                    }
                    if (emittedId?.startsWith("web_utt_") == true) {
                        webIdleJob?.cancel()
                        _playbackState.update { it.copy(isPlaying = false, isPaused = false) }
                        updateForegroundNotification()
                    } else {
                        handleParagraphCompleted()
                    }
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val emittedId = resolveEmittedUtteranceId(utteranceId)
                Log.d(TAG, "Utterance stopped/interrupted: $utteranceId, interrupted=$interrupted, isUserPaused=$isUserPaused")
                if (isUserPaused || _playbackState.value.isPaused) {
                    if (!emittedId.isNullOrBlank()) {
                        onUtteranceEvent?.invoke("onpause", emittedId)
                    }
                }
            }
        })
    }

    private fun handleParagraphCompleted() {
        val state = _playbackState.value
        if (isUserPaused || !state.isPlaying || state.isPaused) return

        val nextIndex = state.activeParagraphIndex + 1
        if (nextIndex < state.paragraphs.size) {
            speakParagraphInternal(nextIndex)
        } else {
            // End of chapter playlist - Notify bridge to load next chapter / flip page automatically!
            Log.d(TAG, "Chapter playlist reached end, triggering automatic next chapter transition")
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isPaused = false,
                    activeParagraphIndex = -1,
                    currentText = "",
                    paragraphs = emptyList()
                )
            }
            updateForegroundNotification()
            com.example.bridge.NovelTtsBridge.notifyNextChapterFromService()
        }
    }

    fun playPlaylist(paragraphs: List<String>, title: String, startIndex: Int = 0) {
        val cleanList = paragraphs.filter { it.isNotBlank() }
        if (cleanList.isEmpty()) return

        if (!_playbackState.value.isInitialized || tts == null) {
            Log.d(TAG, "TTS not ready yet, queuing playPlaylist")
            pendingSpeechAction = { playPlaylist(paragraphs, title, startIndex) }
            return
        }

        val safeStart = startIndex.coerceIn(0, cleanList.size - 1)
        isUserPaused = false
        isWebAudioPlaying = false
        webIdleJob?.cancel()
        stopWebStreamKeepAlive()
        currentAudioSourceType = AudioSourceType.LOCAL_DOCUMENT
        _playbackState.update {
            it.copy(
                paragraphs = cleanList,
                chapterTitle = title.ifBlank { "กำลังอ่านนิยาย" },
                totalParagraphs = cleanList.size,
                activeParagraphIndex = safeStart,
                isPlaying = true,
                isPaused = false
            )
        }

        startAsForegroundService()
        speakParagraphInternal(safeStart)
    }

    fun playSingleText(text: String, title: String = "อ่านข้อความ") {
        if (text.isBlank()) return
        val paragraphs = text.split("\n\n", "\n").filter { it.isNotBlank() }
        playPlaylist(paragraphs, title, 0)
    }

    fun speakFromWeb(text: String, title: String, webUtteranceId: String) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return

        webIdleJob?.cancel()
        currentAudioSourceType = AudioSourceType.WEB_SPEECH_API
        currentWebUtteranceId = webUtteranceId
        isWebAudioPlaying = false
        isUserPaused = false

        // Keep history for rewinding sentences seamlessly
        if (webSpeechHistory.isEmpty() || webSpeechHistory.lastOrNull()?.text != cleanText) {
            webSpeechHistory.add(WebSpeechHistoryItem(cleanText, title, webUtteranceId))
            if (webSpeechHistory.size > 300) {
                webSpeechHistory.removeAt(0)
            }
        }
        webHistoryIndex = webSpeechHistory.size - 1

        if (!_playbackState.value.isInitialized || tts == null) {
            Log.d(TAG, "TTS not ready yet, queuing speakFromWeb")
            pendingSpeechAction = { speakFromWeb(text, title, webUtteranceId) }
            return
        }

        _playbackState.update {
            it.copy(
                chapterTitle = title.ifBlank { "อ่านนิยายเว็บ" },
                currentText = cleanText,
                isPlaying = true,
                isPaused = false,
                engineName = "เสียงในเครื่อง (Device TTS)"
            )
        }

        val currentRate = _playbackState.value.speechRate.takeIf { it in 0.5f..2.5f } ?: prefs.defaultRate
        val currentPitch = _playbackState.value.speechPitch.takeIf { it in 0.5f..1.8f } ?: prefs.defaultPitch
        applySpeechParamsIfNeeded(currentRate, currentPitch)

        if (cleanText.any { it in '\u0E00'..'\u0E7F' } &&
            tts?.voice?.locale?.language?.equals("th", ignoreCase = true) != true
        ) {
            try {
                tts?.language = Locale("th", "TH")
                _playbackState.value.selectedVoiceName?.let { vName ->
                    if (tts?.voice?.name != vName) setVoice(vName)
                }
            } catch (e: Exception) {}
        }

        val elapsedSinceNotifResume = android.os.SystemClock.elapsedRealtime() - lastNotificationResumeMs
        if (elapsedSinceNotifResume < 1200L &&
            _playbackState.value.isPlaying &&
            !isUserPaused &&
            activeSpeakingText == cleanText &&
            !activeSpeakingUtteranceId.isNullOrBlank()
        ) {
            // Notification resume already started speaking this exact text; avoid QUEUE_FLUSH syllable cut-off.
            lastAliasUtteranceId = activeSpeakingUtteranceId!! to webUtteranceId
            currentWebUtteranceId = webUtteranceId
            Log.d(TAG, "Skipping duplicate speakFromWeb right after notification resume: $webUtteranceId")
            return
        }

        val utteranceId = "web_utt_$webUtteranceId"
        lastAliasUtteranceId = null
        activeSpeakingText = cleanText
        activeSpeakingUtteranceId = utteranceId
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)

        // Start/update foreground notification right after dispatching speech (avoids duplicate notify)
        startAsForegroundService()
    }

    fun onWebAudioStarted(title: String, text: String, engineName: String) {
        val isDeviceTts = engineName.contains("Device", ignoreCase = true) || engineName.contains("ในเครื่อง", ignoreCase = true)
        val safeTitle = title.trim().takeIf { it.isNotBlank() && !isPlaceholderSpeechText(it) }
        val safeText = text.trim().takeIf { it.isNotBlank() && !isPlaceholderSpeechText(it) }
        webIdleJob?.cancel()
        if (isDeviceTts) {
            currentAudioSourceType = AudioSourceType.WEB_SPEECH_API
            isWebAudioPlaying = false
            isUserPaused = false
            _playbackState.update {
                it.copy(
                    isPlaying = true,
                    isPaused = false,
                    chapterTitle = safeTitle ?: it.chapterTitle.ifBlank { "กำลังอ่านนิยาย" },
                    currentText = safeText ?: it.currentText,
                    engineName = "เสียงในเครื่อง (Device TTS)"
                )
            }
            startAsForegroundService()
            return
        }

        currentAudioSourceType = AudioSourceType.WEB_AUDIO_STREAM
        isWebAudioPlaying = true
        isUserPaused = false
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }
        _playbackState.update {
            it.copy(
                isPlaying = true,
                isPaused = false,
                chapterTitle = safeTitle ?: it.chapterTitle.ifBlank { "กำลังอ่านนิยาย" },
                currentText = safeText ?: it.currentText,
                engineName = engineName.ifBlank { "Google / Microsoft TTS" }
            )
        }
        startAsForegroundService()
        startWebStreamKeepAlive()
    }

    fun onWebAudioPaused() {
        webIdleJob?.cancel()
        if (currentAudioSourceType != AudioSourceType.WEB_AUDIO_STREAM) {
            // NEVER pause or kill on-device Web Speech API when HTML5 audio triggers pause events
            return
        }
        // Grace period before setting isPlaying = false to prevent button flickering or cutting off between audio chunks in background
        webIdleJob = serviceScope.launch {
            kotlinx.coroutines.delay(12000L)
            if (currentAudioSourceType == AudioSourceType.WEB_AUDIO_STREAM) {
                isWebAudioPlaying = false
                stopWebStreamKeepAlive()
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        isPaused = true
                    )
                }
                updateForegroundNotification()
            }
        }
    }

    fun onWebAudioEnded() {
        webIdleJob?.cancel()
        if (currentAudioSourceType != AudioSourceType.WEB_AUDIO_STREAM) {
            return
        }
        webIdleJob = serviceScope.launch {
            kotlinx.coroutines.delay(12000L)
            if (currentAudioSourceType == AudioSourceType.WEB_AUDIO_STREAM) {
                isWebAudioPlaying = false
                stopWebStreamKeepAlive()
                _playbackState.update { it.copy(isPlaying = false, isPaused = false) }
                updateForegroundNotification()
            }
        }
    }

    private fun speakParagraphInternal(index: Int) {
        val state = _playbackState.value
        if (index < 0 || index >= state.paragraphs.size) return

        val textToSpeak = state.paragraphs[index].trim()
        if (textToSpeak.isBlank()) {
            handleParagraphCompleted()
            return
        }

        currentAudioSourceType = AudioSourceType.LOCAL_DOCUMENT

        _playbackState.update {
            it.copy(
                activeParagraphIndex = index,
                currentText = textToSpeak,
                isPlaying = true,
                isPaused = false
            )
        }

        updateForegroundNotification()

        currentUtteranceId++
        val utteranceId = "novel_tts_${currentUtteranceId}_$index"

        tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun pause() {
        isUserPaused = true
        isWebAudioPlaying = false
        lastNotificationResumeMs = 0L
        activeSpeakingText = null
        activeSpeakingUtteranceId = null
        lastAliasUtteranceId = null
        webIdleJob?.cancel()
        stopWebStreamKeepAlive()
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }
        _playbackState.update { it.copy(isPlaying = false, isPaused = true) }
        updateForegroundNotification()
        com.example.bridge.NovelTtsBridge.notifyPauseFromService()
    }

    fun togglePlayPause() {
        val currentlyPlaying = _playbackState.value.isPlaying || (tts?.isSpeaking == true) || isWebAudioPlaying
        if (currentlyPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun resume() {
        isUserPaused = false
        val state = _playbackState.value
        webIdleJob?.cancel()
        _playbackState.update { it.copy(isPlaying = true, isPaused = false) }
        startAsForegroundService()

        when (currentAudioSourceType) {
            AudioSourceType.LOCAL_DOCUMENT -> {
                if (state.activeParagraphIndex >= 0 && state.activeParagraphIndex < state.paragraphs.size) {
                    speakParagraphInternal(state.activeParagraphIndex)
                } else if (state.paragraphs.isNotEmpty()) {
                    speakParagraphInternal(0)
                }
            }
            AudioSourceType.WEB_AUDIO_STREAM -> {
                // Online audio stream (Google / Microsoft TTS)
                isWebAudioPlaying = true
                if (tts?.isSpeaking == true) {
                    tts?.stop()
                }
                startWebStreamKeepAlive()
                // NEVER speak with native TTS! Only notify the web reader to resume audio playback
                com.example.bridge.NovelTtsBridge.notifyPlayResumeFromService()
            }
            AudioSourceType.WEB_SPEECH_API -> {
                // Device TTS (Web Speech API)
                val rate = _playbackState.value.speechRate.takeIf { it in 0.5f..2.5f } ?: prefs.defaultRate
                val pitch = _playbackState.value.speechPitch.takeIf { it in 0.5f..1.8f } ?: prefs.defaultPitch
                applySpeechParamsIfNeeded(rate, pitch)
                _playbackState.value.selectedVoiceName?.let { vName ->
                    if (tts?.voice?.name != vName) setVoice(vName)
                }

                val textToSpeak = when {
                    !isPlaceholderSpeechText(state.currentText) -> state.currentText.trim()
                    webSpeechHistory.isNotEmpty() -> {
                        val candidateIndex = webHistoryIndex.coerceIn(0, webSpeechHistory.lastIndex)
                        val foundIndex = (candidateIndex downTo 0).firstOrNull {
                            !isPlaceholderSpeechText(webSpeechHistory[it].text)
                        }
                        if (foundIndex != null) {
                            webHistoryIndex = foundIndex
                            val item = webSpeechHistory[foundIndex]
                            currentWebUtteranceId = item.utteranceId
                            item.text.trim()
                        } else {
                            ""
                        }
                    }
                    else -> ""
                }

                var nativeAlreadyPlaying = false
                if (textToSpeak.isNotBlank()) {
                    val uttId = currentWebUtteranceId ?: "0"
                    val utteranceId = "web_utt_$uttId"
                    _playbackState.update {
                        it.copy(
                            currentText = textToSpeak,
                            isPlaying = true,
                            isPaused = false
                        )
                    }
                    if (textToSpeak.any { it in '\u0E00'..'\u0E7F' } &&
                        tts?.voice?.locale?.language?.equals("th", ignoreCase = true) != true
                    ) {
                        try {
                            tts?.language = Locale("th", "TH")
                            _playbackState.value.selectedVoiceName?.let { vName -> setVoice(vName) }
                        } catch (e: Exception) {}
                    }
                    lastNotificationResumeMs = android.os.SystemClock.elapsedRealtime()
                    lastAliasUtteranceId = null
                    activeSpeakingText = textToSpeak
                    activeSpeakingUtteranceId = utteranceId
                    tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                    nativeAlreadyPlaying = true
                }
                com.example.bridge.NovelTtsBridge.notifyPlayResumeFromService(nativeAlreadyPlaying)
            }
        }
    }

    fun resumeFromWeb() {
        val elapsedSinceNotifResume = android.os.SystemClock.elapsedRealtime() - lastNotificationResumeMs
        if (elapsedSinceNotifResume < 800L && _playbackState.value.isPlaying && !isUserPaused) {
            Log.d(TAG, "Ignoring bounce-back resumeFromWeb right after notification resume")
            return
        }
        isUserPaused = false
        currentAudioSourceType = AudioSourceType.WEB_SPEECH_API
        isWebAudioPlaying = false
        val state = _playbackState.value
        webIdleJob?.cancel()
        _playbackState.update { it.copy(isPlaying = true, isPaused = false, engineName = "เสียงในเครื่อง (Device TTS)") }
        startAsForegroundService()

        val rate = _playbackState.value.speechRate.takeIf { it in 0.5f..2.5f } ?: prefs.defaultRate
        val pitch = _playbackState.value.speechPitch.takeIf { it in 0.5f..1.8f } ?: prefs.defaultPitch
        applySpeechParamsIfNeeded(rate, pitch)
        _playbackState.value.selectedVoiceName?.let { vName ->
            if (tts?.voice?.name != vName) setVoice(vName)
        }

        val textToSpeak = when {
            !isPlaceholderSpeechText(state.currentText) -> state.currentText.trim()
            webSpeechHistory.isNotEmpty() -> {
                val candidateIndex = webHistoryIndex.coerceIn(0, webSpeechHistory.lastIndex)
                val foundIndex = (candidateIndex downTo 0).firstOrNull {
                    !isPlaceholderSpeechText(webSpeechHistory[it].text)
                }
                if (foundIndex != null) {
                    webHistoryIndex = foundIndex
                    val item = webSpeechHistory[foundIndex]
                    currentWebUtteranceId = item.utteranceId
                    item.text.trim()
                } else {
                    ""
                }
            }
            else -> ""
        }

        if (textToSpeak.isNotBlank()) {
            val uttId = currentWebUtteranceId ?: "0"
            val utteranceId = "web_utt_$uttId"
            _playbackState.update {
                it.copy(
                    currentText = textToSpeak,
                    isPlaying = true,
                    isPaused = false
                )
            }
            if (textToSpeak.any { it in '\u0E00'..'\u0E7F' } &&
                tts?.voice?.locale?.language?.equals("th", ignoreCase = true) != true
            ) {
                try {
                    tts?.language = Locale("th", "TH")
                    _playbackState.value.selectedVoiceName?.let { vName -> setVoice(vName) }
                } catch (e: Exception) {}
            }
            lastAliasUtteranceId = null
            activeSpeakingText = textToSpeak
            activeSpeakingUtteranceId = utteranceId
            tts?.speak(textToSpeak, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
        // Do NOT call notifyPlayResumeFromService() here because web initiated the resume
    }

    fun pauseFromWeb() {
        if (currentAudioSourceType == AudioSourceType.WEB_AUDIO_STREAM) return
        isUserPaused = true
        isWebAudioPlaying = false
        lastNotificationResumeMs = 0L
        activeSpeakingText = null
        activeSpeakingUtteranceId = null
        lastAliasUtteranceId = null
        webIdleJob?.cancel()
        stopWebStreamKeepAlive()
        if (tts?.isSpeaking == true) {
            tts?.stop()
        }
        _playbackState.update { it.copy(isPlaying = false, isPaused = true) }
        updateForegroundNotification()
    }

    fun stopFromWeb() {
        if (isUserPaused || _playbackState.value.isPaused) {
            Log.d(TAG, "Ignoring stopFromWeb because playback is paused from notification")
            return
        }
        isUserPaused = false
        isWebAudioPlaying = false
        lastNotificationResumeMs = 0L
        activeSpeakingText = null
        activeSpeakingUtteranceId = null
        lastAliasUtteranceId = null
        webIdleJob?.cancel()
        stopWebStreamKeepAlive()
        tts?.stop()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isPaused = false
            )
        }
        updateForegroundNotification()
    }

    fun stop() {
        isUserPaused = false
        isWebAudioPlaying = false
        lastNotificationResumeMs = 0L
        activeSpeakingText = null
        activeSpeakingUtteranceId = null
        lastAliasUtteranceId = null
        webIdleJob?.cancel()
        stopWebStreamKeepAlive()
        tts?.stop()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isPaused = false,
                activeParagraphIndex = -1,
                currentText = "",
                paragraphs = emptyList()
            )
        }
        updateForegroundNotification()
        com.example.bridge.NovelTtsBridge.notifyStopFromService()
    }

    fun skipNext() {
        isUserPaused = false
        val state = _playbackState.value
        when (currentAudioSourceType) {
            AudioSourceType.LOCAL_DOCUMENT -> {
                if (state.paragraphs.isNotEmpty() && state.activeParagraphIndex < state.paragraphs.size - 1) {
                    val nextIndex = (state.activeParagraphIndex + 1).coerceAtMost(state.paragraphs.size - 1)
                    speakParagraphInternal(nextIndex)
                }
            }
            AudioSourceType.WEB_AUDIO_STREAM -> {
                // Online audio stream (Google / Microsoft TTS)
                // NEVER speak with native TTS! Only notify the web reader to skip to the next chunk/sentence
                com.example.bridge.NovelTtsBridge.notifyNextFromService()
            }
            AudioSourceType.WEB_SPEECH_API -> {
                // Device TTS (Web Speech API)
                if (webSpeechHistory.isNotEmpty() && webHistoryIndex >= 0 && webHistoryIndex < webSpeechHistory.size - 1) {
                    webHistoryIndex++
                    val nextItem = webSpeechHistory[webHistoryIndex]
                    webIdleJob?.cancel()
                    currentWebUtteranceId = nextItem.utteranceId
                    _playbackState.update {
                        it.copy(
                            chapterTitle = nextItem.title.ifBlank { "อ่านนิยายเว็บ" },
                            currentText = nextItem.text,
                            isPlaying = true,
                            isPaused = false
                        )
                    }
                    updateForegroundNotification()
                    val utteranceId = "web_utt_${nextItem.utteranceId}"
                    tts?.speak(nextItem.text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                }
                com.example.bridge.NovelTtsBridge.notifyNextFromService()
            }
        }
    }

    fun skipPrevious() {
        isUserPaused = false
        val state = _playbackState.value
        when (currentAudioSourceType) {
            AudioSourceType.LOCAL_DOCUMENT -> {
                if (state.paragraphs.isNotEmpty() && state.activeParagraphIndex > 0) {
                    val prevIndex = (state.activeParagraphIndex - 1).coerceAtLeast(0)
                    speakParagraphInternal(prevIndex)
                }
            }
            AudioSourceType.WEB_AUDIO_STREAM -> {
                // Online audio stream (Google / Microsoft TTS)
                // NEVER speak with native TTS! Only notify the web reader to skip to the previous chunk/sentence
                com.example.bridge.NovelTtsBridge.notifyPrevFromService()
            }
            AudioSourceType.WEB_SPEECH_API -> {
                // Device TTS (Web Speech API)
                if (webSpeechHistory.isNotEmpty() && webHistoryIndex > 0) {
                    webHistoryIndex--
                    val prevItem = webSpeechHistory[webHistoryIndex]
                    webIdleJob?.cancel()
                    currentWebUtteranceId = prevItem.utteranceId
                    _playbackState.update {
                        it.copy(
                            chapterTitle = prevItem.title.ifBlank { "อ่านนิยายเว็บ" },
                            currentText = prevItem.text,
                            isPlaying = true,
                            isPaused = false
                        )
                    }
                    updateForegroundNotification()
                    val utteranceId = "web_utt_${prevItem.utteranceId}"
                    tts?.speak(prevItem.text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                }
                com.example.bridge.NovelTtsBridge.notifyPrevFromService()
            }
        }
    }

    fun setSpeechRate(rate: Float) {
        val cleanRate = rate.coerceIn(0.5f, 2.5f)
        tts?.setSpeechRate(cleanRate)
        lastAppliedRate = cleanRate
        prefs.defaultRate = cleanRate
        _playbackState.update { it.copy(speechRate = cleanRate) }
    }

    fun setSpeechPitch(pitch: Float) {
        val cleanPitch = pitch.coerceIn(0.5f, 1.8f)
        tts?.setPitch(cleanPitch)
        lastAppliedPitch = cleanPitch
        prefs.defaultPitch = cleanPitch
        _playbackState.update { it.copy(speechPitch = cleanPitch) }
    }

    fun setVoice(voiceName: String) {
        try {
            val allVoices = tts?.voices
            val targetVoice = allVoices?.find { it.name.equals(voiceName, ignoreCase = true) }
                ?: allVoices?.find { it.name.contains(voiceName, ignoreCase = true) }
                ?: allVoices?.find { voiceName.contains(it.name, ignoreCase = true) }
                ?: (if (voiceName.contains("thai", ignoreCase = true) || voiceName.contains("th-", ignoreCase = true)) {
                    allVoices?.find { it.locale.language.equals("th", ignoreCase = true) }
                } else null)

            if (targetVoice != null) {
                tts?.voice = targetVoice
                prefs.selectedVoice = targetVoice.name
                _playbackState.update { it.copy(selectedVoiceName = targetVoice.name) }
                Log.d(TAG, "Voice changed and saved: ${targetVoice.name}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error changing voice", e)
        }
    }

    private fun startAsForegroundService() {
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Unable to start foreground service: ${e.message}", e)
        }
    }

    private fun updateForegroundNotification() {
        val notification = buildNotification()
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun stopForegroundIfIdle() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    fun refreshNotification() {
        updateForegroundNotification()
    }

    private fun bindNotificationSlot(
        views: RemoteViews,
        slotId: Int,
        item: NotificationItemType?,
        isPlaying: Boolean,
        buttonSize: NotificationButtonSize,
        pendingPrev: PendingIntent,
        pendingPlayPause: PendingIntent,
        pendingNext: PendingIntent,
        pendingStop: PendingIntent
    ) {
        if (item == null || item == NotificationItemType.TEXT) {
            views.setViewVisibility(slotId, View.GONE)
            return
        }
        views.setViewVisibility(slotId, View.VISIBLE)

        val isPlay = item == NotificationItemType.PLAY_PAUSE
        val sizeDp = if (isPlay) buttonSize.playButtonDp else buttonSize.buttonDp
        val padPx = (buttonSize.paddingDp * resources.displayMetrics.density).toInt()
        views.setViewPadding(slotId, padPx, padPx, padPx, padPx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewLayoutWidth(slotId, sizeDp.toFloat(), android.util.TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(slotId, sizeDp.toFloat(), android.util.TypedValue.COMPLEX_UNIT_DIP)
        }

        when (item) {
            NotificationItemType.PREV -> {
                views.setInt(slotId, "setBackgroundResource", R.drawable.bg_notif_btn_glass)
                views.setImageViewResource(slotId, R.drawable.ic_notif_prev)
                views.setContentDescription(slotId, "ย้อนกลับ")
                views.setOnClickPendingIntent(slotId, pendingPrev)
            }
            NotificationItemType.PLAY_PAUSE -> {
                views.setInt(slotId, "setBackgroundResource", R.drawable.bg_notif_play_amber)
                views.setImageViewResource(
                    slotId,
                    if (isPlaying) R.drawable.ic_notif_pause_dark else R.drawable.ic_notif_play_dark
                )
                views.setContentDescription(slotId, if (isPlaying) "พัก" else "เล่น")
                views.setOnClickPendingIntent(slotId, pendingPlayPause)
            }
            NotificationItemType.NEXT -> {
                views.setInt(slotId, "setBackgroundResource", R.drawable.bg_notif_btn_glass)
                views.setImageViewResource(slotId, R.drawable.ic_notif_next)
                views.setContentDescription(slotId, "ถัดไป")
                views.setOnClickPendingIntent(slotId, pendingNext)
            }
            NotificationItemType.STOP -> {
                views.setInt(slotId, "setBackgroundResource", R.drawable.bg_notif_btn_glass)
                views.setImageViewResource(slotId, R.drawable.ic_notif_stop)
                views.setContentDescription(slotId, "หยุด")
                views.setOnClickPendingIntent(slotId, pendingStop)
            }
            NotificationItemType.TEXT -> Unit
        }
    }

    private fun buildNotification(): Notification {
        val state = _playbackState.value
        val title = state.chapterTitle.ifBlank { "เครื่องเล่นเสียงนิยาย" }
        val paraInfo = if (state.totalParagraphs > 0 && state.activeParagraphIndex >= 0) {
            "ย่อหน้าที่ ${state.activeParagraphIndex + 1} จาก ${state.totalParagraphs}"
        } else if (state.currentText.isNotBlank()) {
            state.currentText.take(60)
        } else {
            "พร้อมอ่านเสียงภาษาไทยเบื้องหลัง"
        }

        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingContentIntent = PendingIntent.getActivity(
            this,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Previous intent
        val prevIntent = Intent(this, TtsForegroundService::class.java).apply { action = ACTION_PREV }
        val pendingPrev = PendingIntent.getService(this, 1, prevIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // Play/Pause toggle intent
        val playPauseIntent = Intent(this, TtsForegroundService::class.java).apply {
            action = if (state.isPlaying) ACTION_PAUSE else ACTION_PLAY
        }
        val pendingPlayPause = PendingIntent.getService(this, 2, playPauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // Next intent
        val nextIntent = Intent(this, TtsForegroundService::class.java).apply { action = ACTION_NEXT }
        val pendingNext = PendingIntent.getService(this, 3, nextIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // Stop intent
        val stopIntent = Intent(this, TtsForegroundService::class.java).apply { action = ACTION_STOP }
        val pendingStop = PendingIntent.getService(this, 4, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val layoutConfig = prefs.getNotificationLayoutConfig()

        return try {
            val isPlaying = state.isPlaying
            val compactViews = RemoteViews(packageName, R.layout.notification_custom_player).apply {
                setTextViewText(R.id.txt_notif_title, title)
                setTextViewText(R.id.txt_notif_subtitle, paraInfo)

                val leftSlots = intArrayOf(
                    R.id.notif_slot_left_0,
                    R.id.notif_slot_left_1,
                    R.id.notif_slot_left_2,
                    R.id.notif_slot_left_3
                )
                val rightSlots = intArrayOf(
                    R.id.notif_slot_right_0,
                    R.id.notif_slot_right_1,
                    R.id.notif_slot_right_2,
                    R.id.notif_slot_right_3
                )

                val showText = layoutConfig.showText
                setViewVisibility(R.id.notif_info_block, if (showText) View.VISIBLE else View.GONE)
                setViewVisibility(R.id.notif_left_spacer, if (showText) View.GONE else View.VISIBLE)
                setViewVisibility(R.id.notif_right_spacer, if (showText) View.GONE else View.VISIBLE)

                val leftButtons = layoutConfig.leftButtons
                val rightButtons = layoutConfig.rightButtons

                leftSlots.forEachIndexed { idx, slotId ->
                    bindNotificationSlot(
                        views = this,
                        slotId = slotId,
                        item = leftButtons.getOrNull(idx),
                        isPlaying = isPlaying,
                        buttonSize = layoutConfig.buttonSize,
                        pendingPrev = pendingPrev,
                        pendingPlayPause = pendingPlayPause,
                        pendingNext = pendingNext,
                        pendingStop = pendingStop
                    )
                }
                rightSlots.forEachIndexed { idx, slotId ->
                    bindNotificationSlot(
                        views = this,
                        slotId = slotId,
                        item = rightButtons.getOrNull(idx),
                        isPlaying = isPlaying,
                        buttonSize = layoutConfig.buttonSize,
                        pendingPrev = pendingPrev,
                        pendingPlayPause = pendingPlayPause,
                        pendingNext = pendingNext,
                        pendingStop = pendingStop
                    )
                }

                setOnClickPendingIntent(R.id.notif_root, pendingContentIntent)
            }

            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_play)
                .setContentIntent(pendingContentIntent)
                .setOngoing(state.isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(compactViews)
                .build()
        } catch (e: Exception) {
            Log.e("TtsService", "Error creating custom notification, fallback to standard", e)
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(paraInfo)
                .setSmallIcon(R.drawable.ic_notif_play)
                .setContentIntent(pendingContentIntent)
                .setOngoing(state.isPlaying)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .addAction(R.drawable.ic_notif_prev, "ย้อนบรรทัด", pendingPrev)
                .addAction(if (state.isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play, if (state.isPlaying) "พัก" else "เล่น", pendingPlayPause)
                .addAction(R.drawable.ic_notif_next, "ถัดไป", pendingNext)
                .build()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "เสียงอ่านนิยายเบื้องหลัง (Novel TTS)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "การแจ้งเตือนควบคุมเสียงอ่านนิยายภาษาไทยไม่ดับเบื้องหลัง"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun triggerClickHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(20L, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(20L)
            }
        } catch (e: Exception) {
            // Ignore if vibration is not supported on device
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != null) {
            triggerClickHaptic()
        }
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> togglePlayPause()
            ACTION_PLAY -> resume()
            ACTION_PAUSE -> pause()
            ACTION_PREV -> skipPrevious()
            ACTION_NEXT -> skipNext()
            ACTION_STOP -> stop()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (instance == this) {
            instance = null
        }
        stopWebStreamKeepAlive()
        tts?.stop()
        tts?.shutdown()
        tts = null
        releaseWakeLock()
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: TtsForegroundService? = null
            private set

        const val TAG = "TtsForegroundService"
        const val CHANNEL_ID = "novel_tts_playback_channel"
        const val NOTIFICATION_ID = 10086

        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.noveltts.ACTION_TOGGLE_PLAY_PAUSE"
        const val ACTION_PLAY = "com.example.noveltts.ACTION_PLAY"
        const val ACTION_PAUSE = "com.example.noveltts.ACTION_PAUSE"
        const val ACTION_PREV = "com.example.noveltts.ACTION_PREV"
        const val ACTION_NEXT = "com.example.noveltts.ACTION_NEXT"
        const val ACTION_STOP = "com.example.noveltts.ACTION_STOP"

        private val PLACEHOLDER_SPEECH_STRINGS = setOf(
            "กำลังเล่นเสียง...",
            "กำลังเล่นเสียง…",
            "กำลังเล่นเสียง",
            "กำลังอ่านนิยาย",
            "กำลังอ่านนิยาย...",
            "กำลังอ่านนิยายเว็บ",
            "กำลังโหลด...",
            "กำลังโหลด…",
            "กำลังโหลด",
            "กำลังเตรียมเสียง...",
            "กำลังเตรียมเสียง",
            "กำลังสร้างเสียง...",
            "กำลังสร้างเสียง",
            "กำลังประมวลผล...",
            "พร้อมอ่านเสียงภาษาไทยเบื้องหลัง",
            "ไม่ได้เล่น",
            "อ่านนิยายเว็บ"
        )
        private val PLACEHOLDER_LOADING_REGEX = Regex("^กำลัง.{0,20}(\\.{2,}|…)$")
    }
}
