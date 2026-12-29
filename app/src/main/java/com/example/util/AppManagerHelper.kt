package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppManagerHelper(private val context: Context) {

    suspend fun getInstalledLauncherApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val appMap = mutableMapOf<String, InstalledApp>()
        val packageManager = context.packageManager

        // Flag compatibility check for Android 11+ (API 30+)
        val matchFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PackageManager.MATCH_ALL
        } else {
            0
        }

        // Pass 1: Query all standard launcher activities
        try {
            val mainLauncherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = packageManager.queryIntentActivities(mainLauncherIntent, matchFlags)
            for (info in resolveInfos) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName) continue

                val appName = info.loadLabel(packageManager).toString()
                val icon = try { info.loadIcon(packageManager) } catch (_: Exception) { null }
                val category = categorizeApp(pkg, appName)

                appMap[pkg] = InstalledApp(
                    name = appName,
                    packageName = pkg,
                    category = category,
                    icon = icon,
                    isPinnedToDock = category == "Navigation" || category == "Media"
                )
            }
        } catch (e: Exception) {
            Log.e("AppManagerHelper", "Pass 1 launcher query error: ${e.message}")
        }

        // Pass 2: Query Leanback / Automotive / Info launcher categories
        try {
            val tvLauncherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            }
            val resolveInfosTv = packageManager.queryIntentActivities(tvLauncherIntent, matchFlags)
            for (info in resolveInfosTv) {
                val pkg = info.activityInfo.packageName
                if (pkg == context.packageName || appMap.containsKey(pkg)) continue

                val appName = info.loadLabel(packageManager).toString()
                val icon = try { info.loadIcon(packageManager) } catch (_: Exception) { null }
                val category = categorizeApp(pkg, appName)

                appMap[pkg] = InstalledApp(
                    name = appName,
                    packageName = pkg,
                    category = category,
                    icon = icon,
                    isPinnedToDock = category == "Navigation" || category == "Media"
                )
            }
        } catch (e: Exception) {
            Log.e("AppManagerHelper", "Pass 2 query error: ${e.message}")
        }

        // Pass 3: Deep Package Scan (Finds pre-installed vendor car apps, Radio, Bluetooth, Equalizer)
        try {
            val installedApplications = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
            for (appInfo in installedApplications) {
                val pkg = appInfo.packageName
                if (pkg == context.packageName || appMap.containsKey(pkg)) continue

                val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    val appName = appInfo.loadLabel(packageManager).toString()
                    val icon = try { appInfo.loadIcon(packageManager) } catch (_: Exception) { null }
                    val category = categorizeApp(pkg, appName)

                    appMap[pkg] = InstalledApp(
                        name = appName,
                        packageName = pkg,
                        category = category,
                        icon = icon,
                        isPinnedToDock = category == "Navigation" || category == "Media"
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("AppManagerHelper", "Pass 3 deep package scan error: ${e.message}")
        }

        // Fallback for restricted emulators if no apps returned
        if (appMap.isEmpty()) {
            getFallbackSystemApps().forEach { app -> appMap[app.packageName] = app }
        }

        appMap.values.sortedBy { it.name.lowercase() }
    }

    private fun categorizeApp(packageName: String, appName: String): String {
        val name = appName.lowercase()
        val pkg = packageName.lowercase()

        return when {
            pkg == "com.aistudio.dashbeat.krmvpx" || name.contains("dashbeat") -> "Media"
            pkg.contains("map") || pkg.contains("waze") || pkg.contains("nav") || name.contains("maps") || name.contains("navigation") || name.contains("gps") -> "Navigation"
            pkg.contains("music") || pkg.contains("spotify") || pkg.contains("audio") || pkg.contains("radio") || name.contains("music") || name.contains("radio") || name.contains("media") || name.contains("fm") -> "Media"
            pkg.contains("setting") || pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("camera") || pkg.contains("file") || name.contains("settings") || name.contains("browser") || name.contains("system") -> "System & Tools"
            else -> "General Apps"
        }
    }

    fun resolveCustomApp(packageName: String, isPinned: Boolean = true): InstalledApp {
        val trimmed = packageName.trim()
        val pm = context.packageManager
        val launchIntent = try { pm.getLaunchIntentForPackage(trimmed) } catch (_: Throwable) { null }
        val appName = if (launchIntent != null) {
            try {
                val info = pm.getApplicationInfo(trimmed, 0)
                pm.getApplicationLabel(info).toString()
            } catch (_: Exception) {
                trimmed.split(".").lastOrNull()?.replaceFirstChar { it.uppercase() } ?: trimmed
            }
        } else {
            trimmed.split(".").lastOrNull()?.replaceFirstChar { it.uppercase() } ?: trimmed
        }
        val icon = if (launchIntent != null) {
            try { pm.getApplicationIcon(trimmed) } catch (_: Exception) { null }
        } else null

        return InstalledApp(
            name = appName,
            packageName = trimmed,
            category = "Custom Apps",
            icon = icon,
            isPinnedToDock = isPinned,
            isCustomAdded = true
        )
    }

    private fun getFallbackSystemApps(): List<InstalledApp> {
        return listOf(
            InstalledApp("DashBeat", "com.aistudio.dashbeat.krmvpx", "Media", isPinnedToDock = true),
            InstalledApp("Magic Earth", MagicEarthHelper.MAGIC_EARTH_PACKAGE, "Navigation", isPinnedToDock = true),
            InstalledApp("Google Maps", "com.google.android.apps.maps", "Navigation", isPinnedToDock = true),
            InstalledApp("Waze GPS", "com.waze", "Navigation", isPinnedToDock = true),
            InstalledApp("Spotify", "com.spotify.music", "Media", isPinnedToDock = true),
            InstalledApp("YouTube Music", "com.google.android.apps.youtube.music", "Media", isPinnedToDock = true),
            InstalledApp("Car Radio", "com.android.fmradio", "Media", isPinnedToDock = true),
            InstalledApp("Settings", "com.android.settings", "System & Tools", isPinnedToDock = true),
            InstalledApp("Phone", "com.android.dialer", "System & Tools", isPinnedToDock = true),
            InstalledApp("Chrome", "com.android.chrome", "System & Tools"),
            InstalledApp("Files", "com.android.documentsui", "System & Tools"),
            InstalledApp("Calculator", "com.android.calculator2", "General Apps")
        )
    }

    fun launchApp(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e("AppManagerHelper", "Could not launch package $packageName: ${e.message}")
            false
        }
    }
}
