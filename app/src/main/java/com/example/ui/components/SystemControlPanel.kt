package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.InstalledApp
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.util.aeroString
import com.example.util.glassmorphicSurface

@Composable
fun SystemControlPanel(
    state: DashboardState,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit = {},
    onStepVolume: (Int) -> Unit,
    onLaunchApp: (String) -> Unit,
    onOpenAppDrawer: () -> Unit,
    onOpenPersonalizeStudio: () -> Unit,
    isDriverLocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val gps = state.gpsStats
    val isSignalLost = gps.isSignalLost || !gps.isLocked

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .glassmorphicSurface(
                isDark = isDark,
                dynamicColors = state.dynamicGlassColors,
                glassStyle = state.glassStyle,
                shape = RoundedCornerShape(30.dp)
            )
            .padding(12.dp)
    ) {
        val isCompact = maxHeight < 340.dp
        val maxDockItems = if (isCompact) 4 else 6
        val columns = if (isCompact) 2 else 3

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DashboardCustomize,
                        contentDescription = "Quick Dock",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = aeroString(R.string.label_quick_dock),
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = accent.copy(alpha = 0.20f),
                    onClick = onOpenAppDrawer
                ) {
                    Text(
                        text = aeroString(R.string.label_customize),
                        fontFamily = AeroHeaderFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isCompact && !state.hideSparkGtIcons) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    onClick = { if (!isDriverLocked) onOpenPersonalizeStudio() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("spark_gt_showcase_banner")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        accent.copy(alpha = 0.20f),
                                        secondary.copy(alpha = 0.14f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CHEVROLET SPARK GT",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${state.accentPreset.title} · Studio",
                                    fontFamily = AeroBodyFont,
                                    fontSize = 9.sp,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Image(
                                painter = painterResource(id = R.drawable.spark_gt),
                                contentDescription = "Chevrolet Spark GT",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(40.dp)
                                    .width(74.dp)
                            )
                        }
                    }
                }
            }

            // 2. Pinned Car App Dock Grid
            val pinnedApps = state.pinnedDockApps.take(maxDockItems)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (pinnedApps.isEmpty()) {
                    FilledTonalButton(
                        onClick = onOpenAppDrawer,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accent.copy(alpha = 0.22f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(aeroString(R.string.label_pin_apps), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    val rows = pinnedApps.chunked(columns)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rows.forEach { rowApps ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowApps.forEach { app ->
                                    CarDockExpressiveTile(
                                        app = app,
                                        primaryColor = accent,
                                        isCompact = isCompact,
                                        onClick = { onLaunchApp(app.packageName) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                                repeat(columns - rowApps.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Live GNSS Signal Health Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSignalLost) Color(0x28FFB300) else Color(0x16FFFFFF),
                border = BorderStroke(
                    1.dp,
                    if (isSignalLost) Color(0x88FFB300) else Color(0x28FFFFFF)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isSignalLost) Icons.Default.GpsOff else Icons.Default.SatelliteAlt,
                            contentDescription = "GNSS",
                            tint = if (isSignalLost) Color(0xFFFFB300) else accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isSignalLost) "NO SAT FIX" else "${gps.satellitesUsedInFix}/${gps.satellitesCount} SAT",
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSignalLost) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = if (isSignalLost) "SNR --" else "SNR ${String.format("%.0f", gps.snrAverage)} dB",
                        fontFamily = AeroHeaderFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSignalLost) Color(0xFFFFB300) else accent
                    )

                    Text(
                        text = if (isSignalLost || gps.accuracyMeters == null) "±--" else "±${gps.accuracyMeters.toInt()}m",
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 4. Full-Touch Volume Control Pill (Unclipped M3 Slider + Mute + Step Buttons)
            VolumeControlBar(
                state = state,
                accent = accent,
                onToggleMute = onToggleMute,
                onVolumeChange = onVolumeChange,
                onVolumeChangeFinished = onVolumeChangeFinished,
                onStepVolume = onStepVolume
            )
        }
    }
}

@Composable
fun VolumeControlBar(
    state: DashboardState,
    accent: Color,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit = {},
    onStepVolume: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0x18FFFFFF),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("mute_button")
            ) {
                Icon(
                    imageVector = if (state.isMuted || state.volumeLevel == 0f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = "Mute Toggle",
                    tint = if (state.isMuted) Color(0xFFFF5252) else accent,
                    modifier = Modifier.size(18.dp)
                )
            }

            FilledTonalIconButton(
                onClick = { onStepVolume(-1) },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0x1EFFFFFF),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .size(40.dp)
                    .testTag("volume_down_button")
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Volume Down", modifier = Modifier.size(18.dp))
            }

            Slider(
                value = if (state.isMuted) 0f else state.volumeLevel,
                onValueChange = onVolumeChange,
                onValueChangeFinished = onVolumeChangeFinished,
                modifier = Modifier
                    .weight(1f)
                    .testTag("volume_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                )
            )

            FilledTonalIconButton(
                onClick = { onStepVolume(1) },
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color(0x1EFFFFFF),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .size(40.dp)
                    .testTag("volume_up_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Volume Up", modifier = Modifier.size(18.dp))
            }

            Text(
                text = if (state.isMuted) "0%" else "${(state.volumeLevel * 100).toInt()}%",
                fontFamily = AeroDisplayFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier.width(34.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun CarDockExpressiveTile(
    app: InstalledApp,
    primaryColor: Color,
    isCompact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmapImage = remember(app.icon) {
        app.icon?.toSafeBitmap()?.asImageBitmap()
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0x22FFFFFF),
        border = BorderStroke(1.dp, Color(0x32FFFFFF)),
        onClick = onClick,
        modifier = modifier.testTag("dock_app_${app.packageName}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (isCompact) 34.dp else 40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(primaryColor.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                if (bitmapImage != null) {
                    Image(
                        bitmap = bitmapImage,
                        contentDescription = app.name,
                        modifier = Modifier.size(if (isCompact) 24.dp else 28.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = app.name,
                        tint = primaryColor,
                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = app.name,
                fontFamily = AeroBodyFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun Drawable.toSafeBitmap(): Bitmap? {
    return try {
        val w = if (intrinsicWidth > 0) intrinsicWidth else 128
        val h = if (intrinsicHeight > 0) intrinsicHeight else 128
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bitmap
    } catch (_: Throwable) {
        null
    }
}
