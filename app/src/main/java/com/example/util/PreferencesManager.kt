package com.example.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.CarStyleConfig
import com.example.model.CockpitCardType
import com.example.model.CockpitLayoutStyle
import com.example.model.DEFAULT_FAVORITE_VOICE_COMMANDS
import com.example.model.DriveMoodMode
import com.example.model.EqPreset
import com.example.model.GaugeSkin
import com.example.model.GlassStyle
import com.example.model.LicensePlateStyle
import com.example.model.ThemeMode
import com.example.model.VehicleSilhouette
import com.example.model.VoiceLocaleMode
import com.example.model.WallpaperTheme
import androidx.datastore.preferences.core.MutablePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.cockpitDataStore: DataStore<Preferences> by preferencesDataStore(name = "aerodash_cockpit_prefs")

data class SavedCockpitPreferences(
    val accentPreset: AccentPreset = AccentPreset.DYNAMIC_ALBUM_ART,
    val customAccentArgb: Long = 0xFF00E5FF,
    val themeMode: ThemeMode = ThemeMode.AUTO_TUNNEL,
    val tunnelAutoDarkEnabled: Boolean = true,
    val autoBrightnessEnabled: Boolean = false,
    val wallpaperTheme: WallpaperTheme = WallpaperTheme.SPARK_GT,
    val customWallpaperUri: String? = null,
    val gaugeSkin: GaugeSkin = GaugeSkin.GT_NEON_ARC,
    val glassStyle: GlassStyle = GlassStyle.TRANSLUCENT,
    val speedLimitKmh: Int = 100,
    val speedLimitAudioEnabled: Boolean = true,
    val eqPreset: EqPreset = EqPreset.SPARK_CLUB,
    val bassBoostStrength: Int = 450,
    val pinnedPackages: Set<String> = emptySet(),
    val customPackages: Set<String> = emptySet(),
    val hiddenPackages: Set<String> = emptySet(),
    val dockOrder: List<String> = emptyList(),
    val hasCustomizedDock: Boolean = false,
    val cockpitPages: List<List<CockpitCardType>> = CockpitCardType.DEFAULT_PAGES,
    val uiScaleFactor: Float = 1.0f,
    val gpsSmoothingEnabled: Boolean = true,
    val immersiveModeEnabled: Boolean = true,
    val smartDriverLockEnabled: Boolean = true,
    val pitchCalibrationDeg: Float = 0f,
    val rollCalibrationDeg: Float = 0f,
    val voiceWakeEnabled: Boolean = true,
    val voiceSensitivityThreshold: Float = 0.22f,
    val voiceTtsEnabled: Boolean = true,
    val voiceLocaleMode: VoiceLocaleMode = VoiceLocaleMode.SPANISH_CO,
    val cockpitLayoutStyle: CockpitLayoutStyle = CockpitLayoutStyle.STUDIO_ZEN,
    val driveMoodMode: DriveMoodMode = DriveMoodMode.CITY,
    val speedAdaptiveVolumeEnabled: Boolean = false,
    val picoPlacaEnabled: Boolean = true,
    val picoPlacaCity: PicoPlacaCity = PicoPlacaCity.BOGOTA,
    val plateLastDigit: Int? = null,
    val homeDestinationQuery: String = "",
    val workDestinationQuery: String = "",
    val autoParkingPinLat: Double? = null,
    val autoParkingPinLon: Double? = null,
    val autoParkingPinTimeMs: Long = 0L,
    val appLanguage: AppLanguage = AppLanguage.SPANISH,
    val hideSparkGtIcons: Boolean = false,
    val vehicleSilhouette: VehicleSilhouette = VehicleSilhouette.SPORT_COUPE,
    val smartAutoZenEnabled: Boolean = false,
    val assistantEnabled: Boolean = true,
    val carStyle: CarStyleConfig = CarStyleConfig(),
    val startupAnimationEnabled: Boolean = true,
    val idleSaverEnabled: Boolean = true,
    val idleSaverTimeoutMinutes: Int = 5,
    val favoriteVoiceCommandIds: List<String> = DEFAULT_FAVORITE_VOICE_COMMANDS
)

