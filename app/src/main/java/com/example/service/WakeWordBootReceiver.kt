package com.example.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.util.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Ensures WakeWordService revives automatically after cold boot or Android 10 head-unit
 * ignition ACC wake cycles whenever RECORD_AUDIO is granted and voice wake is enabled.
 * Guarded on Android 14+ (API 34+) where starting a microphone FGS from background is blocked;
 * on API 34+ MainActivity's ON_RESUME starts WakeWordService in the foreground instead.
 */
class WakeWordBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val relevant = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_USER_PRESENT ||
            action == Intent.ACTION_SCREEN_ON ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"

        if (!relevant) return

        // Android 14+ forbids starting FOREGROUND_SERVICE_TYPE_MICROPHONE from background receivers
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return

        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = PreferencesManager(context.applicationContext).preferencesFlow.first()
                if (prefs.assistantEnabled && prefs.voiceWakeEnabled) {
                    WakeWordService.startOrResume(context.applicationContext, prefs.voiceSensitivityThreshold)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
