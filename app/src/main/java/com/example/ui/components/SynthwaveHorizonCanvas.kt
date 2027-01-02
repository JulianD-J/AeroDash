package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.pow

/**
 * Retro Synthwave 80s grid horizon background:
 * Deep purple-indigo sky, glowing striped magenta/amber sunset sun,
 * wireframe neon mountains, and speed-synced perspective grid floor.
 */
@Composable
fun SynthwaveHorizonCanvas(
    speedKmh: Int = 0,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "synthwave_grid")
    val gridPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (speedKmh > 15) 950 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "synthwave_phase"
    )
    val starGlow by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "synthwave_stars"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val horizonY = h * 0.57f

        // 1. Sky gradient (deep midnight indigo -> violet -> hot magenta glow at horizon)
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color(0xFF0A0320),
                0.32f to Color(0xFF1A073D),
                0.54f to Color(0xFF560E6B),
                0.60f to Color(0xFFFF1E8E).copy(alpha = 0.72f),
                1.0f to Color(0xFF0A0218)
            )
        )

        // 2. Subtle retro starfield in upper sky
        val starCoords = listOf(
            0.08f to 0.12f, 0.17f to 0.22f, 0.25f to 0.09f, 0.34f to 0.19f,
            0.44f to 0.07f, 0.59f to 0.11f, 0.68f to 0.23f, 0.77f to 0.08f,
            0.84f to 0.18f, 0.92f to 0.11f, 0.14f to 0.35f, 0.89f to 0.33f,
            0.39f to 0.30f, 0.64f to 0.34f, 0.51f to 0.21f
        )
        starCoords.forEachIndexed { i, (fx, fy) ->
            val alpha = ((if (i % 2 == 0) starGlow else 1.2f - starGlow)).coerceIn(0.25f, 0.9f)
            drawCircle(
                color = if (i % 3 == 0) Color(0xFF00F0FF).copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                radius = if (i % 4 == 0) 2.4f else 1.5f,
                center = Offset(w * fx, h * fy)
            )
        }

        // 3. Giant glowing striped Synthwave sun
        val sunRadius = (minOf(w, h) * 0.24f)
        val sunCenter = Offset(w * 0.5f, horizonY - sunRadius * 0.34f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFF4D9E).copy(alpha = 0.50f),
                    Color(0xFFFF007F).copy(alpha = 0.20f),
                    Color.Transparent
                ),
                center = sunCenter,
                radius = sunRadius * 2.0f
            ),
            radius = sunRadius * 2.0f,
            center = sunCenter
        )

        clipRect(left = 0f, top = 0f, right = w, bottom = horizonY) {
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFF176),
                        Color(0xFFFF9100),
                        Color(0xFFFF177A)
                    ),
                    startY = sunCenter.y - sunRadius,
                    endY = sunCenter.y + sunRadius
                ),
                radius = sunRadius,
                center = sunCenter
            )
            // Signature horizontal retro scanline cuts on lower half of sun
            for (k in 0 until 6) {
                val bandY = sunCenter.y + sunRadius * (0.04f + k * 0.145f)
                val bandH = 3.2f + k * 2.3f
                drawRect(
                    color = Color(0xFF3E0B57).copy(alpha = 0.90f),
                    topLeft = Offset(sunCenter.x - sunRadius, bandY),
                    size = androidx.compose.ui.geometry.Size(sunRadius * 2f, bandH)
                )
            }
        }

        // 4. Rolling wireframe mountains along the horizon
        val mountainLeft = Path().apply {
            moveTo(0f, horizonY)
            lineTo(w * 0.08f, horizonY - h * 0.13f)
            lineTo(w * 0.16f, horizonY - h * 0.06f)
            lineTo(w * 0.24f, horizonY - h * 0.17f)
            lineTo(w * 0.34f, horizonY - h * 0.04f)
            lineTo(w * 0.41f, horizonY - h * 0.08f)
            lineTo(w * 0.46f, horizonY)
            close()
        }
        val mountainRight = Path().apply {
            moveTo(w * 0.54f, horizonY)
            lineTo(w * 0.62f, horizonY - h * 0.09f)
            lineTo(w * 0.69f, horizonY - h * 0.04f)
            lineTo(w * 0.78f, horizonY - h * 0.18f)
            lineTo(w * 0.87f, horizonY - h * 0.07f)
            lineTo(w * 0.94f, horizonY - h * 0.14f)
            lineTo(w, horizonY)
            close()
        }
        drawPath(mountainLeft, color = Color(0xFF14042D))
        drawPath(mountainRight, color = Color(0xFF14042D))
        drawPath(mountainLeft, color = Color(0xFF00F0FF).copy(alpha = 0.68f), style = Stroke(width = 2.0f))
        drawPath(mountainRight, color = Color(0xFFFF2DAF).copy(alpha = 0.68f), style = Stroke(width = 2.0f))

        // 5. Perspective neon floor backdrop
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF280548), Color(0xFF0E0220), Color(0xFF060110)),
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = androidx.compose.ui.geometry.Size(w, h - horizonY)
        )

        // Glowing horizon laser line
        drawLine(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF00F0FF), Color(0xFFFF2DAF), Color(0xFFFFE57F), Color(0xFFFF2DAF), Color(0xFF00F0FF))
            ),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 3.2f
        )

        // 6. Converging vertical perspective grid lines
        val vanishX = w * 0.5f
        val cols = 14
        for (i in -cols..cols) {
            val bottomX = vanishX + (i.toFloat() / (cols * 0.55f)) * w * 0.72f
            drawLine(
                color = Color(0xFFFF2DAF).copy(alpha = if (i == 0) 0.78f else 0.42f),
                start = Offset(vanishX, horizonY),
                end = Offset(bottomX, h),
                strokeWidth = if (i == 0) 2.2f else 1.4f
            )
        }

        // 7. Scrolling horizontal perspective lines (exponential spacing for realistic depth)
        val rows = 10
        for (r in 0 until rows) {
            val t = ((r.toFloat() + gridPhase) / rows.toFloat()).coerceIn(0f, 1f)
            val y = horizonY + (h - horizonY) * t.pow(2.15f)
            val alpha = (0.20f + t * 0.65f).coerceIn(0f, 0.85f)
            drawLine(
                color = if (r % 2 == 0) Color(0xFF00F0FF).copy(alpha = alpha * 0.65f) else Color(0xFFFF2DAF).copy(alpha = alpha),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.2f + t * 1.8f
            )
        }
    }
}
