package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.BitmapFactory

/**
 * Memory-safe bitmap helpers tailored for 2-4 GB Android 10 head units.
 * Prevents OutOfMemoryError from oversized app icons or 4K embedded album art.
 */
object SafeBitmap {

    fun drawableToSafeBitmap(drawable: Drawable?, maxPx: Int = 96): Bitmap? {
        if (drawable == null) return null
        return try {
            val safeMax = maxPx.coerceIn(16, 160)
            val rawW = drawable.intrinsicWidth
            val rawH = drawable.intrinsicHeight
            val w = if (rawW > 0) rawW.coerceAtMost(safeMax) else safeMax
            val h = if (rawH > 0) rawH.coerceAtMost(safeMax) else safeMax
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeSampledByteArray(bytes: ByteArray, maxDimPx: Int = 512): Bitmap? {
        if (bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            while ((origW / sampleSize) > maxDimPx * 2 || (origH / sampleSize) > maxDimPx * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Throwable) {
            null
        }
    }
}
