package com.example.ota

/**
 * Single managed app definition parsed from updates.json.
 */
data class OtaAppEntry(
    val packageName: String,
    val displayName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int = 26,
    val targetSdk: Int = 34,
    val required: Boolean = true,
    val apkFileName: String,
    val downloadUrl: String,
    val apkSizeBytes: Long = 0L,
    val sha256: String,
    val releaseNotes: String? = null
) {
    val versionKey: String
        get() = "$packageName:$versionCode"
}

data class OtaManifest(
    val schemaVersion: Int = 1,
    val generatedAt: String? = null,
    val apps: List<OtaAppEntry> = emptyList()
)

enum class OtaInstallKind {
    FRESH_INSTALL,
    UPDATE
}

enum class PlanDecision {
    SKIP_LOW_SDK,
    SKIP_FAILURE_THROTTLED,
    SKIP_USER_SKIPPED,
    SKIP_NOT_REQUIRED_MISSING,
    SKIP_UP_TO_DATE,
    QUEUE_FRESH_INSTALL,
    QUEUE_UPDATE
}

data class QueuedOtaItem(
    val entry: OtaAppEntry,
    val installKind: OtaInstallKind,
    val installedVersionCode: Long? = null,
    val localApkPath: String? = null,
    val isDownloaded: Boolean = false
)

data class OtaDiagnosticLogEntry(
    val timestampMs: Long,
    val eventType: String,
    val packageName: String? = null,
    val message: String,
    val code: String? = null
)

enum class OtaPhase {
    IDLE,
    CHECKING,
    DOWNLOADING,
    READY_TO_INSTALL,
    INSTALLING,
    UP_TO_DATE,
    ERROR
}

sealed class IntegrityCheckResult {
    data object Valid : IntegrityCheckResult()
    data class Invalid(val reason: String, val actualSha256: String? = null) : IntegrityCheckResult()
}

data class OtaUiState(
    val phase: OtaPhase = OtaPhase.IDLE,
    val statusPillText: String = "",
    val showStatusPill: Boolean = false,
    val currentAppName: String = "",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentPercent: Int = 0,
    val readyQueue: List<QueuedOtaItem> = emptyList(),
    val activeInstallingPackage: String? = null,
    val isWifiConnected: Boolean = false,
    val isWifiValidated: Boolean = false,
    val isDeviceOwner: Boolean = false,
    val canRequestPackageInstalls: Boolean = true,
    val lastCheckTimestampMs: Long = 0L,
    val lastCheckSummary: String = "Aún sin comprobar",
    val manifestUrl: String = OtaConfig.MANIFEST_URL,
    val failureCounts: Map<String, Int> = emptyMap(),
    val skippedVersionKeys: Set<String> = emptySet(),
    val diagnosticLogs: List<OtaDiagnosticLogEntry> = emptyList(),
    val lastErrorMessage: String? = null,
    val hasPendingRetry: Boolean = false,
    val selfVersionName: String = "",
    val selfVersionCode: Long = 0L
) {
    val readyCount: Int
        get() = readyQueue.size

    val showReadyBanner: Boolean
        get() = phase == OtaPhase.READY_TO_INSTALL && readyQueue.isNotEmpty() && !isDeviceOwner

    val readyAppsSummary: String
        get() = readyQueue.joinToString(", ") { it.entry.displayName }

    val hasDashBeatQueued: Boolean
        get() = readyQueue.any { it.entry.packageName == OtaConfig.DASHBEAT_PACKAGE }
}
