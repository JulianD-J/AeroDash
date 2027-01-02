package com.example.model

import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.util.PicoPlacaCity
import com.example.util.PicoPlacaStatus

enum class ThemeMode(val label: String) {
    LIGHT_GLASS("Day"),
    NEON_DARK("Night"),
    AUTO_TUNNEL("Auto Solar + Tunnel")
}

enum class AppLanguage(val code: String, val label: String) {
    SYSTEM("system", "Auto"),
    SPANISH("es", "Español"),
    ENGLISH("en", "English")
}

enum class VehicleSilhouette(
    val titleEn: String,
    val titleEs: String,
    val shortEn: String,
    val shortEs: String
) {
    SPORT_COUPE("Sport Coupe", "Cupé Sport", "COUPE", "CUPÉ"),
    HATCHBACK("City Hatchback", "Hatchback Urbano", "HATCH", "HATCH"),
    SEDAN("Executive Sedan", "Sedán Ejecutivo", "SEDAN", "SEDÁN"),
    SUV("Aero SUV", "SUV Aero", "SUV", "SUV"),
    PICKUP("Utility Pickup", "Pickup", "PICKUP", "PICKUP"),
    ELECTRIC_GT("Electric GT", "GT Eléctrico", "EV GT", "EV GT"),
    NONE_HORIZON("Minimal Horizon", "Horizonte Mínimo", "MINIMAL", "MÍNIMO");

    fun label(isEs: Boolean): String = if (isEs) titleEs else titleEn
    fun shortLabel(isEs: Boolean): String = if (isEs) shortEs else shortEn
}

enum class LicensePlateStyle(val labelEn: String, val labelEs: String) {
    CO_YELLOW("Yellow CO", "Amarilla CO"),
    CLASSIC_WHITE("Classic White", "Blanca Clásica"),
    DARK_NEON("Dark Neon", "Neón Oscura");

    fun label(isEs: Boolean): String = if (isEs) labelEs else labelEn
}

data class CarStyleConfig(
    val bodyColorArgb: Long = 0xFF1E293B,
    val glassTintArgb: Long = 0xFF00E5FF,
    val rimGlowArgb: Long = 0xFF00E5FF,
    val headlightColorArgb: Long = 0xFFE0F7FA,
    val hasSpoiler: Boolean = false,
    val hasRoofRack: Boolean = false,
    val licensePlateText: String = "",
    val licensePlateStyle: LicensePlateStyle = LicensePlateStyle.CO_YELLOW
)

val DEFAULT_FAVORITE_VOICE_COMMANDS: List<String> = listOf(
    "m_play",
    "m_next",
    "n_home",
    "n_gas",
    "i_pico"
)

enum class CockpitLayoutStyle(val title: String, val shortLabel: String) {
    STUDIO_ZEN("Studio Zen Hero", "ZEN HERO"),
    CLASSIC_DECK("Telemetry Deck", "TELEMETRY")
}

enum class DriveMoodMode(val label: String) {
    ECO("ECO"),
    CITY("CITY"),
    SPORT_GT("SPORT GT"),
    NIGHT_CRUISE("NIGHT")
}

