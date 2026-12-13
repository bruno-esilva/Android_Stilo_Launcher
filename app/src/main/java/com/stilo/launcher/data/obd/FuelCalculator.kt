package com.stilo.launcher.data.obd

import java.util.Locale

data class FuelSnapshot(
    val instantKmL: String,
    val avgKmL: String
)

/**
 * Estimador de consumo instantâneo e médio (km/L) pelo método Speed-Density
 * calibrado para o motor GM/Fiat 1.8 16V (1.796 L, gasolina brasileira E27).
 */
class FuelCalculator(
    private val displacementLiters: Double = 1.796,
    private val volumetricEfficiency: Double = 0.78,
    private val airFuelRatio: Double = 13.5,
    private val fuelDensityGramsPerLiter: Double = 745.0
) {
    private var lastTimestampMs: Long = 0L
    private var totalDistanceKm: Double = 0.0
    private var totalFuelLiters: Double = 0.0

    fun reset() {
        lastTimestampMs = 0L
        totalDistanceKm = 0.0
        totalFuelLiters = 0.0
    }

    fun update(
        rpm: Int,
        speedKmh: Int,
        mapKpa: Int?,
        intakeTempC: Int?,
        throttlePct: Int?,
        nowMs: Long = System.currentTimeMillis()
    ): FuelSnapshot {
        val prevMs = lastTimestampMs
        lastTimestampMs = nowMs

        if (rpm <= 0 || mapKpa == null || mapKpa <= 0) {
            return FuelSnapshot(
                instantKmL = "--",
                avgKmL = formatAverage()
            )
        }

        val iatKelvin = (intakeTempC ?: 35) + 273.15
        // Fluxo de massa de ar estimado (g/s) pela lei dos gases ideais
        val imap = (rpm.toDouble() * mapKpa.toDouble()) / iatKelvin
        val mafGramsPerSec = (imap / 120.0) * volumetricEfficiency * displacementLiters * (28.97 / 8.314)

        // Corte de combustível em desaceleração (cut-off / freio-motor)
        val isCutOff = speedKmh > 15 && rpm > 1400 && mapKpa <= 26 && (throttlePct != null && throttlePct <= 3)

        val fuelGramsPerSec = if (isCutOff) 0.01 else (mafGramsPerSec / airFuelRatio).coerceAtLeast(0.05)
        val fuelLitersPerHour = (fuelGramsPerSec / fuelDensityGramsPerLiter) * 3600.0

        if (prevMs > 0L) {
            val deltaMs = (nowMs - prevMs).coerceIn(0L, 4000L)
            val deltaHours = deltaMs / 3_600_000.0
            totalFuelLiters += fuelLitersPerHour * deltaHours
            if (speedKmh > 0) {
                totalDistanceKm += speedKmh.toDouble() * deltaHours
            }
        }

        val instantStr = when {
            speedKmh <= 2 -> "0.0"
            isCutOff -> "40.0"
            else -> {
                val kmPerLiter = (speedKmh.toDouble() / fuelLitersPerHour).coerceIn(0.5, 40.0)
                String.format(Locale.US, "%.1f", kmPerLiter)
            }
        }

        return FuelSnapshot(
            instantKmL = instantStr,
            avgKmL = formatAverage()
        )
    }

    private fun formatAverage(): String {
        if (totalDistanceKm < 0.05 || totalFuelLiters < 0.002) return "--"
        val avg = (totalDistanceKm / totalFuelLiters).coerceIn(1.0, 35.0)
        return String.format(Locale.US, "%.1f", avg)
    }
}
