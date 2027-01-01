package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.MotionDirection
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.SpeedGaugeDanger
import com.example.ui.theme.contrastOn
import com.example.util.glassmorphicSurface
import com.example.util.tr
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Spark GT Live Road, Incline & G-Force Telemetry Simulator Card.
 *
 * Security Rule: Hidden and completely blocked whenever speed exceeds 50 km/h!
 * Uses BOTH workspace Spark GT photos:
 * - spark_gt_side_right: Faces travel direction (Right = Forward, flipped Left = Reverse) on an inclined perspective road
 * - spark_gt: 3/4 view in the corner Roll / Lateral Suspension HUD widget
 */
@Composable
fun SparkDynamicsCard(
    state: DashboardState,
    onCalibrateZero: () -> Unit,
    onSelectDirection: (MotionDirection) -> Unit,
    isDriverLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val tertiary = state.dynamicGlassColors.tertiaryAccent
    val attitude = state.vehicleAttitude
    val speedKmh = state.currentSpeedKmh
    val isSecurityBlocked = state.isDynamicsSecurityBlocked // strictly hidden & blocked > 50 km/h

    // Determine travel orientation
    val isReversing = when (state.dynamicsDirectionOverride) {
        MotionDirection.REVERSE -> true
        MotionDirection.FORWARD -> false
        MotionDirection.AUTO -> attitude.longitudinalAccelMps2 < -1.8f && speedKmh < 20
    }
    val hasGpsMotion = !state.gpsStats.isSignalLost && state.gpsStats.isLocked && speedKmh > 0

    // Real IMU telemetry springs
    val animatedPitchDeg by animateFloatAsState(
        targetValue = attitude.pitchDegrees.coerceIn(-45f, 45f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "car_pitch"
    )
    val animatedRollDeg by animateFloatAsState(
        targetValue = attitude.rollDegrees.coerceIn(-45f, 45f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "car_roll"
    )
    val animatedLonG by animateFloatAsState(
        targetValue = (attitude.longitudinalAccelMps2 / 9.81f).coerceIn(-1.2f, 1.2f),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "car_lon_g"
    )
    val animatedLatG by animateFloatAsState(
        targetValue = (attitude.lateralAccelMps2 / 9.81f).coerceIn(-1.2f, 1.2f),
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "car_lat_g"
    )
    val carFacingScaleX by animateFloatAsState(
        targetValue = if (isReversing) -1f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium),
        label = "car_facing"
    )
    // Dynamic suspension squat (+accel lifts nose slightly) or brake dive (-accel dips nose)
    val suspensionSquatDeg by animateFloatAsState(
        targetValue = (-animatedLonG * 4.2f).coerceIn(-4.5f, 4.5f),
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "suspension_squat"
    )

    val inf = rememberInfiniteTransition(label = "dynamics_loop")
    val pulseGlow by inf.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_glow"
    )

    // Continuous moving asphalt phase (scrolls backward when going forward, forward when reversing)
    var roadPhase by remember { mutableFloatStateOf(0f) }
    var wheelSpinDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speedKmh, isReversing, isSecurityBlocked, state.dynamicsDirectionOverride) {
        if (isSecurityBlocked) return@LaunchedEffect
        val effectiveSimKmh = when {
            hasGpsMotion -> speedKmh.toFloat()
            state.dynamicsDirectionOverride != MotionDirection.AUTO -> 22f // lively preview speed in FWD/REV override
            else -> 0f
        }
        if (effectiveSimKmh <= 0.5f) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                val dtSec = if (lastNanos == 0L) 0.016f else ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos
                val dirSign = if (isReversing) 1f else -1f
                val cyclesPerSec = (effectiveSimKmh / 24f).coerceIn(0.45f, 3.2f)
                roadPhase = (roadPhase + dirSign * cyclesPerSec * dtSec + 100f) % 1f
                wheelSpinDeg = (wheelSpinDeg + 360f * cyclesPerSec * dtSec) % 360f
            }
        }
    }

    val gearColor by animateColorAsState(
        targetValue = when {
            isReversing -> Color(0xFFFF9100)
            hasGpsMotion -> accent
            else -> secondary
        },
        animationSpec = tween(320),
        label = "gear_color"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp),
                borderWidth = if (isSecurityBlocked) 2.dp else 1.2.dp,
                borderColor = if (isSecurityBlocked) SpeedGaugeDanger else null
            )
            .padding(12.dp)
            .testTag("spark_dynamics_card")
    ) {
        val isCompact = maxHeight < 340.dp

        if (isSecurityBlocked) {
            // STRICT SECURITY BLOCK (> 50 KM/H)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("spark_dynamics_blocked_overlay"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(SpeedGaugeDanger.copy(alpha = 0.24f), Color.Transparent)
                        ),
                        radius = size.minDimension * 0.42f * pulseGlow
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = SpeedGaugeDanger.copy(alpha = 0.20f),
                        border = BorderStroke(1.5.dp, SpeedGaugeDanger.copy(alpha = 0.65f)),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Blocked Above 50 km/h",
                                tint = SpeedGaugeDanger,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = tr("SIMULATION BLOCKED > 50 KM/H", "SIMULACIÓN BLOQUEADA > 50 KM/H"),
                        fontFamily = AeroHeaderFont,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        color = SpeedGaugeDanger,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tr(
                            "Hidden for driver safety at $speedKmh km/h. Road incline simulator resumes below 50 km/h.",
                            "Oculto por seguridad a $speedKmh km/h. El simulador se reanuda debajo de 50 km/h."
                        ),
                        fontFamily = AeroBodyFont,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. Expressive Header: Title + Segmented Mode Control (AUTO/FWD/REV) + CAL 0°
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.DirectionsCar,
                                contentDescription = "Spark GT Dynamics",
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = if (state.hideSparkGtIcons) {
                                tr("DRIVE DYNAMICS", "DINÁMICA DE MANEJO")
                            } else {
                                tr("SPARK DYNAMICS", "DINÁMICA SPARK")
                            },
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // M3 Segmented Gear Switcher (AUTO | FWD | REV)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, gearColor.copy(alpha = 0.40f)),
                            modifier = Modifier.testTag("dynamics_direction_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(
                                    MotionDirection.AUTO to tr("AUTO", "AUTO"),
                                    MotionDirection.FORWARD to tr("FWD", "ADEL"),
                                    MotionDirection.REVERSE to tr("REV", "REV")
                                ).forEach { (dir, shortText) ->
                                    val selected = state.dynamicsDirectionOverride == dir
                                    val chipColor = if (selected) {
                                        if (dir == MotionDirection.REVERSE) Color(0xFFFF9100) else gearColor
                                    } else {
                                        Color.Transparent
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(chipColor)
                                            .clickable { onSelectDirection(dir) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = shortText,
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (selected) contrastOn(chipColor) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                            }
                        }

                        if (!isDriverLocked) {
                            FilledTonalButton(
                                onClick = onCalibrateZero,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accent.copy(alpha = 0.22f),
                                    contentColor = accent
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(28.dp)
                                    .testTag("calibrate_dynamics_button")
                            ) {
                                Text(
                                    text = "CAL 0°",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // 2. Main 3D Perspective Telemetry Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = if (isDark) 0.14f else 0.16f),
                                    Color(0xFF0E1729).copy(alpha = if (isDark) 0.82f else 0.35f),
                                    Color(0xFF060B14).copy(alpha = if (isDark) 0.92f else 0.45f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Sky Cyber-Horizon Grid + Aerospace Pitch Protractor Arc
                    val visualPitch = animatedPitchDeg.coerceIn(-28f, 28f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height * 0.56f)
                        val horizonY = (size.height * 0.58f) + (visualPitch * 1.4.dp.toPx())

                        // Subtle horizon reference line (fixed level)
                        drawLine(
                            color = accent.copy(alpha = 0.22f),
                            start = Offset(12.dp.toPx(), size.height * 0.58f),
                            end = Offset(size.width - 12.dp.toPx(), size.height * 0.58f),
                            strokeWidth = 1.dp.toPx()
                        )

                        // Aerospace Inclinometer Protractor Arc around center
                        val arcRadius = minOf(size.width, size.height) * 0.44f
                        drawArc(
                            color = secondary.copy(alpha = 0.22f),
                            startAngle = -35f,
                            sweepAngle = 70f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                            size = Size(arcRadius * 2, arcRadius * 2),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = secondary.copy(alpha = 0.22f),
                            startAngle = 145f,
                            sweepAngle = 70f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                            size = Size(arcRadius * 2, arcRadius * 2),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Highlighted pitch sweep arc on leading edge
                        val activeAngle = if (isReversing) visualPitch else -visualPitch
                        if (abs(activeAngle) > 0.6f) {
                            drawArc(
                                color = accent,
                                startAngle = 0f,
                                sweepAngle = activeAngle,
                                useCenter = false,
                                topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                                size = Size(arcRadius * 2, arcRadius * 2),
                                style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }

                        // Moving Speed Grid Lines near Horizon for depth
                        val gridRows = 4
                        for (row in 1..gridRows) {
                            val t = row / gridRows.toFloat()
                            val y = horizonY - (t * size.height * 0.22f)
                            if (y > 8.dp.toPx() && y < size.height) {
                                drawLine(
                                    color = accent.copy(alpha = 0.08f * (1f - t * 0.5f)),
                                    start = Offset(18.dp.toPx(), y),
                                    end = Offset(size.width - 18.dp.toPx(), y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                    }

                    // Top-Left: Pitch & Grade % Telemetry Pill
                    val gradePct = (tan(Math.toRadians(animatedPitchDeg.toDouble())) * 100.0).toFloat()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x88070C16),
                        border = BorderStroke(1.dp, secondary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        val gradeLabel = when {
                            animatedPitchDeg > 1.5f -> tr("UPHILL +${String.format(Locale.US, "%.1f°", animatedPitchDeg)}", "SUBIDA +${String.format(Locale.US, "%.1f°", animatedPitchDeg)}")
                            animatedPitchDeg < -1.5f -> tr("DOWN ${String.format(Locale.US, "%.1f°", animatedPitchDeg)}", "BAJADA ${String.format(Locale.US, "%.1f°", animatedPitchDeg)}")
                            else -> tr("LEVEL ${String.format(Locale.US, "%.1f°", animatedPitchDeg)}", "PLANO ${String.format(Locale.US, "%.1f°", animatedPitchDeg)}")
                        }
                        Column(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
                            Text(
                                text = gradeLabel,
                                fontFamily = AeroDisplayFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = secondary
                            )
                            Text(
                                text = tr("GRADE ", "PEND. ") + String.format(Locale.US, "%+.0f%%", gradePct),
                                fontFamily = AeroHeaderFont,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    // Top-Right: Lateral Roll & Suspension Bank HUD (uses 2nd workspace Spark GT photo!)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x88070C16),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!state.hideSparkGtIcons) {
                                Image(
                                    painter = painterResource(id = R.drawable.spark_gt),
                                    contentDescription = "Spark GT Roll Angle",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(width = 38.dp, height = 22.dp)
                                        .graphicsLayer { rotationZ = animatedRollDeg.coerceIn(-25f, 25f) }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 22.dp)
                                        .graphicsLayer { rotationZ = animatedRollDeg.coerceIn(-25f, 25f) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = tr("BANK ", "INCL. ") + String.format(Locale.US, "%.1f°", abs(animatedRollDeg)),
                                    fontFamily = AeroDisplayFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = accent
                                )
                                Text(
                                    text = when {
                                        animatedRollDeg > 2f -> tr("RIGHT LEAN", "DERECHA")
                                        animatedRollDeg < -2f -> tr("LEFT LEAN", "IZQUIERDA")
                                        else -> tr("BALANCED", "ESTABLE")
                                    },
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    }

                    // Tilted Road & Car Assembly (Pitches cleanly with real incline degrees!)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = if (isReversing) visualPitch else -visualPitch
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Perspective Moving Asphalt Deck + Shoulder Glow + Scrolling Chevrons
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth(1.28f)
                                .height(if (isCompact) 62.dp else 76.dp)
                                .align(Alignment.BottomCenter)
                                .offset(y = (-6).dp)
                        ) {
                            val roadTop = size.height * 0.22f
                            val roadBottom = size.height
                            val roadPath = Path().apply {
                                moveTo(0f, roadTop)
                                lineTo(size.width, roadTop)
                                lineTo(size.width, roadBottom)
                                lineTo(0f, roadBottom)
                                close()
                            }
                            drawPath(
                                path = roadPath,
                                brush = Brush.verticalGradient(
                                    listOf(Color(0xFF1F2B3F), Color(0xFF0D1422))
                                )
                            )

                            // Illuminated top road edge
                            drawLine(
                                color = accent.copy(alpha = 0.85f),
                                start = Offset(0f, roadTop),
                                end = Offset(size.width, roadTop),
                                strokeWidth = 2.5.dp.toPx()
                            )

                            // Scrolling Center Dashed Highway Stripes
                            val dashPeriod = 52.dp.toPx()
                            val dashLength = 26.dp.toPx()
                            val shift = roadPhase * dashPeriod
                            val centerY = roadTop + (roadBottom - roadTop) * 0.45f
                            var x = -dashPeriod + shift
                            while (x < size.width + dashPeriod) {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.90f),
                                    start = Offset(x, centerY),
                                    end = Offset(x + dashLength, centerY),
                                    strokeWidth = 3.2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                x += dashPeriod
                            }

                            // Lower kerb distance ticks + speed chevrons
                            val kerbY = roadBottom - 5.dp.toPx()
                            val tickPeriod = dashPeriod * 0.65f
                            val tickShift = roadPhase * tickPeriod
                            var kx = -tickPeriod + tickShift
                            while (kx < size.width + tickPeriod) {
                                drawLine(
                                    color = gearColor.copy(alpha = 0.72f),
                                    start = Offset(kx, kerbY),
                                    end = Offset(kx + 11.dp.toPx(), kerbY),
                                    strokeWidth = 2.2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                kx += tickPeriod
                            }
                        }

                        // Spark GT Side Profile + Dynamic Lighting + Suspension Squat/Dive + Wheel Glow
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(y = if (isCompact) (-35).dp else (-44).dp)
                                .graphicsLayer {
                                    scaleX = carFacingScaleX
                                    rotationZ = suspensionSquatDeg
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .width(if (isCompact) 195.dp else 235.dp)
                                    .height(if (isCompact) 80.dp else 98.dp)
                            ) {
                                // Ground neon underglow under Spark GT
                                drawOval(
                                    brush = Brush.radialGradient(
                                        listOf(
                                            gearColor.copy(alpha = if (isDark) 0.62f else 0.34f),
                                            Color.Transparent
                                        )
                                    ),
                                    topLeft = Offset(size.width * 0.14f, size.height * 0.72f),
                                    size = Size(size.width * 0.68f, size.height * 0.25f)
                                )

                                // Forward LED Headlight Beam (or warm amber Reverse projection)
                                val beamColor = if (isReversing) Color(0xFFFFB74D) else Color(0xFFE0F7FA)
                                val beamAlpha = if (isDark) 0.42f else 0.20f
                                val beamPath = Path().apply {
                                    moveTo(size.width * 0.76f, size.height * 0.50f)
                                    lineTo(size.width * 1.18f, size.height * 0.24f)
                                    lineTo(size.width * 1.18f, size.height * 0.88f)
                                    close()
                                }
                                drawPath(
                                    path = beamPath,
                                    brush = Brush.horizontalGradient(
                                        listOf(beamColor.copy(alpha = beamAlpha), Color.Transparent),
                                        startX = size.width * 0.74f,
                                        endX = size.width * 1.18f
                                    )
                                )

                                // Reverse/Brake tail flare behind rear bumper
                                if (isReversing || animatedLonG < -0.15f) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(
                                                if (isReversing) Color.White.copy(alpha = 0.55f) else Color(0xFFFF3D57).copy(alpha = 0.65f),
                                                Color.Transparent
                                            )
                                        ),
                                        radius = 22.dp.toPx(),
                                        center = Offset(size.width * 0.16f, size.height * 0.52f)
                                    )
                                }

                                // Animated spinning wheel speed arcs under front & rear axles
                                val showSpin = hasGpsMotion || state.dynamicsDirectionOverride != MotionDirection.AUTO
                                if (showSpin) {
                                    val wheelRadius = 12.dp.toPx()
                                    val frontAxle = Offset(size.width * 0.70f, size.height * 0.76f)
                                    val rearAxle = Offset(size.width * 0.27f, size.height * 0.76f)
                                    val spinAngle = if (isReversing) -wheelSpinDeg else wheelSpinDeg
                                    listOf(frontAxle, rearAxle).forEach { axle ->
                                        rotate(degrees = spinAngle, pivot = axle) {
                                            drawArc(
                                                color = gearColor.copy(alpha = 0.85f),
                                                startAngle = 0f,
                                                sweepAngle = 110f,
                                                useCenter = false,
                                                topLeft = Offset(axle.x - wheelRadius, axle.y - wheelRadius),
                                                size = Size(wheelRadius * 2, wheelRadius * 2),
                                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                            drawArc(
                                                color = accent.copy(alpha = 0.65f),
                                                startAngle = 180f,
                                                sweepAngle = 110f,
                                                useCenter = false,
                                                topLeft = Offset(axle.x - wheelRadius, axle.y - wheelRadius),
                                                size = Size(wheelRadius * 2, wheelRadius * 2),
                                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!state.hideSparkGtIcons) {
                                Image(
                                    painter = painterResource(id = R.drawable.spark_gt_side_right),
                                    contentDescription = "Spark GT Side Simulator",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(if (isCompact) 70.dp else 88.dp)
                                        .width(if (isCompact) 148.dp else 188.dp)
                                )
                            } else {
                                CarSilhouetteCanvas(
                                    silhouette = state.vehicleSilhouette,
                                    accentColor = gearColor,
                                    secondaryColor = secondary,
                                    speedKmh = if (hasGpsMotion) speedKmh else if (state.dynamicsDirectionOverride != MotionDirection.AUTO) 22 else 0,
                                    pitchDegrees = 0f,
                                    isDarkTheme = isDark,
                                    isBraking = animatedLonG < -0.15f,
                                    isReverse = isReversing,
                                    showRoadLines = false,
                                    modifier = Modifier
                                        .height(if (isCompact) 70.dp else 88.dp)
                                        .width(if (isCompact) 148.dp else 188.dp)
                                )
                            }
                        }
                    }

                    // Bottom-Right Stage Overlay: Live 2D G-Force Friction Circle
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0x99060B14),
                        border = BorderStroke(1.dp, tertiary.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Canvas(modifier = Modifier.size(28.dp)) {
                                val r = size.minDimension / 2f - 1.dp.toPx()
                                val c = Offset(size.width / 2f, size.height / 2f)
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.22f),
                                    radius = r,
                                    center = c,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.14f),
                                    radius = r * 0.5f,
                                    center = c,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.18f),
                                    start = Offset(c.x - r, c.y),
                                    end = Offset(c.x + r, c.y),
                                    strokeWidth = 0.8.dp.toPx()
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.18f),
                                    start = Offset(c.x, c.y - r),
                                    end = Offset(c.x, c.y + r),
                                    strokeWidth = 0.8.dp.toPx()
                                )
                                val gx = (animatedLatG / 0.8f).coerceIn(-1f, 1f) * r * 0.85f
                                val gy = (-animatedLonG / 0.8f).coerceIn(-1f, 1f) * r * 0.85f
                                val dotPos = Offset(c.x + gx, c.y + gy)
                                drawLine(color = tertiary.copy(alpha = 0.55f), start = c, end = dotPos, strokeWidth = 1.5.dp.toPx())
                                drawCircle(color = tertiary, radius = 3.2.dp.toPx(), center = dotPos)
                            }
                            val totalG = sqrt(animatedLatG * animatedLatG + animatedLonG * animatedLonG)
                            Column {
                                Text(
                                    text = String.format(Locale.US, "%.2fG", totalG),
                                    fontFamily = AeroDisplayFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = tertiary
                                )
                                Text(
                                    text = "G-FORCE",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 7.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.68f)
                                )
                            }
                        }
                    }
                }

                // 3. Bottom Expressive Telemetry Metrics Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val accel = attitude.longitudinalAccelMps2
                    val statusText = when {
                        isReversing -> tr("REVERSE", "REVERSA")
                        !hasGpsMotion && state.dynamicsDirectionOverride == MotionDirection.AUTO -> tr("PARKED", "ESTAC.")
                        accel > 1.2f -> tr("ACCEL", "ACEL.")
                        accel < -1.2f -> tr("BRAKE", "FRENO")
                        else -> tr("CRUISE", "CRUCERO")
                    }
                    val totalG = sqrt(animatedLatG * animatedLatG + animatedLonG * animatedLonG)

                    DynamicsMetricChip(
                        label = tr("STATUS", "ESTADO"),
                        value = statusText,
                        color = gearColor,
                        modifier = Modifier.weight(1f)
                    )
                    DynamicsMetricChip(
                        label = tr("PITCH", "CABECEO"),
                        value = String.format(Locale.US, "%+.1f°", animatedPitchDeg),
                        color = secondary,
                        modifier = Modifier.weight(1f)
                    )
                    DynamicsMetricChip(
                        label = tr("G-LOAD", "FUERZA G"),
                        value = String.format(Locale.US, "%.2fG", totalG),
                        color = tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    DynamicsMetricChip(
                        label = "IMU",
                        value = if (attitude.hasLiveSamples) attitude.sensorSourceLabel else tr("NO SIGNAL", "SIN SEÑAL"),
                        color = if (attitude.hasLiveSamples) Color(0xFF00E676) else Color(0xFFFFB300),
                        showLiveDot = attitude.hasLiveSamples,
                        modifier = Modifier.weight(1.1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsMetricChip(
    label: String,
    value: String,
    color: Color,
    showLiveDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.34f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontFamily = AeroBodyFont,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showLiveDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
                Text(
                    text = value,
                    fontFamily = AeroHeaderFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = color,
                    maxLines = 1
                )
            }
        }
    }
}
