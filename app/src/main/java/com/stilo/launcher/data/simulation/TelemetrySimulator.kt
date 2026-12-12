package com.stilo.launcher.data.simulation

import com.stilo.launcher.domain.MetricType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Locale
import kotlin.math.sin

data class SimulatedTelemetry(
    val rpm: Int,
    val speedKmh: Int,
    val gear: Int,
    val metrics: Map<MetricType, String>
)

class TelemetrySimulator {

    private val gearRatios = floatArrayOf(0f, 3.8f, 2.2f, 1.48f, 1.08f, 0.84f)

    fun stream(): Flow<SimulatedTelemetry> = flow {
        var tick = 0
        var speed = 0f
        var coolant = 82f
        var fuelLevel = 64.0f
        var avgFuel = 9.8f

        while (true) {
            // Ciclo de condução suave (aceleração -> cruzeiro -> frenagem -> marcha lenta)
            val phase = tick % 240
            val accelerating = phase in 15..110
            val cruising = phase in 111..175
            val braking = phase in 176..215

            speed = when {
                accelerating -> (speed + 1.15f).coerceAtMost(108f)
                cruising -> (speed + (sin(tick * 0.15) * 0.4).toFloat()).coerceIn(85f, 105f)
                braking -> (speed - 2.4f).coerceAtLeast(0f)
                else -> 0f
            }

            val gear = when {
                speed < 1f -> 0
                speed < 22f -> 1
                speed < 44f -> 2
                speed < 72f -> 3
                speed < 96f -> 4
                else -> 5
            }

            val rpm = if (gear == 0) {
                860 + (sin(tick * 0.4) * 25).toInt()
            } else {
                val baseRpm = (speed * 42f * gearRatios[gear]).toInt()
                baseRpm.coerceIn(1100, 6650)
            }

            val throttle = when {
                accelerating -> (38 + (rpm / 150)).coerceIn(25, 78)
                cruising -> 24
                braking -> 4
                else -> 12
            }

            val engineLoad = ((throttle * 0.85f) + (rpm / 220f)).toInt().coerceIn(14, 92)

            // Aquecimento gradual do motor com estabilização em ~91-93°C
            coolant = if (coolant < 92f) {
                coolant + 0.08f
            } else {
                92f + (sin(tick * 0.05) * 1.5).toFloat()
            }

            val battery = 14.1f + (sin(tick * 0.1) * 0.15).toFloat()
            val intakeTemp = 34 + (sin(tick * 0.03) * 3).toInt()

            val instantFuel = when {
                speed < 2f -> 0.0f
                braking -> 28.5f
                accelerating -> (7.2f + (speed / 28f)).coerceIn(5.8f, 11.2f)
                else -> (12.8f + (sin(tick * 0.1) * 0.8).toFloat())
            }

            if (speed > 5f) {
                avgFuel = (avgFuel * 0.995f) + (instantFuel.coerceAtMost(18f) * 0.005f)
                fuelLevel = (fuelLevel - 0.002f).coerceAtLeast(15f)
            }

            val metrics = mapOf(
                MetricType.COOLANT_TEMP to String.format(Locale.US, "%.0f", coolant),
                MetricType.BATTERY_VOLTAGE to String.format(Locale.US, "%.1f", battery),
                MetricType.ENGINE_LOAD to "$engineLoad",
                MetricType.INSTANT_FUEL to if (speed < 2f) "--" else String.format(Locale.US, "%.1f", instantFuel),
                MetricType.AVG_FUEL to String.format(Locale.US, "%.1f", avgFuel),
                MetricType.FUEL_LEVEL to String.format(Locale.US, "%.0f", fuelLevel),
                MetricType.INTAKE_TEMP to "$intakeTemp",
                MetricType.THROTTLE_POS to "$throttle"
            )

            emit(
                SimulatedTelemetry(
                    rpm = rpm,
                    speedKmh = speed.toInt(),
                    gear = gear,
                    metrics = metrics
                )
            )

            tick++
            delay(160L)
        }
    }
}
