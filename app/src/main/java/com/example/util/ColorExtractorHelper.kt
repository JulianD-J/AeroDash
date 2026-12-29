package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.example.model.DynamicGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ColorExtractorHelper {

    suspend fun extractColorsFromUri(context: Context, uri: Uri): DynamicGlassColors = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            if (bitmap != null) {
                return@withContext extractColorsFromBitmapSync(bitmap)
            }
        } catch (_: Exception) {}
        DynamicGlassColors()
    }

    suspend fun extractColorsFromResource(context: Context, drawableResId: Int): DynamicGlassColors = withContext(Dispatchers.IO) {
        try {
            val bitmap = BitmapFactory.decodeResource(context.resources, drawableResId)
            if (bitmap != null) {
                return@withContext extractColorsFromBitmapSync(bitmap)
            }
        } catch (_: Exception) {}
        DynamicGlassColors()
    }

    suspend fun extractColorsFromBitmap(bitmap: Bitmap): DynamicGlassColors = withContext(Dispatchers.Default) {
        extractColorsFromBitmapSync(bitmap)
    }

    private fun extractColorsFromBitmapSync(bitmap: Bitmap): DynamicGlassColors {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()

        val vibrantSwatch = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.dominantSwatch
        val secondarySwatch = palette.lightVibrantSwatch ?: palette.mutedSwatch ?: palette.vibrantSwatch
        val tertiarySwatch = palette.darkVibrantSwatch ?: palette.lightMutedSwatch ?: secondarySwatch
        val darkMuted = palette.getDarkMutedColor(0xFF0B111B.toInt())
        val dominant = palette.getDominantColor(0xFF00E5FF.toInt())

        val primaryColor = boostSaturationIfNeeded(Color(vibrantSwatch?.rgb ?: 0xFF00E5FF.toInt()))
        val secondaryColor = boostSaturationIfNeeded(Color(secondarySwatch?.rgb ?: 0xFF7C4DFF.toInt()))
        val tertiaryColor = boostSaturationIfNeeded(Color(tertiarySwatch?.rgb ?: 0xFFFF80AB.toInt()))
        val surfaceColor = Color(darkMuted).copy(alpha = 0.88f)
        val borderColor = Color(dominant).copy(alpha = 0.45f)

        return DynamicGlassColors(
            primaryAccent = primaryColor,
            secondaryAccent = secondaryColor,
            tertiaryAccent = tertiaryColor,
            surfaceTint = surfaceColor,
            borderGlow = borderColor
        )
    }

    /**
     * Ensures extracted accent colors remain vivid and high-contrast against dark glass panels.
     */
    private fun boostSaturationIfNeeded(color: Color): Color {
        val luminance = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue)
        return if (luminance < 0.35f) {
            Color(
                red = (color.red + 0.28f).coerceAtMost(1f),
                green = (color.green + 0.28f).coerceAtMost(1f),
                blue = (color.blue + 0.28f).coerceAtMost(1f),
                alpha = 1f
            )
        } else {
            color
        }
    }
}
