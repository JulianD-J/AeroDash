package com.example.ui.components

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CarStyleConfig
import com.example.model.GpsStats
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.util.tr
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Burn-in-safe Smart Idle Screen Saver shown after extended parked time.
 * Smoothly drifts clock, date, battery/charging state, GPS lock, and optional plate tag
 * around safe OLED bounds every 18 seconds. Tap anywhere or start driving to exit.
 */
@Composable
fun IdleScreenSaverOverlay(
    visible: Boolean,
    gpsStats: GpsStats,
    carStyle: CarStyleConfig,
    accentColor: Color,
    isSpanish: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var driftStep by remember { mutableIntStateOf(0) }
    var batteryPct by remember { mutableIntStateOf(-1) }
    var isCharging by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var tick = 0
        while (true) {
            nowMs = System.currentTimeMillis()
            if (tick % 18 == 0) {
                driftStep = (driftStep + 1) % 6
                try {
                    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    if (intent != null) {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                        if (level >= 0 && scale > 0) {
                            batteryPct = ((level * 100f) / scale).roundToInt()
                        }
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                    }
                } catch (_: Throwable) {}
            }
            tick++
            delay(1_000L)
        }
    }

    val driftPositions = remember {
        listOf(
            0f to 0f,
            -0.18f to -0.14f,
            0.16f to -0.12f,
            -0.14f to 0.14f,
            0.18f to 0.13f,
            0f to -0.06f
        )
    }
    val targetFrac = driftPositions[driftStep % driftPositions.size]
    val driftX by animateFloatAsState(targetFrac.first, tween(1600, easing = FastOutSlowInEasing), label = "saver_dx")
    val driftY by animateFloatAsState(targetFrac.second, tween(1600, easing = FastOutSlowInEasing), label = "saver_dy")

    val locale = remember(isSpanish) { if (isSpanish) Locale("es", "CO") else Locale.US }
    val timeText = remember(nowMs / 1000L, locale) {
        SimpleDateFormat("h:mm", locale).format(Date(nowMs))
    }
    val amPmText = remember(nowMs / 60_000L, locale) {
        SimpleDateFormat("a", locale).format(Date(nowMs)).uppercase(locale)
    }
    val dateText = remember(nowMs / 60_000L, locale) {
        SimpleDateFormat("EEE, d MMM", locale).format(Date(nowMs)).uppercase(locale)
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(500)),
        exit = fadeOut(tween(240)),
        modifier = modifier
            .fillMaxSize()
            .testTag("idle_screen_saver_overlay")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            val maxShiftX = constraints.maxWidth * 0.22f
            val maxShiftY = constraints.maxHeight * 0.18f

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .offset { IntOffset((driftX * maxShiftX).roundToInt(), (driftY * maxShiftY).roundToInt()) }
                    .padding(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = timeText,
                        fontFamily = AeroDisplayFont,
                        fontSize = 84.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White.copy(alpha = 0.88f),
                        letterSpacing = (-2).sp
                    )
                    Text(
                        text = amPmText,
                        fontFamily = AeroHeaderFont,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor.copy(alpha = 0.80f),
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                }

                Text(
                    text = dateText,
                    fontFamily = AeroHeaderFont,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.4.sp,
                    color = accentColor.copy(alpha = 0.72f)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (batteryPct >= 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                                contentDescription = tr("Battery", "Batería"),
                                tint = if (isCharging) Color(0xFF00E676).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.58f),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isCharging) "$batteryPct% · ${tr("CHG", "CARGA")}" else "$batteryPct%",
                                fontFamily = AeroBodyFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val gpsOk = gpsStats.isLocked && !gpsStats.isSignalLost
                        Icon(
                            imageVector = if (gpsOk) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                            contentDescription = "GPS",
                            tint = if (gpsOk) Color(0xFF00E676).copy(alpha = 0.78f) else Color(0xFFFFB300).copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (gpsOk) "GPS ${gpsStats.satellitesUsedInFix} SAT" else tr("NO GPS", "SIN GPS"),
                            fontFamily = AeroBodyFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }

                if (carStyle.licensePlateText.isNotBlank()) {
                    LicensePlateTag(
                        plateText = carStyle.licensePlateText,
                        style = carStyle.licensePlateStyle,
                        neonColor = Color(carStyle.rimGlowArgb.toInt()),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Text(
                    text = tr("Tap to wake cockpit", "Toca para despertar"),
                    fontFamily = AeroBodyFont,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.30f),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}
