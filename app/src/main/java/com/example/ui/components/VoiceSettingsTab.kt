package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DashboardState
import com.example.model.VoiceAssistantState
import com.example.model.VoiceAssistantUiState
import com.example.model.VoiceLocaleMode
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.aeroString
import com.example.util.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceSettingsTab(
    state: DashboardState,
    voiceState: VoiceAssistantUiState,
    assistantEnabled: Boolean = state.assistantEnabled,
    onToggleAssistantEnabled: () -> Unit = {},
    onRequestMicPermission: () -> Unit,
    onToggleVoiceWake: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSensitivityChangeFinished: () -> Unit,
    onToggleTtsConfirmation: () -> Unit,
    onSelectLocaleMode: (VoiceLocaleMode) -> Unit,
    onTestVoiceCommand: () -> Unit,
    onTestTtsEngine: () -> Unit,
    onRetryVoiceEngine: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Master Voice Assistant Toggle
        SettingsToggleTile(
            title = aeroString(R.string.toggle_assistant_title),
            subtitle = aeroString(R.string.toggle_assistant_subtitle),
            checked = assistantEnabled,
            onToggle = onToggleAssistantEnabled,
            accent = if (assistantEnabled) accent else Color(0xFFFF5252),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("assistant_master_toggle")
        )

        if (!assistantEnabled) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color(0x1AFF5252),
                border = BorderStroke(1.dp, Color(0x66FF5252)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("assistant_disabled_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MicOff,
                        contentDescription = null,
                        tint = Color(0xFFFF5252),
                        modifier = Modifier.size(24.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = aeroString(R.string.assistant_disabled_label),
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFF5252)
                        )
                        Text(
                            text = aeroString(R.string.assistant_disabled_hint),
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                        )
                    }
                }
            }
            return@Column
        }
        // 1. Live Detection Status Card + Audio Input Source + RMS Level
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0x1CFFFFFF),
            border = BorderStroke(
                1.dp,
                when (voiceState.state) {
                    VoiceAssistantState.LISTENING_WAKE_WORD -> accent.copy(alpha = 0.55f)
                    VoiceAssistantState.ERROR, VoiceAssistantState.PERMISSION_REQUIRED -> Color(0x99FFB300)
                    else -> Color(0x30FFFFFF)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(
                                    when (voiceState.state) {
                                        VoiceAssistantState.LISTENING_WAKE_WORD -> Color(0xFF00E676)
                                        VoiceAssistantState.LISTENING_COMMAND,
                                        VoiceAssistantState.CHIME_AND_DUCK,
                                        VoiceAssistantState.SPEAKING_TTS_RESPONSE -> accent
                                        VoiceAssistantState.ERROR -> Color(0xFFFF5252)
                                        else -> Color(0xFFFFB300)
                                    }
                                )
                        )
                        Column {
                            Text(
                                text = "COLE ASSISTANT · COLEDIVERTI VOICE",
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${voiceState.state.label} • HAL: ${voiceState.audioSourceLabel} • Zipformer2 (2T)",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = accent
                            )
                        }
                    }

                    if (!voiceState.hasMicPermission) {
                        Button(
                            onClick = onRequestMicPermission,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFB300),
                                contentColor = Color.Black
                            ),
                            modifier = Modifier
                                .heightIn(min = 42.dp)
                                .testTag("voice_grant_mic_button")
                        ) {
                            Text(aeroString(R.string.voice_grant_mic), fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Live Mic Audio Meter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MIC VU",
                        fontFamily = AeroHeaderFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    LinearProgressIndicator(
                        progress = { voiceState.micRmsLevel.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(CircleShape),
                        color = accent,
                        trackColor = Color(0x28FFFFFF)
                    )
                }

                // Telemetry details
                val wakeTime = if (voiceState.lastWakeTimestampMs > 0L) {
                    SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(voiceState.lastWakeTimestampMs))
                } else {
                    "--"
                }
                Text(
                    text = "Last Wake: ${voiceState.lastDetectedWakeTag} ($wakeTime)  •  DashBeat Cmd: ${voiceState.lastDashBeatCommand}",
                    fontFamily = AeroBodyFont,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                )
                if (!voiceState.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Status Note: ${voiceState.errorMessage}",
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = Color(0xFFFFB300),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onRetryVoiceEngine,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0x33FFB300),
                                contentColor = Color(0xFFFFB300)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("retry_voice_engine_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(aeroString(R.string.voice_retry_engine), fontFamily = AeroHeaderFont, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // 2. Always-On Wake Word Toggle + TTS Confirmation Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsToggleTile(
                title = aeroString(R.string.voice_wake_title),
                subtitle = aeroString(R.string.voice_wake_subtitle),
                checked = voiceState.isEnabled,
                onToggle = onToggleVoiceWake,
                accent = accent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("voice_wake_toggle")
            )
            SettingsToggleTile(
                title = aeroString(R.string.voice_tts_title),
                subtitle = "${tr("Engine", "Motor")}: ${voiceState.defaultTtsEngine}",
                checked = voiceState.ttsConfirmationEnabled,
                onToggle = onToggleTtsConfirmation,
                accent = secondary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("voice_tts_toggle")
            )
        }

        // 3. Cabin Sensitivity Threshold Slider (0.15 to 0.35)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0x18FFFFFF),
            border = BorderStroke(1.dp, Color(0x2CFFFFFF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = aeroString(R.string.voice_sensitivity_title),
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = aeroString(R.string.voice_sensitivity_subtitle),
                            fontFamily = AeroBodyFont,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "#%.2f", voiceState.sensitivityThreshold),
                        fontFamily = AeroDisplayFont,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = accent
                    )
                }

                Slider(
                    value = voiceState.sensitivityThreshold.coerceIn(0.15f, 0.35f),
                    onValueChange = onSensitivityChange,
                    onValueChangeFinished = onSensitivityChangeFinished,
                    valueRange = 0.15f..0.35f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent),
                    modifier = Modifier.testTag("voice_sensitivity_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        0.18f to tr("0.18 Sensitive", "0.18 Sensible"),
                        0.22f to tr("0.22 Balanced", "0.22 Balanceado"),
                        0.30f to tr("0.30 Noisy Cabin", "0.30 Cabina ruidosa")
                    ).forEach { (presetVal, label) ->
                        val active = kotlin.math.abs(voiceState.sensitivityThreshold - presetVal) < 0.015f
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) accent else Color(0x1EFFFFFF),
                            onClick = {
                                onSensitivityChange(presetVal)
                                onSensitivityChangeFinished()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Bilingual Command Language + Test Voice & TTS Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceLocaleMode.entries.forEach { mode ->
                val selected = voiceState.localeMode == mode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) accent else Color(0x1AFFFFFF),
                    border = BorderStroke(1.dp, if (selected) accent else Color(0x2EFFFFFF)),
                    onClick = { onSelectLocaleMode(mode) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = mode.label,
                            fontFamily = AeroHeaderFont,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (selected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onTestVoiceCommand,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = contrastOn(accent)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("test_voice_command_button")
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(aeroString(R.string.voice_test_stt), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }

            FilledTonalButton(
                onClick = onTestTtsEngine,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = secondary.copy(alpha = 0.24f),
                    contentColor = secondary
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("test_tts_engine_button")
            ) {
                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(aeroString(R.string.voice_test_tts), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
