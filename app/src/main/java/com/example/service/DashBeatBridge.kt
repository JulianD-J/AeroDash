package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.DashBeatCommandResult
import com.example.model.DashBeatState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Arrays
import java.util.UUID

/**
 * Shared in-memory bus connecting both the manifest DashBeatStateReceiver
 * and the foreground dynamic receiver to DashboardViewModel and VoiceCommandHandler.
 * Handles bidirectional track state, DashBeat player volume control, voice ducking, and local library search.
 */
object DashBeatBridge {

    const val ACTION_MUSIC_STATE = "com.aistudio.aerodash.ACTION_MUSIC_STATE"
    const val ACTION_MUSIC_COMMAND = "com.aistudio.aerodash.ACTION_MUSIC_COMMAND"
    const val ACTION_MUSIC_COMMAND_RESULT = "com.aistudio.aerodash.ACTION_MUSIC_COMMAND_RESULT"
    const val DASHBEAT_PACKAGE = "com.aistudio.dashbeat.krmvpx"

    // Playback commands
    const val CMD_PLAY_PAUSE = "PLAY_PAUSE"
    const val CMD_PLAY = "PLAY"
    const val CMD_PAUSE = "PAUSE"
    const val CMD_NEXT = "NEXT"
    const val CMD_PREVIOUS = "PREVIOUS"
    const val CMD_TOGGLE_SHUFFLE = "TOGGLE_SHUFFLE"
    const val CMD_CYCLE_REPEAT = "CYCLE_REPEAT"
    const val CMD_REQUEST_STATE = "REQUEST_STATE"
    const val CMD_SEEK_TO = "SEEK_TO"

    // DashBeat direct player volume & voice-ducking commands
    const val CMD_SET_VOLUME = "SET_VOLUME"
    const val CMD_VOLUME_UP = "VOLUME_UP"
    const val CMD_VOLUME_DOWN = "VOLUME_DOWN"
    const val CMD_MUTE = "MUTE"
    const val CMD_UNMUTE = "UNMUTE"
    const val CMD_VOICE_DUCK = "VOICE_DUCK"
    const val CMD_VOICE_UNDUCK = "VOICE_UNDUCK"

    // Local library search & play command
    const val CMD_SEARCH_AND_PLAY = "SEARCH_AND_PLAY"

    @Volatile
    var isDynamicReceiverActive: Boolean = false
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(DashBeatState())
    val state: StateFlow<DashBeatState> = _state.asStateFlow()

    private val _albumArtBitmap = MutableStateFlow<Bitmap?>(null)
    val albumArtBitmap: StateFlow<Bitmap?> = _albumArtBitmap.asStateFlow()

    private val _commandResults = MutableSharedFlow<DashBeatCommandResult>(extraBufferCapacity = 16)
    val commandResults: SharedFlow<DashBeatCommandResult> = _commandResults.asSharedFlow()

    private var lastArtHash: Int = 0
    private var lastTrackKey: String = ""
    private var dynamicReceiver: BroadcastReceiver? = null
    private var tickerJob: Job? = null

    fun register(context: Context) {
        updateInstalledFlag(context)
        if (dynamicReceiver == null) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    when (intent?.action) {
                        ACTION_MUSIC_STATE -> onReceiveMusicStateIntent(intent)
                        ACTION_MUSIC_COMMAND_RESULT -> onReceiveCommandResultIntent(intent)
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction(ACTION_MUSIC_STATE)
                addAction(ACTION_MUSIC_COMMAND_RESULT)
            }
            try {
                ContextCompat.registerReceiver(
                    context.applicationContext,
                    receiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                dynamicReceiver = receiver
                isDynamicReceiverActive = true
            } catch (e: Throwable) {
                Log.e("DashBeatBridge", "Failed to register receiver: ${e.message}")
            }
        }
        startSmoothPositionTicker()
        requestState(context)
    }

    fun unregister(context: Context) {
        tickerJob?.cancel()
        tickerJob = null
        dynamicReceiver?.let {
            try {
                context.applicationContext.unregisterReceiver(it)
            } catch (_: Throwable) {}
        }
        dynamicReceiver = null
        isDynamicReceiverActive = false
    }

