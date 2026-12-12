package com.stilo.launcher.data.obd

import com.stilo.launcher.domain.MetricType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

sealed class ObdUpdate {
    data class Status(val connected: Boolean, val message: String) : ObdUpdate()
    data class Telemetry(
        val rpm: Int?,
        val speedKmh: Int?,
        val metrics: Map<MetricType, String>
    ) : ObdUpdate()
}

class ObdPollingEngine {

    fun stream(transport: ObdTransport): Flow<ObdUpdate> = flow {
        emit(ObdUpdate.Status(false, "Conectando ao ELM327..."))
        try {
            transport.connect()
            emit(ObdUpdate.Status(false, "Inicializando protocolo..."))

            // Sequência padrão de inicialização ELM327 v1.5
            transport.sendCommand("ATZ", 2200L)
            delay(350L)
            transport.sendCommand("ATE0")
            transport.sendCommand("ATL0")
            transport.sendCommand("ATS0")
            transport.sendCommand("ATH0")
            transport.sendCommand("ATSP0")

            emit(ObdUpdate.Status(true, "OBD2 conectado"))

            val metrics = mutableMapOf<MetricType, String>()
            var lastRpm: Int? = null
            var lastSpeed: Int? = null
            var cycle = 0

            while (currentCoroutineContext().isActive && transport.isConnected) {
                // Alta prioridade: RPM e Velocidade
                ObdDecoder.decodeRpm(transport.sendCommand("010C"))?.let { lastRpm = it }
                ObdDecoder.decodeSpeed(transport.sendCommand("010D"))?.let { lastSpeed = it }

                // Baixa prioridade rotativa para manter alta taxa de atualização
                when (cycle % 6) {
                    0 -> ObdDecoder.decodeCoolantTemp(transport.sendCommand("0105"))
                        ?.let { metrics[MetricType.COOLANT_TEMP] = it.toString() }
                    1 -> ObdDecoder.decodeBatteryVoltage(transport.sendCommand("ATRV"))
                        ?.let { metrics[MetricType.BATTERY_VOLTAGE] = it }
                    2 -> ObdDecoder.decodeEngineLoad(transport.sendCommand("0104"))
                        ?.let { metrics[MetricType.ENGINE_LOAD] = it.toString() }
                    3 -> ObdDecoder.decodeIntakeTemp(transport.sendCommand("010F"))
                        ?.let { metrics[MetricType.INTAKE_TEMP] = it.toString() }
                    4 -> ObdDecoder.decodeThrottle(transport.sendCommand("0111"))
                        ?.let { metrics[MetricType.THROTTLE_POS] = it.toString() }
                    5 -> ObdDecoder.decodeFuelLevel(transport.sendCommand("012F"))
                        ?.let { metrics[MetricType.FUEL_LEVEL] = it.toString() }
                }

                emit(
                    ObdUpdate.Telemetry(
                        rpm = lastRpm,
                        speedKmh = lastSpeed,
                        metrics = metrics.toMap()
                    )
                )

                cycle++
                delay(80L)
            }
        } catch (se: SecurityException) {
            emit(ObdUpdate.Status(false, se.message ?: "Permissão negada"))
        } catch (e: Exception) {
            emit(ObdUpdate.Status(false, "Erro OBD2: ${e.message ?: "falha na conexão"}"))
        } finally {
            transport.close()
        }
    }.flowOn(Dispatchers.IO)
}
