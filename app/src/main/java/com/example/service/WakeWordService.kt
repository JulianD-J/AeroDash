package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.VoiceAssistantState
import com.example.model.WakeWordEvent
import com.example.util.PreferencesManager
import com.example.voice.KwsAssetHelper
import com.example.voice.KwsModelPaths
import com.example.voice.VoiceAssistantBus
import com.example.voice.VoiceCommandHandler
import com.example.voice.VoiceCommandParser
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Single-owner continuous AudioRecord target mode.
 * Keeping AudioRecord open and draining during MUTED_HAL_WARM avoids hardware open/close glitches
 * common on Chinese Android 10 head-unit audio HALs.
 */
enum class AudioStreamTarget {
    KWS_WAKE_WORD,
    MUTED_HAL_WARM,
    STT_COMMAND
}

/**
 * Always-on offline Zipformer KWS + lazy-loaded OnlineRecognizer STT foreground service tuned for
 * Chinese Android 10 (API 29) 4 GB RAM car head units (`numThreads = 2`, 16kHz PCM_16BIT mono)
 * AND strict Android 14-16 (`targetSdk = 36`) microphone FGS + native crash circuit-breaker safety.
 */
class WakeWordService : Service() {

    companion object {
        private const val TAG = "WakeWordService"
        private const val CHANNEL_ID = "aerodash_voice_channel"
        private const val NOTIFICATION_ID = 4109
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 1600 // 100ms frame
        const val COMMAND_MAX_DURATION_MS = 6_000L

        const val ACTION_START_OR_RESUME = "com.aistudio.aerodash.ACTION_START_WAKE_WORD"
        const val ACTION_PREPARE_MUTED_COMMAND = "com.aistudio.aerodash.ACTION_PREPARE_MUTED_COMMAND"
        const val ACTION_RELOAD_CONFIG = "com.aistudio.aerodash.ACTION_RELOAD_WAKE_CONFIG"
        const val ACTION_STOP_SERVICE = "com.aistudio.aerodash.ACTION_STOP_WAKE_WORD"
        const val EXTRA_THRESHOLD = "extra_threshold"

        @Volatile
        private var activeInstance: WakeWordService? = null

        @Volatile
        private var desiredTarget: AudioStreamTarget = AudioStreamTarget.KWS_WAKE_WORD

        @Volatile
        private var sttSessionStartMs: Long = 0L

        @Volatile
        private var activeSttGenerationId: Long = 0L

        @Volatile
        private var sttLastPartial: String = ""

        @Volatile
        private var sttLatestNonBlank: String = ""

        private fun hasMicPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context.applicationContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun startOrResume(context: Context, threshold: Float? = null) {
            val appCtx = context.applicationContext
            if (!hasMicPermission(appCtx)) {
                VoiceAssistantBus.setMicPermission(false)
                VoiceAssistantBus.setAssistantState(VoiceAssistantState.PERMISSION_REQUIRED)
                return
            }
            val kwsKey = KwsAssetHelper.engineAbiKey("KWS")
            if (KwsAssetHelper.isEngineQuarantined(appCtx, kwsKey)) {
                VoiceAssistantBus.setAssistantState(
                    VoiceAssistantState.DISABLED,
                    "Voice wake standby (previous native fault on this CPU — tap Retry in Settings)"
                )
                return
            }

            desiredTarget = AudioStreamTarget.KWS_WAKE_WORD
            val inst = activeInstance
            if (inst != null && inst.isListeningActive) {
                if (threshold != null) {
                    inst.currentThreshold = threshold.coerceIn(0.15f, 0.35f)
                }
                VoiceAssistantBus.setAssistantState(VoiceAssistantState.LISTENING_WAKE_WORD)
                return
            }

            val intent = Intent(appCtx, WakeWordService::class.java).apply {
                action = ACTION_START_OR_RESUME
                if (threshold != null) putExtra(EXTRA_THRESHOLD, threshold)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Unable to start WakeWordService: ${e.message}")
                VoiceAssistantBus.setAssistantState(
                    VoiceAssistantState.DISABLED,
                    "Voice standby (${e.javaClass.simpleName})"
                )
            }
        }

        /**
         * Ensures the single continuous AudioRecord + KWS loop are running while
         * parking the PCM router in MUTED_HAL_WARM during chime playback and audio ducking,
         * and lazy-warms OnlineRecognizer on demand for the incoming command.
         */
        fun prepareMutedHalForCommand(context: Context) {
            val appCtx = context.applicationContext
            if (!hasMicPermission(appCtx)) {
                VoiceAssistantBus.setMicPermission(false)
                VoiceAssistantBus.setAssistantState(VoiceAssistantState.PERMISSION_REQUIRED)
                return
            }
            desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
            activeInstance?.let { inst ->
                inst.resetSttStreamLocked()
                inst.ensureSttRecognizerLazyAsync()
                if (inst.isCaptureActiveAndSttReady()) {
                    return
                }
            }
            val intent = Intent(appCtx, WakeWordService::class.java).apply {
                action = ACTION_PREPARE_MUTED_COMMAND
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(appCtx, intent)
                } else {
                    appCtx.startService(intent)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Unable to prepare WakeWordService for command: ${e.message}")
            }
        }

        /**
         * Instantly routes the live AudioRecord PCM stream into Sherpa-ONNX OnlineRecognizer
         * without closing or reopening microphone hardware.
         */
        fun enterSttCommand(generationId: Long): Boolean {
            val inst = activeInstance
            if (inst == null || !inst.isCaptureActiveAndSttReady()) {
                return false
            }
            activeSttGenerationId = generationId
            sttLastPartial = ""
            sttLatestNonBlank = ""
            inst.resetSttStreamLocked()
            sttSessionStartMs = SystemClock.elapsedRealtime()
            desiredTarget = AudioStreamTarget.STT_COMMAND
            Log.i(TAG, "Instant PCM switch -> STT_COMMAND (gen=$generationId)")
            return true
        }

        fun parkMutedHalWarm() {
            desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
            activeInstance?.resetSttStreamLocked()
        }

        fun resumeWakeWord(context: Context) {
            val inst = activeInstance
            inst?.resetKwsStreamLocked()
            inst?.resetSttStreamLocked()
            desiredTarget = AudioStreamTarget.KWS_WAKE_WORD
            if (inst == null || !inst.isListeningActive) {
                startOrResume(context, VoiceAssistantBus.uiState.value.sensitivityThreshold)
            } else {
                Log.i(TAG, "Instant PCM switch -> KWS_WAKE_WORD (AudioRecord stayed open)")
            }
        }

        fun isAudioHalAndSttReady(): Boolean {
            return activeInstance?.isCaptureActiveAndSttReady() == true
        }

        fun currentPartialTranscript(): String = sttLatestNonBlank

        fun reloadThreshold(context: Context, threshold: Float) {
            val clamped = threshold.coerceIn(0.15f, 0.35f)
            val inst = activeInstance ?: return
            inst.currentThreshold = clamped
            inst.scheduleReloadThreshold()
        }

        fun stop(context: Context) {
            desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
            val appCtx = context.applicationContext
            activeInstance?.requestSafeStop()
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.DISABLED)
            try {
                appCtx.stopService(Intent(appCtx, WakeWordService::class.java))
            } catch (_: Throwable) {}
        }

