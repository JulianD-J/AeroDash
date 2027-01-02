package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CarStyleConfig
import com.example.model.LicensePlateStyle
import com.example.model.VehicleSilhouette
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated premium side-profile vehicle silhouette rendered purely via Compose Canvas.
 * Supports custom body paint, glass tint, rim glow, headlight temperature, optional sport spoiler
 * & roof-rack, live wheel spin, IMU pitch/roll, braking glow, and startup headlight flare.
 */
@Composable
fun CarSilhouetteCanvas(
    silhouette: VehicleSilhouette,
    accentColor: Color,
    secondaryColor: Color,
    speedKmh: Int = 0,
    pitchDegrees: Float = 0f,
    isDarkTheme: Boolean = true,
    isBraking: Boolean = false,
    isReverse: Boolean = false,
    showRoadLines: Boolean = true,
    carStyle: CarStyleConfig = CarStyleConfig(),
    headlightFlare: Float = 1f,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "car_silhouette_motion")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wheel_and_road_phase"
    )
    val idleBreath by infinite.animateFloat(
        initialValue = -1.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val customBodyBase = Color(carStyle.bodyColorArgb.toInt())
    val customGlassTint = Color(carStyle.glassTintArgb.toInt())
    val customRimGlow = Color(carStyle.rimGlowArgb.toInt())
    val customHeadlight = Color(carStyle.headlightColorArgb.toInt())

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val groundY = h * 0.78f
        val speedFactor = (speedKmh / 100f).coerceIn(0f, 1.8f)
        val dirSign = if (isReverse) -1f else 1f
        val wheelAngleDeg = if (speedKmh > 0) {
            animPhase * 360f * (1f + speedFactor * 2.4f) * dirSign
        } else {
            0f
        }

        // Ground shadow & ambient neon underglow tinted with rim glow
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    customRimGlow.copy(alpha = if (isDarkTheme) 0.34f else 0.22f),
                    secondaryColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(w * 0.50f, groundY + h * 0.04f),
                radius = w * 0.44f
            ),
            topLeft = Offset(w * 0.06f, groundY - h * 0.05f),
            size = Size(w * 0.88f, h * 0.16f)
        )

        // Subtle moving road horizon lines
        if (showRoadLines) {
            val roadAlpha = if (isDarkTheme) 0.30f else 0.24f
            drawLine(
                color = accentColor.copy(alpha = roadAlpha),
                start = Offset(w * 0.04f, groundY),
                end = Offset(w * 0.96f, groundY),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )
            val dashCount = 6
            val dashOffset = if (speedKmh > 0) (animPhase * (1f + speedFactor * 1.5f) * -dirSign) else 0f
            for (i in 0 until dashCount) {
                var frac = ((i.toFloat() / dashCount) + dashOffset) % 1f
                if (frac < 0f) frac += 1f
                val startX = w * (0.05f + frac * 0.86f)
                val dashLen = w * (0.045f + speedFactor * 0.03f)
                drawLine(
                    color = accentColor.copy(alpha = roadAlpha * 0.85f),
                    start = Offset(startX, groundY + h * 0.065f),
                    end = Offset((startX + dashLen).coerceAtMost(w * 0.96f), groundY + h * 0.065f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Minimal Horizon mode
        if (silhouette == VehicleSilhouette.NONE_HORIZON) {
            val cx = w * 0.5f
            val cy = h * 0.56f
            drawArc(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, accentColor, secondaryColor, Color.Transparent)),
                startAngle = 190f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.36f, cy - h * 0.26f),
                size = Size(w * 0.72f, h * 0.52f),
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(accentColor.copy(alpha = 0.45f), Color.Transparent)),
                radius = h * 0.14f,
                center = Offset(cx, cy - h * 0.02f)
            )
            return@Canvas
        }

        // Pitch tilt around car center
        val clampedPitch = pitchDegrees.coerceIn(-12f, 12f)
        val bodyShiftY = if (speedKmh == 0) idleBreath else (sin(animPhase * 2f * PI).toFloat() * (0.8f + speedFactor))

        // Speed streak lines behind car when moving
        if (speedKmh >= 20) {
            val streakAlpha = (speedKmh / 140f).coerceIn(0.12f, 0.55f)
            val streakLen = w * (0.08f + speedFactor * 0.07f)
            val yPositions = listOf(h * 0.34f, h * 0.47f, h * 0.58f)
            yPositions.forEachIndexed { idx, y ->
                val phaseShift = ((animPhase + idx * 0.33f) % 1f) * w * 0.14f
                val sx = (w * 0.03f + phaseShift).coerceAtMost(w * 0.24f)
                drawLine(
                    color = accentColor.copy(alpha = streakAlpha * (1f - idx * 0.15f)),
                    start = Offset(sx, y),
                    end = Offset((sx - streakLen).coerceAtLeast(0f), y),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round
                )
            }
        }

        val flareClamped = headlightFlare.coerceIn(0f, 1.8f)

        rotate(degrees = -clampedPitch, pivot = Offset(w * 0.5f, groundY - h * 0.18f)) {
            val spec = buildSilhouetteSpec(silhouette, w, groundY + bodyShiftY, h)

            // Custom LED headlight beam with optional startup flare boost
            if (flareClamped > 0.05f) {
                val beamAlpha = ((if (isDarkTheme) 0.42f else 0.20f) * flareClamped).coerceIn(0f, 0.85f)
                val beamPath = Path().apply {
                    moveTo(spec.headlightCenter.x, spec.headlightCenter.y - h * 0.03f)
                    lineTo(w * 0.99f, spec.headlightCenter.y - h * (0.11f + 0.06f * (flareClamped - 1f).coerceAtLeast(0f)))
                    lineTo(w * 0.99f, groundY + h * 0.01f)
                    lineTo(spec.headlightCenter.x, spec.headlightCenter.y + h * 0.04f)
                    close()
                }
                drawPath(
                    path = beamPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            customHeadlight.copy(alpha = beamAlpha),
                            customHeadlight.copy(alpha = beamAlpha * 0.25f),
                            Color.Transparent
                        ),
                        startX = spec.headlightCenter.x,
                        endX = w * 0.99f
                    )
                )
            }

            // Braking red taillight glow
            if (isBraking) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFFF1744).copy(alpha = 0.72f), Color.Transparent),
                        center = spec.taillightCenter,
                        radius = h * 0.20f
                    ),
                    radius = h * 0.20f,
                    center = spec.taillightCenter
                )
            }

            // Optional roof-rack
            if (carStyle.hasRoofRack) {
                val rxStart = spec.roofRackStart.x
                val rxEnd = spec.roofRackEnd.x
                val ry = spec.roofRackStart.y
                val barY = ry - h * 0.055f
                drawLine(
                    color = accentColor.copy(alpha = 0.85f),
                    start = Offset(rxStart, ry),
                    end = Offset(rxStart + w * 0.01f, barY),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.85f),
                    start = Offset(rxEnd, ry),
                    end = Offset(rxEnd - w * 0.01f, barY),
                    strokeWidth = 2.6f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFE2E8F0).copy(alpha = 0.9f),
                    start = Offset(rxStart - w * 0.01f, barY),
                    end = Offset(rxEnd + w * 0.01f, barY),
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
                // Cross-rail glow ticks
                val midX = (rxStart + rxEnd) / 2f
                drawCircle(color = accentColor, radius = 2.6f, center = Offset(midX, barY))
            }

            // Optional rear sport spoiler
            if (carStyle.hasSpoiler) {
                val sBase = spec.spoilerAnchor
                val strutTop = Offset(sBase.x - w * 0.025f, sBase.y - h * 0.11f)
                val bladeStart = Offset(sBase.x - w * 0.068f, sBase.y - h * 0.13f)
                val bladeEnd = Offset(sBase.x + w * 0.015f, sBase.y - h * 0.095f)
                drawLine(
                    color = lighten(customBodyBase, 0.25f),
                    start = sBase,
                    end = strutTop,
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = customBodyBase,
                    start = bladeStart,
                    end = bladeEnd,
                    strokeWidth = 5.5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = bladeStart,
                    end = bladeEnd,
                    strokeWidth = 2.0f,
                    cap = StrokeCap.Round
                )
            }

            // Car body custom metallic gradient fill
            val bodyTop = lighten(customBodyBase, 0.24f)
            val bodyMid = customBodyBase
            val bodyBot = darken(customBodyBase, 0.52f)
            drawPath(
                path = spec.bodyPath,
                brush = Brush.verticalGradient(
                    colors = listOf(bodyTop, bodyMid, bodyBot),
                    startY = h * 0.16f,
                    endY = groundY
                )
            )

            // Car body neon outline
            drawPath(
                path = spec.bodyPath,
                brush = Brush.horizontalGradient(listOf(secondaryColor, accentColor, Color.White.copy(alpha = 0.85f))),
                style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Cabin window custom glass tint fill + outline
            drawPath(
                path = spec.windowPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        customGlassTint.copy(alpha = if (isDarkTheme) 0.50f else 0.42f),
                        Color(0xFF060C14).copy(alpha = 0.88f)
                    )
                )
            )
            drawPath(
                path = spec.windowPath,
                color = customGlassTint.copy(alpha = 0.82f),
                style = Stroke(width = 1.8f, join = StrokeJoin.Round)
            )

            // Subtle door / character crease line
            drawLine(
                color = accentColor.copy(alpha = 0.40f),
                start = Offset(w * 0.26f, groundY - h * 0.22f),
                end = Offset(w * 0.76f, groundY - h * 0.24f),
                strokeWidth = 1.8f,
                cap = StrokeCap.Round
            )

            // Headlight lens & flare halo
            if (flareClamped > 0.3f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            customHeadlight.copy(alpha = (0.55f * flareClamped).coerceAtMost(0.95f)),
                            Color.Transparent
                        ),
                        center = spec.headlightCenter,
                        radius = h * (0.09f + 0.06f * (flareClamped - 1f).coerceAtLeast(0f))
                    ),
                    radius = h * (0.09f + 0.06f * (flareClamped - 1f).coerceAtLeast(0f)),
                    center = spec.headlightCenter
                )
            }
            drawRoundRect(
                color = customHeadlight,
                topLeft = Offset(spec.headlightCenter.x - w * 0.028f, spec.headlightCenter.y - h * 0.018f),
                size = Size(w * 0.056f, h * 0.036f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Taillight lens
            drawRoundRect(
                color = if (isBraking) Color(0xFFFF1744) else Color(0xFFFF5252).copy(alpha = 0.85f),
                topLeft = Offset(spec.taillightCenter.x - w * 0.018f, spec.taillightCenter.y - h * 0.020f),
                size = Size(w * 0.040f, h * 0.040f),
                cornerRadius = CornerRadius(6f, 6f)
            )

            // Front & Rear Alloy Wheels with custom rim glow
            drawAlloyWheel(
                center = Offset(spec.rearWheelX, groundY - spec.wheelRadius * 0.88f),
                radius = spec.wheelRadius,
                rimGlowColor = customRimGlow,
                angleDeg = wheelAngleDeg
            )
            drawAlloyWheel(
                center = Offset(spec.frontWheelX, groundY - spec.wheelRadius * 0.88f),
                radius = spec.wheelRadius,
                rimGlowColor = customRimGlow,
                angleDeg = wheelAngleDeg
            )
        }
    }
}

