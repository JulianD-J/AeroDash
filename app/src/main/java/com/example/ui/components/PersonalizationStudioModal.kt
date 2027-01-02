package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AccentPreset
import com.example.model.AppLanguage
import com.example.model.CarStyleConfig
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.GaugeSkin
import com.example.model.GlassStyle
import com.example.model.InstalledApp
import com.example.model.LicensePlateStyle
import com.example.model.ThemeMode
import com.example.model.VehicleSilhouette
import com.example.model.VoiceAssistantUiState
import com.example.model.VoiceLocaleMode
import com.example.model.WallpaperTheme
import com.example.ota.OtaUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.LocalAeroIsSpanish
import com.example.util.PicoPlacaCity
import com.example.util.aeroString
import com.example.util.glassmorphicSurface
import com.example.util.tr

private enum class StudioTab(val titleRes: Int) {
    STYLE_COLOR(R.string.tab_style_color),
    SOLAR_SAFETY(R.string.tab_solar_safety),
    VOICE_AI(R.string.tab_voice_ai),
    HEAD_UNIT_RAM(R.string.tab_head_unit_ram),
    DOCK_APPS(R.string.tab_dock_apps),
    OTA_UPDATES(R.string.tab_ota_updates)
}

@Composable
fun PersonalizationStudioModal(
    isOpen: Boolean,
    state: DashboardState,
    voiceState: VoiceAssistantUiState,
    onSelectAccent: (AccentPreset) -> Unit,
    onSelectCustomColorArgb: (Long) -> Unit,
    onSelectWallpaper: (WallpaperTheme) -> Unit,
    onPickCustomPhoto: () -> Unit,
    onSelectGaugeSkin: (GaugeSkin) -> Unit,
    onSelectGlassStyle: (GlassStyle) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleTunnelAutoDark: () -> Unit,
    onToggleAutoBrightness: () -> Unit,
    onToggleSmartDriverLock: () -> Unit,
    onUiScaleChange: (Float) -> Unit,
    onToggleGpsSmoothing: () -> Unit,
    onToggleImmersiveMode: () -> Unit,
    onRequestHomeLauncher: () -> Unit,
    onTrimMemoryNow: () -> Unit,
    onMovePinnedApp: (String, Int) -> Unit,
    onTogglePinApp: (InstalledApp) -> Unit,
    onToggleHideApp: (String) -> Unit,
    onToggleShowHidden: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onToggleVoiceWake: () -> Unit,
    onVoiceSensitivityChange: (Float) -> Unit,
    onVoiceSensitivityCommit: () -> Unit,
    onToggleVoiceTts: () -> Unit,
    onSelectVoiceLocale: (VoiceLocaleMode) -> Unit,
    onTestVoiceCommand: () -> Unit,
    onTestTtsEngine: () -> Unit,
    onOpenSpeedLimitDialog: () -> Unit,
    onOpenCardSelector: () -> Unit,
    onSelectLayoutStyle: (CockpitLayoutStyle) -> Unit = {},
    onToggleSpeedAdaptiveVolume: () -> Unit = {},
    onUpdatePicoPlaca: (Boolean, Int?, PicoPlacaCity) -> Unit = { _, _, _ -> },
    onSaveQuickDestinations: (String, String) -> Unit = { _, _ -> },
    onRetryVoiceEngine: () -> Unit = {},
    otaState: OtaUiState = OtaUiState(),
    onOtaCheckNow: () -> Unit = {},
    onOtaForceReinstallAll: () -> Unit = {},
    onOtaInstallReadyNow: () -> Unit = {},
    onOtaRetryVersion: (String, Long) -> Unit = { _, _ -> },
    onOtaToggleSkipVersion: (String) -> Unit = {},
    onOtaSaveManifestUrl: (String) -> Result<Unit> = { Result.success(Unit) },
    onOtaResetManifestUrl: () -> Unit = {},
    onOtaClearCache: () -> Unit = {},
    onOtaClearLogs: () -> Unit = {},
    onSelectAppLanguage: (AppLanguage) -> Unit = {},
    onToggleHideSparkGtIcons: () -> Unit = {},
    onSelectVehicleSilhouette: (VehicleSilhouette) -> Unit = {},
    onToggleSmartAutoZen: () -> Unit = {},
    onToggleAssistantEnabled: () -> Unit = {},
    onUpdateCarStyle: (CarStyleConfig) -> Unit = {},
    onToggleCarSpoiler: () -> Unit = {},
    onToggleCarRoofRack: () -> Unit = {},
    onSetLicensePlate: (String, LicensePlateStyle) -> Unit = { _, _ -> },
    onToggleSynthwave: (Boolean) -> Unit = {},
    onToggleStartupAnim: (Boolean) -> Unit = {},
    onReplayStartupAnim: () -> Unit = {},
    onToggleIdleSaver: (Boolean) -> Unit = {},
    onSetIdleSaverTimeout: (Int) -> Unit = {},
    onPreviewIdleSaver: () -> Unit = {},
    onDismiss: () -> Unit
) {
    if (!isOpen) return

    var selectedTab by remember { mutableStateOf(StudioTab.STYLE_COLOR) }
    val isDark = state.isDarkThemeActive
    val isEs = LocalAeroIsSpanish.current
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .glassmorphicSurface(
                    isDark = isDark,
                    dynamicColors = state.dynamicGlassColors,
                    glassStyle = GlassStyle.SMOKED_DARK,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = aeroString(R.string.settings_header_title),
                                fontFamily = AeroHeaderFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = aeroString(R.string.settings_header_subtitle),
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenCardSelector()
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accent.copy(alpha = 0.22f),
                                contentColor = accent
                            )
                        ) {
                            Icon(Icons.Default.ViewCarousel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                aeroString(R.string.action_pages, state.cockpitPages.size),
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("personalize_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = aeroString(R.string.action_close)
                            )
                        }
                    }
                }

                // M3 Expressive Settings Category Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioTab.entries.forEach { tab ->
                        val active = selectedTab == tab
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) accent else Color(0x1CFFFFFF),
                            border = BorderStroke(1.dp, if (active) accent else Color(0x30FFFFFF)),
                            onClick = { selectedTab = tab },
                            modifier = Modifier.testTag("studio_tab_${tab.name}")
                        ) {
                            Text(
                                text = aeroString(tab.titleRes).uppercase(),
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (active) contrastOn(accent) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                // Scrollable Tab Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (selectedTab) {
                        StudioTab.STYLE_COLOR -> {
                            // 2.0.0 Quick Preferences: Language + Hide Spark GT Icons + Enable Voice Assistant
                            StudioSectionTitle(aeroString(R.string.section_language_quick))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = state.appLanguage == lang
                                    val langLabelRes = when (lang) {
                                        AppLanguage.SYSTEM -> R.string.lang_system
                                        AppLanguage.SPANISH -> R.string.lang_spanish
                                        AppLanguage.ENGLISH -> R.string.lang_english
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) accent else Color(0x18FFFFFF),
                                        border = BorderStroke(1.dp, if (selected) accent else Color(0x2EFFFFFF)),
                                        onClick = { onSelectAppLanguage(lang) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("app_language_${lang.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Language,
                                                contentDescription = null,
                                                tint = if (selected) contrastOn(accent) else accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = aeroString(langLabelRes),
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsToggleTile(
                                    title = aeroString(R.string.toggle_hide_spark_title),
                                    subtitle = aeroString(R.string.toggle_hide_spark_subtitle),
                                    checked = state.hideSparkGtIcons,
                                    onToggle = onToggleHideSparkGtIcons,
                                    accent = accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("toggle_hide_spark_gt")
                                )
                                SettingsToggleTile(
                                    title = aeroString(R.string.toggle_assistant_title),
                                    subtitle = aeroString(R.string.toggle_assistant_subtitle),
                                    checked = state.assistantEnabled,
                                    onToggle = onToggleAssistantEnabled,
                                    accent = secondary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("toggle_assistant_enabled")
                                )
                            }

                            // Smart Auto-Zen Mode Toggle (>1 min stopped or no GPS -> Zen, else Normal/Tabbed)
                            SettingsToggleTile(
                                title = tr("Smart Auto-Zen Mode", "Modo inteligente Auto-Zen"),
                                subtitle = tr(
                                    "Switches to Zen when stopped >1 min or GPS is lost; returns to Cards when driving",
                                    "Cambia a Zen si estás detenido >1 min o sin GPS; vuelve a tarjetas al conducir"
                                ),
                                checked = state.smartAutoZenEnabled,
                                onToggle = onToggleSmartAutoZen,
                                accent = Color(0xFF00E676),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("toggle_smart_auto_zen")
                            )

                            // Generic Car Silhouette Picker (Shown prominently so users can choose car themes anytime)
                            StudioSectionTitle(tr("CAR SILHOUETTE THEME", "SILUETA DE VEHÍCULO"))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VehicleSilhouette.entries.forEach { sil ->
                                    val selected = state.vehicleSilhouette == sil
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) accent.copy(alpha = 0.24f) else Color(0x16FFFFFF),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) accent else Color(0x2AFFFFFF)
                                        ),
                                        onClick = { onSelectVehicleSilhouette(sil) },
                                        modifier = Modifier
                                            .width(126.dp)
                                            .height(78.dp)
                                            .testTag("silhouette_picker_${sil.name}")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            CarSilhouetteCanvas(
                                                silhouette = sil,
                                                accentColor = if (selected) accent else accent.copy(alpha = 0.72f),
                                                secondaryColor = secondary,
                                                speedKmh = if (selected) 45 else 0,
                                                isDarkTheme = isDark,
                                                showRoadLines = false,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(42.dp)
                                            )
                                            Text(
                                                text = sil.label(isEs),
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            StudioSectionTitle(tr("CAR CUSTOMIZER & COCKPIT EXPERIENCE", "PERSONALIZAR AUTO Y EXPERIENCIA"))
                            CarCustomizerSection(
                                state = state,
                                isEs = isEs,
                                onUpdateCarStyle = onUpdateCarStyle,
                                onToggleSpoiler = onToggleCarSpoiler,
                                onToggleRoofRack = onToggleCarRoofRack,
                                onSetLicensePlate = onSetLicensePlate,
                                onToggleSynthwave = onToggleSynthwave,
                                onToggleStartupAnim = onToggleStartupAnim,
                                onReplayStartupAnim = onReplayStartupAnim,
                                onToggleIdleSaver = onToggleIdleSaver,
                                onSetIdleSaverTimeout = onSetIdleSaverTimeout,
                                onPreviewIdleSaver = onPreviewIdleSaver
                            )

                            StudioSectionTitle(aeroString(R.string.settings_layout_style))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CockpitLayoutStyle.entries.forEach { style ->
                                    val selected = state.cockpitLayoutStyle == style
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) accent.copy(alpha = 0.24f) else Color(0x16FFFFFF),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) accent else Color(0x2CFFFFFF)
                                        ),
                                        onClick = { onSelectLayoutStyle(style) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("studio_layout_${style.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = style.title,
                                                    fontFamily = AeroHeaderFont,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = if (style == CockpitLayoutStyle.STUDIO_ZEN) {
                                                        tr("Open car showcase + rail + bottom bento", "Vista abierta + barra lateral + accesos rápidos")
                                                    } else {
                                                        tr("Multi-card swipeable telemetry deck", "Panel deslizable de tarjetas de telemetría")
                                                    },
                                                    fontFamily = AeroBodyFont,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                )
                                            }
                                            if (selected) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            StudioSectionTitle(tr("ACCENT COLOR & DYNAMIC SYNC", "COLOR DE ACENTO Y SINCRONÍA"))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AccentPreset.entries.forEach { preset ->
                                    val selected = state.accentPreset == preset
                                    val swatchColor = if (preset == AccentPreset.CUSTOM_HSV) {
                                        Color(state.customAccentArgb.toInt())
                                    } else {
                                        preset.primaryColor
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) swatchColor.copy(alpha = 0.24f) else Color(0x18FFFFFF),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) swatchColor else Color(0x2CFFFFFF)
                                        ),
                                        onClick = { onSelectAccent(preset) },
                                        modifier = Modifier.testTag("accent_preset_${preset.name}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(listOf(swatchColor, preset.secondaryColor))
                                                    )
                                                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = contrastOn(swatchColor),
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = preset.title,
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // B.4 Interactive Custom HSV Color Wheel (visible whenever Custom Wheel is chosen or quick-activated)
                            HsvColorWheelPicker(
                                initialColorArgb = state.customAccentArgb,
                                onColorSelected = onSelectCustomColorArgb
                            )

                            StudioSectionTitle(tr("COCKPIT WALLPAPER", "FONDO DE CABINA"))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WallpaperTheme.entries
                                    .filter { !(state.hideSparkGtIcons && it == WallpaperTheme.SPARK_GT) }
                                    .forEach { wp ->
                                    val selected = state.activeWallpaper == wp
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selected) accent.copy(alpha = 0.22f) else Color(0x16FFFFFF),
                                        border = BorderStroke(
                                            if (selected) 2.dp else 1.dp,
                                            if (selected) accent else Color(0x2CFFFFFF)
                                        ),
                                        onClick = {
                                            if (wp == WallpaperTheme.CUSTOM_DEVICE) onPickCustomPhoto() else onSelectWallpaper(wp)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(86.dp)
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            if (wp == WallpaperTheme.SYNTHWAVE_80S) {
                                                SynthwaveHorizonCanvas(speedKmh = 0)
                                            } else if (wp.drawableResId != 0) {
                                                Image(
                                                    painter = painterResource(id = wp.drawableResId),
                                                    contentDescription = wp.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC060910)))
                                                        )
                                                )
                                            } else {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                                                }
                                            }
                                            Text(
                                                text = wp.title,
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(8.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioSectionTitle(tr("SPEEDOMETER CLUSTER", "DISEÑO DEL VELOCÍMETRO"))
                                    GaugeSkin.entries.forEach { skin ->
                                        val selected = state.gaugeSkin == skin
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) accent.copy(alpha = 0.22f) else Color(0x16FFFFFF),
                                            border = BorderStroke(1.dp, if (selected) accent else Color(0x28FFFFFF)),
                                            onClick = { onSelectGaugeSkin(skin) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column {
                                                    Text(skin.title, fontFamily = AeroHeaderFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    Text(skin.subtitle, fontFamily = AeroBodyFont, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                                }
                                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioSectionTitle(tr("GLASS SURFACE DENSITY", "ESTILO DE CRISTAL"))
                                    GlassStyle.entries.forEach { style ->
                                        val selected = state.glassStyle == style
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) accent.copy(alpha = 0.22f) else Color(0x16FFFFFF),
                                            border = BorderStroke(1.dp, if (selected) accent else Color(0x28FFFFFF)),
                                            onClick = { onSelectGlassStyle(style) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(style.title, fontFamily = AeroHeaderFont, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        StudioTab.SOLAR_SAFETY -> {
                            StudioSectionTitle(tr("CONSOLIDATED THEME & SOLAR BRIGHTNESS", "TEMA Y BRILLO SOLAR"))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    val selected = state.themeMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) accent else Color(0x1AFFFFFF),
                                        border = BorderStroke(1.dp, if (selected) accent else Color(0x30FFFFFF)),
                                        onClick = { onSelectThemeMode(mode) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = mode.label.uppercase(),
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            // Solar Sunrise/Sunset Telemetry Info Banner
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = secondary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, secondary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (state.solarSchedule.usedGpsCoordinates) "LIVE GPS SOLAR SCHEDULE" else "DEFAULT SOLAR SCHEDULE (6 AM – 6 PM)",
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            color = secondary
                                        )
                                        Text(
                                            text = "Sunrise ${state.solarSchedule.sunriseTimeFormatted} · Sunset ${state.solarSchedule.sunsetTimeFormatted}",
                                            fontFamily = AeroBodyFont,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    val lux = state.vehicleAttitude.ambientLux
                                    Text(
                                        text = if (lux != null) "LUX ${lux.toInt()}" else "BRI ${(state.solarSchedule.recommendedBrightness * 100).toInt()}%",
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = accent
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsToggleTile(
                                    title = tr("Tunnel Auto-Dark", "Modo túnel automático"),
                                    subtitle = tr("Switch to Night theme if GNSS drops > 10 km/h", "Cambia a oscuro si se pierde GPS > 10 km/h"),
                                    checked = state.tunnelAutoDarkEnabled,
                                    onToggle = onToggleTunnelAutoDark,
                                    accent = accent,
                                    modifier = Modifier.weight(1f)
                                )
                                SettingsToggleTile(
                                    title = tr("Auto-Brightness (Safe 50%–100%)", "Brillo automático (seguro 50%–100%)"),
                                    subtitle = if (state.vehicleAttitude.hasLightSensor) {
                                        tr("Light Sensor + Solar (headlight-safe)", "Sensor de luz + curva solar")
                                    } else {
                                        tr("Solar Curve >= 50% (prevents LCD cutoff)", "Curva solar >= 50% (no apaga pantalla)")
                                    },
                                    checked = state.autoBrightnessEnabled,
                                    onToggle = onToggleAutoBrightness,
                                    accent = secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            StudioSectionTitle(tr("SMART DRIVING SAFETY LOCK & SPEED ALERT", "BLOQUEO DE SEGURIDAD Y LÍMITE"))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsToggleTile(
                                    title = tr("Smart Driver Lock (Left Only > 15 km/h)", "Bloqueo inteligente (> 15 km/h)"),
                                    subtitle = tr("Locks driver edits while keeping passenger music unlocked", "Bloquea controles del conductor y deja libre la música"),
                                    checked = state.smartDriverLockEnabled,
                                    onToggle = onToggleSmartDriverLock,
                                    accent = Color(0xFFFFB300),
                                    modifier = Modifier.weight(1f)
                                )

                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0x18FFFFFF),
                                    border = BorderStroke(1.dp, Color(0x2CFFFFFF)),
                                    onClick = {
                                        onDismiss()
                                        onOpenSpeedLimitDialog()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = tr("Speed Warning Threshold", "Alerta de límite de velocidad"),
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (state.speedLimitThresholdKmh > 0) "${state.speedLimitThresholdKmh} km/h" else tr("Disabled", "Desactivada"),
                                                fontFamily = AeroBodyFont,
                                                fontSize = 10.sp,
                                                color = accent
                                            )
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = accent)
                                    }
                                }
                            }

                            StudioSectionTitle(tr("HIGHWAY AUTO-VOL, PICO Y PLACA & MAGIC EARTH", "VOLUMEN AUTO, PICO Y PLACA Y MAPAS"))
                            SettingsToggleTile(
                                title = tr("Speed-Adaptive Cabin Volume", "Volumen automático según velocidad"),
                                subtitle = tr("Boosts +1 step above 65 km/h & softens below 40 km/h", "Sube +1 paso sobre 65 km/h y suaviza bajo 40 km/h"),
                                checked = state.speedAdaptiveVolumeEnabled,
                                onToggle = onToggleSpeedAdaptiveVolume,
                                accent = secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("speed_auto_vol_toggle")
                            )

                            // Colombian Pico y Placa Configurator
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x18FFFFFF),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "PICO Y PLACA GUARD (COLOMBIA)",
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = state.picoPlacaStatus.detailText,
                                                fontFamily = AeroBodyFont,
                                                fontSize = 10.sp,
                                                color = if (state.picoPlacaStatus.isRestrictedToday) Color(0xFFFF5252) else accent
                                            )
                                        }
                                        Switch(
                                            checked = state.picoPlacaEnabled,
                                            onCheckedChange = { enabled ->
                                                onUpdatePicoPlaca(enabled, state.plateLastDigit, state.picoPlacaCity)
                                            }
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        (0..9).forEach { digit ->
                                            val selected = state.plateLastDigit == digit
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) accent else Color(0x1EFFFFFF),
                                                border = BorderStroke(1.dp, if (selected) accent else Color(0x30FFFFFF)),
                                                onClick = { onUpdatePicoPlaca(state.picoPlacaEnabled, digit, state.picoPlacaCity) },
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .testTag("plate_digit_$digit")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "$digit",
                                                        fontFamily = AeroHeaderFont,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PicoPlacaCity.entries.forEach { city ->
                                            val active = state.picoPlacaCity == city
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (active) secondary.copy(alpha = 0.28f) else Color(0x16FFFFFF),
                                                border = BorderStroke(1.dp, if (active) secondary else Color(0x28FFFFFF)),
                                                onClick = { onUpdatePicoPlaca(state.picoPlacaEnabled, state.plateLastDigit, city) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = city.label,
                                                        fontFamily = AeroHeaderFont,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Magic Earth Home & Work Quick Destinations
                            var homeInput by remember(state.homeDestinationQuery) { mutableStateOf(state.homeDestinationQuery) }
                            var workInput by remember(state.workDestinationQuery) { mutableStateOf(state.workDestinationQuery) }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color(0x18FFFFFF),
                                border = BorderStroke(1.dp, Color(0x2CFFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = tr("MAGIC EARTH 1-TAP PRESETS (HOME / WORK)", "ACCESOS RÁPIDOS MAGIC EARTH (CASA / TRABAJO)"),
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = homeInput,
                                            onValueChange = { homeInput = it },
                                            label = { Text(tr("Home address or search", "Dirección de casa o búsqueda"), fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = workInput,
                                            onValueChange = { workInput = it },
                                            label = { Text(tr("Work address or search", "Dirección de trabajo o búsqueda"), fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Button(
                                        onClick = { onSaveQuickDestinations(homeInput, workInput) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text(aeroString(R.string.settings_save_destinations), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }

                        StudioTab.VOICE_AI -> {
                            VoiceSettingsTab(
                                state = state,
                                voiceState = voiceState,
                                assistantEnabled = state.assistantEnabled,
                                onToggleAssistantEnabled = onToggleAssistantEnabled,
                                onRequestMicPermission = onRequestMicPermission,
                                onToggleVoiceWake = onToggleVoiceWake,
                                onSensitivityChange = onVoiceSensitivityChange,
                                onSensitivityChangeFinished = onVoiceSensitivityCommit,
                                onToggleTtsConfirmation = onToggleVoiceTts,
                                onSelectLocaleMode = onSelectVoiceLocale,
                                onTestVoiceCommand = {
                                    onDismiss()
                                    onTestVoiceCommand()
                                },
                                onTestTtsEngine = onTestTtsEngine,
                                onRetryVoiceEngine = onRetryVoiceEngine
                            )
                        }

                        StudioTab.HEAD_UNIT_RAM -> {
                            SettingsHeadUnitTab(
                                state = state,
                                onUiScaleChange = onUiScaleChange,
                                onToggleGpsSmoothing = onToggleGpsSmoothing,
                                onToggleImmersiveMode = onToggleImmersiveMode,
                                onRequestHomeLauncher = onRequestHomeLauncher,
                                onTrimMemoryNow = onTrimMemoryNow
                            )
                        }

                        StudioTab.DOCK_APPS -> {
                            SettingsAppsDockTab(
                                state = state,
                                onMovePinnedApp = onMovePinnedApp,
                                onTogglePinApp = onTogglePinApp,
                                onToggleHideApp = onToggleHideApp,
                                onToggleShowHidden = onToggleShowHidden
                            )
                        }

                        StudioTab.OTA_UPDATES -> {
                            OtaAdminSettingsTab(
                                otaState = otaState,
                                accentColor = accent,
                                onCheckNow = onOtaCheckNow,
                                onForceReinstallAll = onOtaForceReinstallAll,
                                onInstallReadyNow = onOtaInstallReadyNow,
                                onRetryVersion = onOtaRetryVersion,
                                onToggleSkipVersion = onOtaToggleSkipVersion,
                                onSaveManifestUrl = onOtaSaveManifestUrl,
                                onResetManifestUrl = onOtaResetManifestUrl,
                                onClearCache = onOtaClearCache,
                                onClearLogs = onOtaClearLogs
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSectionTitle(title: String) {
    Text(
        text = title,
        fontFamily = AeroHeaderFont,
        fontSize = 11.sp,
        fontWeight = FontWeight.Black,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
        letterSpacing = 0.9.sp
    )
}
