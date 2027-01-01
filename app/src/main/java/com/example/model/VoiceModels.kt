package com.example.model

enum class VoiceAssistantState(val label: String) {
    DISABLED("OFFLINE STANDBY"),
    PERMISSION_REQUIRED("MIC PERMISSION NEEDED"),
    LISTENING_WAKE_WORD("LISTENING WAKE WORD"),
    CHIME_AND_DUCK("DUCKING & CHIME"),
    LISTENING_COMMAND("LISTENING COMMAND"),
    SPEAKING_TTS_RESPONSE("SPEAKING RESPONSE"),
    ERROR("ENGINE ERROR")
}

enum class VoiceLocaleMode(val label: String, val localeTag: String) {
    AUTO_BILINGUAL("Auto ES-CO / EN-US", "es-CO"),
    SPANISH_CO("Español (CO)", "es-CO"),
    ENGLISH_US("English (US)", "en-US")
}

data class WakeWordEvent(
    val tag: String,
    val rawKeyword: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DashBeatCommandResult(
    val requestId: String,
    val success: Boolean,
    val matchedType: String,
    val matchedTitle: String,
    val matchedArtist: String,
    val queuedCount: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

data class VoiceAssistantUiState(
    val isEnabled: Boolean = true,
    val hasMicPermission: Boolean = false,
    val permissionDeniedPermanently: Boolean = false,
    val state: VoiceAssistantState = VoiceAssistantState.DISABLED,
    val sensitivityThreshold: Float = 0.22f,
    val ttsConfirmationEnabled: Boolean = true,
    val localeMode: VoiceLocaleMode = VoiceLocaleMode.SPANISH_CO,
    val isOverlayVisible: Boolean = false,
    val isHelpPanelVisible: Boolean = false,
    val helpCategoryFilter: String = "ALL",
    val totalCommandCount: Int = 220,
    val activeWakeTag: String = "",
    val audioSourceLabel: String = "VOICE_RECOGNITION",
    val micRmsLevel: Float = 0f,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val parsedActionLabel: String = "",
    val ttsResponseText: String = "",
    val lastDetectedWakeTag: String = "--",
    val lastWakeTimestampMs: Long = 0L,
    val lastDashBeatCommand: String = "--",
    val defaultTtsEngine: String = "System Default",
    val errorMessage: String? = null
)
