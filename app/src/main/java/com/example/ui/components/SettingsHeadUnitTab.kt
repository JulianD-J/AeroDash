package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.InstalledApp
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.aeroString
import com.example.util.tr
import kotlin.math.roundToInt

@Composable
fun SettingsHeadUnitTab(
    state: DashboardState,
    onUiScaleChange: (Float) -> Unit,
    onToggleGpsSmoothing: () -> Unit,
    onToggleImmersiveMode: () -> Unit,
    onRequestHomeLauncher: () -> Unit,
    onTrimMemoryNow: () -> Unit
) {
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val ram = state.ramStats

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // A.1 Head-Unit DPI / UI Scale Slider
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0x18FFFFFF),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = aeroString(R.string.settings_dpi_title),
                            fontFamily = AeroHeaderFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = aeroString(R.string.settings_dpi_subtitle),
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "${(state.uiScaleFactor * 100).roundToInt()}%",
                            fontFamily = AeroDisplayFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Slider(
                    value = state.uiScaleFactor,
                    onValueChange = { raw ->
                        val stepped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.80f, 1.30f)
                        onUiScaleChange(stepped)
                    },
                    valueRange = 0.80f..1.30f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    modifier = Modifier.testTag("ui_scale_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0.85f to tr("Compact", "Compacto"),
                        1.0f to tr("Standard", "Estándar"),
                        1.15f to tr("Large", "Grande"),
                        1.25f to "XL"
                    ).forEach { (factor, label) ->
                        val active = kotlin.math.abs(state.uiScaleFactor - factor) < 0.03f
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) accent else Color(0x1CFFFFFF),
                            onClick = { onUiScaleChange(factor) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$label (${(factor * 100).toInt()}%)",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // A.2 GPS Speed Smoothing + A.7 Immersive Mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsToggleTile(
                title = aeroString(R.string.settings_gps_smooth_title),
                subtitle = aeroString(R.string.settings_gps_smooth_subtitle),
                checked = state.gpsSmoothingEnabled,
                onToggle = onToggleGpsSmoothing,
                accent = accent,
                modifier = Modifier.weight(1f)
            )
            SettingsToggleTile(
                title = aeroString(R.string.settings_immersive_title),
                subtitle = aeroString(R.string.settings_immersive_subtitle),
                checked = state.immersiveModeEnabled,
                onToggle = onToggleImmersiveMode,
                accent = secondary,
                modifier = Modifier.weight(1f)
            )
        }

        // A.7 ROLE_HOME Default Launcher + D.2 4GB RAM Monitor
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Default Car Home Launcher (ROLE_HOME on API 29)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x18FFFFFF),
                border = BorderStroke(
                    1.dp,
                    if (state.isDefaultHomeLauncher) Color(0x6600E676) else accent.copy(alpha = 0.35f)
                ),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = aeroString(R.string.settings_launcher_title),
                            fontFamily = AeroHeaderFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (state.isDefaultHomeLauncher) Color(0x2800E676) else Color(0x28FFB300)
                        ) {
                            Text(
                                text = if (state.isDefaultHomeLauncher) {
                                    aeroString(R.string.settings_launcher_active)
                                } else {
                                    aeroString(R.string.settings_launcher_unset)
                                },
                                fontFamily = AeroHeaderFont,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = if (state.isDefaultHomeLauncher) Color(0xFF00E676) else Color(0xFFFFB300),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = aeroString(R.string.settings_launcher_subtitle),
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                    )
                    Button(
                        onClick = onRequestHomeLauncher,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .testTag("set_default_launcher_button")
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.isDefaultHomeLauncher) {
                                aeroString(R.string.settings_launcher_btn_active)
                            } else {
                                aeroString(R.string.settings_launcher_btn_set)
                            },
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // D.2 Head-Unit 4GB RAM Health & Trim Monitor
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x18FFFFFF),
                border = BorderStroke(1.dp, secondary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ram_monitor_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = aeroString(R.string.settings_ram_title),
                            fontFamily = AeroHeaderFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${ram.usedPercent}% ${tr("USED", "EN USO")}",
                            fontFamily = AeroDisplayFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (ram.isLowMemory) Color(0xFFFF5252) else secondary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (ram.usedPercent / 100f).coerceIn(0.02f, 1f) },
                        color = if (ram.isLowMemory) Color(0xFFFF5252) else secondary,
                        trackColor = Color(0x22FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    )
                    Text(
                        text = "${ram.usedRamMb} MB / ${ram.totalRamMb} MB · AeroDash: ${ram.appProcessMb} MB · ${tr("Free", "Libre")}: ${ram.availableRamMb} MB",
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                    FilledTonalButton(
                        onClick = onTrimMemoryNow,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = secondary.copy(alpha = 0.22f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .testTag("trim_memory_button")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aeroString(R.string.settings_ram_trim), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAppsDockTab(
    state: DashboardState,
    onMovePinnedApp: (String, Int) -> Unit,
    onTogglePinApp: (InstalledApp) -> Unit,
    onToggleHideApp: (String) -> Unit,
    onToggleShowHidden: () -> Unit
) {
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Section 1: Quick Dock Order (Move Left / Right)
        Text(
            text = aeroString(R.string.settings_dock_order, state.pinnedDockApps.size),
            fontFamily = AeroHeaderFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        )

        if (state.pinnedDockApps.isEmpty()) {
            Text(
                text = tr(
                    "No apps pinned yet. Pin apps below or from the APPS drawer.",
                    "Aún no hay apps fijadas. Fíjalas abajo o desde el cajón de apps."
                ),
                fontFamily = AeroBodyFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                state.pinnedDockApps.forEachIndexed { idx, app ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x18FFFFFF),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${app.name}",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    fontFamily = AeroBodyFont,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onMovePinnedApp(app.packageName, -1) },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = accent)
                                }
                                IconButton(
                                    onClick = { onMovePinnedApp(app.packageName, 1) },
                                    enabled = idx < state.pinnedDockApps.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = accent)
                                }
                                IconButton(onClick = { onTogglePinApp(app) }) {
                                    Icon(Icons.Default.Star, contentDescription = "Unpin", tint = Color(0xFFFFB300))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Hide / Unhide Bloatware OEM Apps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = aeroString(R.string.settings_app_visibility, state.hiddenPackages.size),
                fontFamily = AeroHeaderFont,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            )
            TextButton(onClick = onToggleShowHidden) {
                Text(
                    text = if (state.showHiddenInSettings) {
                        tr("SHOWING ALL", "MOSTRANDO TODAS")
                    } else {
                        tr("HIDDEN ONLY (${state.hiddenPackages.size})", "SOLO OCULTAS (${state.hiddenPackages.size})")
                    },
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    color = secondary
                )
            }
        }

        val listToShow = if (state.showHiddenInSettings) {
            state.installedApps
        } else {
            state.installedApps.sortedByDescending { it.isHidden }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listToShow.forEach { app ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (app.isHidden) Color(0x16FF5252) else Color(0x14FFFFFF),
                    border = BorderStroke(
                        1.dp,
                        if (app.isHidden) Color(0x44FF5252) else Color(0x24FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.name,
                                fontFamily = AeroHeaderFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (app.isHidden) 0.5f else 1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${app.category} · ${app.packageName}",
                                fontFamily = AeroBodyFont,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onTogglePinApp(app) }) {
                                Icon(
                                    imageVector = if (app.isPinnedToDock) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Pin App",
                                    tint = if (app.isPinnedToDock) Color(0xFFFFB300) else Color.Gray
                                )
                            }
                            FilledTonalButton(
                                onClick = { onToggleHideApp(app.packageName) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("hide_toggle_${app.packageName}")
                            ) {
                                Icon(
                                    imageVector = if (app.isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = if (app.isHidden) "Unhide" else "Hide",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (app.isHidden) aeroString(R.string.settings_unhide) else aeroString(R.string.settings_hide),
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsToggleTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0x18FFFFFF),
        border = BorderStroke(1.dp, if (checked) accent.copy(alpha = 0.45f) else Color(0x28FFFFFF)),
        onClick = onToggle,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = AeroHeaderFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontFamily = AeroBodyFont,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Switch(
                checked = checked,
                onCheckedChange = { onToggle() }
            )
        }
    }
}
