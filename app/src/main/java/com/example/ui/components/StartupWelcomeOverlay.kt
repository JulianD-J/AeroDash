package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CarStyleConfig
import com.example.model.VehicleSilhouette
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.SpeedGaugeDanger
import com.example.ui.theme.SpeedGaugeWarning
import com.example.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Startup welcome sequence:
 * Car silhouette drives smoothly in from the left with headlights flaring on
 * as the glowing speedometer sweeps 0 -> 220 -> 0 km/h. Tap anywhere to skip.
 */
@Composable
fun StartupWelcomeOverlay(
    visible: Boolean,
    silhouette: VehicleSilhouette,
    carStyle: CarStyleConfig,
    accentColor: Color,
    secondaryColor: Color,
    isSynthwave: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val carSlide = remember { Animatable(-0.85f) }
    val headlightFlare = remember { Animatable(0f) }
    val gaugeSweep = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        carSlide.snapTo(-0.85f)
        headlightFlare.snapTo(0f)
        gaugeSweep.snapTo(0f)
        textAlpha.snapTo(0f)

        launch {
            carSlide.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1050, easing = LinearOutSlowInEasing)
            )
        }
        launch {
            delay(320L)
            headlightFlare.animateTo(1.65f, tween(420, easing = FastOutSlowInEasing))
            headlightFlare.animateTo(1.0f, tween(480, easing = FastOutSlowInEasing))
        }
        launch {
            delay(180L)
            textAlpha.animateTo(1f, tween(500))
        }
        launch {
            delay(250L)
            gaugeSweep.animateTo(1.0f, tween(850, easing = FastOutSlowInEasing))
            delay(120L)
            gaugeSweep.animateTo(0f, tween(780, easing = FastOutSlowInEasing))
        }

        delay(2700L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420)),
        modifier = modifier
            .fillMaxSize()
            .testTag("startup_welcome_overlay")
    ) {
        val displayedKmh = (gaugeSweep.value * 220f).roundToInt().coerceIn(0, 220)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF040710))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSynthwave) {
                SynthwaveHorizonCanvas(speedKmh = displayedKmh)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x44050212))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.20f),
                                    Color(0xFF050914)
                                )
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
                ) {
                    Text(
                        text = "AERODASH COCKPIT",
                        fontFamily = AeroHeaderFont,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.2.sp,
                        color = Color.White
                    )
                    Text(
                        text = tr("SYSTEM CHECK · READY TO DRIVE", "CHEQUEO DE SISTEMA · LISTO PARA RODAR"),
                        fontFamily = AeroBodyFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        color = accentColor
                    )
                }

                // Hero row: animated driving car silhouette + sweeping 0->220->0 gauge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1.35f)
                            .graphicsLayer {
                                translationX = carSlide.value * 900f
                            }
                    ) {
                        CarSilhouetteCanvas(
                            silhouette = if (silhouette == VehicleSilhouette.NONE_HORIZON) VehicleSilhouette.SPORT_COUPE else silhouette,
                            accentColor = accentColor,
                            secondaryColor = secondaryColor,
                            speedKmh = if (displayedKmh > 10) displayedKmh else 75,
                            isDarkTheme = true,
                            showRoadLines = true,
                            carStyle = carStyle,
                            headlightFlare = headlightFlare.value,
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(165.dp)
                        )
                        if (carStyle.licensePlateText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LicensePlateTag(
                                plateText = carStyle.licensePlateText,
                                style = carStyle.licensePlateStyle,
                                neonColor = Color(carStyle.rimGlowArgb.toInt())
                            )
                        }
                    }

                    // Sweeping startup tachometer/speedometer
                    Box(
                        modifier = Modifier
                            .weight(0.75f)
                            .size(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(170.dp)) {
                            val d = minOf(size.width, size.height) * 0.88f
                            val strokeW = 14.dp.toPx()
                            val tl = Offset((size.width - d) / 2f, (size.height - d) / 2f)
                            val arcSz = Size(d, d)
                            val c = Offset(size.width / 2f, size.height / 2f)

                            drawArc(
                                color = Color(0x28FFFFFF),
                                startAngle = 150f,
                                sweepAngle = 240f,
                                useCenter = false,
                                topLeft = tl,
                                size = arcSz,
                                style = Stroke(strokeW, cap = StrokeCap.Round)
                            )
                            val sweep = gaugeSweep.value * 240f
                            if (sweep > 1f) {
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        0f to accentColor,
                                        0.55f to secondaryColor,
                                        0.82f to SpeedGaugeWarning,
                                        1f to SpeedGaugeDanger
                                    ),
                                    startAngle = 150f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = tl,
                                    size = arcSz,
                                    style = Stroke(strokeW, cap = StrokeCap.Round)
                                )
                                val rad = Math.toRadians((150f + sweep).toDouble())
                                val nr = d / 2f
                                val tip = Offset(
                                    (c.x + nr * cos(rad)).toFloat(),
                                    (c.y + nr * sin(rad)).toFloat()
                                )
                                drawLine(
                                    color = Color.White,
                                    start = c,
                                    end = tip,
                                    strokeWidth = 3.5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawCircle(color = accentColor, radius = 6.dp.toPx(), center = c)
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$displayedKmh",
                                fontFamily = AeroDisplayFont,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Text(
                                text = "KM/H",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                    }
                }

                Text(
                    text = tr("Tap anywhere to skip", "Toca para omitir"),
                    fontFamily = AeroBodyFont,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
                )
            }
        }
    }
}
