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
import com.example.model.AccentPreset
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.GaugeSkin
import com.example.model.GlassStyle
import com.example.model.InstalledApp
import com.example.model.ThemeMode
import com.example.model.VoiceAssistantUiState
import com.example.model.VoiceLocaleMode
import com.example.model.WallpaperTheme
import com.example.ota.OtaUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.PicoPlacaCity
import com.example.util.glassmorphicSurface

private enum class StudioTab(val title: String) {
    STYLE_COLOR("Style & Wheel"),
    SOLAR_SAFETY("Solar & Lock"),
    VOICE_AI("Cole Assistant"),
    HEAD_UNIT_RAM("Head-Unit & RAM"),
    DOCK_APPS("Dock & Hide"),
    OTA_UPDATES("Actualizaciones")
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
    onDismiss: () -> Unit
) {
    if (!isOpen) return

    var selectedTab by remember { mutableStateOf(StudioTab.STYLE_COLOR) }
    val isDark = state.isDarkThemeActive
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
                                text = "AERODASH SETTINGS & STUDIO",
                                fontFamily = AeroHeaderFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Theme colors, solar auto-brightness, driver lock, DPI & 4GB RAM",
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
                            Text("PAGES (${state.cockpitPages.size})", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }

                        FilledTonalIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("personalize_close_button")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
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
                                text = tab.title.uppercase(),
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = if (active) contrastOn(accent) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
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
                            StudioSectionTitle("COCKPIT HOME LAYOUT STYLE")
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
                                                        "Open car showcase + rail + bottom bento"
                                                    } else {
                                                        "Multi-card swipeable telemetry deck"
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

                            StudioSectionTitle("ACCENT COLOR & DYNAMIC SYNC")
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

                            StudioSectionTitle("COCKPIT WALLPAPER")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                WallpaperTheme.entries.forEach { wp ->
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
                                            if (wp.drawableResId != 0) {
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
                                    StudioSectionTitle("SPEEDOMETER CLUSTER")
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
                                    StudioSectionTitle("GLASS SURFACE DENSITY")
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
                            StudioSectionTitle("CONSOLIDATED THEME & SOLAR BRIGHTNESS")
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
                                    title = "Tunnel Auto-Dark",
                                    subtitle = "Switch to Night theme if GNSS drops > 10 km/h",
                                    checked = state.tunnelAutoDarkEnabled,
                                    onToggle = onToggleTunnelAutoDark,
                                    accent = accent,
                                    modifier = Modifier.weight(1f)
                                )
                                SettingsToggleTile(
                                    title = "Auto-Brightness (Safe 50%–100%)",
                                    subtitle = if (state.vehicleAttitude.hasLightSensor) "Light Sensor + Solar (headlight-safe)" else "Solar Curve >= 50% (prevents LCD cutoff)",
                                    checked = state.autoBrightnessEnabled,
                                    onToggle = onToggleAutoBrightness,
                                    accent = secondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            StudioSectionTitle("SMART DRIVING SAFETY LOCK & SPEED ALERT")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsToggleTile(
                                    title = "Smart Driver Lock (Left Only > 15 km/h)",
                                    subtitle = "Locks driver/left edits while keeping passenger music & right dock unlocked",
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
                                                text = "Speed Warning Threshold",
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (state.speedLimitThresholdKmh > 0) "${state.speedLimitThresholdKmh} km/h active" else "Disabled",
                                                fontFamily = AeroBodyFont,
                                                fontSize = 10.sp,
                                                color = accent
                                            )
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = accent)
                                    }
                                }
                            }

                            StudioSectionTitle("HIGHWAY AUTO-VOL, PICO Y PLACA & MAGIC EARTH")
                            SettingsToggleTile(
                                title = "Speed-Adaptive Cabin Volume",
                                subtitle = "Automatically boosts +1 volume step above 65 km/h & softens below 40 km/h",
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
                                        text = "MAGIC EARTH 1-TAP PRESETS (CASA / TRABAJO)",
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
                                            label = { Text("Casa / Home address or search", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = workInput,
                                            onValueChange = { workInput = it },
                                            label = { Text("Trabajo / Work address or search", fontSize = 10.sp) },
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
                                        Text("SAVE DESTINATIONS", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }

                        StudioTab.VOICE_AI -> {
                            VoiceSettingsTab(
                                state = state,
                                voiceState = voiceState,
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
