package com.example.util

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.DynamicGlassColors
import com.example.model.GlassStyle

/**
 * Razor-Sharp Automotive Cockpit Glass Surface Modifier.
 *
 * - NO child-blurring (preserves crisp typography on Android 10 head units).
 * - Multi-stop tonal gradient with subtle accent sheen & crisp specular border.
 * - Supports GlassStyle (Aero Glass / Smoked Cockpit / Sunburst Contrast).
 */
fun Modifier.glassmorphicSurface(
    isDark: Boolean,
    dynamicColors: DynamicGlassColors? = null,
    glassStyle: GlassStyle = GlassStyle.TRANSLUCENT,
    shape: Shape = RoundedCornerShape(24.dp),
    borderWidth: Dp = 1.dp,
    borderColor: Color? = null
): Modifier {
    val primaryGlow = dynamicColors?.primaryAccent ?: Color(0xFF00E5FF)
    val secondaryGlow = dynamicColors?.secondaryAccent ?: Color(0xFF7C4DFF)
    val tintBase = dynamicColors?.surfaceTint ?: Color(0xFF0B111A)

    val backgroundBrush = if (isDark) {
        val alphaTop = (glassStyle.darkAlpha * 0.86f).coerceIn(0.62f, 0.90f)
        val alphaBottom = (glassStyle.darkAlpha + 0.04f).coerceIn(0.72f, 0.94f)
        val top = tintBase.copy(alpha = alphaTop)
        val mid = Color(0xFF121C2D).copy(alpha = alphaBottom)
        val bottom = Color(0xFF0A111D).copy(alpha = alphaBottom)
        Brush.verticalGradient(listOf(top, mid, bottom))
    } else {
        val alphaTop = glassStyle.lightAlpha
        val alphaBottom = (glassStyle.lightAlpha + 0.06f).coerceAtMost(0.98f)
        val top = Color(0xFFF8FAFC).copy(alpha = alphaTop)
        val bottom = Color(0xFFE2E8F0).copy(alpha = alphaBottom)
        Brush.verticalGradient(listOf(top, bottom))
    }

    var modifier = this
        .clip(shape)
        .background(brush = backgroundBrush, shape = shape)

    if (borderWidth > 0.dp) {
        val strokeBrush = if (borderColor != null) {
            Brush.linearGradient(listOf(borderColor, borderColor.copy(alpha = 0.7f)))
        } else if (isDark) {
            Brush.linearGradient(
                listOf(
                    primaryGlow.copy(alpha = 0.65f),
                    Color.White.copy(alpha = 0.18f),
                    secondaryGlow.copy(alpha = 0.42f)
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    primaryGlow.copy(alpha = 0.55f),
                    Color(0x330F172A),
                    secondaryGlow.copy(alpha = 0.35f)
                )
            )
        }
        modifier = modifier.border(width = borderWidth, brush = strokeBrush, shape = shape)
    }

    return modifier
}
