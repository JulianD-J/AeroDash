package com.example.util

import java.util.Calendar

enum class PicoPlacaCity(val label: String) {
    BOGOTA("Bogotá (Par/Impar)"),
    GENERIC_EVEN_ODD("Par/Impar General")
}

data class PicoPlacaStatus(
    val isConfigured: Boolean = false,
    val isRestrictedToday: Boolean = false,
    val isWeekendFree: Boolean = false,
    val badgeText: String = "PLACA --",
    val detailText: String = "Set plate digit in Settings"
)

/**
 * Computes daily Colombian Pico y Placa circulation status from the vehicle's plate last digit
 * and calendar date. Weekends are free; weekdays use standard Par/Impar day parity rules.
 */
object ColombianPicoPlacaHelper {

    fun evaluate(
        plateLastDigit: Int?,
        enabled: Boolean,
        city: PicoPlacaCity = PicoPlacaCity.BOGOTA,
        calendar: Calendar = Calendar.getInstance()
    ): PicoPlacaStatus {
        if (!enabled || plateLastDigit == null || plateLastDigit !in 0..9) {
            return PicoPlacaStatus(
                isConfigured = false,
                badgeText = "PLACA · SET",
                detailText = "Tap Settings -> Plate digit for Pico y Placa"
            )
        }

        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            return PicoPlacaStatus(
                isConfigured = true,
                isRestrictedToday = false,
                isWeekendFree = true,
                badgeText = "PLACA *$plateLastDigit · LIBRE",
                detailText = "Weekend — No Pico y Placa restriction"
            )
        }

        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val isEvenDay = (dayOfMonth % 2) == 0

        // Standard Bogotá par/impar: even days allow 6,7,8,9,0 and restrict 1,2,3,4,5;
        // odd days allow 1,2,3,4,5 and restrict 6,7,8,9,0.
        // Generic even/odd matches plate parity to day parity.
        val restricted = when (city) {
            PicoPlacaCity.BOGOTA -> {
                val plateHighGroup = plateLastDigit in listOf(6, 7, 8, 9, 0)
                if (isEvenDay) !plateHighGroup else plateHighGroup
            }
            PicoPlacaCity.GENERIC_EVEN_ODD -> {
                val plateEven = (plateLastDigit % 2) == 0
                plateEven != isEvenDay
            }
        }

        val dayKind = if (isEvenDay) "Día Par ($dayOfMonth)" else "Día Impar ($dayOfMonth)"
        return if (restricted) {
            PicoPlacaStatus(
                isConfigured = true,
                isRestrictedToday = true,
                badgeText = "PICO Y PLACA *$plateLastDigit",
                detailText = "$dayKind · ${city.label}: Check restriction hours"
            )
        } else {
            PicoPlacaStatus(
                isConfigured = true,
                isRestrictedToday = false,
                badgeText = "CIRCULA *$plateLastDigit",
                detailText = "$dayKind · ${city.label}: Free to drive today"
            )
        }
    }
}
