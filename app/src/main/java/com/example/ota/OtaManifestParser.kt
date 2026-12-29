package com.example.ota

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Parses updates.json strictly using org.json (no reflection issues across Android 10–14/16).
 */
object OtaManifestParser {

    private val PACKAGE_NAME_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")

    fun parse(rawJson: String): Result<OtaManifest> {
        return try {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("Manifiesto vacío"))
            }

            val schemaVersion: Int
            val generatedAt: String?
            val appsArray: JSONArray

            if (trimmed.startsWith("[")) {
                schemaVersion = 1
                generatedAt = null
                appsArray = JSONArray(trimmed)
            } else {
                val root = JSONObject(trimmed)
                schemaVersion = root.optInt("schemaVersion", 1)
                generatedAt = root.optString("generatedAt", "").takeIf { it.isNotBlank() }
                appsArray = root.optJSONArray("apps")
                    ?: return Result.failure(IllegalArgumentException("Falta el arreglo 'apps' en updates.json"))
            }

            val parsedApps = mutableListOf<OtaAppEntry>()
            val seenPackages = mutableSetOf<String>()

            for (i in 0 until appsArray.length()) {
                val obj = appsArray.optJSONObject(i) ?: continue
                val entry = parseAppEntry(obj) ?: continue
                if (seenPackages.add(entry.packageName)) {
                    parsedApps.add(entry)
                }
            }

