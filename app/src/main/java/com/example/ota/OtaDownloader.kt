package com.example.ota

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Direct HTTPS streaming downloader for GitHub Releases assets (zero unauthenticated REST API calls).
 * Validates HTTPS on every redirect hop, streams to an atomic .part file, verifies exact byte length
 * and SHA-256 digest before promoting to <packageName>.apk, and removes corrupted/partial files.
 */
object OtaDownloader {

    fun fetchManifest(manifestUrl: String): Result<String> {
        if (!OtaSecurityAndPlanner.validateHttpsUrl(manifestUrl)) {
            return Result.failure(IllegalArgumentException("URL de manifiesto no válida o insegura"))
        }
        var connection: HttpURLConnection? = null
        return try {
            connection = openValidatedHttpsConnection(manifestUrl, accept = "application/json")
            val code = connection.responseCode
            if (code !in 200..299) {
                return Result.failure(IOException("HTTP $code al descargar updates.json"))
            }
            val declaredLen = connection.contentLengthLong
            if (declaredLen > OtaConfig.MAX_MANIFEST_BYTES) {
                return Result.failure(IOException("updates.json supera el límite seguro de 2 MB"))
            }
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            connection.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > OtaConfig.MAX_MANIFEST_BYTES) {
                        return Result.failure(IOException("updates.json supera el límite seguro de 2 MB"))
                    }
                    out.write(buffer, 0, read)
                }
            }
            Result.success(out.toString(Charsets.UTF_8.name()))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }

    fun downloadAndVerifyApk(
        entry: OtaAppEntry,
        cacheDir: File,
        onProgress: (percent: Int) -> Unit
    ): Result<File> {
        if (!OtaSecurityAndPlanner.validateHttpsUrl(entry.downloadUrl)) {
            return Result.failure(IllegalArgumentException("URL de APK insegura para ${entry.displayName}"))
        }

        val finalApk = try {
            OtaSecurityAndPlanner.resolveSafeApkFile(cacheDir, entry.packageName)
        } catch (t: Throwable) {
            return Result.failure(t)
        }

        val partFile = try {
            OtaSecurityAndPlanner.resolveSafeApkFile(cacheDir, entry.packageName, suffix = ".part")
        } catch (t: Throwable) {
            return Result.failure(t)
        }

        // Reuse already downloaded verified APK if present
        if (finalApk.exists()) {
            when (OtaSecurityAndPlanner.verifyApkIntegrity(finalApk, entry.sha256, entry.apkSizeBytes)) {
                IntegrityCheckResult.Valid -> {
                    onProgress(100)
                    return Result.success(finalApk)
                }
                is IntegrityCheckResult.Invalid -> {
                    finalApk.delete()
                }
            }
        }

        if (partFile.exists()) {
            partFile.delete()
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = openValidatedHttpsConnection(entry.downloadUrl, accept = "application/vnd.android.package-archive, */*")
            val code = connection.responseCode
            if (code !in 200..299) {
                return Result.failure(IOException("HTTP $code al descargar ${entry.apkFileName}"))
            }

            val expectedBytes = when {
                entry.apkSizeBytes > 0L -> entry.apkSizeBytes
                connection.contentLengthLong > 0L -> connection.contentLengthLong
                else -> 0L
            }

            val buffer = ByteArray(32 * 1024)
            var downloaded = 0L
            var lastReported = -1

            connection.inputStream.use { input ->
                FileOutputStream(partFile, false).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (expectedBytes > 0L) {
                            val pct = ((downloaded * 100L) / expectedBytes).toInt().coerceIn(0, 99)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.flush()
                }
            }

            when (val check = OtaSecurityAndPlanner.verifyApkIntegrity(partFile, entry.sha256, entry.apkSizeBytes)) {
                IntegrityCheckResult.Valid -> {
                    if (finalApk.exists()) finalApk.delete()
                    val promoted = partFile.renameTo(finalApk)
                    if (!promoted) {
                        // Fallback atomic-ish copy on filesystems where renameTo fails across mount points
                        partFile.copyTo(finalApk, overwrite = true)
                        partFile.delete()
                    }
                    onProgress(100)
                    Result.success(finalApk)
                }
                is IntegrityCheckResult.Invalid -> {
                    partFile.delete()
                    Result.failure(IOException("Integridad SHA-256 fallida para ${entry.displayName}: ${check.reason}"))
                }
            }
        } catch (t: Throwable) {
            partFile.delete()
            Result.failure(t)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Opens an HTTPS connection following redirects manually so every single hop
     * passes [OtaSecurityAndPlanner.validateHttpsUrl] (prevents HTTPS->HTTP downgrade
     * or redirects to loopback/private networks).
     */
    private fun openValidatedHttpsConnection(initialUrl: String, accept: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(OtaConfig.MAX_REDIRECTS + 1) { hop ->
            if (!OtaSecurityAndPlanner.validateHttpsUrl(currentUrl)) {
                throw SecurityException("Redirección HTTPS bloqueada por seguridad")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = OtaConfig.HTTP_CONNECT_TIMEOUT_MS
                readTimeout = OtaConfig.HTTP_READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "AeroDash-OTA/1.1.0")
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirección HTTP $status sin encabezado Location")
                }
                if (hop >= OtaConfig.MAX_REDIRECTS) {
                    throw IOException("Demasiadas redirecciones al descargar desde GitHub Releases")
                }
                currentUrl = OtaSecurityAndPlanner.resolveSafeRedirectUrl(currentUrl, location)
                    ?: throw SecurityException("Destino de redirección inválido o no HTTPS")
            } else {
                return conn
            }
        }
        throw IOException("Demasiadas redirecciones")
    }
}
