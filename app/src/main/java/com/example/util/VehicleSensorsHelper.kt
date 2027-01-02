package com.example.util

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.example.model.VehicleAttitude
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Multi-sensor vehicle attitude estimator for Android 10 car head units.
 *
 * Why previous version failed on some Chinese head units:
 * 1. Some units advertise a stub TYPE_GRAVITY returning (0,0,0) or zero samples, which prevented
 *    TYPE_ACCELEROMETER from ever being registered.
 * 2. TYPE_LINEAR_ACCELERATION is frequently absent on head-unit IMUs.
 * 3. Tight +-28 deg clamping before calibration froze upright/angled consoles at +/-28 deg.
 *
 * This implementation registers ROTATION_VECTOR / GAME_ROTATION_VECTOR, GRAVITY, ACCELEROMETER,
 * and LINEAR_ACCELERATION simultaneously, validates non-zero norms, derives gravity + high-pass
 * linear acceleration from raw ACCELEROMETER whenever virtual sensors are missing/dead, snaps
 * immediately on the first valid reading, and supports persistent CAL 0 deg zeroing.
 */
class VehicleSensorsHelper(context: Context) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val accelerometerSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: sensorManager?.getSensorList(Sensor.TYPE_ACCELEROMETER)?.firstOrNull()

    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)

    private val rotationSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val linearAccelSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)

    private val lightSensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val hasAnyMotionSensor =
        accelerometerSensor != null || gravitySensor != null || rotationSensor != null

    private val _attitude = MutableStateFlow(
        VehicleAttitude(
            hasMotionSensors = hasAnyMotionSensor,
            hasLiveSamples = false,
            sensorSourceLabel = if (hasAnyMotionSensor) "INITIALIZING" else "NO IMU",
            hasLightSensor = lightSensor != null
        )
    )
    val attitude: StateFlow<VehicleAttitude> = _attitude.asStateFlow()

    private var rawPitchDeg = 0f
    private var rawRollDeg = 0f
    private var filteredPitchDeg = 0f
    private var filteredRollDeg = 0f
    private var filteredLonAccel = 0f
    private var filteredLatAccel = 0f

    // Low-pass gravity estimate extracted from raw TYPE_ACCELEROMETER
    private var hasGravityEstimate = false
    private val accelGravity = FloatArray(3)
    private val rotMatrix = FloatArray(9)

    private var hasSampledMotion = false
    private var lastRotationSampleMs = 0L
    private var lastGravitySampleMs = 0L
    private var lastLinearAccelSampleMs = 0L
    private var activeSourceLabel = if (hasAnyMotionSensor) "INITIALIZING" else "NO IMU"

    private var pitchOffsetDeg = 0f
    private var rollOffsetDeg = 0f
    private var hasUserCalibration = false
    private var isRegistered = false

    fun setCalibrationOffsets(pitchOffset: Float, rollOffset: Float) {
        pitchOffsetDeg = pitchOffset
        rollOffsetDeg = rollOffset
        hasUserCalibration = (abs(pitchOffset) > 0.01f || abs(rollOffset) > 0.01f)
        publishAttitude()
    }

    fun captureCurrentAsZeroCalibration(): Pair<Float, Float> {
        pitchOffsetDeg = rawPitchDeg
        rollOffsetDeg = rawRollDeg
        filteredPitchDeg = rawPitchDeg
        filteredRollDeg = rawRollDeg
        hasUserCalibration = true
        publishAttitude()
        return pitchOffsetDeg to rollOffsetDeg
    }

    fun start() {
        if (isRegistered || sensorManager == null) return
        try {
            accelerometerSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            gravitySensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            rotationSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            linearAccelSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
            lightSensor?.let {
                sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
            isRegistered = true
        } catch (_: Throwable) {}
    }

    fun stop() {
        if (!isRegistered || sensorManager == null) return
        try {
            sensorManager.unregisterListener(this)
        } catch (_: Throwable) {}
        isRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        try {
            val nowMs = SystemClock.elapsedRealtime()
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                    if (event.values.size < 3) return
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    // Row 2 of row-major R gives world +Z ("up") expressed in device axes
                    val gx = rotMatrix[6]
                    val gy = rotMatrix[7]
                    val gz = rotMatrix[8]
                    val norm = sqrt(gx * gx + gy * gy + gz * gz)
                    if (!norm.isFinite() || norm < 0.5f) return

                    lastRotationSampleMs = nowMs
                    activeSourceLabel = "ROT+IMU"
                    updateAttitudeFromGravityVector(gx / norm, gy / norm, gz / norm)
                }

            Sensor.TYPE_GRAVITY -> {
                if (event.values.size < 3) return
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                val norm = sqrt(gx * gx + gy * gy + gz * gz)
                if (norm < 2.0f) return // Guard against dead stub gravity sensors outputting (0,0,0)

                lastGravitySampleMs = nowMs
                if (nowMs - lastRotationSampleMs > 400L) {
                    activeSourceLabel = "GRAVITY"
                    updateAttitudeFromGravityVector(gx / norm, gy / norm, gz / norm)
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 3) return
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val rawNorm = sqrt(ax * ax + ay * ay + az * az)
                if (rawNorm < 2.0f) return

                if (!hasGravityEstimate) {
                    accelGravity[0] = ax
                    accelGravity[1] = ay
                    accelGravity[2] = az
                    hasGravityEstimate = true
                } else {
                    val lowPassAlpha = 0.14f
                    accelGravity[0] += lowPassAlpha * (ax - accelGravity[0])
                    accelGravity[1] += lowPassAlpha * (ay - accelGravity[1])
                    accelGravity[2] += lowPassAlpha * (az - accelGravity[2])
                }

                // Derive linear acceleration fallback if TYPE_LINEAR_ACCELERATION is unavailable or silent
                if (nowMs - lastLinearAccelSampleMs > 400L) {
                    val linX = (ax - accelGravity[0]).coerceIn(-15f, 15f)
                    val linZ = (az - accelGravity[2]).coerceIn(-15f, 15f)
                    filteredLatAccel += 0.24f * (linX - filteredLatAccel)
                    filteredLonAccel += 0.24f * (linZ - filteredLonAccel)
                }

                val rotRecent = (nowMs - lastRotationSampleMs) <= 400L
                val gravRecent = (nowMs - lastGravitySampleMs) <= 400L
                if (!rotRecent && !gravRecent) {
                    val gNorm = sqrt(
                        accelGravity[0] * accelGravity[0] +
                            accelGravity[1] * accelGravity[1] +
                            accelGravity[2] * accelGravity[2]
                    )
                    if (gNorm >= 2.0f) {
                        activeSourceLabel = "ACCEL 3-AXIS"
                        updateAttitudeFromGravityVector(
                            accelGravity[0] / gNorm,
                            accelGravity[1] / gNorm,
                            accelGravity[2] / gNorm
                        )
                    }
                } else {
                    publishAttitude()
                }
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                if (event.values.size < 3) return
                lastLinearAccelSampleMs = nowMs
                val rawLat = event.values[0]
                val rawLon = event.values[2]
                filteredLatAccel += 0.26f * (rawLat - filteredLatAccel)
                filteredLonAccel += 0.26f * (rawLon - filteredLonAccel)
                publishAttitude()
            }

                Sensor.TYPE_LIGHT -> {
                    val lux = event.values.firstOrNull()?.takeIf { it.isFinite() }?.coerceAtLeast(0f)
                    _attitude.value = _attitude.value.copy(ambientLux = lux)
                }
            }
        } catch (_: Throwable) {
            // Protect against OEM head-unit HAL malformed sensor frames
        }
    }

    private fun updateAttitudeFromGravityVector(nx: Float, ny: Float, nz: Float) {
        // Upright landscape dash mount: X = across cabin, Y = vertical roof, Z = toward driver.
        // If IMU is flat/horizontal inside head-unit chassis, initial mount bias can exceed 45 deg;
        // auto-zero once on first valid sample when no prior calibration exists so HUD never freezes at clip limit.
        val pitchRad = atan2(nz.toDouble(), sqrt((nx * nx + ny * ny).toDouble()))
        val rollRad = atan2(nx.toDouble(), sqrt((ny * ny + nz * nz).toDouble()))
        rawPitchDeg = Math.toDegrees(pitchRad).toFloat()
        rawRollDeg = Math.toDegrees(rollRad).toFloat()

        if (!hasSampledMotion) {
            hasSampledMotion = true
            filteredPitchDeg = rawPitchDeg
            filteredRollDeg = rawRollDeg
            if (!hasUserCalibration && abs(rawPitchDeg) > 45f) {
                pitchOffsetDeg = rawPitchDeg
                rollOffsetDeg = rawRollDeg
            }
        } else {
            val alpha = 0.24f
            filteredPitchDeg += alpha * (rawPitchDeg - filteredPitchDeg)
            filteredRollDeg += alpha * (rawRollDeg - filteredRollDeg)
        }
        publishAttitude()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun publishAttitude() {
        val calPitch = (filteredPitchDeg - pitchOffsetDeg).coerceIn(-65f, 65f)
        val calRoll = (filteredRollDeg - rollOffsetDeg).coerceIn(-65f, 65f)
        _attitude.value = _attitude.value.copy(
            pitchDegrees = calPitch,
            rollDegrees = calRoll,
            longitudinalAccelMps2 = filteredLonAccel.coerceIn(-14f, 14f),
            lateralAccelMps2 = filteredLatAccel.coerceIn(-14f, 14f),
            rawPitchDegrees = rawPitchDeg,
            rawRollDegrees = rawRollDeg,
            hasMotionSensors = hasAnyMotionSensor || hasSampledMotion,
            hasLiveSamples = hasSampledMotion,
            sensorSourceLabel = activeSourceLabel
        )
    }
}
