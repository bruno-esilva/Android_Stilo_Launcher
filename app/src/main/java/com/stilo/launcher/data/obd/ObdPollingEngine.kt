package com.stilo.launcher.data.obd

import com.stilo.launcher.domain.MetricType
import com.stilo.launcher.domain.ObdProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

sealed class ObdUpdate {
    data class Status(val connected: Boolean, val message: String) : ObdUpdate()
    data class Log(val entry: String) : ObdUpdate()
    data class Telemetry(
        val rpm: Int?,
        val speedKmh: Int?,
        val metrics: Map<MetricType, String>
    ) : ObdUpdate()
}

class ObdPollingEngine {

    fun stream(transport: ObdTransport, protocol: ObdProtocol): Flow<ObdUpdate> = flow {
        emit(ObdUpdate.Status(false, "Conectando ao ELM327..."))
        emit(ObdUpdate.Log("Abrindo canal (${protocol.shortLabel})..."))

        try {
            transport.connect()
            emit(ObdUpdate.Status(false, "Inicializando ELM327..."))

            suspend fun exec(cmd: String, timeoutMs: Long = 2200L, logResult: Boolean = true): String {
                val res = transport.sendCommand(cmd, timeoutMs)
                if (logResult) {
                    val display = res.ifBlank { "(vazio/timeout)" }
                    emit(ObdUpdate.Log("$cmd -> $display"))
                }
                return res
            }

            // Reset e configuração básica do ELM327 v1.5
            exec("ATZ", 2500L)
            delay(500L)
            exec("ATE0", 1800L)
            exec("ATL0", 1800L)
            exec("ATS0", 1800L)
            exec("ATH0", 1800L)
            exec("ATAT1", 1800L)
            exec("ATST64", 1800L)
            exec(protocol.atCommand, 2000L)

            val metrics = mutableMapOf<MetricType, String>()

            // Lê tensão da bateria direto do adaptador (funciona mesmo sem handshake ECU)
            val battRaw = exec("ATRV", 1800L)
            ObdDecoder.decodeBatteryVoltage(battRaw)?.let { volt ->
                metrics[MetricType.BATTERY_VOLTAGE] = volt
                emit(ObdUpdate.Telemetry(rpm = null, speedKmh = null, metrics = metrics.toMap()))
            }

            // Handshake inicial com timeout longo (10s) para linha K (KWP2000 / ISO 9141)
            emit(ObdUpdate.Status(false, "Negociando com a ECU (até 10s)..."))
            val handshakeRaw = exec("0100", 10_000L)
            val protoActive = exec("ATDP", 1800L)

            if (ObdDecoder.isHandshakeValid(handshakeRaw)) {
                emit(ObdUpdate.Status(true, "ECU conectada ($protoActive)"))
            } else {
                emit(ObdUpdate.Status(true, "ELM ativo — ECU sem resposta no 0100"))
                emit(ObdUpdate.Log("Dica: ligue a ignição (MAR) ou troque o protocolo"))
            }

            var lastRpm: Int? = null
            var lastSpeed: Int? = null
            var cycle = 0

            while (currentCoroutineContext().isActive && transport.isConnected) {
                val shouldLogSample = cycle < 3 || cycle % 15 == 0

                val rpmRaw = exec("010C", 2200L, logResult = shouldLogSample)
                ObdDecoder.decodeRpm(rpmRaw)?.let { lastRpm = it }
                delay(180L)

                val spdRaw = exec("010D", 2200L, logResult = shouldLogSample)
                ObdDecoder.decodeSpeed(spdRaw)?.let { lastSpeed = it }
                delay(180L)

                // Baixa prioridade rotativa para não saturar a linha K
                when (cycle % 6) {
                    0 -> {
                        val r = exec("0105", 2200L, logResult = shouldLogSample)
                        ObdDecoder.decodeCoolantTemp(r)?.let { metrics[MetricType.COOLANT_TEMP] = it.toString() }
                    }
                    1 -> {
                        val r = exec("ATRV", 1800L, logResult = shouldLogSample)
                        ObdDecoder.decodeBatteryVoltage(r)?.let { metrics[MetricType.BATTERY_VOLTAGE] = it }
                    }
                    2 -> {
                        val r = exec("0104", 2200L, logResult = shouldLogSample)
                        ObdDecoder.decodeEngineLoad(r)?.let { metrics[MetricType.ENGINE_LOAD] = it.toString() }
                    }
                    3 -> {
                        val r = exec("010F", 2200L, logResult = shouldLogSample)
                        ObdDecoder.decodeIntakeTemp(r)?.let { metrics[MetricType.INTAKE_TEMP] = it.toString() }
                    }
                    4 -> {
                        val r = exec("0111", 2200L, logResult = shouldLogSample)
                        ObdDecoder.decodeThrottle(r)?.let { metrics[MetricType.THROTTLE_POS] = it.toString() }
                    }
                    5 -> {
                        val r = exec("012F", 2200L, logResult = shouldLogSample)
                        ObdDecoder.decodeFuelLevel(r)?.let { metrics[MetricType.FUEL_LEVEL] = it.toString() }
                    }
                }

                emit(
                    ObdUpdate.Telemetry(
                        rpm = lastRpm,
                        speedKmh = lastSpeed,
                        metrics = metrics.toMap()
                    )
                )

                cycle++
                delay(200L)
            }
        } catch (se: SecurityException) {
            val msg = se.message ?: "Permissão negada"
            emit(ObdUpdate.Log("ERRO: $msg"))
            emit(ObdUpdate.Status(false, msg))
        } catch (e: Exception) {
            val msg = e.message ?: "falha na conexão"
            emit(ObdUpdate.Log("ERRO: $msg"))
            emit(ObdUpdate.Status(false, "Erro OBD2: $msg"))
        } finally {
            transport.close()
        }
    }.flowOn(Dispatchers.IO)
}