    fun updateInstalledFlag(context: Context) {
        val installed = try {
            context.packageManager.getLaunchIntentForPackage(DASHBEAT_PACKAGE) != null
        } catch (_: Throwable) {
            false
        }
        _state.value = _state.value.copy(isInstalled = installed)
    }

    fun onReceiveMusicStateIntent(intent: Intent) {
        try {
            val sourcePkg = intent.getStringExtra("source_package") ?: DASHBEAT_PACKAGE
            val title = intent.getStringExtra("title") ?: ""
            val artist = intent.getStringExtra("artist") ?: ""
            val album = intent.getStringExtra("album") ?: ""
            val isPlaying = intent.getBooleanExtra("is_playing", false)
            val positionMs = intent.getLongExtra("position_ms", 0L).coerceAtLeast(0L)
            val durationMs = intent.getLongExtra("duration_ms", 0L).coerceAtLeast(0L)
            val shuffleEnabled = intent.getBooleanExtra("shuffle_enabled", false)
            val repeatMode = intent.getIntExtra("repeat_mode", 0).coerceIn(0, 2)
            val nextTitle = intent.getStringExtra("next_title")?.takeIf { it.isNotBlank() }
            val audioSessionId = intent.getIntExtra("audio_session_id", 0)
            val activeProfile = intent.getStringExtra("active_profile")?.takeIf { it.isNotBlank() }
            val activeProfileSeat = intent.getStringExtra("active_profile_seat")?.takeIf { it.isNotBlank() }
            val reportedVolume = if (intent.hasExtra("volume_level")) {
                intent.getFloatExtra("volume_level", -1f).takeIf { it.isFinite() && it in 0f..1f }
            } else {
                null
            }
            val artBytes = try {
                intent.getByteArrayExtra("album_art_bytes")
            } catch (_: Throwable) {
                null
            }

            val trackKey = "$title|$artist|$album"
            val now = System.currentTimeMillis()

            _state.value = _state.value.copy(
                isConnected = true,
                isInstalled = true,
                sourcePackage = sourcePkg,
                title = title,
                artist = artist,
                album = album,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                nextTitle = nextTitle,
                audioSessionId = audioSessionId,
                activeProfile = activeProfile,
                activeProfileSeat = activeProfileSeat,
                volumeLevel = reportedVolume ?: _state.value.volumeLevel,
                lastUpdatedMs = now
            )

            if (artBytes != null && artBytes.isNotEmpty() && artBytes.size <= 4 * 1024 * 1024) {
                val hash = Arrays.hashCode(artBytes)
                if (hash != lastArtHash) {
                    lastArtHash = hash
                    decodeArtAsync(artBytes)
                }
            } else if (trackKey != lastTrackKey) {
                lastArtHash = 0
                _albumArtBitmap.value = null
            }
            lastTrackKey = trackKey
        } catch (t: Throwable) {
            Log.w("DashBeatBridge", "Guarded malformed music intent: ${t.message}")
        }
    }

    fun onReceiveCommandResultIntent(intent: Intent) {
        try {
            val requestId = intent.getStringExtra("request_id") ?: ""
            val success = intent.getBooleanExtra("success", false)
            val matchedType = intent.getStringExtra("matched_type") ?: "NONE"
            val matchedTitle = intent.getStringExtra("matched_title") ?: ""
            val matchedArtist = intent.getStringExtra("matched_artist") ?: ""
            val queuedCount = intent.getIntExtra("queued_count", 0)
            _commandResults.tryEmit(
                DashBeatCommandResult(
                    requestId = requestId,
                    success = success,
                    matchedType = matchedType,
                    matchedTitle = matchedTitle,
                    matchedArtist = matchedArtist,
                    queuedCount = queuedCount
                )
            )
        } catch (t: Throwable) {
            Log.w("DashBeatBridge", "Guarded malformed result intent: ${t.message}")
        }
    }

    private fun decodeArtAsync(bytes: ByteArray) {
        scope.launch {
            val bmp = withContext(Dispatchers.Default) {
                com.example.util.SafeBitmap.decodeSampledByteArray(bytes, maxDimPx = 384)
            }
            _albumArtBitmap.value = bmp
        }
    }

