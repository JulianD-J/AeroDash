package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.abs

/**
 * Live turn-signal style corner ambient light strips along the left/right screen edges.
 * Softly breathes amber/accent light on the corresponding side during strong lateral cornering G-forces.
 */
@Composable
fun CornerGLightOverlay(
    lateralAccelMps2: Float,
    accentColor: Color,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!enabled) return

    val safeLat = if (lateralAccelMps2.isFinite()) lateralAccelMps2 else 0f
    val absLat = abs(safeLat)
    val threshold = 1.65f
    val rawIntensity = if (absLat > threshold) {
        ((absLat - threshold) / 4.2f).coerceIn(0f, 1f)
    } else 0f

    val targetLeft = if (safeLat > threshold) rawIntensity else 0f
    val targetRight = if (safeLat < -threshold) rawIntensity else 0f

    val leftAlpha by animateFloatAsState(
        targetValue = targetLeft,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 240f),
        label = "g_light_left"
    )
    val rightAlpha by animateFloatAsState(
        targetValue = targetRight,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 240f),
        label = "g_light_right"
    )

    if (leftAlpha < 0.02f && rightAlpha < 0.02f) return

    val inf = rememberInfiniteTransition(label = "g_light_pulse")
    val pulse by inf.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(380, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "g_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val stripWidth = (w * 0.14f).coerceAtLeast(48f)

        val amberGlow = Color(0xFFFFB300)
        val blendedColor = if (maxOf(leftAlpha, rightAlpha) > 0.55f) amberGlow else accentColor

        if (leftAlpha > 0.02f) {
            val a = (leftAlpha * 0.62f * pulse).coerceIn(0f, 0.72f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(blendedColor.copy(alpha = a), Color.Transparent),
                    startX = 0f,
                    endX = stripWidth
                ),
                topLeft = Offset(0f, 0f),
                size = Size(stripWidth, h)
            )
            // Crisp edge accent filament
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        amberGlow.copy(alpha = a * 1.25f),
                        blendedColor.copy(alpha = a * 1.25f),
                        Color.Transparent
                    )
                ),
                topLeft = Offset(0f, h * 0.08f),
                size = Size(6f, h * 0.84f)
            )
        }

        if (rightAlpha > 0.02f) {
            val a = (rightAlpha * 0.62f * pulse).coerceIn(0f, 0.72f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, blendedColor.copy(alpha = a)),
                    startX = w - stripWidth,
                    endX = w
                ),
                topLeft = Offset(w - stripWidth, 0f),
                size = Size(stripWidth, h)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        amberGlow.copy(alpha = a * 1.25f),
                        blendedColor.copy(alpha = a * 1.25f),
                        Color.Transparent
                    )
                ),
                topLeft = Offset(w - 6f, h * 0.08f),
                size = Size(6f, h * 0.84f)
            )
        }
    }
}
