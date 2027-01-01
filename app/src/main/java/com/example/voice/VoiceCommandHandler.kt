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
 * Thread-safe, crash-hardened Cole Assistant orchestrator:
 * - Instant command execution on live partial transcripts (zero trailing-silence delay).
 * - Safe try/catch barriers around TTS, AudioFocus, parsing, and cockpit callbacks.
 * - Interactive categorized Help panel showing 220+ real commands.
 */
object VoiceCommandHandler {

    private const val TAG = "VoiceCommandHandler"
    private const val COMMAND_TIMEOUT_MS = WakeWordService.COMMAND_MAX_DURATION_MS
    private const val DASHBEAT_SEARCH_TIMEOUT_MS = 1_800L
    private const val TTS_TIMEOUT_MS = 4_500L

    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sttGenerationCounter = AtomicLong(0L)
    private val stateLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var activeSessionJob: Job? = null

    @Volatile
    private var pendingSttGenerationId: Long = 0L

    @Volatile
    private var pendingSttDeferred: CompletableDeferred<String?>? = null

    @Volatile
    private var lastExecutableCommandText: String? = null

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var isTtsReady = false

    private var activeFocusRequest: AudioFocusRequest? = null
    private var volumeActionCallback: ((ParsedVoiceCommand) -> Unit)? = null
    private var cockpitActionCallback: ((ParsedVoiceCommand) -> String?)? = null

    fun init(
        context: Context,
        onVolumeCommand: ((ParsedVoiceCommand) -> Unit)? = null,
        onCockpitAction: ((ParsedVoiceCommand) -> String?)? = null
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        if (onVolumeCommand != null) volumeActionCallback = onVolumeCommand
        if (onCockpitAction != null) cockpitActionCallback = onCockpitAction

        VoiceAssistantBus.updateState {
            it.copy(totalCommandCount = VoiceCommandCatalog.totalCount)
        }
        if (tts == null) {
            mainScope.launch { initTts(ctx) }
        }
    }

