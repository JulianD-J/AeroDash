package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.DynamicGlassColors

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun AeroDashTheme(
    isDark: Boolean,
    dynamicColors: DynamicGlassColors = DynamicGlassColors(),
    content: @Composable () -> Unit
) {
    val targetPrimary = dynamicColors.primaryAccent
    val targetSecondary = dynamicColors.secondaryAccent
    val targetTertiary = dynamicColors.tertiaryAccent

    val targetColorScheme = if (isDark) {
        darkColorScheme(
            primary = targetPrimary,
            onPrimary = contrastOn(targetPrimary),
            primaryContainer = targetPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = targetPrimary,
            secondary = targetSecondary,
            onSecondary = contrastOn(targetSecondary),
            secondaryContainer = targetSecondary.copy(alpha = 0.22f),
            onSecondaryContainer = targetSecondary,
            tertiary = targetTertiary,
            tertiaryContainer = targetTertiary.copy(alpha = 0.20f),
            background = NeonDarkBackground,
            surface = Color(0xFF101826),
            surfaceVariant = Color(0xFF1B263B),
            outlineVariant = targetPrimary.copy(alpha = 0.42f),
            onBackground = NeonDarkText,
            onSurface = NeonDarkText
        )
    } else {
        lightColorScheme(
            primary = targetPrimary,
            onPrimary = contrastOn(targetPrimary),
            primaryContainer = targetPrimary.copy(alpha = 0.18f),
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = targetSecondary,
            onSecondary = contrastOn(targetSecondary),
            secondaryContainer = targetSecondary.copy(alpha = 0.18f),
            onSecondaryContainer = Color(0xFF0F172A),
            tertiary = targetTertiary,
            tertiaryContainer = targetTertiary.copy(alpha = 0.16f),
            background = LightGlassBackground,
            surface = LightGlassSurface,
            surfaceVariant = Color(0xFFE2E8F0),
            outlineVariant = targetPrimary.copy(alpha = 0.35f),
            onBackground = LightGlassText,
            onSurface = LightGlassText
        )
    }

    val animatedBackground by animateColorAsState(
        targetValue = targetColorScheme.background,
        animationSpec = tween(durationMillis = 480),
        label = "theme_bg"
    )
    val animatedSurface by animateColorAsState(
        targetValue = targetColorScheme.surface,
        animationSpec = tween(durationMillis = 480),
        label = "theme_surface"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = targetColorScheme.primary,
        animationSpec = tween(durationMillis = 480),
        label = "theme_primary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = targetColorScheme.secondary,
        animationSpec = tween(durationMillis = 480),
        label = "theme_secondary"
    )
    val animatedPrimaryContainer by animateColorAsState(
        targetValue = targetColorScheme.primaryContainer,
        animationSpec = tween(durationMillis = 480),
        label = "theme_primary_container"
    )

    val colorScheme = targetColorScheme.copy(
        background = animatedBackground,
        surface = animatedSurface,
        primary = animatedPrimary,
        secondary = animatedSecondary,
        primaryContainer = animatedPrimaryContainer
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = ExpressiveShapes,
        content = content
    )
}

fun contrastOn(color: Color): Color {
    val luminance = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return if (luminance > 0.55f) Color.Black else Color.White
}
