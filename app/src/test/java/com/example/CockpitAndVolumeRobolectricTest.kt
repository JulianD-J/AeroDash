package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.model.CockpitCardType
import com.example.viewmodel.DashboardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class CockpitAndVolumeRobolectricTest {

    @Test
    fun `volume slider, step buttons, and mute actually change AudioManager STREAM_MUSIC volume`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = Shadows.shadowOf(audioManager)
        shadowAudio.setStreamMaxVolume(15)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)

        val vm = DashboardViewModel(app)

        // Move volume slider to 80% -> round(0.8 * 15) = 12
        vm.setVolumeLevel(0.80f)
        assertEquals(12, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(12, vm.uiState.value.volumeStreamCurrent)
        assertFalse(vm.uiState.value.isMuted)

        // Step volume up by +1 -> 13
        vm.stepVolume(1)
        assertEquals(13, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))

        // Step volume down by -2 -> 11
        vm.stepVolume(-2)
        assertEquals(11, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))

        // Mute sets stream volume to 0
        vm.toggleMute()
        assertEquals(0, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertTrue(vm.uiState.value.isMuted)

        // Unmute restores non-zero volume
        vm.toggleMute()
        assertTrue(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0)
        assertFalse(vm.uiState.value.isMuted)
    }

    @Test
    fun `cockpit card deck enforces minimum 1 and maximum 3 active cards`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        // Default is 3 cards; adding a 4th must be ignored (max 3)
        assertEquals(3, vm.uiState.value.activeCards.size)
        vm.toggleCockpitCard(CockpitCardType.GNSS_COMPASS)
        assertEquals(3, vm.uiState.value.activeCards.size)
        assertFalse(CockpitCardType.GNSS_COMPASS in vm.uiState.value.activeCards)

        // Remove 2 cards down to 1
        vm.toggleCockpitCard(CockpitCardType.QUICK_DOCK)
        vm.toggleCockpitCard(CockpitCardType.MEDIA_HUB)
        assertEquals(listOf(CockpitCardType.SPEEDOMETER), vm.uiState.value.activeCards)

        // Trying to remove the last remaining card must keep min 1
        vm.toggleCockpitCard(CockpitCardType.SPEEDOMETER)
        assertEquals(1, vm.uiState.value.activeCards.size)
        assertEquals(CockpitCardType.SPEEDOMETER, vm.uiState.value.activeCards.first())

        // Add Compass & Garage up to 3, then reorder
        vm.toggleCockpitCard(CockpitCardType.GNSS_COMPASS)
        vm.toggleCockpitCard(CockpitCardType.SPARK_GT_GARAGE)
        assertEquals(
            listOf(CockpitCardType.SPEEDOMETER, CockpitCardType.GNSS_COMPASS, CockpitCardType.SPARK_GT_GARAGE),
            vm.uiState.value.activeCards
        )

        vm.moveCockpitCard(CockpitCardType.GNSS_COMPASS, -1)
        assertEquals(
            listOf(CockpitCardType.GNSS_COMPASS, CockpitCardType.SPEEDOMETER, CockpitCardType.SPARK_GT_GARAGE),
            vm.uiState.value.activeCards
        )
    }

    @Test
    fun `no NotificationListenerService is declared in manifest for Play Protect safety`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val listeners = app.packageManager.queryIntentServices(
            Intent("android.service.notification.NotificationListenerService"),
            0
        )
        val selfListeners = listeners.filter { it.serviceInfo.packageName == app.packageName }
        assertTrue(selfListeners.isEmpty())
    }
}
