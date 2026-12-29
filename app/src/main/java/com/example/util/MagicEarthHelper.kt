package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

enum class NavPresetKind {
    HOME,
    WORK,
    PARKING_PIN,
    GAS_STATION,
    PARKING_LOT,
    COFFEE,
    FREE_QUERY,
    OPEN_MAPS
}

/**
 * Offline-first navigation helper tailored for Magic Earth (`com.generalmagic.android.gez`).
 * Falls back gracefully to any installed geo: handler if Magic Earth is absent (e.g., emulator).
 */
object MagicEarthHelper {

    const val MAGIC_EARTH_PACKAGE = "com.generalmagic.android.gez"
    private const val TAG = "MagicEarthHelper"

    fun isMagicEarthInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getLaunchIntentForPackage(MAGIC_EARTH_PACKAGE) != null
        } catch (_: Throwable) {
            false
        }
    }

    fun launchMagicEarth(context: Context): Boolean {
        val pm = context.packageManager
        val launchIntent = try {
            pm.getLaunchIntentForPackage(MAGIC_EARTH_PACKAGE)
        } catch (_: Throwable) {
            null
        }
        if (launchIntent != null) {
            return try {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                true
            } catch (e: Throwable) {
                Log.w(TAG, "Failed launching Magic Earth: ${e.message}")
                false
            }
        }
        return openGeoIntent(context, buildGeoUri(query = "", lat = null, lon = null, label = null))
    }

    fun buildGeoUri(
        query: String,
        lat: Double? = null,
        lon: Double? = null,
        label: String? = null
    ): Uri {
        val cleanQuery = query.trim()
        return when {
            lat != null && lon != null -> {
                val safeLabel = (label?.takeIf { it.isNotBlank() } ?: cleanQuery.ifBlank { "Spark GT" })
                Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(safeLabel)})")
            }
            cleanQuery.isNotBlank() -> {
                Uri.parse("geo:0,0?q=${Uri.encode(cleanQuery)}")
            }
            else -> Uri.parse("geo:0,0")
        }
    }

    fun buildNavigationIntent(
        context: Context,
        query: String,
        lat: Double? = null,
        lon: Double? = null,
        label: String? = null
    ): Intent {
        val uri = buildGeoUri(query = query, lat = lat, lon = lon, label = label)
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isMagicEarthInstalled(context)) {
                setPackage(MAGIC_EARTH_PACKAGE)
            }
        }
    }

    fun navigateToDestination(
        context: Context,
        query: String,
        lat: Double? = null,
        lon: Double? = null,
        label: String? = null
    ): Boolean {
        val targeted = buildNavigationIntent(context, query, lat, lon, label)
        if (openGeoIntent(context, targeted)) return true

        // Fallback without package pin in case geo handler differs
        val generic = Intent(Intent.ACTION_VIEW, buildGeoUri(query, lat, lon, label)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return openGeoIntent(context, generic)
    }

    private fun openGeoIntent(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isMagicEarthInstalled(context)) {
                setPackage(MAGIC_EARTH_PACKAGE)
            }
        }
        return openGeoIntent(context, intent)
    }

    private fun openGeoIntent(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (e: Throwable) {
            Log.w(TAG, "No activity handled geo URI ${intent.data}: ${e.message}")
            false
        }
    }
}
