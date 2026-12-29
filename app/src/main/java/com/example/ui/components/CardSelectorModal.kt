package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CockpitCardType
import com.example.model.DashboardState
import com.example.model.GlassStyle
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.glassmorphicSurface

@Composable
fun CardSelectorModal(
    isOpen: Boolean,
    state: DashboardState,
    onToggleCardOnPage: (CockpitCardType, Int) -> Unit,
    onMoveCardOnPage: (CockpitCardType, Int, Int) -> Unit,
    onApplyPresetOnPage: (List<CockpitCardType>, Int) -> Unit,
    onAddPage: () -> Unit,
    onRemovePage: (Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    if (!isOpen) return

    var editingPageIndex by remember(state.currentPageIndex, state.cockpitPages.size) {
        mutableIntStateOf(state.currentPageIndex.coerceIn(0, (state.cockpitPages.size - 1).coerceAtLeast(0)))
    }
    val safePageIndex = editingPageIndex.coerceIn(0, (state.cockpitPages.size - 1).coerceAtLeast(0))
    val active = state.cockpitPages.getOrNull(safePageIndex) ?: CockpitCardType.DEFAULT_DECK
    val accent = state.dynamicGlassColors.primaryAccent
    val secondary = state.dynamicGlassColors.secondaryAccent

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .glassmorphicSurface(
                    isDark = state.isDarkThemeActive,
                    dynamicColors = state.dynamicGlassColors,
                    glassStyle = GlassStyle.SMOKED_DARK,
                    shape = RoundedCornerShape(30.dp)
                )
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header + Page Switcher Tabs (Swipeable Multi-Page Decks)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ViewCarousel, contentDescription = null, tint = accent)
                        }
                        Column {
                            Text(
                                text = "COCKPIT DECK · PAGE ${safePageIndex + 1} (${active.size}/3)",
                                fontFamily = AeroHeaderFont,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Swipe left/right between pages on cockpit · Min 1, Max 3 cards per page",
                                fontFamily = AeroBodyFont,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("card_selector_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Multi-Page Tabs Row (Up to 3 Swipeable Pages)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.cockpitPages.forEachIndexed { idx, pageCards ->
                        val isCurrent = idx == safePageIndex
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isCurrent) accent else Color(0x1EFFFFFF),
                            border = BorderStroke(1.dp, if (isCurrent) accent else Color(0x33FFFFFF)),
                            onClick = {
                                editingPageIndex = idx
                                onSelectPage(idx)
                            },
                            modifier = Modifier.testTag("deck_page_tab_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "PAGE ${idx + 1} (${pageCards.size})",
                                    fontFamily = AeroHeaderFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isCurrent) contrastOn(accent) else MaterialTheme.colorScheme.onSurface
                                )
                                if (state.cockpitPages.size > 1) {
                                    IconButton(
                                        onClick = {
                                            onRemovePage(idx)
                                            editingPageIndex = (safePageIndex - 1).coerceAtLeast(0)
                                        },
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove Page",
                                            tint = if (isCurrent) contrastOn(accent) else Color(0xFFFF5252),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.cockpitPages.size < 3) {
                        OutlinedButton(
                            onClick = {
                                onAddPage()
                                editingPageIndex = state.cockpitPages.size
                            },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("add_cockpit_page_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ADD PAGE", fontFamily = AeroHeaderFont, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Active Slot Strip for current page (with reorder arrows + remove enforcing Min 1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    active.forEachIndexed { idx, card ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = accent.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = accent
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            color = contrastOn(accent),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = card.shortLabel,
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (idx > 0) {
                                        IconButton(
                                            onClick = { onMoveCardOnPage(card, -1, safePageIndex) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.ChevronLeft, contentDescription = "Move Left", tint = accent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (idx < active.lastIndex) {
                                        IconButton(
                                            onClick = { onMoveCardOnPage(card, 1, safePageIndex) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.ChevronRight, contentDescription = "Move Right", tint = accent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    if (active.size > 1) {
                                        IconButton(
                                            onClick = { onToggleCardOnPage(card, safePageIndex) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove Card", tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick 1-Tap Presets for Current Page
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeckPresetPill("Daily Trio", listOf(CockpitCardType.SPEEDOMETER, CockpitCardType.MEDIA_HUB, CockpitCardType.QUICK_DOCK), accent) {
                        onApplyPresetOnPage(it, safePageIndex)
                    }
                    DeckPresetPill("Spark Dynamics Trio", listOf(CockpitCardType.SPARK_DYNAMICS, CockpitCardType.TRIP_COMPUTER, CockpitCardType.GNSS_COMPASS), secondary) {
                        onApplyPresetOnPage(it, safePageIndex)
                    }
                    DeckPresetPill("Speed + DashBeat (2)", listOf(CockpitCardType.SPEEDOMETER, CockpitCardType.MEDIA_HUB), accent) {
                        onApplyPresetOnPage(it, safePageIndex)
                    }
                    DeckPresetPill("Pure Speed (1)", listOf(CockpitCardType.SPEEDOMETER), secondary) {
                        onApplyPresetOnPage(it, safePageIndex)
                    }
                    DeckPresetPill("Audio & Garage (3)", listOf(CockpitCardType.SPARK_GT_GARAGE, CockpitCardType.MEDIA_HUB, CockpitCardType.CABIN_AUDIO_DSP), accent) {
                        onApplyPresetOnPage(it, safePageIndex)
                    }
                }

                // All 10 Cards Selection Grid
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 210.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(CockpitCardType.entries, key = { it.name }) { card ->
                        val slotIndex = active.indexOf(card)
                        val isSelected = slotIndex >= 0
                        val canSelectMore = active.size < 3
                        val canRemove = active.size > 1

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = if (isSelected) accent.copy(alpha = 0.22f) else Color(0x18FFFFFF),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) accent else Color(0x2CFFFFFF)
                            ),
                            onClick = {
                                if ((isSelected && canRemove) || (!isSelected && canSelectMore)) {
                                    onToggleCardOnPage(card, safePageIndex)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .testTag("card_option_${card.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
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
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSelected) accent else Color(0x22FFFFFF)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = cardIcon(card),
                                                contentDescription = null,
                                                tint = if (isSelected) contrastOn(accent) else accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Text(
                                            text = card.title,
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = when {
                                            isSelected -> accent
                                            !canSelectMore -> Color(0x22FFFFFF)
                                            else -> Color(0x24FFFFFF)
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                isSelected -> "SLOT ${slotIndex + 1}"
                                                !canSelectMore -> "MAX 3"
                                                else -> "ADD"
                                            },
                                            fontFamily = AeroHeaderFont,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (isSelected) contrastOn(accent) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = card.subtitle,
                                    fontFamily = AeroBodyFont,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckPresetPill(
    label: String,
    cards: List<CockpitCardType>,
    color: Color,
    onApply: (List<CockpitCardType>) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        onClick = { onApply(cards) }
    ) {
        Text(
            text = label,
            fontFamily = AeroHeaderFont,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun cardIcon(card: CockpitCardType): ImageVector = when (card) {
    CockpitCardType.SPEEDOMETER -> Icons.Default.Speed
    CockpitCardType.MEDIA_HUB -> Icons.Default.MusicNote
    CockpitCardType.QUICK_DOCK -> Icons.Default.DashboardCustomize
    CockpitCardType.SPARK_DYNAMICS -> Icons.Default.DirectionsCarFilled
    CockpitCardType.GNSS_COMPASS -> Icons.Default.Explore
    CockpitCardType.TRIP_COMPUTER -> Icons.Default.Route
    CockpitCardType.SPARK_GT_GARAGE -> Icons.Default.DirectionsCar
    CockpitCardType.ZEN_CLOCK -> Icons.Default.Schedule
    CockpitCardType.CABIN_AUDIO_DSP -> Icons.Default.Equalizer
    CockpitCardType.APP_LAUNCHPAD -> Icons.Default.Apps
}