    private fun initTts(context: Context) {
        if (tts != null) return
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
                Log.i(TAG, "TTS ready=$isTtsReady engine=$engineName")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS init failed safely: ${t.message}")
            isTtsReady = false
        }
    }

    fun onWakeWordDetected(context: Context, event: WakeWordEvent) {
        try {
            if (!VoiceAssistantBus.uiState.value.isEnabled) return
            val ctx = context.applicationContext
            init(ctx)
            mainScope.launch { startAssistantSession(ctx, event.tag) }
        } catch (t: Throwable) {
            Log.w(TAG, "Wake word handoff guarded: ${t.message}")
        }
    }

    fun triggerManualCommand(context: Context, tag: String = "@HEY_COLE") {
        val ctx = context.applicationContext
        init(ctx)
        val hasMic = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        VoiceAssistantBus.setMicPermission(hasMic)
        if (hasMic && VoiceAssistantBus.uiState.value.isEnabled) {
            WakeWordService.prepareMutedHalForCommand(ctx)
        }
        startAssistantSession(ctx, tag)
    }

    fun openHelpPanel(context: Context, categoryId: String = "ALL") {
        val ctx = context.applicationContext
        init(ctx)
        activeSessionJob?.cancel()
        cancelPendingStt()
        WakeWordService.parkMutedHalWarm()
        VoiceAssistantBus.updateState {
            it.copy(
                isOverlayVisible = true,
                isHelpPanelVisible = true,
                helpCategoryFilter = categoryId,
                activeWakeTag = "@HELP",
                totalCommandCount = VoiceCommandCatalog.totalCount,
                errorMessage = null
            )
        }
    }

    fun setHelpCategory(categoryId: String) {
        VoiceAssistantBus.updateState { it.copy(helpCategoryFilter = categoryId) }
    }

    fun submitTextCommand(context: Context, rawText: String) {
        val ctx = context.applicationContext
        init(ctx)
        activeSessionJob?.cancel()
        cancelPendingStt()
        activeSessionJob = mainScope.launch {
            var keepOverlayOpen = false
            try {
                WakeWordService.parkMutedHalWarm()
                requestTransientDuckFocus(ctx)
                DashBeatBridge.sendVoiceDuck(ctx, 0.15f)
                keepOverlayOpen = processTranscriptAndSpeak(ctx, rawText)
            } catch (t: Throwable) {
                Log.w(TAG, "Text command failed safely: ${t.message}")
            } finally {
                cancelPendingStt()
                releaseAudioFocusAndUnduck(ctx)
                if (!keepOverlayOpen) {
                    closeOverlayToStandby(ctx)
                } else {
                    VoiceAssistantBus.updateState {
                        it.copy(
                            isOverlayVisible = true,
                            isHelpPanelVisible = true,
                            micRmsLevel = 0f,
                            state = if (it.isEnabled && it.hasMicPermission) {
                                VoiceAssistantState.LISTENING_WAKE_WORD
                            } else {
                                VoiceAssistantState.DISABLED
                            }
                        )
                    }
                    resumeOrParkWakeService(ctx)
                }
            }
        }
    }

    fun onSttResultReady(generationId: Long, transcript: String) {
        synchronized(stateLock) {
            if (generationId == pendingSttGenerationId) {
                val deferred = pendingSttDeferred
                if (deferred != null && !deferred.isCompleted) {
                    deferred.complete(transcript.trim().takeIf { it.isNotBlank() })
                }
            }
        }
    }

    fun cancelActiveSession(context: Context) {
        val ctx = context.applicationContext
        mainScope.launch {
            activeSessionJob?.cancel()
            activeSessionJob = null
            cancelPendingStt()
            WakeWordService.parkMutedHalWarm()
            try { tts?.stop() } catch (_: Throwable) {}
            releaseAudioFocusAndUnduck(ctx)
            closeOverlayToStandby(ctx)
        }
    }

    fun testTtsEngine(context: Context) {
        val ctx = context.applicationContext
        init(ctx)
        mainScope.launch {
            try {
                val lang = when (VoiceAssistantBus.uiState.value.localeMode) {
                    VoiceLocaleMode.ENGLISH_US -> "en"
                    else -> "es"
                }
                val sample = if (lang == "es") "Cole Assistant listo" else "Cole Assistant ready"
                WakeWordService.parkMutedHalWarm()
                requestTransientDuckFocus(ctx)
                DashBeatBridge.sendVoiceDuck(ctx, 0.15f)
                VoiceAssistantBus.updateState {
                    it.copy(
                        isOverlayVisible = true,
                        isHelpPanelVisible = false,
                        activeWakeTag = "TTS TEST",
                        parsedActionLabel = "ENGINE: ${it.defaultTtsEngine}",
                        ttsResponseText = sample,
                        state = VoiceAssistantState.SPEAKING_TTS_RESPONSE
                    )
                }
                speakAndAwaitDone(sample, lang)
                delay(450L)
            } catch (t: Throwable) {
                Log.w(TAG, "TTS test guarded: ${t.message}")
            } finally {
                releaseAudioFocusAndUnduck(ctx)
                closeOverlayToStandby(ctx)
            }
        }
    }

    private fun startAssistantSession(context: Context, wakeTag: String) {
        activeSessionJob?.cancel()
        cancelPendingStt()
        activeSessionJob = mainScope.launch {
            var keepOverlayOpen = false
            try {
                val hasMic = VoiceAssistantBus.uiState.value.hasMicPermission
                if (hasMic && VoiceAssistantBus.uiState.value.isEnabled) {
                    WakeWordService.prepareMutedHalForCommand(context)
                }
                VoiceAssistantBus.updateState {
                    it.copy(
                        isOverlayVisible = true,
                        isHelpPanelVisible = false,
                        activeWakeTag = wakeTag,
                        state = VoiceAssistantState.CHIME_AND_DUCK,
                        partialTranscript = "",
                        finalTranscript = "",
                        parsedActionLabel = "",
                        ttsResponseText = "",
                        errorMessage = null,
                        micRmsLevel = if (hasMic) 0.25f else 0.08f
                    )
                }

                if (!hasMic) {
                    val isEs = VoiceAssistantBus.uiState.value.localeMode != VoiceLocaleMode.ENGLISH_US
                    VoiceAssistantBus.updateState {
                        it.copy(
                            state = VoiceAssistantState.PERMISSION_REQUIRED,
                            parsedActionLabel = if (isEs) "PERMISO DE MICRÓFONO REQUERIDO" else "MICROPHONE PERMISSION NEEDED",
                            ttsResponseText = if (isEs) "Toca Permitir micrófono o usa los comandos rápidos" else "Tap Grant Mic or use quick commands"
                        )
                    }
                    // Keep overlay open so user can grant permission or tap help/quick chips
                    keepOverlayOpen = true
                    return@launch
                }

                requestTransientDuckFocus(context)
                DashBeatBridge.sendVoiceDuck(context, 0.15f)
                playActivationChime()
                delay(120L)

                var waitAttempts = 0
                while (!WakeWordService.isAudioHalAndSttReady() && waitAttempts < 32) {
                    delay(50L)
                    waitAttempts++
                }

                VoiceAssistantBus.setAssistantState(VoiceAssistantState.LISTENING_COMMAND)
                val transcript = listenWithSherpaStt()
                WakeWordService.parkMutedHalWarm()

                if (transcript.isNullOrBlank()) {
                    val isEs = VoiceAssistantBus.uiState.value.localeMode != VoiceLocaleMode.ENGLISH_US
                    VoiceAssistantBus.updateState {
                        it.copy(
                            finalTranscript = if (isEs) "(sin voz detectada)" else "(no speech detected)",
                            parsedActionLabel = if (isEs) "ESPERANDO COMANDO" else "NO SPEECH DETECTED",
                            ttsResponseText = if (isEs) "Toca un comando rápido o Ayuda" else "Tap a quick chip or Help"
                        )
                    }
                    playSoftErrorTone()
                    VoiceAssistantBus.setAssistantState(VoiceAssistantState.SPEAKING_TTS_RESPONSE)
                    delay(850L)
                } else {
                    keepOverlayOpen = processTranscriptAndSpeak(context, transcript)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Voice session interrupted safely: ${t.message}")
            } finally {
                cancelPendingStt()
                WakeWordService.parkMutedHalWarm()
                releaseAudioFocusAndUnduck(context)
                if (!keepOverlayOpen) {
                    closeOverlayToStandby(context)
                } else {
                    VoiceAssistantBus.updateState {
                        it.copy(micRmsLevel = 0f)
                    }
                }
            }
        }
    }

    private fun closeOverlayToStandby(context: Context) {
        VoiceAssistantBus.updateState {
            it.copy(
                isOverlayVisible = false,
                isHelpPanelVisible = false,
                micRmsLevel = 0f,
                partialTranscript = "",
                state = if (it.isEnabled && it.hasMicPermission) {
                    VoiceAssistantState.LISTENING_WAKE_WORD
                } else if (!it.hasMicPermission && it.isEnabled) {
                    VoiceAssistantState.PERMISSION_REQUIRED
                } else {
                    VoiceAssistantState.DISABLED
                }
            )
        }
        resumeOrParkWakeService(context)
    }

    private suspend fun processTranscriptAndSpeak(context: Context, transcript: String): Boolean {
        val localeMode = VoiceAssistantBus.uiState.value.localeMode
        val parsed = try {
            VoiceCommandParser.parse(transcript, localeMode)
        } catch (t: Throwable) {
            Log.w(TAG, "Parse error guarded: ${t.message}")
            ParsedVoiceCommand.Unknown(transcript, if (localeMode == VoiceLocaleMode.ENGLISH_US) "en" else "es")
        }

        // Support RepeatLastCommand cleanly
        val effectiveCmd = if (parsed is ParsedVoiceCommand.RepeatLastCommand) {
            val prev = lastExecutableCommandText
            if (prev != null) {
                VoiceCommandParser.parse(prev, localeMode)
            } else {
                parsed
            }
        } else {
            if (parsed !is ParsedVoiceCommand.Unknown && parsed !is ParsedVoiceCommand.ShowHelp) {
                lastExecutableCommandText = transcript
            }
            parsed
        }

        val replyLang = effectiveCmd.language
        val (ttsMsg, actionBadge, dashCmdLabel) = try {
            executeCommand(context, effectiveCmd)
        } catch (t: Throwable) {
            Log.w(TAG, "Command execution guarded: ${t.message}")
            val errEs = replyLang == "es"
            Triple(
                if (errEs) "No pude ejecutar ese comando" else "Couldn't run that command",
                "COMMAND GUARDED",
                "ERR"
            )
        }

        val isHelpOpen = effectiveCmd is ParsedVoiceCommand.ShowHelp && effectiveCmd.show
        VoiceAssistantBus.updateState {
            it.copy(
                isOverlayVisible = true,
                isHelpPanelVisible = isHelpOpen,
                helpCategoryFilter = if (isHelpOpen && effectiveCmd is ParsedVoiceCommand.ShowHelp) {
                    effectiveCmd.categoryId
                } else {
                    it.helpCategoryFilter
                },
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
            delay(380L)
        }
        if (!isHelpOpen) {
            delay(250L)
        }
        return isHelpOpen
    }

    private suspend fun listenWithSherpaStt(): String? {
        val genId = sttGenerationCounter.incrementAndGet()
        val deferred = CompletableDeferred<String?>()
        synchronized(stateLock) {
            pendingSttGenerationId = genId
            pendingSttDeferred = deferred
        }

        val switched = WakeWordService.enterSttCommand(genId)
        if (!switched) {
            Log.w(TAG, "STT recognizer still warming — brief fallback window for quick chips")
            delay(1_800L)
            return null
        }

        val result = withTimeoutOrNull(COMMAND_TIMEOUT_MS + 350L) {
            deferred.await()
        } ?: WakeWordService.currentPartialTranscript().takeIf { it.isNotBlank() }

        return result?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun cancelPendingStt() {
        val def = synchronized(stateLock) {
            val d = pendingSttDeferred
            pendingSttDeferred = null
            d
        }
        if (def != null && !def.isCompleted) {
            try { def.cancel() } catch (_: Throwable) {}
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

            is ParsedVoiceCommand.ShowHelp -> {
                if (cmd.show) {
                    val count = VoiceCommandCatalog.totalCount
                    val msg = if (es) "Aquí tienes $count comandos. Toca cualquiera para usarlo." else "Showing $count commands. Tap any to run it."
                    Triple(msg, "HELP · ${cmd.categoryId} ($count)", "HELP")
                } else {
                    Triple(if (es) "Ayuda cerrada" else "Help closed", "HELP CLOSED", "HELP_CLOSE")
                }
            }

            is ParsedVoiceCommand.RepeatLastCommand -> {
                Triple(if (es) "Aún no hay comando previo" else "No previous command yet", "REPEAT", "REPEAT")
            }

            is ParsedVoiceCommand.DisableAssistant -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Desactivando Cole Assistant" else "Disabling Cole Assistant", "ASSISTANT -> OFF", "ASSISTANT_OFF")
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

            is ParsedVoiceCommand.RestartTrack -> {
                DashBeatBridge.seekTo(context, 0L)
                Triple(if (es) "Reiniciando canción" else "Restarting track", "DASHBEAT -> RESTART", "SEEK_0")
            }

            is ParsedVoiceCommand.SeekRelative -> {
                val curPos = DashBeatBridge.state.value.positionMs
                val dur = DashBeatBridge.state.value.durationMs
                val target = (curPos + cmd.deltaMs).coerceAtLeast(0L).let {
                    if (dur > 0L) it.coerceAtMost(dur) else it
                }
                DashBeatBridge.seekTo(context, target)
                val sec = kotlin.math.abs(cmd.deltaMs / 1000L)
                val msg = if (cmd.deltaMs >= 0) {
                    if (es) "Adelantando $sec segundos" else "Forward $sec seconds"
                } else {
                    if (es) "Retrocediendo $sec segundos" else "Back $sec seconds"
                }
                Triple(msg, "DASHBEAT -> SEEK ${if (cmd.deltaMs >= 0) "+" else "-"}${sec}s", "SEEK")
            }

            is ParsedVoiceCommand.VolumeUp -> {
                DashBeatBridge.stepVolume(context, +2)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Subiendo volumen" else "Volume up", "DASHBEAT -> VOLUME UP", DashBeatBridge.CMD_VOLUME_UP)
            }

            is ParsedVoiceCommand.VolumeDown -> {
                DashBeatBridge.stepVolume(context, -2)
                volumeActionCallback?.invoke(cmd)
                Triple(if (es) "Bajando volumen" else "Volume down", "DASHBEAT -> VOLUME DOWN", DashBeatBridge.CMD_VOLUME_DOWN)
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
                val msg = if (es) "Volumen ${cmd.percent} por ciento" else "Volume ${cmd.percent} percent"
                Triple(msg, "VOLUME -> ${cmd.percent}%", "${DashBeatBridge.CMD_SET_VOLUME} (${cmd.percent}%)")
            }

            is ParsedVoiceCommand.ToggleShuffle -> {
                DashBeatBridge.toggleShuffle(context)
                Triple(if (es) "Modo aleatorio" else "Shuffling", "DASHBEAT -> SHUFFLE", DashBeatBridge.CMD_TOGGLE_SHUFFLE)
            }

            is ParsedVoiceCommand.CycleRepeat -> {
                DashBeatBridge.cycleRepeat(context)
                Triple(if (es) "Modo repetir" else "Repeat mode", "DASHBEAT -> REPEAT", DashBeatBridge.CMD_CYCLE_REPEAT)
            }

            is ParsedVoiceCommand.SetEqPreset -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Ecualizador ${cmd.preset.title}" else "EQ ${cmd.preset.title}", "EQ -> ${cmd.preset.name}", "EQ")
            }

            is ParsedVoiceCommand.SetBassBoost -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                val pct = cmd.strength / 10
                Triple(custom ?: if (es) "Bajos al $pct por ciento" else "Bass boost $pct%", "BASS -> $pct%", "BASS_BOOST")
            }

            is ParsedVoiceCommand.NavigateDestination -> {
                val customReply = cockpitActionCallback?.invoke(cmd)
                val defaultMsg = when (cmd.presetKind) {
                    NavPresetKind.HOME -> if (es) "Ruta a casa en Magic Earth" else "Routing home in Magic Earth"
                    NavPresetKind.WORK -> if (es) "Ruta al trabajo" else "Routing to work"
                    NavPresetKind.PARKING_PIN -> if (es) "Volviendo al parqueo" else "Routing back to parked car"
                    NavPresetKind.GAS_STATION -> if (es) "Buscando gasolina cerca" else "Finding nearby gas station"
                    NavPresetKind.PARKING_LOT -> if (es) "Buscando parqueadero" else "Finding parking"
                    NavPresetKind.COFFEE -> if (es) "Buscando café cerca" else "Finding coffee nearby"
                    NavPresetKind.OPEN_MAPS -> if (es) "Abriendo Magic Earth" else "Opening Magic Earth"
                    NavPresetKind.FREE_QUERY -> if (es) "Ruta hacia ${cmd.query}" else "Navigating to ${cmd.query}"
                }
                Triple(customReply ?: defaultMsg, "MAGIC EARTH -> ${cmd.presetKind.name}", "NAV -> ${cmd.presetKind.name}")
            }

            is ParsedVoiceCommand.SwitchDriveMood -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Modo ${cmd.mood.label}" else "${cmd.mood.label} mood", "MOOD -> ${cmd.mood.label}", "MOOD")
            }

            is ParsedVoiceCommand.ToggleNightMode -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(
                    custom ?: if (cmd.dark) { if (es) "Modo noche" else "Night mode" } else { if (es) "Modo día" else "Day mode" },
                    "THEME -> ${if (cmd.dark) "NIGHT" else "DAY"}",
                    "THEME"
                )
            }

            is ParsedVoiceCommand.SetThemeMode -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Tema actualizado" else "Theme updated", "THEME -> ${cmd.mode.name}", "THEME")
            }

            is ParsedVoiceCommand.SetLayoutStyle -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Vista actualizada" else "Layout switched", "LAYOUT -> ${cmd.style.shortLabel}", "LAYOUT")
            }

            is ParsedVoiceCommand.NavigatePage -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Cambiando de página" else "Switching page", "PAGE", "PAGE")
            }

            is ParsedVoiceCommand.SetGaugeSkin -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Reloj ${cmd.skin.title}" else "Gauge ${cmd.skin.title}", "GAUGE -> ${cmd.skin.name}", "GAUGE")
            }

            is ParsedVoiceCommand.SetGlassStyle -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Cristal ${cmd.style.title}" else "Glass ${cmd.style.title}", "GLASS -> ${cmd.style.name}", "GLASS")
            }

            is ParsedVoiceCommand.SetAccentPreset -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Color actualizado" else "Accent updated", "ACCENT -> ${cmd.preset.name}", "ACCENT")
            }

            is ParsedVoiceCommand.SetWallpaper -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Fondo actualizado" else "Wallpaper updated", "WALLPAPER -> ${cmd.theme.name}", "WALLPAPER")
            }

            is ParsedVoiceCommand.SelectSilhouette -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Silueta actualizada" else "Car silhouette updated", "CAR -> ${cmd.silhouette?.name ?: "NEXT"}", "SILHOUETTE")
            }

            is ParsedVoiceCommand.ToggleRaveCave -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (cmd.enable) (if (es) "Activando Rave Cave" else "Launching Rave Cave") else (if (es) "Cerrando Rave Cave" else "Exiting Rave Cave"), "RAVE CAVE", "RAVE_CAVE")
            }

            is ParsedVoiceCommand.SetSpeedLimit -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                val fallback = if (cmd.limitKmh <= 0) {
                    if (es) "Límite desactivado" else "Speed limit off"
                } else {
                    if (es) "Límite en ${cmd.limitKmh}" else "Limit set to ${cmd.limitKmh}"
                }
                Triple(custom ?: fallback, "LIMIT -> ${if (cmd.limitKmh <= 0) "OFF" else "${cmd.limitKmh} km/h"}", "SPEED_LIMIT")
            }

            is ParsedVoiceCommand.SetDynamicsDirection -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Dinámica ${cmd.direction.label}" else "Dynamics ${cmd.direction.label}", "DYNAMICS -> ${cmd.direction.name}", "DYNAMICS")
            }

            is ParsedVoiceCommand.ToggleSetting -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Ajuste actualizado" else "Setting updated", "${cmd.key.name} -> ${if (cmd.enabled) "ON" else "OFF"}", cmd.key.name)
            }

            is ParsedVoiceCommand.SetAppLanguage -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (cmd.appLanguage.code == "es") "Idioma español" else "Language updated", "LANG -> ${cmd.appLanguage.name}", "LANG")
            }

            is ParsedVoiceCommand.CockpitAction -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Listo" else "Done", "ACTION -> ${cmd.action.name}", cmd.action.name)
            }

            is ParsedVoiceCommand.QueryStatus -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Consultando estado" else "Checking status", "INFO -> ${cmd.queryType.name}", cmd.queryType.name)
            }

            is ParsedVoiceCommand.OpenAppByName -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Buscando ${cmd.appQuery}" else "Opening ${cmd.appQuery}", "APP -> ${cmd.appQuery.uppercase()}", "OPEN_APP")
            }

            is ParsedVoiceCommand.OpenSystemShortcut -> {
                val custom = cockpitActionCallback?.invoke(cmd)
                Triple(custom ?: if (es) "Abriendo ajustes" else "Opening settings", "SYS -> ${cmd.kind.name}", cmd.kind.name)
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
                    it.copy(parsedActionLabel = "SEARCH: ${cmd.normalizedQuery.uppercase()}")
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
                        Triple(if (es) "Reproduciendo $shortLabel" else "Playing $shortLabel", "DASHBEAT -> $label", "SEARCH_OK")
                    }
                    result != null && !result.success -> {
                        val shortQ = cmd.normalizedQuery.split(" ").take(2).joinToString(" ")
                        Triple(if (es) "No encontré $shortQ" else "Couldn't find $shortQ", "NOT FOUND: ${cmd.normalizedQuery}", "SEARCH_MISS")
                    }
                    else -> {
                        val shortQ = cmd.normalizedQuery.split(" ").take(2).joinToString(" ")
                        Triple(if (es) "Buscando $shortQ" else "Searching $shortQ", "SENT: ${cmd.normalizedQuery}", "SEARCH_SENT")
                    }
                }
            }

            is ParsedVoiceCommand.Unknown -> {
                Triple(if (es) "No entendí. Di Ayuda para ver comandos." else "Didn't catch that. Say Help for commands.", "UNRECOGNIZED", "--")
            }
        }
    }

    private suspend fun speakAndAwaitDone(text: String, language: String) {
        val engine = tts
        if (engine == null || !isTtsReady || text.isBlank()) {
            delay(350L)
            return
        }
        try {
            withContext(Dispatchers.Main.immediate) {
                selectTtsLocale(engine, language)
                val utteranceId = UUID.randomUUID().toString()
                val doneDeferred = CompletableDeferred<Unit>()
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        if (id == utteranceId && !doneDeferred.isCompleted) doneDeferred.complete(Unit)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId && !doneDeferred.isCompleted) doneDeferred.complete(Unit)
                    }
                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && !doneDeferred.isCompleted) doneDeferred.complete(Unit)
                    }
                })
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                withTimeoutOrNull(TTS_TIMEOUT_MS) { doneDeferred.await() }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS speak guarded: ${t.message}")
            delay(250L)
        }
    }

    private fun selectTtsLocale(engine: TextToSpeech, language: String) {
        val candidates = if (language == "es") {
            listOf(Locale("es", "CO"), Locale("es", "ES"), Locale("es"), Locale.US)
        } else {
            listOf(Locale.US, Locale("es", "CO"), Locale("es", "ES"))
        }
        for (loc in candidates) {
            val res = try { engine.isLanguageAvailable(loc) } catch (_: Throwable) { TextToSpeech.LANG_NOT_SUPPORTED }
            if (res >= TextToSpeech.LANG_AVAILABLE) {
                try { engine.language = loc } catch (_: Throwable) {}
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
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (_: Throwable) {}
    }

    private fun releaseAudioFocusAndUnduck(context: Context) {
        try { DashBeatBridge.sendVoiceUnduck(context) } catch (_: Throwable) {}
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
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 120)
            mainScope.launch {
                delay(220L)
                try { tg.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    private fun playSoftErrorTone() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            tg.startTone(ToneGenerator.TONE_PROP_NACK, 150)
            mainScope.launch {
                delay(220L)
                try { tg.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {}
    }

    private fun resumeOrParkWakeService(context: Context) {
        try {
            val voiceState = VoiceAssistantBus.uiState.value
            if (voiceState.isEnabled && voiceState.hasMicPermission) {
                WakeWordService.resumeWakeWord(context)
            } else {
                WakeWordService.stop(context)
            }
        } catch (_: Throwable) {}
    }
}
