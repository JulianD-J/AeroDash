package com.example

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.service.DashBeatBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29]) // Verify Android 10 (API 29) head-unit compatibility
class DashBeatBridgeRobolectricTest {

    @Test
    fun `parses full DashBeat ACTION_MUSIC_STATE including active_profile and seat`() {
        val intent = Intent(DashBeatBridge.ACTION_MUSIC_STATE).apply {
            putExtra("source_package", DashBeatBridge.DASHBEAT_PACKAGE)
            putExtra("title", "Midnight Highway")
            putExtra("artist", "Kavinsky")
            putExtra("album", "OutRun")
            putExtra("is_playing", true)
            putExtra("position_ms", 42_000L)
            putExtra("duration_ms", 215_000L)
            putExtra("shuffle_enabled", true)
            putExtra("repeat_mode", 2)
            putExtra("next_title", "Nightcall")
            putExtra("audio_session_id", 7182)
            putExtra("active_profile", "Mom & Dad")
            putExtra("active_profile_seat", "Front Duo")
        }

        DashBeatBridge.onReceiveMusicStateIntent(intent)
        val state = DashBeatBridge.state.value

        assertTrue(state.isConnected)
        assertEquals("Midnight Highway", state.title)
        assertEquals("Kavinsky", state.artist)
        assertEquals("OutRun", state.album)
        assertTrue(state.isPlaying)
        assertEquals(42_000L, state.positionMs)
        assertEquals(215_000L, state.durationMs)
        assertTrue(state.shuffleEnabled)
        assertEquals(2, state.repeatMode)
        assertEquals("Nightcall", state.nextTitle)
        assertEquals(7182, state.audioSessionId)
        assertEquals("Mom & Dad", state.activeProfile)
        assertEquals("Front Duo", state.activeProfileSeat)
    }

    @Test
    fun `omits active_profile cleanly when DashBeat has no active profile`() {
        val intent = Intent(DashBeatBridge.ACTION_MUSIC_STATE).apply {
            putExtra("source_package", DashBeatBridge.DASHBEAT_PACKAGE)
            putExtra("title", "Roadtrip Anthem")
            putExtra("artist", "FM84")
            putExtra("album", "Atlas")
            putExtra("is_playing", false)
            putExtra("position_ms", 0L)
            putExtra("duration_ms", 180_000L)
            putExtra("shuffle_enabled", false)
            putExtra("repeat_mode", 0)
        }

        DashBeatBridge.onReceiveMusicStateIntent(intent)
        val state = DashBeatBridge.state.value

        assertFalse(state.isPlaying)
        assertNull(state.activeProfile)
        assertNull(state.activeProfileSeat)
        assertNull(state.nextTitle)
    }

    @Test
    fun `sends explicit ACTION_MUSIC_COMMAND broadcasts to DashBeat package`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = Shadows.shadowOf(app)

        DashBeatBridge.sendCommand(app, DashBeatBridge.CMD_SEEK_TO, seekPositionMs = 95_000L)

        val broadcast = shadowApp.broadcastIntents.last()
        assertEquals(DashBeatBridge.ACTION_MUSIC_COMMAND, broadcast.action)
        assertEquals(DashBeatBridge.DASHBEAT_PACKAGE, broadcast.`package`)
        assertEquals(DashBeatBridge.CMD_SEEK_TO, broadcast.getStringExtra("command"))
        assertEquals(95_000L, broadcast.getLongExtra("seek_position_ms", -1L))
    }
}