enum class CockpitCardType(
    val title: String,
    val subtitle: String,
    val shortLabel: String
) {
    SPEEDOMETER(
        title = "Velocity & Spark GT",
        subtitle = "Speed ring, Spark GT emblem, limit alert & 0-60 timer",
        shortLabel = "Speed"
    ),
    MEDIA_HUB(
        title = "DashBeat Music Hub",
        subtitle = "Album art, cabin profile, spectrum & DashBeat controls",
        shortLabel = "DashBeat"
    ),
    QUICK_DOCK(
        title = "Quick Dock & Volume",
        subtitle = "Pinned car apps, GNSS lock & master audio slider",
        shortLabel = "Dock"
    ),
    SPARK_DYNAMICS(
        title = "Spark GT Dynamics",
        subtitle = "Real road incline, side roll & motion simulator (locks > 50 km/h)",
        shortLabel = "Dynamics"
    ),
    GNSS_COMPASS(
        title = "Compass & GNSS",
        subtitle = "Live rotating compass, altitude, SNR & satellite lock",
        shortLabel = "Compass"
    ),
    TRIP_COMPUTER(
        title = "Trip Computer",
        subtitle = "Distance, drive timer, average speed & peak velocity",
        shortLabel = "Trip"
    ),
    SPARK_GT_GARAGE(
        title = "Spark GT Garage",
        subtitle = "Vehicle showcase, 0-60/0-100 splits & instant style switch",
        shortLabel = "Garage"
    ),
    ZEN_CLOCK(
        title = "Zen Clock & Solar",
        subtitle = "Giant 12h clock, sunrise/sunset phase & anti-glare dimmer",
        shortLabel = "Clock"
    ),
    CABIN_AUDIO_DSP(
        title = "Cabin Audio DSP",
        subtitle = "DashBeat profile soundstage, EQ presets & bass boost",
        shortLabel = "Audio DSP"
    ),
    APP_LAUNCHPAD(
        title = "Drive Launchpad",
        subtitle = "Extra-large glove-friendly shortcut tiles for driving",
        shortLabel = "Apps"
    );

    companion object {
        val DEFAULT_DECK: List<CockpitCardType> = listOf(SPEEDOMETER, MEDIA_HUB, QUICK_DOCK)
        val DEFAULT_PAGES: List<List<CockpitCardType>> = listOf(
            listOf(SPEEDOMETER, MEDIA_HUB, QUICK_DOCK),
            listOf(SPARK_DYNAMICS, TRIP_COMPUTER, GNSS_COMPASS)
        )
    }
}

enum class AccentPreset(
    val title: String,
    val primaryColor: Color,
    val secondaryColor: Color,
    val tertiaryColor: Color,
    val surfaceTint: Color
) {
    DYNAMIC_ALBUM_ART(
        title = "Album Art Sync",
        primaryColor = Color(0xFF00E5FF),
        secondaryColor = Color(0xFFD0BCFF),
        tertiaryColor = Color(0xFFFF80AB),
        surfaceTint = Color(0xFF0A101A)
    ),
    DYNAMIC_WALLPAPER(
        title = "Wallpaper Auto",
        primaryColor = Color(0xFF29B6F6),
        secondaryColor = Color(0xFF80DEEA),
        tertiaryColor = Color(0xFF69F0AE),
        surfaceTint = Color(0xFF0B131E)
    ),
    CUSTOM_HSV(
        title = "Custom Wheel",
        primaryColor = Color(0xFF00E5FF),
        secondaryColor = Color(0xFF69F0AE),
        tertiaryColor = Color(0xFFFF80AB),
        surfaceTint = Color(0xFF0B111C)
    ),
    HYPER_CYAN(
        title = "Hyper Cyan",
        primaryColor = Color(0xFF00E5FF),
        secondaryColor = Color(0xFF7C4DFF),
        tertiaryColor = Color(0xFF18FFFF),
        surfaceTint = Color(0xFF081018)
    ),
    GT_CRIMSON(
        title = "Spark GT Red",
        primaryColor = Color(0xFFFF3D57),
        secondaryColor = Color(0xFFFF9100),
        tertiaryColor = Color(0xFFFF80AB),
        surfaceTint = Color(0xFF16090D)
    ),
    ACID_GREEN(
        title = "Track Acid",
        primaryColor = Color(0xFF00E676),
        secondaryColor = Color(0xFF00BFA5),
        tertiaryColor = Color(0xFFB9F6CA),
        surfaceTint = Color(0xFF07140E)
    ),
    SUNSET_AMBER(
        title = "Sunset Amber",
        primaryColor = Color(0xFFFFAB00),
        secondaryColor = Color(0xFFFF5252),
        tertiaryColor = Color(0xFFFFE57F),
        surfaceTint = Color(0xFF171007)
    ),
    VIOLET_PULSE(
        title = "Violet Pulse",
        primaryColor = Color(0xFFD500F9),
        secondaryColor = Color(0xFF00E5FF),
        tertiaryColor = Color(0xFFEA80FC),
        surfaceTint = Color(0xFF120819)
    ),
    ICE_SILVER(
        title = "Titanium Ice",
        primaryColor = Color(0xFFE2E8F0),
        secondaryColor = Color(0xFF38BDF8),
        tertiaryColor = Color(0xFF94A3B8),
        surfaceTint = Color(0xFF0F172A)
    )
}

