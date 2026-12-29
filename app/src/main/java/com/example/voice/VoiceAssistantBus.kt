package com.example.voice

import com.example.model.VoiceAssistantState
import com.example.model.VoiceAssistantUiState
import com.example.model.VoiceLocaleMode
import com.example.model.WakeWordEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared singleton event/state bus connecting WakeWordService, VoiceCommandHandler,
 * DashboardViewModel, and the fullscreen "Hey Cole" Google-Assistant-style overlay.
 */
object VoiceAssistantBus {

    private val _uiState = MutableStateFlow(VoiceAssistantUiState())
    val uiState: StateFlow<VoiceAssistantUiState> = _uiState.asStateFlow()

    private val _wakeWordEvents = MutableSharedFlow<WakeWordEvent>(extraBufferCapacity = 16)
    val wakeWordEvents: SharedFlow<WakeWordEvent> = _wakeWordEvents.asSharedFlow()

    fun emitWakeWord(event: WakeWordEvent) {
        _wakeWordEvents.tryEmit(event)
        _uiState.update {
            it.copy(
                lastDetectedWakeTag = event.tag,
                lastWakeTimestampMs = event.timestampMs,
                activeWakeTag = event.tag
            )
        }
    }

    fun updateState(transform: (VoiceAssistantUiState) -> VoiceAssistantUiState) {
        _uiState.update(transform)
    }

    fun setAssistantState(newState: VoiceAssistantState, error: String? = null) {
        _uiState.update {
            it.copy(
                state = newState,
                errorMessage = error
            )
        }
    }

    fun setMicPermission(granted: Boolean) {
        _uiState.update {
            val nextState = if (!granted && it.state == VoiceAssistantState.LISTENING_WAKE_WORD) {
                VoiceAssistantState.PERMISSION_REQUIRED
            } else {
                it.state
            }
            it.copy(hasMicPermission = granted, state = nextState)
        }
    }

    fun setPreferences(
        enabled: Boolean,
        threshold: Float,
        ttsEnabled: Boolean,
        localeMode: VoiceLocaleMode
    ) {
        _uiState.update {
            it.copy(
                isEnabled = enabled,
                sensitivityThreshold = threshold.coerceIn(0.15f, 0.35f),
                ttsConfirmationEnabled = ttsEnabled,
                localeMode = localeMode
            )
        }
    }
}
