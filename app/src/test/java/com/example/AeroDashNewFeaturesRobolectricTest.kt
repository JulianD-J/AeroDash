package com.example

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.model.CockpitCardType
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.DriveMoodMode
import com.example.model.GpsStats
import com.example.model.InstalledApp
import com.example.model.ThemeMode
import com.example.util.ColombianPicoPlacaHelper
import com.example.util.MagicEarthHelper
import com.example.util.PicoPlacaCity
import com.example.util.SolarTimeHelper
import com.example.util.SystemHealthHelper
import com.example.viewmodel.DashboardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class AeroDashNewFeaturesRobolectricTest {

    @Test
    fun `NOAA solar helper identifies daylight vs night and tunnel auto brightness`() {
        val tz = TimeZone.getTimeZone("America/Bogota")
        val noonCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JUNE, 21, 12, 0, 0)
        }
        val midnightCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JUNE, 21, 23, 30, 0)
        }

        val daySchedule = SolarTimeHelper.calculateSolarSchedule(
            calendar = noonCal,
            latitude = 4.7110,
            longitude = -74.0721,
            isTunnelDetected = false
        )
        assertTrue(daySchedule.usedGpsCoordinates)
        assertFalse(daySchedule.isSolarNight)
        assertTrue(daySchedule.recommendedBrightness > 0.7f)

        val tunnelSchedule = SolarTimeHelper.calculateSolarSchedule(
            calendar = noonCal,
            latitude = 4.7110,
            longitude = -74.0721,
            isTunnelDetected = true
        )
        assertTrue(tunnelSchedule.recommendedBrightness in 0.50f..0.60f)
        assertTrue(tunnelSchedule.recommendedBrightness < daySchedule.recommendedBrightness)

        val nightSchedule = SolarTimeHelper.calculateSolarSchedule(
            calendar = midnightCal,
            latitude = 4.7110,
            longitude = -74.0721,
            isTunnelDetected = false
        )
        assertTrue(nightSchedule.isSolarNight)
        assertTrue(nightSchedule.recommendedBrightness in 0.50f..0.60f)
        assertTrue(nightSchedule.recommendedBrightness < daySchedule.recommendedBrightness)
    }

    @Test
    fun `Spark GT Dynamics simulator blocks above 50 kmh and unlocks under 50 kmh`() {
        val lockedGps = GpsStats(isLocked = true, isSignalLost = false, satellitesCount = 12, satellitesUsedInFix = 9)

        val at48Kmh = DashboardState(
            currentSpeedMps = 48f / 3.6f,
            gpsStats = lockedGps
        )
        assertFalse(at48Kmh.isDynamicsSecurityBlocked)

        val at54Kmh = DashboardState(
            currentSpeedMps = 54f / 3.6f,
            gpsStats = lockedGps
        )
        assertTrue(at54Kmh.isDynamicsSecurityBlocked)
    }

    @Test
    fun `smart driver lock engages at 15 kmh and passenger override unlocks cleanly`() {
        val lockedGps = GpsStats(isLocked = true, isSignalLost = false)
        val slow = DashboardState(currentSpeedMps = 10f / 3.6f, gpsStats = lockedGps, smartDriverLockEnabled = true)
        assertFalse(slow.isDriverSideLocked)

        val driving = DashboardState(currentSpeedMps = 25f / 3.6f, gpsStats = lockedGps, smartDriverLockEnabled = true)
        assertTrue(driving.isDriverSideLocked)

        val overridden = driving.copy(passengerOverrideActive = true)
        assertFalse(overridden.isDriverSideLocked)
    }

    @Test
    fun `multi-page cockpit decks, DPI scaling clamping, RAM health, and consolidated ThemeMode work cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        // Default has 2 pages, max is 3 pages, min is 1 page
        assertEquals(2, vm.uiState.value.cockpitPages.size)
        vm.addCockpitPage()
        assertEquals(3, vm.uiState.value.cockpitPages.size)
        vm.addCockpitPage() // blocked > 3
        assertEquals(3, vm.uiState.value.cockpitPages.size)

        vm.removeCockpitPage(2)
        assertEquals(2, vm.uiState.value.cockpitPages.size)

        // DPI Scale clamping
        vm.setUiScaleFactor(2.5f)
        assertEquals(1.30f, vm.uiState.value.uiScaleFactor, 0.001f)
        vm.setUiScaleFactor(0.4f)
        assertEquals(0.80f, vm.uiState.value.uiScaleFactor, 0.001f)

        // Theme cycle
        assertEquals(ThemeMode.AUTO_TUNNEL, vm.uiState.value.themeMode)
        vm.cycleThemeMode()
        assertEquals(ThemeMode.LIGHT_GLASS, vm.uiState.value.themeMode)
        vm.cycleThemeMode()
        assertEquals(ThemeMode.NEON_DARK, vm.uiState.value.themeMode)

        // RAM health query
        val ram = SystemHealthHelper.queryRamStats(app)
        assertTrue(ram.totalRamMb >= 512L)
        assertTrue(ram.usedPercent in 0..100)
    }

    @Test
    fun `volume throttling flush guarantees final AudioManager step is applied`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val audioManager = app.getSystemService(Application.AUDIO_SERVICE) as AudioManager
        Shadows.shadowOf(audioManager).setStreamMaxVolume(15)

        val vm = DashboardViewModel(app)
        vm.setVolumeLevel(0.20f)
        vm.setVolumeLevel(0.60f)
        vm.setVolumeLevel(0.80f)
        vm.flushVolumeLevel()

        assertEquals(12, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
    }

    @Test
    fun `app hiding removes app from pinned dock and movePinnedApp reorders dock`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        vm.addCustomAppByPackageId("com.example.first")
        vm.addCustomAppByPackageId("com.example.second")
        val dockBefore = vm.uiState.value.pinnedDockApps.map { it.packageName }
        assertTrue("com.example.first" in dockBefore)
        assertTrue("com.example.second" in dockBefore)

        vm.movePinnedApp("com.example.second", -1)
        val dockMoved = vm.uiState.value.pinnedDockApps.map { it.packageName }
        val idxFirst = dockMoved.indexOf("com.example.first")
        val idxSecond = dockMoved.indexOf("com.example.second")
        assertTrue(idxSecond < idxFirst)

        vm.toggleHideApp("com.example.first")
        val dockAfterHide = vm.uiState.value.pinnedDockApps.map { it.packageName }
        assertFalse("com.example.first" in dockAfterHide)
    }

    @Test
    fun `MagicEarthHelper builds valid geo URIs and intents`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val coordUri = MagicEarthHelper.buildGeoUri("Casa", lat = 4.651, lon = -74.062, label = "Casa")
        assertTrue(coordUri.toString().startsWith("geo:4.651,-74.062"))

        val searchUri = MagicEarthHelper.buildGeoUri("gasolinera")
        assertEquals("geo:0,0?q=gasolinera", searchUri.toString())

        val navIntent = MagicEarthHelper.buildNavigationIntent(app, "Universidad")
        assertEquals(android.content.Intent.ACTION_VIEW, navIntent.action)
        assertEquals("geo:0,0?q=Universidad", navIntent.data.toString())
    }

    @Test
    fun `ColombianPicoPlacaHelper enforces Bogota parity on weekdays and allows weekends free`() {
        // 2026-11-20 is Friday (even day = 20). Bogota even day restricts 1..5, allows 6..0.
        val fridayEven = Calendar.getInstance(TimeZone.getTimeZone("America/Bogota")).apply {
            set(2026, Calendar.NOVEMBER, 20, 9, 0, 0)
        }
        val restricted = ColombianPicoPlacaHelper.evaluate(3, enabled = true, city = PicoPlacaCity.BOGOTA, calendar = fridayEven)
        assertTrue(restricted.isRestrictedToday)
        assertTrue(restricted.badgeText.contains("PICO Y PLACA"))

        val freeHigh = ColombianPicoPlacaHelper.evaluate(8, enabled = true, city = PicoPlacaCity.BOGOTA, calendar = fridayEven)
        assertFalse(freeHigh.isRestrictedToday)
        assertTrue(freeHigh.badgeText.contains("CIRCULA"))

        // 2026-11-21 is Saturday -> weekend free!
        val saturday = Calendar.getInstance(TimeZone.getTimeZone("America/Bogota")).apply {
            set(2026, Calendar.NOVEMBER, 21, 10, 0, 0)
        }
        val weekend = ColombianPicoPlacaHelper.evaluate(3, enabled = true, city = PicoPlacaCity.BOGOTA, calendar = saturday)
        assertFalse(weekend.isRestrictedToday)
        assertTrue(weekend.isWeekendFree)
    }

    @Test
    fun `Studio Zen layout switch, Night Cruise Drive Mood, and Parked-only Rave Cave enforce safety`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = DashboardViewModel(app)

        assertEquals(CockpitLayoutStyle.STUDIO_ZEN, vm.uiState.value.cockpitLayoutStyle)
        vm.setCockpitLayoutStyle(CockpitLayoutStyle.CLASSIC_DECK)
        assertEquals(CockpitLayoutStyle.CLASSIC_DECK, vm.uiState.value.cockpitLayoutStyle)

        vm.setDriveMoodMode(DriveMoodMode.NIGHT_CRUISE)
        assertEquals(DriveMoodMode.NIGHT_CRUISE, vm.uiState.value.driveMoodMode)
        assertTrue(vm.uiState.value.isDarkThemeActive)

        // When parked (0 km/h) Rave Cave activates; when > 3 km/h it stays blocked
        vm.toggleRaveCave(true)
        assertTrue(vm.uiState.value.isRaveCaveActive)

        val movingState = DashboardState(
            currentSpeedMps = 18f / 3.6f,
            gpsStats = GpsStats(isLocked = true, isSignalLost = false)
        )
        assertFalse(movingState.isRaveCaveAllowed)
    }
}