/**
 * Custom neon / Colombian yellow / classic white license plate badge displayed under the vehicle silhouette.
 */
@Composable
fun LicensePlateTag(
    plateText: String,
    style: LicensePlateStyle,
    neonColor: Color,
    modifier: Modifier = Modifier
) {
    val clean = plateText.trim().uppercase().take(10)
    if (clean.isEmpty()) return

    val (bgColor, borderColor, textColor, subLabel) = when (style) {
        LicensePlateStyle.CO_YELLOW -> Quad(Color(0xFFFFD600), Color(0xFF1A1A1A), Color(0xFF0F172A), "COLOMBIA")
        LicensePlateStyle.CLASSIC_WHITE -> Quad(Color(0xFFF8FAFC), Color(0xFF334155), Color(0xFF0F172A), "AERODASH")
        LicensePlateStyle.DARK_NEON -> Quad(Color(0xFF090D16), neonColor, Color.White, "CUSTOM GT")
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(if (style == LicensePlateStyle.DARK_NEON) 1.5.dp else 1.8.dp, borderColor),
        shadowElevation = if (style == LicensePlateStyle.DARK_NEON) 6.dp else 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = clean,
                fontFamily = AeroDisplayFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.6.sp,
                color = textColor,
                maxLines = 1
            )
            Text(
                text = subLabel,
                fontFamily = AeroHeaderFont,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp,
                color = if (style == LicensePlateStyle.DARK_NEON) neonColor else textColor.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

private data class SilhouetteSpec(
    val bodyPath: Path,
    val windowPath: Path,
    val rearWheelX: Float,
    val frontWheelX: Float,
    val wheelRadius: Float,
    val headlightCenter: Offset,
    val taillightCenter: Offset,
    val spoilerAnchor: Offset,
    val roofRackStart: Offset,
    val roofRackEnd: Offset
)

private fun buildSilhouetteSpec(
    type: VehicleSilhouette,
    w: Float,
    groundY: Float,
    h: Float
): SilhouetteSpec {
    fun px(fx: Float) = w * fx
    fun py(fy: Float) = groundY - h * fy

    return when (type) {
        VehicleSilhouette.SUV -> {
            val body = Path().apply {
                moveTo(px(0.14f), py(0.11f))
                lineTo(px(0.14f), py(0.36f))
                lineTo(px(0.20f), py(0.56f))
                lineTo(px(0.58f), py(0.58f))
                lineTo(px(0.70f), py(0.36f))
                lineTo(px(0.86f), py(0.31f))
                lineTo(px(0.88f), py(0.16f))
                lineTo(px(0.83f), py(0.11f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.21f), py(0.38f))
                lineTo(px(0.24f), py(0.52f))
                lineTo(px(0.56f), py(0.53f))
                lineTo(px(0.66f), py(0.38f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.28f), px(0.73f), h * 0.135f,
                Offset(px(0.84f), py(0.26f)), Offset(px(0.155f), py(0.30f)),
                Offset(px(0.20f), py(0.56f)), Offset(px(0.24f), py(0.57f)), Offset(px(0.56f), py(0.58f))
            )
        }
        VehicleSilhouette.HATCHBACK -> {
            val body = Path().apply {
                moveTo(px(0.16f), py(0.10f))
                lineTo(px(0.15f), py(0.34f))
                lineTo(px(0.25f), py(0.52f))
                lineTo(px(0.55f), py(0.53f))
                lineTo(px(0.68f), py(0.32f))
                lineTo(px(0.84f), py(0.26f))
                lineTo(px(0.86f), py(0.14f))
                lineTo(px(0.81f), py(0.10f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.24f), py(0.35f))
                lineTo(px(0.30f), py(0.48f))
                lineTo(px(0.53f), py(0.49f))
                lineTo(px(0.63f), py(0.34f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.29f), px(0.72f), h * 0.125f,
                Offset(px(0.82f), py(0.22f)), Offset(px(0.17f), py(0.29f)),
                Offset(px(0.24f), py(0.50f)), Offset(px(0.29f), py(0.525f)), Offset(px(0.53f), py(0.53f))
            )
        }
        VehicleSilhouette.PICKUP -> {
            val body = Path().apply {
                moveTo(px(0.10f), py(0.12f))
                lineTo(px(0.10f), py(0.34f))
                lineTo(px(0.37f), py(0.34f))
                lineTo(px(0.41f), py(0.56f))
                lineTo(px(0.61f), py(0.56f))
                lineTo(px(0.70f), py(0.35f))
                lineTo(px(0.89f), py(0.32f))
                lineTo(px(0.90f), py(0.15f))
                lineTo(px(0.85f), py(0.12f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.43f), py(0.37f))
                lineTo(px(0.44f), py(0.51f))
                lineTo(px(0.59f), py(0.51f))
                lineTo(px(0.66f), py(0.37f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.25f), px(0.76f), h * 0.135f,
                Offset(px(0.86f), py(0.27f)), Offset(px(0.115f), py(0.28f)),
                Offset(px(0.13f), py(0.34f)), Offset(px(0.43f), py(0.56f)), Offset(px(0.60f), py(0.56f))
            )
        }
        VehicleSilhouette.SEDAN -> {
            val body = Path().apply {
                moveTo(px(0.11f), py(0.10f))
                lineTo(px(0.11f), py(0.28f))
                lineTo(px(0.24f), py(0.32f))
                lineTo(px(0.35f), py(0.49f))
                lineTo(px(0.58f), py(0.49f))
                lineTo(px(0.70f), py(0.31f))
                lineTo(px(0.88f), py(0.25f))
                lineTo(px(0.90f), py(0.13f))
                lineTo(px(0.85f), py(0.10f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.30f), py(0.33f))
                lineTo(px(0.38f), py(0.45f))
                lineTo(px(0.56f), py(0.45f))
                lineTo(px(0.66f), py(0.32f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.27f), px(0.74f), h * 0.125f,
                Offset(px(0.86f), py(0.21f)), Offset(px(0.13f), py(0.25f)),
                Offset(px(0.14f), py(0.285f)), Offset(px(0.37f), py(0.49f)), Offset(px(0.56f), py(0.49f))
            )
        }
        VehicleSilhouette.ELECTRIC_GT -> {
            val body = Path().apply {
                moveTo(px(0.10f), py(0.10f))
                lineTo(px(0.12f), py(0.26f))
                quadraticTo(px(0.25f), py(0.35f), px(0.38f), py(0.46f))
                quadraticTo(px(0.55f), py(0.50f), px(0.69f), py(0.31f))
                quadraticTo(px(0.82f), py(0.27f), px(0.90f), py(0.18f))
                lineTo(px(0.88f), py(0.10f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.31f), py(0.32f))
                quadraticTo(px(0.45f), py(0.47f), px(0.65f), py(0.32f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.27f), px(0.75f), h * 0.132f,
                Offset(px(0.85f), py(0.20f)), Offset(px(0.13f), py(0.24f)),
                Offset(px(0.15f), py(0.27f)), Offset(px(0.40f), py(0.47f)), Offset(px(0.57f), py(0.46f))
            )
        }
        else -> { // SPORT_COUPE
            val body = Path().apply {
                moveTo(px(0.12f), py(0.10f))
                lineTo(px(0.13f), py(0.27f))
                lineTo(px(0.27f), py(0.31f))
                lineTo(px(0.39f), py(0.46f))
                lineTo(px(0.57f), py(0.46f))
                lineTo(px(0.71f), py(0.29f))
                lineTo(px(0.89f), py(0.21f))
                lineTo(px(0.90f), py(0.12f))
                lineTo(px(0.85f), py(0.10f))
                close()
            }
            val win = Path().apply {
                moveTo(px(0.32f), py(0.31f))
                lineTo(px(0.41f), py(0.42f))
                lineTo(px(0.55f), py(0.42f))
                lineTo(px(0.66f), py(0.30f))
                close()
            }
            SilhouetteSpec(
                body, win, px(0.27f), px(0.74f), h * 0.128f,
                Offset(px(0.85f), py(0.19f)), Offset(px(0.14f), py(0.24f)),
                Offset(px(0.15f), py(0.275f)), Offset(px(0.40f), py(0.46f)), Offset(px(0.56f), py(0.46f))
            )
        }
    }
}

private fun DrawScope.drawAlloyWheel(
    center: Offset,
    radius: Float,
    rimGlowColor: Color,
    angleDeg: Float
) {
    drawCircle(color = Color(0xFF0A0F18), radius = radius, center = center)
    drawCircle(
        color = Color(0xFF334155),
        radius = radius,
        center = center,
        style = Stroke(width = radius * 0.22f)
    )
    // Soft outer rim glow halo
    drawCircle(
        color = rimGlowColor.copy(alpha = 0.28f),
        radius = radius * 0.72f,
        center = center,
        style = Stroke(width = 4.2f)
    )
    // Rim glow ring
    drawCircle(
        color = rimGlowColor.copy(alpha = 0.92f),
        radius = radius * 0.62f,
        center = center,
        style = Stroke(width = 2.4f)
    )
    // Spinning spokes
    val spokes = 5
    for (s in 0 until spokes) {
        val rad = ((angleDeg + s * (360f / spokes)) * PI / 180.0)
        val ex = center.x + (radius * 0.58f * cos(rad)).toFloat()
        val ey = center.y + (radius * 0.58f * sin(rad)).toFloat()
        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = center,
            end = Offset(ex, ey),
            strokeWidth = 2.2f,
            cap = StrokeCap.Round
        )
    }
    drawCircle(color = rimGlowColor, radius = radius * 0.18f, center = center)
}

private fun lighten(color: Color, factor: Float): Color = Color(
    red = (color.red + (1f - color.red) * factor).coerceIn(0f, 1f),
    green = (color.green + (1f - color.green) * factor).coerceIn(0f, 1f),
    blue = (color.blue + (1f - color.blue) * factor).coerceIn(0f, 1f),
    alpha = 1f
)

private fun darken(color: Color, factor: Float): Color = Color(
    red = (color.red * (1f - factor)).coerceIn(0f, 1f),
    green = (color.green * (1f - factor)).coerceIn(0f, 1f),
    blue = (color.blue * (1f - factor)).coerceIn(0f, 1f),
    alpha = 1f
)
