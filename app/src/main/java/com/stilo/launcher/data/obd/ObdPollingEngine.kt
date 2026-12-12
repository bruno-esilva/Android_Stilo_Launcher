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
import java.util.Locale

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

            val metrics = mutableMapOf<MetricType, String>()

            // Lê tensão da bateria direto do adaptador
            val battRaw = exec("ATRV", 1800L)
            ObdDecoder.decodeBatteryVoltage(battRaw)?.let { volt ->
                metrics[MetricType.BATTERY_VOLTAGE] = volt
                emit(ObdUpdate.Telemetry(rpm = null, speedKmh = null, metrics = metrics.toMap()))
            }

            if (protocol == ObdProtocol.FIAT_KWP) {
                runFiatKwpSession(transport, metrics, ::exec, { emit(it) })
            } else {
                runStandardObdSession(transport, protocol, metrics, ::exec, { emit(it) })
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

    private suspend fun runFiatKwpSession(
        transport: ObdTransport,
        metrics: MutableMap<MetricType, String>,
        exec: suspend (String, Long, Boolean) -> String,
        emitUpdate: suspend (ObdUpdate) -> Unit
    ) {
        emitUpdate(ObdUpdate.Status(false, "Fiat KWP: abrindo sessão (ATFI)..."))
        exec("ATSP5", 2000L, true)
        exec("ATSH 81 10 F1", 2000L, true)
        exec("ATWM 81 10 F1 3E", 2000L, true)

        val fastInit = exec("ATFI", 5000L, true)
        var sessionOpen = fastInit.uppercase(Locale.US).contains("OK")

        if (!sessionOpen) {
            emitUpdate(ObdUpdate.Log("ATFI falhou — tentando KWP Slow (ATSP4 + ATSI)..."))
            exec("ATSP4", 2000L, true)
            exec("ATIIA 10", 2000L, true)
            exec("ATSH 81 10 F1", 2000L, true)
            val slowInit = exec("ATSI", 6000L, true)
            sessionOpen = slowInit.uppercase(Locale.US).contains("OK")
        }

        if (sessionOpen) {
            emitUpdate(ObdUpdate.Status(true, "Fiat KWP: sessão aberta!"))
            // Sondagem inicial de identificação e blocos de leitura da ECU
            exec("1A80", 2500L, true)
            delay(200L)
            exec("2101", 2500L, true)
            delay(200L)
            exec("2102", 2500L, true)
            delay(200L)
            exec("0100", 2500L, true)
        } else {
            emitUpdate(ObdUpdate.Status(true, "Fiat KWP: sem resposta no ATFI/ATSI"))
            emitUpdate(ObdUpdate.Log("Confira se a ignição está em MAR e envie o log"))
        }

        var lastRpm: Int? = null
        var lastSpeed: Int? = null
        var cycle = 0

        while (currentCoroutineContext().isActive && transport.isConnected) {
            val shouldLog = cycle < 2 || cycle % 20 == 0

            // Mantém a sessão KWP viva (TesterPresent)
            if (sessionOpen) {
                exec("3E", 1800L, shouldLog)
                delay(180L)
            }

            // Testa se a ECU responde PIDs padrão após abrir sessão KWP
            val rpmRaw = exec("010C", 2000L, shouldLog)
            ObdDecoder.decodeRpm(rpmRaw)?.let { lastRpm = it }
            delay(180L)

            if (cycle % 4 == 0) {
                val batt = exec("ATRV", 1800L, false)
                ObdDecoder.decodeBatteryVoltage(batt)?.let { metrics[MetricType.BATTERY_VOLTAGE] = it }
            }

            emitUpdate(
                ObdUpdate.Telemetry(
                    rpm = lastRpm,
                    speedKmh = lastSpeed,
                    metrics = metrics.toMap()
                )
            )
            cycle++
            delay(350L)
        }
    }

    private suspend fun runStandardObdSession(
        transport: ObdTransport,
        protocol: ObdProtocol,
        metrics: MutableMap<MetricType, String>,
        exec: suspend (String, Long, Boolean) -> String,
        emitUpdate: suspend (ObdUpdate) -> Unit
    ) {
        exec(protocol.atCommand, 2000L, true)

        emitUpdate(ObdUpdate.Status(false, "Negociando com a ECU (até 10s)..."))
        val handshakeRaw = exec("0100", 10_000L, true)
        val protoActive = exec("ATDP", 1800L, true)

        if (ObdDecoder.isHandshakeValid(handshakeRaw)) {
            emitUpdate(ObdUpdate.Status(true, "ECU conectada ($protoActive)"))
        } else {
            emitUpdate(ObdUpdate.Status(true, "ELM ativo — ECU sem resposta no 0100"))
            emitUpdate(ObdUpdate.Log("Dica: teste o modo Fiat KWP"))
        }

        var lastRpm: Int? = null
        var lastSpeed: Int? = null
        var cycle = 0

        while (currentCoroutineContext().isActive && transport.isConnected) {
            val shouldLogSample = cycle < 3 || cycle % 15 == 0

            val rpmRaw = exec("010C", 2200L, shouldLogSample)
            ObdDecoder.decodeRpm(rpmRaw)?.let { lastRpm = it }
            delay(180L)

            val spdRaw = exec("010D", 2200L, shouldLogSample)
            ObdDecoder.decodeSpeed(spdRaw)?.let { lastSpeed = it }
            delay(180L)

            when (cycle % 6) {
                0 -> {
                    val r = exec("0105", 2200L, shouldLogSample)
                    ObdDecoder.decodeCoolantTemp(r)?.let { metrics[MetricType.COOLANT_TEMP] = it.toString() }
                }
                1 -> {
                    val r = exec("ATRV", 1800L, shouldLogSample)
                    ObdDecoder.decodeBatteryVoltage(r)?.let { metrics[MetricType.BATTERY_VOLTAGE] = it }
                }
                2 -> {
                    val r = exec("0104", 2200L, shouldLogSample)
                    ObdDecoder.decodeEngineLoad(r)?.let { metrics[MetricType.ENGINE_LOAD] = it.toString() }
                }
                3 -> {
                    val r = exec("010F", 2200L, shouldLogSample)
                    ObdDecoder.decodeIntakeTemp(r)?.let { metrics[MetricType.INTAKE_TEMP] = it.toString() }
                }
                4 -> {
                    val r = exec("0111", 2200L, shouldLogSample)
                    ObdDecoder.decodeThrottle(r)?.let { metrics[MetricType.THROTTLE_POS] = it.toString() }
                }
                5 -> {
                    val r = exec("012F", 2200L, shouldLogSample)
                    ObdDecoder.decodeFuelLevel(r)?.let { metrics[MetricType.FUEL_LEVEL] = it.toString() }
                }
            }

            emitUpdate(
                ObdUpdate.Telemetry(
                    rpm = lastRpm,
                    speedKmh = lastSpeed,
                    metrics = metrics.toMap()
                )
            )

            cycle++
            delay(200L)
        }
    }
}
