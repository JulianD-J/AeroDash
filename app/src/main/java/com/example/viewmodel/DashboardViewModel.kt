package com.example.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.Coil
import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.CarStyleConfig
import com.example.model.CockpitCardType
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.DEFAULT_FAVORITE_VOICE_COMMANDS
import com.example.model.DriveMoodMode
import com.example.model.DynamicGlassColors
import com.example.model.EqPreset
import com.example.model.GaugeSkin
import com.example.model.GlassStyle
import com.example.model.InstalledApp
import com.example.model.LaunchTimerState
import com.example.model.LicensePlateStyle
import com.example.model.MotionDirection
import com.example.model.ThemeMode
import com.example.model.VehicleSilhouette
import com.example.model.VoiceLocaleMode
import com.example.model.WallpaperTheme
import com.example.ota.OtaUiState
import com.example.ota.OtaUpdateManager
import com.example.service.DashBeatBridge
import com.example.service.WakeWordService
import com.example.util.AppManagerHelper
import com.example.util.AudioEffectsHelper
import com.example.util.ColombianPicoPlacaHelper
import com.example.util.ColorExtractorHelper
import com.example.util.LocationManagerHelper
import com.example.util.MagicEarthHelper
import com.example.util.NavPresetKind
import com.example.util.PicoPlacaCity
import com.example.util.PreferencesManager
import com.example.util.SavedCockpitPreferences
import com.example.util.SolarTimeHelper
import com.example.util.SystemHealthHelper
import com.example.util.VehicleSensorsHelper
import com.example.voice.CockpitUiActionType
import com.example.voice.ParsedVoiceCommand
import com.example.voice.StatusQueryType
import com.example.voice.SystemShortcutKind
import com.example.voice.ToggleSettingKey
import com.example.voice.VoiceAssistantBus
import com.example.voice.VoiceCommandHandler
import com.example.voice.VoiceCommandParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val locationManagerHelper = LocationManagerHelper(application)
    private val appManagerHelper = AppManagerHelper(application)
    private val preferencesManager = PreferencesManager(application)
    private val audioEffectsHelper = AudioEffectsHelper()
    private val vehicleSensorsHelper = VehicleSensorsHelper(application)

    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var toneGenerator: ToneGenerator? = null
    private var lastAudioAlertTime = 0L
    private var launchStartTimeMs = 0L
    private var lastNonZeroVolume = 0.75f
    private var volumeReceiver: BroadcastReceiver? = null
    private var dockOrderList: List<String> = emptyList()

    // Volume throttling state (prevents AudioManager Binder spam while dragging Slider)
    private var lastVolumeWriteTimeMs = 0L
    private var lastAppliedVolumeStep = -1

    // 2026 Driving Intelligence trackers
    private val appCreatedTimeMs = System.currentTimeMillis()
    private var wasDrivingFastForPin = false
    private var stationaryPinCandidateSinceMs = 0L
    private var speedAutoVolBoostApplied = false
    private var lastParkWatchBumpMs = 0L
    private var smoothnessEvents = 0
    private var smoothnessSamples = 0
    private var stoppedZeroSinceMs = System.currentTimeMillis()
    private var gpsLostSinceMs = 0L
    @Volatile
    private var lastUserInteractionMs = System.currentTimeMillis()
    private var hasShownInitialStartupAnim = false

    private val _uiState = MutableStateFlow(DashboardState())
    val uiState: StateFlow<DashboardState> = _uiState.asStateFlow()

    private val _visualizerSpectrum = MutableStateFlow(List(14) { 0.14f })
    val visualizerSpectrum: StateFlow<List<Float>> = _visualizerSpectrum.asStateFlow()

    val dashBeatAlbumArt: StateFlow<Bitmap?> = DashBeatBridge.albumArtBitmap
    val voiceUiState = VoiceAssistantBus.uiState
    val otaUiState: StateFlow<OtaUiState> = OtaUpdateManager.uiState

    init {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 80)
        } catch (_: Exception) {}

        syncSystemVolume()
        registerVolumeObserver(application)
        refreshSystemHealth()

        // 1. Register DashBeat exclusive two-way bridge, OTA updater, Vehicle Sensors & Voice Handler
        DashBeatBridge.register(application)
        OtaUpdateManager.initialize(application)
        vehicleSensorsHelper.start()
        VoiceCommandHandler.init(
            context = application,
            onVolumeCommand = { voiceVolCmd -> applyVoiceVolumeCommand(voiceVolCmd) },
            onCockpitAction = { cockpitCmd -> handleVoiceCockpitAction(cockpitCmd) }
        )

        // 2. Hydrate persisted cockpit personalization, multi-page deck, calibration & apps
        // Note: WakeWordService is intentionally NOT started from ViewModel.init; it starts from
        // DashboardScreen ON_RESUME when RECORD_AUDIO is granted (Android 14-16 FGS safety).
        viewModelScope.launch {
            val saved = preferencesManager.preferencesFlow.first()
            applySavedPreferences(saved)
            loadInstalledAppsWithSavedDock(saved)
            refreshDynamicColors()
            recomputeSolarAndBrightness()
        }

        // Auto-dismiss subtle Ignition Greeting ceremony after ~5 seconds
        viewModelScope.launch {
            delay(5_200L)
            _uiState.update { it.copy(showIgnitionGreeting = false) }
        }

        // 3. Collect Vehicle Attitude, Smoothness Score & Park Watch Bump Guard
        viewModelScope.launch {
            vehicleSensorsHelper.attitude.collect { attitude ->
                val now = System.currentTimeMillis()
                val curState = uiState.value
                val speedKmh = curState.currentSpeedKmh

                var updatedSmoothness = curState.tripSmoothnessScore
                if (attitude.hasLiveSamples && speedKmh >= 8) {
                    smoothnessSamples++
                    val harsh = abs(attitude.longitudinalAccelMps2) > 3.2f || abs(attitude.lateralAccelMps2) > 3.5f
                    if (harsh) smoothnessEvents++
                    val ratio = if (smoothnessSamples > 0) smoothnessEvents.toFloat() / smoothnessSamples else 0f
                    updatedSmoothness = (100f - ratio * 85f).roundToInt().coerceIn(55, 100)
                }

                var updatedBumpCount = curState.parkWatchBumpCount
                var updatedBumpTs = curState.lastParkBumpTimestampMs
                val shockMag = sqrt(
                    attitude.longitudinalAccelMps2 * attitude.longitudinalAccelMps2 +
                        attitude.lateralAccelMps2 * attitude.lateralAccelMps2
                )
                val warmUpDone = (now - appCreatedTimeMs) > 6_000L
                val isParked = !curState.gpsStats.isLocked || speedKmh <= 1
                if (warmUpDone && isParked && attitude.hasLiveSamples && shockMag > 4.2f && (now - lastParkWatchBumpMs > 8_000L)) {
                    lastParkWatchBumpMs = now
                    updatedBumpCount += 1
                    updatedBumpTs = now
                }

                _uiState.update {
                    it.copy(
                        vehicleAttitude = attitude,
                        tripSmoothnessScore = updatedSmoothness,
                        parkWatchBumpCount = updatedBumpCount,
                        lastParkBumpTimestampMs = updatedBumpTs
                    )
                }
            }
        }

        // 4. Start GPS updates & collect telemetry
        startGpsTracking()
        viewModelScope.launch {
            locationManagerHelper.gpsStats.collect { stats ->
                _uiState.update { state ->
                    val updatedTimer = if (stats.isSignalLost && state.launchTimer.isRunning) {
                        state.launchTimer.copy(isRunning = false, statusLabel = "GPS LOST")
                    } else state.launchTimer
                    state.copy(gpsStats = stats, launchTimer = updatedTimer)
                }
                recomputeSolarAndBrightness()
            }
        }

        // 5. Periodic Solar Sunrise/Sunset + Pico y Placa + Auto-Brightness + RAM health ticker (15s)
        viewModelScope.launch {
            while (isActive) {
                recomputeSolarAndBrightness()
                recomputePicoPlaca()
                if (uiState.value.isPersonalizeOpen) {
                    refreshSystemHealth()
                }
                delay(15_000L)
            }
        }

        // 5b. Smart Auto-Zen Mode watcher (> 60s at 0 km/h OR no GPS signal -> Zen, else Normal/Tabbed)
        //     + Smart Idle Screen Saver watcher when parked & untouched
        viewModelScope.launch {
            while (isActive) {
                evaluateSmartAutoZen()
                evaluateIdleScreenSaver()
                delay(2_000L)
            }
        }

        // 6. Collect DashBeat real-time music state + cabin profile + audio_session_id
        viewModelScope.launch {
            DashBeatBridge.state.collect { dbState ->
                _uiState.update { it.copy(dashBeatState = dbState) }
                if (dbState.audioSessionId > 0) {
                    val supported = audioEffectsHelper.attachToSession(
                        sessionId = dbState.audioSessionId,
                        preset = uiState.value.eqPreset,
                        bassStrength = uiState.value.bassBoostStrength
                    )
                    _uiState.update { it.copy(isEqualizerSupported = supported) }
                }
            }
        }

        // 7. Lightweight spectrum bar animation tied strictly to DashBeat playback state
        viewModelScope.launch {
            while (isActive) {
                if (uiState.value.effectivePlaying) {
                    _visualizerSpectrum.value = List(14) {
                        (0.22f + Math.random().toFloat() * 0.78f)
                    }
                    delay(140L)
                } else {
                    if (_visualizerSpectrum.value.any { it > 0.16f }) {
                        _visualizerSpectrum.value = List(14) { 0.14f }
                    }
                    delay(350L)
                }
            }
        }

        // 8. Refresh palette when DashBeat album art arrives (in Album Art Sync mode)
        viewModelScope.launch {
            DashBeatBridge.albumArtBitmap.collect { bmp ->
                if (uiState.value.accentPreset == AccentPreset.DYNAMIC_ALBUM_ART) {
                    if (bmp != null) {
                        val colors = ColorExtractorHelper.extractColorsFromBitmap(bmp)
                        _uiState.update { it.copy(dynamicGlassColors = colors) }
                    } else {
                        refreshDynamicColors()
                    }
                }
            }
        }
    }

    private fun registerVolumeObserver(context: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                        syncSystemVolume()
                    }
                }
            }
        }
        try {
            ContextCompat.registerReceiver(
                context.applicationContext,
                receiver,
                IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            volumeReceiver = receiver
        } catch (_: Throwable) {}
    }

    private fun applySavedPreferences(saved: SavedCockpitPreferences) {
        locationManagerHelper.isSmoothingEnabled = saved.gpsSmoothingEnabled
        vehicleSensorsHelper.setCalibrationOffsets(saved.pitchCalibrationDeg, saved.rollCalibrationDeg)
        dockOrderList = saved.dockOrder
        val magicInstalled = MagicEarthHelper.isMagicEarthInstalled(getApplication())
        val picoStatus = ColombianPicoPlacaHelper.evaluate(
            plateLastDigit = saved.plateLastDigit,
            enabled = saved.picoPlacaEnabled,
            city = saved.picoPlacaCity
        )

        _uiState.update {
            it.copy(
                accentPreset = saved.accentPreset,
                customAccentArgb = saved.customAccentArgb,
                themeMode = saved.themeMode,
                tunnelAutoDarkEnabled = saved.tunnelAutoDarkEnabled,
                autoBrightnessEnabled = saved.autoBrightnessEnabled,
                activeWallpaper = saved.wallpaperTheme,
                customWallpaperUri = saved.customWallpaperUri,
                gaugeSkin = saved.gaugeSkin,
                glassStyle = saved.glassStyle,
                speedLimitThresholdKmh = saved.speedLimitKmh,
                speedLimitAudioAlertEnabled = saved.speedLimitAudioEnabled,
                eqPreset = saved.eqPreset,
                bassBoostStrength = saved.bassBoostStrength,
                cockpitPages = saved.cockpitPages,
                currentPageIndex = it.currentPageIndex.coerceIn(0, (saved.cockpitPages.size - 1).coerceAtLeast(0)),
                uiScaleFactor = saved.uiScaleFactor,
                gpsSmoothingEnabled = saved.gpsSmoothingEnabled,
                immersiveModeEnabled = saved.immersiveModeEnabled,
                smartDriverLockEnabled = saved.smartDriverLockEnabled,
                hiddenPackages = saved.hiddenPackages,
                cockpitLayoutStyle = saved.cockpitLayoutStyle,
                driveMoodMode = saved.driveMoodMode,
                isMagicEarthInstalled = magicInstalled,
                homeDestinationQuery = saved.homeDestinationQuery,
                workDestinationQuery = saved.workDestinationQuery,
                plateLastDigit = saved.plateLastDigit,
                picoPlacaEnabled = saved.picoPlacaEnabled,
                picoPlacaCity = saved.picoPlacaCity,
                picoPlacaStatus = picoStatus,
                speedAdaptiveVolumeEnabled = saved.speedAdaptiveVolumeEnabled,
                autoParkingPinLat = saved.autoParkingPinLat,
                autoParkingPinLon = saved.autoParkingPinLon,
                autoParkingPinTimeMs = saved.autoParkingPinTimeMs,
                appLanguage = saved.appLanguage,
                hideSparkGtIcons = saved.hideSparkGtIcons,
                vehicleSilhouette = saved.vehicleSilhouette,
                smartAutoZenEnabled = saved.smartAutoZenEnabled,
                assistantEnabled = saved.assistantEnabled,
                carStyle = saved.carStyle,
                startupAnimationEnabled = saved.startupAnimationEnabled,
                showStartupAnimation = if (!hasShownInitialStartupAnim && saved.startupAnimationEnabled) {
                    hasShownInitialStartupAnim = true
                    true
                } else it.showStartupAnimation,
                idleSaverEnabled = saved.idleSaverEnabled,
                idleSaverTimeoutMinutes = saved.idleSaverTimeoutMinutes,
                favoriteVoiceCommandIds = saved.favoriteVoiceCommandIds.ifEmpty { DEFAULT_FAVORITE_VOICE_COMMANDS }
            )
        }

        VoiceAssistantBus.setPreferences(
            enabled = saved.assistantEnabled && saved.voiceWakeEnabled,
            threshold = saved.voiceSensitivityThreshold,
            ttsEnabled = saved.voiceTtsEnabled,
            localeMode = saved.voiceLocaleMode
        )
        if (!saved.assistantEnabled) {
            WakeWordService.stop(getApplication())
        }
    }

    private suspend fun loadInstalledAppsWithSavedDock(saved: SavedCockpitPreferences) {
        val scanned = appManagerHelper.getInstalledLauncherApps().toMutableList()
        val scannedPkgs = scanned.map { it.packageName }.toSet()

        saved.customPackages.forEach { pkg ->
            if (!scannedPkgs.contains(pkg)) {
                scanned.add(appManagerHelper.resolveCustomApp(pkg, isPinned = pkg in saved.pinnedPackages))
            }
        }

        val finalApps = if (saved.hasCustomizedDock) {
            scanned.map { app ->
                app.copy(
                    isPinnedToDock = app.packageName in saved.pinnedPackages,
                    isHidden = app.packageName in saved.hiddenPackages
                )
            }
        } else {
            val priority = listOf(
                DashBeatBridge.DASHBEAT_PACKAGE,
                MagicEarthHelper.MAGIC_EARTH_PACKAGE,
                "com.google.android.apps.maps",
                "com.waze",
                "com.spotify.music",
                "com.android.settings"
            )
            val prioritized = scanned.sortedBy { app ->
                val idx = priority.indexOf(app.packageName)
                if (idx >= 0) idx else 100
            }
            val autoPinSet = prioritized.filter {
                it.packageName == DashBeatBridge.DASHBEAT_PACKAGE ||
                    it.packageName == MagicEarthHelper.MAGIC_EARTH_PACKAGE ||
                    it.category == "Navigation" ||
                    it.category == "Media"
            }.take(6).map { it.packageName }.toSet()
            scanned.map {
                it.copy(
                    isPinnedToDock = it.packageName in autoPinSet,
                    isHidden = it.packageName in saved.hiddenPackages
                )
            }
        }

        val pinned = sortPinnedApps(finalApps.filter { it.isPinnedToDock && !it.isHidden })
        dockOrderList = pinned.map { it.packageName }
        _uiState.update {
            it.copy(installedApps = finalApps, pinnedDockApps = pinned)
        }
    }

    private fun sortPinnedApps(pinned: List<InstalledApp>): List<InstalledApp> {
        if (dockOrderList.isEmpty()) return pinned
        val orderMap = dockOrderList.withIndex().associate { (i, pkg) -> pkg to i }
        return pinned.sortedBy { orderMap[it.packageName] ?: Int.MAX_VALUE }
    }

    fun startGpsTracking() {
        locationManagerHelper.startLocationUpdates { speedMps, isTunnel ->
            onLocationUpdate(speedMps, isTunnel)
        }
    }

    fun refreshNowPlayingAndApps() {
        val ctx = getApplication<Application>()
        DashBeatBridge.updateInstalledFlag(ctx)
        DashBeatBridge.requestState(ctx)
        syncSystemVolume()
        refreshSystemHealth()
        recomputePicoPlaca()
        OtaUpdateManager.refreshEnvironmentState()
        _uiState.update { it.copy(isMagicEarthInstalled = MagicEarthHelper.isMagicEarthInstalled(ctx)) }
        startOrSyncWakeService(ctx)
    }

    fun installReadyOtaUpdates() {
        OtaUpdateManager.startUserApprovedInstall(getApplication())
    }

    fun checkOtaUpdatesNow() {
        OtaUpdateManager.checkNowManual()
    }

    fun forceReinstallAllOta() {
        OtaUpdateManager.forceReinstallAll()
    }

    fun retryOtaVersion(packageName: String, versionCode: Long) {
        OtaUpdateManager.retryVersion(packageName, versionCode)
    }

    fun toggleSkipOtaVersion(versionKey: String) {
        OtaUpdateManager.toggleSkipVersion(versionKey)
    }

    fun saveOtaManifestUrl(url: String): Result<Unit> {
        return OtaUpdateManager.saveManifestUrl(url)
    }

    fun resetOtaManifestUrl() {
        OtaUpdateManager.resetManifestUrl()
    }

    fun clearOtaCache() {
        OtaUpdateManager.clearCacheAndFailures()
    }

    fun clearOtaLogs() {
        OtaUpdateManager.clearLogs()
    }

    fun refreshSystemHealth() {
        val ctx = getApplication<Application>()
        val ram = SystemHealthHelper.queryRamStats(ctx)
        val isHome = SystemHealthHelper.isDefaultHomeLauncher(ctx)
        _uiState.update { it.copy(ramStats = ram, isDefaultHomeLauncher = isHome) }
    }

    fun onTrimMemory(level: Int) {
        try {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                Coil.imageLoader(getApplication()).memoryCache?.clear()
            }
            if (level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
                System.gc()
            }
        } catch (_: Throwable) {}
        refreshSystemHealth()
    }

    fun trimMemoryNow() {
        try {
            Coil.imageLoader(getApplication()).memoryCache?.clear()
            System.gc()
        } catch (_: Throwable) {}
        refreshSystemHealth()
    }

    private fun recomputeSolarAndBrightness() {
        val s = uiState.value
        val gps = s.gpsStats
        val schedule = SolarTimeHelper.calculateSolarSchedule(
            calendar = Calendar.getInstance(),
            latitude = if (gps.isLocked && !gps.isSignalLost) gps.latitude else null,
            longitude = if (gps.isLocked && !gps.isSignalLost) gps.longitude else null,
            isTunnelDetected = s.tunnelAutoDarkEnabled && s.isTunnelDetected,
            ambientLux = s.vehicleAttitude.ambientLux
        )
        // Never drive window brightness below 0.50f on Chinese Android 10 head units
        // because low PWM values shut off the physical LCD backlight while keeping touch active.
        // Anti-Glare Dimmer is now rendered cleanly via a safe non-blocking software tint overlay.
        val targetBrightness = if (s.autoBrightnessEnabled) {
            schedule.recommendedBrightness.coerceIn(0.50f, 1.0f)
        } else {
            -1f
        }
        _uiState.update {
            it.copy(
                solarSchedule = schedule,
                targetWindowBrightness = targetBrightness
            )
        }
    }

    private fun onLocationUpdate(speedMps: Float, isTunnel: Boolean) {
        var stepVolDelta = 0
        var newParkingPin: Triple<Double, Double, Long>? = null

        _uiState.update { state ->
            val gpsValid = !state.gpsStats.isSignalLost && state.gpsStats.isLocked
            val speedKmh = if (gpsValid) (speedMps * 3.6f).coerceAtLeast(0f) else 0f
            val newMax = if (gpsValid && speedKmh > state.maxSpeedKmh) speedKmh else state.maxSpeedKmh
            val newDist = if (gpsValid) state.tripDistanceMeters + (speedMps * 0.5f) else state.tripDistanceMeters

            val speedLimit = state.speedLimitThresholdKmh
            val isExceeded = gpsValid && speedLimit > 0 && speedKmh.toInt() > speedLimit

            if (isExceeded && state.speedLimitAudioAlertEnabled) {
                val now = System.currentTimeMillis()
                if (now - lastAudioAlertTime > 1500L) {
                    lastAudioAlertTime = now
                    try {
                        toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
                    } catch (_: Exception) {}
                }
            }

            // Speed-Adaptive Highway Auto-Volume (+1 above 65 km/h, -1 below 40 km/h)
            if (state.speedAdaptiveVolumeEnabled && gpsValid) {
                if (speedKmh >= 65f && !speedAutoVolBoostApplied) {
                    speedAutoVolBoostApplied = true
                    stepVolDelta = +1
                } else if (speedKmh < 40f && speedAutoVolBoostApplied) {
                    speedAutoVolBoostApplied = false
                    stepVolDelta = -1
                }
            }

            // Auto-Parking Pin when stopping cleanly after a drive >= 15 km/h
            val nowMs = System.currentTimeMillis()
            val lat = state.gpsStats.latitude
            val lon = state.gpsStats.longitude
            if (gpsValid && speedKmh >= 15f) {
                wasDrivingFastForPin = true
                stationaryPinCandidateSinceMs = 0L
            } else if (gpsValid && wasDrivingFastForPin && speedKmh <= 1.5f && lat != null && lon != null) {
                if (stationaryPinCandidateSinceMs == 0L) {
                    stationaryPinCandidateSinceMs = nowMs
                } else if (nowMs - stationaryPinCandidateSinceMs >= 6_000L) {
                    wasDrivingFastForPin = false
                    stationaryPinCandidateSinceMs = 0L
                    newParkingPin = Triple(lat, lon, nowMs)
                }
            } else {
                stationaryPinCandidateSinceMs = 0L
            }

            val updatedTimer = updateLaunchTimer(state.launchTimer, gpsValid, speedKmh)

            // Auto-reset passenger override when vehicle slows down & driver unlocks naturally
            val keepOverride = state.passengerOverrideActive && speedKmh >= 15f

            // Security Rule: Rave Cave light show strictly requires <= 3 km/h
            val keepRaveCave = state.isRaveCaveActive && speedKmh <= 3f

            state.copy(
                currentSpeedMps = speedMps,
                maxSpeedKmh = newMax,
                tripDistanceMeters = newDist,
                isTunnelDetected = isTunnel,
                launchTimer = updatedTimer,
                passengerOverrideActive = keepOverride,
                isRaveCaveActive = keepRaveCave,
                autoParkingPinLat = newParkingPin?.first ?: state.autoParkingPinLat,
                autoParkingPinLon = newParkingPin?.second ?: state.autoParkingPinLon,
                autoParkingPinTimeMs = newParkingPin?.third ?: state.autoParkingPinTimeMs
            )
        }
        if (stepVolDelta != 0) {
            stepVolume(stepVolDelta)
        }
        newParkingPin?.let { (lat, lon, ts) ->
            viewModelScope.launch { preferencesManager.saveAutoParkingPin(lat, lon, ts) }
        }
        recomputeSolarAndBrightness()
    }

    private fun updateLaunchTimer(timer: LaunchTimerState, gpsValid: Boolean, speedKmh: Float): LaunchTimerState {
        if (!gpsValid) return timer
        val now = System.currentTimeMillis()
        if (!timer.isArmed && !timer.isRunning) {
            return if (speedKmh < 2.5f) {
                timer.copy(statusLabel = "TAP TO ARM")
            } else {
                timer.copy(statusLabel = "STOP TO ARM")
            }
        }

        if (timer.isArmed && !timer.isRunning) {
            return if (speedKmh >= 3.5f) {
                launchStartTimeMs = now
                timer.copy(
                    isArmed = false,
                    isRunning = true,
                    elapsedMs = 0L,
                    zeroToSixtySec = null,
                    zeroToHundredSec = null,
                    statusLabel = "RUNNING"
                )
            } else {
                timer.copy(statusLabel = "LAUNCH READY")
            }
        }

        if (timer.isRunning) {
            val elapsed = (now - launchStartTimeMs).coerceAtLeast(0L)
            val elapsedSec = elapsed / 1000f
            val newSixty = timer.zeroToSixtySec ?: if (speedKmh >= 60f) elapsedSec else null
            val newHundred = timer.zeroToHundredSec ?: if (speedKmh >= 100f) elapsedSec else null
            val newBest = listOfNotNull(timer.bestZeroToSixtySec, newSixty).minOrNull()
            val finished = newHundred != null || (speedKmh < 2f && elapsed > 2000L)
            return timer.copy(
                isRunning = !finished,
                elapsedMs = elapsed,
                zeroToSixtySec = newSixty,
                zeroToHundredSec = newHundred,
                bestZeroToSixtySec = newBest,
                statusLabel = when {
                    newHundred != null -> "0-100 DONE"
                    newSixty != null -> "0-60: ${String.format("%.1fs", newSixty)}"
                    finished -> "COMPLETE"
                    else -> String.format("%.1fs", elapsedSec)
                }
            )
        }

        return timer
    }

    fun toggleLaunchTimerArm() {
        _uiState.update { state ->
            val speedKmh = state.currentSpeedKmh.toFloat()
            val t = state.launchTimer
            val next = when {
                t.isRunning -> t.copy(isRunning = false, isArmed = false, statusLabel = "RESET")
                t.isArmed -> t.copy(isArmed = false, statusLabel = if (speedKmh < 3f) "TAP TO ARM" else "STOP TO ARM")
                speedKmh < 3f -> LaunchTimerState(
                    isArmed = true,
                    bestZeroToSixtySec = t.bestZeroToSixtySec,
                    statusLabel = "LAUNCH READY"
                )
                else -> t.copy(statusLabel = "STOP TO ARM")
            }
            state.copy(launchTimer = next)
        }
    }

    fun resetTripComputer() {
        _uiState.update {
            it.copy(
                tripDistanceMeters = 0f,
                maxSpeedKmh = 0f,
                tripStartTimeMs = System.currentTimeMillis()
            )
        }
    }

    // Multi-Page Swipeable Cockpit Deck Management (Min 1, Max 3 cards per page, up to 3 pages)
    fun setCardSelectorOpen(open: Boolean) {
        _uiState.update { it.copy(isCardSelectorOpen = open) }
    }

    fun setCurrentPageIndex(index: Int) {
        val maxIdx = (uiState.value.cockpitPages.size - 1).coerceAtLeast(0)
        val clamped = index.coerceIn(0, maxIdx)
        if (uiState.value.currentPageIndex != clamped) {
            _uiState.update { it.copy(currentPageIndex = clamped) }
        }
    }

    fun addCockpitPage() {
        val currentPages = uiState.value.cockpitPages
        if (currentPages.size >= 3) return
        val newPage = listOf(CockpitCardType.SPARK_DYNAMICS, CockpitCardType.TRIP_COMPUTER)
        val updated = currentPages + listOf(newPage)
        _uiState.update { it.copy(cockpitPages = updated, currentPageIndex = updated.lastIndex) }
        viewModelScope.launch { preferencesManager.saveCockpitPages(updated) }
    }

    fun removeCockpitPage(pageIndex: Int) {
        val currentPages = uiState.value.cockpitPages.toMutableList()
        if (currentPages.size <= 1 || pageIndex !in currentPages.indices) return
        currentPages.removeAt(pageIndex)
        val nextIdx = uiState.value.currentPageIndex.coerceIn(0, currentPages.lastIndex)
        _uiState.update { it.copy(cockpitPages = currentPages, currentPageIndex = nextIdx) }
        viewModelScope.launch { preferencesManager.saveCockpitPages(currentPages) }
    }

    fun toggleCockpitCard(card: CockpitCardType, pageIndex: Int = uiState.value.currentPageIndex) {
        val pages = uiState.value.cockpitPages.toMutableList()
        val safePageIdx = pageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        val current = pages.getOrNull(safePageIdx) ?: CockpitCardType.DEFAULT_DECK
        val updatedPage = if (card in current) {
            if (current.size <= 1) return // Enforce minimum 1 card per page
            current - card
        } else {
            if (current.size >= 3) return // Enforce maximum 3 cards per page
            current + card
        }
        pages[safePageIdx] = updatedPage
        _uiState.update { it.copy(cockpitPages = pages) }
        viewModelScope.launch { preferencesManager.saveCockpitPages(pages) }
    }

    fun moveCockpitCard(card: CockpitCardType, direction: Int, pageIndex: Int = uiState.value.currentPageIndex) {
        val pages = uiState.value.cockpitPages.toMutableList()
        val safePageIdx = pageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        val current = (pages.getOrNull(safePageIdx) ?: return).toMutableList()
        val idx = current.indexOf(card)
        val targetIdx = idx + direction
        if (idx !in current.indices || targetIdx !in current.indices) return
        val temp = current[targetIdx]
        current[targetIdx] = current[idx]
        current[idx] = temp
        pages[safePageIdx] = current
        _uiState.update { it.copy(cockpitPages = pages) }
        viewModelScope.launch { preferencesManager.saveCockpitPages(pages) }
    }

    fun applyCockpitDeckPreset(cards: List<CockpitCardType>, pageIndex: Int = uiState.value.currentPageIndex) {
        val sanitized = cards.distinct().take(3).ifEmpty { listOf(CockpitCardType.SPEEDOMETER) }
        val pages = uiState.value.cockpitPages.toMutableList()
        val safePageIdx = pageIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        pages[safePageIdx] = sanitized
        _uiState.update { it.copy(cockpitPages = pages) }
        viewModelScope.launch { preferencesManager.saveCockpitPages(pages) }
    }

    // Personalization, Head-Unit Ergonomics, Safety & Solar Actions
    fun setPersonalizeOpen(open: Boolean) {
        if (open) refreshSystemHealth()
        _uiState.update { it.copy(isPersonalizeOpen = open) }
    }

    fun setEqualizerOpen(open: Boolean) {
        _uiState.update { it.copy(isEqualizerOpen = open) }
    }

    fun toggleNightDimmer() {
        _uiState.update { it.copy(isNightDimmerActive = !it.isNightDimmerActive) }
        recomputeSolarAndBrightness()
    }

    fun toggleHudMirrored() {
        _uiState.update { it.copy(isHudMirrored = !it.isHudMirrored) }
    }

    fun setUiScaleFactor(scale: Float) {
        val clamped = scale.coerceIn(0.80f, 1.30f)
        _uiState.update { it.copy(uiScaleFactor = clamped) }
        viewModelScope.launch { preferencesManager.saveUiScaleFactor(clamped) }
    }

    fun toggleGpsSmoothing() {
        val next = !uiState.value.gpsSmoothingEnabled
        locationManagerHelper.isSmoothingEnabled = next
        _uiState.update { it.copy(gpsSmoothingEnabled = next) }
        viewModelScope.launch { preferencesManager.saveGpsSmoothing(next) }
    }

    fun toggleImmersiveMode() {
        val next = !uiState.value.immersiveModeEnabled
        _uiState.update { it.copy(immersiveModeEnabled = next) }
        viewModelScope.launch { preferencesManager.saveImmersiveMode(next) }
    }

    fun toggleSmartDriverLock() {
        val next = !uiState.value.smartDriverLockEnabled
        _uiState.update { it.copy(smartDriverLockEnabled = next, passengerOverrideActive = false) }
        viewModelScope.launch { preferencesManager.saveSmartDriverLock(next) }
    }

    fun unlockPassengerOverride() {
        _uiState.update { it.copy(passengerOverrideActive = true) }
    }

    fun calibrateVehicleSensors() {
        val (pitchOffset, rollOffset) = vehicleSensorsHelper.captureCurrentAsZeroCalibration()
        viewModelScope.launch { preferencesManager.saveSensorCalibration(pitchOffset, rollOffset) }
    }

    fun setDynamicsDirectionOverride(direction: MotionDirection) {
        _uiState.update { it.copy(dynamicsDirectionOverride = direction) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        _uiState.update { it.copy(accentPreset = preset) }
        viewModelScope.launch {
            preferencesManager.saveAccentPreset(preset)
            refreshDynamicColors()
        }
    }

    fun setCustomAccentColor(argb: Long) {
        _uiState.update {
            it.copy(
                accentPreset = AccentPreset.CUSTOM_HSV,
                customAccentArgb = argb
            )
        }
        viewModelScope.launch {
            preferencesManager.saveCustomAccentArgb(argb)
            refreshDynamicColors()
        }
    }

    fun setGaugeSkin(skin: GaugeSkin) {
        _uiState.update { it.copy(gaugeSkin = skin) }
        viewModelScope.launch { preferencesManager.saveGaugeSkin(skin) }
    }

    fun cycleGaugeSkin() {
        val skins = GaugeSkin.entries
        val next = skins[(uiState.value.gaugeSkin.ordinal + 1) % skins.size]
        setGaugeSkin(next)
    }

    fun setGlassStyle(style: GlassStyle) {
        _uiState.update { it.copy(glassStyle = style) }
        viewModelScope.launch { preferencesManager.saveGlassStyle(style) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { preferencesManager.saveThemeMode(mode) }
        recomputeSolarAndBrightness()
    }

    fun cycleThemeMode() {
        val next = when (uiState.value.themeMode) {
            ThemeMode.AUTO_TUNNEL -> ThemeMode.LIGHT_GLASS
            ThemeMode.LIGHT_GLASS -> ThemeMode.NEON_DARK
            ThemeMode.NEON_DARK -> ThemeMode.AUTO_TUNNEL
        }
        setThemeMode(next)
    }

    fun toggleTunnelAutoDark() {
        val next = !uiState.value.tunnelAutoDarkEnabled
        _uiState.update { it.copy(tunnelAutoDarkEnabled = next) }
        viewModelScope.launch { preferencesManager.saveTunnelAutoDark(next) }
        recomputeSolarAndBrightness()
    }

    fun toggleAutoBrightness() {
        val next = !uiState.value.autoBrightnessEnabled
        _uiState.update { it.copy(autoBrightnessEnabled = next) }
        viewModelScope.launch { preferencesManager.saveAutoBrightness(next) }
        recomputeSolarAndBrightness()
    }

    fun setWallpaperTheme(wallpaper: WallpaperTheme) {
        _uiState.update { it.copy(activeWallpaper = wallpaper, customWallpaperUri = null) }
        viewModelScope.launch {
            preferencesManager.saveWallpaper(wallpaper, null)
            refreshDynamicColors()
        }
    }

    fun setCustomDeviceWallpaper(uri: Uri) {
        val uriStr = uri.toString()
        _uiState.update {
            it.copy(
                activeWallpaper = WallpaperTheme.CUSTOM_DEVICE,
                customWallpaperUri = uriStr
            )
        }
        viewModelScope.launch {
            preferencesManager.saveWallpaper(WallpaperTheme.CUSTOM_DEVICE, uriStr)
            refreshDynamicColors()
        }
    }

    private suspend fun refreshDynamicColors() {
        val state = uiState.value
        val colors = when (state.accentPreset) {
            AccentPreset.DYNAMIC_ALBUM_ART -> {
                val artBmp = DashBeatBridge.albumArtBitmap.value
                if (artBmp != null) {
                    ColorExtractorHelper.extractColorsFromBitmap(artBmp)
                } else {
                    extractWallpaperPalette(state)
                }
            }
            AccentPreset.DYNAMIC_WALLPAPER -> extractWallpaperPalette(state)
            AccentPreset.CUSTOM_HSV -> buildCustomHsvColors(Color(state.customAccentArgb.toInt()))
            else -> DynamicGlassColors(
                primaryAccent = state.accentPreset.primaryColor,
                secondaryAccent = state.accentPreset.secondaryColor,
                tertiaryAccent = state.accentPreset.tertiaryColor,
                surfaceTint = state.accentPreset.surfaceTint,
                borderGlow = state.accentPreset.primaryColor.copy(alpha = 0.45f)
            )
        }
        _uiState.update { it.copy(dynamicGlassColors = colors) }
    }

    private fun buildCustomHsvColors(primary: Color): DynamicGlassColors {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(
            android.graphics.Color.rgb(
                (primary.red * 255).toInt(),
                (primary.green * 255).toInt(),
                (primary.blue * 255).toInt()
            ),
            hsv
        )
        val secHue = (hsv[0] + 42f) % 360f
        val tertHue = (hsv[0] + 315f) % 360f
        val secondary = Color(android.graphics.Color.HSVToColor(floatArrayOf(secHue, (hsv[1] * 0.85f).coerceIn(0.3f, 1f), 1f)))
        val tertiary = Color(android.graphics.Color.HSVToColor(floatArrayOf(tertHue, (hsv[1] * 0.9f).coerceIn(0.3f, 1f), 1f)))
        val darkTint = Color(android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], 0.45f, 0.11f)))
        return DynamicGlassColors(
            primaryAccent = primary,
            secondaryAccent = secondary,
            tertiaryAccent = tertiary,
            surfaceTint = darkTint,
            borderGlow = primary.copy(alpha = 0.48f)
        )
    }

    private suspend fun extractWallpaperPalette(state: DashboardState): DynamicGlassColors {
        return when {
            state.activeWallpaper == WallpaperTheme.CUSTOM_DEVICE && state.customWallpaperUri != null ->
                ColorExtractorHelper.extractColorsFromUri(getApplication(), Uri.parse(state.customWallpaperUri))
            state.activeWallpaper.drawableResId != 0 ->
                ColorExtractorHelper.extractColorsFromResource(getApplication(), state.activeWallpaper.drawableResId)
            else -> DynamicGlassColors()
        }
    }

    // Speed Limit Configuration
    fun setSpeedLimitDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isSpeedLimitDialogOpen = open) }
    }

    fun setSpeedLimitThreshold(thresholdKmh: Int) {
        _uiState.update { it.copy(speedLimitThresholdKmh = thresholdKmh) }
        viewModelScope.launch {
            preferencesManager.saveSpeedLimit(thresholdKmh, uiState.value.speedLimitAudioAlertEnabled)
        }
    }

    fun toggleSpeedLimitAudioAlert() {
        val next = !uiState.value.speedLimitAudioAlertEnabled
        _uiState.update { it.copy(speedLimitAudioAlertEnabled = next) }
        viewModelScope.launch {
            preferencesManager.saveSpeedLimit(uiState.value.speedLimitThresholdKmh, next)
        }
    }

    // Verified & Throttled System Volume & Mute Sync
    private fun syncSystemVolume() {
        try {
            val am = audioManager ?: return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
            val streamMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.isStreamMute(AudioManager.STREAM_MUSIC)
            } else {
                false
            }
            lastAppliedVolumeStep = current
            val ratio = (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
            if (current > 0 && !streamMuted) {
                lastNonZeroVolume = ratio
            }
            _uiState.update {
                it.copy(
                    volumeLevel = if (streamMuted) 0f else ratio,
                    volumeStreamCurrent = current,
                    volumeStreamMax = max,
                    isMuted = current == 0 || streamMuted
                )
            }
        } catch (_: Exception) {}
    }

    fun setVolumeLevel(vol: Float, forceApply: Boolean = false) {
        val clamped = vol.coerceIn(0f, 1f)
        val am = audioManager
        val maxVol = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1)
            ?: _uiState.value.volumeStreamMax.coerceAtLeast(1)
        val targetStep = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
        var actualStep = targetStep

        val now = System.currentTimeMillis()
        val shouldApplyBinder = forceApply || (targetStep != lastAppliedVolumeStep && (now - lastVolumeWriteTimeMs >= 45L))

        if (shouldApplyBinder) {
            // 1. Send direct ExoPlayer volume request to DashBeat (primary because native HAL ignores AudioManager on unit)
            DashBeatBridge.setVolume(getApplication(), clamped)

            // 2. Also update Android AudioManager stream as fallback for other apps
            if (am != null) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && targetStep > 0 && am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                    }
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                    actualStep = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
                } catch (_: Exception) {}
            }
            lastAppliedVolumeStep = targetStep
            lastVolumeWriteTimeMs = now
        }

        if (clamped > 0.02f) {
            lastNonZeroVolume = clamped
        }
        _uiState.update {
            it.copy(
                volumeLevel = clamped,
                volumeStreamCurrent = actualStep,
                volumeStreamMax = maxVol,
                isMuted = clamped == 0f
            )
        }
    }

    fun flushVolumeLevel() {
        setVolumeLevel(_uiState.value.volumeLevel, forceApply = true)
    }

    fun stepVolume(deltaSteps: Int) {
        // 1. Forward direct volume step request to DashBeat player
        DashBeatBridge.stepVolume(getApplication(), deltaSteps)

        val currentRatio = _uiState.value.volumeLevel
        val am = audioManager
        var maxVol = _uiState.value.volumeStreamMax.coerceAtLeast(15)
        var nextRatio = (currentRatio + deltaSteps * 0.08f).coerceIn(0f, 1f)
        var actualStep = (nextRatio * maxVol).roundToInt().coerceIn(0, maxVol)

        if (am != null) {
            try {
                maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val target = (current + deltaSteps).coerceIn(0, maxVol)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && target > 0 && am.isStreamMute(AudioManager.STREAM_MUSIC)) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                }
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                val readBack = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
                // If AudioManager refused to change (broken head-unit HAL), keep DashBeat-facing ratio advancing
                if (readBack != current) {
                    actualStep = readBack
                    nextRatio = (readBack.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                }
            } catch (_: Exception) {}
        }

        lastAppliedVolumeStep = actualStep
        lastVolumeWriteTimeMs = System.currentTimeMillis()
        if (nextRatio > 0.02f) lastNonZeroVolume = nextRatio
        _uiState.update {
            it.copy(
                volumeLevel = nextRatio,
                volumeStreamCurrent = actualStep,
                volumeStreamMax = maxVol,
                isMuted = nextRatio <= 0.01f
            )
        }
    }

    fun toggleMute() {
        val currentMuted = uiState.value.isMuted
        val am = audioManager
        if (!currentMuted) {
            if (uiState.value.volumeLevel > 0.05f) {
                lastNonZeroVolume = uiState.value.volumeLevel
            }
            DashBeatBridge.setMuted(getApplication(), true)
            try {
                am?.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
                lastAppliedVolumeStep = 0
                lastVolumeWriteTimeMs = System.currentTimeMillis()
            } catch (_: Exception) {}
            _uiState.update {
                it.copy(
                    isMuted = true,
                    volumeStreamCurrent = 0
                )
            }
        } else {
            val restoreVol = lastNonZeroVolume.coerceIn(0.35f, 1f)
            DashBeatBridge.setMuted(getApplication(), false)
            setVolumeLevel(restoreVol, forceApply = true)
        }
    }

    private fun applyVoiceVolumeCommand(cmd: ParsedVoiceCommand) {
        when (cmd) {
            is ParsedVoiceCommand.VolumeUp -> stepVolume(+2)
            is ParsedVoiceCommand.VolumeDown -> stepVolume(-2)
            is ParsedVoiceCommand.Mute -> if (!uiState.value.isMuted) toggleMute()
            is ParsedVoiceCommand.Unmute -> if (uiState.value.isMuted) toggleMute()
            is ParsedVoiceCommand.SetVolumePercent -> setVolumeLevel(cmd.percent / 100f, forceApply = true)
            else -> {}
        }
    }

    // Voice Assistant ("Hey Cole" / Sherpa-ONNX KWS + Offline STT & TTS)
    fun startOrSyncWakeService(context: Context = getApplication()) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        VoiceAssistantBus.setMicPermission(granted)
        val assistantOn = _uiState.value.assistantEnabled
        val vs = VoiceAssistantBus.uiState.value
        if (!assistantOn) {
            WakeWordService.stop(context)
            return
        }
        if (granted && vs.isEnabled) {
            WakeWordService.startOrResume(context, vs.sensitivityThreshold)
        }
    }

    fun onMicPermissionChanged(granted: Boolean, permanentlyDenied: Boolean = false) {
        VoiceAssistantBus.updateState {
            it.copy(
                hasMicPermission = granted,
                permissionDeniedPermanently = if (granted) false else permanentlyDenied
            )
        }
        if (!_uiState.value.assistantEnabled) {
            WakeWordService.stop(getApplication())
            return
        }
        val vs = VoiceAssistantBus.uiState.value
        if (granted && vs.isEnabled) {
            WakeWordService.startOrResume(getApplication(), vs.sensitivityThreshold)
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        _uiState.update { it.copy(appLanguage = language) }
        viewModelScope.launch { preferencesManager.saveAppLanguage(language) }
    }

    fun toggleHideSparkGtIcons() {
        setHideSparkGtIcons(!_uiState.value.hideSparkGtIcons)
    }

    fun setHideSparkGtIcons(hidden: Boolean) {
        _uiState.update { it.copy(hideSparkGtIcons = hidden) }
        viewModelScope.launch { preferencesManager.saveHideSparkGtIcons(hidden) }
    }

    fun setVehicleSilhouette(silhouette: VehicleSilhouette) {
        _uiState.update { it.copy(vehicleSilhouette = silhouette) }
        viewModelScope.launch { preferencesManager.saveVehicleSilhouette(silhouette) }
    }

    fun cycleVehicleSilhouette() {
        val entries = VehicleSilhouette.entries
        val next = entries[(entries.indexOf(_uiState.value.vehicleSilhouette) + 1) % entries.size]
        setVehicleSilhouette(next)
    }

    fun toggleSmartAutoZen() {
        setSmartAutoZen(!_uiState.value.smartAutoZenEnabled)
    }

    fun setSmartAutoZen(enabled: Boolean) {
        val now = System.currentTimeMillis()
        if (enabled) {
            stoppedZeroSinceMs = if (_uiState.value.currentSpeedKmh == 0) now else 0L
            gpsLostSinceMs = if (!_uiState.value.gpsStats.isLocked || _uiState.value.gpsStats.isSignalLost) now else 0L
        }
        _uiState.update { it.copy(smartAutoZenEnabled = enabled) }
        viewModelScope.launch { preferencesManager.saveSmartAutoZen(enabled) }
        if (enabled) {
            evaluateSmartAutoZen(immediateOnNoGps = true)
        }
    }

    private fun evaluateSmartAutoZen(immediateOnNoGps: Boolean = false) {
        val s = _uiState.value
        if (!s.smartAutoZenEnabled) return
        val now = System.currentTimeMillis()
        val hasGps = s.gpsStats.isLocked && !s.gpsStats.isSignalLost

        if (!hasGps) {
            if (gpsLostSinceMs == 0L) gpsLostSinceMs = now
            val noGpsElapsed = now - gpsLostSinceMs
            if ((immediateOnNoGps || noGpsElapsed >= 2_500L) && s.cockpitLayoutStyle != CockpitLayoutStyle.STUDIO_ZEN) {
                _uiState.update { it.copy(cockpitLayoutStyle = CockpitLayoutStyle.STUDIO_ZEN, currentPageIndex = 0) }
            }
            return
        } else {
            gpsLostSinceMs = 0L
        }

        if (s.currentSpeedKmh == 0) {
            if (stoppedZeroSinceMs == 0L) stoppedZeroSinceMs = now
            val stoppedElapsed = now - stoppedZeroSinceMs
            if (stoppedElapsed >= 60_000L && s.cockpitLayoutStyle != CockpitLayoutStyle.STUDIO_ZEN) {
                _uiState.update { it.copy(cockpitLayoutStyle = CockpitLayoutStyle.STUDIO_ZEN, currentPageIndex = 0) }
            }
        } else {
            stoppedZeroSinceMs = 0L
            if (s.cockpitLayoutStyle != CockpitLayoutStyle.CLASSIC_DECK) {
                _uiState.update { it.copy(cockpitLayoutStyle = CockpitLayoutStyle.CLASSIC_DECK) }
            }
        }
    }

    // 2.2.0 Custom Car Styling, Plate, Synthwave, Startup Welcome, Idle Saver & Favorite Voice Chips
    fun updateCarStyle(style: CarStyleConfig) {
        val sanitized = style.copy(licensePlateText = style.licensePlateText.trim().uppercase().take(10))
        _uiState.update { it.copy(carStyle = sanitized) }
        viewModelScope.launch { preferencesManager.saveCarStyle(sanitized) }
    }

    fun setLicensePlate(text: String, style: LicensePlateStyle) {
        updateCarStyle(_uiState.value.carStyle.copy(licensePlateText = text, licensePlateStyle = style))
    }

    fun toggleCarSpoiler() {
        val cur = _uiState.value.carStyle
        updateCarStyle(cur.copy(hasSpoiler = !cur.hasSpoiler))
    }

    fun toggleCarRoofRack() {
        val cur = _uiState.value.carStyle
        updateCarStyle(cur.copy(hasRoofRack = !cur.hasRoofRack))
    }

    fun setSynthwaveThemeEnabled(enabled: Boolean) {
        val next = if (enabled) WallpaperTheme.SYNTHWAVE_80S else WallpaperTheme.SPARK_GT
        setWallpaperTheme(next)
    }

    fun setStartupAnimationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(startupAnimationEnabled = enabled) }
        viewModelScope.launch { preferencesManager.saveStartupAnimationEnabled(enabled) }
    }

    fun dismissStartupAnimation() {
        _uiState.update { it.copy(showStartupAnimation = false) }
    }

    fun replayStartupAnimation() {
        lastUserInteractionMs = System.currentTimeMillis()
        _uiState.update { it.copy(showStartupAnimation = true, isIdleSaverActive = false, isPersonalizeOpen = false) }
    }

    fun setIdleSaverEnabled(enabled: Boolean) {
        val timeout = _uiState.value.idleSaverTimeoutMinutes
        _uiState.update { it.copy(idleSaverEnabled = enabled, isIdleSaverActive = if (!enabled) false else it.isIdleSaverActive) }
        viewModelScope.launch { preferencesManager.saveIdleSaverSettings(enabled, timeout) }
    }

    fun setIdleSaverTimeoutMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 30)
        _uiState.update { it.copy(idleSaverTimeoutMinutes = clamped) }
        viewModelScope.launch { preferencesManager.saveIdleSaverSettings(_uiState.value.idleSaverEnabled, clamped) }
    }

    fun previewIdleSaver() {
        _uiState.update { it.copy(isIdleSaverActive = true, isPersonalizeOpen = false) }
    }

    fun recordUserInteraction() {
        lastUserInteractionMs = System.currentTimeMillis()
        if (_uiState.value.isIdleSaverActive) {
            _uiState.update { it.copy(isIdleSaverActive = false) }
        }
    }

    private fun evaluateIdleScreenSaver() {
        val s = _uiState.value
        // Wake immediately if driving
        if (s.currentSpeedKmh >= 3) {
            lastUserInteractionMs = System.currentTimeMillis()
            if (s.isIdleSaverActive) {
                _uiState.update { it.copy(isIdleSaverActive = false) }
            }
            return
        }
        if (!s.idleSaverEnabled || s.isIdleSaverActive || s.showStartupAnimation || s.isRaveCaveActive || s.isScreenCleanMode || s.isPersonalizeOpen) {
            return
        }
        val elapsedMs = System.currentTimeMillis() - lastUserInteractionMs
        val thresholdMs = s.idleSaverTimeoutMinutes.coerceIn(1, 30) * 60_000L
        if (elapsedMs >= thresholdMs) {
            _uiState.update { it.copy(isIdleSaverActive = true) }
        }
    }

    fun toggleFavoriteVoiceCommand(commandId: String) {
        val cur = _uiState.value.favoriteVoiceCommandIds.toMutableList()
        if (commandId in cur) {
            cur.remove(commandId)
        } else {
            if (cur.size >= 5) cur.removeAt(0)
            cur.add(commandId)
        }
        val finalIds = cur.ifEmpty { DEFAULT_FAVORITE_VOICE_COMMANDS }
        _uiState.update { it.copy(favoriteVoiceCommandIds = finalIds) }
        viewModelScope.launch { preferencesManager.saveFavoriteVoiceCommands(finalIds) }
    }

    fun toggleAssistantEnabled() {
        setAssistantEnabled(!_uiState.value.assistantEnabled)
    }

    fun setAssistantEnabled(enabled: Boolean) {
        _uiState.update { it.copy(assistantEnabled = enabled) }
        viewModelScope.launch { preferencesManager.saveAssistantEnabled(enabled) }
        if (!enabled) {
            VoiceCommandHandler.cancelActiveSession(getApplication())
            VoiceAssistantBus.updateState { it.copy(isEnabled = false, isOverlayVisible = false) }
            WakeWordService.stop(getApplication())
        } else {
            val restoreWake = true
            VoiceAssistantBus.updateState { it.copy(isEnabled = restoreWake) }
            viewModelScope.launch { preferencesManager.saveVoiceWakeEnabled(restoreWake) }
            startOrSyncWakeService(getApplication())
        }
    }

    fun toggleVoiceWakeEnabled() {
        if (!_uiState.value.assistantEnabled) return
        val next = !VoiceAssistantBus.uiState.value.isEnabled
        VoiceAssistantBus.updateState { it.copy(isEnabled = next) }
        viewModelScope.launch { preferencesManager.saveVoiceWakeEnabled(next) }
        if (next) {
            startOrSyncWakeService(getApplication())
        } else {
            WakeWordService.stop(getApplication())
        }
    }

    fun setVoiceSensitivity(threshold: Float) {
        val clamped = threshold.coerceIn(0.15f, 0.35f)
        VoiceAssistantBus.updateState { it.copy(sensitivityThreshold = clamped) }
    }

    fun commitVoiceSensitivity() {
        val clamped = VoiceAssistantBus.uiState.value.sensitivityThreshold.coerceIn(0.15f, 0.35f)
        viewModelScope.launch { preferencesManager.saveVoiceSensitivity(clamped) }
        if (_uiState.value.assistantEnabled && VoiceAssistantBus.uiState.value.isEnabled && VoiceAssistantBus.uiState.value.hasMicPermission) {
            WakeWordService.reloadThreshold(getApplication(), clamped)
        }
    }

    fun toggleVoiceTtsConfirmation() {
        val next = !VoiceAssistantBus.uiState.value.ttsConfirmationEnabled
        VoiceAssistantBus.updateState { it.copy(ttsConfirmationEnabled = next) }
        viewModelScope.launch { preferencesManager.saveVoiceTtsEnabled(next) }
    }

    fun setVoiceLocaleMode(mode: VoiceLocaleMode) {
        VoiceAssistantBus.updateState { it.copy(localeMode = mode) }
        viewModelScope.launch { preferencesManager.saveVoiceLocaleMode(mode) }
    }

    fun triggerManualVoiceCommand() {
        if (!_uiState.value.assistantEnabled) return
        VoiceCommandHandler.triggerManualCommand(getApplication(), "@HEY_COLE")
    }

    fun testVoiceTtsEngine() {
        VoiceCommandHandler.testTtsEngine(getApplication())
    }

    fun cancelVoiceSession() {
        VoiceCommandHandler.cancelActiveSession(getApplication())
    }

    fun submitQuickVoiceCommand(rawText: String) {
        VoiceCommandHandler.submitTextCommand(getApplication(), rawText)
    }

    fun retryNativeVoiceEngine() {
        WakeWordService.retryNativeEngine(getApplication())
    }

    // 2026 Premium Studio Zen, Magic Earth, Drive Mood, Pico y Placa & Cabin Intelligence Actions
    fun setCockpitLayoutStyle(style: CockpitLayoutStyle) {
        _uiState.update {
            it.copy(
                cockpitLayoutStyle = style,
                currentPageIndex = if (style == CockpitLayoutStyle.STUDIO_ZEN) 0 else it.currentPageIndex
            )
        }
        viewModelScope.launch { preferencesManager.saveCockpitLayoutStyle(style) }
    }

    fun setDriveMoodMode(mood: DriveMoodMode) {
        _uiState.update { it.copy(driveMoodMode = mood) }
        viewModelScope.launch { preferencesManager.saveDriveMoodMode(mood) }
        when (mood) {
            DriveMoodMode.ECO -> selectEqPreset(EqPreset.FLAT)
            DriveMoodMode.CITY -> selectEqPreset(EqPreset.VOCAL_CLEAR)
            DriveMoodMode.SPORT_GT -> selectEqPreset(EqPreset.SPARK_CLUB)
            DriveMoodMode.NIGHT_CRUISE -> selectEqPreset(EqPreset.DEEP_BASS)
        }
        recomputeSolarAndBrightness()
    }

    fun toggleSpeedAdaptiveVolume() {
        val next = !uiState.value.speedAdaptiveVolumeEnabled
        if (!next) speedAutoVolBoostApplied = false
        _uiState.update { it.copy(speedAdaptiveVolumeEnabled = next) }
        viewModelScope.launch { preferencesManager.saveSpeedAdaptiveVolume(next) }
    }

    fun setPicoPlacaConfig(enabled: Boolean, digit: Int?, city: PicoPlacaCity) {
        val cleanDigit = digit?.takeIf { it in 0..9 }
        val evaluated = ColombianPicoPlacaHelper.evaluate(cleanDigit, enabled, city)
        _uiState.update {
            it.copy(
                picoPlacaEnabled = enabled,
                plateLastDigit = cleanDigit,
                picoPlacaCity = city,
                picoPlacaStatus = evaluated
            )
        }
        viewModelScope.launch { preferencesManager.savePicoPlacaConfig(enabled, cleanDigit, city) }
    }

    fun recomputePicoPlaca() {
        val s = uiState.value
        val evaluated = ColombianPicoPlacaHelper.evaluate(s.plateLastDigit, s.picoPlacaEnabled, s.picoPlacaCity)
        if (evaluated != s.picoPlacaStatus) {
            _uiState.update { it.copy(picoPlacaStatus = evaluated) }
        }
    }

    fun saveQuickDestinations(home: String, work: String) {
        val cleanHome = home.trim()
        val cleanWork = work.trim()
        _uiState.update { it.copy(homeDestinationQuery = cleanHome, workDestinationQuery = cleanWork) }
        viewModelScope.launch { preferencesManager.saveQuickDestinations(cleanHome, cleanWork) }
    }

    fun launchMagicEarthPreset(kind: NavPresetKind, freeQuery: String = ""): Boolean {
        val ctx = getApplication<Application>()
        val s = uiState.value
        return when (kind) {
            NavPresetKind.OPEN_MAPS -> MagicEarthHelper.launchMagicEarth(ctx)
            NavPresetKind.PARKING_PIN -> {
                val lat = s.autoParkingPinLat
                val lon = s.autoParkingPinLon
                if (lat != null && lon != null) {
                    MagicEarthHelper.navigateToDestination(ctx, "Spark GT Parking", lat, lon, "Spark GT")
                } else {
                    MagicEarthHelper.navigateToDestination(ctx, "parqueadero")
                }
            }
            NavPresetKind.HOME -> MagicEarthHelper.navigateToDestination(
                ctx,
                s.homeDestinationQuery.ifBlank { "Casa" },
                label = "Casa"
            )
            NavPresetKind.WORK -> MagicEarthHelper.navigateToDestination(
                ctx,
                s.workDestinationQuery.ifBlank { "Trabajo" },
                label = "Trabajo"
            )
            NavPresetKind.GAS_STATION -> MagicEarthHelper.navigateToDestination(ctx, "gasolinera estacion de servicio")
            NavPresetKind.PARKING_LOT -> MagicEarthHelper.navigateToDestination(ctx, "parqueadero")
            NavPresetKind.COFFEE -> MagicEarthHelper.navigateToDestination(ctx, "cafeteria")
            NavPresetKind.FREE_QUERY -> {
                if (freeQuery.isBlank()) MagicEarthHelper.launchMagicEarth(ctx)
                else MagicEarthHelper.navigateToDestination(ctx, freeQuery)
            }
        }
    }

    fun toggleRaveCave(enable: Boolean? = null) {
        _uiState.update { state ->
            val target = enable ?: !state.isRaveCaveActive
            val allowed = target && state.isRaveCaveAllowed
            state.copy(isRaveCaveActive = allowed)
        }
    }

    fun setScreenCleanMode(enabled: Boolean) {
        _uiState.update { it.copy(isScreenCleanMode = enabled) }
    }

    fun dismissIgnitionGreeting() {
        _uiState.update { it.copy(showIgnitionGreeting = false) }
    }

    fun dismissParkWatchAlert() {
        _uiState.update { it.copy(parkWatchBumpCount = 0) }
    }

    fun clearAutoParkingPin() {
        _uiState.update {
            it.copy(autoParkingPinLat = null, autoParkingPinLon = null, autoParkingPinTimeMs = 0L)
        }
        viewModelScope.launch { preferencesManager.saveAutoParkingPin(null, null, 0L) }
    }

    private fun handleVoiceCockpitAction(cmd: ParsedVoiceCommand): String? {
        val es = cmd.language == "es"
        val s = uiState.value
        val ctx = getApplication<Application>()
        return when (cmd) {
            is ParsedVoiceCommand.NavigateDestination -> {
                launchMagicEarthPreset(cmd.presetKind, cmd.query)
                when (cmd.presetKind) {
                    NavPresetKind.HOME -> if (es) "Abriendo ruta a casa en Magic Earth" else "Navigating home in Magic Earth"
                    NavPresetKind.WORK -> if (es) "Abriendo ruta al trabajo" else "Navigating to work"
                    NavPresetKind.PARKING_PIN -> if (es) "Mostrando tu carro parqueado" else "Opening parked car pin"
                    NavPresetKind.GAS_STATION -> if (es) "Buscando gasolinera cercana" else "Searching nearby gas stations"
                    NavPresetKind.PARKING_LOT -> if (es) "Buscando parqueadero" else "Searching parking"
                    NavPresetKind.COFFEE -> if (es) "Buscando café cercano" else "Searching nearby coffee"
                    NavPresetKind.OPEN_MAPS -> if (es) "Abriendo Magic Earth" else "Opening Magic Earth"
                    NavPresetKind.FREE_QUERY -> if (es) "Buscando ${cmd.query} en Magic Earth" else "Navigating to ${cmd.query}"
                }
            }
            is ParsedVoiceCommand.SwitchDriveMood -> {
                setDriveMoodMode(cmd.mood)
                if (es) "Modo ${cmd.mood.label} activado" else "${cmd.mood.label} mood active"
            }
            is ParsedVoiceCommand.ToggleNightMode -> {
                setThemeMode(if (cmd.dark) ThemeMode.NEON_DARK else ThemeMode.LIGHT_GLASS)
                if (cmd.dark) (if (es) "Modo noche activado" else "Night mode enabled")
                else (if (es) "Modo día activado" else "Day mode enabled")
            }
            is ParsedVoiceCommand.SetThemeMode -> {
                setThemeMode(cmd.mode)
                if (es) "Tema automático activado" else "Auto theme active"
            }
            is ParsedVoiceCommand.SetLayoutStyle -> {
                setCockpitLayoutStyle(cmd.style)
                if (es) "Vista ${cmd.style.shortLabel}" else "Layout ${cmd.style.shortLabel}"
            }
            is ParsedVoiceCommand.NavigatePage -> {
                val count = s.cockpitPages.size.coerceAtLeast(1)
                val target = cmd.targetPage?.coerceIn(0, count - 1)
                    ?: (s.currentPageIndex + cmd.delta + count) % count
                setCurrentPageIndex(target)
                if (es) "Página ${target + 1}" else "Page ${target + 1}"
            }
            is ParsedVoiceCommand.SetGaugeSkin -> {
                setGaugeSkin(cmd.skin)
                if (es) "Reloj ${cmd.skin.title}" else "Gauge ${cmd.skin.title}"
            }
            is ParsedVoiceCommand.SetGlassStyle -> {
                setGlassStyle(cmd.style)
                if (es) "Cristal ${cmd.style.title}" else "Glass ${cmd.style.title}"
            }
            is ParsedVoiceCommand.SetAccentPreset -> {
                setAccentPreset(cmd.preset)
                if (es) "Color ${cmd.preset.title}" else "Accent ${cmd.preset.title}"
            }
            is ParsedVoiceCommand.SetWallpaper -> {
                setWallpaperTheme(cmd.theme)
                if (es) "Fondo ${cmd.theme.title}" else "Wallpaper ${cmd.theme.title}"
            }
            is ParsedVoiceCommand.SelectSilhouette -> {
                val next = if (cmd.cycleNext || cmd.silhouette == null) {
                    val entries = VehicleSilhouette.entries
                    entries[(entries.indexOf(s.vehicleSilhouette) + 1) % entries.size]
                } else cmd.silhouette
                setVehicleSilhouette(next)
                if (es) "Silueta ${next.label(true)}" else "Silhouette ${next.label(false)}"
            }
            is ParsedVoiceCommand.SetEqPreset -> {
                selectEqPreset(cmd.preset)
                if (es) "Ecualizador ${cmd.preset.title}" else "EQ ${cmd.preset.title}"
            }
            is ParsedVoiceCommand.SetBassBoost -> {
                setBassBoostStrength(cmd.strength)
                val pct = cmd.strength / 10
                if (es) "Bajos al $pct por ciento" else "Bass boost $pct%"
            }
            is ParsedVoiceCommand.SetSpeedLimit -> {
                setSpeedLimitThreshold(cmd.limitKmh)
                if (cmd.limitKmh <= 0) {
                    if (es) "Límite de velocidad desactivado" else "Speed limit disabled"
                } else {
                    if (es) "Límite en ${cmd.limitKmh} kilómetros por hora" else "Speed limit set to ${cmd.limitKmh}"
                }
            }
            is ParsedVoiceCommand.SetDynamicsDirection -> {
                setDynamicsDirectionOverride(cmd.direction)
                if (es) "Dinámica ${cmd.direction.label}" else "Dynamics ${cmd.direction.label}"
            }
            is ParsedVoiceCommand.SetAppLanguage -> {
                setAppLanguage(cmd.appLanguage)
                when (cmd.appLanguage) {
                    AppLanguage.SPANISH -> "Idioma cambiado a español"
                    AppLanguage.ENGLISH -> "Language switched to English"
                    AppLanguage.SYSTEM -> if (es) "Idioma automático" else "Auto system language"
                }
            }
            is ParsedVoiceCommand.DisableAssistant -> {
                setAssistantEnabled(false)
                if (es) "Cole Assistant desactivado" else "Cole Assistant disabled"
            }
            is ParsedVoiceCommand.ToggleRaveCave -> {
                if (cmd.enable && !s.isRaveCaveAllowed) {
                    if (es) "Rave Cave solo funciona estacionado" else "Rave Cave is parked-only"
                } else {
                    toggleRaveCave(cmd.enable)
                    if (cmd.enable) (if (es) "Rave Cave activado" else "Rave Cave active")
                    else (if (es) "Saliendo de Rave Cave" else "Exiting Rave Cave")
                }
            }
            is ParsedVoiceCommand.ToggleSetting -> {
                when (cmd.key) {
                    ToggleSettingKey.IMMERSIVE_MODE -> if (s.immersiveModeEnabled != cmd.enabled) toggleImmersiveMode()
                    ToggleSettingKey.HUD_MIRROR -> if (s.isHudMirrored != cmd.enabled) toggleHudMirrored()
                    ToggleSettingKey.AUTO_BRIGHTNESS -> if (s.autoBrightnessEnabled != cmd.enabled) toggleAutoBrightness()
                    ToggleSettingKey.NIGHT_DIMMER -> if (s.isNightDimmerActive != cmd.enabled) toggleNightDimmer()
                    ToggleSettingKey.TUNNEL_AUTO_DARK -> if (s.tunnelAutoDarkEnabled != cmd.enabled) toggleTunnelAutoDark()
                    ToggleSettingKey.GPS_SMOOTHING -> if (s.gpsSmoothingEnabled != cmd.enabled) toggleGpsSmoothing()
                    ToggleSettingKey.DRIVER_LOCK -> if (s.smartDriverLockEnabled != cmd.enabled) toggleSmartDriverLock()
                    ToggleSettingKey.SPEED_LIMIT_SOUND -> if (s.speedLimitAudioAlertEnabled != cmd.enabled) toggleSpeedLimitAudioAlert()
                    ToggleSettingKey.SPEED_ADAPTIVE_VOLUME -> if (s.speedAdaptiveVolumeEnabled != cmd.enabled) toggleSpeedAdaptiveVolume()
                    ToggleSettingKey.HIDE_SPARK_ICONS -> setHideSparkGtIcons(cmd.enabled)
                    ToggleSettingKey.TTS_CONFIRMATION -> if (VoiceAssistantBus.uiState.value.ttsConfirmationEnabled != cmd.enabled) toggleVoiceTtsConfirmation()
                    ToggleSettingKey.WAKE_WORD -> if (VoiceAssistantBus.uiState.value.isEnabled != cmd.enabled) toggleVoiceWakeEnabled()
                }
                if (es) {
                    if (cmd.enabled) "Activado" else "Desactivado"
                } else {
                    if (cmd.enabled) "Enabled" else "Disabled"
                }
            }
            is ParsedVoiceCommand.CockpitAction -> {
                when (cmd.action) {
                    CockpitUiActionType.OPEN_DRAWER -> { setAppDrawerOpen(true); if (es) "Abriendo aplicaciones" else "Opening apps" }
                    CockpitUiActionType.CLOSE_DRAWER -> { setAppDrawerOpen(false); if (es) "Aplicaciones cerradas" else "Apps closed" }
                    CockpitUiActionType.OPEN_SETTINGS -> { setPersonalizeOpen(true); if (es) "Abriendo ajustes" else "Opening settings" }
                    CockpitUiActionType.CLOSE_SETTINGS -> { setPersonalizeOpen(false); if (es) "Ajustes cerrados" else "Settings closed" }
                    CockpitUiActionType.OPEN_CARD_EDITOR -> { setCardSelectorOpen(true); if (es) "Abriendo selector de tarjetas" else "Opening card editor" }
                    CockpitUiActionType.CLOSE_CARD_EDITOR -> { setCardSelectorOpen(false); if (es) "Selector cerrado" else "Card editor closed" }
                    CockpitUiActionType.OPEN_SPEED_LIMIT_DIALOG -> { setSpeedLimitDialogOpen(true); if (es) "Abriendo límite de velocidad" else "Opening speed limit" }
                    CockpitUiActionType.OPEN_EQUALIZER -> { setEqualizerOpen(true); if (es) "Abriendo ecualizador" else "Opening equalizer" }
                    CockpitUiActionType.CLOSE_EQUALIZER -> { setEqualizerOpen(false); if (es) "Ecualizador cerrado" else "Equalizer closed" }
                    CockpitUiActionType.CLEAN_SCREEN_ON -> { setScreenCleanMode(true); if (es) "Modo limpieza activo" else "Screen clean active" }
                    CockpitUiActionType.CLEAN_SCREEN_OFF -> { setScreenCleanMode(false); if (es) "Saliendo de limpieza" else "Exiting screen clean" }
                    CockpitUiActionType.SAVE_PARKING_PIN -> {
                        val lat = s.gpsStats.latitude
                        val lon = s.gpsStats.longitude
                        if (lat != null && lon != null) {
                            val now = System.currentTimeMillis()
                            _uiState.update { it.copy(autoParkingPinLat = lat, autoParkingPinLon = lon, autoParkingPinTimeMs = now) }
                            viewModelScope.launch { preferencesManager.saveAutoParkingPin(lat, lon, now) }
                            if (es) "Parqueo guardado" else "Parking spot saved"
                        } else {
                            if (es) "Sin señal GPS para guardar parqueo" else "No GPS fix to save parking"
                        }
                    }
                    CockpitUiActionType.CLEAR_PARKING_PIN -> { clearAutoParkingPin(); if (es) "Parqueo borrado" else "Parking pin cleared" }
                    CockpitUiActionType.CALIBRATE_IMU -> { calibrateVehicleSensors(); if (es) "Sensores calibrados en cero" else "IMU sensors zeroed" }
                    CockpitUiActionType.RESET_TRIP -> { resetTripComputer(); if (es) "Viaje reiniciado" else "Trip computer reset" }
                    CockpitUiActionType.CLEAR_PARK_ALERTS -> { dismissParkWatchAlert(); if (es) "Alertas de parqueo limpiadas" else "Park alerts cleared" }
                    CockpitUiActionType.TRIM_RAM -> { trimMemoryNow(); if (es) "Memoria optimizada" else "Memory cleaned" }
                    CockpitUiActionType.CHECK_OTA -> { checkOtaUpdatesNow(); if (es) "Buscando actualizaciones" else "Checking for updates" }
                    CockpitUiActionType.REFRESH_DASHBEAT -> { syncDashBeatNow(); if (es) "Sincronizando DashBeat" else "Syncing DashBeat" }
                    CockpitUiActionType.OPEN_DASHBEAT -> { openDashBeatApp(); if (es) "Abriendo DashBeat" else "Opening DashBeat" }
                    CockpitUiActionType.SCALE_UP -> { setUiScaleFactor((s.uiScaleFactor + 0.08f).coerceAtMost(1.30f)); if (es) "Interfaz ampliada" else "UI enlarged" }
                    CockpitUiActionType.SCALE_DOWN -> { setUiScaleFactor((s.uiScaleFactor - 0.08f).coerceAtLeast(0.80f)); if (es) "Interfaz reducida" else "UI scaled down" }
                    CockpitUiActionType.SCALE_RESET -> { setUiScaleFactor(1.0f); if (es) "Escala normal" else "UI scale reset" }
                    CockpitUiActionType.SYNC_PASSENGER_OVERRIDE -> { unlockPassengerOverride(); if (es) "Modo pasajero activo" else "Passenger mode active" }
                    CockpitUiActionType.FOCUS_SPEEDOMETER -> { focusCard(CockpitCardType.SPEEDOMETER); if (es) "Mostrando velocímetro" else "Showing speedometer" }
                    CockpitUiActionType.FOCUS_DYNAMICS -> { focusCard(CockpitCardType.SPARK_DYNAMICS); if (es) "Mostrando dinámica" else "Showing dynamics" }
                    CockpitUiActionType.FOCUS_COMPASS -> { focusCard(CockpitCardType.GNSS_COMPASS); if (es) "Mostrando brújula" else "Showing compass" }
                    CockpitUiActionType.FOCUS_TRIP -> { focusCard(CockpitCardType.TRIP_COMPUTER); if (es) "Mostrando viaje" else "Showing trip computer" }
                }
            }
            is ParsedVoiceCommand.QueryStatus -> {
                when (cmd.queryType) {
                    StatusQueryType.SPEED -> if (es) "Vas a ${s.currentSpeedKmh} kilómetros por hora" else "Speed is ${s.currentSpeedKmh} km/h"
                    StatusQueryType.MAX_SPEED -> if (es) "Máxima de ${s.maxSpeedKmhFormatted} kilómetros por hora" else "Max speed ${s.maxSpeedKmhFormatted} km/h"
                    StatusQueryType.AVG_SPEED -> if (es) "Promedio de ${s.averageTripSpeedKmh} kilómetros por hora" else "Average speed ${s.averageTripSpeedKmh} km/h"
                    StatusQueryType.TRIP_DISTANCE -> if (es) "Has recorrido ${s.tripDistanceFormatted}" else "Trip distance is ${s.tripDistanceFormatted}"
                    StatusQueryType.TIME -> {
                        val fmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                        if (es) "Son las $fmt" else "It is $fmt"
                    }
                    StatusQueryType.DATE -> {
                        val loc = if (es) Locale("es", "CO") else Locale.US
                        val fmt = SimpleDateFormat("EEEE d MMMM", loc).format(Date())
                        if (es) "Hoy es $fmt" else "Today is $fmt"
                    }
                    StatusQueryType.HEADING -> if (es) "Rumbo ${s.gpsStats.headingFormatted}" else "Heading ${s.gpsStats.headingFormatted}"
                    StatusQueryType.ALTITUDE -> {
                        val alt = s.gpsStats.altitudeMeters?.toInt()
                        if (alt != null) (if (es) "Altitud de $alt metros" else "Altitude $alt meters")
                        else (if (es) "Sin altitud GPS aún" else "Altitude unavailable")
                    }
                    StatusQueryType.SATELLITES -> if (es) "${s.gpsStats.satellitesUsedInFix} satélites fijos de ${s.gpsStats.satellitesCount}" else "${s.gpsStats.satellitesUsedInFix} of ${s.gpsStats.satellitesCount} satellites locked"
                    StatusQueryType.PICO_PLACA -> s.picoPlacaStatus.badgeText
                    StatusQueryType.ECO_SCORE -> if (es) "Puntaje de manejo ${s.tripSmoothnessScore} sobre 100" else "Eco score ${s.tripSmoothnessScore} of 100"
                    StatusQueryType.SUNSET -> if (es) "Amanece ${s.solarSchedule.sunriseTimeFormatted} y anochece ${s.solarSchedule.sunsetTimeFormatted}" else "Sunrise ${s.solarSchedule.sunriseTimeFormatted}, sunset ${s.solarSchedule.sunsetTimeFormatted}"
                    StatusQueryType.RAM -> if (es) "${s.ramStats.availableRamMb} megas libres" else "${s.ramStats.availableRamMb} MB free RAM"
                    StatusQueryType.VOLUME -> {
                        val pct = (s.volumeLevel * 100f).toInt()
                        if (es) "Volumen al $pct por ciento" else "Volume is $pct percent"
                    }
                    StatusQueryType.SPEED_LIMIT -> if (s.speedLimitThresholdKmh > 0) (if (es) "Límite en ${s.speedLimitThresholdKmh}" else "Limit ${s.speedLimitThresholdKmh} km/h") else (if (es) "Límite apagado" else "Limit off")
                    StatusQueryType.SLOPE -> {
                        val p = s.vehicleAttitude.pitchDegrees.toInt()
                        if (es) "Inclinación de $p grados" else "Road pitch $p degrees"
                    }
                    StatusQueryType.PARK_WATCH -> if (s.parkWatchBumpCount == 0) (if (es) "Sin golpes registrados" else "No bumps detected") else (if (es) "${s.parkWatchBumpCount} alertas mientras estacionado" else "${s.parkWatchBumpCount} park bump alerts")
                    StatusQueryType.VERSION -> if (es) "AeroDash versión ${otaUiState.value.selfVersionName}" else "AeroDash version ${otaUiState.value.selfVersionName}"
                    StatusQueryType.CURRENT_SONG -> if (s.dashBeatState.hasTrack) (if (es) "Suena ${s.dashBeatState.title} de ${s.dashBeatState.artist}" else "Playing ${s.dashBeatState.title} by ${s.dashBeatState.artist}") else (if (es) "No hay música reproduciéndose" else "No music playing")
                }
            }
            is ParsedVoiceCommand.OpenSystemShortcut -> {
                val action = when (cmd.kind) {
                    SystemShortcutKind.BLUETOOTH_SETTINGS -> Settings.ACTION_BLUETOOTH_SETTINGS
                    SystemShortcutKind.WIFI_SETTINGS -> Settings.ACTION_WIFI_SETTINGS
                    SystemShortcutKind.ANDROID_SETTINGS -> Settings.ACTION_SETTINGS
                    SystemShortcutKind.PHONE_DIALER -> Intent.ACTION_DIAL
                }
                try {
                    val i = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    ctx.startActivity(i)
                    if (es) "Abriendo" else "Opening"
                } catch (_: Throwable) {
                    if (es) "No disponible en este equipo" else "Not available on this device"
                }
            }
            is ParsedVoiceCommand.OpenAppByName -> {
                val q = VoiceCommandParser.normalizeText(cmd.appQuery)
                val best = s.installedApps
                    .map { app -> app to VoiceCommandParser.similarityScore(q, app.name) }
                    .maxByOrNull { it.second }
                if (best != null && best.second >= 0.55f) {
                    launchInstalledApp(best.first.packageName)
                    if (es) "Abriendo ${best.first.name}" else "Opening ${best.first.name}"
                } else {
                    setAppDrawerOpen(true)
                    setAppSearchQuery(cmd.appQuery)
                    if (es) "No encontré ${cmd.appQuery}, abriendo apps" else "Couldn't find ${cmd.appQuery}, opening drawer"
                }
            }
            else -> null
        }
    }

    private fun focusCard(target: CockpitCardType) {
        val pages = uiState.value.cockpitPages
        val existingIdx = pages.indexOfFirst { target in it }
        if (existingIdx >= 0) {
            setCockpitLayoutStyle(CockpitLayoutStyle.CLASSIC_DECK)
            setCurrentPageIndex(existingIdx)
        } else {
            setCardSelectorOpen(true)
        }
    }

    fun selectEqPreset(preset: EqPreset) {
        _uiState.update { it.copy(eqPreset = preset) }
        audioEffectsHelper.applyPreset(preset)
        viewModelScope.launch {
            preferencesManager.saveEqSettings(preset, uiState.value.bassBoostStrength)
        }
    }

    fun setBassBoostStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _uiState.update { it.copy(bassBoostStrength = clamped) }
        audioEffectsHelper.applyBassBoost(clamped)
        viewModelScope.launch {
            preferencesManager.saveEqSettings(uiState.value.eqPreset, clamped)
        }
    }

    // DashBeat Exclusive Two-Way Media Controls
    fun playPauseMedia() = DashBeatBridge.playPause(getApplication())
    fun nextTrack() = DashBeatBridge.next(getApplication())
    fun previousTrack() = DashBeatBridge.previous(getApplication())
    fun seekTrackTo(posMs: Long) = DashBeatBridge.seekTo(getApplication(), posMs)
    fun toggleDashBeatShuffle() = DashBeatBridge.toggleShuffle(getApplication())
    fun cycleDashBeatRepeat() = DashBeatBridge.cycleRepeat(getApplication())

    fun syncDashBeatNow() {
        DashBeatBridge.updateInstalledFlag(getApplication())
        DashBeatBridge.requestState(getApplication())
    }

    fun openDashBeatApp(): Boolean = appManagerHelper.launchApp(DashBeatBridge.DASHBEAT_PACKAGE)

    // App Drawer, Hiding, Reordering & Custom Package Selection
    fun setAppDrawerOpen(open: Boolean) {
        _uiState.update { it.copy(isAppDrawerOpen = open) }
    }

    fun setAppSearchQuery(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun setCustomPackageInput(input: String) {
        _uiState.update { it.copy(customPackageInput = input) }
    }

    fun toggleShowHiddenInSettings() {
        _uiState.update { it.copy(showHiddenInSettings = !it.showHiddenInSettings) }
    }

    fun addCustomAppByPackageId(packageName: String) {
        val trimmed = packageName.trim()
        if (trimmed.isEmpty()) return
        val customApp = appManagerHelper.resolveCustomApp(trimmed, isPinned = true)
        dockOrderList = (dockOrderList + customApp.packageName).distinct()

        _uiState.update { state ->
            val updatedApps = (state.installedApps + customApp).distinctBy { it.packageName }
                .map { if (it.packageName == trimmed) it.copy(isHidden = false, isPinnedToDock = true) else it }
            val updatedHidden = state.hiddenPackages - trimmed
            val updatedDock = sortPinnedApps(updatedApps.filter { it.isPinnedToDock && !it.isHidden })
            state.copy(
                installedApps = updatedApps,
                hiddenPackages = updatedHidden,
                pinnedDockApps = updatedDock,
                customPackageInput = ""
            )
        }
        persistDockApps()
    }

    fun togglePinAppToDock(app: InstalledApp) {
        _uiState.update { state ->
            val nowPinned = !app.isPinnedToDock
            if (nowPinned && app.packageName !in dockOrderList) {
                dockOrderList = dockOrderList + app.packageName
            } else if (!nowPinned) {
                dockOrderList = dockOrderList - app.packageName
            }
            val updatedApps = state.installedApps.map {
                if (it.packageName == app.packageName) it.copy(isPinnedToDock = nowPinned) else it
            }
            val newPinned = sortPinnedApps(updatedApps.filter { it.isPinnedToDock && !it.isHidden })
            state.copy(installedApps = updatedApps, pinnedDockApps = newPinned)
        }
        persistDockApps()
    }

    fun toggleHideApp(packageName: String) {
        _uiState.update { state ->
            val currentlyHidden = packageName in state.hiddenPackages
            val updatedHidden = if (currentlyHidden) {
                state.hiddenPackages - packageName
            } else {
                state.hiddenPackages + packageName
            }
            val updatedApps = state.installedApps.map {
                if (it.packageName == packageName) it.copy(isHidden = !currentlyHidden) else it
            }
            val newPinned = sortPinnedApps(updatedApps.filter { it.isPinnedToDock && !it.isHidden })
            state.copy(
                installedApps = updatedApps,
                hiddenPackages = updatedHidden,
                pinnedDockApps = newPinned
            )
        }
        persistDockApps()
    }

    fun movePinnedApp(packageName: String, direction: Int) {
        val currentPinned = uiState.value.pinnedDockApps.toMutableList()
        val idx = currentPinned.indexOfFirst { it.packageName == packageName }
        val targetIdx = idx + direction
        if (idx !in currentPinned.indices || targetIdx !in currentPinned.indices) return
        val swapped = currentPinned[targetIdx]
        currentPinned[targetIdx] = currentPinned[idx]
        currentPinned[idx] = swapped
        dockOrderList = currentPinned.map { it.packageName }
        _uiState.update { it.copy(pinnedDockApps = currentPinned) }
        persistDockApps()
    }

    private fun persistDockApps() {
        val state = uiState.value
        val pinned = state.installedApps.filter { it.isPinnedToDock }.map { it.packageName }.toSet()
        val custom = state.installedApps.filter { it.isCustomAdded }.map { it.packageName }.toSet()
        val hidden = state.hiddenPackages
        val order = dockOrderList
        viewModelScope.launch {
            preferencesManager.saveDockPackages(pinned, custom, hidden, order)
        }
    }

    fun launchInstalledApp(packageName: String): Boolean = appManagerHelper.launchApp(packageName)

    override fun onCleared() {
        super.onCleared()
        volumeReceiver?.let {
            try { getApplication<Application>().applicationContext.unregisterReceiver(it) } catch (_: Throwable) {}
        }
        volumeReceiver = null
        DashBeatBridge.unregister(getApplication())
        locationManagerHelper.stopLocationUpdates()
        vehicleSensorsHelper.stop()
        audioEffectsHelper.release()
        toneGenerator?.release()
        toneGenerator = null
    }
}