        fun retryNativeEngine(context: Context) {
            val appCtx = context.applicationContext
            KwsAssetHelper.clearQuarantine(appCtx)
            VoiceAssistantBus.updateState { it.copy(errorMessage = null) }
            startOrResume(appCtx, VoiceAssistantBus.uiState.value.sensitivityThreshold)
        }

        /**
         * Builds the streaming Zipformer2 OnlineRecognizerConfig using the same bundled KWS int8
         * transducer weights with ~1.5s trailing-silence endpointing and 6.0s hard utterance cap.
         */
        fun buildOnlineRecognizerConfig(
            paths: KwsModelPaths,
            useHotwords: Boolean = true
        ): OnlineRecognizerConfig {
            return OnlineRecognizerConfig(
                featConfig = FeatureConfig(
                    sampleRate = SAMPLE_RATE,
                    featureDim = 80
                ),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = paths.encoderPath,
                        decoder = paths.decoderPath,
                        joiner = paths.joinerPath
                    ),
                    tokens = paths.tokensPath,
                    numThreads = 2,
                    debug = false,
                    modelType = "zipformer2"
                ),
                endpointConfig = EndpointConfig(
                    rule1 = EndpointRule(
                        mustContainNonSilence = false,
                        minTrailingSilence = 4.5f,
                        minUtteranceLength = 0.0f
                    ),
                    rule2 = EndpointRule(
                        mustContainNonSilence = true,
                        minTrailingSilence = 0.65f,
                        minUtteranceLength = 0.0f
                    ),
                    rule3 = EndpointRule(
                        mustContainNonSilence = false,
                        minTrailingSilence = 0.0f,
                        minUtteranceLength = 5.5f
                    )
                ),
                enableEndpoint = true,
                decodingMethod = if (useHotwords) "modified_beam_search" else "greedy_search",
                maxActivePaths = 4,
                hotwordsFile = if (useHotwords) paths.sttHotwordsPath else "",
                hotwordsScore = if (useHotwords) 1.6f else 1.5f
            )
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var isListeningActive = false

    @Volatile
    private var isStopping = false

    @Volatile
    private var currentThreshold = 0.22f

    private var captureThread: Thread? = null
    private val engineLock = Any()
    private var keywordSpotter: KeywordSpotter? = null
    private var kwsStream: OnlineStream? = null
    private var onlineRecognizer: OnlineRecognizer? = null
    private var sttStream: OnlineStream? = null
    private var cachedPaths: KwsModelPaths? = null
    private var audioRecord: AudioRecord? = null
    private var screenWakeReceiver: BroadcastReceiver? = null
    private var initJob: Job? = null
    private var sttWarmJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        createNotificationChannel()
        registerScreenAndUserReceivers()
        VoiceCommandHandler.init(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SERVICE) {
            desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
            stopCaptureLoop()
            releaseAllEngines()
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.DISABLED)
            try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Throwable) {}
            stopSelf()
            return START_NOT_STICKY
        }

        // Strict Android 14-16 check BEFORE calling startForeground(FOREGROUND_SERVICE_TYPE_MICROPHONE)
        if (!hasMicPermission(applicationContext)) {
            VoiceAssistantBus.setMicPermission(false)
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.PERMISSION_REQUIRED)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!ensureForeground()) {
            // Never allow ForegroundServiceDidNotStartInTimeException crash if FGS start wasn't permitted
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.DISABLED, "Foreground mic waiting for resume")
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_PREPARE_MUTED_COMMAND -> {
                desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
                initJob?.cancel()
                initJob = serviceScope.launch {
                    val prefs = PreferencesManager(applicationContext).preferencesFlow.first()
                    currentThreshold = prefs.voiceSensitivityThreshold
                    if (startEnginesAndLoopIfPermitted(updateStateToKws = false)) {
                        ensureSttLoadedLocked()
                    }
                }
                return START_STICKY
            }

            ACTION_RELOAD_CONFIG -> {
                val newThreshold = intent.getFloatExtra(EXTRA_THRESHOLD, currentThreshold).coerceIn(0.15f, 0.35f)
                currentThreshold = newThreshold
                scheduleReloadThreshold()
                return START_STICKY
            }

            else -> {
                val passedThresh = intent?.getFloatExtra(EXTRA_THRESHOLD, -1f) ?: -1f
                initJob?.cancel()
                initJob = serviceScope.launch {
                    val prefs = PreferencesManager(applicationContext).preferencesFlow.first()
                    currentThreshold = if (passedThresh in 0.15f..0.35f) passedThresh else prefs.voiceSensitivityThreshold
                    if (!prefs.voiceWakeEnabled) {
                        stopCaptureLoop()
                        VoiceAssistantBus.setAssistantState(VoiceAssistantState.DISABLED)
                        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Throwable) {}
                        try { stopSelf() } catch (_: Throwable) {}
                        return@launch
                    }
                    desiredTarget = AudioStreamTarget.KWS_WAKE_WORD
                    startEnginesAndLoopIfPermitted(updateStateToKws = true)
                }
            }
        }

        return START_STICKY
    }

    private fun scheduleReloadThreshold() {
        initJob?.cancel()
        initJob = serviceScope.launch {
            reloadSpotterOnly()
            startEnginesAndLoopIfPermitted(updateStateToKws = desiredTarget == AudioStreamTarget.KWS_WAKE_WORD)
        }
    }

    private fun ensureSttRecognizerLazyAsync() {
        if (onlineRecognizer != null && sttStream != null) return
        if (sttWarmJob?.isActive == true) return
        sttWarmJob = serviceScope.launch {
            ensureSttLoadedLocked()
        }
    }

    private fun isCaptureActiveAndSttReady(): Boolean {
        synchronized(engineLock) {
            return isListeningActive && captureThread?.isAlive == true && onlineRecognizer != null && sttStream != null
        }
    }

    private fun startEnginesAndLoopIfPermitted(updateStateToKws: Boolean): Boolean {
        val granted = hasMicPermission(applicationContext)
        VoiceAssistantBus.setMicPermission(granted)
        if (!granted) {
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.PERMISSION_REQUIRED)
            return false
        }

        val ready = ensureKwsLoadedLocked()
        if (!ready) return false

        if (isListeningActive && captureThread?.isAlive == true) {
            if (updateStateToKws && desiredTarget == AudioStreamTarget.KWS_WAKE_WORD) {
                VoiceAssistantBus.setAssistantState(VoiceAssistantState.LISTENING_WAKE_WORD)
            }
            return true
        }

        startCaptureLoop(updateStateToKws)
        return true
    }

    /**
     * Loads ONLY the lightweight Zipformer2 KeywordSpotter on startup (never eager-loading 2 heavy
     * models simultaneously), protected by asset size validation and a native crash circuit-breaker.
     */
    private fun ensureKwsLoadedLocked(): Boolean {
        synchronized(engineLock) {
            val paths = KwsAssetHelper.ensureModelFiles(applicationContext, currentThreshold)
            cachedPaths = paths
            if (!KwsAssetHelper.validateModelFiles(paths)) {
                VoiceAssistantBus.setAssistantState(
                    VoiceAssistantState.ERROR,
                    "KWS model files missing or truncated"
                )
                return false
            }

            if (keywordSpotter != null && kwsStream != null) {
                return true
            }

            val kwsKey = KwsAssetHelper.engineAbiKey("KWS")
            if (KwsAssetHelper.isEngineQuarantined(applicationContext, kwsKey)) {
                VoiceAssistantBus.setAssistantState(
                    VoiceAssistantState.DISABLED,
                    "Native KWS paused on this CPU (tap COLE for quick commands or Retry in Settings)"
                )
                return false
            }

            return try {
                KwsAssetHelper.armNativeProbe(applicationContext, kwsKey)
                val kwsConfig = KeywordSpotterConfig(
                    featConfig = FeatureConfig(
                        sampleRate = SAMPLE_RATE,
                        featureDim = 80
                    ),
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = paths.encoderPath,
                            decoder = paths.decoderPath,
                            joiner = paths.joinerPath
                        ),
                        tokens = paths.tokensPath,
                        numThreads = 2,
                        debug = false,
                        modelType = "zipformer2"
                    ),
                    maxActivePaths = 4,
                    keywordsFile = paths.keywordsPath,
                    keywordsScore = 1.5f,
                    keywordsThreshold = currentThreshold,
                    numTrailingBlanks = 1
                )
                val kws = KeywordSpotter(assetManager = null, config = kwsConfig)
                val stream = kws.createStream()
                KwsAssetHelper.disarmNativeProbe(applicationContext)
                keywordSpotter = kws
                kwsStream = stream
                Log.i(TAG, "Sherpa-ONNX KWS loaded (numThreads=2, threshold=$currentThreshold)")
                true
            } catch (t: Throwable) {
                KwsAssetHelper.disarmNativeProbe(applicationContext)
                Log.e(TAG, "Failed initializing Sherpa-ONNX KWS: ${t.message}", t)
                VoiceAssistantBus.setAssistantState(
                    VoiceAssistantState.ERROR,
                    "KWS load failed: ${t.message ?: "unknown error"}"
                )
                false
            }
        }
    }

    /**
     * Lazy-loads OnlineRecognizer ONLY when a wake word triggers or the user taps COLE, avoiding
     * dual-session startup spikes and isolating STT hotword/model behavior cleanly.
     */
    private fun ensureSttLoadedLocked(): Boolean {
        synchronized(engineLock) {
            if (onlineRecognizer != null && sttStream != null) return true
            val paths = cachedPaths ?: KwsAssetHelper.ensureModelFiles(applicationContext, currentThreshold).also {
                cachedPaths = it
            }
            if (!KwsAssetHelper.validateModelFiles(paths)) return false

            val sttKey = KwsAssetHelper.engineAbiKey("STT")
            if (KwsAssetHelper.isEngineQuarantined(applicationContext, sttKey)) {
                Log.w(TAG, "STT quarantined on $sttKey; quick-command chips remain active")
                return false
            }

            return try {
                KwsAssetHelper.armNativeProbe(applicationContext, sttKey)
                val recognizer = createOnlineRecognizerWithFallback(paths)
                KwsAssetHelper.disarmNativeProbe(applicationContext)
                if (recognizer == null) {
                    false
                } else {
                    onlineRecognizer = recognizer
                    sttStream = recognizer.createStream()
                    Log.i(TAG, "Sherpa-ONNX OnlineRecognizer STT lazy-loaded (zipformer2, numThreads=2)")
                    true
                }
            } catch (t: Throwable) {
                KwsAssetHelper.disarmNativeProbe(applicationContext)
                Log.e(TAG, "Lazy STT init failed: ${t.message}", t)
                false
            }
        }
    }

    private fun createOnlineRecognizerWithFallback(paths: KwsModelPaths): OnlineRecognizer? {
        // Prefer stable greedy_search on the lightweight 3.3M KWS Zipformer weights first if hotwords fail,
        // avoiding noisy transducer hotword assertion failures on non-BPE token tables.
        return try {
            OnlineRecognizer(
                assetManager = null,
                config = buildOnlineRecognizerConfig(paths, useHotwords = false)
            )
        } catch (t: Throwable) {
            Log.w(TAG, "greedy_search STT init failed (${t.message}), trying modified_beam_search")
            try {
                OnlineRecognizer(
                    assetManager = null,
                    config = buildOnlineRecognizerConfig(paths, useHotwords = true)
                )
            } catch (t2: Throwable) {
                Log.e(TAG, "OnlineRecognizer fallback init failed: ${t2.message}", t2)
                null
            }
        }
    }

    private fun reloadSpotterOnly() {
        synchronized(engineLock) {
            try { kwsStream?.release() } catch (_: Throwable) {}
            kwsStream = null
            try { keywordSpotter?.release() } catch (_: Throwable) {}
            keywordSpotter = null
        }
    }

    private fun startCaptureLoop(updateStateToKws: Boolean) {
        stopCaptureLoop()
        isListeningActive = true
        if (updateStateToKws && desiredTarget == AudioStreamTarget.KWS_WAKE_WORD) {
            VoiceAssistantBus.setAssistantState(VoiceAssistantState.LISTENING_WAKE_WORD)
        }

        val thread = Thread {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {}
            runAudioLoop()
        }.apply {
            name = "AeroDash-Voice-HAL"
            start()
        }
        captureThread = thread
    }

    private fun runAudioLoop() {
        val rawMinBuf = try {
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        } catch (_: Throwable) {
            -1
        }
        if (rawMinBuf <= 0) {
            isListeningActive = false
            VoiceAssistantBus.setAssistantState(
                VoiceAssistantState.ERROR,
                "Audio input unavailable on this device/emulator"
            )
            return
        }
        val minBuf = rawMinBuf.coerceAtLeast(CHUNK_SAMPLES * 2)
        val bufferSizeBytes = (minBuf * 2).coerceAtLeast(CHUNK_SAMPLES * 4)

        var record = openAudioRecordWithFallback(bufferSizeBytes)
        if (record == null) {
            isListeningActive = false
            VoiceAssistantBus.setAssistantState(
                VoiceAssistantState.ERROR,
                "AudioRecord init failed on VOICE_RECOGNITION & MIC"
            )
            return
        }
        audioRecord = record

        val shortBuf = ShortArray(CHUNK_SAMPLES)
        val floatBuf = FloatArray(CHUNK_SAMPLES)
        var consecutiveErrors = 0

        try {
            while (isListeningActive && !Thread.currentThread().isInterrupted) {
                val read = try {
                    record?.read(shortBuf, 0, shortBuf.size) ?: -1
                } catch (_: Throwable) {
                    -1
                }

                if (read < 0) {
                    consecutiveErrors++
                    Log.w(TAG, "AudioRecord read error=$read (attempt $consecutiveErrors) — reinitializing HAL")
                    releaseAudioRecordOnly()
                    if (!isListeningActive) break
                    try {
                        Thread.sleep(400L)
                    } catch (_: InterruptedException) {
                        break
                    }
                    record = openAudioRecordWithFallback(bufferSizeBytes)
                    audioRecord = record
                    resetKwsStreamLocked()
                    resetSttStreamLocked()
                    if (record == null && consecutiveErrors >= 3) {
                        isListeningActive = false
                        VoiceAssistantBus.setAssistantState(
                            VoiceAssistantState.ERROR,
                            "Mic HAL unavailable after sleep / emulator standby"
                        )
                        break
                    }
                    continue
                }

                if (read == 0) continue
                consecutiveErrors = 0

                var sumSq = 0.0
                for (i in 0 until read) {
                    val norm = shortBuf[i] / 32768.0f
                    floatBuf[i] = norm
                    sumSq += (norm * norm)
                }
                val rms = sqrt(sumSq / read).toFloat()
                val uiLevel = (rms * 7.5f).coerceIn(0f, 1f)
                VoiceAssistantBus.updateState { it.copy(micRmsLevel = uiLevel) }

                when (desiredTarget) {
                    AudioStreamTarget.MUTED_HAL_WARM -> {
                        // Drain AudioRecord continuously while discarding frames during chime / duck / TTS.
                    }

                    AudioStreamTarget.KWS_WAKE_WORD -> {
                        var matchedKeyword = ""
                        synchronized(engineLock) {
                            val kws = keywordSpotter
                            val stream = kwsStream
                            if (kws != null && stream != null && !isStopping) {
                                try {
                                    val slice = if (read == floatBuf.size) floatBuf else floatBuf.copyOf(read)
                                    stream.acceptWaveform(slice, SAMPLE_RATE)
                                    while (kws.isReady(stream)) {
                                        kws.decode(stream)
                                    }
                                    val result = kws.getResult(stream)
                                    if (result.keyword.isNotBlank()) {
                                        matchedKeyword = result.keyword
                                        kws.reset(stream)
                                    }
                                } catch (t: Throwable) {
                                    Log.w(TAG, "KWS native frame guarded: ${t.message}")
                                    try { kws.reset(stream) } catch (_: Throwable) {}
                                }
                            }
                        }

                        if (matchedKeyword.isNotBlank() && !isStopping) {
                            val canonicalTag = KwsAssetHelper.normalizeWakeTag(matchedKeyword)
                            Log.i(TAG, "Wake word detected! raw='$matchedKeyword' -> tag='$canonicalTag'")
                            desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
                            resetSttStreamLocked()
                            ensureSttRecognizerLazyAsync()

                            val event = WakeWordEvent(tag = canonicalTag, rawKeyword = matchedKeyword)
                            VoiceAssistantBus.emitWakeWord(event)
                            VoiceCommandHandler.onWakeWordDetected(applicationContext, event)
                        }
                    }

                    AudioStreamTarget.STT_COMMAND -> {
                        var completedGenId: Long? = null
                        var completedTranscript = ""
                        var updatedPartial: String? = null
                        var instantHit = false

                        synchronized(engineLock) {
                            val rec = onlineRecognizer
                            val stream = sttStream
                            if (rec != null && stream != null && !isStopping) {
                                try {
                                    val slice = if (read == floatBuf.size) floatBuf else floatBuf.copyOf(read)
                                    stream.acceptWaveform(slice, SAMPLE_RATE)
                                    while (rec.isReady(stream)) {
                                        rec.decode(stream)
                                    }

                                    val currentText = rec.getResult(stream).text.trim()
                                    if (currentText.isNotBlank()) {
                                        sttLatestNonBlank = currentText
                                        if (currentText != sttLastPartial) {
                                            sttLastPartial = currentText
                                            updatedPartial = currentText
                                        }
                                    }

                                    val elapsedMs = SystemClock.elapsedRealtime() - sttSessionStartMs
                                    // INSTANT EXECUTION: fire immediately on unambiguous command phrase!
                                    val instantCmd = if (elapsedMs >= 260L && currentText.length >= 3) {
                                        VoiceCommandParser.matchInstantCommand(
                                            currentText,
                                            VoiceAssistantBus.uiState.value.localeMode
                                        )
                                    } else null
                                    val isEndpoint = rec.isEndpoint(stream)
                                    val isTimeout = elapsedMs >= COMMAND_MAX_DURATION_MS

                                    if (instantCmd != null || isEndpoint || isTimeout) {
                                        instantHit = instantCmd != null
                                        desiredTarget = AudioStreamTarget.MUTED_HAL_WARM
                                        completedTranscript = currentText.ifBlank { sttLatestNonBlank }
                                        completedGenId = activeSttGenerationId
                                        rec.reset(stream)
                                    }
                                } catch (t: Throwable) {
                                    Log.w(TAG, "STT native frame guarded: ${t.message}")
                                    try { rec.reset(stream) } catch (_: Throwable) {}
                                }
                            }
                        }

                        if (updatedPartial != null) {
                            val text = updatedPartial!!
                            VoiceAssistantBus.updateState { it.copy(partialTranscript = text) }
                        }

                        if (completedGenId != null) {
                            Log.i(TAG, "STT complete (gen=$completedGenId, instant=$instantHit): '$completedTranscript'")
                            VoiceCommandHandler.onSttResultReady(completedGenId!!, completedTranscript)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Audio loop terminated safely: ${t.message}")
        } finally {
            releaseAudioRecordOnly()
        }
    }

    private fun resetKwsStreamLocked() {
        synchronized(engineLock) {
            val kws = keywordSpotter
            val stream = kwsStream
            if (kws != null && stream != null) {
                try { kws.reset(stream) } catch (_: Throwable) {}
            }
        }
    }

    private fun resetSttStreamLocked() {
        synchronized(engineLock) {
            val rec = onlineRecognizer
            val stream = sttStream
            if (rec != null && stream != null) {
                try { rec.reset(stream) } catch (_: Throwable) {}
            }
        }
    }

    private fun openAudioRecordWithFallback(bufferSizeBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION to "VOICE_RECOGNITION",
            MediaRecorder.AudioSource.MIC to "MIC (FALLBACK)"
        )
        for ((source, label) in sources) {
            try {
                if (!hasMicPermission(applicationContext)) return null
                val candidate = AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSizeBytes
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                    candidate.startRecording()
                    if (candidate.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        VoiceAssistantBus.updateState { it.copy(audioSourceLabel = label, errorMessage = null) }
                        Log.i(TAG, "AudioRecord opened on $label at ${SAMPLE_RATE}Hz")
                        return candidate
                    }
                }
                try { candidate.release() } catch (_: Throwable) {}
            } catch (t: Throwable) {
                Log.w(TAG, "Failed opening AudioRecord on $label: ${t.message}")
            }
        }
        return null
    }

    private fun requestSafeStop() {
        isStopping = true
        isListeningActive = false
        initJob?.cancel()
        sttWarmJob?.cancel()
        captureThread?.interrupt()
        // Never release native Sherpa-ONNX engines synchronously on the UI thread while initJob may hold engineLock
        serviceScope.launch {
            stopCaptureLoop()
            releaseAllEngines()
        }
    }

    private fun stopCaptureLoop() {
        isListeningActive = false
        captureThread?.interrupt()
        try {
            captureThread?.join(350L)
        } catch (_: Throwable) {}
        captureThread = null
        releaseAudioRecordOnly()
    }

    private fun releaseAudioRecordOnly() {
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            try {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            } catch (_: Throwable) {}
            try {
                rec.release()
            } catch (_: Throwable) {}
        }
    }

    private fun releaseAllEngines() {
        synchronized(engineLock) {
            try { kwsStream?.release() } catch (_: Throwable) {}
            kwsStream = null
            try { keywordSpotter?.release() } catch (_: Throwable) {}
            keywordSpotter = null
            try { sttStream?.release() } catch (_: Throwable) {}
            sttStream = null
            try { onlineRecognizer?.release() } catch (_: Throwable) {}
            onlineRecognizer = null
        }
    }

    private fun registerScreenAndUserReceivers() {
        if (screenWakeReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == Intent.ACTION_SCREEN_ON || action == Intent.ACTION_USER_PRESENT) {
                    Log.i(TAG, "ACC/Screen wake ($action) — verifying continuous KWS/STT loop")
                    if (!VoiceAssistantBus.uiState.value.isOverlayVisible) {
                        serviceScope.launch {
                            val prefs = PreferencesManager(applicationContext).preferencesFlow.first()
                            if (prefs.voiceWakeEnabled) {
                                desiredTarget = AudioStreamTarget.KWS_WAKE_WORD
                                startEnginesAndLoopIfPermitted(updateStateToKws = true)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            ContextCompat.registerReceiver(
                applicationContext,
                receiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            screenWakeReceiver = receiver
        } catch (_: Throwable) {}
    }

    private fun ensureForeground(): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground failed safely: ${t.message}")
            false
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Cole Assistant · Offline Voice",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Colediverti always-on offline Sherpa-ONNX KWS & STT for AeroDash Spark GT"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            } catch (_: Throwable) {}
        }
    }

    private fun buildNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, launchIntent, piFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Cole Assistant · Voz Offline")
            .setContentText("Escucha activa offline y comandos instantáneos")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        initJob?.cancel()
        sttWarmJob?.cancel()
        stopCaptureLoop()
        releaseAllEngines()
        screenWakeReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Throwable) {}
        }
        screenWakeReceiver = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
