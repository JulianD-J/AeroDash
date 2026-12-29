package com.example.ota

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Receives explicit PackageInstaller.Session commit callbacks.
 * Registered with android:exported="false" so external apps cannot spoof install results.
 */
class OtaInstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != OtaConfig.ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val targetPackage = intent.getStringExtra(OtaPackageInstaller.EXTRA_TARGET_PACKAGE)
        val versionCode = intent.getLongExtra(OtaPackageInstaller.EXTRA_TARGET_VERSION_CODE, -1L)
        val displayName = intent.getStringExtra(OtaPackageInstaller.EXTRA_TARGET_DISPLAY_NAME)
            ?: targetPackage
            ?: "App"

        val confirmationIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }

        OtaUpdateManager.initialize(context.applicationContext)
        OtaUpdateManager.handleInstallResult(
            context = context.applicationContext,
            status = status,
            statusMessage = statusMessage,
            targetPackage = targetPackage,
            versionCode = versionCode,
            displayName = displayName,
            confirmationIntent = confirmationIntent
        )
    }
}

/**
 * Handles protected system package replacement broadcasts so AeroDash cleans cached APKs
 * and resumes any remaining OTA queue cleanly after self-update or companion updates.
 */
class OtaPackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        OtaUpdateManager.initialize(appContext)
        when (action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                OtaUpdateManager.onPackageReplaced(appContext, appContext.packageName, isSelf = true)
            }
            Intent.ACTION_PACKAGE_REPLACED -> {
                val replacedPkg = intent.data?.schemeSpecificPart ?: return
                if (replacedPkg == appContext.packageName) {
                    OtaUpdateManager.onPackageReplaced(appContext, replacedPkg, isSelf = true)
                } else {
                    OtaUpdateManager.onPackageReplaced(appContext, replacedPkg, isSelf = false)
                }
            }
        }
    }
}
