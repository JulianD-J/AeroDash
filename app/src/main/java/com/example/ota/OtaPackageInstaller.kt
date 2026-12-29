package com.example.ota

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.service.DashBeatBridge
import java.io.File
import java.io.FileInputStream

/**
 * Handles Android PackageInstaller session installation across Android 10 (API 29),
 * Android 12 (API 31/32), and Android 14 (API 34).
 *
 * - Device Owner mode: silent zero-tap install via PackageInstaller session.
 * - Standard mode: single user-approved session launch with explicit FLAG_MUTABLE PendingIntent
 *   on API 31+ pointing to non-exported [OtaInstallResultReceiver].
 */
object OtaPackageInstaller {

    fun isDeviceOwner(context: Context): Boolean {
        return try {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            dpm?.isDeviceOwnerApp(context.packageName) == true
        } catch (_: Throwable) {
            false
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return try {
            context.packageManager.canRequestPackageInstalls()
        } catch (_: Throwable) {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Explicit broadcast to pause DashBeat before updating it so audio stops cleanly.
     */
    fun pauseDashBeatIfNeeded(context: Context, packageName: String) {
        if (packageName == OtaConfig.DASHBEAT_PACKAGE) {
            DashBeatBridge.pause(context.applicationContext)
        }
    }

    fun installApkWithSession(
        context: Context,
        item: QueuedOtaItem,
        apkFile: File
    ): Result<Int> {
        val appContext = context.applicationContext
        val installer = appContext.packageManager.packageInstaller
        var session: PackageInstaller.Session? = null
        var sessionId = -1

        return try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(item.entry.packageName)
                if (apkFile.length() > 0L) {
                    setSize(apkFile.length())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                    } catch (_: Throwable) {
                        // Safe fallback on OEM ROMs
                    }
                }
            }

            sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)

            val buffer = ByteArray(64 * 1024)
            FileInputStream(apkFile).use { input ->
                session.openWrite("${item.entry.packageName}.apk", 0L, apkFile.length()).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    session.fsync(output)
                }
            }

            // Explicit intent to exported=false receiver; FLAG_MUTABLE required on API 31+
            // so system_server can attach EXTRA_STATUS, EXTRA_STATUS_MESSAGE, and EXTRA_INTENT.
            val callbackIntent = Intent(appContext, OtaInstallResultReceiver::class.java).apply {
                action = OtaConfig.ACTION_INSTALL_RESULT
                putExtra(EXTRA_TARGET_PACKAGE, item.entry.packageName)
                putExtra(EXTRA_TARGET_VERSION_CODE, item.entry.versionCode)
                putExtra(EXTRA_TARGET_DISPLAY_NAME, item.entry.displayName)
                putExtra(EXTRA_TARGET_VERSION_KEY, item.entry.versionKey)
            }

            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                sessionId,
                callbackIntent,
                pendingFlags
            )

            session.commit(pendingIntent.intentSender)
            session.close()
            session = null
            Result.success(sessionId)
        } catch (t: Throwable) {
            try {
                session?.abandon()
            } catch (_: Throwable) {
            }
            if (sessionId != -1) {
                try {
                    installer.abandonSession(sessionId)
                } catch (_: Throwable) {
                }
            }
            Result.failure(t)
        }
    }

    fun statusCodeName(status: Int): String {
        return when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> "STATUS_PENDING_USER_ACTION"
            PackageInstaller.STATUS_SUCCESS -> "STATUS_SUCCESS"
            PackageInstaller.STATUS_FAILURE -> "STATUS_FAILURE"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "STATUS_FAILURE_ABORTED"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "STATUS_FAILURE_BLOCKED"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "STATUS_FAILURE_CONFLICT"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "STATUS_FAILURE_INCOMPATIBLE"
            PackageInstaller.STATUS_FAILURE_INVALID -> "STATUS_FAILURE_INVALID"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "STATUS_FAILURE_STORAGE"
            else -> "STATUS_UNKNOWN_$status"
        }
    }

    const val EXTRA_TARGET_PACKAGE = "extra_target_package"
    const val EXTRA_TARGET_VERSION_CODE = "extra_target_version_code"
    const val EXTRA_TARGET_DISPLAY_NAME = "extra_target_display_name"
    const val EXTRA_TARGET_VERSION_KEY = "extra_target_version_key"
}
