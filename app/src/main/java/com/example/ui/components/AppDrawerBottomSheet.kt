package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.DynamicGlassColors
import com.example.model.InstalledApp
import com.example.ui.theme.AeroBodyFont
import com.example.ui.theme.AeroHeaderFont
import com.example.ui.theme.contrastOn
import com.example.util.glassmorphicSurface
import com.example.util.tr

@Composable
fun AppDrawerModal(
    isOpen: Boolean,
    appsList: List<InstalledApp>,
    searchQuery: String,
    customPackageInput: String,
    onSearchQueryChange: (String) -> Unit,
    onCustomPackageInputChange: (String) -> Unit,
    onAddCustomApp: (String) -> Unit,
    onAppClick: (String) -> Unit,
    onTogglePinApp: (InstalledApp) -> Unit,
    onDismiss: () -> Unit,
    isDark: Boolean,
    dynamicColors: DynamicGlassColors = DynamicGlassColors()
) {
    if (!isOpen) return

    var selectedCategory by remember { mutableStateOf("All") }
    var isAddingCustomPackage by remember { mutableStateOf(false) }
    val categories = listOf("All", "Navigation", "Media", "System & Tools", "General Apps", "Custom Apps")

    val filteredApps = remember(appsList, searchQuery, selectedCategory) {
        appsList.filter { app ->
            if (app.isHidden) return@filter false
            val matchesSearch = searchQuery.isBlank() ||
                app.name.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)
            val matchesCategory = selectedCategory == "All" || app.category == selectedCategory
            matchesSearch && matchesCategory
        }
    }

    // Use full-width Dialog with usePlatformDefaultWidth = false to eliminate the AlertDialog white margin/squishing
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .glassmorphicSurface(
                    isDark = isDark,
                    dynamicColors = dynamicColors,
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact 1-Row Header: Title + Search + Add Package ID + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = "Car Apps",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = tr("CAR APPS", "APLICACIONES"),
                            fontFamily = AeroHeaderFont,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Inline Search Input (keeps header compact so apps get max vertical height!)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(tr("Search apps...", "Buscar apps..."), fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = tr("Search", "Buscar"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(imageVector = Icons.Default.Clear, contentDescription = tr("Clear", "Limpiar"), modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("app_search_input")
                    )

                    OutlinedButton(
                        onClick = { isAddingCustomPackage = !isAddingCustomPackage },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PKG ID", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    FilledTonalIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("app_drawer_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = tr("Close", "Cerrar"),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Collapsible Custom Package ID Input Banner
                if (isAddingCustomPackage) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customPackageInput,
                                onValueChange = onCustomPackageInputChange,
                                placeholder = { Text(tr("Enter package ID (e.g. com.spotify.music)", "ID del paquete (ej. com.spotify.music)"), fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (customPackageInput.isNotBlank()) {
                                        onAddCustomApp(customPackageInput)
                                        isAddingCustomPackage = false
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(
                                    tr("PIN TO DOCK", "FIJAR AL DOCK"),
                                    fontFamily = AeroHeaderFont,
                                    color = contrastOn(MaterialTheme.colorScheme.primary),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                // Horizontally Scrollable M3 Expressive Category Chips + Tip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        val catLabel = when (cat) {
                            "All" -> tr("All", "Todas")
                            "Navigation" -> tr("Navigation", "Navegación")
                            "Media" -> tr("Media", "Multimedia")
                            "System & Tools" -> tr("System & Tools", "Sistema")
                            "General Apps" -> tr("General Apps", "Generales")
                            "Custom Apps" -> tr("Custom Apps", "Personalizadas")
                            else -> cat
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0x1EFFFFFF),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF)
                            ),
                            modifier = Modifier
                                .clickable { selectedCategory = cat }
                                .testTag("app_category_${cat.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = catLabel,
                                fontFamily = AeroBodyFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) contrastOn(MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Full-Space Vertical Scrolling Car App Grid (Zero Wasted Space!)
                if (filteredApps.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.SearchOff,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = tr("No matching apps found", "No se encontraron aplicaciones"),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 104.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            CarAppExpressiveTile(
                                app = app,
                                onClick = { onAppClick(app.packageName) },
                                onTogglePin = { onTogglePinApp(app) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CarAppExpressiveTile(
    app: InstalledApp,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    val bitmapImage = remember(app.icon) {
        app.icon?.toSafeBitmap()?.asImageBitmap()
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0x24FFFFFF),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 100.dp)
            .clickable { onClick() }
            .testTag("app_tile_${app.packageName}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Pin/Star Toggle Button in Top Right
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = if (app.isPinnedToDock) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = tr("Pin to Home Dock", "Fijar en el dock"),
                    tint = if (app.isPinnedToDock) Color(0xFFFFB300) else Color.Gray.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 12.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmapImage != null) {
                        Image(
                            bitmap = bitmapImage,
                            contentDescription = app.name,
                            modifier = Modifier.size(38.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Android,
                            contentDescription = app.name,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = app.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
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
