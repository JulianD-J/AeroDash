package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun HsvColorWheelPicker(
    initialColorArgb: Long,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val initialHsv = remember(initialColorArgb) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(initialColorArgb.toInt(), arr)
        arr
    }

    var hue by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[1].coerceAtLeast(0.45f)) }
    var value by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.65f)) }

    val selectedInt = remember(hue, sat, value) {
        android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    }
    val selectedColor = Color(selectedInt)
    val hexText = remember(selectedInt) {
        String.format("#%06X", 0xFFFFFF and selectedInt)
    }

    fun emitColor(h: Float, s: Float, v: Float) {
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL
        onColorSelected(argb)
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0x18FFFFFF),
        border = BorderStroke(1.dp, selectedColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("hsv_color_wheel_picker")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Interactive Hue + Saturation Circular Color Wheel
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = offset.x - cx
                                val dy = offset.y - cy
                                val radius = (minOf(size.width, size.height) / 2f).coerceAtLeast(1f)
                                val dist = (hypot(dx, dy) / radius).coerceIn(0.15f, 1f)
                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (angle < 0f) angle += 360f
                                hue = angle
                                sat = dist
                                emitColor(hue, sat, value)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = change.position.x - cx
                                val dy = change.position.y - cy
                                val radius = (minOf(size.width, size.height) / 2f).coerceAtLeast(1f)
                                val dist = (hypot(dx, dy) / radius).coerceIn(0.15f, 1f)
                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (angle < 0f) angle += 360f
                                hue = angle
                                sat = dist
                                emitColor(hue, sat, value)
                            }
                        }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f

                    val sweepColors = listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
                    )
                    drawCircle(
                        brush = Brush.sweepGradient(sweepColors, center = center),
                        radius = radius,
                        center = center
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White, Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )

                    val rad = Math.toRadians(hue.toDouble())
                    val handleDist = sat * radius
                    val hx = center.x + (handleDist * cos(rad)).toFloat()
                    val hy = center.y + (handleDist * sin(rad)).toFloat()
                    drawCircle(
                        color = Color.White,
                        radius = 9.dp.toPx(),
                        center = Offset(hx, hy),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawCircle(
                        color = selectedColor,
                        radius = 6.dp.toPx(),
                        center = Offset(hx, hy)
                    )
                }
            }

            // Brightness Bar + Quick Swatches + Live Preview
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CUSTOM COCKPIT WHEEL",
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Drag wheel + brightness bar",
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = selectedColor
                    ) {
                        Text(
                            text = hexText,
                            fontFamily = AeroDisplayFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = contrastOn(selectedColor),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Value / Brightness interactive bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .pointerInput(hue, sat) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0.35f, 1f)
                                value = frac
                                emitColor(hue, sat, value)
                            }
                        }
                        .pointerInput(hue, sat) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.35f, 1f)
                                value = frac
                                emitColor(hue, sat, value)
                            }
                        }
                ) {
                    val fullColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, 1f)))
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF28303D), fullColor)),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                    )
                    val knobX = ((value - 0.35f) / 0.65f).coerceIn(0f, 1f) * size.width
                    drawCircle(
                        color = Color.White,
                        radius = 10.dp.toPx(),
                        center = Offset(knobX.coerceIn(10.dp.toPx(), size.width - 10.dp.toPx()), size.height / 2f)
                    )
                }

                // Quick Spark GT Favorite Swatches
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val quickSwatches = listOf(0xFF00E5FFL, 0xFFFF2E63L, 0xFF00E676L, 0xFFFFB300L, 0xFFB388FFL)
                    quickSwatches.forEach { argb ->
                        val c = Color(argb.toInt())
                        Surface(
                            shape = CircleShape,
                            color = c,
                            onClick = {
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV(argb.toInt(), arr)
                                hue = arr[0]
                                sat = arr[1]
                                value = arr[2]
                                emitColor(hue, sat, value)
                            },
                            modifier = Modifier
                                .size(26.dp)
                                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                        ) {}
                    }
                }
            }
        }
    }
}
