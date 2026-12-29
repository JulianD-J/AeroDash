package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DashboardState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.glassmorphicSurface

@Composable
fun MediaControllerCard(
    state: DashboardState,
    dashBeatAlbumArt: Bitmap?,
    spectrumValues: List<Float>,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenDashBeat: () -> Unit,
    onSyncDashBeat: () -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = state.isDarkThemeActive
    val dashBeat = state.dashBeatState
    val track = state.effectiveTrack
    val isPlaying = state.effectivePlaying
    val positionMs = state.effectivePositionMs
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    val playButtonCorner by animateDpAsState(
        targetValue = if (isPlaying) 18.dp else 30.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "play_shape"
    )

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

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header Row: Exclusive DashBeat Sync + Active Cabin Profile + EQ + Launch DashBeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "DashBeat",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "DASHBEAT",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (!dashBeat.activeProfile.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = secondary.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, secondary.copy(alpha = 0.5f)),
                            onClick = onOpenDashBeat
                        ) {
                            Text(
                                text = dashBeat.activeProfile,
                                fontFamily = AeroHeaderFont,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = secondary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0x1EFFFFFF),
                        border = BorderStroke(1.dp, Color(0x2EFFFFFF)),
                        onClick = onOpenEqualizer,
                        modifier = Modifier.testTag("equalizer_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Equalizer,
                                contentDescription = "Cabin EQ",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "EQ",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.20f),
                        onClick = onOpenDashBeat,
                        modifier = Modifier.testTag("open_dashbeat_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = "Open DashBeat",
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "OPEN",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }
                }
            }

            if (track == null) {
                // Exclusive DashBeat Standby State (Zero Play Protect notification listener prompts!)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isCompact) 48.dp else 62.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(accent.copy(alpha = 0.34f), secondary.copy(alpha = 0.26f))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(if (isCompact) 26.dp else 32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = if (dashBeat.isInstalled) "DashBeat Companion Ready" else "Waiting for DashBeat",
                        fontFamily = AeroHeaderFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Direct two-way sync via DashBeat—no Notification Access required.",
                        fontFamily = AeroBodyFont,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSyncDashBeat()
                                onOpenDashBeat()
                            },
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("OPEN DASHBEAT", fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }

                        FilledTonalButton(
                            onClick = onSyncDashBeat,
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = secondary.copy(alpha = 0.24f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SYNC", fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
                        }
                    }
                }
            } else {
                // Active DashBeat Track Display
                if (isCompact) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AlbumArtSquircle(
                            artBitmap = dashBeatAlbumArt,
                            accent = accent,
                            secondary = secondary,
                            modifier = Modifier
                                .fillMaxHeight(0.88f)
                                .aspectRatio(1f)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = track.title,
                                fontFamily = AeroHeaderFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                fontFamily = AeroBodyFont,
                                fontSize = 12.sp,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!dashBeat.nextTitle.isNullOrBlank()) {
                                Text(
                                    text = "Up Next: ${dashBeat.nextTitle}",
                                    fontFamily = AeroBodyFont,
                                    fontSize = 10.sp,
                                    color = secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = track.album,
                                    fontFamily = AeroBodyFont,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            SpectrumCanvasBars(
                                spectrumValues = spectrumValues,
                                isPlaying = isPlaying,
                                accent = accent,
                                secondary = secondary,
                                heightDp = 16.dp
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AlbumArtSquircle(
                            artBitmap = dashBeatAlbumArt,
                            accent = accent,
                            secondary = secondary,
                            modifier = Modifier
                                .fillMaxHeight(0.92f)
                                .aspectRatio(1f)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = track.title,
                            fontFamily = AeroHeaderFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} • ${track.album}",
                            fontFamily = AeroBodyFont,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        AnimatedVisibility(visible = !dashBeat.nextTitle.isNullOrBlank()) {
                            Text(
                                text = "Next: ${dashBeat.nextTitle}",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    SpectrumCanvasBars(
                        spectrumValues = spectrumValues,
                        isPlaying = isPlaying,
                        accent = accent,
                        secondary = secondary,
                        heightDp = 18.dp
                    )
                }

                // Seekbar & Duration
                if (track.durationMs > 0) {
                    val progress = (positionMs.toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = progress,
                            onValueChange = { newFrac ->
                                onSeek((newFrac * track.durationMs).toLong())
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("media_seekbar")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMs(positionMs),
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                            Text(
                                text = formatMs(track.durationMs),
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                // Expressive Transport Controls (Shuffle + Prev + Morphing Play/Pause + Next + Repeat)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onToggleShuffle,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("media_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Toggle Shuffle",
                            tint = if (dashBeat.shuffleEnabled) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onPrevious,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0x24FFFFFF),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("media_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Surface(
                        onClick = onPlayPause,
                        shape = RoundedCornerShape(playButtonCorner),
                        color = accent,
                        contentColor = contrastOn(accent),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(width = 72.dp, height = 50.dp)
                            .testTag("media_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onNext,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0x24FFFFFF),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("media_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onCycleRepeat,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("media_repeat_button")
                    ) {
                        Icon(
                            imageVector = if (dashBeat.repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Cycle Repeat Mode",
                            tint = if (dashBeat.repeatMode > 0) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumArtSquircle(
    artBitmap: Bitmap?,
    accent: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = modifier
    ) {
        Crossfade(targetState = artBitmap, label = "art_crossfade") { bmp ->
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(accent, secondary))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = contrastOn(accent),
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpectrumCanvasBars(
    spectrumValues: List<Float>,
    isPlaying: Boolean,
    accent: Color,
    secondary: Color,
    heightDp: androidx.compose.ui.unit.Dp
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp)
            .padding(horizontal = 8.dp)
    ) {
        val count = spectrumValues.size.coerceAtLeast(1)
        val slotWidth = size.width / count
        val barWidth = (slotWidth * 0.45f).coerceAtLeast(3.dp.toPx())
        val radius = barWidth / 2f

        spectrumValues.forEachIndexed { idx, amp ->
            val h = (amp * size.height).coerceIn(3.dp.toPx(), size.height)
            val x = idx * slotWidth + (slotWidth - barWidth) / 2f
            val y = size.height - h
            val color = if (!isPlaying) {
                Color.Gray.copy(alpha = 0.35f)
            } else if (idx % 2 == 0) {
                accent
            } else {
                secondary
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(radius, radius)
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%d:%02d", min, sec)
}
