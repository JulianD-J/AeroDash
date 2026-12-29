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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fullscreen Material 3 Expressive "Cole Assistant" (by Colediverti) overlay.
 * Features morphing scalloped starburst M3 Expressive orb, spring-damped audio RMS animations,
 * AnimatedContent state & transcript transitions, quick voice prompt chips, and DashBeat command card.
 */
@Composable
fun VoiceAssistantOverlay(
    voiceState: VoiceAssistantUiState,
    dashboardState: DashboardState,
    onCancelSession: () -> Unit,
    onSubmitQuickCommand: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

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

        val backdropColors = if (dashboardState.isDarkThemeActive) {
            listOf(Color(0xE8070B14), Color(0xF40B1324), Color(0xFA050911))
        } else {
            listOf(Color(0xEB0D1526), Color(0xF5111B30), Color(0xFA0A1120))
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(backdropColors))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // Prevent pass-through clicks while speaking
                )
        ) {
            // Expressive Radial Halo
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.42f)
                val baseRadius = size.minDimension * (0.28f + smoothRms * 0.18f) * glowPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f),
                            secondary.copy(alpha = 0.14f),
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
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. M3 Expressive Cole Assistant Header & Animated State Chip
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
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                                        "@HEY_CARRO" -> "Wake: Hey Carro"
                                        "@OK_SPARK" -> "Wake: Ok Spark"
                                        "TTS TEST" -> "Colediverti Voice Check"
                                        else -> "Wake: Hey Cole"
                                    }
                                    Text(
                                        text = "Colediverti · $wakePhrase",
                                        fontFamily = AeroBodyFont,
                                        fontSize = 9.sp,
                                        color = accent
                                    )
                                }
                            }
                        }

                        AnimatedContent(
                            targetState = voiceState.state,
                            transitionSpec = {
                                (fadeIn(tween(200)) + slideInVertically { -it / 3 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutVertically { it / 3 })
                            },
                            label = "cole_state_badge"
                        ) { currentState ->
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = secondary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, secondary.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "${currentState.label} · ${voiceState.localeMode.label.uppercase()}",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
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
                        Icon(Icons.Default.Close, contentDescription = "Close Cole Assistant", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CANCEL", fontFamily = AeroHeaderFont, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }

                // 2. Centerpiece: Morphing M3 Expressive Starburst Avatar + Animated STT Readout
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Expressive Scalloped Starburst Container responding with spring RMS physics
                    Box(
                        modifier = Modifier.size(142.dp),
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
                                    brush = Brush.sweepGradient(
                                        listOf(accent, secondary, tertiary, gBlue, accent)
                                    ),
                                    alpha = 0.42f + smoothRms * 0.30f
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = accent,
                            shadowElevation = 10.dp,
                            border = BorderStroke(2.5.dp, Color.White.copy(alpha = 0.65f)),
                            modifier = Modifier.size((76f + smoothRms * 10f).dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AnimatedContent(
                                    targetState = voiceState.state,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.78f)) togetherWith
                                            (fadeOut(tween(140)) + scaleOut(targetScale = 0.78f))
                                    },
                                    label = "cole_center_icon"
                                ) { st ->
                                    Icon(
                                        imageVector = when (st) {
                                            VoiceAssistantState.SPEAKING_TTS_RESPONSE -> Icons.Default.RecordVoiceOver
                                            VoiceAssistantState.CHIME_AND_DUCK -> Icons.Default.GraphicEq
                                            else -> Icons.Default.Mic
                                        },
                                        contentDescription = "Cole Assistant Microphone",
                                        tint = contrastOn(accent),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val liveText = when {
                        voiceState.finalTranscript.isNotBlank() -> "\"${voiceState.finalTranscript}\""
                        voiceState.partialTranscript.isNotBlank() -> "\"${voiceState.partialTranscript}\""
                        voiceState.state == VoiceAssistantState.CHIME_AND_DUCK -> "Ducking DashBeat audio…"
                        voiceState.state == VoiceAssistantState.SPEAKING_TTS_RESPONSE -> voiceState.ttsResponseText
                        else -> "Speak now · Habla ahora…"
                    }

                    AnimatedContent(
                        targetState = liveText,
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically { it / 4 }) togetherWith fadeOut(tween(120))
                        },
                        label = "cole_transcript_anim"
                    ) { textToDisplay ->
                        Text(
                            text = textToDisplay,
                            fontFamily = AeroDisplayFont,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val hasDispatch = voiceState.parsedActionLabel.isNotBlank() || voiceState.ttsResponseText.isNotBlank()
                    AnimatedContent(
                        targetState = hasDispatch,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                        label = "cole_dispatch_or_suggestions"
                    ) { dispatched ->
                        if (dispatched) {
                            ElevatedCard(
                                shape = MaterialTheme.shapes.extraLarge,
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = Color(0xFF162238)
                                ),
                                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp),
                                modifier = Modifier.widthIn(max = 620.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = secondary.copy(alpha = 0.24f),
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.MusicNote,
                                                contentDescription = null,
                                                tint = secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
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
                        } else {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    "Pon Feid" to "\"Pon Feid\"",
                                    "Llévame a casa" to "\"Llévame a casa\"",
                                    "Gasolinera" to "\"Gasolinera\"",
                                    "Siguiente" to "\"Siguiente\"",
                                    "Modo Sport" to "\"Modo Sport\"",
                                    "Sube volumen" to "\"Sube volumen\""
                                ).forEach { (cmdText, label) ->
                                    SuggestionChip(
                                        onClick = { onSubmitQuickCommand(cmdText) },
                                        enabled = true,
                                        label = {
                                            Text(
                                                text = label,
                                                fontFamily = AeroBodyFont,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        },
                                        shape = MaterialTheme.shapes.large,
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f)),
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = Color(0x28FFFFFF)
                                        ),
                                        modifier = Modifier.testTag("cole_quick_chip_${cmdText.replace(" ", "_")}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Bottom M3 Expressive Symmetrical Spectrum Wave Capsule & Light Bar
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = Color(0x20FFFFFF),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth(0.76f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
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
                                val barHeight = (5f + wave * envelope * smoothRms * (size.height * 0.88f))
                                    .coerceIn(5f, size.height)
                                val x = i * stepX + stepX / 2f
                                val color = palette[i % palette.size]
                                drawLine(
                                    color = color,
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
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.horizontalGradient(listOf(gBlue, gRed, gYellow, gGreen, accent))
                                )
                        )
                    }
                }
            }
        }
    }
}
