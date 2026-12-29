package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.VoiceAssistantState
import com.example.model.VoiceLocaleMode
import com.example.model.WakeWordEvent
import com.example.service.DashBeatBridge
import com.example.service.WakeWordService
import com.example.util.NavPresetKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Orchestrates Cole Assistant (Colediverti) single-owner voice pipeline + clickable quick commands:
 * LISTENING_WAKE_WORD -> CHIME_AND_DUCK -> LISTENING_COMMAND -> SPEAKING_TTS_RESPONSE -> LISTENING_WAKE_WORD.
 * Routes playback to DashBeat and navigation/cockpit actions directly to DashboardViewModel / Magic Earth.
 */
object VoiceCommandHandler {

    private const val TAG = "VoiceCommandHandler"
    private const val COMMAND_TIMEOUT_MS = WakeWordService.COMMAND_MAX_DURATION_MS
    private const val DASHBEAT_SEARCH_TIMEOUT_MS = 1_800L
    private const val TTS_TIMEOUT_MS = 4_500L

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sttGenerationCounter = AtomicLong(0L)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeSessionJob: Job? = null

    @Volatile
    private var pendingSttGenerationId: Long = 0L

    @Volatile
    private var pendingSttDeferred: CompletableDeferred<String?>? = null

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var activeFocusRequest: AudioFocusRequest? = null
    private var volumeActionCallback: ((ParsedVoiceCommand) -> Unit)? = null
    private var cockpitActionCallback: ((ParsedVoiceCommand) -> String?)? = null

    fun init(
        context: Context,
        onVolumeCommand: ((ParsedVoiceCommand) -> Unit)? = null,
        onCockpitAction: ((ParsedVoiceCommand) -> String?)? = null
    ) {
        appContext = context.applicationContext
        if (onVolumeCommand != null) {
            volumeActionCallback = onVolumeCommand
        }
        if (onCockpitAction != null) {
            cockpitActionCallback = onCockpitAction
        }
        if (tts == null) {
            mainScope.launch {
                initTts(context.applicationContext)
            }
        }
    }

