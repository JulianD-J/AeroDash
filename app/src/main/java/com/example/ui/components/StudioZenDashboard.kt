package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.DriveMoodMode
import com.example.model.ThemeMode
import com.example.model.VoiceAssistantState
import com.example.model.VoiceAssistantUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.TunnelAlertColor
import com.example.ui.theme.contrastOn
import com.example.util.NavPresetKind
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 2026 Premium "Studio Zen + Split Horizon" Launcher Home.
 * Inspired by flagship Zeekr/BYD/Tesla open studio spaces:
 * - Slim 64dp Driver Thumb Rail on the left
 * - Unboxed Chevrolet Spark GT floating centerpiece with live IMU pitch, speed horizon & brake halo
 * - Stacked digital clock + live speed on left; borderless spinning DashBeat vinyl disc on right
 * - 4-Tile Bento Strip along bottom (Magic Earth Nav, Telemetry/Park Watch, Cabin Volume, Quick Apps)
 */
@Composable
fun StudioZenDashboard(
    state: DashboardState,
    voiceState: VoiceAssistantUiState,
    dashBeatAlbumArt: Bitmap?,
    isCompact: Boolean,
    isNarrow: Boolean,
    onSwitchLayoutStyle: (CockpitLayoutStyle) -> Unit,
    onSelectDriveMood: (DriveMoodMode) -> Unit,
    onCycleThemeMode: () -> Unit,
    onToggleNightDimmer: () -> Unit,
    onEnableScreenClean: () -> Unit,
    onUnlockPassengerOverride: () -> Unit,
    onTriggerVoice: () -> Unit,
    onOpenPersonalizeStudio: () -> Unit,
    onOpenCardSelector: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenDashBeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleRaveCave: () -> Unit,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onPreviousTrack: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    onLaunchMagicEarth: (NavPresetKind) -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenDynamicsPage: () -> Unit,
    onDismissParkWatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent by animateColorAsState(
        targetValue = when (state.driveMoodMode) {
            DriveMoodMode.ECO -> Color(0xFF00E676)
            DriveMoodMode.SPORT_GT -> Color(0xFFFF3D57)
            DriveMoodMode.NIGHT_CRUISE -> Color(0xFF38BDF8)
            DriveMoodMode.CITY -> state.dynamicGlassColors.primaryAccent
        },
        animationSpec = tween(420),
        label = "zen_mood_accent"
    )
    val secondary = state.dynamicGlassColors.secondaryAccent
    val isDriverLocked = state.isDriverSideLocked

    var hourStr by remember { mutableStateOf("10") }
    var minStr by remember { mutableStateOf("31") }
    var dateStr by remember { mutableStateOf("hoy") }
    LaunchedEffect(Unit) {
        val hhFmt = SimpleDateFormat("HH", Locale.getDefault())
        val mmFmt = SimpleDateFormat("mm", Locale.getDefault())
        val dtFmt = SimpleDateFormat("EEE · MMM d", Locale.getDefault())
        while (true) {
            val now = Date()
            hourStr = hhFmt.format(now)
            minStr = mmFmt.format(now)
            dateStr = dtFmt.format(now)
            delay(1000L)
        }
    }

    val inf = rememberInfiniteTransition(label = "zen_ambient")
    val roadFlow by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (state.currentSpeedKmh > 40) 650 else if (state.currentSpeedKmh > 5) 1100 else 2800,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "zen_road_flow"
    )
    val vinylAngle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "zen_vinyl_spin"
    )
    val colePulse by inf.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "zen_cole_pulse"
    )

    val carPitchRot by animateFloatAsState(
        targetValue = (-state.vehicleAttitude.pitchDegrees.coerceIn(-12f, 12f) * 0.45f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "zen_car_pitch"
    )
    val isBraking = state.vehicleAttitude.longitudinalAccelMps2 < -1.2f
    val brakeGlowAlpha by animateFloatAsState(
        targetValue = if (isBraking) 0.92f else 0.20f,
        animationSpec = tween(220),
        label = "zen_brake_glow"
    )

    val textPrimary = if (isDark) Color(0xFFF3F7FF) else Color(0xFF0E1726)
    val textMuted = if (isDark) Color(0xFFB3C3DC) else Color(0xFF475569)
    val tileSurface = if (isDark) Color(0xBC0F192B) else Color(0xE6FFFFFF)
    val tileBorder = if (isDark) accent.copy(alpha = 0.28f) else Color(0x280F172A)

    Row(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_zen_dashboard"),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. SLIM DRIVER THUMB RAIL (64dp)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (isDark) Color(0xCC0A1220) else Color(0xE8F8FAFC),
            border = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.14f) else Color(0x220F172A)),
            modifier = Modifier
                .fillMaxHeight()
                .width(if (isCompact) 58.dp else 66.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RailIconButton(
                        icon = Icons.Default.Apps,
                        contentDescription = "All Apps",
                        tint = accent,
                        container = accent.copy(alpha = 0.16f),
                        onClick = onOpenAppDrawer,
                        modifier = Modifier.testTag("zen_rail_apps")
                    )
                    RailIconButton(
                        icon = Icons.Default.Navigation,
                        contentDescription = "Open Magic Earth",
                        tint = Color(0xFF10B981),
                        container = Color(0xFF10B981).copy(alpha = 0.16f),
                        onClick = { onLaunchMagicEarth(NavPresetKind.OPEN_MAPS) },
                        modifier = Modifier.testTag("zen_rail_magic_earth")
                    )
                    RailIconButton(
                        icon = Icons.Default.MusicNote,
                        contentDescription = "Open DashBeat",
                        tint = secondary,
                        container = secondary.copy(alpha = 0.16f),
                        onClick = onOpenDashBeat,
                        modifier = Modifier.testTag("zen_rail_dashbeat")
                    )
                    RailIconButton(
                        icon = Icons.Default.AutoAwesome,
                        contentDescription = "Parked Rave Cave",
                        tint = if (state.isRaveCaveAllowed) Color(0xFFE040FB) else textMuted.copy(alpha = 0.45f),
                        container = if (state.isRaveCaveActive) Color(0x44E040FB) else Color.Transparent,
                        onClick = onToggleRaveCave,
                        modifier = Modifier.testTag("zen_rail_rave_cave")
                    )
                    RailIconButton(
                        icon = if (isDriverLocked) Icons.Default.Lock else Icons.Default.Tune,
                        contentDescription = "Settings Studio",
                        tint = if (isDriverLocked) Color(0xFFFFB300) else textPrimary,
                        container = if (isDriverLocked) Color(0x22FFB300) else Color.Transparent,
                        onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                        modifier = Modifier.testTag("zen_rail_settings")
                    )
                }

                // Bottom Pulsing Cole Orb
                val orbColor = when (voiceState.state) {
                    VoiceAssistantState.LISTENING_WAKE_WORD -> Color(0xFF00E676)
                    VoiceAssistantState.LISTENING_COMMAND,
                    VoiceAssistantState.SPEAKING_TTS_RESPONSE -> accent
                    else -> Color(0xFF38BDF8)
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = colePulse
                            scaleY = colePulse
                        }
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(orbColor.copy(alpha = 0.38f), orbColor.copy(alpha = 0.12f))))
                        .border(2.dp, orbColor, CircleShape)
                        .clickable { onTriggerVoice() }
                        .testTag("zen_cole_orb"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceState.hasMicPermission) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = "Hey Cole Voice Assistant",
                        tint = orbColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 2. MAIN STUDIO ZEN WORKSPACE
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
        ) {
            // 2A. Minimal Top Cockpit Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Layout Toggle -> Switch to Telemetry Deck
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tileSurface,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        onClick = { onSwitchLayoutStyle(CockpitLayoutStyle.CLASSIC_DECK) },
                        modifier = Modifier.testTag("layout_switch_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Default.Dashboard, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                            Text(
                                text = "TELEMETRY DECK",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = textPrimary
                            )
                        }
                    }

                    // Drive Mood Pills
                    DriveMoodMode.entries.forEach { mood ->
                        val active = state.driveMoodMode == mood
                        val moodColor = when (mood) {
                            DriveMoodMode.ECO -> Color(0xFF00E676)
                            DriveMoodMode.CITY -> Color(0xFF00E5FF)
                            DriveMoodMode.SPORT_GT -> Color(0xFFFF3D57)
                            DriveMoodMode.NIGHT_CRUISE -> Color(0xFF818CF8)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) moodColor else tileSurface,
                            border = BorderStroke(1.dp, if (active) moodColor else tileBorder),
                            onClick = { onSelectDriveMood(mood) },
                            modifier = Modifier.testTag("drive_mood_${mood.name}")
                        ) {
                            Text(
                                text = mood.label,
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = if (active) contrastOn(moodColor) else textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Colombian Pico y Placa Live Status Pill
                    val picoColor = when {
                        !state.picoPlacaStatus.isConfigured -> textMuted
                        state.picoPlacaStatus.isRestrictedToday -> Color(0xFFFF5252)
                        else -> Color(0xFF00E676)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = picoColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, picoColor.copy(alpha = 0.50f)),
                        onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                        modifier = Modifier.testTag("pico_placa_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = picoColor, modifier = Modifier.size(13.dp))
                            Text(
                                text = state.picoPlacaStatus.badgeText,
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isDark) Color.White else textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Right-Side Passenger & Quick Utilities (Always unlocked)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedVisibility(visible = isDriverLocked) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0x28FFB300),
                            border = BorderStroke(1.dp, Color(0x99FFB300)),
                            onClick = onUnlockPassengerOverride,
                            modifier = Modifier.testTag("zen_passenger_unlock")
                        ) {
                            Text(
                                text = "PASSENGER",
                                fontFamily = AeroHeaderFont,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFB300),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    val themeColor = when {
                        state.isTunnelDetected && state.tunnelAutoDarkEnabled && state.themeMode == ThemeMode.AUTO_TUNNEL -> TunnelAlertColor
                        isDark -> accent
                        else -> Color(0xFFFF8F00)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = tileSurface,
                        border = BorderStroke(1.dp, themeColor.copy(alpha = 0.55f)),
                        onClick = onCycleThemeMode,
                        modifier = Modifier.testTag("zen_theme_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Default.DarkMode else Icons.Default.LightMode,
                                contentDescription = "Theme Mode",
                                tint = themeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            if (!isNarrow) {
                                Text(
                                    text = state.themeStatusLabel,
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = textPrimary
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleNightDimmer,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (state.isNightDimmerActive) secondary.copy(alpha = 0.28f) else tileSurface)
                            .testTag("zen_dimmer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrightnessLow,
                            contentDescription = "Anti-Glare Dimmer",
                            tint = if (state.isNightDimmerActive) secondary else textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = onEnableScreenClean,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tileSurface)
                            .testTag("zen_screen_clean_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = "Screen Clean Wipe Lock",
                            tint = textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = { if (!isDriverLocked) onOpenCardSelector() },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tileSurface)
                            .testTag("zen_cards_btn")
                    ) {
                        Icon(
                            imageVector = if (isDriverLocked) Icons.Default.Lock else Icons.Default.ViewCarousel,
                            contentDescription = "Customize Cards",
                            tint = if (isDriverLocked) Color(0xFFFFB300) else accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 2B. HERO STAGE (Open Studio Day / Neon Split Horizon Night + Car + Clock + Vinyl)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .border(1.dp, tileBorder, RoundedCornerShape(28.dp))
            ) {
                // Atmospheric Studio / Horizon Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val horizonY = size.height * 0.64f
                    if (isDark) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFF060B16), Color(0xFF0B162C), Color(0xFF070E1C))
                            )
                        )
                        // Horizon glow line
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, accent.copy(alpha = 0.85f), secondary.copy(alpha = 0.75f), Color.Transparent)
                            ),
                            start = Offset(0f, horizonY),
                            end = Offset(size.width, horizonY),
                            strokeWidth = 3f
                        )
                        // Perspective road lane lines moving subtly
                        val cx = size.width * 0.50f
                        for (lane in listOf(-0.42f, -0.18f, 0.18f, 0.42f)) {
                            drawLine(
                                color = accent.copy(alpha = 0.24f),
                                start = Offset(cx + lane * size.width * 0.16f, horizonY),
                                end = Offset(cx + lane * size.width * 0.85f, size.height),
                                strokeWidth = 2.2f
                            )
                        }
                        // Moving speed dashes
                        val dashes = 5
                        for (i in 0 until dashes) {
                            val t = ((i.toFloat() / dashes) + roadFlow) % 1f
                            val y = horizonY + (size.height - horizonY) * (t * t)
                            val halfSpan = size.width * (0.04f + t * 0.18f)
                            drawLine(
                                color = accent.copy(alpha = (0.15f + t * 0.45f)),
                                start = Offset(cx - halfSpan, y),
                                end = Offset(cx - halfSpan + 18f, y),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = accent.copy(alpha = (0.15f + t * 0.45f)),
                                start = Offset(cx + halfSpan - 18f, y),
                                end = Offset(cx + halfSpan, y),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                        }
                    } else {
                        // Airy Light Studio Backdrop inspired by Photo 3
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFFF5F8FD), Color(0xFFE7EFFA), Color(0xFFD6E3F4))
                            )
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color(0x330F172A), Color.Transparent)
                            ),
                            start = Offset(0f, horizonY + 12f),
                            end = Offset(size.width, horizonY + 12f),
                            strokeWidth = 2f
                        )
                    }

                    // Soft floor shadow directly beneath Spark GT centerpiece
                    val carCenter = Offset(size.width * 0.50f, size.height * 0.69f)
                    drawOval(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                if (isDark) accent.copy(alpha = 0.26f) else Color(0x440F172A),
                                Color.Transparent
                            ),
                            center = carCenter,
                            radius = size.width * 0.24f
                        ),
                        topLeft = Offset(carCenter.x - size.width * 0.22f, carCenter.y - 14f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.44f, 34f)
                    )

                    // Red brake taillight aura on left/rear bumper when decelerating
                    if (brakeGlowAlpha > 0.25f) {
                        val tailSpot = Offset(size.width * 0.38f, size.height * 0.54f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFF1744).copy(alpha = brakeGlowAlpha * 0.55f), Color.Transparent),
                                center = tailSpot,
                                radius = 72f
                            ),
                            radius = 72f,
                            center = tailSpot
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isCompact) 14.dp else 22.dp, vertical = if (isCompact) 10.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // LEFT HERO COLUMN: Speed + Stacked 2-Line Clock + Eco Smoothness
                    Column(
                        modifier = Modifier.weight(0.95f),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${state.currentSpeedKmh}",
                                fontFamily = AeroDisplayFont,
                                fontSize = if (isCompact) 42.sp else 54.sp,
                                fontWeight = FontWeight.Black,
                                color = if (state.isSpeedLimitExceeded) Color(0xFFFF3D57) else textPrimary,
                                lineHeight = if (isCompact) 42.sp else 54.sp
                            )
                            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                Text(
                                    text = "km/h",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = "ECO ${state.tripSmoothnessScore}%",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (state.tripSmoothnessScore >= 85) Color(0xFF00E676) else Color(0xFFFFB300)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isCompact) 4.dp else 10.dp))

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column {
                                Text(
                                    text = hourStr,
                                    fontFamily = AeroDisplayFont,
                                    fontSize = if (isCompact) 30.sp else 38.sp,
                                    fontWeight = FontWeight.Black,
                                    color = textPrimary,
                                    lineHeight = if (isCompact) 30.sp else 36.sp
                                )
                                Text(
                                    text = minStr,
                                    fontFamily = AeroDisplayFont,
                                    fontSize = if (isCompact) 30.sp else 38.sp,
                                    fontWeight = FontWeight.Black,
                                    color = textPrimary.copy(alpha = 0.88f),
                                    lineHeight = if (isCompact) 30.sp else 36.sp
                                )
                            }
                            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                                Text(
                                    text = dateStr,
                                    fontFamily = AeroBodyFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textMuted
                                )
                                Text(
                                    text = if (state.gpsStats.isLocked) "GNSS ${state.gpsStats.satellitesUsedInFix} SAT" else "GNSS SEARCHING",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                            }
                        }
                    }

                    // CENTER HERO: Open Floating Spark GT Side-Right Render
                    Box(
                        modifier = Modifier
                            .weight(1.45f)
                            .fillMaxHeight()
                            .clickable {
                                if (!state.isDynamicsSecurityBlocked) onOpenDynamicsPage()
                            }
                            .testTag("zen_spark_hero"),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.spark_gt_side_right),
                            contentDescription = "Chevrolet Spark GT Live View",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.94f)
                                .fillMaxHeight(0.86f)
                                .graphicsLayer {
                                    rotationZ = carPitchRot
                                }
                        )

                        if (state.isDynamicsSecurityBlocked) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xBB0B1220),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 4.dp)
                            ) {
                                Text(
                                    text = "DYNAMICS LOCKED > 50 KM/H",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFFFB300),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        } else if (state.vehicleAttitude.hasLiveSamples) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isDark) Color(0x880B1220) else Color(0xCCFFFFFF),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                            ) {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "PITCH %.1f° · ROLL %.1f°",
                                        state.vehicleAttitude.pitchDegrees,
                                        state.vehicleAttitude.rollDegrees
                                    ),
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = textMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // RIGHT HERO COLUMN: Spinning DashBeat Vinyl Disc + Borderless Controls
                    Column(
                        modifier = Modifier.weight(1.05f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Vinyl Disc
                        Box(
                            modifier = Modifier
                                .size(if (isCompact) 78.dp else 94.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(accent.copy(alpha = 0.25f), Color.Transparent)
                                    )
                                )
                                .clickable { onOpenDashBeat() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isCompact) 66.dp else 80.dp)
                                    .rotate(if (state.effectivePlaying) vinylAngle else 0f)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0E1420))
                                    .border(2.dp, accent.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (dashBeatAlbumArt != null) {
                                    Image(
                                        bitmap = dashBeatAlbumArt.asImageBitmap(),
                                        contentDescription = "DashBeat Album Art",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(if (isCompact) 42.dp else 52.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.album_art_synthwave_1792963386578),
                                        contentDescription = "DashBeat Vinyl",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(if (isCompact) 42.dp else 52.dp)
                                            .clip(CircleShape)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (isDark) Color(0xFF0B162C) else Color(0xFFF1F5F9))
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val track = state.effectiveTrack
                        Text(
                            text = track?.title ?: "DashBeat Ready",
                            fontFamily = AeroHeaderFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track?.artist ?: "Tap vinyl to launch music",
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        val progress = if (track != null && track.durationMs > 0L) {
                            (state.effectivePositionMs.toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = accent,
                            trackColor = textMuted.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth(0.78f)
                                .height(3.dp)
                                .clip(CircleShape)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = onPreviousTrack,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("zen_media_prev")
                            ) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = textPrimary)
                            }
                            FilledIconButton(
                                onClick = onPlayPause,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = accent,
                                    contentColor = contrastOn(accent)
                                ),
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("zen_media_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (state.effectivePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (state.effectivePlaying) "Pause" else "Play"
                                )
                            }
                            IconButton(
                                onClick = onNextTrack,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("zen_media_next")
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = textPrimary)
                            }
                        }
                    }
                }
            }

            // 2C. BOTTOM 4-TILE BENTO STRIP
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompact) 96.dp else 112.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Tile 1: Magic Earth Offline Navigation + 1-Tap Quick Chips
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = tileSurface,
                    border = BorderStroke(1.dp, tileBorder),
                    onClick = { onLaunchMagicEarth(NavPresetKind.OPEN_MAPS) },
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight()
                        .testTag("zen_bento_nav")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (state.isMagicEarthInstalled) "Magic Earth" else "Offline Nav",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = textPrimary
                                )
                            }
                            Text(
                                text = "¿A dónde?",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = Color(0xFF10B981),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ZenNavChip("Casa", Color(0xFF10B981), isDark) { onLaunchMagicEarth(NavPresetKind.HOME) }
                            ZenNavChip("Trabajo", accent, isDark) { onLaunchMagicEarth(NavPresetKind.WORK) }
                            ZenNavChip("Gas", Color(0xFFFFB300), isDark) { onLaunchMagicEarth(NavPresetKind.GAS_STATION) }
                            if (state.hasAutoParkingPin) {
                                ZenNavChip("Mi Parqueo", Color(0xFF38BDF8), isDark) { onLaunchMagicEarth(NavPresetKind.PARKING_PIN) }
                            }
                        }
                    }
                }

                // Tile 2: Trip Telemetry & Park Watch Sentinel
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = tileSurface,
                    border = BorderStroke(
                        1.dp,
                        if (state.parkWatchBumpCount > 0) Color(0xFFFFB300) else tileBorder
                    ),
                    onClick = {
                        if (state.parkWatchBumpCount > 0) onDismissParkWatch()
                        else onOpenDynamicsPage()
                    },
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .testTag("zen_bento_telemetry")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Trip & Guard",
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = textPrimary
                            )
                            Icon(
                                imageVector = if (state.parkWatchBumpCount > 0) Icons.Default.Warning else Icons.Default.Shield,
                                contentDescription = null,
                                tint = if (state.parkWatchBumpCount > 0) Color(0xFFFFB300) else accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        if (state.parkWatchBumpCount > 0) {
                            Text(
                                text = "PARK BUMP x${state.parkWatchBumpCount}",
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFB300)
                            )
                            Text(
                                text = "Tap to clear alert",
                                fontFamily = AeroBodyFont,
                                fontSize = 9.sp,
                                color = textMuted
                            )
                        } else {
                            Text(
                                text = "${state.tripDistanceFormatted} · Max ${state.maxSpeedKmhFormatted} km/h",
                                fontFamily = AeroBodyFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.isDynamicsSecurityBlocked) "Dynamics locked >50" else "Tap for Dynamics & Compass",
                                fontFamily = AeroBodyFont,
                                fontSize = 9.sp,
                                color = textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Tile 3: Cabin Volume + Auto-Vol + EQ Shortcut
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = tileSurface,
                    border = BorderStroke(1.dp, tileBorder),
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .testTag("zen_bento_volume")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = onToggleMute,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                        contentDescription = "Mute Volume",
                                        tint = if (state.isMuted) Color(0xFFFF5252) else accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = if (state.isMuted) "MUTED" else "VOL ${(state.volumeLevel * 100).toInt()}%",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = textPrimary
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = secondary.copy(alpha = 0.20f),
                                onClick = onOpenEqualizer
                            ) {
                                Text(
                                    text = if (state.speedAdaptiveVolumeEnabled) "AUTO · EQ" else "EQ",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Slider(
                            value = if (state.isMuted) 0f else state.volumeLevel,
                            onValueChange = onVolumeChange,
                            onValueChangeFinished = onVolumeChangeFinished,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = textMuted.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.height(28.dp)
                        )
                    }
                }

                // Tile 4: All Apps Bento (3 Pinned Apps + Drawer Trigger)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = tileSurface,
                    border = BorderStroke(1.dp, tileBorder),
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .testTag("zen_bento_apps")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "All Apps",
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = textPrimary
                            )
                            Text(
                                text = "MORE",
                                fontFamily = AeroHeaderFont,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = accent,
                                modifier = Modifier
                                    .clickable { onOpenAppDrawer() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val topPinned = state.pinnedDockApps.take(3)
                            topPinned.forEach { app ->
                                PinnedAppMiniBadge(
                                    name = app.name,
                                    drawable = app.icon,
                                    accent = accent,
                                    onClick = { onLaunchApp(app.packageName) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (topPinned.size < 3) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.16f))
                                        .clickable { onOpenAppDrawer() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Apps, contentDescription = "Open Drawer", tint = accent)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        onClick = onClick,
        modifier = modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ZenNavChip(
    label: String,
    color: Color,
    isDark: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.18f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.50f)),
        onClick = onClick
    ) {
        Text(
            text = label,
            fontFamily = AeroHeaderFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            color = if (isDark) Color.White else Color(0xFF0F172A),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun PinnedAppMiniBadge(
    name: String,
    drawable: Drawable?,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bmp = remember(drawable) {
        try {
            drawable?.toBitmap(64, 64)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        onClick = onClick,
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = name,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Text(
                    text = name.take(2).uppercase(),
                    fontFamily = AeroHeaderFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = accent
                )
            }
        }
    }
}
