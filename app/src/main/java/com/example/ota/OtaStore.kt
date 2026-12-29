package com.example.ota

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thread-safe SharedPreferences store for AeroDash OTA state:
 * - Optional manifest URL override (admin PIN 2048 only)
 * - Last successful check timestamp (for 20-min cooldown)
 * - Pending retry flag (bypasses cooldown after transient error)
 * - Consecutive install failure counts per "packageName:versionCode"
 * - User-skipped version keys ("packageName:versionCode")
 * - Remaining install queue (survives AeroDash self-update & MY_PACKAGE_REPLACED)
 * - Rolling 40-entry diagnostic log (newest first)
 */
class OtaStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(OtaConfig.PREF_FILE_NAME, Context.MODE_PRIVATE)

    private val lock = Any()

    companion object {
        private const val KEY_MANIFEST_URL = "manifest_url_override"
        private const val KEY_LAST_SUCCESS_CHECK_MS = "last_success_check_ms"
        private const val KEY_LAST_CHECK_SUMMARY = "last_check_summary"
        private const val KEY_PENDING_RETRY = "has_pending_retry"
        private const val KEY_FAILURE_COUNTS_JSON = "failure_counts_json"
        private const val KEY_SKIPPED_VERSION_KEYS = "skipped_version_keys"
        private const val KEY_REMAINING_QUEUE_JSON = "remaining_queue_json"
        private const val KEY_DIAGNOSTIC_LOGS_JSON = "diagnostic_logs_json"
    }

    fun getManifestUrl(): String = synchronized(lock) {
        val override = prefs.getString(KEY_MANIFEST_URL, null)?.trim()
        if (!override.isNullOrEmpty() && OtaSecurityAndPlanner.validateHttpsUrl(override)) {
            override
        } else {
            OtaConfig.MANIFEST_URL
        }
    }

    fun setManifestUrlOverride(url: String) = synchronized(lock) {
        val trimmed = url.trim()
        require(OtaSecurityAndPlanner.validateHttpsUrl(trimmed)) {
            "La URL debe usar HTTPS y un host público válido."
        }
        prefs.edit().putString(KEY_MANIFEST_URL, trimmed).apply()
    }

    fun resetManifestUrl() = synchronized(lock) {
        prefs.edit().remove(KEY_MANIFEST_URL).apply()
    }

    fun getLastSuccessCheckMs(): Long = synchronized(lock) {
        prefs.getLong(KEY_LAST_SUCCESS_CHECK_MS, 0L)
    }

    fun setLastSuccessCheckMs(timestampMs: Long) = synchronized(lock) {
        prefs.edit().putLong(KEY_LAST_SUCCESS_CHECK_MS, timestampMs).apply()
    }

    fun getLastCheckSummary(): String = synchronized(lock) {
        prefs.getString(KEY_LAST_CHECK_SUMMARY, "Aún sin comprobar") ?: "Aún sin comprobar"
    }

    fun setLastCheckSummary(summary: String) = synchronized(lock) {
        prefs.edit().putString(KEY_LAST_CHECK_SUMMARY, summary).apply()
    }

    fun hasPendingRetry(): Boolean = synchronized(lock) {
        prefs.getBoolean(KEY_PENDING_RETRY, false)
    }

    fun setPendingRetry(pending: Boolean) = synchronized(lock) {
        prefs.edit().putBoolean(KEY_PENDING_RETRY, pending).apply()
    }

    fun getFailureCounts(): Map<String, Int> = synchronized(lock) {
        val raw = prefs.getString(KEY_FAILURE_COUNTS_JSON, "{}") ?: "{}"
        val result = linkedMapOf<String, Int>()
        try {
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val count = obj.optInt(key, 0)
                if (count > 0) result[key] = count
            }
        } catch (_: Throwable) {
            // Corrupt map resets safely to empty
        }
        result
    }

    fun getFailureCount(versionKey: String): Int = synchronized(lock) {
        getFailureCounts()[versionKey] ?: 0
    }

    fun incrementFailureCount(versionKey: String): Int = synchronized(lock) {
        val map = getFailureCounts().toMutableMap()
        val next = (map[versionKey] ?: 0) + 1
        map[versionKey] = next
        saveFailureCountsLocked(map)
        next
    }

    fun resetFailureCount(versionKey: String) = synchronized(lock) {
        val map = getFailureCounts().toMutableMap()
        if (map.remove(versionKey) != null) {
            saveFailureCountsLocked(map)
        }
    }

    fun resetFailureCountsForPackage(packageName: String) = synchronized(lock) {
        val prefix = "$packageName:"
        val map = getFailureCounts().toMutableMap()
        val removed = map.keys.removeAll { it.startsWith(prefix) }
        if (removed) {
            saveFailureCountsLocked(map)
        }
    }

    fun clearAllFailureCounts() = synchronized(lock) {
        prefs.edit().remove(KEY_FAILURE_COUNTS_JSON).apply()
    }

    private fun saveFailureCountsLocked(map: Map<String, Int>) {
        val obj = JSONObject()
        for ((k, v) in map) {
            if (v > 0) obj.put(k, v)
        }
        prefs.edit().putString(KEY_FAILURE_COUNTS_JSON, obj.toString()).apply()
    }

    fun getSkippedVersionKeys(): Set<String> = synchronized(lock) {
        prefs.getStringSet(KEY_SKIPPED_VERSION_KEYS, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleSkippedVersion(versionKey: String): Set<String> = synchronized(lock) {
        val updated = getSkippedVersionKeys().toMutableSet()
        if (!updated.add(versionKey)) {
            updated.remove(versionKey)
        }
        prefs.edit().putStringSet(KEY_SKIPPED_VERSION_KEYS, updated).apply()
        updated.toSet()
    }

    fun removeSkippedVersion(versionKey: String): Set<String> = synchronized(lock) {
        val updated = getSkippedVersionKeys().toMutableSet()
        updated.remove(versionKey)
        prefs.edit().putStringSet(KEY_SKIPPED_VERSION_KEYS, updated).apply()
        updated.toSet()
    }

    fun saveRemainingQueue(items: List<QueuedOtaItem>) = synchronized(lock) {
        val array = JSONArray()
        for (item in items) {
            val entry = item.entry
            val obj = JSONObject().apply {
                put("packageName", entry.packageName)
                put("displayName", entry.displayName)
                put("versionName", entry.versionName)
                put("versionCode", entry.versionCode)
                put("minSdk", entry.minSdk)
                put("targetSdk", entry.targetSdk)
                put("required", entry.required)
                put("apkFileName", entry.apkFileName)
                put("downloadUrl", entry.downloadUrl)
                put("apkSizeBytes", entry.apkSizeBytes)
                put("sha256", entry.sha256)
                entry.releaseNotes?.let { put("releaseNotes", it) }
                put("installKind", item.installKind.name)
                if (item.installedVersionCode != null) {
                    put("installedVersionCode", item.installedVersionCode)
                }
                if (!item.localApkPath.isNullOrBlank()) {
                    put("localApkPath", item.localApkPath)
                }
                put("isDownloaded", item.isDownloaded)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_REMAINING_QUEUE_JSON, array.toString()).apply()
    }

    fun loadRemainingQueue(): List<QueuedOtaItem> = synchronized(lock) {
        val raw = prefs.getString(KEY_REMAINING_QUEUE_JSON, "[]") ?: "[]"
        val result = mutableListOf<QueuedOtaItem>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val pkg = obj.optString("packageName", "").trim()
                if (!OtaManifestParser.isValidPackageName(pkg)) continue
                val downloadUrl = obj.optString("downloadUrl", "").trim()
                if (!OtaSecurityAndPlanner.validateHttpsUrl(downloadUrl)) continue
                val sha256 = obj.optString("sha256", "").trim()
                if (sha256.length != 64) continue

                val entry = OtaAppEntry(
                    packageName = pkg,
                    displayName = obj.optString("displayName", pkg),
                    versionName = obj.optString("versionName", "0"),
                    versionCode = obj.optLong("versionCode", 0L),
                    minSdk = obj.optInt("minSdk", 26),
                    targetSdk = obj.optInt("targetSdk", 34),
                    required = obj.optBoolean("required", true),
                    apkFileName = obj.optString("apkFileName", "$pkg.apk"),
                    downloadUrl = downloadUrl,
                    apkSizeBytes = obj.optLong("apkSizeBytes", 0L),
                    sha256 = sha256,
                    releaseNotes = obj.optString("releaseNotes", "").takeIf { it.isNotBlank() }
                )
                if (entry.versionCode <= 0L) continue
                val installKind = try {
                    OtaInstallKind.valueOf(obj.optString("installKind", OtaInstallKind.UPDATE.name))
                } catch (_: Throwable) {
                    OtaInstallKind.UPDATE
                }
                val installedCode = if (obj.has("installedVersionCode")) {
                    obj.optLong("installedVersionCode")
                } else {
                    null
                }
                result.add(
                    QueuedOtaItem(
                        entry = entry,
                        installKind = installKind,
                        installedVersionCode = installedCode,
                        localApkPath = obj.optString("localApkPath", "").takeIf { it.isNotBlank() },
                        isDownloaded = obj.optBoolean("isDownloaded", false)
                    )
                )
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        result
    }

    fun clearRemainingQueue() = synchronized(lock) {
        prefs.edit().remove(KEY_REMAINING_QUEUE_JSON).apply()
    }

    fun getDiagnosticLogs(): List<OtaDiagnosticLogEntry> = synchronized(lock) {
        val raw = prefs.getString(KEY_DIAGNOSTIC_LOGS_JSON, "[]") ?: "[]"
        val list = mutableListOf<OtaDiagnosticLogEntry>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                list.add(
                    OtaDiagnosticLogEntry(
                        timestampMs = obj.optLong("timestampMs", 0L),
                        eventType = obj.optString("eventType", "INFO"),
                        packageName = obj.optString("packageName", "").takeIf { it.isNotBlank() },
                        message = obj.optString("message", ""),
                        code = obj.optString("code", "").takeIf { it.isNotBlank() }
                    )
                )
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        list
    }

    fun appendLog(
        eventType: String,
        message: String,
        packageName: String? = null,
        code: String? = null,
        timestampMs: Long = System.currentTimeMillis()
    ): List<OtaDiagnosticLogEntry> = synchronized(lock) {
        val current = getDiagnosticLogs().toMutableList()
        current.add(
            0,
            OtaDiagnosticLogEntry(
                timestampMs = timestampMs,
                eventType = eventType,
                packageName = packageName,
                message = message,
                code = code
            )
        )
        val trimmed = if (current.size > OtaConfig.MAX_DIAGNOSTIC_LOGS) {
            current.subList(0, OtaConfig.MAX_DIAGNOSTIC_LOGS).toList()
        } else {
            current.toList()
        }
        val array = JSONArray()
        for (entry in trimmed) {
            val obj = JSONObject().apply {
                put("timestampMs", entry.timestampMs)
                put("eventType", entry.eventType)
                entry.packageName?.let { put("packageName", it) }
                put("message", entry.message)
                entry.code?.let { put("code", it) }
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_DIAGNOSTIC_LOGS_JSON, array.toString()).apply()
        trimmed
    }

    fun clearLogs() = synchronized(lock) {
        prefs.edit().remove(KEY_DIAGNOSTIC_LOGS_JSON).apply()
    }
}
