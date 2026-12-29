package com.example.util

import com.example.model.SolarSchedule
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure astronomical NOAA solar sunrise/sunset calculator + adaptive cabin brightness curve.
 * Falls back cleanly to 6:00 AM / 6:00 PM local time when GPS latitude/longitude is not yet locked.
 */
object SolarTimeHelper {

    fun calculateSolarSchedule(
        calendar: Calendar = Calendar.getInstance(),
        latitude: Double? = null,
        longitude: Double? = null,
        isTunnelDetected: Boolean = false,
        ambientLux: Float? = null
    ): SolarSchedule {
        val nowMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60.0 +
            calendar.get(Calendar.MINUTE) +
            calendar.get(Calendar.SECOND) / 60.0

        val hasCoords = latitude != null && longitude != null &&
            latitude in -89.0..89.0 && longitude in -180.0..180.0

        val (sunriseMin, sunsetMin) = if (hasCoords) {
            computeSunriseSunsetMinutes(
                calendar = calendar,
                latitude = latitude!!,
                longitude = longitude!!
            ) ?: (360.0 to 1080.0)
        } else {
            360.0 to 1080.0 // 6:00 AM to 6:00 PM default before first GPS fix
        }

        val isSolarNight = nowMinutes < sunriseMin || nowMinutes >= sunsetMin
        val recommendedBrightness = computeRecommendedBrightness(
            nowMinutes = nowMinutes,
            sunriseMin = sunriseMin,
            sunsetMin = sunsetMin,
            isTunnelDetected = isTunnelDetected,
            ambientLux = ambientLux
        )

        return SolarSchedule(
            sunriseTimeFormatted = formatMinutesAs12h(sunriseMin),
            sunsetTimeFormatted = formatMinutesAs12h(sunsetMin),
            isSolarNight = isSolarNight,
            recommendedBrightness = recommendedBrightness,
            usedGpsCoordinates = hasCoords
        )
    }

    internal fun computeRecommendedBrightness(
        nowMinutes: Double,
        sunriseMin: Double,
        sunsetMin: Double,
        isTunnelDetected: Boolean,
        ambientLux: Float?
    ): Float {
        if (isTunnelDetected) return 0.52f

        // If head-unit hardware actually provides a working light sensor, map lux safely (>= 0.50f)
        if (ambientLux != null && ambientLux >= 0f) {
            return when {
                ambientLux < 15f -> 0.50f
                ambientLux < 120f -> 0.64f
                ambientLux < 800f -> 0.80f
                else -> 0.98f
            }
        }

        val duskStart = sunsetMin - 35.0
        val dawnEnd = sunriseMin + 35.0

        return when {
            nowMinutes < sunriseMin - 20.0 || nowMinutes >= sunsetMin + 20.0 -> 0.52f
            nowMinutes in (sunriseMin - 20.0)..dawnEnd -> {
                val t = ((nowMinutes - (sunriseMin - 20.0)) / 55.0).toFloat().coerceIn(0f, 1f)
                (0.52f + t * 0.40f).coerceIn(0.50f, 1.0f)
            }
            nowMinutes in duskStart..(sunsetMin + 20.0) -> {
                val t = ((nowMinutes - duskStart) / 55.0).toFloat().coerceIn(0f, 1f)
                (0.92f - t * 0.40f).coerceIn(0.50f, 1.0f)
            }
            else -> 0.92f
        }
    }

    /**
     * Standard NOAA Sunrise/Sunset algorithm returning minutes from local midnight [0..1440].
     */
    internal fun computeSunriseSunsetMinutes(
        calendar: Calendar,
        latitude: Double,
        longitude: Double
    ): Pair<Double, Double>? {
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR).toDouble()
        val tzOffsetHours = (calendar.timeZone.getOffset(calendar.timeInMillis)) / 3_600_000.0

        val sunrise = calcEventLocalMinutes(dayOfYear, latitude, longitude, tzOffsetHours, isSunrise = true)
        val sunset = calcEventLocalMinutes(dayOfYear, latitude, longitude, tzOffsetHours, isSunrise = false)
        return if (sunrise != null && sunset != null) sunrise to sunset else null
    }

    private fun calcEventLocalMinutes(
        dayOfYear: Double,
        latitude: Double,
        longitude: Double,
        tzOffsetHours: Double,
        isSunrise: Boolean
    ): Double? {
        val zenith = 90.833
        val lngHour = longitude / 15.0
        val t = dayOfYear + ((if (isSunrise) 6.0 else 18.0) - lngHour) / 24.0

        val m = 0.9856 * t - 3.289
        var l = m + 1.916 * sin(degToRad(m)) + 0.020 * sin(2 * degToRad(m)) + 282.634
        l = normalizeDegrees(l)

        var ra = radToDeg(atan(0.91764 * tan(degToRad(l))))
        ra = normalizeDegrees(ra)

        val lQuad = floor(l / 90.0) * 90.0
        val raQuad = floor(ra / 90.0) * 90.0
        ra += (lQuad - raQuad)
        ra /= 15.0

        val sinDec = 0.39782 * sin(degToRad(l))
        val cosDec = cos(asinSafe(sinDec))

        val cosH = (cos(degToRad(zenith)) - sinDec * sin(degToRad(latitude))) /
            (cosDec * cos(degToRad(latitude)))

        if (cosH > 1.0 || cosH < -1.0) return null

        var h = if (isSunrise) {
            360.0 - radToDeg(acos(cosH))
        } else {
            radToDeg(acos(cosH))
        }
        h /= 15.0

        val localMeanTime = h + ra - 0.06571 * t - 6.622
        var utcHours = (localMeanTime - lngHour) % 24.0
        if (utcHours < 0) utcHours += 24.0

        var localHours = (utcHours + tzOffsetHours) % 24.0
        if (localHours < 0) localHours += 24.0
        return localHours * 60.0
    }

    private fun formatMinutesAs12h(minutes: Double): String {
        val total = minutes.toInt().coerceIn(0, 1439)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, total / 60)
            set(Calendar.MINUTE, total % 60)
            set(Calendar.SECOND, 0)
        }
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(cal.timeInMillis)).uppercase()
    }

    private fun degToRad(deg: Double): Double = deg * PI / 180.0
    private fun radToDeg(rad: Double): Double = rad * 180.0 / PI
    private fun asinSafe(v: Double): Double = kotlin.math.asin(v.coerceIn(-1.0, 1.0))
    private fun normalizeDegrees(deg: Double): Double {
        var r = deg % 360.0
        if (r < 0) r += 360.0
        return r
    }
}
