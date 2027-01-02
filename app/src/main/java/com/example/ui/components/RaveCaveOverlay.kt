package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * Parked-Only Rave Cave Music Light-Show Mode (Strictly blocked & auto-exits above 3 km/h).
 */
@Composable
fun RaveCaveOverlay(
    state: DashboardState,
    spectrumValues: List<Float>,
    onPlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onExitRaveCave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = state.isRaveCaveActive && state.isRaveCaveAllowed
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent
    val tertiary = state.dynamicGlassColors.tertiaryAccent

    val inf = rememberInfiniteTransition(label = "rave_cave_loop")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "rave_phase"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(220)),
        modifier = modifier
            .fillMaxSize()
            .testTag("rave_cave_overlay")
    ) {
        val avgEnergy = if (spectrumValues.isNotEmpty()) {
            spectrumValues.average().toFloat().let { if (it.isFinite()) it else 0.1f }.coerceIn(0.1f, 1f)
        } else 0.1f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF040710))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.48f
                val pulseRadius = size.minDimension * (0.34f + avgEnergy * 0.25f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.36f * avgEnergy + 0.1f),
                            secondary.copy(alpha = 0.22f),
                            tertiary.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = pulseRadius * 1.9f
                    ),
                    radius = pulseRadius * 1.9f,
                    center = Offset(cx, cy)
                )

                // Equalizer floor horizon lasers
                val barCount = 28
                val step = size.width / barCount
                for (i in 0 until barCount) {
                    val spec = if (spectrumValues.isNotEmpty()) spectrumValues[i % spectrumValues.size].coerceIn(0f, 1f) else 0.12f
                    val wave = (sin(phase + i * 0.4f) + 1f) * 0.5f
                    val barH = (24f + (spec * 0.7f + wave * 0.3f) * size.height * 0.28f)
                    val x = i * step + step / 2f
                    val color = listOf(accent, secondary, tertiary)[i % 3]
                    drawLine(
                        color = color.copy(alpha = 0.78f),
                        start = Offset(x, size.height),
                        end = Offset(x, size.height - barH),
                        strokeWidth = step * 0.46f,
                        cap = StrokeCap.Round
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "RAVE CAVE · PARKED LIGHT SHOW",
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }

                    Button(
                        onClick = onExitRaveCave,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rave_cave_exit_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(com.example.util.aeroString(R.string.rave_exit), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (!state.hideSparkGtIcons) {
                        Image(
                            painter = painterResource(id = R.drawable.spark_gt_side_right),
                            contentDescription = "Spark GT Rave Show",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.58f)
                                .fillMaxHeight(0.62f)
                                .graphicsLayer {
                                    val bounce = 1f + (avgEnergy - 0.3f) * 0.05f
                                    scaleX = bounce.coerceIn(0.96f, 1.08f)
                                    scaleY = bounce.coerceIn(0.96f, 1.08f)
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .graphicsLayer {
                                    val bounce = 1f + (avgEnergy - 0.3f) * 0.14f
                                    scaleX = bounce.coerceIn(0.92f, 1.16f)
                                    scaleY = bounce.coerceIn(0.92f, 1.16f)
                                }
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Rave Show",
                                tint = accent,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xCC0A1120),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(modifier = Modifier.widthIn(max = 320.dp)) {
                            Text(
                                text = state.effectiveTrack?.title ?: "DashBeat Beat Sync",
                                fontFamily = AeroDisplayFont,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.effectiveTrack?.artist ?: "Auto-exits safely when driving > 3 km/h",
                                fontFamily = AeroBodyFont,
                                fontSize = 11.sp,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledIconButton(
                            onClick = onPlayPause,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = contrastOn(accent)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (state.effectivePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play or Pause"
                            )
                        }
                        FilledTonalIconButton(
                            onClick = onNextTrack,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next Track", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Screen-Cleaning / Valet Wipe Lock Overlay.
 * Prevents accidental screen taps while cleaning the head-unit display; hold center pill 1.5s to unlock.
 */
@Composable
fun ScreenCleanOverlay(
    isVisible: Boolean,
    accent: Color,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var holding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(holding, isVisible) {
        if (!isVisible || !holding) {
            progress = 0f
            return@LaunchedEffect
        }
        val steps = 30
        for (i in 1..steps) {
            delay(50L)
            progress = i.toFloat() / steps
            if (progress >= 1f) {
                holding = false
                progress = 0f
                onUnlock()
                break
            }
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(180)),
        modifier = modifier
            .fillMaxSize()
            .testTag("screen_clean_overlay")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF505080F))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holding = true
                            tryAwaitRelease()
                            holding = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(112.dp)) {
                    CircularProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        strokeWidth = 6.dp,
                        color = accent,
                        trackColor = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.20f),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CleaningServices,
                                contentDescription = "Screen Clean Lock",
                                tint = accent,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "SCREEN CLEAN MODE",
                    fontFamily = AeroHeaderFont,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                Text(
                    text = if (holding) "Keep holding to unlock…" else "Wipe screen freely · Press & hold anywhere 1.5s to unlock",
                    fontFamily = AeroBodyFont,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}
