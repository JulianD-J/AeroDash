package com.example.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.ota.OtaConfig
import com.example.ota.OtaSecurityAndPlanner
import com.example.ota.OtaUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * PIN-protected (PIN 2048) OTA administration panel inside AeroDash Settings.
 * Keeps manifest URL editing, manual checks, force-reinstall, skip-version, cache clear,
 * and the 40-entry diagnostic log strictly locked away from casual/passenger taps.
 */
@Composable
fun OtaAdminSettingsTab(
    otaState: OtaUiState,
    accentColor: Color,
    onCheckNow: () -> Unit,
    onForceReinstallAll: () -> Unit,
    onInstallReadyNow: () -> Unit,
    onRetryVersion: (String, Long) -> Unit,
    onToggleSkipVersion: (String) -> Unit,
    onSaveManifestUrl: (String) -> Result<Unit>,
    onResetManifestUrl: () -> Unit,
    onClearCache: () -> Unit,
    onClearLogs: () -> Unit
) {
    var isUnlocked by remember { mutableStateOf(false) }

    if (!isUnlocked) {
        OtaPinGateCard(
            accentColor = accentColor,
            onUnlocked = { isUnlocked = true }
        )
        return
    }

    var urlInput by remember(otaState.manifestUrl) { mutableStateOf(otaState.manifestUrl) }
    var urlFeedback by remember { mutableStateOf<String?>(null) }
    var urlIsError by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header status card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = "Panel desbloqueado",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "ACTUALIZACIONES OTA (ADMIN)",
                                fontFamily = AeroHeaderFont,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "AeroDash ${otaState.selfVersionName} (code ${otaState.selfVersionCode})",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { isUnlocked = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ota_admin_lock_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("BLOQUEAR", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OtaMetaBadge(
                        label = "Wi-Fi",
                        value = when {
                            otaState.isWifiValidated -> "Validado"
                            otaState.isWifiConnected -> "Conectado"
                            else -> "Desconectado"
                        },
                        color = if (otaState.isWifiConnected) accentColor else MaterialTheme.colorScheme.error
                    )
                    OtaMetaBadge(
                        label = "Modo",
                        value = if (otaState.isDeviceOwner) "Device Owner" else "Estándar (1 toque)",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OtaMetaBadge(
                        label = "Estado",
                        value = otaState.lastCheckSummary,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (otaState.lastCheckTimestampMs > 0L) {
                    Text(
                        text = "Última comprobación exitosa: ${dateFormat.format(Date(otaState.lastCheckTimestampMs))}",
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
                if (OtaConfig.isPlaceholderManifestUrl(otaState.manifestUrl)) {
                    Text(
                        text = "Aviso: reemplaza <GITHUB_USER>/<AERODASH_REPO> con tu repositorio real de GitHub Releases.",
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Primary OTA actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCheckNow,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = contrastOn(accentColor)
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ota_check_now_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("BUSCAR AHORA", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }

            FilledTonalButton(
                onClick = onForceReinstallAll,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("ota_force_reinstall_button")
            ) {
                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("FORZAR TODO", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }

            OutlinedButton(
                onClick = onClearCache,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ota_clear_cache_button")
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Limpiar caché", modifier = Modifier.size(16.dp))
            }
        }

        if (otaState.readyQueue.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accentColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "COLA LISTA (${otaState.readyQueue.size})",
                            fontFamily = AeroHeaderFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onInstallReadyNow,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = contrastOn(accentColor)
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("INSTALAR", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    otaState.readyQueue.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${item.entry.displayName} ${item.entry.versionName} (${item.entry.versionCode})",
                                    fontFamily = AeroBodyFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (item.entry.packageName == OtaConfig.DASHBEAT_PACKAGE) {
                                        "Pausa automática antes de instalar"
                                    } else {
                                        item.entry.packageName
                                    },
                                    fontFamily = AeroBodyFont,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                            OutlinedButton(
                                onClick = { onToggleSkipVersion(item.entry.versionKey) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("OMITIR", fontFamily = AeroHeaderFont, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Manifest URL editor (HTTPS only)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "URL DE UPDATES.JSON (SOLO HTTPS)",
                    fontFamily = AeroHeaderFont,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        urlFeedback = null
                    },
                    singleLine = true,
                    label = { Text("GitHub Releases updates.json", fontSize = 10.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ota_manifest_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (!OtaSecurityAndPlanner.validateHttpsUrl(urlInput)) {
                                urlIsError = true
                                urlFeedback = "La URL debe usar HTTPS y un host público válido."
                            } else {
                                onSaveManifestUrl(urlInput).onSuccess {
                                    urlIsError = false
                                    urlFeedback = "URL guardada correctamente."
                                }.onFailure { err ->
                                    urlIsError = true
                                    urlFeedback = err.message ?: "Error guardando URL."
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = contrastOn(accentColor)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("ota_save_url_button")
                    ) {
                        Text("GUARDAR URL", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }

                    OutlinedButton(
                        onClick = {
                            onResetManifestUrl()
                            urlInput = OtaConfig.MANIFEST_URL
                            urlIsError = false
                            urlFeedback = "URL restaurada."
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("RESTAURAR", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                urlFeedback?.let { feedback ->
                    Text(
                        text = feedback,
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        color = if (urlIsError) MaterialTheme.colorScheme.error else accentColor
                    )
                }
            }
        }

        // Failure throttling & skipped versions controls
        if (otaState.failureCounts.isNotEmpty() || otaState.skippedVersionKeys.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CONTROL DE REINTENTOS Y VERSIONES OMITIDAS",
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    otaState.failureCounts.forEach { (key, count) ->
                        val parts = key.split(":")
                        val pkg = parts.getOrNull(0) ?: key
                        val code = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$key · Fallos: $count/${OtaConfig.MAX_CONSECUTIVE_FAILURES}",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onRetryVersion(pkg, code) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("REINTENTAR", fontFamily = AeroHeaderFont, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    otaState.skippedVersionKeys.forEach { key ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Omitida: $key",
                                fontFamily = AeroBodyFont,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onToggleSkipVersion(key) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("REACTIVAR", fontFamily = AeroHeaderFont, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 40-entry diagnostic log viewer
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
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
                    Text(
                        text = "REGISTRO DE DIAGNÓSTICO (${otaState.diagnosticLogs.size}/${OtaConfig.MAX_DIAGNOSTIC_LOGS})",
                        fontFamily = AeroHeaderFont,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (otaState.diagnosticLogs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearLogs,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("VACIAR", fontFamily = AeroHeaderFont, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (otaState.diagnosticLogs.isEmpty()) {
                    Text(
                        text = "Sin eventos registrados todavía.",
                        fontFamily = AeroBodyFont,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                } else {
                    otaState.diagnosticLogs.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildString {
                                        append(entry.eventType)
                                        entry.code?.let { append(" [$it]") }
                                    },
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.eventType.contains("FAIL") || entry.eventType.contains("ERR")) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        accentColor
                                    }
                                )
                                Text(
                                    text = entry.message,
                                    fontFamily = AeroBodyFont,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = dateFormat.format(Date(entry.timestampMs)),
                                fontFamily = AeroBodyFont,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtaPinGateCard(
    accentColor: Color,
    onUnlocked: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var wrongPinError by remember { mutableStateOf(false) }

    fun pressDigit(digit: String) {
        if (enteredPin.length >= 4) return
        wrongPinError = false
        val next = enteredPin + digit
        enteredPin = next
        if (next.length == 4) {
            if (next == OtaConfig.ADMIN_PIN) {
                onUnlocked()
            } else {
                wrongPinError = true
                enteredPin = ""
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ota_pin_gate")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Acceso protegido por PIN",
                    tint = accentColor,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = "ACTUALIZACIONES PROTEGIDAS",
                fontFamily = AeroHeaderFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Ingresa el PIN de administrador para configurar URL, forzar reinstalación o ver registros.",
                fontFamily = AeroBodyFont,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
            )

            // 4-dot PIN indicator
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { index ->
                    val filled = index < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    wrongPinError -> MaterialTheme.colorScheme.error
                                    filled -> accentColor
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                                }
                            )
                    )
                }
            }

            if (wrongPinError) {
                Text(
                    text = "PIN incorrecto. Intenta de nuevo.",
                    fontFamily = AeroBodyFont,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Touch & D-pad friendly keypad (48.dp+ minimum target per button)
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("CLR", "0", "DEL")
            )
            Column(
                modifier = Modifier.widthIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { key ->
                            var focused by remember { mutableStateOf(false) }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = when {
                                    focused -> accentColor.copy(alpha = 0.28f)
                                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                },
                                border = BorderStroke(
                                    if (focused) 2.dp else 1.dp,
                                    if (focused) accentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)
                                ),
                                onClick = {
                                    when (key) {
                                        "CLR" -> {
                                            enteredPin = ""
                                            wrongPinError = false
                                        }
                                        "DEL" -> {
                                            if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                            }
                                            wrongPinError = false
                                        }
                                        else -> pressDigit(key)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .onFocusChanged { focused = it.isFocused }
                                    .focusable()
                                    .testTag("ota_pin_key_$key")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (key == "DEL") {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                                            contentDescription = "Borrar dígito",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Text(
                                            text = key,
                                            fontFamily = AeroHeaderFont,
                                            fontSize = if (key == "CLR") 11.sp else 16.sp,
                                            fontWeight = FontWeight.Black,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OtaMetaBadge(label: String, value: String, color: Color) {
    Column(modifier = Modifier.widthIn(max = 180.dp)) {
        Text(
            text = label.uppercase(Locale.US),
            fontFamily = AeroHeaderFont,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )
        Text(
            text = value,
            fontFamily = AeroBodyFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
