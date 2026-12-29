package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.DashboardState
import com.example.model.EqPreset
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.glassmorphicSurface

@Composable
fun EqualizerDialog(
    isOpen: Boolean,
    state: DashboardState,
    onSelectPreset: (EqPreset) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isOpen) return

    val accent = state.dynamicGlassColors.primaryAccent
    val sessionId = state.activeAudioSessionId

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .glassmorphicSurface(
                    isDark = state.isDarkThemeActive,
                    dynamicColors = state.dynamicGlassColors,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Equalizer, contentDescription = null, tint = accent)
                    Column {
                        Text(
                            text = "CABIN AUDIO DSP",
                            fontFamily = AeroHeaderFont,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (sessionId > 0) "DashBeat Session #$sessionId" else "Active on audio playback",
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = accent
                        )
                    }
                }
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = accent)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPreset.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = state.eqPreset == preset
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) accent else Color(0x1EFFFFFF),
                                border = BorderStroke(1.dp, if (selected) accent else Color(0x30FFFFFF)),
                                onClick = { onSelectPreset(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = preset.title,
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "BASS BOOST",
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${state.bassBoostStrength / 10}%",
                        fontFamily = AeroDisplayFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Slider(
                    value = state.bassBoostStrength.toFloat(),
                    onValueChange = { onBassBoostChange(it.toInt()) },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                    )
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("DONE", color = contrastOn(accent), fontWeight = FontWeight.Black)
            }
        }
    }
}