    private fun initTts(context: Context) {
        try {
            tts = TextToSpeech(context) { status ->
                isTtsReady = status == TextToSpeech.SUCCESS
                val engineName = try {
                    tts?.defaultEngine ?: "System Default"
                } catch (_: Throwable) {
                    "System Default"
                }
                VoiceAssistantBus.updateState {
                    it.copy(defaultTtsEngine = engineName.ifBlank { "System Default" })
                }
                Log.i(TAG, "Default TTS engine initialized: $engineName (ready=$isTtsReady)")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS initialization failed: ${t.message}")
            isTtsReady = false
        }
    }

    fun onWakeWordDetected(context: Context, event: WakeWordEvent) {
        init(context)
        startAssistantSession(context.applicationContext, event.tag)
    }

    fun triggerManualCommand(context: Context, tag: String = "@HEY_COLE") {
        init(context)
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        VoiceAssistantBus.setMicPermission(hasMic)
        if (hasMic) {
            WakeWordService.prepareMutedHalForCommand(context.applicationContext)
        }
        startAssistantSession(context.applicationContext, tag)
    }

    /**
     * Allows tapping quick-command chips inside Cole Overlay (great when emulator mic is muted!).
     */
    fun submitTextCommand(context: Context, rawText: String) {
        init(context)
        activeSessionJob?.cancel()
        cancelPendingStt()
        activeSessionJob = mainScope.launch {
            try {
                WakeWordService.parkMutedHalWarm()
                requestTransientDuckFocus(context.applicationContext)
                DashBeatBridge.sendVoiceDuck(context.applicationContext, 0.15f)
                processTranscriptAndSpeak(context.applicationContext, rawText)
            } catch (t: Throwable) {
                Log.w(TAG, "Text command failed: ${t.message}")
            } finally {
                cancelPendingStt()
                WakeWordService.parkMutedHalWarm()
                releaseAudioFocusAndUnduck(context.applicationContext)
                VoiceAssistantBus.updateState {
                    it.copy(
                        isOverlayVisible = false,
                        micRmsLevel = 0f,
                        state = if (it.isEnabled && it.hasMicPermission) {
                            VoiceAssistantState.LISTENING_WAKE_WORD
                        } else {
                            VoiceAssistantState.DISABLED
                        }
                    )
                }
                resumeOrParkWakeService(context.applicationContext)
            }
        }
    }

    fun onSttResultReady(generationId: Long, transcript: String) {
        if (generationId == pendingSttGenerationId) {
            val deferred = pendingSttDeferred
            if (deferred != null && !deferred.isCompleted) {
                deferred.complete(transcript.trim().takeIf { it.isNotBlank() })
            }
        }
    }

    fun cancelActiveSession(context: Context) {
        mainScope.launch {
            activeSessionJob?.cancel()
            activeSessionJob = null
            cancelPendingStt()
            WakeWordService.parkMutedHalWarm()
            try { tts?.stop() } catch (_: Throwable) {}
            releaseAudioFocusAndUnduck(context.applicationContext)
            VoiceAssistantBus.updateState {
                it.copy(
                    isOverlayVisible = false,
                    micRmsLevel = 0f,
                    partialTranscript = "",
                    state = if (it.isEnabled && it.hasMicPermission) {
                        VoiceAssistantState.LISTENING_WAKE_WORD
                    } else {
                        VoiceAssistantState.DISABLED
                    }
                )
            }
            resumeOrParkWakeService(context.applicationContext)
        }
    }

    fun testTtsEngine(context: Context) {
        init(context)
        mainScope.launch {
            val lang = when (VoiceAssistantBus.uiState.value.localeMode) {
                VoiceLocaleMode.ENGLISH_US -> "en"
                else -> "es"
            }
            val sample = if (lang == "es") "Cole Assistant listo" else "Cole Assistant ready"
            WakeWordService.parkMutedHalWarm()
            requestTransientDuckFocus(context.applicationContext)
            DashBeatBridge.sendVoiceDuck(context.applicationContext, 0.15f)
            VoiceAssistantBus.updateState {
                it.copy(
                    isOverlayVisible = true,
                    activeWakeTag = "TTS TEST",
                    parsedActionLabel = "ENGINE CHECK: ${it.defaultTtsEngine}",
                    ttsResponseText = sample,
                    state = VoiceAssistantState.SPEAKING_TTS_RESPONSE
                )
            }
            speakAndAwaitDone(sample, lang)
            delay(550L)
            releaseAudioFocusAndUnduck(context.applicationContext)
            VoiceAssistantBus.updateState {
                it.copy(
                    isOverlayVisible = false,
                    state = if (it.isEnabled && it.hasMicPermission) {
                        VoiceAssistantState.LISTENING_WAKE_WORD
                    } else {
                        VoiceAssistantState.DISABLED
                    }
                )
            }
            resumeOrParkWakeService(context.applicationContext)
        }
    }

    private fun startAssistantSession(context: Context, wakeTag: String) {
        activeSessionJob?.cancel()
        cancelPendingStt()
        activeSessionJob = mainScope.launch {
            try {
                if (VoiceAssistantBus.uiState.value.hasMicPermission) {
                    WakeWordService.prepareMutedHalForCommand(context)
                }
                VoiceAssistantBus.updateState {
                    it.copy(
                        isOverlayVisible = true,
                        activeWakeTag = wakeTag,
                        state = VoiceAssistantState.CHIME_AND_DUCK,
                        partialTranscript = "",
                        finalTranscript = "",
                        parsedActionLabel = "",
                        ttsResponseText = "",
                        errorMessage = null,
                        micRmsLevel = 0.25f
                    )
                }

                requestTransientDuckFocus(context)
                DashBeatBridge.sendVoiceDuck(context, 0.15f)
                playActivationChime()
                delay(220L)

                var waitAttempts = 0
                while (!WakeWordService.isAudioHalAndSttReady() && waitAttempts < 22) {
                    delay(100L)
                    waitAttempts++
                }

                VoiceAssistantBus.setAssistantState(VoiceAssistantState.LISTENING_COMMAND)
                val transcript = listenWithSherpaStt()
                WakeWordService.parkMutedHalWarm()

                if (transcript.isNullOrBlank()) {
                    val localeMode = VoiceAssistantBus.uiState.value.localeMode
                    val replyLang = if (localeMode == VoiceLocaleMode.ENGLISH_US) "en" else "es"
                    val replyText = if (replyLang == "es") "Toca un comando o intenta de nuevo" else "Tap a quick chip or try again"
                    VoiceAssistantBus.updateState {
                        it.copy(
                            finalTranscript = "(ready — tap a chip or speak)",
                            parsedActionLabel = "NO SPEECH DETECTED",
                            ttsResponseText = replyText
                        )
                    }
                    playSoftErrorTone()
                    VoiceAssistantBus.setAssistantState(VoiceAssistantState.SPEAKING_TTS_RESPONSE)
                    delay(900L)
                } else {
                    processTranscriptAndSpeak(context, transcript)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Voice session interrupted: ${t.message}")
            } finally {
                cancelPendingStt()
                WakeWordService.parkMutedHalWarm()
                releaseAudioFocusAndUnduck(context)
                VoiceAssistantBus.updateState {
                    it.copy(
                        isOverlayVisible = false,
                        micRmsLevel = 0f,
                        state = if (it.isEnabled && it.hasMicPermission) {
                            VoiceAssistantState.LISTENING_WAKE_WORD
                        } else {
                            VoiceAssistantState.DISABLED
                        }
                    )
                }
                resumeOrParkWakeService(context)
            }
        }
    }

    private suspend fun processTranscriptAndSpeak(context: Context, transcript: String) {
        val localeMode = VoiceAssistantBus.uiState.value.localeMode
        val parsed = VoiceCommandParser.parse(transcript, localeMode)
        val replyLang = parsed.language
        val (ttsMsg, actionBadge, dashCmdLabel) = executeCommand(context, parsed)
        VoiceAssistantBus.updateState {
            it.copy(
                isOverlayVisible = true,
                finalTranscript = transcript,
                partialTranscript = transcript,
                parsedActionLabel = actionBadge,
                ttsResponseText = ttsMsg,
                lastDashBeatCommand = dashCmdLabel
            )
        }
        VoiceAssistantBus.setAssistantState(VoiceAssistantState.SPEAKING_TTS_RESPONSE)
        if (VoiceAssistantBus.uiState.value.ttsConfirmationEnabled) {
            speakAndAwaitDone(ttsMsg, replyLang)
        } else {
            delay(500L)
        }
        delay(350L)
    }

    private suspend fun listenWithSherpaStt(): String? {
        val genId = sttGenerationCounter.incrementAndGet()
        val deferred = CompletableDeferred<String?>()
        pendingSttGenerationId = genId
        pendingSttDeferred = deferred

        val switched = WakeWordService.enterSttCommand(genId)
        if (!switched) {
            Log.w(TAG, "AudioRecord HAL / OnlineRecognizer not ready — waiting briefly for chip tap")
            delay(2_200L)
            return null
        }

        val result = withTimeoutOrNull(COMMAND_TIMEOUT_MS + 400L) {
            deferred.await()
        } ?: WakeWordService.currentPartialTranscript().takeIf { it.isNotBlank() }

        return result?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun cancelPendingStt() {
        val def = pendingSttDeferred
        pendingSttDeferred = null
        if (def != null && !def.isCompleted) {
            def.cancel()
        }
    }

    private suspend fun executeCommand(
        context: Context,
        cmd: ParsedVoiceCommand
    ): Triple<String, String, String> {
        val es = cmd.language == "es"
        return when (cmd) {
            is ParsedVoiceCommand.MultiCommand -> {
                val results = cmd.commands.map { sub -> executeCommand(context, sub) }
                val combinedMsg = results.joinToString(" · ") { it.first }
                val combinedBadge = results.joinToString(" + ") { it.second.substringAfter("-> ").trim() }
                Triple(combinedMsg, "CHAIN -> $combinedBadge", "MULTI (${results.size})")
            }

            is ParsedVoiceCommand.PlayResume -> {
                DashBeatBridge.play(context)
                Triple(if (es) "Reproduciendo" else "Playing", "DASHBEAT -> PLAY", DashBeatBridge.CMD_PLAY)
            }

            is ParsedVoiceCommand.PauseStop -> {
                DashBeatBridge.pause(context)
                Triple(if (es) "Pausado" else "Paused", "DASHBEAT -> PAUSE", DashBeatBridge.CMD_PAUSE)
            }

            is ParsedVoiceCommand.NextTrack -> {
                DashBeatBridge.next(context)
                Triple(if (es) "Siguiente" else "Next", "DASHBEAT -> NEXT", DashBeatBridge.CMD_NEXT)
            }

            is ParsedVoiceCommand.PreviousTrack -> {
                DashBeatBridge.previous(context)
                Triple(if (es) "Anterior" else "Previous", "DASHBEAT -> PREVIOUS", DashBeatBridge.CMD_PREVIOUS)
            }

            is ParsedVoiceCommand.VolumeUp -> {
                DashBeatBridge.stepVolume(context, +2)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Subiendo" else "Volume up", "DASHBEAT -> VOLUME UP", DashBeatBridge.CMD_VOLUME_UP)
            }

            is ParsedVoiceCommand.VolumeDown -> {
                DashBeatBridge.stepVolume(context, -2)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Bajando" else "Volume down", "DASHBEAT -> VOLUME DOWN", DashBeatBridge.CMD_VOLUME_DOWN)
            }

            is ParsedVoiceCommand.Mute -> {
                DashBeatBridge.setMuted(context, true)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Silenciado" else "Muted", "DASHBEAT -> MUTE", DashBeatBridge.CMD_MUTE)
            }

            is ParsedVoiceCommand.Unmute -> {
                DashBeatBridge.setMuted(context, false)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Sonido activo" else "Unmuted", "DASHBEAT -> UNMUTE", DashBeatBridge.CMD_UNMUTE)
            }

            is ParsedVoiceCommand.SetVolumePercent -> {
                DashBeatBridge.setVolume(context, cmd.percent / 100f)
                volumeActionCallback?.invoke(cmd)
                val msg = if (es) "Volumen ${cmd.percent}%" else "Volume ${cmd.percent}%"
                Triple(msg, "DASHBEAT -> VOLUME ${cmd.percent}%", "${DashBeatBridge.CMD_SET_VOLUME} (${cmd.percent}%)")
            }

            is ParsedVoiceCommand.ToggleShuffle -> {
                DashBeatBridge.toggleShuffle(context)
                Triple(if (es) "Modo aleatorio" else "Shuffling", "DASHBEAT -> SHUFFLE", DashBeatBridge.CMD_TOGGLE_SHUFFLE)
            }

            is ParsedVoiceCommand.CycleRepeat -> {
                DashBeatBridge.cycleRepeat(context)
                Triple(if (es) "Modo repetir" else "Repeat mode", "DASHBEAT -> REPEAT", DashBeatBridge.CMD_CYCLE_REPEAT)
            }

            is ParsedVoiceCommand.NavigateDestination -> {
                val customReply = cockpitActionCallback?.invoke(cmd)
                val defaultMsg = when (cmd.presetKind) {
                    NavPresetKind.HOME -> if (es) "Ruta a casa en Magic Earth" else "Routing home in Magic Earth"
                    NavPresetKind.WORK -> if (es) "Ruta al trabajo" else "Routing to work"
                    NavPresetKind.PARKING_PIN -> if (es) "Volviendo al parqueo" else "Routing back to parked Spark GT"
                    NavPresetKind.GAS_STATION -> if (es) "Buscando gasolina cerca" else "Finding nearby gas station"
                    NavPresetKind.PARKING_LOT -> if (es) "Buscando parqueadero" else "Finding parking"
                    NavPresetKind.COFFEE -> if (es) "Buscando café cerca" else "Finding coffee nearby"
                    NavPresetKind.OPEN_MAPS -> if (es) "Abriendo Magic Earth" else "Opening Magic Earth"
                    NavPresetKind.FREE_QUERY -> if (es) "Ruta hacia ${cmd.query}" else "Navigating to ${cmd.query}"
                }
                Triple(customReply ?: defaultMsg, "MAGIC EARTH -> ${cmd.presetKind.name}", "NAV -> ${cmd.presetKind.name}")
            }

            is ParsedVoiceCommand.SwitchDriveMood -> {
                val customReply = cockpitActionCallback?.invoke(cmd)
                val msg = customReply ?: if (es) "Modo ${cmd.mood.label}" else "${cmd.mood.label} mood active"
                Triple(msg, "COCKPIT -> ${cmd.mood.label}", "MOOD -> ${cmd.mood.label}")
            }

            is ParsedVoiceCommand.ToggleNightMode -> {
                cockpitActionCallback?.invoke(cmd)
                val msg = if (cmd.dark) {
                    if (es) "Modo nocturno activo" else "Night mode active"
                } else {
                    if (es) "Modo día activo" else "Day mode active"
                }
                Triple(msg, "THEME -> ${if (cmd.dark) "NIGHT" else "DAY"}", "THEME")
            }

            is ParsedVoiceCommand.ToggleRaveCave -> {
                val customReply = cockpitActionCallback?.invoke(cmd)
                val msg = customReply ?: if (cmd.enable) {
                    if (es) "Activando Rave Cave" else "Launching Rave Cave"
                } else {
                    if (es) "Cerrando Rave Cave" else "Exiting Rave Cave"
                }
                Triple(msg, "RAVE CAVE", "RAVE_CAVE")
            }

            is ParsedVoiceCommand.SearchAndPlay -> {
                val requestId = DashBeatBridge.sendSearchAndPlay(
                    context = context,
                    rawQuery = cmd.rawQuery,
                    normalizedQuery = cmd.normalizedQuery,
                    searchType = cmd.searchType.name,
                    language = cmd.language
                )
                VoiceAssistantBus.updateState {
                    it.copy(parsedActionLabel = "SEARCH DASHBEAT: ${cmd.normalizedQuery.uppercase()}")
                }
                val result = withTimeoutOrNull(DASHBEAT_SEARCH_TIMEOUT_MS) {
                    DashBeatBridge.commandResults
                        .filter { it.requestId == requestId }
                        .first()
                }

                when {
                    result != null && result.success -> {
                        val label = result.matchedArtist.ifBlank { result.matchedTitle }.ifBlank { cmd.normalizedQuery }
                        val shortLabel = label.split(" ").take(3).joinToString(" ")
                        val reply = if (es) "Reproduciendo $shortLabel" else "Playing $shortLabel"
                        Triple(
                            reply,
                            "DASHBEAT MATCH (${result.matchedType}): $label",
                            "SEARCH_AND_PLAY -> OK ($label)"
                        )
                    }

                    result != null && !result.success -> {
                        val shortQ = cmd.normalizedQuery.split(" ").take(2).joinToString(" ")
                        val reply = if (es) "No encontré $shortQ" else "Couldn't find $shortQ"
                        Triple(
                            reply,
                            "NOT FOUND IN DASHBEAT: ${cmd.normalizedQuery}",
                            "SEARCH_AND_PLAY -> NO MATCH"
                        )
                    }

                    else -> {
                        val shortQ = cmd.normalizedQuery.split(" ").take(2).joinToString(" ")
                        val reply = if (es) "Buscando $shortQ" else "Searching $shortQ"
                        Triple(
                            reply,
                            "SENT TO DASHBEAT: ${cmd.normalizedQuery}",
                            "SEARCH_AND_PLAY -> SENT"
                        )
                    }
                }
            }

            is ParsedVoiceCommand.Unknown -> {
                val reply = if (es) "No entendí" else "Didn't catch that"
                Triple(reply, "UNRECOGNIZED COMMAND", "--")
            }
        }
    }

    private suspend fun speakAndAwaitDone(text: String, language: String) {
        val engine = tts
        if (engine == null || !isTtsReady || text.isBlank()) {
            delay(450L)
            return
        }

        withContext(Dispatchers.Main.immediate) {
            selectTtsLocale(engine, language)
            val utteranceId = UUID.randomUUID().toString()
            val doneDeferred = CompletableDeferred<Unit>()

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && !doneDeferred.isCompleted) {
                        doneDeferred.complete(Unit)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && !doneDeferred.isCompleted) {
                        doneDeferred.complete(Unit)
                    }
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && !doneDeferred.isCompleted) {
                        doneDeferred.complete(Unit)
                    }
                }
            })

            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            withTimeoutOrNull(TTS_TIMEOUT_MS) {
                doneDeferred.await()
            }
        }
    }

    private fun selectTtsLocale(engine: TextToSpeech, language: String) {
        val candidates = if (language == "es") {
            listOf(Locale("es", "CO"), Locale("es", "ES"), Locale("es"), Locale.US)
        } else {
            listOf(Locale.US, Locale("es", "CO"), Locale("es", "ES"))
        }
        for (loc in candidates) {
            val res = try {
                engine.isLanguageAvailable(loc)
            } catch (_: Throwable) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                try {
                    engine.language = loc
                } catch (_: Throwable) {}
                return
            }
        }
    }

    private fun requestTransientDuckFocus(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setWillPauseWhenDucked(false)
                    .build()
                activeFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Throwable) {}
    }

    private fun releaseAudioFocusAndUnduck(context: Context) {
        DashBeatBridge.sendVoiceUnduck(context)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Throwable) {}
    }

    private fun playActivationChime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 150)
            mainScope.launch {
                delay(250L)
                try { tg.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    private fun playSoftErrorTone() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            tg.startTone(ToneGenerator.TONE_PROP_NACK, 180)
            mainScope.launch {
                delay(260L)
                try { tg.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    private fun resumeOrParkWakeService(context: Context) {
        val voiceState = VoiceAssistantBus.uiState.value
        if (voiceState.isEnabled && voiceState.hasMicPermission) {
            WakeWordService.resumeWakeWord(context)
        } else {
            WakeWordService.stop(context)
        }
    }
}