            Result.success(
                OtaManifest(
                    schemaVersion = schemaVersion,
                    generatedAt = generatedAt,
                    apps = parsedApps
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parseAppEntry(obj: JSONObject): OtaAppEntry? {
        val pkg = obj.optString("packageName", "").trim()
        if (!isValidPackageName(pkg)) return null

        val versionCode = when {
            obj.has("versionCode") -> obj.optLong("versionCode", -1L)
            obj.has("longVersionCode") -> obj.optLong("longVersionCode", -1L)
            else -> -1L
        }
        if (versionCode <= 0L) return null

        val downloadUrl = listOf("downloadUrl", "url", "apkUrl")
            .firstNotNullOfOrNull { key -> obj.optString(key, "").trim().takeIf { it.isNotEmpty() } }
            ?: return null
        if (!OtaSecurityAndPlanner.validateHttpsUrl(downloadUrl)) return null

        val sha256 = obj.optString("sha256", "").trim().lowercase(Locale.US)
        if (!SHA256_REGEX.matches(sha256)) return null

        val displayName = obj.optString("displayName", "")
            .ifBlank { obj.optString("name", pkg) }
            .trim()
        val versionName = obj.optString("versionName", versionCode.toString()).trim()
        val minSdk = obj.optInt("minSdk", 26).coerceAtLeast(1)
        val targetSdk = obj.optInt("targetSdk", 34).coerceAtLeast(minSdk)
        val required = obj.optBoolean("required", true)
        val apkFileName = obj.optString("apkFileName", "$versionName $displayName.apk").trim()
        val sizeBytes = when {
            obj.has("apkSizeBytes") -> obj.optLong("apkSizeBytes", 0L).coerceAtLeast(0L)
            obj.has("sizeBytes") -> obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
            else -> 0L
        }
        val releaseNotes = obj.optString("releaseNotes", "").trim().takeIf { it.isNotEmpty() }

        return OtaAppEntry(
            packageName = pkg,
            displayName = displayName,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            required = required,
            apkFileName = apkFileName,
            downloadUrl = downloadUrl,
            apkSizeBytes = sizeBytes,
            sha256 = sha256,
            releaseNotes = releaseNotes
        )
    }

    fun isValidPackageName(pkg: String): Boolean = PACKAGE_NAME_REGEX.matches(pkg)
}

/**
 * Pure planning, ordering, storage checking, URL hardening, path confinement, and SHA-256 engine.
 */
object OtaSecurityAndPlanner {

    fun evaluateEntry(
        entry: OtaAppEntry,
        isInstalled: Boolean,
        installedVersionCode: Long?,
        deviceSdkInt: Int,
        failureCount: Int,
        isUserSkipped: Boolean,
        forceInclude: Boolean = false
    ): PlanDecision {
        if (deviceSdkInt < entry.minSdk) {
            return PlanDecision.SKIP_LOW_SDK
        }
        if (!forceInclude && isUserSkipped) {
            return PlanDecision.SKIP_USER_SKIPPED
        }
        if (!forceInclude && failureCount >= OtaConfig.MAX_CONSECUTIVE_FAILURES) {
            return PlanDecision.SKIP_FAILURE_THROTTLED
        }
        if (!isInstalled) {
            return if (entry.required || forceInclude) {
                PlanDecision.QUEUE_FRESH_INSTALL
            } else {
                PlanDecision.SKIP_NOT_REQUIRED_MISSING
            }
        }
        val currentCode = installedVersionCode ?: 0L
        // STRICT numeric versionCode comparison (never compare versionName strings alphabetically!)
        return when {
            entry.versionCode > currentCode -> PlanDecision.QUEUE_UPDATE
            forceInclude -> PlanDecision.QUEUE_UPDATE
            else -> PlanDecision.SKIP_UP_TO_DATE
        }
    }

    /**
     * Always places AeroDash itself ([selfPackageName]) strictly LAST so updating itself
     * cannot interrupt companion app installations.
     */
    fun orderQueueSelfLast(
        items: List<QueuedOtaItem>,
        selfPackageName: String
    ): List<QueuedOtaItem> {
        val (selfItems, otherItems) = items.partition { it.entry.packageName == selfPackageName }
        return otherItems + selfItems
    }

    fun hasEnoughStorage(
        availableBytes: Long,
        apkSizeBytes: Long,
        marginBytes: Long = OtaConfig.STORAGE_SAFETY_MARGIN_BYTES
    ): Boolean {
        val required = apkSizeBytes.coerceAtLeast(0L) + marginBytes.coerceAtLeast(0L)
        return availableBytes >= required
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun verifyApkIntegrity(
        file: File,
        expectedSha256: String,
        expectedSizeBytes: Long
    ): IntegrityCheckResult {
        if (!file.exists() || !file.isFile) {
            return IntegrityCheckResult.Invalid("Archivo APK inexistente")
        }
        if (expectedSizeBytes > 0L && file.length() != expectedSizeBytes) {
            return IntegrityCheckResult.Invalid(
                "Tamaño incorrecto (${file.length()} != $expectedSizeBytes)"
            )
        }
        val expectedNorm = expectedSha256.trim().lowercase(Locale.US)
        if (expectedNorm.length != 64) {
            return IntegrityCheckResult.Invalid("SHA-256 esperado inválido")
        }
        val actual = try {
            computeSha256Hex(file)
        } catch (t: Throwable) {
            return IntegrityCheckResult.Invalid("Error leyendo SHA-256: ${t.message}")
        }
        val matched = MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            expectedNorm.toByteArray(Charsets.US_ASCII)
        )
        return if (matched) {
            IntegrityCheckResult.Valid
        } else {
            IntegrityCheckResult.Invalid("Checksum SHA-256 no coincide", actualSha256 = actual)
        }
    }

    /**
     * Resolves cacheDir/updates/<packageName>.apk while strictly preventing path traversal.
     */
    fun resolveSafeApkFile(cacheDir: File, packageName: String, suffix: String = ""): File {
        require(OtaManifestParser.isValidPackageName(packageName)) {
            "Nombre de paquete inválido: $packageName"
        }
        val updatesDir = File(cacheDir, OtaConfig.UPDATES_CACHE_DIR)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        val target = File(updatesDir, "$packageName.apk$suffix")
        val baseCanonical = updatesDir.canonicalPath
        val targetCanonical = target.canonicalPath
        require(targetCanonical.startsWith(baseCanonical + File.separator)) {
            "Ruta de APK fuera del directorio seguro de caché"
        }
        return target
    }

    /**
     * Enforces HTTPS and rejects loopback, link-local, and RFC1918 private network addresses.
     */
    fun validateHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase(Locale.US)?.trim() ?: return false
            if (host.isEmpty()) return false
            if (host == "localhost" || host.endsWith(".local") || host == "::1") return false
            if (isDisallowedIpLiteral(host)) return false
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun resolveSafeRedirectUrl(currentUrl: String, locationHeader: String): String? {
        return try {
            val resolved = URI(currentUrl).resolve(locationHeader.trim()).toString()
            if (validateHttpsUrl(resolved)) resolved else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun isDisallowedIpLiteral(host: String): Boolean {
        val clean = host.removePrefix("[").removeSuffix("]")
        if (clean == "::1" || clean.startsWith("fe80:") || clean.startsWith("fc") || clean.startsWith("fd")) {
            return true
        }
        val parts = clean.split(".")
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets[0] to octets[1]
        return a == 127 ||
            a == 10 ||
            a == 0 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }
}
