package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.model.DashboardState
import com.example.model.GaugeSkin
import com.example.model.VehicleSilhouette
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.SpeedGaugeDanger
import com.example.ui.theme.SpeedGaugeWarning
import com.example.ui.theme.contrastOn
import com.example.util.aeroString
import com.example.util.glassmorphicSurface
import com.example.util.tr
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpeedometerRing(
    state: DashboardState,
    onCycleGaugeSkin: () -> Unit,
    onToggleHudMirror: () -> Unit,
    onToggleLaunchTimerArm: () -> Unit,
    onOpenSpeedLimitDialog: () -> Unit,
    onDismissSpeedLimitDialog: () -> Unit,
    onSetSpeedLimit: (Int) -> Unit,
    onToggleSpeedLimitAudio: () -> Unit,
    isDriverLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val isSignalLost = state.gpsStats.isSignalLost
    val hasFix = state.gpsStats.isLocked && !isSignalLost
    val currentSpeedKmh = state.currentSpeedKmh
    val maxSpeedKmh = state.maxSpeedKmhFormatted
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val tertiary = state.dynamicGlassColors.tertiaryAccent

    val isExceeded = state.isSpeedLimitExceeded
    val infiniteTransition = rememberInfiniteTransition(label = "speed_alert")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val underglowPulse by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "underglow"
    )

    val maxGaugeSpeed = 220f
    val effectiveSpeedFloat = if (hasFix) {
        val raw = state.currentSpeedMps * 3.6f
        if (raw.isFinite()) raw.coerceIn(0f, maxGaugeSpeed) else 0f
    } else 0f
    val speedRatio = (effectiveSpeedFloat / maxGaugeSpeed).coerceIn(0f, 1f)

    // Damped overshoot spring for lively sports-cluster needle physics
    val animatedSweepAngle by animateFloatAsState(
        targetValue = speedRatio * 240f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessLow),
        label = "gauge_sweep"
    )
    // Slightly lagging trail ghost arc on acceleration/deceleration
    val trailSweepAngle by animateFloatAsState(
        targetValue = speedRatio * 240f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 95f),
        label = "gauge_trail"
    )

    val shiftTargetSpeed = if (state.speedLimitThresholdKmh > 0) state.speedLimitThresholdKmh.toFloat() else 120f
    val shiftRatio = if (hasFix) (effectiveSpeedFloat / shiftTargetSpeed).coerceIn(0f, 1.3f) else 0f

    val gaugeColor = when {
        isSignalLost -> Color(0xFFFFB300)
        isExceeded -> SpeedGaugeDanger.copy(alpha = pulseAlpha)
        speedRatio > 0.75f -> SpeedGaugeDanger
        speedRatio > 0.5f -> SpeedGaugeWarning
        else -> accent
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp),
                borderWidth = if (isExceeded) 2.5.dp else 1.dp,
                borderColor = if (isExceeded) SpeedGaugeDanger.copy(alpha = pulseAlpha) else null
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        val isCompact = maxHeight < 330.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (state.gaugeSkin == GaugeSkin.NIGHT_HUD && state.isHudMirrored) {
                        scaleY = -1f
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // F1 / GT Shift-Light Flash Bar across top edge of speedometer card
            val ledCount = 12
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until ledCount) {
                    val threshold = 0.45f + (i.toFloat() / (ledCount - 1)) * 0.55f
                    val lit = hasFix && shiftRatio >= threshold
                    val ledColor = when {
                        isExceeded -> SpeedGaugeDanger.copy(alpha = pulseAlpha)
                        i < 5 -> Color(0xFF00E676)
                        i < 9 -> Color(0xFFFFB300)
                        else -> SpeedGaugeDanger
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (isExceeded || shiftRatio >= 0.92f) 5.dp else 3.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    isExceeded -> SpeedGaugeDanger.copy(alpha = pulseAlpha)
                                    lit -> ledColor.copy(alpha = 0.95f)
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Top Expressive Pill Controls: Skin Switcher + Speed Limit Alert (protected when Driver Side Locked)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = gaugeColor.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, gaugeColor.copy(alpha = 0.55f)),
                        onClick = { if (!isDriverLocked) onCycleGaugeSkin() },
                        modifier = Modifier.testTag("gauge_skin_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isSignalLost -> Icons.Default.GpsOff
                                    isDriverLocked -> Icons.Default.Lock
                                    else -> Icons.Default.Speed
                                },
                                contentDescription = tr("Switch Gauge Skin", "Cambiar diseño del velocímetro"),
                                tint = gaugeColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isSignalLost) tr("GPS LOST", "SIN GPS") else state.gaugeSkin.title.uppercase(),
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isSignalLost) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (state.gaugeSkin == GaugeSkin.NIGHT_HUD && !isDriverLocked) {
                        Surface(
                            shape = CircleShape,
                            color = if (state.isHudMirrored) accent else Color(0x22FFFFFF),
                            onClick = onToggleHudMirror
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flip,
                                contentDescription = tr("Mirror HUD for Windshield", "Invertir HUD para parabrisas"),
                                tint = if (state.isHudMirrored) contrastOn(accent) else accent,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }

                // Speed Limit Threshold Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isExceeded) SpeedGaugeDanger.copy(alpha = 0.32f)
                    else MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isExceeded) SpeedGaugeDanger else accent.copy(alpha = 0.55f)
                    ),
                    onClick = { if (!isDriverLocked) onOpenSpeedLimitDialog() },
                    modifier = Modifier.testTag("speed_limit_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isExceeded) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = tr("Limit Exceeded", "Límite superado"),
                                tint = SpeedGaugeDanger,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = if (state.speedLimitThresholdKmh > 0) "LIM ${state.speedLimitThresholdKmh}" else tr("LIM OFF", "LIM NO"),
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isExceeded) SpeedGaugeDanger else accent
                        )
                    }
                }
            }

            // Center Velocity Cluster + Prominent Spark GT Showcase Bay inside lower mouth of the 240° ring
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                val ringBoxSize = minOf(maxWidth, maxHeight)
                val speedFontSize = when {
                    ringBoxSize < 155.dp -> 34.sp
                    ringBoxSize < 195.dp -> 44.sp
                    else -> 54.sp
                }

                AnimatedContent(
                    targetState = state.gaugeSkin,
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(180)) + scaleOut(targetScale = 0.96f))
                    },
                    label = "gauge_skin_anim"
                ) { skin ->
                    Box(
                        modifier = Modifier.size(ringBoxSize),
                        contentAlignment = Alignment.Center
                    ) {
                        if (skin != GaugeSkin.NIGHT_HUD) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val width = size.width
                                val height = size.height
                                val diameter = width.coerceAtMost(height) * 0.88f
                                val strokeWidth = (diameter * 0.085f).coerceIn(8.dp.toPx(), 16.dp.toPx())
                                val topLeft = Offset((width - diameter) / 2f, (height - diameter) / 2f)
                                val arcSize = Size(diameter, diameter)
                                val center = Offset(width / 2f, height / 2f)

                                // Subtle outer ambient glow ring
                                drawArc(
                                    color = gaugeColor.copy(alpha = if (isDark) 0.14f * underglowPulse else 0.10f * underglowPulse),
                                    startAngle = 150f,
                                    sweepAngle = 240f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth * 1.65f, cap = StrokeCap.Round)
                                )

                                // Background Arc Track
                                drawArc(
                                    color = if (isDark) Color(0x28FFFFFF) else Color(0x1C000000),
                                    startAngle = 150f,
                                    sweepAngle = 240f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )

                                // Dual Tach concentric sport track
                                if (skin == GaugeSkin.DUAL_TACH) {
                                    val innerDiameter = diameter * 0.76f
                                    val innerTopLeft = Offset((width - innerDiameter) / 2f, (height - innerDiameter) / 2f)
                                    val innerSize = Size(innerDiameter, innerDiameter)
                                    drawArc(
                                        color = secondary.copy(alpha = 0.25f),
                                        startAngle = 150f,
                                        sweepAngle = 240f,
                                        useCenter = false,
                                        topLeft = innerTopLeft,
                                        size = innerSize,
                                        style = Stroke(width = strokeWidth * 0.48f, cap = StrokeCap.Round)
                                    )
                                    if (hasFix) {
                                        drawArc(
                                            brush = Brush.sweepGradient(listOf(secondary, tertiary, accent)),
                                            startAngle = 150f,
                                            sweepAngle = (animatedSweepAngle * 1.15f).coerceAtMost(240f),
                                            useCenter = false,
                                            topLeft = innerTopLeft,
                                            size = innerSize,
                                            style = Stroke(width = strokeWidth * 0.48f, cap = StrokeCap.Round)
                                        )
                                    }
                                }

                                // Active Speed Trail Ghost Arc + Main Sweep Arc + Glowing Tapered Needle
                                if (hasFix) {
                                    // Ghost trail shows acceleration momentum delta
                                    if (trailSweepAngle > 1f) {
                                        drawArc(
                                            color = secondary.copy(alpha = 0.28f),
                                            startAngle = 150f,
                                            sweepAngle = trailSweepAngle.coerceIn(0f, 240f),
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeWidth * 1.30f, cap = StrokeCap.Round)
                                        )
                                    }

                                    val arcBrush = if (isExceeded) {
                                        Brush.sweepGradient(listOf(SpeedGaugeDanger, SpeedGaugeDanger))
                                    } else {
                                        Brush.sweepGradient(
                                            0.0f to accent,
                                            0.50f to secondary,
                                            0.80f to SpeedGaugeWarning,
                                            1.0f to SpeedGaugeDanger
                                        )
                                    }
                                    val safeSweep = animatedSweepAngle.coerceIn(0f, 240f)
                                    drawArc(
                                        brush = arcBrush,
                                        startAngle = 150f,
                                        sweepAngle = safeSweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                    )

                                    val tipAngleRad = Math.toRadians((150f + safeSweep).toDouble())
                                    val radius = diameter / 2f
                                    val innerNeedleR = radius * 0.54f
                                    val needleStart = Offset(
                                        (center.x + innerNeedleR * cos(tipAngleRad)).toFloat(),
                                        (center.y + innerNeedleR * sin(tipAngleRad)).toFloat()
                                    )
                                    val tip = Offset(
                                        (center.x + radius * cos(tipAngleRad)).toFloat(),
                                        (center.y + radius * sin(tipAngleRad)).toFloat()
                                    )
                                    // Physical sports-cluster floating needle segment
                                    drawLine(
                                        color = gaugeColor.copy(alpha = 0.55f),
                                        start = needleStart,
                                        end = tip,
                                        strokeWidth = 5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    drawLine(
                                        color = Color.White,
                                        start = needleStart,
                                        end = tip,
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    drawCircle(
                                        color = gaugeColor.copy(alpha = 0.42f),
                                        radius = strokeWidth * 0.98f,
                                        center = tip
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = strokeWidth * 0.38f,
                                        center = tip
                                    )
                                }

                                // Perimeter Ticks
                                val tickRadius = diameter / 2f + strokeWidth / 2f + 5.dp.toPx()
                                val numTicks = 20
                                for (i in 0..numTicks) {
                                    val angleDeg = 150f + (i * (240f / numTicks))
                                    val angleRad = Math.toRadians(angleDeg.toDouble())
                                    val isMajor = i % 4 == 0
                                    val tickLen = if (isMajor) 6.dp.toPx() else 3.dp.toPx()
                                    val innerOffset = Offset(
                                        (center.x + (tickRadius - tickLen) * cos(angleRad)).toFloat(),
                                        (center.y + (tickRadius - tickLen) * sin(angleRad)).toFloat()
                                    )
                                    val outerOffset = Offset(
                                        (center.x + tickRadius * cos(angleRad)).toFloat(),
                                        (center.y + tickRadius * sin(angleRad)).toFloat()
                                    )
                                    drawLine(
                                        color = if (isMajor) gaugeColor.copy(alpha = 0.85f) else Color.Gray.copy(alpha = 0.25f),
                                        start = innerOffset,
                                        end = outerOffset,
                                        strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.dp.toPx()
                                    )
                                }

                                // Speed Limit Threshold Marker directly on the 240° arc
                                if (state.speedLimitThresholdKmh > 0) {
                                    val limRatio = (state.speedLimitThresholdKmh / maxGaugeSpeed).coerceIn(0f, 1f)
                                    val limRad = Math.toRadians((150f + limRatio * 240f).toDouble())
                                    val rIn = diameter / 2f - strokeWidth * 0.78f
                                    val rOut = diameter / 2f + strokeWidth * 0.92f
                                    drawLine(
                                        color = SpeedGaugeDanger,
                                        start = Offset(
                                            (center.x + rIn * cos(limRad)).toFloat(),
                                            (center.y + rIn * sin(limRad)).toFloat()
                                        ),
                                        end = Offset(
                                            (center.x + rOut * cos(limRad)).toFloat(),
                                            (center.y + rOut * sin(limRad)).toFloat()
                                        ),
                                        strokeWidth = 3.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    drawCircle(
                                        color = SpeedGaugeDanger,
                                        radius = 3.5.dp.toPx(),
                                        center = Offset(
                                            (center.x + (rOut + 2.dp.toPx()) * cos(limRad)).toFloat(),
                                            (center.y + (rOut + 2.dp.toPx()) * sin(limRad)).toFloat()
                                        )
                                    )
                                }
                            }
                        }

                        // Center Velocity Readout
                        val showPedestal = !state.hideSparkGtIcons || state.vehicleSilhouette != VehicleSilhouette.NONE_HORIZON
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.offset(
                                y = if (!showPedestal) 0.dp else if (isCompact) (-10).dp else (-14).dp
                            )
                        ) {
                            Text(
                                text = if (hasFix) "$currentSpeedKmh" else "--",
                                fontFamily = AeroDisplayFont,
                                fontSize = if (skin == GaugeSkin.NIGHT_HUD || !showPedestal) {
                                    (speedFontSize.value * 1.12f).sp
                                } else {
                                    speedFontSize
                                },
                                fontWeight = FontWeight.Black,
                                color = when {
                                    isSignalLost -> Color(0xFFFFB300)
                                    isExceeded -> SpeedGaugeDanger
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                letterSpacing = (-1.2).sp
                            )
                            Text(
                                text = when {
                                    isSignalLost -> aeroString(R.string.label_no_sat)
                                    isExceeded -> aeroString(R.string.label_slow_down)
                                    skin == GaugeSkin.NIGHT_HUD -> "KM/H · HUD"
                                    else -> "KM/H"
                                },
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = gaugeColor
                            )
                        }

                        // Lower Pedestal: Spark GT photo OR compact animated generic car silhouette
                        if (showPedestal) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = if (isCompact) 2.dp else 4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                gaugeColor.copy(alpha = 0.34f),
                                                secondary.copy(alpha = 0.14f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!state.hideSparkGtIcons) {
                                    Image(
                                        painter = painterResource(id = R.drawable.spark_gt),
                                        contentDescription = "Chevrolet Spark GT",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .height(if (isCompact) 36.dp else 46.dp)
                                            .width(if (isCompact) 76.dp else 96.dp)
                                    )
                                } else {
                                    CarSilhouetteCanvas(
                                        silhouette = state.vehicleSilhouette,
                                        accentColor = gaugeColor,
                                        secondaryColor = secondary,
                                        speedKmh = currentSpeedKmh,
                                        pitchDegrees = state.vehicleAttitude.pitchDegrees,
                                        isDarkTheme = isDark,
                                        isBraking = state.vehicleAttitude.longitudinalAccelMps2 < -1.2f,
                                        showRoadLines = false,
                                        carStyle = state.carStyle,
                                        modifier = Modifier
                                            .height(if (isCompact) 32.dp else 42.dp)
                                            .width(if (isCompact) 76.dp else 96.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 0-60 / 0-100 GPS Launch Timer Pill
            val timer = state.launchTimer
            Surface(
                shape = RoundedCornerShape(50),
                color = if (timer.isArmed || timer.isRunning) accent.copy(alpha = 0.24f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    1.dp,
                    if (timer.isArmed || timer.isRunning) accent else Color(0x28FFFFFF)
                ),
                onClick = onToggleLaunchTimerArm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("launch_timer_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "0-60 Timer",
                            tint = if (timer.isArmed || timer.isRunning) accent else secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "0–60 KM/H",
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = timer.bestZeroToSixtySec?.let {
                            "${timer.statusLabel} · ${tr("BEST", "MEJOR")} ${String.format("%.1fs", it)}"
                        } ?: timer.statusLabel,
                        fontFamily = AeroDisplayFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (timer.isArmed || timer.isRunning) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                    )
                }
            }

            // Bottom Telemetry Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassmorphicSurface(
                        isDark = isDark,
                        dynamicColors = state.dynamicGlassColors,
                        glassStyle = state.glassStyle,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = if (isCompact) 5.dp else 7.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryMetric(
                    label = tr("HEADING", "RUMBO"),
                    value = state.gpsStats.headingFormatted,
                    valueColor = gaugeColor
                )
                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                )
                TelemetryMetric(
                    label = tr("MAX", "MÁX"),
                    value = "$maxSpeedKmh km/h",
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                )
                TelemetryMetric(
                    label = tr("TRIP", "VIAJE"),
                    value = state.tripDistanceFormatted,
                    valueColor = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (state.isSpeedLimitDialogOpen) {
        SpeedLimitConfigDialog(
            currentLimit = state.speedLimitThresholdKmh,
            audioAlertEnabled = state.speedLimitAudioAlertEnabled,
            accentColor = accent,
            isDark = isDark,
            onSelectLimit = { limit ->
                onSetSpeedLimit(limit)
                onDismissSpeedLimitDialog()
            },
            onToggleAudio = onToggleSpeedLimitAudio,
            onDismiss = onDismissSpeedLimitDialog
        )
    }
}

@Composable
private fun TelemetryMetric(
    label: String,
    value: String,
    valueColor: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = AeroBodyFont,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            fontFamily = AeroHeaderFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@Composable
private fun SpeedLimitConfigDialog(
    currentLimit: Int,
    audioAlertEnabled: Boolean,
    accentColor: Color,
    isDark: Boolean,
    onSelectLimit: (Int) -> Unit,
    onToggleAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    val limits = listOf(0, 40, 50, 60, 80, 100, 120, 140)

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .glassmorphicSurface(isDark = isDark, shape = RoundedCornerShape(28.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = tr("SPEED LIMIT ALERT", "ALERTA LÍMITE DE VELOCIDAD"),
                fontFamily = AeroHeaderFont,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                limits.chunked(4).forEach { rowLimits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowLimits.forEach { lim ->
                            val selected = lim == currentLimit
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) accentColor else Color(0x22FFFFFF),
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) accentColor else Color(0x33FFFFFF)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { onSelectLimit(lim) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (lim == 0) tr("OFF", "NO") else "$lim\nkm/h",
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) contrastOn(accentColor) else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleAudio() }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (audioAlertEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        contentDescription = null,
                        tint = accentColor
                    )
                    Text(
                        text = tr("Audio Alert Beep", "Pitido de alerta sonora"),
                        fontFamily = AeroBodyFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Switch(
                    checked = audioAlertEnabled,
                    onCheckedChange = { onToggleAudio() }
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(tr("CLOSE", "CERRAR"), color = contrastOn(accentColor), fontWeight = FontWeight.Bold)
            }
        }
    }
}