class PreferencesManager(private val context: Context) {

    private object Keys {
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_ARGB = longPreferencesKey("custom_accent_argb")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TUNNEL_AUTO_DARK = booleanPreferencesKey("tunnel_auto_dark")
        val AUTO_BRIGHTNESS = booleanPreferencesKey("auto_brightness")
        val WALLPAPER_THEME = stringPreferencesKey("wallpaper_theme")
        val CUSTOM_WALLPAPER_URI = stringPreferencesKey("custom_wallpaper_uri")
        val GAUGE_SKIN = stringPreferencesKey("gauge_skin")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val SPEED_LIMIT = intPreferencesKey("speed_limit_kmh")
        val SPEED_LIMIT_AUDIO = booleanPreferencesKey("speed_limit_audio")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val PINNED_PACKAGES = stringSetPreferencesKey("pinned_packages")
        val CUSTOM_PACKAGES = stringSetPreferencesKey("custom_packages")
        val HIDDEN_PACKAGES = stringSetPreferencesKey("hidden_packages")
        val DOCK_ORDER = stringPreferencesKey("dock_order")
        val HAS_CUSTOMIZED_DOCK = booleanPreferencesKey("has_customized_dock")
        val ACTIVE_CARDS = stringPreferencesKey("active_cockpit_cards")
        val COCKPIT_PAGES = stringPreferencesKey("cockpit_pages")
        val UI_SCALE_FACTOR = floatPreferencesKey("ui_scale_factor")
        val GPS_SMOOTHING = booleanPreferencesKey("gps_smoothing")
        val IMMERSIVE_MODE = booleanPreferencesKey("immersive_mode")
        val SMART_DRIVER_LOCK = booleanPreferencesKey("smart_driver_lock")
        val PITCH_CAL_DEG = floatPreferencesKey("pitch_cal_deg")
        val ROLL_CAL_DEG = floatPreferencesKey("roll_cal_deg")
        val VOICE_WAKE_ENABLED = booleanPreferencesKey("voice_wake_enabled")
        val VOICE_SENSITIVITY = floatPreferencesKey("voice_sensitivity_threshold")
        val VOICE_TTS_ENABLED = booleanPreferencesKey("voice_tts_enabled")
        val VOICE_LOCALE_MODE = stringPreferencesKey("voice_locale_mode")
        val COCKPIT_LAYOUT_STYLE = stringPreferencesKey("cockpit_layout_style")
        val DRIVE_MOOD_MODE = stringPreferencesKey("drive_mood_mode")
        val SPEED_ADAPTIVE_VOLUME = booleanPreferencesKey("speed_adaptive_volume")
        val PICO_PLACA_ENABLED = booleanPreferencesKey("pico_placa_enabled")
        val PICO_PLACA_CITY = stringPreferencesKey("pico_placa_city")
        val PLATE_LAST_DIGIT = intPreferencesKey("plate_last_digit")
        val HOME_DESTINATION_QUERY = stringPreferencesKey("home_destination_query")
        val WORK_DESTINATION_QUERY = stringPreferencesKey("work_destination_query")
        val AUTO_PARKING_LAT = doublePreferencesKey("auto_parking_lat")
        val AUTO_PARKING_LON = doublePreferencesKey("auto_parking_lon")
        val AUTO_PARKING_TIME_MS = longPreferencesKey("auto_parking_time_ms")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val HIDE_SPARK_GT_ICONS = booleanPreferencesKey("hide_spark_gt_icons")
        val VEHICLE_SILHOUETTE = stringPreferencesKey("vehicle_silhouette")
        val SMART_AUTO_ZEN = booleanPreferencesKey("smart_auto_zen")
        val ASSISTANT_ENABLED = booleanPreferencesKey("assistant_enabled")
        val CAR_BODY_ARGB = longPreferencesKey("car_body_argb")
        val CAR_GLASS_ARGB = longPreferencesKey("car_glass_argb")
        val CAR_RIM_ARGB = longPreferencesKey("car_rim_argb")
        val CAR_HEADLIGHT_ARGB = longPreferencesKey("car_headlight_argb")
        val CAR_HAS_SPOILER = booleanPreferencesKey("car_has_spoiler")
        val CAR_HAS_ROOF_RACK = booleanPreferencesKey("car_has_roof_rack")
        val LICENSE_PLATE_TEXT = stringPreferencesKey("license_plate_text")
        val LICENSE_PLATE_STYLE = stringPreferencesKey("license_plate_style")
        val STARTUP_ANIM_ENABLED = booleanPreferencesKey("startup_anim_enabled")
        val IDLE_SAVER_ENABLED = booleanPreferencesKey("idle_saver_enabled")
        val IDLE_SAVER_TIMEOUT_MIN = intPreferencesKey("idle_saver_timeout_min")
        val FAVORITE_VOICE_COMMANDS = stringPreferencesKey("favorite_voice_commands")
    }

