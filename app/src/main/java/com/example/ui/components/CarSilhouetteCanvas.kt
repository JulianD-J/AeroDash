package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.model.VehicleSilhouette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated premium side-profile vehicle silhouette rendered purely via Compose Canvas.
 * Reacts smoothly to live speed (wheel spin + road streaks), IMU pitch/roll, headlights, and braking.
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

        // Ground shadow & ambient neon underglow
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = if (isDarkTheme) 0.34f else 0.22f),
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

        // Minimal Horizon mode: draw glowing horizon arc + telemetry bars instead of car body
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

        rotate(degrees = -clampedPitch, pivot = Offset(w * 0.5f, groundY - h * 0.18f)) {
            val spec = buildSilhouetteSpec(silhouette, w, groundY + bodyShiftY, h)

            // Soft LED headlight beam
            val beamPath = Path().apply {
                moveTo(spec.headlightCenter.x, spec.headlightCenter.y - h * 0.03f)
                lineTo(w * 0.99f, spec.headlightCenter.y - h * 0.11f)
                lineTo(w * 0.99f, groundY)
                lineTo(spec.headlightCenter.x, spec.headlightCenter.y + h * 0.04f)
                close()
            }
            drawPath(
                path = beamPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        (if (isDarkTheme) Color(0xFFE0F7FA) else accentColor).copy(alpha = if (isDarkTheme) 0.42f else 0.18f),
                        Color.Transparent
                    ),
                    startX = spec.headlightCenter.x,
                    endX = w * 0.99f
                )
            )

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

            // Car body metallic fill
            drawPath(
                path = spec.bodyPath,
                brush = Brush.verticalGradient(
                    colors = if (isDarkTheme) {
                        listOf(
                            Color(0xFF283A52),
                            Color(0xFF141E30),
                            Color(0xFF0A111D)
                        )
                    } else {
                        listOf(
                            Color(0xFF475569),
                            Color(0xFF1E293B),
                            Color(0xFF0F172A)
                        )
                    },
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

            // Cabin window glass fill + outline
            drawPath(
                path = spec.windowPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isDarkTheme) 0.42f else 0.34f),
                        Color(0xFF08101A).copy(alpha = 0.88f)
                    )
                )
            )
            drawPath(
                path = spec.windowPath,
                color = accentColor.copy(alpha = 0.70f),
                style = Stroke(width = 1.6f, join = StrokeJoin.Round)
            )

            // Subtle door / character crease line
            drawLine(
                color = accentColor.copy(alpha = 0.38f),
                start = Offset(w * 0.26f, groundY - h * 0.22f),
                end = Offset(w * 0.76f, groundY - h * 0.24f),
                strokeWidth = 1.8f,
                cap = StrokeCap.Round
            )

            // Headlight lens
            drawRoundRect(
                color = if (isDarkTheme) Color(0xFFE0FFFF) else Color.White,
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

            // Front & Rear Alloy Wheels
            drawAlloyWheel(
                center = Offset(spec.rearWheelX, groundY - spec.wheelRadius * 0.88f),
                radius = spec.wheelRadius,
                accentColor = accentColor,
                angleDeg = wheelAngleDeg
            )
            drawAlloyWheel(
                center = Offset(spec.frontWheelX, groundY - spec.wheelRadius * 0.88f),
                radius = spec.wheelRadius,
                accentColor = accentColor,
                angleDeg = wheelAngleDeg
            )
        }
    }
}

private data class SilhouetteSpec(
    val bodyPath: Path,
    val windowPath: Path,
    val rearWheelX: Float,
    val frontWheelX: Float,
    val wheelRadius: Float,
    val headlightCenter: Offset,
    val taillightCenter: Offset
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
            SilhouetteSpec(body, win, px(0.28f), px(0.73f), h * 0.135f, Offset(px(0.84f), py(0.26f)), Offset(px(0.155f), py(0.30f)))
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
            SilhouetteSpec(body, win, px(0.29f), px(0.72f), h * 0.125f, Offset(px(0.82f), py(0.22f)), Offset(px(0.17f), py(0.29f)))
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
            SilhouetteSpec(body, win, px(0.25f), px(0.76f), h * 0.135f, Offset(px(0.86f), py(0.27f)), Offset(px(0.115f), py(0.28f)))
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
            SilhouetteSpec(body, win, px(0.27f), px(0.74f), h * 0.125f, Offset(px(0.86f), py(0.21f)), Offset(px(0.13f), py(0.25f)))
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
            SilhouetteSpec(body, win, px(0.27f), px(0.75f), h * 0.132f, Offset(px(0.85f), py(0.20f)), Offset(px(0.13f), py(0.24f)))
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
            SilhouetteSpec(body, win, px(0.27f), px(0.74f), h * 0.128f, Offset(px(0.85f), py(0.19f)), Offset(px(0.14f), py(0.24f)))
        }
    }
}

private fun DrawScope.drawAlloyWheel(
    center: Offset,
    radius: Float,
    accentColor: Color,
    angleDeg: Float
) {
    // Tire
    drawCircle(color = Color(0xFF0A0F18), radius = radius, center = center)
    drawCircle(
        color = Color(0xFF334155),
        radius = radius,
        center = center,
        style = Stroke(width = radius * 0.22f)
    )
    // Rim glow ring
    drawCircle(
        color = accentColor.copy(alpha = 0.85f),
        radius = radius * 0.62f,
        center = center,
        style = Stroke(width = 2.2f)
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
    // Center hub
    drawCircle(color = accentColor, radius = radius * 0.18f, center = center)
}
