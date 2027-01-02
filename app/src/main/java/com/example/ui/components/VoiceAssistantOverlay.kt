package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DashboardState
import com.example.model.VoiceAssistantState
import com.example.model.VoiceAssistantUiState
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroDisplayFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.tr
import com.example.voice.VoiceCommandCatalog
import com.example.voice.VoiceCommandCategory
import com.example.voice.VoiceCommandHandler
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fullscreen Material 3 Expressive "Cole Assistant" overlay (Spanish-first).
 * Includes:
 * - Instant command status & live partial transcript display
 * - Mic permission prompt with fallback to Android App Settings
 * - Interactive, searchable, categorized Help browser with 226+ tappable offline commands
 */
@Composable
fun VoiceAssistantOverlay(
    voiceState: VoiceAssistantUiState,
    dashboardState: DashboardState,
    onCancelSession: () -> Unit,
    onSubmitQuickCommand: (String) -> Unit = {},
    onRequestMicPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onToggleFavoriteCommand: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val isEs = tr("ES", "EN") == "ES"

    var helpSearch by remember { mutableStateOf("") }

    val smoothRms by animateFloatAsState(
        targetValue = voiceState.micRmsLevel.coerceIn(0.06f, 1f),
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "cole_rms_spring"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "cole_expressive_loop")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cole_wave_phase"
    )
    val morphRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cole_starburst_spin"
    )
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cole_glow_pulse"
    )

    AnimatedVisibility(
        visible = voiceState.isOverlayVisible,
        enter = fadeIn(tween(220)) + scaleIn(
            initialScale = 0.93f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
        ),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.95f),
        modifier = modifier
            .fillMaxSize()
            .testTag("voice_assistant_overlay")
    ) {
        val gBlue = Color(0xFF4285F4)
        val gRed = Color(0xFFEA4335)
        val gYellow = Color(0xFFFBBC05)
        val gGreen = Color(0xFF34A853)

        val backdropColors = listOf(Color(0xEC070B14), Color(0xF60B1324), Color(0xFC050911))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(backdropColors))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.42f)
                val baseRadius = size.minDimension * (0.28f + smoothRms * 0.18f) * glowPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.25f),
                            secondary.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseRadius * 1.95f
                    ),
                    radius = baseRadius * 1.95f,
                    center = center
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = accent.copy(alpha = 0.20f),
                            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.60f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Cole Assistant",
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "COLE ASSISTANT",
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                    val wakePhrase = when (voiceState.activeWakeTag) {
                                        "@HEY_CARRO" -> tr("Activación: Hey Carro", "Wake: Hey Carro")
                                        "@OK_SPARK" -> tr("Activación: Ok Spark", "Wake: Ok Spark")
                                        "@HELP" -> tr("${VoiceCommandCatalog.totalCount} comandos offline", "${VoiceCommandCatalog.totalCount} offline commands")
                                        "TTS TEST" -> tr("Prueba de voz", "Voice check")
                                        else -> tr("Ejecución instantánea", "Instant execution")
                                    }
                                    Text(
                                        text = wakePhrase,
                                        fontFamily = AeroBodyFont,
                                        fontSize = 9.sp,
                                        color = accent
                                    )
                                }
                            }
                        }

                        val stateLabel = when (voiceState.state) {
                            VoiceAssistantState.DISABLED -> tr("EN ESPERA", "STANDBY")
                            VoiceAssistantState.PERMISSION_REQUIRED -> tr("SIN MICRÓFONO", "NO MIC")
                            VoiceAssistantState.LISTENING_WAKE_WORD -> tr("ESCUCHANDO", "LISTENING")
                            VoiceAssistantState.CHIME_AND_DUCK -> tr("PREPARANDO", "READYING")
                            VoiceAssistantState.LISTENING_COMMAND -> tr("HABLA AHORA", "SPEAK NOW")
                            VoiceAssistantState.SPEAKING_TTS_RESPONSE -> tr("RESPONDIENDO", "SPEAKING")
                            VoiceAssistantState.ERROR -> tr("ERROR", "ERROR")
                        }
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = secondary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, secondary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = stateLabel,
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (voiceState.isHelpPanelVisible) {
                                    onSubmitQuickCommand(if (isEs) "Cerrar ayuda" else "Close help")
                                } else {
                                    onSubmitQuickCommand(if (isEs) "Ayuda" else "Help")
                                }
                            },
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = if (voiceState.isHelpPanelVisible) accent else Color(0x28FFFFFF),
                                contentColor = if (voiceState.isHelpPanelVisible) contrastOn(accent) else Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("voice_overlay_help_button")
                        ) {
                            Icon(Icons.Default.HelpOutline, contentDescription = tr("Ayuda de comandos", "Command help"), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (voiceState.isHelpPanelVisible) tr("OCULTAR", "HIDE") else tr("AYUDA (${VoiceCommandCatalog.totalCount})", "HELP (${VoiceCommandCatalog.totalCount})"),
                                fontFamily = AeroHeaderFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        FilledTonalButton(
                            onClick = onCancelSession,
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color(0x30FFFFFF),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("voice_overlay_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = tr("Cerrar Cole Assistant", "Close Cole Assistant"), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("CERRAR", "CLOSE"), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Body: either Interactive Command Help Browser OR Center Starburst Orb
                if (voiceState.isHelpPanelVisible) {
                    val filteredCommands = remember(voiceState.helpCategoryFilter, helpSearch) {
                        VoiceCommandCatalog.filterBy(voiceState.helpCategoryFilter, helpSearch)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = helpSearch,
                                onValueChange = { helpSearch = it },
                                placeholder = {
                                    Text(
                                        tr("Buscar entre ${VoiceCommandCatalog.totalCount} comandos...", "Search ${VoiceCommandCatalog.totalCount} commands..."),
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 12.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = accent)
                                },
                                trailingIcon = {
                                    if (helpSearch.isNotEmpty()) {
                                        IconButton(onClick = { helpSearch = "" }) {
                                            Icon(Icons.Default.Clear, contentDescription = tr("Limpiar", "Clear"), tint = Color.White)
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = accent
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cole_help_search_input")
                            )

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = accent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "${filteredCommands.size} / ${VoiceCommandCatalog.totalCount}",
                                    fontFamily = AeroDisplayFont,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        // Category Filter Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceCommandCategory.entries.forEach { cat ->
                                val selected = voiceState.helpCategoryFilter == cat.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { VoiceCommandHandler.setHelpCategory(cat.id) },
                                    label = {
                                        Text(
                                            text = cat.label(isEs),
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = accent,
                                        selectedLabelColor = contrastOn(accent),
                                        containerColor = Color(0x22FFFFFF),
                                        labelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = Color.White.copy(alpha = 0.20f),
                                        selectedBorderColor = accent
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        // Tappable Command Grid
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 210.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            items(filteredCommands, key = { it.id }) { cmd ->
                                val isFav = cmd.id in dashboardState.favoriteVoiceCommandIds
                                Surface(
                                    onClick = {
                                        if (!cmd.esPhrase.contains("[")) {
                                            onSubmitQuickCommand(cmd.primaryPhrase(isEs))
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isFav) Color(0xFF1A2842) else Color(0xFF131D30),
                                    border = BorderStroke(
                                        if (isFav) 1.5.dp else 1.dp,
                                        if (isFav) Color(0xFFFFD600).copy(alpha = 0.72f) else accent.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier.heightIn(min = 64.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "\"${cmd.primaryPhrase(isEs)}\"",
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (cmd.isInstantSafe) {
                                                Icon(
                                                    imageVector = Icons.Default.Bolt,
                                                    contentDescription = tr("Instantáneo", "Instant"),
                                                    tint = accent,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onToggleFavoriteCommand(cmd.id) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("fav_star_${cmd.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                                    contentDescription = tr("Fijar favorito", "Pin favorite"),
                                                    tint = if (isFav) Color(0xFFFFD600) else Color.White.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = cmd.description(isEs),
                                            fontFamily = AeroBodyFont,
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier.size(134.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val outerRadius = (size.minDimension / 2f) * (0.76f + smoothRms * 0.22f)
                                val lobeAmp = outerRadius * (0.10f + smoothRms * 0.08f)
                                val lobes = 10
                                val steps = 120
                                val path = Path()
                                for (s in 0..steps) {
                                    val theta = (s.toFloat() / steps) * 2f * PI.toFloat()
                                    val r = outerRadius + lobeAmp * sin(theta * lobes)
                                    val px = cx + r * cos(theta)
                                    val py = cy + r * sin(theta)
                                    if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                path.close()
                                rotate(degrees = morphRotation, pivot = Offset(cx, cy)) {
                                    drawPath(
                                        path = path,
                                        brush = Brush.sweepGradient(listOf(accent, secondary, tertiary, gBlue, accent)),
                                        alpha = 0.42f + smoothRms * 0.30f
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = if (voiceState.state == VoiceAssistantState.PERMISSION_REQUIRED) Color(0xFFFF5252) else accent,
                                shadowElevation = 10.dp,
                                border = BorderStroke(2.5.dp, Color.White.copy(alpha = 0.65f)),
                                modifier = Modifier.size((74f + smoothRms * 10f).dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = when (voiceState.state) {
                                            VoiceAssistantState.PERMISSION_REQUIRED -> Icons.Default.MicOff
                                            VoiceAssistantState.SPEAKING_TTS_RESPONSE -> Icons.Default.RecordVoiceOver
                                            VoiceAssistantState.CHIME_AND_DUCK -> Icons.Default.GraphicEq
                                            else -> Icons.Default.Mic
                                        },
                                        contentDescription = "Cole Assistant Microphone",
                                        tint = Color(0xFF061018),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val liveText = when {
                            voiceState.state == VoiceAssistantState.PERMISSION_REQUIRED ->
                                tr("Activa el micrófono para hablar con Cole", "Enable microphone to talk to Cole")
                            voiceState.finalTranscript.isNotBlank() -> "\"${voiceState.finalTranscript}\""
                            voiceState.partialTranscript.isNotBlank() -> "\"${voiceState.partialTranscript}\""
                            voiceState.state == VoiceAssistantState.CHIME_AND_DUCK -> tr("Atenuando DashBeat…", "Ducking DashBeat…")
                            voiceState.state == VoiceAssistantState.SPEAKING_TTS_RESPONSE -> voiceState.ttsResponseText
                            else -> tr("Habla ahora… ejecución instantánea", "Speak now… instant execution")
                        }

                        AnimatedContent(
                            targetState = liveText,
                            transitionSpec = {
                                (fadeIn(tween(160)) + slideInVertically { it / 4 }) togetherWith fadeOut(tween(110))
                            },
                            label = "cole_transcript_anim"
                        ) { textToDisplay ->
                            Text(
                                text = textToDisplay,
                                fontFamily = AeroDisplayFont,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Mic permission recovery action if missing
                        if (!voiceState.hasMicPermission) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = onRequestMicPermission,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = contrastOn(accent)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cole_grant_mic_button")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(tr("PERMITIR MICRÓFONO", "GRANT MIC"), fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                if (voiceState.permissionDeniedPermanently) {
                                    OutlinedButton(
                                        onClick = onOpenAppSettings,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(tr("AJUSTES ANDROID", "APP SETTINGS"), fontFamily = AeroHeaderFont, fontSize = 11.sp, color = Color.White)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        val hasDispatch = voiceState.parsedActionLabel.isNotBlank() || voiceState.ttsResponseText.isNotBlank()
                        if (hasDispatch && voiceState.hasMicPermission) {
                            ElevatedCard(
                                shape = MaterialTheme.shapes.extraLarge,
                                colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFF162238)),
                                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
                                modifier = Modifier.widthIn(max = 620.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                                    Column {
                                        if (voiceState.parsedActionLabel.isNotBlank()) {
                                            Text(
                                                text = voiceState.parsedActionLabel,
                                                fontFamily = AeroHeaderFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Black,
                                                color = secondary
                                            )
                                        }
                                        if (voiceState.ttsResponseText.isNotBlank()) {
                                            Text(
                                                text = voiceState.ttsResponseText,
                                                fontFamily = AeroBodyFont,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Pinned Top-5 Favorite Voice Command Chips (1-tap execute without speaking)
                        val pinnedEntries = remember(dashboardState.favoriteVoiceCommandIds) {
                            dashboardState.favoriteVoiceCommandIds.mapNotNull { id ->
                                VoiceCommandCatalog.entries.firstOrNull { it.id == id }
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SuggestionChip(
                                onClick = { onSubmitQuickCommand(if (isEs) "Ayuda" else "Help") },
                                icon = {
                                    Icon(Icons.Default.HelpOutline, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text(
                                        text = if (isEs) "Ayuda (${VoiceCommandCatalog.totalCount})" else "Help (${VoiceCommandCatalog.totalCount})",
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                },
                                shape = MaterialTheme.shapes.large,
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                                colors = SuggestionChipDefaults.suggestionChipColors(containerColor = accent.copy(alpha = 0.20f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cole_quick_chip_help")
                            )
                            pinnedEntries.forEach { entry ->
                                val phrase = entry.primaryPhrase(isEs)
                                SuggestionChip(
                                    onClick = { onSubmitQuickCommand(phrase) },
                                    icon = {
                                        Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFD600), modifier = Modifier.size(14.dp))
                                    },
                                    label = {
                                        Text(
                                            text = phrase,
                                            fontFamily = AeroBodyFont,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    },
                                    shape = MaterialTheme.shapes.large,
                                    border = BorderStroke(1.dp, Color(0xFFFFD600).copy(alpha = 0.45f)),
                                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0x28FFFFFF)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cole_fav_chip_${entry.id}")
                                )
                            }
                        }
                    }
                }

                // Bottom audio spectrum bar
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = Color(0x20FFFFFF),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth(0.76f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        ) {
                            val barCount = 30
                            val stepX = size.width / barCount
                            val centerY = size.height / 2f
                            val palette = listOf(accent, gBlue, secondary, gRed, gYellow, gGreen, tertiary)
                            for (i in 0 until barCount) {
                                val distFromCenter = kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
                                val envelope = 1f - distFromCenter * 0.55f
                                val ratio = i.toFloat() / barCount
                                val wave = (sin(wavePhase + ratio * 4.5f * PI.toFloat()) + 1f) * 0.5f
                                val barHeight = (4f + wave * envelope * smoothRms * (size.height * 0.88f)).coerceIn(4f, size.height)
                                val x = i * stepX + stepX / 2f
                                drawLine(
                                    color = palette[i % palette.size],
                                    start = Offset(x, centerY - barHeight / 2f),
                                    end = Offset(x, centerY + barHeight / 2f),
                                    strokeWidth = stepX * 0.44f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(gBlue, gRed, gYellow, gGreen, accent)))
                        )
                    }
                }
            }
        }
    }
}
