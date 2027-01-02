package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.model.CockpitCardType
import com.example.model.CockpitLayoutStyle
import com.example.model.DashboardState
import com.example.model.WallpaperTheme
import com.example.ui.components.*
import com.example.ui.theme.AeroDashTheme
import com.example.ui.theme.AeroHeaderFont
import com.example.util.ProvideAeroLanguage
import com.example.util.SystemHealthHelper
import com.example.util.aeroString
import com.example.viewmodel.DashboardViewModel
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val voiceUiState by viewModel.voiceUiState.collectAsState()
    val spectrumValues by viewModel.visualizerSpectrum.collectAsState()
    val dashBeatAlbumArt by viewModel.dashBeatAlbumArt.collectAsState()
    val otaUiState by viewModel.otaUiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    // Sync DashBeat, volume & RAM/Launcher health whenever returning from another app or settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshNowPlayingAndApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Zero-permission Photo Picker for Custom Device Wallpaper
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { viewModel.setCustomDeviceWallpaper(it) }
    }

    // Android 10 (API 29) ROLE_HOME Default Car Launcher Request
    val homeRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemHealth()
    }

    // Location + Microphone Permissions Launcher (Single-owner offline KWS needs RECORD_AUDIO)
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var pendingVoiceTriggerAfterMicGrant by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        val act = context as? Activity
        val permanentlyDenied = !granted && act != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.RECORD_AUDIO)
        viewModel.onMicPermissionChanged(granted, permanentlyDenied)
        if (granted && pendingVoiceTriggerAfterMicGrant) {
            pendingVoiceTriggerAfterMicGrant = false
            viewModel.triggerManualVoiceCommand()
        } else if (!granted) {
            pendingVoiceTriggerAfterMicGrant = false
        }
    }

    val launchVoiceWithPermissionCheck: () -> Unit = {
        val grantedNow = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasMicPermission = grantedNow
        if (!grantedNow) {
            pendingVoiceTriggerAfterMicGrant = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.onMicPermissionChanged(true)
            viewModel.triggerManualVoiceCommand()
        }
    }

    val openAppSettings: () -> Unit = {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {}
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val locGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = locGranted
        if (locGranted) {
            viewModel.startGpsTracking()
        }
        val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission
        hasMicPermission = micGranted
        viewModel.onMicPermissionChanged(micGranted)
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasLocationPermission) {
            needed += Manifest.permission.ACCESS_FINE_LOCATION
            needed += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (uiState.assistantEnabled && !hasMicPermission) {
            needed += Manifest.permission.RECORD_AUDIO
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    val animatedAccent by animateColorAsState(
        targetValue = uiState.dynamicGlassColors.primaryAccent,
        animationSpec = tween(550),
        label = "ambient_accent"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = uiState.dynamicGlassColors.secondaryAccent,
        animationSpec = tween(550),
        label = "ambient_secondary"
    )

    // Apply Head-Unit DPI Scaling Compensation safely via LocalDensity
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, uiState.uiScaleFactor) {
        Density(
            density = (baseDensity.density * uiState.uiScaleFactor).coerceIn(0.75f, 5.0f),
            fontScale = baseDensity.fontScale
        )
    }

    ProvideAeroLanguage(language = uiState.appLanguage) {
        CompositionLocalProvider(LocalDensity provides scaledDensity) {
            AeroDashTheme(
                isDark = uiState.isDarkThemeActive,
                dynamicColors = uiState.dynamicGlassColors
            ) {
                BoxWithConstraints(
                    modifier = modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(pass = PointerEventPass.Initial)
                                    viewModel.recordUserInteraction()
                                }
                            }
                        }
                ) {
                    val isCompactHeight = maxHeight < 460.dp
                    val isNarrowWidth = maxWidth < 600.dp
                    val outerPadding = if (isCompactHeight) 8.dp else 14.dp
                    val itemSpacing = if (isCompactHeight) 8.dp else 12.dp

                    // 1. Wallpaper Background Layer (supports Retro Synthwave 80s Canvas + hides Spark GT when requested)
                    val showSparkWallpaper = uiState.activeWallpaper == WallpaperTheme.SPARK_GT && !uiState.hideSparkGtIcons
                    if (uiState.isSynthwaveActive) {
                        SynthwaveHorizonCanvas(speedKmh = uiState.currentSpeedKmh)
                    } else if (uiState.activeWallpaper == WallpaperTheme.CUSTOM_DEVICE && uiState.customWallpaperUri != null) {
                        AsyncImage(
                            model = uiState.customWallpaperUri,
                            contentDescription = "Custom Device Wallpaper",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (uiState.activeWallpaper.drawableResId != 0 && (uiState.activeWallpaper != WallpaperTheme.SPARK_GT || showSparkWallpaper)) {
                        Image(
                            painter = painterResource(id = uiState.activeWallpaper.drawableResId),
                            contentDescription = null,
                            contentScale = if (uiState.activeWallpaper == WallpaperTheme.SPARK_GT) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF070B12))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.background,
                                            uiState.dynamicGlassColors.surfaceTint.copy(alpha = 0.85f)
                                        )
                                    )
                                )
                        )
                    }

                // 2. Atmospheric Scrim + Radial Ambient Accent Glow (keeps Dark Mode vibrant, never pure black)
                val baseOverlay = if (uiState.isDarkThemeActive) {
                    uiState.dynamicGlassColors.surfaceTint.copy(alpha = 0.54f)
                } else {
                    Color(0x66FFFFFF)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    baseOverlay,
                                    baseOverlay.copy(alpha = if (uiState.isDarkThemeActive) 0.72f else 0.78f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    animatedAccent.copy(alpha = if (uiState.isDarkThemeActive) 0.22f else 0.16f),
                                    animatedSecondary.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // 3. Main Responsive Car Cockpit Layout
                val pages = uiState.cockpitPages.ifEmpty { CockpitCardType.DEFAULT_PAGES }
                val pagerState = rememberPagerState(
                    initialPage = uiState.currentPageIndex.coerceIn(0, pages.lastIndex),
                    pageCount = { pages.size }
                )

                LaunchedEffect(pagerState.settledPage) {
                    viewModel.setCurrentPageIndex(pagerState.settledPage)
                }
                LaunchedEffect(uiState.currentPageIndex, pages.size) {
                    val target = uiState.currentPageIndex.coerceIn(0, pages.lastIndex)
                    if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
                        pagerState.animateScrollToPage(
                            page = target,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(outerPadding),
                    verticalArrangement = Arrangement.spacedBy(itemSpacing)
                ) {
                    val showClassicHeader = uiState.cockpitLayoutStyle == CockpitLayoutStyle.CLASSIC_DECK ||
                        pagerState.currentPage > 0
                    AnimatedVisibility(
                        visible = showClassicHeader,
                        enter = fadeIn(tween(220)),
                        exit = fadeOut(tween(180))
                    ) {
                        HeaderBar(
                            state = uiState,
                            voiceState = voiceUiState,
                            isCompact = isCompactHeight,
                            isNarrow = isNarrowWidth,
                            onCycleThemeMode = { viewModel.cycleThemeMode() },
                            onToggleNightDimmer = { viewModel.toggleNightDimmer() },
                            onTriggerVoice = launchVoiceWithPermissionCheck,
                            onOpenPersonalizeStudio = { viewModel.setPersonalizeOpen(true) },
                            onOpenCardSelector = { viewModel.setCardSelectorOpen(true) },
                            onOpenAppDrawer = { viewModel.setAppDrawerOpen(true) },
                            onOpenDashBeat = { viewModel.openDashBeatApp() },
                            onUnlockPassengerOverride = { viewModel.unlockPassengerOverride() },
                            onSwitchToZenHero = { viewModel.setCockpitLayoutStyle(CockpitLayoutStyle.STUDIO_ZEN) }
                        )
                    }

                    // GPS Permission Banner (only shown if denied)
                    AnimatedVisibility(
                        visible = !hasLocationPermission,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFFFFB300).copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, Color(0xFFFFB300)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = Color(0xFFFFB300),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = aeroString(R.string.label_gps_banner),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Button(
                                    onClick = {
                                        permissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFB300)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Text(
                                        aeroString(R.string.label_enable_gps),
                                        fontFamily = AeroHeaderFont,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                            }
                        }
                    }

                    // 4. Swipeable Multi-Page Cockpit Deck (Page 0 renders Studio Zen Hero when selected!)
                    HorizontalPager(
                        state = pagerState,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            snapAnimationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                        ),
                        pageSpacing = itemSpacing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("cockpit_pager")
                    ) { pageIdx ->
                        val pageCards = pages[pageIdx].take(3).ifEmpty { CockpitCardType.DEFAULT_DECK }
                        val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                            .absoluteValue.coerceIn(0f, 1f)

                        val pageModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = lerp(0.94f, 1f, 1f - pageOffset)
                                scaleX = scale
                                scaleY = scale
                                alpha = lerp(0.55f, 1f, 1f - pageOffset)
                            }

                        if (pageIdx == 0 && uiState.cockpitLayoutStyle == CockpitLayoutStyle.STUDIO_ZEN) {
                            StudioZenDashboard(
                                state = uiState,
                                voiceState = voiceUiState,
                                dashBeatAlbumArt = dashBeatAlbumArt,
                                isCompact = isCompactHeight,
                                isNarrow = isNarrowWidth,
                                onSwitchLayoutStyle = { viewModel.setCockpitLayoutStyle(it) },
                                onSelectDriveMood = { viewModel.setDriveMoodMode(it) },
                                onCycleThemeMode = { viewModel.cycleThemeMode() },
                                onToggleNightDimmer = { viewModel.toggleNightDimmer() },
                                onEnableScreenClean = { viewModel.setScreenCleanMode(true) },
                                onUnlockPassengerOverride = { viewModel.unlockPassengerOverride() },
                                onTriggerVoice = launchVoiceWithPermissionCheck,
                                onOpenPersonalizeStudio = { viewModel.setPersonalizeOpen(true) },
                                onOpenCardSelector = { viewModel.setCardSelectorOpen(true) },
                                onOpenAppDrawer = { viewModel.setAppDrawerOpen(true) },
                                onOpenDashBeat = { viewModel.openDashBeatApp() },
                                onOpenEqualizer = { viewModel.setEqualizerOpen(true) },
                                onToggleRaveCave = { viewModel.toggleRaveCave() },
                                onPlayPause = { viewModel.playPauseMedia() },
                                onNextTrack = { viewModel.nextTrack() },
                                onPreviousTrack = { viewModel.previousTrack() },
                                onToggleMute = { viewModel.toggleMute() },
                                onVolumeChange = { viewModel.setVolumeLevel(it) },
                                onVolumeChangeFinished = { viewModel.flushVolumeLevel() },
                                onLaunchMagicEarth = { preset -> viewModel.launchMagicEarthPreset(preset) },
                                onLaunchApp = { pkg -> viewModel.launchInstalledApp(pkg) },
                                onOpenDynamicsPage = {
                                    coroutineScope.launch {
                                        if (pages.size > 1) {
                                            pagerState.animateScrollToPage(1)
                                        } else {
                                            viewModel.setCockpitLayoutStyle(CockpitLayoutStyle.CLASSIC_DECK)
                                        }
                                    }
                                },
                                onDismissParkWatch = { viewModel.dismissParkWatchAlert() },
                                onToggleSmartAutoZen = { viewModel.toggleSmartAutoZen() },
                                onCycleSilhouette = { viewModel.cycleVehicleSilhouette() },
                                onExecuteFavoriteCommand = { viewModel.submitQuickVoiceCommand(it) },
                                modifier = pageModifier
                            )
                        } else if (isNarrowWidth) {
                            Column(
                                modifier = pageModifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(itemSpacing)
                            ) {
                                pageCards.forEachIndexed { slotIndex, cardType ->
                                    val isLeftDriverSlot = uiState.isDriverSideLocked &&
                                        slotIndex == 0 &&
                                        cardType != CockpitCardType.MEDIA_HUB &&
                                        cardType != CockpitCardType.QUICK_DOCK
                                    CockpitCardSlot(
                                        cardType = cardType,
                                        state = uiState,
                                        dashBeatAlbumArt = dashBeatAlbumArt,
                                        spectrumValues = spectrumValues,
                                        viewModel = viewModel,
                                        isDriverLocked = isLeftDriverSlot,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(310.dp)
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = pageModifier,
                                horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                            ) {
                                pageCards.forEachIndexed { slotIndex, cardType ->
                                    val cardWeight = when {
                                        pageCards.size == 1 -> 1f
                                        pageCards.size == 2 -> 1f
                                        cardType == CockpitCardType.SPEEDOMETER -> 1.12f
                                        cardType == CockpitCardType.MEDIA_HUB -> 1.08f
                                        cardType == CockpitCardType.SPARK_DYNAMICS -> 1.12f
                                        else -> 0.92f
                                    }
                                    // Smart Driver Lock: lock ONLY left-side slot when 2+ cards are shown, never right/passenger slots!
                                    val isLeftDriverSlot = uiState.isDriverSideLocked && slotIndex == 0 && pageCards.size >= 2
                                    CockpitCardSlot(
                                        cardType = cardType,
                                        state = uiState,
                                        dashBeatAlbumArt = dashBeatAlbumArt,
                                        spectrumValues = spectrumValues,
                                        viewModel = viewModel,
                                        isDriverLocked = isLeftDriverSlot,
                                        modifier = Modifier.weight(cardWeight)
                                    )
                                }
                            }
                        }
                    }

                    // Expressive Animated Page Indicator Strip when > 1 page
                    if (pages.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            pages.forEachIndexed { idx, _ ->
                                val selected = pagerState.currentPage == idx
                                val dotWidth by animateDpAsState(
                                    targetValue = if (selected) 26.dp else 8.dp,
                                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                                    label = "page_dot_w"
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp)
                                        .height(7.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(if (selected) animatedAccent else Color.White.copy(alpha = 0.28f))
                                        .clickable {
                                            coroutineScope.launch {
                                                pagerState.animateScrollToPage(idx)
                                            }
                                        }
                                        .testTag("page_indicator_$idx")
                                )
                            }
                        }
                    }
                }

                // 5. Full-Screen Car Application Drawer Modal
                AppDrawerModal(
                    isOpen = uiState.isAppDrawerOpen,
                    appsList = uiState.installedApps,
                    searchQuery = uiState.appSearchQuery,
                    customPackageInput = uiState.customPackageInput,
                    onSearchQueryChange = { q -> viewModel.setAppSearchQuery(q) },
                    onCustomPackageInputChange = { input -> viewModel.setCustomPackageInput(input) },
                    onAddCustomApp = { pkg -> viewModel.addCustomAppByPackageId(pkg) },
                    onAppClick = { pkg ->
                        viewModel.launchInstalledApp(pkg)
                        viewModel.setAppDrawerOpen(false)
                    },
                    onTogglePinApp = { app -> viewModel.togglePinAppToDock(app) },
                    onDismiss = { viewModel.setAppDrawerOpen(false) },
                    isDark = uiState.isDarkThemeActive,
                    dynamicColors = uiState.dynamicGlassColors
                )

                // 6. Cockpit Settings & Personalization Studio Modal
                PersonalizationStudioModal(
                    isOpen = uiState.isPersonalizeOpen,
                    state = uiState,
                    voiceState = voiceUiState,
                    onSelectAccent = { viewModel.setAccentPreset(it) },
                    onSelectCustomColorArgb = { viewModel.setCustomAccentColor(it) },
                    onSelectWallpaper = { viewModel.setWallpaperTheme(it) },
                    onPickCustomPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSelectGaugeSkin = { viewModel.setGaugeSkin(it) },
                    onSelectGlassStyle = { viewModel.setGlassStyle(it) },
                    onSelectThemeMode = { viewModel.setThemeMode(it) },
                    onToggleTunnelAutoDark = { viewModel.toggleTunnelAutoDark() },
                    onToggleAutoBrightness = { viewModel.toggleAutoBrightness() },
                    onToggleSmartDriverLock = { viewModel.toggleSmartDriverLock() },
                    onUiScaleChange = { viewModel.setUiScaleFactor(it) },
                    onToggleGpsSmoothing = { viewModel.toggleGpsSmoothing() },
                    onToggleImmersiveMode = { viewModel.toggleImmersiveMode() },
                    onRequestHomeLauncher = {
                        try {
                            homeRoleLauncher.launch(SystemHealthHelper.createSetHomeLauncherIntent(context))
                        } catch (_: Throwable) {}
                    },
                    onTrimMemoryNow = { viewModel.trimMemoryNow() },
                    onMovePinnedApp = { pkg, dir -> viewModel.movePinnedApp(pkg, dir) },
                    onTogglePinApp = { viewModel.togglePinAppToDock(it) },
                    onToggleHideApp = { viewModel.toggleHideApp(it) },
                    onToggleShowHidden = { viewModel.toggleShowHiddenInSettings() },
                    onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onToggleVoiceWake = { viewModel.toggleVoiceWakeEnabled() },
                    onVoiceSensitivityChange = { viewModel.setVoiceSensitivity(it) },
                    onVoiceSensitivityCommit = { viewModel.commitVoiceSensitivity() },
                    onToggleVoiceTts = { viewModel.toggleVoiceTtsConfirmation() },
                    onSelectVoiceLocale = { viewModel.setVoiceLocaleMode(it) },
                    onTestVoiceCommand = launchVoiceWithPermissionCheck,
                    onTestTtsEngine = { viewModel.testVoiceTtsEngine() },
                    onOpenSpeedLimitDialog = { viewModel.setSpeedLimitDialogOpen(true) },
                    onOpenCardSelector = { viewModel.setCardSelectorOpen(true) },
                    onSelectLayoutStyle = { viewModel.setCockpitLayoutStyle(it) },
                    onToggleSpeedAdaptiveVolume = { viewModel.toggleSpeedAdaptiveVolume() },
                    onUpdatePicoPlaca = { en, digit, city -> viewModel.setPicoPlacaConfig(en, digit, city) },
                    onSaveQuickDestinations = { home, work -> viewModel.saveQuickDestinations(home, work) },
                    onRetryVoiceEngine = { viewModel.retryNativeVoiceEngine() },
                    otaState = otaUiState,
                    onOtaCheckNow = { viewModel.checkOtaUpdatesNow() },
                    onOtaForceReinstallAll = { viewModel.forceReinstallAllOta() },
                    onOtaInstallReadyNow = { viewModel.installReadyOtaUpdates() },
                    onOtaRetryVersion = { pkg, code -> viewModel.retryOtaVersion(pkg, code) },
                    onOtaToggleSkipVersion = { key -> viewModel.toggleSkipOtaVersion(key) },
                    onOtaSaveManifestUrl = { url -> viewModel.saveOtaManifestUrl(url) },
                    onOtaResetManifestUrl = { viewModel.resetOtaManifestUrl() },
                    onOtaClearCache = { viewModel.clearOtaCache() },
                    onOtaClearLogs = { viewModel.clearOtaLogs() },
                    onSelectAppLanguage = { viewModel.setAppLanguage(it) },
                    onToggleHideSparkGtIcons = { viewModel.toggleHideSparkGtIcons() },
                    onSelectVehicleSilhouette = { viewModel.setVehicleSilhouette(it) },
                    onToggleSmartAutoZen = { viewModel.toggleSmartAutoZen() },
                    onToggleAssistantEnabled = { viewModel.toggleAssistantEnabled() },
                    onUpdateCarStyle = { viewModel.updateCarStyle(it) },
                    onToggleCarSpoiler = { viewModel.toggleCarSpoiler() },
                    onToggleCarRoofRack = { viewModel.toggleCarRoofRack() },
                    onSetLicensePlate = { text, style -> viewModel.setLicensePlate(text, style) },
                    onToggleSynthwave = { viewModel.setSynthwaveThemeEnabled(it) },
                    onToggleStartupAnim = { viewModel.setStartupAnimationEnabled(it) },
                    onReplayStartupAnim = { viewModel.replayStartupAnimation() },
                    onToggleIdleSaver = { viewModel.setIdleSaverEnabled(it) },
                    onSetIdleSaverTimeout = { viewModel.setIdleSaverTimeoutMinutes(it) },
                    onPreviewIdleSaver = { viewModel.previewIdleSaver() },
                    onDismiss = { viewModel.setPersonalizeOpen(false) }
                )

                // 7. Multi-Page Cockpit Card Deck Selector Modal (Min 1, Max 3 per page)
                CardSelectorModal(
                    isOpen = uiState.isCardSelectorOpen,
                    state = uiState,
                    onToggleCardOnPage = { card, pageIdx -> viewModel.toggleCockpitCard(card, pageIdx) },
                    onMoveCardOnPage = { card, dir, pageIdx -> viewModel.moveCockpitCard(card, dir, pageIdx) },
                    onApplyPresetOnPage = { cards, pageIdx -> viewModel.applyCockpitDeckPreset(cards, pageIdx) },
                    onAddPage = { viewModel.addCockpitPage() },
                    onRemovePage = { viewModel.removeCockpitPage(it) },
                    onSelectPage = { viewModel.setCurrentPageIndex(it) },
                    onDismiss = { viewModel.setCardSelectorOpen(false) }
                )

                // 8. Cabin Audio DSP Equalizer Dialog
                EqualizerDialog(
                    isOpen = uiState.isEqualizerOpen,
                    state = uiState,
                    onSelectPreset = { viewModel.selectEqPreset(it) },
                    onBassBoostChange = { viewModel.setBassBoostStrength(it) },
                    onDismiss = { viewModel.setEqualizerOpen(false) }
                )

                // 9. Safe Non-Blocking Software Anti-Glare Comfort Tint (never cuts LCD backlight)
                AnimatedVisibility(
                    visible = uiState.isNightDimmerActive,
                    enter = fadeIn(tween(260)),
                    exit = fadeOut(tween(260)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x5202060D))
                    )
                }

                // 10. Parked-Only Rave Cave Light Show Overlay
                RaveCaveOverlay(
                    state = uiState,
                    spectrumValues = spectrumValues,
                    onPlayPause = { viewModel.playPauseMedia() },
                    onNextTrack = { viewModel.nextTrack() },
                    onExitRaveCave = { viewModel.toggleRaveCave(false) }
                )

                // 11. Subtle Ignition Ready Greeting Pill (non-blocking, auto-dismisses)
                AnimatedVisibility(
                    visible = uiState.showIgnitionGreeting && !uiState.isRaveCaveActive && !uiState.isScreenCleanMode,
                    enter = fadeIn(tween(320)),
                    exit = fadeOut(tween(380)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xDC0A1322),
                        border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.65f)),
                        onClick = { viewModel.dismissIgnitionGreeting() },
                        modifier = Modifier.testTag("ignition_greeting_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E676))
                            )
                            val greetingLabel = if (uiState.hideSparkGtIcons) {
                                aeroString(R.string.label_ready_greeting_clean)
                            } else {
                                aeroString(R.string.label_ready_greeting_spark)
                            }
                            Text(
                                text = "$greetingLabel · ${uiState.picoPlacaStatus.badgeText}",
                                fontFamily = AeroHeaderFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                }

                // 11b. Subtle Spanish OTA Status Pill (background Wi-Fi check/download status)
                if (!uiState.isRaveCaveActive && !uiState.isScreenCleanMode && !voiceUiState.isOverlayVisible) {
                    OtaStatusPill(
                        otaState = otaUiState,
                        accentColor = animatedAccent,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(top = if (uiState.showIgnitionGreeting) 46.dp else 8.dp, start = 14.dp, end = 14.dp)
                    )

                    // 11c. Single Big Spanish Install Card (non-Device-Owner mode, shown once ALL APKs are verified)
                    OtaReadyBannerCard(
                        otaState = otaUiState,
                        accentColor = animatedAccent,
                        onTapUpdate = { viewModel.installReadyOtaUpdates() },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }

                // 11d. Live Turn-Signal Style Corner Ambient G-Force Light Strips
                CornerGLightOverlay(
                    lateralAccelMps2 = uiState.vehicleAttitude.lateralAccelMps2,
                    accentColor = animatedAccent,
                    enabled = !uiState.isRaveCaveActive && !uiState.isIdleSaverActive && !uiState.showStartupAnimation
                )

                // 12. Screen-Cleaning Wipe Lock Overlay
                ScreenCleanOverlay(
                    isVisible = uiState.isScreenCleanMode,
                    accent = animatedAccent,
                    onUnlock = { viewModel.setScreenCleanMode(false) }
                )

                // 12b. Smart Burn-In-Safe Idle Screen Saver Overlay
                IdleScreenSaverOverlay(
                    visible = uiState.isIdleSaverActive && !uiState.isRaveCaveActive && !uiState.isScreenCleanMode && !uiState.showStartupAnimation,
                    gpsStats = uiState.gpsStats,
                    carStyle = uiState.carStyle,
                    accentColor = animatedAccent,
                    isSpanish = uiState.appLanguage == com.example.model.AppLanguage.SPANISH,
                    onDismiss = { viewModel.recordUserInteraction() }
                )

                // 12c. Startup Welcome Animation Sequence (Skippable on tap)
                StartupWelcomeOverlay(
                    visible = uiState.showStartupAnimation,
                    silhouette = uiState.vehicleSilhouette,
                    carStyle = uiState.carStyle,
                    accentColor = animatedAccent,
                    secondaryColor = animatedSecondary,
                    isSynthwave = uiState.isSynthwaveActive,
                    onFinished = { viewModel.dismissStartupAnimation() }
                )

                // 13. Fullscreen Material 3 Expressive "Cole Assistant" Live Voice Overlay (Top Z-Order)
                if (uiState.assistantEnabled) {
                    VoiceAssistantOverlay(
                        voiceState = voiceUiState,
                        dashboardState = uiState,
                        onCancelSession = { viewModel.cancelVoiceSession() },
                        onSubmitQuickCommand = { viewModel.submitQuickVoiceCommand(it) },
                        onRequestMicPermission = launchVoiceWithPermissionCheck,
                        onOpenAppSettings = openAppSettings,
                        onToggleFavoriteCommand = { viewModel.toggleFavoriteVoiceCommand(it) }
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun CockpitCardSlot(
    cardType: CockpitCardType,
    state: DashboardState,
    dashBeatAlbumArt: Bitmap?,
    spectrumValues: List<Float>,
    viewModel: DashboardViewModel,
    isDriverLocked: Boolean,
    modifier: Modifier = Modifier
) {
    when (cardType) {
        CockpitCardType.SPEEDOMETER -> SpeedometerRing(
            state = state,
            onCycleGaugeSkin = { viewModel.cycleGaugeSkin() },
            onToggleHudMirror = { viewModel.toggleHudMirrored() },
            onToggleLaunchTimerArm = { viewModel.toggleLaunchTimerArm() },
            onOpenSpeedLimitDialog = { viewModel.setSpeedLimitDialogOpen(true) },
            onDismissSpeedLimitDialog = { viewModel.setSpeedLimitDialogOpen(false) },
            onSetSpeedLimit = { limit -> viewModel.setSpeedLimitThreshold(limit) },
            onToggleSpeedLimitAudio = { viewModel.toggleSpeedLimitAudioAlert() },
            isDriverLocked = isDriverLocked,
            modifier = modifier
        )

        CockpitCardType.MEDIA_HUB -> MediaControllerCard(
            state = state,
            dashBeatAlbumArt = dashBeatAlbumArt,
            spectrumValues = spectrumValues,
            onPlayPause = { viewModel.playPauseMedia() },
            onNext = { viewModel.nextTrack() },
            onPrevious = { viewModel.previousTrack() },
            onSeek = { pos -> viewModel.seekTrackTo(pos) },
            onToggleShuffle = { viewModel.toggleDashBeatShuffle() },
            onCycleRepeat = { viewModel.cycleDashBeatRepeat() },
            onOpenDashBeat = { viewModel.openDashBeatApp() },
            onSyncDashBeat = { viewModel.syncDashBeatNow() },
            onOpenEqualizer = { viewModel.setEqualizerOpen(true) },
            modifier = modifier
        )

        CockpitCardType.QUICK_DOCK -> SystemControlPanel(
            state = state,
            onToggleMute = { viewModel.toggleMute() },
            onVolumeChange = { vol -> viewModel.setVolumeLevel(vol) },
            onVolumeChangeFinished = { viewModel.flushVolumeLevel() },
            onStepVolume = { delta -> viewModel.stepVolume(delta) },
            onLaunchApp = { pkg -> viewModel.launchInstalledApp(pkg) },
            onOpenAppDrawer = { viewModel.setAppDrawerOpen(true) },
            onOpenPersonalizeStudio = { viewModel.setPersonalizeOpen(true) },
            isDriverLocked = isDriverLocked,
            modifier = modifier
        )

        CockpitCardType.SPARK_DYNAMICS -> SparkDynamicsCard(
            state = state,
            onCalibrateZero = { viewModel.calibrateVehicleSensors() },
            onSelectDirection = { viewModel.setDynamicsDirectionOverride(it) },
            isDriverLocked = isDriverLocked,
            modifier = modifier
        )

        CockpitCardType.GNSS_COMPASS -> CompassTelemetryCard(
            state = state,
            modifier = modifier
        )

        CockpitCardType.TRIP_COMPUTER -> TripComputerCard(
            state = state,
            onResetTrip = { viewModel.resetTripComputer() },
            modifier = modifier
        )

        CockpitCardType.SPARK_GT_GARAGE -> SparkGtGarageCard(
            state = state,
            onCycleGaugeSkin = { viewModel.cycleGaugeSkin() },
            onOpenPersonalizeStudio = { viewModel.setPersonalizeOpen(true) },
            isDriverLocked = isDriverLocked,
            modifier = modifier
        )

        CockpitCardType.ZEN_CLOCK -> ZenClockCard(
            state = state,
            onToggleNightDimmer = { viewModel.toggleNightDimmer() },
            onCycleThemeMode = { viewModel.cycleThemeMode() },
            modifier = modifier
        )

        CockpitCardType.CABIN_AUDIO_DSP -> CabinDspCard(
            state = state,
            onSelectEqPreset = { viewModel.selectEqPreset(it) },
            onBassBoostChange = { viewModel.setBassBoostStrength(it) },
            onToggleMute = { viewModel.toggleMute() },
            onVolumeChange = { vol -> viewModel.setVolumeLevel(vol) },
            onVolumeChangeFinished = { viewModel.flushVolumeLevel() },
            onStepVolume = { delta -> viewModel.stepVolume(delta) },
            onOpenDashBeat = { viewModel.openDashBeatApp() },
            modifier = modifier
        )

        CockpitCardType.APP_LAUNCHPAD -> DriveLaunchpadCard(
            state = state,
            onLaunchApp = { pkg -> viewModel.launchInstalledApp(pkg) },
            onOpenAppDrawer = { viewModel.setAppDrawerOpen(true) },
            onOpenDashBeat = { viewModel.openDashBeatApp() },
            modifier = modifier
        )
    }
}