    val preferencesFlow: Flow<SavedCockpitPreferences> = context.cockpitDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val parsedPages = parseCockpitPages(
                pagesRaw = prefs[Keys.COCKPIT_PAGES],
                legacyPage0Raw = prefs[Keys.ACTIVE_CARDS]
            )
            val parsedOrder = prefs[Keys.DOCK_ORDER]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
            val storedDigit = prefs[Keys.PLATE_LAST_DIGIT]?.takeIf { it in 0..9 }

            SavedCockpitPreferences(
                accentPreset = prefs[Keys.ACCENT_PRESET]?.let { enumOrDefault(it, AccentPreset.DYNAMIC_ALBUM_ART) }
                    ?: AccentPreset.DYNAMIC_ALBUM_ART,
                customAccentArgb = prefs[Keys.CUSTOM_ACCENT_ARGB] ?: 0xFF00E5FF,
                themeMode = prefs[Keys.THEME_MODE]?.let { enumOrDefault(it, ThemeMode.AUTO_TUNNEL) }
                    ?: ThemeMode.AUTO_TUNNEL,
                tunnelAutoDarkEnabled = prefs[Keys.TUNNEL_AUTO_DARK] ?: true,
                autoBrightnessEnabled = prefs[Keys.AUTO_BRIGHTNESS] ?: false,
                wallpaperTheme = prefs[Keys.WALLPAPER_THEME]?.let { enumOrDefault(it, WallpaperTheme.SPARK_GT) }
                    ?: WallpaperTheme.SPARK_GT,
                customWallpaperUri = prefs[Keys.CUSTOM_WALLPAPER_URI],
                gaugeSkin = prefs[Keys.GAUGE_SKIN]?.let { enumOrDefault(it, GaugeSkin.GT_NEON_ARC) }
                    ?: GaugeSkin.GT_NEON_ARC,
                glassStyle = prefs[Keys.GLASS_STYLE]?.let { enumOrDefault(it, GlassStyle.TRANSLUCENT) }
                    ?: GlassStyle.TRANSLUCENT,
                speedLimitKmh = prefs[Keys.SPEED_LIMIT] ?: 100,
                speedLimitAudioEnabled = prefs[Keys.SPEED_LIMIT_AUDIO] ?: true,
                eqPreset = prefs[Keys.EQ_PRESET]?.let { enumOrDefault(it, EqPreset.SPARK_CLUB) }
                    ?: EqPreset.SPARK_CLUB,
                bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 450,
                pinnedPackages = prefs[Keys.PINNED_PACKAGES] ?: emptySet(),
                customPackages = prefs[Keys.CUSTOM_PACKAGES] ?: emptySet(),
                hiddenPackages = prefs[Keys.HIDDEN_PACKAGES] ?: emptySet(),
                dockOrder = parsedOrder,
                hasCustomizedDock = prefs[Keys.HAS_CUSTOMIZED_DOCK] ?: false,
                cockpitPages = parsedPages,
                uiScaleFactor = (prefs[Keys.UI_SCALE_FACTOR] ?: 1.0f).coerceIn(0.80f, 1.30f),
                gpsSmoothingEnabled = prefs[Keys.GPS_SMOOTHING] ?: true,
                immersiveModeEnabled = prefs[Keys.IMMERSIVE_MODE] ?: true,
                smartDriverLockEnabled = prefs[Keys.SMART_DRIVER_LOCK] ?: true,
                pitchCalibrationDeg = prefs[Keys.PITCH_CAL_DEG] ?: 0f,
                rollCalibrationDeg = prefs[Keys.ROLL_CAL_DEG] ?: 0f,
                voiceWakeEnabled = prefs[Keys.VOICE_WAKE_ENABLED] ?: true,
                voiceSensitivityThreshold = (prefs[Keys.VOICE_SENSITIVITY] ?: 0.22f).coerceIn(0.15f, 0.35f),
                voiceTtsEnabled = prefs[Keys.VOICE_TTS_ENABLED] ?: true,
                voiceLocaleMode = prefs[Keys.VOICE_LOCALE_MODE]?.let { enumOrDefault(it, VoiceLocaleMode.SPANISH_CO) }
                    ?: VoiceLocaleMode.SPANISH_CO,
                cockpitLayoutStyle = prefs[Keys.COCKPIT_LAYOUT_STYLE]?.let { enumOrDefault(it, CockpitLayoutStyle.STUDIO_ZEN) }
                    ?: CockpitLayoutStyle.STUDIO_ZEN,
                driveMoodMode = prefs[Keys.DRIVE_MOOD_MODE]?.let { enumOrDefault(it, DriveMoodMode.CITY) }
                    ?: DriveMoodMode.CITY,
                speedAdaptiveVolumeEnabled = prefs[Keys.SPEED_ADAPTIVE_VOLUME] ?: false,
                picoPlacaEnabled = prefs[Keys.PICO_PLACA_ENABLED] ?: true,
                picoPlacaCity = prefs[Keys.PICO_PLACA_CITY]?.let { enumOrDefault(it, PicoPlacaCity.BOGOTA) }
                    ?: PicoPlacaCity.BOGOTA,
                plateLastDigit = storedDigit,
                homeDestinationQuery = prefs[Keys.HOME_DESTINATION_QUERY] ?: "",
                workDestinationQuery = prefs[Keys.WORK_DESTINATION_QUERY] ?: "",
                autoParkingPinLat = prefs[Keys.AUTO_PARKING_LAT],
                autoParkingPinLon = prefs[Keys.AUTO_PARKING_LON],
                autoParkingPinTimeMs = prefs[Keys.AUTO_PARKING_TIME_MS] ?: 0L,
                appLanguage = prefs[Keys.APP_LANGUAGE]?.let { enumOrDefault(it, AppLanguage.SPANISH) }
                    ?: AppLanguage.SPANISH,
                hideSparkGtIcons = prefs[Keys.HIDE_SPARK_GT_ICONS] ?: false,
                vehicleSilhouette = prefs[Keys.VEHICLE_SILHOUETTE]?.let { enumOrDefault(it, VehicleSilhouette.SPORT_COUPE) }
                    ?: VehicleSilhouette.SPORT_COUPE,
                smartAutoZenEnabled = prefs[Keys.SMART_AUTO_ZEN] ?: false,
                assistantEnabled = prefs[Keys.ASSISTANT_ENABLED] ?: true,
                carStyle = CarStyleConfig(
                    bodyColorArgb = prefs[Keys.CAR_BODY_ARGB] ?: 0xFF1E293B,
                    glassTintArgb = prefs[Keys.CAR_GLASS_ARGB] ?: 0xFF00E5FF,
                    rimGlowArgb = prefs[Keys.CAR_RIM_ARGB] ?: 0xFF00E5FF,
                    headlightColorArgb = prefs[Keys.CAR_HEADLIGHT_ARGB] ?: 0xFFE0F7FA,
                    hasSpoiler = prefs[Keys.CAR_HAS_SPOILER] ?: false,
                    hasRoofRack = prefs[Keys.CAR_HAS_ROOF_RACK] ?: false,
                    licensePlateText = (prefs[Keys.LICENSE_PLATE_TEXT] ?: "").take(10),
                    licensePlateStyle = prefs[Keys.LICENSE_PLATE_STYLE]?.let { enumOrDefault(it, LicensePlateStyle.CO_YELLOW) }
                        ?: LicensePlateStyle.CO_YELLOW
                ),
                startupAnimationEnabled = prefs[Keys.STARTUP_ANIM_ENABLED] ?: true,
                idleSaverEnabled = prefs[Keys.IDLE_SAVER_ENABLED] ?: true,
                idleSaverTimeoutMinutes = (prefs[Keys.IDLE_SAVER_TIMEOUT_MIN] ?: 5).coerceIn(1, 30),
                favoriteVoiceCommandIds = prefs[Keys.FAVORITE_VOICE_COMMANDS]
                    ?.split(",")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
                    ?.take(5)
                    ?.ifEmpty { DEFAULT_FAVORITE_VOICE_COMMANDS }
                    ?: DEFAULT_FAVORITE_VOICE_COMMANDS
            )
        }

    private fun parseCockpitPages(
        pagesRaw: String?,
        legacyPage0Raw: String?
    ): List<List<CockpitCardType>> {
        if (!pagesRaw.isNullOrBlank()) {
            val pages = pagesRaw.split("|").mapNotNull { pageStr ->
                val cards = pageStr.split(",")
                    .mapNotNull { token ->
                        try {
                            CockpitCardType.valueOf(token.trim())
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    }
                    .distinct()
                    .take(3)
                cards.takeIf { it.isNotEmpty() }
            }.take(3)
            if (pages.isNotEmpty()) return pages
        }
        if (!legacyPage0Raw.isNullOrBlank()) {
            val page0 = legacyPage0Raw.split(",")
                .mapNotNull { token ->
                    try {
                        CockpitCardType.valueOf(token.trim())
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                }
                .distinct()
                .take(3)
            if (page0.isNotEmpty()) return listOf(page0)
        }
        return CockpitCardType.DEFAULT_PAGES
    }

    suspend fun saveCockpitPages(pages: List<List<CockpitCardType>>) {
        val sanitized = pages
            .take(3)
            .mapNotNull { page -> page.distinct().take(3).takeIf { it.isNotEmpty() } }
            .ifEmpty { CockpitCardType.DEFAULT_PAGES }
        val serialized = sanitized.joinToString("|") { page ->
            page.joinToString(",") { it.name }
        }
        context.cockpitDataStore.edit {
            it[Keys.COCKPIT_PAGES] = serialized
            it[Keys.ACTIVE_CARDS] = sanitized.first().joinToString(",") { c -> c.name }
        }
    }

    suspend fun saveAccentPreset(preset: AccentPreset) {
        context.cockpitDataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun saveCustomAccentArgb(argb: Long) {
        context.cockpitDataStore.edit {
            it[Keys.CUSTOM_ACCENT_ARGB] = argb
            it[Keys.ACCENT_PRESET] = AccentPreset.CUSTOM_HSV.name
        }
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.cockpitDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun saveTunnelAutoDark(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.TUNNEL_AUTO_DARK] = enabled }
    }

    suspend fun saveAutoBrightness(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.AUTO_BRIGHTNESS] = enabled }
    }

    suspend fun saveWallpaper(theme: WallpaperTheme, customUri: String? = null) {
        context.cockpitDataStore.edit {
            it[Keys.WALLPAPER_THEME] = theme.name
            if (customUri != null) {
                it[Keys.CUSTOM_WALLPAPER_URI] = customUri
            } else {
                it.remove(Keys.CUSTOM_WALLPAPER_URI)
            }
        }
    }

    suspend fun saveGaugeSkin(skin: GaugeSkin) {
        context.cockpitDataStore.edit { it[Keys.GAUGE_SKIN] = skin.name }
    }

    suspend fun saveGlassStyle(style: GlassStyle) {
        context.cockpitDataStore.edit { it[Keys.GLASS_STYLE] = style.name }
    }

    suspend fun saveSpeedLimit(limitKmh: Int, audioEnabled: Boolean) {
        context.cockpitDataStore.edit {
            it[Keys.SPEED_LIMIT] = limitKmh
            it[Keys.SPEED_LIMIT_AUDIO] = audioEnabled
        }
    }

    suspend fun saveEqSettings(preset: EqPreset, bassBoost: Int) {
        context.cockpitDataStore.edit {
            it[Keys.EQ_PRESET] = preset.name
            it[Keys.BASS_BOOST] = bassBoost
        }
    }

    suspend fun saveDockPackages(
        pinned: Set<String>,
        custom: Set<String>,
        hidden: Set<String>,
        order: List<String>
    ) {
        context.cockpitDataStore.edit {
            it[Keys.PINNED_PACKAGES] = pinned
            it[Keys.CUSTOM_PACKAGES] = custom
            it[Keys.HIDDEN_PACKAGES] = hidden
            it[Keys.DOCK_ORDER] = order.joinToString(",")
            it[Keys.HAS_CUSTOMIZED_DOCK] = true
        }
    }

    suspend fun saveUiScaleFactor(scale: Float) {
        context.cockpitDataStore.edit { it[Keys.UI_SCALE_FACTOR] = scale.coerceIn(0.80f, 1.30f) }
    }

    suspend fun saveGpsSmoothing(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.GPS_SMOOTHING] = enabled }
    }

    suspend fun saveImmersiveMode(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.IMMERSIVE_MODE] = enabled }
    }

    suspend fun saveSmartDriverLock(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.SMART_DRIVER_LOCK] = enabled }
    }

    suspend fun saveSensorCalibration(pitchDeg: Float, rollDeg: Float) {
        context.cockpitDataStore.edit {
            it[Keys.PITCH_CAL_DEG] = pitchDeg
            it[Keys.ROLL_CAL_DEG] = rollDeg
        }
    }

    suspend fun saveVoiceWakeEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.VOICE_WAKE_ENABLED] = enabled }
    }

    suspend fun saveVoiceSensitivity(threshold: Float) {
        context.cockpitDataStore.edit { it[Keys.VOICE_SENSITIVITY] = threshold.coerceIn(0.15f, 0.35f) }
    }

    suspend fun saveVoiceTtsEnabled(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.VOICE_TTS_ENABLED] = enabled }
    }

    suspend fun saveVoiceLocaleMode(mode: VoiceLocaleMode) {
        context.cockpitDataStore.edit { it[Keys.VOICE_LOCALE_MODE] = mode.name }
    }

    suspend fun saveCockpitLayoutStyle(style: CockpitLayoutStyle) {
        context.cockpitDataStore.edit { it[Keys.COCKPIT_LAYOUT_STYLE] = style.name }
    }

    suspend fun saveDriveMoodMode(mood: DriveMoodMode) {
        context.cockpitDataStore.edit { it[Keys.DRIVE_MOOD_MODE] = mood.name }
    }

    suspend fun saveSpeedAdaptiveVolume(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.SPEED_ADAPTIVE_VOLUME] = enabled }
    }

    suspend fun savePicoPlacaConfig(enabled: Boolean, digit: Int?, city: PicoPlacaCity) {
        context.cockpitDataStore.edit {
            it[Keys.PICO_PLACA_ENABLED] = enabled
            it[Keys.PICO_PLACA_CITY] = city.name
            if (digit != null && digit in 0..9) {
                it[Keys.PLATE_LAST_DIGIT] = digit
            } else {
                it.remove(Keys.PLATE_LAST_DIGIT)
            }
        }
    }

    suspend fun saveQuickDestinations(home: String, work: String) {
        context.cockpitDataStore.edit {
            it[Keys.HOME_DESTINATION_QUERY] = home.trim()
            it[Keys.WORK_DESTINATION_QUERY] = work.trim()
        }
    }

    suspend fun saveAutoParkingPin(lat: Double?, lon: Double?, timestampMs: Long) {
        context.cockpitDataStore.edit {
            if (lat != null && lon != null) {
                it[Keys.AUTO_PARKING_LAT] = lat
                it[Keys.AUTO_PARKING_LON] = lon
                it[Keys.AUTO_PARKING_TIME_MS] = timestampMs
            } else {
                it.remove(Keys.AUTO_PARKING_LAT)
                it.remove(Keys.AUTO_PARKING_LON)
                it.remove(Keys.AUTO_PARKING_TIME_MS)
            }
        }
    }

    suspend fun saveAppLanguage(language: AppLanguage) {
        context.cockpitDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun saveHideSparkGtIcons(hidden: Boolean) {
        context.cockpitDataStore.edit { it[Keys.HIDE_SPARK_GT_ICONS] = hidden }
    }

    suspend fun saveVehicleSilhouette(silhouette: VehicleSilhouette) {
        context.cockpitDataStore.edit { it[Keys.VEHICLE_SILHOUETTE] = silhouette.name }
    }

    suspend fun saveSmartAutoZen(enabled: Boolean) {
        context.cockpitDataStore.edit { it[Keys.SMART_AUTO_ZEN] = enabled }
    }

    suspend fun saveAssistantEnabled(enabled: Boolean) {
        safeEdit { it[Keys.ASSISTANT_ENABLED] = enabled }
    }

    suspend fun saveCarStyle(style: CarStyleConfig) {
        safeEdit {
            it[Keys.CAR_BODY_ARGB] = style.bodyColorArgb
            it[Keys.CAR_GLASS_ARGB] = style.glassTintArgb
            it[Keys.CAR_RIM_ARGB] = style.rimGlowArgb
            it[Keys.CAR_HEADLIGHT_ARGB] = style.headlightColorArgb
            it[Keys.CAR_HAS_SPOILER] = style.hasSpoiler
            it[Keys.CAR_HAS_ROOF_RACK] = style.hasRoofRack
            it[Keys.LICENSE_PLATE_TEXT] = style.licensePlateText.trim().uppercase().take(10)
            it[Keys.LICENSE_PLATE_STYLE] = style.licensePlateStyle.name
        }
    }

    suspend fun saveStartupAnimationEnabled(enabled: Boolean) {
        safeEdit { it[Keys.STARTUP_ANIM_ENABLED] = enabled }
    }

    suspend fun saveIdleSaverSettings(enabled: Boolean, timeoutMinutes: Int) {
        safeEdit {
            it[Keys.IDLE_SAVER_ENABLED] = enabled
            it[Keys.IDLE_SAVER_TIMEOUT_MIN] = timeoutMinutes.coerceIn(1, 30)
        }
    }

    suspend fun saveFavoriteVoiceCommands(ids: List<String>) {
        val cleaned = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5)
        safeEdit { it[Keys.FAVORITE_VOICE_COMMANDS] = cleaned.joinToString(",") }
    }

    private suspend fun safeEdit(transform: (MutablePreferences) -> Unit) {
        try {
            context.cockpitDataStore.edit(transform)
        } catch (_: Throwable) {
            // Protect against storage-full or corrupted DataStore exceptions on OEM head units
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return try {
            enumValueOf<T>(name)
        } catch (_: IllegalArgumentException) {
            default
        }
    }
}
