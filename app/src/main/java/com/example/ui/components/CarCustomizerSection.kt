package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CarStyleConfig
import com.example.model.DashboardState
import com.example.model.LicensePlateStyle
import com.example.model.VehicleSilhouette
import com.example.model.WallpaperTheme
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.tr

/**
 * Modular 2.2.0 Car Customizer & Cockpit Experience panel embedded inside PersonalizationStudioModal.
 * Covers:
 * - Body paint, glass tint, rim glow, headlight temp swatches
 * - Spoiler & roof-rack toggles
 * - Custom neon license plate input & 3 plate styles
 * - Retro Synthwave 80s theme quick toggle
 * - Startup Welcome sequence toggle + replay
 * - Smart Idle Screen Saver toggle, timeout chips + preview
 */
@Composable
fun CarCustomizerSection(
    state: DashboardState,
    isEs: Boolean,
    onUpdateCarStyle: (CarStyleConfig) -> Unit,
    onToggleSpoiler: () -> Unit,
    onToggleRoofRack: () -> Unit,
    onSetLicensePlate: (String, LicensePlateStyle) -> Unit,
    onToggleSynthwave: (Boolean) -> Unit,
    onToggleStartupAnim: (Boolean) -> Unit,
    onReplayStartupAnim: () -> Unit,
    onToggleIdleSaver: (Boolean) -> Unit,
    onSetIdleSaverTimeout: (Int) -> Unit,
    onPreviewIdleSaver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val carStyle = state.carStyle

    val bodySwatches = listOf(
        0xFF1E293B to tr("Obsidian", "Obsidiana"),
        0xFF0F3D91 to tr("Cobalt", "Cobalto"),
        0xFFB91C1C to tr("Crimson", "Rojo GT"),
        0xFF065F46 to tr("Emerald", "Esmeralda"),
        0xFFD97706 to tr("Amber", "Ámbar"),
        0xFF6D28D9 to tr("Violet", "Violeta"),
        0xFF94A3B8 to tr("Titanium", "Titanio"),
        0xFFEC4899 to tr("Synth Pink", "Rosa 80s")
    )
    val glassSwatches = listOf(
        0xFF00E5FF to "Cyan",
        0xFF38BDF8 to "Ice",
        0xFF1E293B to "Limo",
        0xFFA855F7 to "Violet",
        0xFF10B981 to "Tint",
        0xFFF59E0B to "Gold"
    )
    val rimSwatches = listOf(
        0xFF00E5FF to "Cyan",
        0xFFFF2DAF to "Magenta",
        0xFFFFD600 to "Gold",
        0xFF00E676 to "Acid",
        0xFFFF3D57 to "Red",
        0xFFFFFFFF to "White"
    )
    val headlightSwatches = listOf(
        0xFFFFE082 to "3000K",
        0xFFFFFFFF to "5500K",
        0xFFB3E5FC to "Ice LED",
        0xFF00E5FF to "Neon"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Car + Plate Preview Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF090F1D),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CarSilhouetteCanvas(
                    silhouette = if (state.vehicleSilhouette == VehicleSilhouette.NONE_HORIZON) VehicleSilhouette.SPORT_COUPE else state.vehicleSilhouette,
                    accentColor = accent,
                    secondaryColor = secondary,
                    speedKmh = 35,
                    isDarkTheme = true,
                    showRoadLines = true,
                    carStyle = carStyle,
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(104.dp)
                )
                if (carStyle.licensePlateText.isNotBlank()) {
                    LicensePlateTag(
                        plateText = carStyle.licensePlateText,
                        style = carStyle.licensePlateStyle,
                        neonColor = Color(carStyle.rimGlowArgb.toInt())
                    )
                }
            }
        }

        // Paint / Glass / Rim / Headlight pickers
        ColorSwatchRow(
            title = tr("BODY PAINT", "PINTURA DE CARROCERÍA"),
            swatches = bodySwatches,
            selectedArgb = carStyle.bodyColorArgb,
            accent = accent,
            onSelect = { onUpdateCarStyle(carStyle.copy(bodyColorArgb = it)) }
        )
        ColorSwatchRow(
            title = tr("GLASS TINT", "POLARIZADO"),
            swatches = glassSwatches,
            selectedArgb = carStyle.glassTintArgb,
            accent = accent,
            onSelect = { onUpdateCarStyle(carStyle.copy(glassTintArgb = it)) }
        )
        ColorSwatchRow(
            title = tr("RIM GLOW", "BRILLO DE RINES"),
            swatches = rimSwatches,
            selectedArgb = carStyle.rimGlowArgb,
            accent = accent,
            onSelect = { onUpdateCarStyle(carStyle.copy(rimGlowArgb = it)) }
        )
        ColorSwatchRow(
            title = tr("HEADLIGHT TEMP", "TEMPERATURA DE FAROS"),
            swatches = headlightSwatches,
            selectedArgb = carStyle.headlightColorArgb,
            accent = accent,
            onSelect = { onUpdateCarStyle(carStyle.copy(headlightColorArgb = it)) }
        )

        // Spoiler & Roof-Rack toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = carStyle.hasSpoiler,
                onClick = onToggleSpoiler,
                label = {
                    Text(
                        tr("Sport Spoiler", "Alerón Sport"),
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent,
                    selectedLabelColor = contrastOn(accent)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("car_toggle_spoiler")
            )
            FilterChip(
                selected = carStyle.hasRoofRack,
                onClick = onToggleRoofRack,
                label = {
                    Text(
                        tr("Roof Rack", "Parrilla de Techo"),
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = accent,
                    selectedLabelColor = contrastOn(accent)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("car_toggle_roof_rack")
            )
        }

        // Custom License Plate Text & Style
        Text(
            text = tr("CUSTOM NEON LICENSE PLATE", "PLACA PERSONALIZADA"),
            fontFamily = AeroHeaderFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            color = accent
        )
        OutlinedTextField(
            value = carStyle.licensePlateText,
            onValueChange = { raw ->
                val clean = raw.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == ' ' }.take(10)
                onSetLicensePlate(clean, carStyle.licensePlateStyle)
            },
            placeholder = {
                Text(
                    tr("e.g. ABC-123 or SPARK GT", "Ej. ABC-123 o SPARK GT"),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = accent,
                unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("license_plate_input")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LicensePlateStyle.entries.forEach { style ->
                val selected = carStyle.licensePlateStyle == style
                FilterChip(
                    selected = selected,
                    onClick = { onSetLicensePlate(carStyle.licensePlateText, style) },
                    label = {
                        Text(
                            style.label(isEs),
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (style == LicensePlateStyle.CO_YELLOW) Color(0xFFFFD600) else accent,
                        selectedLabelColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("plate_style_${style.name}")
                )
            }
        }

        // Synthwave 80s Theme Toggle
        CompactToggleCard(
            title = tr("Retro Synthwave 80s Horizon", "Tema Retro Synthwave 80s"),
            subtitle = tr("Glowing sunset sun, wireframe mountains & neon grid", "Sol atardecer neón, montañas y grilla retro animada"),
            checked = state.activeWallpaper == WallpaperTheme.SYNTHWAVE_80S,
            accent = Color(0xFFFF2DAF),
            onToggle = { onToggleSynthwave(state.activeWallpaper != WallpaperTheme.SYNTHWAVE_80S) },
            icon = Icons.Default.AutoAwesome,
            modifier = Modifier.testTag("toggle_synthwave_80s")
        )

        // Startup Welcome Sequence Toggle + Replay
        CompactToggleCard(
            title = tr("Startup Welcome Animation", "Animación de bienvenida al iniciar"),
            subtitle = tr("Car drives in with flaring headlights & 0→220→0 sweep", "El auto entra con luces encendidas y barrido 0→220→0"),
            checked = state.startupAnimationEnabled,
            accent = accent,
            onToggle = { onToggleStartupAnim(!state.startupAnimationEnabled) },
            icon = Icons.Default.PlayArrow,
            actionLabel = tr("REPLAY", "VER"),
            onActionClick = onReplayStartupAnim,
            modifier = Modifier.testTag("toggle_startup_animation")
        )

        // Smart Idle Screen Saver Toggle + Timeout Chips + Preview
        CompactToggleCard(
            title = tr("Smart Idle Screen Saver", "Salvapantallas inteligente OLED"),
            subtitle = tr("Burn-in-safe drifting clock when parked & idle", "Reloj flotante anti-quemado cuando el auto está detenido"),
            checked = state.idleSaverEnabled,
            accent = secondary,
            onToggle = { onToggleIdleSaver(!state.idleSaverEnabled) },
            icon = Icons.Default.Bedtime,
            actionLabel = tr("PREVIEW", "PROBAR"),
            onActionClick = onPreviewIdleSaver,
            modifier = Modifier.testTag("toggle_idle_saver")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(2, 5, 10, 15).forEach { mins ->
                val selected = state.idleSaverTimeoutMinutes == mins
                FilterChip(
                    selected = selected,
                    onClick = { onSetIdleSaverTimeout(mins) },
                    label = {
                        Text(
                            "$mins min",
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = secondary,
                        selectedLabelColor = contrastOn(secondary)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("idle_timeout_${mins}m")
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    title: String,
    swatches: List<Pair<Long, String>>,
    selectedArgb: Long,
    accent: Color,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            fontFamily = AeroHeaderFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            color = accent
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            swatches.forEach { (argb, label) ->
                val color = Color(argb.toInt())
                val selected = selectedArgb == argb
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(argb) }
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.28f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = label,
                                tint = contrastOn(color),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontFamily = AeroBodyFont,
                        fontSize = 9.sp,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0x16FFFFFF),
        border = BorderStroke(1.dp, if (checked) accent.copy(alpha = 0.55f) else Color(0x28FFFFFF)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = AeroHeaderFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontFamily = AeroBodyFont,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                )
            }
            if (actionLabel != null && onActionClick != null) {
                OutlinedButton(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(actionLabel, fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
            Switch(checked = checked, onCheckedChange = { onToggle() })
        }
    }
}
