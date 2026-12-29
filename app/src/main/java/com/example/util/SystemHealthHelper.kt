package com.example.util

import android.app.Activity
import android.app.ActivityManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import com.example.model.RamStats

/**
 * Head-unit RAM monitor, Android 10 (API 29) ROLE_HOME launcher helper,
 * and reliable Window-level brightness controller (no WRITE_SETTINGS needed).
 */
object SystemHealthHelper {

    fun queryRamStats(context: Context): RamStats {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        return try {
            am?.getMemoryInfo(memInfo)
            val totalMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
            val availMb = (memInfo.availMem / (1024L * 1024L)).coerceIn(0L, totalMb)
            val usedMb = (totalMb - availMb).coerceAtLeast(0L)
            val usedPct = ((usedMb * 100L) / totalMb).toInt().coerceIn(0, 100)

            val runtime = Runtime.getRuntime()
            val appMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)

            RamStats(
                totalRamMb = totalMb,
                availableRamMb = availMb,
                usedRamMb = usedMb,
                usedPercent = usedPct,
                appProcessMb = appMb,
                isLowMemory = memInfo.lowMemory
            )
        } catch (_: Throwable) {
            RamStats()
        }
    }

    fun isDefaultHomeLauncher(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return roleManager.isRoleHeld(RoleManager.ROLE_HOME)
                }
            }
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolved = context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == context.packageName
        } catch (_: Throwable) {
            false
        }
    }

    fun createSetHomeLauncherIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                }
            } catch (_: Throwable) {}
        }
        return Intent(Settings.ACTION_HOME_SETTINGS)
    }

    fun applyWindowBrightness(activity: Activity, brightness: Float) {
        try {
            val lp = activity.window.attributes
            // Chinese Android 10 head units often shut off the physical LCD backlight completely
            // when WindowManager screenBrightness is set below ~0.40f. Keep >= 0.50f when overriding,
            // or leave BRIGHTNESS_OVERRIDE_NONE (-1f) so the unit's hardware/ILL dimmer works safely.
            val clamped = if (brightness < 0f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                brightness.coerceIn(0.50f, 1.0f)
            }
            if (lp.screenBrightness != clamped) {
                lp.screenBrightness = clamped
                activity.window.attributes = lp
            }
        } catch (_: Throwable) {}
    }
}