enum class GaugeSkin(val title: String, val subtitle: String) {
    GT_NEON_ARC("GT Neon Arc", "Sweeping gradient + needle glow"),
    DUAL_TACH("Dual Tach", "Concentric sport cluster ring"),
    NIGHT_HUD("Night HUD", "Anti-glare precision highway view")
}

enum class GlassStyle(val title: String, val darkAlpha: Float, val lightAlpha: Float) {
    TRANSLUCENT("Aero Glass", 0.78f, 0.80f),
    SMOKED_DARK("Smoked Cockpit", 0.90f, 0.88f),
    HIGH_CONTRAST("Sunburst Contrast", 0.96f, 0.95f)
}

enum class EqPreset(val title: String, val bandsDb: List<Short>) {
    FLAT("Pure Flat", listOf(0, 0, 0, 0, 0)),
    DEEP_BASS("Deep Bass", listOf(450, 300, 0, 100, 200)),
    SPARK_CLUB("Spark GT Club", listOf(350, 200, -100, 250, 400)),
    VOCAL_CLEAR("Highway Vocal", listOf(-150, 100, 350, 300, 100))
}

enum class WallpaperTheme(
    val title: String,
    @DrawableRes val drawableResId: Int
) {
    SPARK_GT("Spark GT Hero", R.drawable.spark_gt),
    SYNTHWAVE_80S("Synthwave 80s", 0),
    CYBERPUNK("Neon Highway", R.drawable.wallpaper_cyberpunk_1792963365222),
    MOUNTAIN("Sunset Peak", R.drawable.wallpaper_mountain_1792963375912),
    CUSTOM_DEVICE("Device Photo", 0)
}

enum class MotionDirection(val label: String) {
    AUTO("AUTO"),
    FORWARD("DRIVE (FWD)"),
    REVERSE("REVERSE (BACK)")
}

data class VehicleAttitude(
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val longitudinalAccelMps2: Float = 0f,
    val lateralAccelMps2: Float = 0f,
    val rawPitchDegrees: Float = 0f,
    val rawRollDegrees: Float = 0f,
    val ambientLux: Float? = null,
    val hasMotionSensors: Boolean = false,
    val hasLiveSamples: Boolean = false,
    val sensorSourceLabel: String = "WAITING IMU",
    val hasLightSensor: Boolean = false
)

data class SolarSchedule(
    val sunriseTimeFormatted: String = "6:00 AM",
    val sunsetTimeFormatted: String = "6:00 PM",
    val isSolarNight: Boolean = false,
    val recommendedBrightness: Float = 0.85f,
    val usedGpsCoordinates: Boolean = false
)

data class RamStats(
    val totalRamMb: Long = 4096L,
    val availableRamMb: Long = 2048L,
    val usedRamMb: Long = 2048L,
    val usedPercent: Int = 50,
    val appProcessMb: Long = 64L,
    val isLowMemory: Boolean = false
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uriString: String? = null,
    val coverImageRes: String? = null
)

data class DashBeatState(
    val isConnected: Boolean = false,
    val isInstalled: Boolean = false,
    val sourcePackage: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val nextTitle: String? = null,
    val audioSessionId: Int = 0,
    val activeProfile: String? = null,
    val activeProfileSeat: String? = null,
    val volumeLevel: Float? = null,
    val lastUpdatedMs: Long = 0L
) {
    val hasTrack: Boolean
        get() = isConnected && title.isNotBlank()
}

