package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.ThemeMode
import com.example.model.VoiceAssistantState
import com.example.model.VoiceAssistantUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.TunnelAlertColor
import com.example.ui.theme.contrastOn
import com.example.util.LocalAeroLocale
import com.example.util.aeroString
import com.example.util.glassmorphicSurface
import com.example.util.tr
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HeaderBar(
    state: DashboardState,
    voiceState: VoiceAssistantUiState,
    isCompact: Boolean,
    isNarrow: Boolean,
    onCycleThemeMode: () -> Unit,
    onToggleNightDimmer: () -> Unit,
    onTriggerVoice: () -> Unit,
    onOpenPersonalizeStudio: () -> Unit,
    onOpenCardSelector: () -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenDashBeat: () -> Unit,
    onUnlockPassengerOverride: () -> Unit,
    onSwitchToZenHero: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeLocale = LocalAeroLocale.current
    var currentTimeString by remember { mutableStateOf("") }
    var currentDateString by remember { mutableStateOf("") }

    LaunchedEffect(activeLocale) {
        val timeFormat = SimpleDateFormat("h:mm a", activeLocale)
        val dateFormat = SimpleDateFormat("EEE, MMM d", activeLocale)
        while (true) {
            val now = Date()
            currentTimeString = timeFormat.format(now).uppercase(activeLocale)
            currentDateString = dateFormat.format(now)
            delay(1000)
        }
    }

    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val isDriverLocked = state.isDriverSideLocked

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (isCompact) 56.dp else 66.dp)
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(24.dp)
            )
            .padding(horizontal = if (isCompact) 10.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // LEFT (Driver Side): 12h Clock + Spark GT Chip (Driver-Lock protected) + DashBeat Cabin Profile
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = currentTimeString.ifEmpty { "12:00 PM" },
                    fontFamily = AeroDisplayFont,
                    fontSize = if (isCompact) 18.sp else 22.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = currentDateString.ifEmpty { tr("Today", "Hoy") },
                    fontFamily = AeroBodyFont,
                    fontSize = if (isCompact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }

            if (!state.hideSparkGtIcons || isDriverLocked) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDriverLocked) Color(0x22FFB300) else accent.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (isDriverLocked) Color(0x88FFB300) else accent.copy(alpha = 0.45f)
                    ),
                    onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                    modifier = Modifier.testTag("spark_gt_studio_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!state.hideSparkGtIcons) {
                            Image(
                                painter = painterResource(id = R.drawable.spark_gt),
                                contentDescription = "Spark GT Studio",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(if (isCompact) 24.dp else 28.dp)
                                    .width(if (isCompact) 44.dp else 54.dp)
                            )
                        } else if (isDriverLocked) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = aeroString(R.string.label_driver_lock),
                                tint = Color(0xFFFFB300),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (!isNarrow && !isCompact) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isDriverLocked && !state.hideSparkGtIcons) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = aeroString(R.string.label_driver_lock),
                                        tint = Color(0xFFFFB300),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = if (isDriverLocked) aeroString(R.string.label_driver_lock) else "SPARK GT",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDriverLocked) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Live DashBeat Active Cabin Profile Pill
            val profileName = state.dashBeatState.activeProfile
            AnimatedVisibility(
                visible = !profileName.isNullOrBlank() && !isNarrow,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                val seat = state.dashBeatState.activeProfileSeat
                val label = if (!seat.isNullOrBlank()) "$profileName · $seat" else (profileName ?: "")
                Surface(
                    shape = RoundedCornerShape(50),
                    color = secondary.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, secondary.copy(alpha = 0.6f)),
                    onClick = onOpenDashBeat,
                    modifier = Modifier.testTag("dashbeat_profile_header_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AirlineSeatReclineNormal,
                            contentDescription = "Active Cabin Profile",
                            tint = secondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = label,
                            fontFamily = AeroHeaderFont,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // RIGHT (Passenger Side — Always Accessible!):
        // Passenger Unlock (if moving >15km/h), Cards Deck, Unified Theme Mode Pill, Anti-Glare Dimmer, Settings, APPS
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 7.dp)
        ) {
            // Optional Passenger Unlock pill when Smart Driver Lock is protecting the left side
            AnimatedVisibility(
                visible = isDriverLocked && !isNarrow,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally()
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0x28FFB300),
                    border = BorderStroke(1.dp, Color(0x99FFB300)),
                    onClick = onUnlockPassengerOverride,
                    modifier = Modifier.testTag("passenger_unlock_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = tr("Passenger Unlock", "Desbloquear copiloto"),
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = aeroString(R.string.label_passenger),
                            fontFamily = AeroHeaderFont,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFB300)
                        )
                    }
                }
            }

            // Hey Cole Offline Voice Mic Trigger Pill (Hidden when assistant is disabled)
            if (state.assistantEnabled) {
                val voiceListening = voiceState.state == VoiceAssistantState.LISTENING_WAKE_WORD
                val voiceColor = when {
                    voiceListening -> Color(0xFF00E676)
                    voiceState.hasMicPermission && voiceState.isEnabled -> accent
                    else -> Color(0xFFFFB300)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = voiceColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, voiceColor.copy(alpha = 0.55f)),
                    onClick = onTriggerVoice,
                    modifier = Modifier
                        .height(if (isCompact) 38.dp else 44.dp)
                        .testTag("hey_cole_voice_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (isCompact) 8.dp else 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (voiceState.hasMicPermission) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = tr("Voice Assistant", "Asistente de voz"),
                            tint = voiceColor,
                            modifier = Modifier.size(16.dp)
                        )
                        if (!isNarrow && !isCompact) {
                            Text(
                                text = "COLE",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = voiceColor
                            )
                        }
                    }
                }
            }

            // 1-tap return to Studio Zen Hero when browsing Telemetry Deck
            if (!isNarrow) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    onClick = onSwitchToZenHero,
                    modifier = Modifier
                        .height(if (isCompact) 38.dp else 44.dp)
                        .testTag("switch_zen_hero_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Studio Zen Hero",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "ZEN",
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = accent
                        )
                    }
                }
            }

            // Card Deck Selector Pill (shows active page & card count)
            FilledTonalButton(
                onClick = { if (!isDriverLocked) onOpenCardSelector() },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = secondary.copy(alpha = if (isDriverLocked) 0.10f else 0.20f),
                    contentColor = if (isDriverLocked) secondary.copy(alpha = 0.45f) else secondary
                ),
                contentPadding = PaddingValues(horizontal = if (isCompact) 9.dp else 12.dp, vertical = 4.dp),
                modifier = Modifier
                    .height(if (isCompact) 38.dp else 44.dp)
                    .testTag("card_selector_button")
            ) {
                Icon(
                    imageVector = if (isDriverLocked) Icons.Default.Lock else Icons.Default.ViewCarousel,
                    contentDescription = tr("Choose Active Cards", "Elegir tarjetas activas"),
                    modifier = Modifier.size(16.dp)
                )
                if (!isNarrow) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (state.cockpitPages.size > 1) {
                            "P${state.currentPageIndex + 1} · ${state.activeCards.size}/3"
                        } else {
                            tr("CARDS ", "TARJ. ") + "${state.activeCards.size}/3"
                        },
                        fontFamily = AeroHeaderFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Unified Theme Mode Pill (Consolidates Auto Solar+Tunnel / Day / Night into ONE clean toggle!)
            val modeColor = when {
                state.isTunnelDetected && state.tunnelAutoDarkEnabled && state.themeMode == ThemeMode.AUTO_TUNNEL -> TunnelAlertColor
                state.isDarkThemeActive -> accent
                else -> Color(0xFFFF8F00)
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = modeColor.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, modeColor.copy(alpha = 0.48f)),
                onClick = onCycleThemeMode,
                modifier = Modifier
                    .height(if (isCompact) 38.dp else 44.dp)
                    .testTag("theme_mode_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (isCompact) 9.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = when {
                            state.themeMode == ThemeMode.AUTO_TUNNEL -> Icons.Default.WbTwilight
                            isDark -> Icons.Default.DarkMode
                            else -> Icons.Default.LightMode
                        },
                        contentDescription = tr("Cycle Theme Mode", "Cambiar modo de tema"),
                        tint = modeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    if (!isNarrow) {
                        Text(
                            text = state.themeStatusLabel,
                            fontFamily = AeroHeaderFont,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = modeColor
                        )
                    }
                }
            }

            // Dedicated Software Anti-Glare Comfort Tint (never turns off LCD backlight)
            FilledTonalIconButton(
                onClick = onToggleNightDimmer,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (state.isNightDimmerActive) secondary.copy(alpha = 0.30f) else Color(0x18FFFFFF),
                    contentColor = if (state.isNightDimmerActive) secondary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("night_dimmer_button")
            ) {
                Icon(
                    imageVector = Icons.Default.BrightnessLow,
                    contentDescription = tr("Anti-Glare Comfort Tint", "Filtro antirreflejo"),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Settings & Personalization Studio
            FilledTonalIconButton(
                onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = accent.copy(alpha = if (isDriverLocked) 0.08f else 0.18f),
                    contentColor = if (isDriverLocked) accent.copy(alpha = 0.45f) else accent
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("personalize_studio_button")
            ) {
                Icon(
                    imageVector = if (isDriverLocked) Icons.Default.Lock else Icons.Default.Tune,
                    contentDescription = tr("Cockpit Settings & Studio", "Ajustes de cabina"),
                    modifier = Modifier.size(18.dp)
                )
            }

            // Expressive Car Apps Launcher Pill (Always accessible on passenger side)
            Button(
                onClick = onOpenAppDrawer,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = contrastOn(accent)
                ),
                contentPadding = PaddingValues(horizontal = if (isCompact) 11.dp else 15.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(if (isCompact) 40.dp else 46.dp)
                    .testTag("app_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = aeroString(R.string.label_all_apps),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = aeroString(R.string.label_apps),
                    fontFamily = AeroHeaderFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}
