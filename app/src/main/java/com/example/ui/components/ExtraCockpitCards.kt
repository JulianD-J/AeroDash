package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.EqPreset
import com.example.model.InstalledApp
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.LocalAeroLocale
import com.example.util.glassmorphicSurface
import com.example.util.tr
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CompassTelemetryCard(
    state: DashboardState,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val gps = state.gpsStats
    val hasFix = gps.isLocked && !gps.isSignalLost
    val targetBearing = if (hasFix && gps.bearingDegrees != null) gps.bearingDegrees else 0f

    val animatedBearing by animateFloatAsState(
        targetValue = targetBearing,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "compass_bearing"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp)
    ) {
        val isCompact = maxHeight < 330.dp
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveCardHeader(Icons.Default.Explore, tr("COMPASS & GNSS", "BRÚJULA Y GNSS"), accent)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (hasFix) accent.copy(alpha = 0.18f) else Color(0x28FFB300)
                ) {
                    Text(
                        text = if (hasFix) "${gps.satellitesUsedInFix}/${gps.satellitesCount} SAT" else tr("SEARCHING", "BUSCANDO"),
                        fontFamily = AeroHeaderFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = if (hasFix) accent else Color(0xFFFFB300),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Rotating Compass Rose
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val dialSize = minOf(maxWidth, maxHeight) * 0.88f
                Box(modifier = Modifier.size(dialSize), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f
                        val c = Offset(size.width / 2f, size.height / 2f)

                        drawCircle(
                            color = accent.copy(alpha = 0.18f),
                            radius = r,
                            center = c,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        rotate(degrees = -animatedBearing, pivot = c) {
                            for (deg in 0 until 360 step 15) {
                                val major = deg % 90 == 0
                                val inner = r - (if (major) 14.dp.toPx() else 7.dp.toPx())
                                val rad = Math.toRadians((deg - 90).toDouble())
                                drawLine(
                                    color = if (deg == 0) Color(0xFFFF3D57) else if (major) accent else Color.Gray.copy(alpha = 0.35f),
                                    start = Offset(
                                        c.x + inner * kotlin.math.cos(rad).toFloat(),
                                        c.y + inner * kotlin.math.sin(rad).toFloat()
                                    ),
                                    end = Offset(
                                        c.x + r * kotlin.math.cos(rad).toFloat(),
                                        c.y + r * kotlin.math.sin(rad).toFloat()
                                    ),
                                    strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        // Forward Vehicle Heading Triangle
                        val pointerPath = Path().apply {
                            moveTo(c.x, c.y - r + 16.dp.toPx())
                            lineTo(c.x - 8.dp.toPx(), c.y - r + 30.dp.toPx())
                            lineTo(c.x + 8.dp.toPx(), c.y - r + 30.dp.toPx())
                            close()
                        }
                        drawPath(pointerPath, color = accent)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = gps.headingFormatted,
                            fontFamily = AeroDisplayFont,
                            fontSize = if (isCompact) 18.sp else 24.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (hasFix) tr("BEARING", "RUMBO") else tr("NO GPS FIX", "SIN SEÑAL GPS"),
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = if (hasFix) accent else Color(0xFFFFB300),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Altitude, Accuracy & SNR Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = tr("ALTITUDE", "ALTITUD"),
                    value = if (hasFix && gps.altitudeMeters != null) "${gps.altitudeMeters.toInt()} m" else "--",
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = tr("ACCURACY", "PRECISIÓN"),
                    value = if (hasFix && gps.accuracyMeters != null) "±${gps.accuracyMeters.toInt()} m" else "--",
                    accent = secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = tr("SIGNAL", "SEÑAL"),
                    value = if (hasFix) "${String.format("%.0f", gps.snrAverage)} dB" else "--",
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun TripComputerCard(
    state: DashboardState,
    onResetTrip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    var elapsedText by remember { mutableStateOf("00:00:00") }
    LaunchedEffect(state.tripStartTimeMs) {
        while (true) {
            val sec = ((System.currentTimeMillis() - state.tripStartTimeMs) / 1000L).coerceAtLeast(0L)
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            elapsedText = String.format("%02d:%02d:%02d", h, m, s)
            delay(1000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveCardHeader(Icons.Default.Route, tr("TRIP COMPUTER", "COMPUTADORA DE VIAJE"), accent)
            FilledTonalButton(
                onClick = onResetTrip,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = accent.copy(alpha = 0.2f),
                    contentColor = accent
                ),
                modifier = Modifier
                    .height(32.dp)
                    .testTag("reset_trip_button")
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("RESET", "REINICIAR"), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }

        // Hero Distance & Drive Time
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = tr("DISTANCE", "DISTANCIA"),
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = state.tripDistanceFormatted,
                        fontFamily = AeroDisplayFont,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = tr("DRIVE TIME", "TIEMPO"),
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondary
                    )
                    Text(
                        text = elapsedText,
                        fontFamily = AeroDisplayFont,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Grid Metrics: Avg Speed, Max Speed, Best 0-60
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = tr("AVG PACE", "PROMEDIO"),
                value = "${state.averageTripSpeedKmh} km/h",
                accent = accent,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = tr("PEAK", "MÁXIMA"),
                value = "${state.maxSpeedKmhFormatted} km/h",
                accent = secondary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = tr("0–60 BEST", "MEJOR 0–60"),
                value = state.launchTimer.bestZeroToSixtySec?.let { String.format("%.1fs", it) } ?: "--",
                accent = accent,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun SparkGtGarageCard(
    state: DashboardState,
    onCycleGaugeSkin: () -> Unit,
    onOpenPersonalizeStudio: () -> Unit,
    isDriverLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val speed = state.currentSpeedKmh

    val pulseTransition = rememberInfiniteTransition(label = "garage_underglow")
    val glowPulse by pulseTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "garage_glow"
    )

    val driveState = when {
        state.gpsStats.isSignalLost || !state.gpsStats.isLocked -> tr("GPS STANDBY", "GPS ESPERA")
        speed == 0 -> tr("PARKED", "ESTACIONADO")
        speed < 50 -> tr("CITY CRUISE", "CIUDAD")
        speed < 95 -> tr("HIGHWAY", "AUTOPISTA")
        else -> tr("GT SPRINT", "MODO SPORT")
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveCardHeader(
                Icons.Default.DirectionsCar,
                com.example.util.aeroString(
                    if (state.hideSparkGtIcons) R.string.label_vehicle_garage else R.string.label_spark_garage
                ),
                accent
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = 0.22f)
            ) {
                Text(
                    text = driveState,
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Large Illuminated Spark GT Vehicle Render + Dynamic Headlight & Underglow (B.3)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val underglowAlpha = if (isDark) 0.45f * glowPulse else 0.22f * glowPulse
                drawOval(
                    brush = Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = underglowAlpha),
                            secondary.copy(alpha = underglowAlpha * 0.5f),
                            Color.Transparent
                        )
                    ),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.56f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.34f)
                )

                val beamAlpha = if (isDark) 0.58f * glowPulse else 0.20f
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFE0F7FA).copy(alpha = beamAlpha), Color.Transparent)),
                    radius = size.minDimension * 0.18f,
                    center = Offset(size.width * 0.31f, size.height * 0.50f)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFE0F7FA).copy(alpha = beamAlpha), Color.Transparent)),
                    radius = size.minDimension * 0.15f,
                    center = Offset(size.width * 0.43f, size.height * 0.55f)
                )
            }
            if (!state.hideSparkGtIcons) {
                Image(
                    painter = painterResource(id = R.drawable.spark_gt),
                    contentDescription = "Chevrolet Spark GT",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .fillMaxHeight(0.84f)
                )
            } else {
                CarSilhouetteCanvas(
                    silhouette = state.vehicleSilhouette,
                    accentColor = accent,
                    secondaryColor = secondary,
                    speedKmh = speed,
                    pitchDegrees = state.vehicleAttitude.pitchDegrees,
                    isDarkTheme = isDark,
                    isBraking = state.vehicleAttitude.longitudinalAccelMps2 < -1.2f,
                    showRoadLines = true,
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .fillMaxHeight(0.84f)
                )
            }
        }

        // Splits + Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = "0–60 KM/H",
                value = state.launchTimer.zeroToSixtySec?.let { String.format("%.1fs", it) }
                    ?: state.launchTimer.bestZeroToSixtySec?.let { String.format("%.1fs", it) } ?: "--",
                accent = accent,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "0–100 KM/H",
                value = state.launchTimer.zeroToHundredSec?.let { String.format("%.1fs", it) } ?: "--",
                accent = secondary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { if (!isDriverLocked) onCycleGaugeSkin() },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            ) {
                Text(if (isDriverLocked) tr("LOCKED", "BLOQ.") else state.gaugeSkin.title, fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Button(
                onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            ) {
                Text(if (isDriverLocked) tr("PARK TO EDIT", "ESTACIONA") else tr("CUSTOMIZE", "PERSONALIZAR"), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
        }
    }
}

@Composable
fun ZenClockCard(
    state: DashboardState,
    onToggleNightDimmer: () -> Unit,
    onCycleThemeMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    var timeMain by remember { mutableStateOf("12:00") }
    var amPm by remember { mutableStateOf("PM") }
    var fullDate by remember { mutableStateOf("Today") }

    val activeLocale = LocalAeroLocale.current
    LaunchedEffect(activeLocale) {
        val tFmt = SimpleDateFormat("h:mm", activeLocale)
        val apFmt = SimpleDateFormat("a", activeLocale)
        val dFmt = SimpleDateFormat("EEEE, MMM d", activeLocale)
        while (true) {
            val now = Date()
            timeMain = tFmt.format(now)
            amPm = apFmt.format(now).uppercase(activeLocale)
            fullDate = dFmt.format(now)
            delay(1000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveCardHeader(Icons.Default.Schedule, tr("COCKPIT CLOCK", "RELOJ DE CABINA"), accent)
            Surface(
                shape = RoundedCornerShape(50),
                color = secondary.copy(alpha = 0.22f)
            ) {
                Text(
                    text = state.themeStatusLabel,
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = secondary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = timeMain,
                    fontFamily = AeroDisplayFont,
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = amPm,
                    fontFamily = AeroHeaderFont,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Text(
                text = fullDate,
                fontFamily = AeroBodyFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "☀ ${state.solarSchedule.sunriseTimeFormatted}  ·  ☾ ${state.solarSchedule.sunsetTimeFormatted}",
                fontFamily = AeroHeaderFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onToggleNightDimmer,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (state.isNightDimmerActive) accent else Color(0x1EFFFFFF),
                    contentColor = if (state.isNightDimmerActive) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.BrightnessLow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("DIMMER", "ATENUAR"), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }

            FilledTonalButton(
                onClick = onCycleThemeMode,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = secondary.copy(alpha = 0.25f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.WbTwilight, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(tr("MODE", "MODO"), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
fun CabinDspCard(
    state: DashboardState,
    onSelectEqPreset: (EqPreset) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit = {},
    onStepVolume: (Int) -> Unit,
    onOpenDashBeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val profile = state.dashBeatState.activeProfile
    val seat = state.dashBeatState.activeProfileSeat

    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveCardHeader(Icons.Default.Equalizer, tr("CABIN SOUNDSTAGE", "SONIDO DE CABINA"), accent)
            if (!profile.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = secondary.copy(alpha = 0.22f),
                    onClick = onOpenDashBeat
                ) {
                    Text(
                        text = if (!seat.isNullOrBlank()) "$profile · $seat" else profile,
                        fontFamily = AeroHeaderFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = secondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // EQ Presets 2x2 Expressive Grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EqPreset.entries.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { preset ->
                        val selected = state.eqPreset == preset
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) accent else Color(0x1CFFFFFF),
                            border = BorderStroke(1.dp, if (selected) accent else Color(0x2EFFFFFF)),
                            onClick = { onSelectEqPreset(preset) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = preset.title,
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bass Boost Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tr("BASS BOOST", "REFUERZO GRAVES"),
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${state.bassBoostStrength / 10}%",
                    fontFamily = AeroDisplayFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Slider(
                value = state.bassBoostStrength.toFloat(),
                onValueChange = { onBassBoostChange(it.toInt()) },
                valueRange = 0f..1000f,
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
        }

        // Shared Verified Volume Control Bar
        VolumeControlBar(
            state = state,
            accent = accent,
            onToggleMute = onToggleMute,
            onVolumeChange = onVolumeChange,
            onVolumeChangeFinished = onVolumeChangeFinished,
            onStepVolume = onStepVolume
        )
    }
}

@Composable
fun DriveLaunchpadCard(
    state: DashboardState,
    onLaunchApp: (String) -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenDashBeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val apps = state.pinnedDockApps.ifEmpty { state.installedApps }.take(6)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveCardHeader(Icons.Default.Apps, tr("DRIVE LAUNCHPAD", "LANZADOR RÁPIDO"), accent)
            Surface(
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = 0.2f),
                onClick = onOpenAppDrawer
            ) {
                Text(
                    text = tr("ALL APPS", "TODAS"),
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            apps.chunked(2).forEach { rowApps ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowApps.forEach { app ->
                        LaunchpadLargeTile(
                            app = app,
                            accent = accent,
                            onClick = { onLaunchApp(app.packageName) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    repeat(2 - rowApps.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Button(
            onClick = onOpenDashBeat,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(tr("OPEN DASHBEAT", "ABRIR DASHBEAT"), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun LaunchpadLargeTile(
    app: InstalledApp,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmapImage = remember(app.icon) {
        app.icon?.toSafeBitmap()?.asImageBitmap()
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x22FFFFFF),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmapImage != null) {
                    Image(bitmap = bitmapImage, contentDescription = app.name, modifier = Modifier.size(28.dp))
                } else {
                    Icon(Icons.Default.Apps, contentDescription = app.name, tint = accent, modifier = Modifier.size(22.dp))
                }
            }
            Text(
                text = app.name,
                fontFamily = AeroHeaderFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpressiveCardHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = title, tint = accent, modifier = Modifier.size(16.dp))
        Text(
            text = title,
            fontFamily = AeroHeaderFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0x18FFFFFF),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontFamily = AeroBodyFont,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = AeroHeaderFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                color = accent,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

private fun Drawable.toSafeBitmap(): Bitmap? {
    return try {
        val w = if (intrinsicWidth > 0) intrinsicWidth else 128
        val h = if (intrinsicHeight > 0) intrinsicHeight else 128
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bitmap
    } catch (_: Throwable) {
        null
    }
}
