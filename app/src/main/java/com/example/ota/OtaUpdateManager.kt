package com.example.ota

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.StatFs
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Central coordinator for AeroDash's Wi-Fi-triggered GitHub Releases OTA updater.
 *
 * Flow:
 * 1. Connects to Wi-Fi -> waits for NET_CAPABILITY_VALIDATED (4s debounce) or 6s grace fallback.
 * 2. Respects 20-min cooldown after a successful check (bypassed if pending retry or manual).
 * 3. Fetches updates.json over direct HTTPS (zero GitHub REST API calls).
 * 4. Evaluates apps with strict numeric versionCode comparison, minSdk, skip list, and 2-failure throttle.
 * 5. Orders AeroDash strictly LAST.
 * 6. Downloads & verifies SHA-256 of ALL queued APKs silently in cacheDir/updates/.
 * 7. Device Owner: installs silently zero-tap.
 *    Standard: displays a single Spanish card "Actualizaciones listas (X) — Toca Actualizar".
 * 8. Pauses DashBeat before updating it; persists remaining queue so MY_PACKAGE_REPLACED resumes cleanly.
 */
object OtaUpdateManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val operationRunning = AtomicBoolean(false)

    private lateinit var appContext: Context
    private lateinit var store: OtaStore

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var wifiDebounceJob: Job? = null
    private var statusHideJob: Job? = null
    private var lastManifestApps: List<OtaAppEntry> = emptyList()

    private val _uiState = MutableStateFlow(OtaUiState())
    val uiState: StateFlow<OtaUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        if (!initialized.compareAndSet(false, true)) {
            refreshEnvironmentState()
            return
        }
        appContext = ctx
        store = OtaStore(ctx)

        val selfInfo = readInstalledPackageInfo(ctx, ctx.packageName)
        val selfVersionName = selfInfo?.versionName ?: "2.2.0"
        val selfVersionCode = selfInfo?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L

        val persistedQueue = sanitizePersistedQueue(store.loadRemainingQueue())
        store.saveRemainingQueue(persistedQueue)

        val isOwner = OtaPackageInstaller.isDeviceOwner(ctx)
        val canInstall = OtaPackageInstaller.canRequestPackageInstalls(ctx)
        val (wifiConnected, wifiValidated) = queryCurrentWifiStatus(ctx)

        _uiState.value = OtaUiState(
            phase = if (persistedQueue.isNotEmpty() && persistedQueue.all { it.isDownloaded }) {
                OtaPhase.READY_TO_INSTALL
            } else {
                OtaPhase.IDLE
            },
            statusPillText = if (persistedQueue.isNotEmpty()) {
                "Actualizaciones listas (${persistedQueue.size})"
            } else {
                ""
            },
            showStatusPill = persistedQueue.isNotEmpty(),
            readyQueue = persistedQueue,
            isWifiConnected = wifiConnected,
            isWifiValidated = wifiValidated,
            isDeviceOwner = isOwner,
            canRequestPackageInstalls = canInstall,
            lastCheckTimestampMs = store.getLastSuccessCheckMs(),
            lastCheckSummary = store.getLastCheckSummary(),
            manifestUrl = store.getManifestUrl(),
            failureCounts = store.getFailureCounts(),
            skippedVersionKeys = store.getSkippedVersionKeys(),
            diagnosticLogs = store.getDiagnosticLogs(),
            hasPendingRetry = store.hasPendingRetry(),
            selfVersionName = selfVersionName,
            selfVersionCode = selfVersionCode
        )

        registerWifiCallback(ctx)

        if (persistedQueue.isNotEmpty()) {
            logEvent(
                eventType = "QUEUE_RESTORED",
                message = "Cola restaurada (${persistedQueue.size} pendientes)"
            )
            if (isOwner) {
                scope.launch {
                    delay(1_500L)
                    installNextQueuedApp(appContext)
                }
            }
        } else if (wifiConnected) {
            scheduleWifiTriggeredCheck(isValidated = wifiValidated)
        }
    }

    fun refreshEnvironmentState() {
        if (!initialized.get()) return
        val isOwner = OtaPackageInstaller.isDeviceOwner(appContext)
        val canInstall = OtaPackageInstaller.canRequestPackageInstalls(appContext)
        val (wifiConnected, wifiValidated) = queryCurrentWifiStatus(appContext)
        _uiState.update {
            it.copy(
                isDeviceOwner = isOwner,
                canRequestPackageInstalls = canInstall,
                isWifiConnected = wifiConnected,
                isWifiValidated = wifiValidated,
                manifestUrl = store.getManifestUrl(),
                failureCounts = store.getFailureCounts(),
                skippedVersionKeys = store.getSkippedVersionKeys(),
                diagnosticLogs = store.getDiagnosticLogs(),
                hasPendingRetry = store.hasPendingRetry()
            )
        }
    }

    private fun registerWifiCallback(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        connectivityManager = cm
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                _uiState.update {
                    it.copy(isWifiConnected = true, isWifiValidated = validated)
                }
                scheduleWifiTriggeredCheck(isValidated = validated)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val isWifi = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (isWifi && hasInternet) {
                    _uiState.update {
                        it.copy(isWifiConnected = true, isWifiValidated = validated)
                    }
                    if (validated) {
                        scheduleWifiTriggeredCheck(isValidated = true)
                    }
                }
            }

            override fun onLost(network: Network) {
                val (connected, validated) = queryCurrentWifiStatus(appContext)
                _uiState.update {
                    it.copy(isWifiConnected = connected, isWifiValidated = validated)
                }
                if (!connected) {
                    wifiDebounceJob?.cancel()
                }
            }
        }

        try {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        } catch (t: Throwable) {
            logEvent("NETWORK_ERR", "No se pudo registrar callback Wi-Fi: ${t.message}")
        }
    }

    private fun scheduleWifiTriggeredCheck(isValidated: Boolean) {
        wifiDebounceJob?.cancel()
        wifiDebounceJob = scope.launch {
            val waitMs = if (isValidated) {
                OtaConfig.WIFI_DEBOUNCE_MS
            } else {
                OtaConfig.WIFI_UNVALIDATED_GRACE_MS
            }
            delay(waitMs)
            val (connected, _) = queryCurrentWifiStatus(appContext)
            if (!connected) return@launch
            checkForUpdatesInternal(forceManual = false, forceReinstallAll = false)
        }
    }

    fun checkNowManual() {
        if (!initialized.get()) return
        scope.launch {
            checkForUpdatesInternal(forceManual = true, forceReinstallAll = false)
        }
    }

    fun forceReinstallAll() {
        if (!initialized.get()) return
        scope.launch {
            store.clearAllFailureCounts()
            _uiState.update { it.copy(failureCounts = emptyMap()) }
            logEvent("ADMIN_FORCE", "Reinstalación forzada solicitada por PIN")
            checkForUpdatesInternal(forceManual = true, forceReinstallAll = true)
        }
    }

    fun retryVersion(packageName: String, versionCode: Long) {
        if (!initialized.get()) return
        val key = "$packageName:$versionCode"
        store.resetFailureCount(key)
        store.removeSkippedVersion(key)
        _uiState.update {
            it.copy(
                failureCounts = store.getFailureCounts(),
                skippedVersionKeys = store.getSkippedVersionKeys()
            )
        }
        logEvent("ADMIN_RETRY", "Reintento manual habilitado para $key", packageName = packageName)
        checkNowManual()
    }

    fun toggleSkipVersion(versionKey: String) {
        if (!initialized.get()) return
        val updatedSkips = store.toggleSkippedVersion(versionKey)
        val filteredQueue = _uiState.value.readyQueue.filterNot { it.entry.versionKey == versionKey }
        if (filteredQueue.size != _uiState.value.readyQueue.size) {
            store.saveRemainingQueue(filteredQueue)
        }
        _uiState.update { state ->
            state.copy(
                skippedVersionKeys = updatedSkips,
                readyQueue = filteredQueue,
                phase = if (filteredQueue.isEmpty() && state.phase == OtaPhase.READY_TO_INSTALL) {
                    OtaPhase.UP_TO_DATE
                } else {
                    state.phase
                },
                statusPillText = if (filteredQueue.isEmpty()) "Todo al día" else "Actualizaciones listas (${filteredQueue.size})"
            )
        }
        val stateLabel = if (versionKey in updatedSkips) "omitida" else "reactivada"
        logEvent("ADMIN_SKIP", "Versión $versionKey $stateLabel")
    }

    fun saveManifestUrl(rawUrl: String): Result<Unit> {
        if (!initialized.get()) return Result.failure(IllegalStateException("OTA no inicializado"))
        return try {
            store.setManifestUrlOverride(rawUrl)
            val saved = store.getManifestUrl()
            _uiState.update { it.copy(manifestUrl = saved) }
            logEvent("ADMIN_URL", "URL de manifiesto actualizada")
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun resetManifestUrl() {
        if (!initialized.get()) return
        store.resetManifestUrl()
        _uiState.update { it.copy(manifestUrl = store.getManifestUrl()) }
        logEvent("ADMIN_URL", "URL de manifiesto restaurada por defecto")
    }

    fun clearCacheAndFailures() {
        if (!initialized.get()) return
        scope.launch {
            val updatesDir = File(appContext.cacheDir, OtaConfig.UPDATES_CACHE_DIR)
            if (updatesDir.exists()) {
                updatesDir.listFiles()?.forEach { it.delete() }
            }
            store.clearAllFailureCounts()
            store.clearRemainingQueue()
            store.setPendingRetry(false)
            _uiState.update {
                it.copy(
                    readyQueue = emptyList(),
                    failureCounts = emptyMap(),
                    hasPendingRetry = false,
                    phase = OtaPhase.IDLE,
                    showStatusPill = false,
                    statusPillText = "",
                    lastErrorMessage = null
                )
            }
            logEvent("ADMIN_CLEAR", "Caché APK, cola y contadores de fallos limpiados")
        }
    }

    fun clearLogs() {
        if (!initialized.get()) return
        store.clearLogs()
        _uiState.update { it.copy(diagnosticLogs = emptyList()) }
    }

    fun clearQueue() {
        if (!initialized.get()) return
        store.clearRemainingQueue()
        _uiState.update {
            it.copy(
                readyQueue = emptyList(),
                phase = OtaPhase.IDLE,
                showStatusPill = false,
                statusPillText = ""
            )
        }
        logEvent("ADMIN_QUEUE", "Cola OTA limpiada manualmente")
    }

    fun startUserApprovedInstall(context: Context) {
        if (!initialized.get()) initialize(context)
        val ctx = context.applicationContext

        val canInstall = OtaPackageInstaller.canRequestPackageInstalls(ctx)
        _uiState.update { it.copy(canRequestPackageInstalls = canInstall) }

        if (!canInstall) {
            logEvent("PERM_REQUIRED", "Permiso de fuentes desconocidas requerido")
            try {
                ctx.startActivity(OtaPackageInstaller.buildUnknownSourcesSettingsIntent(ctx))
            } catch (t: Throwable) {
                logEvent("PERM_ERR", "No se pudo abrir ajustes: ${t.message}")
            }
            return
        }

        if (_uiState.value.readyQueue.isEmpty()) return
        if (_uiState.value.readyQueue.any { it.entry.packageName == OtaConfig.DASHBEAT_PACKAGE }) {
            OtaPackageInstaller.pauseDashBeatIfNeeded(ctx, OtaConfig.DASHBEAT_PACKAGE)
        }

        scope.launch {
            installNextQueuedApp(ctx)
        }
    }

    private suspend fun checkForUpdatesInternal(forceManual: Boolean, forceReinstallAll: Boolean) {
        if (!operationRunning.compareAndSet(false, true)) return
        try {
            val manifestUrl = store.getManifestUrl()
            if (OtaConfig.isPlaceholderManifestUrl(manifestUrl)) {
                val msg = "Configura la URL real de GitHub Releases en Ajustes > Actualizaciones (PIN 2048)"
                if (forceManual) {
                    logEvent("MANIFEST_PLACEHOLDER", msg)
                    updateTemporaryError(msg)
                }
                return
            }

            // Respect 20-minute cooldown after successful check unless pending retry or manual
            if (!forceManual && !store.hasPendingRetry()) {
                val lastSuccess = store.getLastSuccessCheckMs()
                val elapsed = System.currentTimeMillis() - lastSuccess
                if (lastSuccess > 0L && elapsed in 0 until OtaConfig.SUCCESS_CHECK_COOLDOWN_MS) {
                    return
                }
            }

            statusHideJob?.cancel()
            _uiState.update {
                it.copy(
                    phase = OtaPhase.CHECKING,
                    showStatusPill = true,
                    statusPillText = "Buscando mejoras...",
                    lastErrorMessage = null
                )
            }
            logEvent("CHECK_START", "Consultando updates.json")

            val rawJson = OtaDownloader.fetchManifest(manifestUrl).getOrElse { err ->
                store.setPendingRetry(true)
                val msg = "Sin conexión con actualizaciones: ${err.message ?: "error de red"}"
                store.setLastCheckSummary("Error al comprobar")
                logEvent("CHECK_FAIL", msg)
                _uiState.update {
                    it.copy(
                        phase = OtaPhase.ERROR,
                        showStatusPill = forceManual,
                        statusPillText = "Error de conexión",
                        lastCheckSummary = "Error al comprobar",
                        lastErrorMessage = msg,
                        hasPendingRetry = true
                    )
                }
                if (forceManual) scheduleAutoHideStatusPill()
                return
            }

            val manifest = OtaManifestParser.parse(rawJson).getOrElse { err ->
                store.setPendingRetry(true)
                val msg = "updates.json inválido: ${err.message}"
                store.setLastCheckSummary("Manifiesto inválido")
                logEvent("PARSE_FAIL", msg)
                _uiState.update {
                    it.copy(
                        phase = OtaPhase.ERROR,
                        showStatusPill = forceManual,
                        statusPillText = "Manifiesto inválido",
                        lastCheckSummary = "Manifiesto inválido",
                        lastErrorMessage = msg,
                        hasPendingRetry = true
                    )
                }
                if (forceManual) scheduleAutoHideStatusPill()
                return
            }

            lastManifestApps = manifest.apps
            val failureMap = store.getFailureCounts()
            val skippedSet = store.getSkippedVersionKeys()
            val planned = mutableListOf<QueuedOtaItem>()

            for (entry in manifest.apps) {
                val installedInfo = readInstalledPackageInfo(appContext, entry.packageName)
                val isInstalled = installedInfo != null
                val installedCode = installedInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
                val failures = failureMap[entry.versionKey] ?: 0
                val skipped = entry.versionKey in skippedSet

                val decision = OtaSecurityAndPlanner.evaluateEntry(
                    entry = entry,
                    isInstalled = isInstalled,
                    installedVersionCode = installedCode,
                    deviceSdkInt = Build.VERSION.SDK_INT,
                    failureCount = failures,
                    isUserSkipped = skipped,
                    forceInclude = forceReinstallAll
                )

                when (decision) {
                    PlanDecision.QUEUE_FRESH_INSTALL -> {
                        planned.add(QueuedOtaItem(entry, OtaInstallKind.FRESH_INSTALL, null))
                    }
                    PlanDecision.QUEUE_UPDATE -> {
                        planned.add(QueuedOtaItem(entry, OtaInstallKind.UPDATE, installedCode))
                    }
                    PlanDecision.SKIP_FAILURE_THROTTLED -> {
                        logEvent(
                            "THROTTLED",
                            "Omitida temporalmente tras $failures fallos (${entry.versionName})",
                            packageName = entry.packageName
                        )
                    }
                    PlanDecision.SKIP_LOW_SDK -> {
                        logEvent(
                            "SDK_SKIP",
                            "Requiere API ${entry.minSdk}, dispositivo en API ${Build.VERSION.SDK_INT}",
                            packageName = entry.packageName
                        )
                    }
                    PlanDecision.SKIP_USER_SKIPPED,
                    PlanDecision.SKIP_NOT_REQUIRED_MISSING,
                    PlanDecision.SKIP_UP_TO_DATE -> Unit
                }
            }

            // Always put AeroDash self-update strictly LAST
            val orderedQueue = OtaSecurityAndPlanner.orderQueueSelfLast(planned, appContext.packageName)
            val now = System.currentTimeMillis()
            store.setLastSuccessCheckMs(now)
            store.setPendingRetry(false)

            if (orderedQueue.isEmpty()) {
                store.clearRemainingQueue()
                val summary = "Todo al día (${manifest.apps.size} apps verificadas)"
                store.setLastCheckSummary(summary)
                logEvent("UP_TO_DATE", summary)
                _uiState.update {
                    it.copy(
                        phase = OtaPhase.UP_TO_DATE,
                        showStatusPill = true,
                        statusPillText = "Todo al día",
                        readyQueue = emptyList(),
                        lastCheckTimestampMs = now,
                        lastCheckSummary = summary,
                        hasPendingRetry = false
                    )
                }
                scheduleAutoHideStatusPill()
                return
            }

            // Download ALL queued APKs silently before asking user to tap once
            val downloadedQueue = mutableListOf<QueuedOtaItem>()
            val total = orderedQueue.size
            for ((idx, item) in orderedQueue.withIndex()) {
                val displayIdx = idx + 1
                val availableBytes = getAvailableCacheBytes(appContext.cacheDir)
                if (!OtaSecurityAndPlanner.hasEnoughStorage(availableBytes, item.entry.apkSizeBytes)) {
                    val mbAvail = availableBytes / (1024L * 1024L)
                    val msg = "Espacio insuficiente para ${item.entry.displayName} ($mbAvail MB libres; se requiere APK + 250 MB)"
                    logEvent("LOW_STORAGE", msg, packageName = item.entry.packageName)
                    store.setPendingRetry(true)
                    continue
                }

                _uiState.update {
                    it.copy(
                        phase = OtaPhase.DOWNLOADING,
                        showStatusPill = true,
                        currentAppName = item.entry.displayName,
                        currentIndex = displayIdx,
                        totalCount = total,
                        currentPercent = 0,
                        statusPillText = "Descargando $displayIdx/$total (0%)..."
                    )
                }

                val dlResult = OtaDownloader.downloadAndVerifyApk(
                    entry = item.entry,
                    cacheDir = appContext.cacheDir
                ) { pct ->
                    _uiState.update { state ->
                        if (state.phase == OtaPhase.DOWNLOADING) {
                            state.copy(
                                currentPercent = pct,
                                statusPillText = "Descargando $displayIdx/$total ($pct%)..."
                            )
                        } else {
                            state
                        }
                    }
                }

                dlResult.onSuccess { apkFile ->
                    logEvent(
                        "DOWNLOAD_OK",
                        "Verificado SHA-256: ${item.entry.displayName} ${item.entry.versionName}",
                        packageName = item.entry.packageName
                    )
                    downloadedQueue.add(
                        item.copy(
                            localApkPath = apkFile.absolutePath,
                            isDownloaded = true
                        )
                    )
                }.onFailure { err ->
                    val fails = store.incrementFailureCount(item.entry.versionKey)
                    store.setPendingRetry(true)
                    logEvent(
                        "DOWNLOAD_FAIL",
                        "Fallo $fails/${OtaConfig.MAX_CONSECUTIVE_FAILURES} en ${item.entry.displayName}: ${err.message}",
                        packageName = item.entry.packageName
                    )
                }
            }

            // Re-enforce self-last ordering on final downloaded list
            val finalQueue = OtaSecurityAndPlanner.orderQueueSelfLast(downloadedQueue, appContext.packageName)
            store.saveRemainingQueue(finalQueue)

            val isOwner = OtaPackageInstaller.isDeviceOwner(appContext)
            if (finalQueue.isEmpty()) {
                val summary = "No se pudieron preparar las descargas"
                store.setLastCheckSummary(summary)
                _uiState.update {
                    it.copy(
                        phase = OtaPhase.ERROR,
                        showStatusPill = true,
                        statusPillText = "Error de descarga",
                        lastCheckSummary = summary,
                        failureCounts = store.getFailureCounts(),
                        lastCheckTimestampMs = now,
                        hasPendingRetry = true
                    )
                }
                scheduleAutoHideStatusPill()
                return
            }

            val summary = "${finalQueue.size} actualizaciones listas"
            store.setLastCheckSummary(summary)
            _uiState.update {
                it.copy(
                    phase = if (isOwner) OtaPhase.INSTALLING else OtaPhase.READY_TO_INSTALL,
                    showStatusPill = true,
                    statusPillText = if (isOwner) {
                        "Instalando ${finalQueue.size} mejoras..."
                    } else {
                        "Actualizaciones listas (${finalQueue.size})"
                    },
                    readyQueue = finalQueue,
                    isDeviceOwner = isOwner,
                    lastCheckTimestampMs = now,
                    lastCheckSummary = summary,
                    failureCounts = store.getFailureCounts(),
                    hasPendingRetry = false
                )
            }

            if (isOwner) {
                logEvent("DEVICE_OWNER_INSTALL", "Instalación silenciosa iniciada (${finalQueue.size} apps)")
                installNextQueuedApp(appContext)
            }
        } finally {
            operationRunning.set(false)
        }
    }

    private fun installNextQueuedApp(context: Context) {
        val currentQueue = store.loadRemainingQueue()
        if (currentQueue.isEmpty()) {
            _uiState.update {
                it.copy(
                    phase = OtaPhase.UP_TO_DATE,
                    showStatusPill = true,
                    statusPillText = "Todo al día",
                    readyQueue = emptyList(),
                    activeInstallingPackage = null
                )
            }
            scheduleAutoHideStatusPill()
            return
        }

        val ordered = OtaSecurityAndPlanner.orderQueueSelfLast(currentQueue, context.packageName)
        val nextItem = ordered.first()
        val apkPath = nextItem.localApkPath
        val apkFile = if (!apkPath.isNullOrBlank()) File(apkPath) else {
            runCatching { OtaSecurityAndPlanner.resolveSafeApkFile(context.cacheDir, nextItem.entry.packageName) }.getOrNull()
        }

        if (apkFile == null || !apkFile.exists()) {
            val fails = store.incrementFailureCount(nextItem.entry.versionKey)
            logEvent(
                "APK_MISSING",
                "Archivo APK no encontrado (${nextItem.entry.displayName}), fallo $fails",
                packageName = nextItem.entry.packageName
            )
            val remaining = ordered.drop(1)
            store.saveRemainingQueue(remaining)
            _uiState.update { it.copy(readyQueue = remaining, failureCounts = store.getFailureCounts()) }
            installNextQueuedApp(context)
            return
        }

        // Pause DashBeat music right before installing DashBeat
        OtaPackageInstaller.pauseDashBeatIfNeeded(context, nextItem.entry.packageName)

        // Persist exact queue before commit so MY_PACKAGE_REPLACED resumes cleanly
        store.saveRemainingQueue(ordered)

        _uiState.update {
            it.copy(
                phase = OtaPhase.INSTALLING,
                showStatusPill = true,
                activeInstallingPackage = nextItem.entry.packageName,
                currentAppName = nextItem.entry.displayName,
                readyQueue = ordered,
                statusPillText = "Instalando ${nextItem.entry.displayName}..."
            )
        }

        val commitResult = OtaPackageInstaller.installApkWithSession(context, nextItem, apkFile)
        commitResult.onFailure { err ->
            val fails = store.incrementFailureCount(nextItem.entry.versionKey)
            logEvent(
                "INSTALL_COMMIT_ERR",
                "Error iniciando sesión ${nextItem.entry.displayName}: ${err.message}",
                packageName = nextItem.entry.packageName,
                code = "SESSION_EXCEPTION"
            )
            if (fails >= OtaConfig.MAX_CONSECUTIVE_FAILURES) {
                apkFile.delete()
            }
            val remaining = ordered.drop(1)
            store.saveRemainingQueue(remaining)
            _uiState.update {
                it.copy(
                    readyQueue = remaining,
                    activeInstallingPackage = null,
                    failureCounts = store.getFailureCounts(),
                    lastErrorMessage = err.message
                )
            }
            installNextQueuedApp(context)
        }
    }

    fun handleInstallResult(
        context: Context,
        status: Int,
        statusMessage: String?,
        targetPackage: String?,
        versionCode: Long,
        displayName: String,
        confirmationIntent: Intent?
    ) {
        val codeName = OtaPackageInstaller.statusCodeName(status)

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            if (confirmationIntent != null) {
                try {
                    confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(confirmationIntent)
                } catch (t: Throwable) {
                    logEvent(
                        "CONFIRM_LAUNCH_ERR",
                        "No se pudo abrir confirmación del sistema para $displayName: ${t.message}",
                        packageName = targetPackage,
                        code = codeName
                    )
                }
            }
            return
        }

        if (status == PackageInstaller.STATUS_SUCCESS) {
            logEvent(
                "INSTALL_SUCCESS",
                "$displayName actualizado correctamente",
                packageName = targetPackage,
                code = codeName
            )
            if (!targetPackage.isNullOrBlank()) {
                deleteCachedApk(context, targetPackage)
                store.resetFailureCountsForPackage(targetPackage)
            }
            val remaining = store.loadRemainingQueue().filterNot {
                it.entry.packageName == targetPackage && (versionCode <= 0L || it.entry.versionCode == versionCode)
            }
            store.saveRemainingQueue(remaining)
            _uiState.update {
                it.copy(
                    readyQueue = remaining,
                    activeInstallingPackage = null,
                    failureCounts = store.getFailureCounts()
                )
            }
            if (remaining.isNotEmpty() && targetPackage != context.packageName) {
                scope.launch {
                    delay(400L)
                    installNextQueuedApp(context)
                }
            } else if (remaining.isEmpty()) {
                _uiState.update {
                    it.copy(
                        phase = OtaPhase.UP_TO_DATE,
                        showStatusPill = true,
                        statusPillText = "Todo al día",
                        lastCheckSummary = "Actualizaciones completadas"
                    )
                }
                store.setLastCheckSummary("Actualizaciones completadas")
                scheduleAutoHideStatusPill()
            }
            return
        }

        // Handle failure codes
        val versionKey = if (!targetPackage.isNullOrBlank() && versionCode > 0L) {
            "$targetPackage:$versionCode"
        } else null
        val fails = if (versionKey != null) store.incrementFailureCount(versionKey) else 0
        val detail = statusMessage?.takeIf { it.isNotBlank() } ?: codeName
        logEvent(
            "INSTALL_FAILURE",
            "Fallo en $displayName ($fails/${OtaConfig.MAX_CONSECUTIVE_FAILURES}): $detail",
            packageName = targetPackage,
            code = codeName
        )

        if (!targetPackage.isNullOrBlank() && fails >= OtaConfig.MAX_CONSECUTIVE_FAILURES) {
            deleteCachedApk(context, targetPackage)
        }

        val remaining = store.loadRemainingQueue().filterNot {
            it.entry.packageName == targetPackage && (versionCode <= 0L || it.entry.versionCode == versionCode)
        }
        store.saveRemainingQueue(remaining)
        _uiState.update {
            it.copy(
                readyQueue = remaining,
                activeInstallingPackage = null,
                failureCounts = store.getFailureCounts(),
                lastErrorMessage = "$displayName: $codeName"
            )
        }

        if (remaining.isNotEmpty()) {
            scope.launch {
                delay(400L)
                installNextQueuedApp(context)
            }
        } else {
            _uiState.update {
                it.copy(
                    phase = OtaPhase.ERROR,
                    showStatusPill = true,
                    statusPillText = "Error al instalar"
                )
            }
            scheduleAutoHideStatusPill()
        }
    }

    fun onPackageReplaced(context: Context, packageName: String, isSelf: Boolean) {
        deleteCachedApk(context, packageName)
        store.resetFailureCountsForPackage(packageName)
        val remaining = store.loadRemainingQueue().filterNot { it.entry.packageName == packageName }
        store.saveRemainingQueue(remaining)

        val event = if (isSelf) "SELF_REPLACED" else "PKG_REPLACED"
        logEvent(event, "Paquete actualizado: $packageName (${remaining.size} restantes)", packageName = packageName)

        _uiState.update {
            it.copy(
                readyQueue = remaining,
                failureCounts = store.getFailureCounts(),
                activeInstallingPackage = if (it.activeInstallingPackage == packageName) null else it.activeInstallingPackage
            )
        }

        if (isSelf && remaining.isNotEmpty()) {
            val isOwner = OtaPackageInstaller.isDeviceOwner(context)
            _uiState.update {
                it.copy(
                    phase = if (isOwner) OtaPhase.INSTALLING else OtaPhase.READY_TO_INSTALL,
                    showStatusPill = true,
                    statusPillText = if (isOwner) {
                        "Reanudando (${remaining.size})..."
                    } else {
                        "Actualizaciones listas (${remaining.size})"
                    }
                )
            }
            if (isOwner) {
                scope.launch {
                    delay(1_200L)
                    installNextQueuedApp(context)
                }
            }
        }
    }

    private fun sanitizePersistedQueue(items: List<QueuedOtaItem>): List<QueuedOtaItem> {
        val kept = mutableListOf<QueuedOtaItem>()
        for (item in items) {
            val installedInfo = readInstalledPackageInfo(appContext, item.entry.packageName)
            val installedCode = installedInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
            if (installedCode != null && installedCode >= item.entry.versionCode) {
                deleteCachedApk(appContext, item.entry.packageName)
                continue
            }
            val apkFile = item.localApkPath?.let { File(it) }
            if (item.isDownloaded && (apkFile == null || !apkFile.exists())) {
                continue
            }
            kept.add(item)
        }
        return OtaSecurityAndPlanner.orderQueueSelfLast(kept, appContext.packageName)
    }

    private fun deleteCachedApk(context: Context, packageName: String) {
        try {
            OtaSecurityAndPlanner.resolveSafeApkFile(context.cacheDir, packageName).delete()
            OtaSecurityAndPlanner.resolveSafeApkFile(context.cacheDir, packageName, ".part").delete()
        } catch (_: Throwable) {
        }
    }

    private fun updateTemporaryError(message: String) {
        _uiState.update {
            it.copy(
                phase = OtaPhase.ERROR,
                showStatusPill = true,
                statusPillText = "Configuración pendiente",
                lastErrorMessage = message
            )
        }
        scheduleAutoHideStatusPill()
    }

    private fun scheduleAutoHideStatusPill() {
        statusHideJob?.cancel()
        statusHideJob = scope.launch {
            delay(5_500L)
            _uiState.update { state ->
                if (state.phase == OtaPhase.UP_TO_DATE || state.phase == OtaPhase.ERROR) {
                    state.copy(showStatusPill = false)
                } else {
                    state
                }
            }
        }
    }

    private fun logEvent(
        eventType: String,
        message: String,
        packageName: String? = null,
        code: String? = null
    ) {
        if (!initialized.get()) return
        val updatedLogs = store.appendLog(
            eventType = eventType,
            message = message,
            packageName = packageName,
            code = code
        )
        _uiState.update { it.copy(diagnosticLogs = updatedLogs) }
    }

    private fun getAvailableCacheBytes(cacheDir: File): Long {
        return try {
            val stat = StatFs(cacheDir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    }

    private fun queryCurrentWifiStatus(context: Context): Pair<Boolean, Boolean> {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false to false
            val active = cm.activeNetwork ?: return false to false
            val caps = cm.getNetworkCapabilities(active) ?: return false to false
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val validated = isWifi && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            isWifi to validated
        } catch (_: Throwable) {
            false to false
        }
    }

    private fun readInstalledPackageInfo(context: Context, packageName: String) = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
    } catch (_: Throwable) {
        null
    }
}
