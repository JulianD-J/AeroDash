package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.model.GpsStats
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LocationManagerHelper(private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val locationManager: LocationManager? =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _currentSpeedMps = MutableStateFlow(0f)
    val currentSpeedMps: StateFlow<Float> = _currentSpeedMps.asStateFlow()

    private val _gpsStats = MutableStateFlow(GpsStats())
    val gpsStats: StateFlow<GpsStats> = _gpsStats.asStateFlow()

    private val _isTunnelDetected = MutableStateFlow(false)
    val isTunnelDetected: StateFlow<Boolean> = _isTunnelDetected.asStateFlow()

    private var locationCallback: LocationCallback? = null
    private var legacyLocationListener: LocationListener? = null
    private var gnssCallback: GnssStatus.Callback? = null
    private var watchdogJob: Job? = null

    private var lastFixTimestampMs = 0L
    private var lastGnssTimestampMs = 0L
    private var lastValidSpeedKmh = 0f
    private var smoothedSpeedMps = 0f
    private var latestGnssSatCount = -1
    private var latestGnssUsedInFix = -1
    private var latestGnssAvgSnr = -1f

    @Volatile
    var isSmoothingEnabled: Boolean = true

    private var onUpdateCallback: ((speedMps: Float, isTunnel: Boolean) -> Unit)? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    @SuppressLint("MissingPermission")
    fun startLocationUpdates(onSpeedUpdate: (speedMps: Float, isTunnel: Boolean) -> Unit) {
        onUpdateCallback = onSpeedUpdate
        stopLocationUpdates()

        try {
            val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 500L)
                .setMinUpdateIntervalMillis(250L)
                .setWaitForAccurateLocation(false)
                .build()

            val cb = object : LocationCallback() {
                override fun onLocationResult(locationResult: LocationResult) {
                    try {
                        val location = locationResult.lastLocation ?: return
                        processLocationUpdate(location)
                    } catch (t: Throwable) {
                        Log.w("LocationHelper", "Guarded location result fault: ${t.message}")
                    }
                }
            }
            locationCallback = cb

            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                cb,
                Looper.getMainLooper()
            )

            setupGnssAndSatelliteMonitoring()
            startSignalWatchdog()

        } catch (e: SecurityException) {
            Log.e("LocationHelper", "Location permission missing: ${e.message}")
            markSignalLost(wasMovingFast = false)
        } catch (e: Throwable) {
            Log.e("LocationHelper", "Error starting location updates: ${e.message}")
        }
    }

    private fun processLocationUpdate(location: Location) {
        val now = System.currentTimeMillis()
        lastFixTimestampMs = now

        val rawSpeedCandidate = if (location.hasSpeed()) location.speed else 0f
        val rawSpeedMps = if (rawSpeedCandidate.isFinite()) rawSpeedCandidate.coerceIn(0f, 120f) else 0f
        val effectiveSpeedMps = if (isSmoothingEnabled) {
            if (rawSpeedMps < 0.35f) {
                smoothedSpeedMps = 0f
            } else {
                val alpha = 0.42f
                smoothedSpeedMps = if (smoothedSpeedMps <= 0.1f || !smoothedSpeedMps.isFinite()) {
                    rawSpeedMps
                } else {
                    smoothedSpeedMps + alpha * (rawSpeedMps - smoothedSpeedMps)
                }
            }
            smoothedSpeedMps
        } else {
            smoothedSpeedMps = rawSpeedMps
            rawSpeedMps
        }

        val speedKmh = (effectiveSpeedMps * 3.6f).let { if (it.isFinite()) it else 0f }
        lastValidSpeedKmh = speedKmh
        _currentSpeedMps.value = effectiveSpeedMps

        var satCount = if (latestGnssSatCount >= 0) latestGnssSatCount else 0
        var usedCount = if (latestGnssUsedInFix >= 0) latestGnssUsedInFix else 0
        var snr = if (latestGnssAvgSnr >= 0f) latestGnssAvgSnr else 0f

        if (latestGnssSatCount < 0) {
            val extras = location.extras
            if (extras != null) {
                if (extras.containsKey("satellites")) {
                    satCount = extras.getInt("satellites", 0)
                    usedCount = satCount
                }
                if (extras.containsKey("snr")) {
                    snr = extras.getFloat("snr", 0f)
                }
            }
        }

        val hasGnssData = latestGnssSatCount >= 0 || (location.extras?.containsKey("satellites") == true)
        val lowSatellites = hasGnssData && (satCount < 4 || usedCount < 4 || snr < 4f)
        val isTunnel = lowSatellites && (speedKmh > 10f)

        _isTunnelDetected.value = isTunnel
        _gpsStats.value = GpsStats(
            satellitesCount = satCount,
            satellitesUsedInFix = usedCount,
            snrAverage = snr,
            isLocked = true,
            isSignalLost = false,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            bearingDegrees = if (location.hasBearing()) location.bearing else null,
            latitude = location.latitude,
            longitude = location.longitude,
            lastFixTimestampMs = now
        )

        onUpdateCallback?.invoke(effectiveSpeedMps, isTunnel)
    }

    @SuppressLint("MissingPermission")
    private fun setupGnssAndSatelliteMonitoring() {
        val lm = locationManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val gcb = object : GnssStatus.Callback() {
                    override fun onSatelliteStatusChanged(status: GnssStatus) {
                        try {
                            lastGnssTimestampMs = System.currentTimeMillis()
                            val totalCount = status.satelliteCount
                            var usedCount = 0
                            var snrSum = 0f
                            var snrPositiveCount = 0

                            for (i in 0 until totalCount) {
                                if (status.usedInFix(i)) {
                                    usedCount++
                                }
                                val cn0 = status.getCn0DbHz(i)
                                if (cn0.isFinite() && cn0 > 0f) {
                                    snrSum += cn0
                                    snrPositiveCount++
                                }
                            }

                            val avgSnr = if (snrPositiveCount > 0) snrSum / snrPositiveCount else 0f
                            latestGnssSatCount = totalCount
                            latestGnssUsedInFix = usedCount
                            latestGnssAvgSnr = avgSnr

                            val speedKmh = _currentSpeedMps.value * 3.6f
                            val isTunnel = (usedCount < 4 || avgSnr < 4f) && (speedKmh > 10f || lastValidSpeedKmh > 40f)

                            _isTunnelDetected.value = isTunnel
                            _gpsStats.value = _gpsStats.value.copy(
                                satellitesCount = totalCount,
                                satellitesUsedInFix = usedCount,
                                snrAverage = avgSnr
                            )

                            onUpdateCallback?.invoke(_currentSpeedMps.value, isTunnel)
                        } catch (_: Throwable) {}
                    }

                    override fun onStopped() {
                        latestGnssSatCount = 0
                        latestGnssUsedInFix = 0
                        latestGnssAvgSnr = 0f
                    }
                }
                gnssCallback = gcb
                lm.registerGnssStatusCallback(gcb, Handler(Looper.getMainLooper()))
            }
        } catch (e: Throwable) {
            Log.w("LocationHelper", "GnssStatus registration failed on head unit: ${e.message}")
        }

        try {
            val lcb = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    try {
                        if (System.currentTimeMillis() - lastFixTimestampMs > 1200L) {
                            processLocationUpdate(location)
                        }
                    } catch (_: Throwable) {}
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                    extras?.let {
                        val satCount = it.getInt("satellites", -1)
                        if (satCount >= 0 && latestGnssSatCount < 0) {
                            latestGnssSatCount = satCount
                            latestGnssUsedInFix = satCount
                        }
                    }
                }

                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {
                    markSignalLost(wasMovingFast = lastValidSpeedKmh > 40f)
                }
            }
            legacyLocationListener = lcb
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                500L,
                0f,
                lcb
            )
        } catch (_: Throwable) {
        }
    }

    private fun startSignalWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(500L)
                val now = System.currentTimeMillis()
                val timeSinceLastFix = if (lastFixTimestampMs > 0L) now - lastFixTimestampMs else Long.MAX_VALUE

                if (lastFixTimestampMs > 0L && timeSinceLastFix > 2500L) {
                    val wasMovingFast = lastValidSpeedKmh > 40f
                    markSignalLost(wasMovingFast = wasMovingFast)
                }
            }
        }
    }

    private fun markSignalLost(wasMovingFast: Boolean) {
        smoothedSpeedMps = 0f
        _currentSpeedMps.value = 0f
        val isTunnel = wasMovingFast
        _isTunnelDetected.value = isTunnel

        _gpsStats.value = _gpsStats.value.copy(
            satellitesCount = 0,
            satellitesUsedInFix = 0,
            snrAverage = 0f,
            isLocked = false,
            isSignalLost = true,
            accuracyMeters = null,
            altitudeMeters = null,
            bearingDegrees = null,
            lastFixTimestampMs = lastFixTimestampMs
        )

        onUpdateCallback?.invoke(0f, isTunnel)
    }

    fun stopLocationUpdates() {
        watchdogJob?.cancel()
        watchdogJob = null
        locationCallback?.let {
            try {
                fusedLocationClient.removeLocationUpdates(it)
            } catch (_: Throwable) {}
        }
        legacyLocationListener?.let {
            try {
                locationManager?.removeUpdates(it)
            } catch (_: Throwable) {}
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            gnssCallback?.let {
                try {
                    locationManager?.unregisterGnssStatusCallback(it)
                } catch (_: Throwable) {}
            }
        }
        locationCallback = null
        legacyLocationListener = null
        gnssCallback = null
    }
}
