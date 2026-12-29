package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ota.OtaPhase
import com.example.ota.OtaUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn

/**
 * Minimal, non-intrusive status pill shown on the cockpit during background Wi-Fi checks,
 * silent downloads, completion, or errors. Contains zero admin/URL/skip/log controls.
 */
@Composable
fun OtaStatusPill(
    otaState: OtaUiState,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val shouldShow = otaState.showStatusPill &&
        otaState.statusPillText.isNotBlank() &&
        !otaState.showReadyBanner

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 2 }),
        modifier = modifier
    ) {
        val toneColor = when (otaState.phase) {
            OtaPhase.UP_TO_DATE -> MaterialTheme.colorScheme.secondary
            OtaPhase.ERROR -> MaterialTheme.colorScheme.error
            else -> accentColor
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, toneColor.copy(alpha = 0.65f)),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .testTag("ota_status_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (otaState.phase) {
                    OtaPhase.CHECKING, OtaPhase.DOWNLOADING, OtaPhase.INSTALLING -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = toneColor
                        )
                    }
                    OtaPhase.UP_TO_DATE -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Todo al día",
                            tint = toneColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    OtaPhase.ERROR -> {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Error de actualización",
                            tint = toneColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "Actualizaciones",
                            tint = toneColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = otaState.statusPillText,
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (otaState.phase == OtaPhase.DOWNLOADING && otaState.currentPercent in 1..99) {
                        LinearProgressIndicator(
                            progress = { otaState.currentPercent / 100f },
                            color = toneColor,
                            trackColor = toneColor.copy(alpha = 0.22f),
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .width(110.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Single big high-contrast Spanish banner shown only when ALL queued APKs are already downloaded
 * and SHA-256 verified (standard non-Device-Owner mode).
 * Designed for touch (car head unit / phone, 52.dp button) AND D-pad focus (Chromecast HD Android 14).
 */
@Composable
fun OtaReadyBannerCard(
    otaState: OtaUiState,
    accentColor: Color,
    onTapUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var buttonFocused by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = otaState.showReadyBanner,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(
                width = if (buttonFocused) 2.5.dp else 1.5.dp,
                color = if (buttonFocused) MaterialTheme.colorScheme.onSurface else accentColor.copy(alpha = 0.85f)
            ),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .testTag("ota_ready_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = "Actualizaciones listas",
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Actualizaciones listas (${otaState.readyCount}) — Toca Actualizar",
                        fontFamily = AeroHeaderFont,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(otaState.readyAppsSummary)
                            if (otaState.hasDashBeatQueued) {
                                append(" · Se pausará música")
                            }
                            if (!otaState.canRequestPackageInstalls) {
                                append(" · Permiso requerido")
                            }
                        },
                        fontFamily = AeroBodyFont,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Button(
                    onClick = onTapUpdate,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = contrastOn(accentColor)
                    ),
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .onFocusChanged { buttonFocused = it.isFocused }
                        .focusable()
                        .then(
                            if (buttonFocused) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(16.dp))
                            } else {
                                Modifier
                            }
                        )
                        .testTag("ota_install_button")
                ) {
                    Text(
                        text = if (otaState.canRequestPackageInstalls) "ACTUALIZAR" else "PERMITIR",
                        fontFamily = AeroHeaderFont,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