data class LaunchTimerState(
    val isRunning: Boolean = false,
    val isArmed: Boolean = false,
    val elapsedMs: Long = 0L,
    val zeroToSixtySec: Float? = null,
    val zeroToHundredSec: Float? = null,
    val bestZeroToSixtySec: Float? = null,
    val statusLabel: String = "STOP TO ARM"
)

data class GpsStats(
    val satellitesCount: Int = 0,
    val satellitesUsedInFix: Int = 0,
    val snrAverage: Float = 0f,
    val isLocked: Boolean = false,
    val isSignalLost: Boolean = false,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val bearingDegrees: Float? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val lastFixTimestampMs: Long = 0L
) {
    val headingFormatted: String
        get() {
            if (isSignalLost || !isLocked || bearingDegrees == null) return "--"
            val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
            val index = (((bearingDegrees + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
            return "${dirs[index]} ${bearingDegrees.toInt()}°"
        }
}

data class InstalledApp(
    val name: String,
    val packageName: String,
    val category: String = "General Apps",
    val icon: Drawable? = null,
    val isPinnedToDock: Boolean = false,
    val isCustomAdded: Boolean = false,
    val isHidden: Boolean = false
)

data class DynamicGlassColors(
    val primaryAccent: Color = Color(0xFF00E5FF),
    val secondaryAccent: Color = Color(0xFF7C4DFF),
    val tertiaryAccent: Color = Color(0xFFFF80AB),
    val surfaceTint: Color = Color(0xF00A101A),
    val borderGlow: Color = Color(0x33FFFFFF)
)

data class DashboardState(
    val currentSpeedMps: Float = 0f,
    val maxSpeedKmh: Float = 0f,
    val tripDistanceMeters: Float = 0f,
    val tripStartTimeMs: Long = System.currentTimeMillis(),

    // Multi-Page Swipeable Cockpit Card Decks (Min 1, Max 3 cards per page, up to 3 pages)
    val cockpitPages: List<List<CockpitCardType>> = CockpitCardType.DEFAULT_PAGES,
    val currentPageIndex: Int = 0,
    val isCardSelectorOpen: Boolean = false,

    // Configurable Speed Limit Warning
    val speedLimitThresholdKmh: Int = 100, // 0 = Off
    val speedLimitAudioAlertEnabled: Boolean = true,
    val isSpeedLimitDialogOpen: Boolean = false,

    // 0-60 / 0-100 GPS Launch Timer
    val launchTimer: LaunchTimerState = LaunchTimerState(),

    // GPS, Solar Math, Auto-Brightness & Consolidated Dark Mode
    val gpsStats: GpsStats = GpsStats(),
    val isTunnelDetected: Boolean = false,
    val tunnelAutoDarkEnabled: Boolean = true,
    val solarSchedule: SolarSchedule = SolarSchedule(),
    val themeMode: ThemeMode = ThemeMode.AUTO_TUNNEL,
    val isNightDimmerActive: Boolean = false,
    val autoBrightnessEnabled: Boolean = false,
    val targetWindowBrightness: Float = -1f,

    // Head-Unit Ergonomics & Safety Settings
    val uiScaleFactor: Float = 1.0f,
    val gpsSmoothingEnabled: Boolean = true,
    val immersiveModeEnabled: Boolean = true,
    val smartDriverLockEnabled: Boolean = true,
    val passengerOverrideActive: Boolean = false,
    val isDefaultHomeLauncher: Boolean = false,
    val ramStats: RamStats = RamStats(),

    // Spark GT Live Dynamics Simulator (Hidden & Blocked > 50 km/h)
    val vehicleAttitude: VehicleAttitude = VehicleAttitude(),
    val dynamicsDirectionOverride: MotionDirection = MotionDirection.AUTO,

    // Cockpit Personalization & Material 3 Expressive Styles
    val accentPreset: AccentPreset = AccentPreset.DYNAMIC_ALBUM_ART,
    val customAccentArgb: Long = 0xFF00E5FF,
    val gaugeSkin: GaugeSkin = GaugeSkin.GT_NEON_ARC,
    val glassStyle: GlassStyle = GlassStyle.TRANSLUCENT,
    val isHudMirrored: Boolean = false,
    val activeWallpaper: WallpaperTheme = WallpaperTheme.SPARK_GT,
    val customWallpaperUri: String? = null,
    val dynamicGlassColors: DynamicGlassColors = DynamicGlassColors(),
    val isPersonalizeOpen: Boolean = false,

    // Audio Volume & Cabin Equalizer DSP
    val isMuted: Boolean = false,
    val volumeLevel: Float = 0.75f,
    val volumeStreamCurrent: Int = 0,
    val volumeStreamMax: Int = 15,
    val eqPreset: EqPreset = EqPreset.SPARK_CLUB,
    val bassBoostStrength: Int = 450,
    val isEqualizerSupported: Boolean = false,
    val isEqualizerOpen: Boolean = false,

    // DashBeat Exclusive Two-Way Integration
    val dashBeatState: DashBeatState = DashBeatState(),

    // Installed Car Apps, Hidden Filter & Ordered Dock
    val installedApps: List<InstalledApp> = emptyList(),
    val hiddenPackages: Set<String> = emptySet(),
    val showHiddenInSettings: Boolean = false,
    val pinnedDockApps: List<InstalledApp> = emptyList(),
    val isAppDrawerOpen: Boolean = false,
    val appSearchQuery: String = "",
    val customPackageInput: String = "",

    // 2026 Studio Zen + Split Horizon + Magic Earth + Premium Features
    val cockpitLayoutStyle: CockpitLayoutStyle = CockpitLayoutStyle.STUDIO_ZEN,
    val driveMoodMode: DriveMoodMode = DriveMoodMode.CITY,
    val isMagicEarthInstalled: Boolean = false,
    val homeDestinationQuery: String = "",
    val workDestinationQuery: String = "",
    val plateLastDigit: Int? = null,
    val picoPlacaEnabled: Boolean = true,
    val picoPlacaCity: PicoPlacaCity = PicoPlacaCity.BOGOTA,
    val picoPlacaStatus: PicoPlacaStatus = PicoPlacaStatus(),
    val speedAdaptiveVolumeEnabled: Boolean = false,
    val autoParkingPinLat: Double? = null,
    val autoParkingPinLon: Double? = null,
    val autoParkingPinTimeMs: Long = 0L,
    val tripSmoothnessScore: Int = 100,
    val parkWatchBumpCount: Int = 0,
    val lastParkBumpTimestampMs: Long = 0L,
    val isRaveCaveActive: Boolean = false,
    val isScreenCleanMode: Boolean = false,
    val showIgnitionGreeting: Boolean = true,

    // 2.1.0 Personalization: Spanish-first default, Spark GT Icons visibility, Car Silhouette, Smart Auto-Zen & Assistant toggle
    val appLanguage: AppLanguage = AppLanguage.SPANISH,
    val hideSparkGtIcons: Boolean = false,
    val vehicleSilhouette: VehicleSilhouette = VehicleSilhouette.SPORT_COUPE,
    val smartAutoZenEnabled: Boolean = false,
    val assistantEnabled: Boolean = true,

    // 2.2.0 Custom Car Styling, Plate, Startup Sequence, Idle Saver & Pinned Voice Chips
    val carStyle: CarStyleConfig = CarStyleConfig(),
    val startupAnimationEnabled: Boolean = true,
    val showStartupAnimation: Boolean = false,
    val idleSaverEnabled: Boolean = true,
    val idleSaverTimeoutMinutes: Int = 5,
    val isIdleSaverActive: Boolean = false,
    val favoriteVoiceCommandIds: List<String> = DEFAULT_FAVORITE_VOICE_COMMANDS
) {
    val activeCards: List<CockpitCardType>
        get() = cockpitPages.getOrNull(currentPageIndex)
            ?: cockpitPages.firstOrNull()
            ?: CockpitCardType.DEFAULT_DECK

    val isSynthwaveActive: Boolean
        get() = activeWallpaper == WallpaperTheme.SYNTHWAVE_80S

    val currentSpeedKmh: Int
        get() {
            if (gpsStats.isSignalLost || !gpsStats.isLocked) return 0
            val kmh = currentSpeedMps * 3.6f
            return if (kmh.isFinite()) kmh.coerceIn(0f, 350f).toInt() else 0
        }

    val maxSpeedKmhFormatted: Int
        get() = if (maxSpeedKmh.isFinite()) maxSpeedKmh.coerceIn(0f, 350f).toInt() else 0

    val isSpeedLimitExceeded: Boolean
        get() = gpsStats.isLocked && !gpsStats.isSignalLost && speedLimitThresholdKmh > 0 && currentSpeedKmh > speedLimitThresholdKmh

    /** Smart Driver-Side Lock: locks ONLY the left/driver-side config & editing when moving >= 15 km/h. */
    val isDriverSideLocked: Boolean
        get() = smartDriverLockEnabled && currentSpeedKmh >= 15 && !passengerOverrideActive

    /** Security Rule: Spark GT Dynamics Simulator MUST be hidden and blocked above 50 km/h. */
    val isDynamicsSecurityBlocked: Boolean
        get() = currentSpeedKmh > 50

    /** Security Rule: Parked-only Rave Cave light show strictly requires speed <= 3 km/h. */
    val isRaveCaveAllowed: Boolean
        get() = currentSpeedKmh <= 3

    val hasAutoParkingPin: Boolean
        get() = autoParkingPinLat != null && autoParkingPinLon != null

    val tripDistanceFormatted: String
        get() {
            val km = tripDistanceMeters / 1000f
            return String.format("%.1f km", km)
        }

    val averageTripSpeedKmh: Int
        get() {
            val elapsedHours = ((System.currentTimeMillis() - tripStartTimeMs).coerceAtLeast(1000L)) / 3_600_000.0
            val km = tripDistanceMeters / 1000.0
            return if (elapsedHours > 0.001) (km / elapsedHours).toInt().coerceIn(0, 300) else 0
        }

    val isDarkThemeActive: Boolean
        get() = when {
            isNightDimmerActive -> true
            driveMoodMode == DriveMoodMode.NIGHT_CRUISE -> true
            themeMode == ThemeMode.NEON_DARK -> true
            themeMode == ThemeMode.LIGHT_GLASS -> false
            else -> (tunnelAutoDarkEnabled && isTunnelDetected) || solarSchedule.isSolarNight
        }

    val themeStatusLabel: String
        get() = when {
            isNightDimmerActive -> "ANTI-GLARE"
            driveMoodMode == DriveMoodMode.NIGHT_CRUISE -> "CRUISE NIGHT"
            themeMode == ThemeMode.NEON_DARK -> "NIGHT"
            themeMode == ThemeMode.LIGHT_GLASS -> "DAY"
            tunnelAutoDarkEnabled && isTunnelDetected -> "TUNNEL"
            solarSchedule.isSolarNight -> "AUTO · NIGHT"
            else -> "AUTO · DAY"
        }

    val isDashBeatActive: Boolean
        get() = dashBeatState.hasTrack

    val effectivePlaying: Boolean
        get() = dashBeatState.isConnected && dashBeatState.isPlaying

    val effectiveTrack: Track?
        get() = if (dashBeatState.hasTrack) {
            Track(
                id = "dashbeat_${dashBeatState.title}",
                title = dashBeatState.title,
                artist = dashBeatState.artist.ifBlank { "DashBeat" },
                album = dashBeatState.album.ifBlank { "Cabin Audio" },
                durationMs = dashBeatState.durationMs
            )
        } else {
            null
        }

    val effectivePositionMs: Long
        get() = if (dashBeatState.hasTrack) dashBeatState.positionMs else 0L

    val activeAudioSessionId: Int
        get() = if (dashBeatState.isConnected && dashBeatState.audioSessionId > 0) {
            dashBeatState.audioSessionId
        } else {
            0
        }
}