    fun buildCommandIntent(
        command: String,
        seekPositionMs: Long? = null,
        extras: (Intent.() -> Unit)? = null
    ): Intent {
        return Intent(ACTION_MUSIC_COMMAND).apply {
            setPackage(DASHBEAT_PACKAGE)
            putExtra("source_package", "com.aistudio.aerodash.launcher")
            putExtra("command", command)
            if (seekPositionMs != null) {
                putExtra("seek_position_ms", seekPositionMs)
            }
            extras?.invoke(this)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        }
    }

    fun sendCommand(
        context: Context,
        command: String,
        seekPositionMs: Long? = null,
        extras: (Intent.() -> Unit)? = null
    ) {
        try {
            val intent = buildCommandIntent(command, seekPositionMs, extras)
            context.applicationContext.sendBroadcast(intent)
        } catch (e: Throwable) {
            Log.w("DashBeatBridge", "Failed sending command $command: ${e.message}")
        }
    }

    fun requestState(context: Context) = sendCommand(context, CMD_REQUEST_STATE)
    fun playPause(context: Context) = sendCommand(context, CMD_PLAY_PAUSE)
    fun play(context: Context) = sendCommand(context, CMD_PLAY)
    fun pause(context: Context) = sendCommand(context, CMD_PAUSE)
    fun next(context: Context) = sendCommand(context, CMD_NEXT)
    fun previous(context: Context) = sendCommand(context, CMD_PREVIOUS)
    fun toggleShuffle(context: Context) = sendCommand(context, CMD_TOGGLE_SHUFFLE)
    fun cycleRepeat(context: Context) = sendCommand(context, CMD_CYCLE_REPEAT)
    fun seekTo(context: Context, posMs: Long) {
        _state.value = _state.value.copy(positionMs = posMs.coerceAtLeast(0L))
        sendCommand(context, CMD_SEEK_TO, seekPositionMs = posMs.coerceAtLeast(0L))
    }

    // Direct DashBeat player volume & ducking control (bypasses broken native head-unit AudioManager HAL)
    fun setVolume(context: Context, level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _state.value = _state.value.copy(volumeLevel = clamped)
        sendCommand(context, CMD_SET_VOLUME) {
            putExtra("volume_level", clamped)
        }
    }

    fun stepVolume(context: Context, deltaSteps: Int) {
        if (deltaSteps > 0) {
            sendCommand(context, CMD_VOLUME_UP) {
                putExtra("delta_steps", deltaSteps)
            }
        } else if (deltaSteps < 0) {
            sendCommand(context, CMD_VOLUME_DOWN) {
                putExtra("delta_steps", -deltaSteps)
            }
        }
    }

    fun setMuted(context: Context, muted: Boolean) {
        sendCommand(context, if (muted) CMD_MUTE else CMD_UNMUTE)
    }

    fun sendVoiceDuck(context: Context, duckLevel: Float = 0.15f) {
        sendCommand(context, CMD_VOICE_DUCK) {
            putExtra("duck_level", duckLevel.coerceIn(0f, 1f))
        }
    }

    fun sendVoiceUnduck(context: Context) {
        sendCommand(context, CMD_VOICE_UNDUCK)
    }

    fun sendSearchAndPlay(
        context: Context,
        rawQuery: String,
        normalizedQuery: String,
        searchType: String,
        language: String,
        requestId: String = UUID.randomUUID().toString()
    ): String {
        sendCommand(context, CMD_SEARCH_AND_PLAY) {
            putExtra("request_id", requestId)
            putExtra("search_query", rawQuery)
            putExtra("normalized_query", normalizedQuery)
            putExtra("search_type", searchType)
            putExtra("language", language)
        }
        return requestId
    }

    private fun startSmoothPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(500L)
                val cur = _state.value
                if (cur.isConnected && cur.isPlaying && cur.durationMs > 0L) {
                    val elapsed = System.currentTimeMillis() - cur.lastUpdatedMs
                    if (elapsed in 300L..4000L) {
                        val nextPos = (cur.positionMs + 500L).coerceAtMost(cur.durationMs)
                        _state.value = cur.copy(positionMs = nextPos)
                    }
                }
            }
        }
    }
}
