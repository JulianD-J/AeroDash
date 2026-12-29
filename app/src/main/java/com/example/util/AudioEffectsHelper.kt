package com.example.util

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.util.Log
import com.example.model.EqPreset

/**
 * Lightweight Audio DSP helper attaching Android Equalizer & BassBoost to
 * DashBeat's audio_session_id or local MediaPlayer session.
 * Wrapped defensively for Chinese Android 10 head-unit audio HAL quirks.
 */
class AudioEffectsHelper {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var boundSessionId: Int = 0

    var isSupported: Boolean = false
        private set

    fun attachToSession(sessionId: Int, preset: EqPreset, bassStrength: Int): Boolean {
        if (sessionId <= 0) {
            release()
            isSupported = false
            return false
        }

        if (sessionId != boundSessionId) {
            release()
            boundSessionId = sessionId
            try {
                equalizer = Equalizer(0, sessionId).apply {
                    enabled = true
                }
                bassBoost = BassBoost(0, sessionId).apply {
                    enabled = bassStrength > 0
                }
                isSupported = true
            } catch (e: Throwable) {
                Log.w("AudioEffectsHelper", "DSP attach unavailable on audio session $sessionId: ${e.message}")
                release()
                isSupported = false
                return false
            }
        }

        applyPreset(preset)
        applyBassBoost(bassStrength)
        return isSupported
    }

    fun applyPreset(preset: EqPreset) {
        val eq = equalizer ?: return
        try {
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            for (i in 0 until bands) {
                val target = preset.bandsDb.getOrElse(i) { 0 }.toInt()
                val clamped = target.coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(i.toShort(), clamped)
            }
        } catch (e: Throwable) {
            Log.w("AudioEffectsHelper", "Preset apply error: ${e.message}")
        }
    }

    fun applyBassBoost(strength: Int) {
        val bb = bassBoost ?: return
        try {
            if (bb.strengthSupported) {
                val clamped = strength.coerceIn(0, 1000).toShort()
                bb.enabled = clamped > 0
                bb.setStrength(clamped)
            }
        } catch (e: Throwable) {
            Log.w("AudioEffectsHelper", "BassBoost apply error: ${e.message}")
        }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Throwable) {}
        try { bassBoost?.release() } catch (_: Throwable) {}
        equalizer = null
        bassBoost = null
        boundSessionId = 0
    }
}
