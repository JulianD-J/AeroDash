package com.example.ota

/**
 * Single centralized configuration for AeroDash's Wi-Fi-triggered GitHub Releases OTA updater.
 * Edit [MANIFEST_URL] and [AUTOVAULT_PACKAGE_PLACEHOLDER] with your real repository/package values.
 */
object OtaConfig {

    /**
     * Direct HTTPS URL to updates.json hosted as a GitHub Release asset.
     * Avoids the unauthenticated GitHub REST API (60 req/hr limit).
     */
    const val MANIFEST_URL =
        "https://github.com/<GITHUB_USER>/<AERODASH_REPO>/releases/download/updates-manifest/updates.json"

    /** PIN protecting diagnostics, manual URL editing, force-reinstall, and skip controls. */
    const val ADMIN_PIN = "2048"

    /** Managed companion apps */
    const val DASHBEAT_PACKAGE = "com.aistudio.dashbeat.krmvpx"
    const val AUTOVAULT_PACKAGE_PLACEHOLDER = "com.aistudio.autovault"

    /** Explicit broadcast used to pause DashBeat music before updating DashBeat. */
    const val DASHBEAT_COMMAND_ACTION = "com.aistudio.aerodash.ACTION_MUSIC_COMMAND"
    const val DASHBEAT_COMMAND_EXTRA_KEY = "command"
    const val DASHBEAT_CMD_PAUSE = "PAUSE"

    /** Known baseline metadata for DashBeat (used for fallback display label & testing). */
    val DASHBEAT_BASELINE = OtaAppEntry(
        packageName = DASHBEAT_PACKAGE,
        displayName = "DashBeat",
        versionName = "6.1.0",
        versionCode = 10L,
        minSdk = 26,
        targetSdk = 33,
        required = true,
        apkFileName = "6.1.0 DashBeat.apk",
        downloadUrl = "",
        apkSizeBytes = 23_340_010L,
        sha256 = "2b40239bf3190cd4a33ddc43fcf16096def6ddfeb6da7e61845ec005a015d125"
    )

    /** Timing & safety limits */
    const val WIFI_DEBOUNCE_MS = 4_000L
    const val WIFI_UNVALIDATED_GRACE_MS = 6_000L
    const val SUCCESS_CHECK_COOLDOWN_MS = 20L * 60L * 1000L
    const val STORAGE_SAFETY_MARGIN_BYTES = 250L * 1024L * 1024L // 250 MB free headroom
    const val MAX_CONSECUTIVE_FAILURES = 2
    const val MAX_DIAGNOSTIC_LOGS = 40
    const val MAX_MANIFEST_BYTES = 2L * 1024L * 1024L // 2 MB cap
    const val MAX_REDIRECTS = 6
    const val HTTP_CONNECT_TIMEOUT_MS = 15_000
    const val HTTP_READ_TIMEOUT_MS = 30_000

    /** Cache & Preferences */
    const val UPDATES_CACHE_DIR = "updates"
    const val PREF_FILE_NAME = "aerodash_ota_prefs"

    /** Internal explicit PackageInstaller commit callback action */
    const val ACTION_INSTALL_RESULT = "com.aistudio.aerodash.ACTION_OTA_INSTALL_RESULT"

    fun isPlaceholderManifestUrl(url: String): Boolean {
        return url.contains("<GITHUB_USER>") || url.contains("<AERODASH_REPO>")
    }

    fun fileProviderAuthority(packageName: String): String {
        return "$packageName.ota.fileprovider"
    }
}
