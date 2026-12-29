package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Manifest-registered receiver for DashBeat music state & voice command result broadcasts
 * so updates arriving while AeroDash is temporarily backgrounded are captured immediately.
 */
class DashBeatStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (DashBeatBridge.isDynamicReceiverActive) return
        when (intent?.action) {
            DashBeatBridge.ACTION_MUSIC_STATE -> DashBeatBridge.onReceiveMusicStateIntent(intent)
            DashBeatBridge.ACTION_MUSIC_COMMAND_RESULT -> DashBeatBridge.onReceiveCommandResultIntent(intent)
        }
    }
}
