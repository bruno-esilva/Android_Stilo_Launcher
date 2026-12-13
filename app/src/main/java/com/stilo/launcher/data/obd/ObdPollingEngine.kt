package com.stilo.launcher.data.obd

import com.stilo.launcher.domain.DtcItem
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
import java.util.concurrent.atomic.AtomicBoolean

sealed class ObdUpdate {
    data class Status(val connected: Boolean, val message: String) : ObdUpdate()
    data class Log(val entry: String) : ObdUpdate()
    data class ScanState(val scanning: Boolean) : ObdUpdate()
    data class DtcState(
        val reading: Boolean,
        val dtcs: List<DtcItem>? = null,
        val message: String? = null
    ) : ObdUpdate()
    data class Telemetry(
        val rpm: Int?,
        val speedKmh: Int?,
        val metrics: Map<MetricType, String>
    ) : ObdUpdate()
}

class ObdPollingEngine {

    fun stream(
        transport: ObdTransport,
        protocol: ObdProtocol,
        scan21xxTrigger: AtomicBoolean,
        readDtcTrigger: AtomicBoolean,
        clearDtcTrigger: AtomicBoolean,
        resetTripFuelTrigger: AtomicBoolean
    ): Flow<ObdUpdate> = flow {
        emit(ObdUpdate.ScanState(false))
        emit(ObdUpdate.DtcState(reading = false))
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
            val fuelCalculator = FuelCalculator()

            // Lê tensão da bateria direto do adaptador como fallback inicial
            val battRaw = exec("ATRV", 1800L)
            ObdDecoder.decodeBatteryVoltage(battRaw)?.let { volt ->
                metrics[MetricType.BATTERY_VOLTAGE] = volt
                emit(ObdUpdate.Telemetry(rpm = null, speedKmh = null, metrics = metrics.toMap()))
            }

            if (protocol == ObdProtocol.FIAT_KWP) {
                runFiatKwpSession(
                    transport = transport,
                    metrics = metrics,
                    fuelCalculator = fuelCalculator,
                    scan21xxTrigger = scan21xxTrigger,
                    readDtcTrigger = readDtcTrigger,
                    clearDtcTrigger = clearDtcTrigger,
                    resetTripFuelTrigger = resetTripFuelTrigger,
                    exec = ::exec,
                    emitUpdate = { emit(it) }
                )
            } else {
                runStandardObdSession(
                    transport = transport,
                    protocol = protocol,
                    metrics = metrics,
                    fuelCalculator = fuelCalculator,
                    readDtcTrigger = readDtcTrigger,
                    clearDtcTrigger = clearDtcTrigger,
                    resetTripFuelTrigger = resetTripFuelTrigger,
                    exec = ::exec,
                    emitUpdate = { emit(it) }
                )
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
            emit(ObdUpdate.ScanState(false))
            emit(ObdUpdate.DtcState(reading = false))
            transport.close()
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun runFiatKwpSession(
        transport: ObdTransport,
        metrics: MutableMap<MetricType, String>,
        fuelCalculator: FuelCalculator,
        scan21xxTrigger: AtomicBoolean,
        readDtcTrigger: AtomicBoolean,
        clearDtcTrigger: AtomicBoolean,
        resetTripFuelTrigger: AtomicBoolean,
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

        var lastRpm = 0
        var lastSpeed = 0
        var lastMapKpa: Int? = null
        var lastIntakeTempC: Int? = null
        var lastThrottlePct: Int? = null

        if (sessionOpen) {
            emitUpdate(ObdUpdate.Status(true, "Fiat KWP conectado (Delphi 55194067)"))
            exec("1A80", 2500L, true)
            delay(140L)

            // Leitura inicial dos sensores lentos para popular os cards imediatamente
            ObdDecoder.decodeKwp21CoolantTemp(exec("2135", 1600L, true))?.let {
                metrics[MetricType.COOLANT_TEMP] = it.toString()
            }
            delay(90L)
            ObdDecoder.decodeKwp21IntakeTemp(exec("2133", 1600L, true))?.let {
                lastIntakeTempC = it
                metrics[MetricType.INTAKE_TEMP] = it.toString()
            }
            delay(90L)
            ObdDecoder.decodeKwp21BatteryVoltage(exec("2156", 1600L, true))?.let {
                metrics[MetricType.BATTERY_VOLTAGE] = it
            }
            delay(90L)
            ObdDecoder.decodeKwp21Throttle(exec("2137", 1600L, true))?.let {
                lastThrottlePct = it
                metrics[MetricType.THROTTLE_POS] = it.toString()
            }
            delay(90L)

            // Leitura automática inicial de erros (DTC) para exibir alerta no painel principal
            val initialDtcRaw = exec("1800FF00", 2800L, true)
            ObdDecoder.decodeKwp18Dtcs(initialDtcRaw)?.let { dtcs ->
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = dtcs,
                        message = if (dtcs.isEmpty()) "Nenhum erro encontrado na ECU" else "${dtcs.size} erro(s) ativo(s) na ECU"
                    )
                )
            }
            delay(90L)
        } else {
            emitUpdate(ObdUpdate.Status(true, "Fiat KWP: sem resposta no ATFI/ATSI"))
            emitUpdate(ObdUpdate.Log("Confira se a ignição está em MAR"))
        }

        var cycle = 0

        while (currentCoroutineContext().isActive && transport.isConnected) {
            if (resetTripFuelTrigger.compareAndSet(true, false)) {
                fuelCalculator.reset()
                metrics[MetricType.AVG_FUEL] = "--"
                emitUpdate(ObdUpdate.Log("Média de consumo zerada"))
            }

            if (scan21xxTrigger.compareAndSet(true, false)) {
                runKwp21Scanner(transport, exec, emitUpdate)
                continue
            }

            if (readDtcTrigger.compareAndSet(true, false)) {
                runKwpReadDtcs(exec, emitUpdate)
                continue
            }

            if (clearDtcTrigger.compareAndSet(true, false)) {
                runKwpClearDtcs(exec, emitUpdate)
                continue
            }

            val shouldLog = cycle < 2 || cycle % 30 == 0

            // Mantém a sessão KWP ativa periodicamente
            if (sessionOpen && cycle % 6 == 0) {
                exec("3E", 1400L, shouldLog)
                delay(80L)
            }

            // Alta frequência: RPM (2130), Velocidade (213C) e MAP/Carga (2131)
            val rpmRaw = exec("2130", 1400L, shouldLog)
            ObdDecoder.decodeKwp21Rpm(rpmRaw, "30")?.let { lastRpm = it }
            delay(80L)

            val spdRaw = exec("213C", 1400L, shouldLog)
            ObdDecoder.decodeKwp21Speed(spdRaw, "3C")?.let { lastSpeed = it }
            delay(80L)

            val mapRaw = exec("2131", 1400L, shouldLog)
            ObdDecoder.decodeKwp21MapKpa(mapRaw, "31")?.let { kpa ->
                lastMapKpa = kpa
                metrics[MetricType.ENGINE_LOAD] = ObdDecoder.mapKpaToLoadPercent(kpa).toString()
            }
            delay(80L)

            // Sensores secundários rotativos
            when (cycle % 4) {
                0 -> {
                    val r = exec("2135", 1400L, shouldLog)
                    ObdDecoder.decodeKwp21CoolantTemp(r, "35")?.let {
                        metrics[MetricType.COOLANT_TEMP] = it.toString()
                    }
                }
                1 -> {
                    val r = exec("2156", 1400L, shouldLog)
                    ObdDecoder.decodeKwp21BatteryVoltage(r, "56")?.let {
                        metrics[MetricType.BATTERY_VOLTAGE] = it
                    }
                }
                2 -> {
                    val r = exec("2133", 1400L, shouldLog)
                    ObdDecoder.decodeKwp21IntakeTemp(r, "33")?.let {
                        lastIntakeTempC = it
                        metrics[MetricType.INTAKE_TEMP] = it.toString()
                    }
                }
                3 -> {
                    val r = exec("2137", 1400L, shouldLog)
                    ObdDecoder.decodeKwp21Throttle(r, "37")?.let {
                        lastThrottlePct = it
                        metrics[MetricType.THROTTLE_POS] = it.toString()
                    }
                }
            }

            // Atualiza consumo instantâneo e médio (km/L)
            val fuel = fuelCalculator.update(
                rpm = lastRpm,
                speedKmh = lastSpeed,
                mapKpa = lastMapKpa,
                intakeTempC = lastIntakeTempC,
                throttlePct = lastThrottlePct
            )
            metrics[MetricType.INSTANT_FUEL] = fuel.instantKmL
            metrics[MetricType.AVG_FUEL] = fuel.avgKmL

            emitUpdate(
                ObdUpdate.Telemetry(
                    rpm = lastRpm,
                    speedKmh = lastSpeed,
                    metrics = metrics.toMap()
                )
            )

            cycle++
            delay(120L)
        }
    }

    private suspend fun runKwpReadDtcs(
        exec: suspend (String, Long, Boolean) -> String,
        emitUpdate: suspend (ObdUpdate) -> Unit
    ) {
        emitUpdate(ObdUpdate.DtcState(reading = true, message = "Lendo erros da ECU (18 00 FF 00)..."))
        try {
            val raw = exec("1800FF00", 3500L, true)
            val dtcs = ObdDecoder.decodeKwp18Dtcs(raw)
            if (dtcs == null) {
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        message = "Não foi possível ler os erros (resposta: ${raw.ifBlank { "vazia" }})"
                    )
                )
            } else if (dtcs.isEmpty()) {
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = emptyList(),
                        message = "Nenhum erro encontrado na ECU"
                    )
                )
            } else {
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = dtcs,
                        message = "${dtcs.size} erro(s) encontrado(s) na ECU"
                    )
                )
            }
        } finally {
            emitUpdate(ObdUpdate.DtcState(reading = false))
        }
    }

    private suspend fun runKwpClearDtcs(
        exec: suspend (String, Long, Boolean) -> String,
        emitUpdate: suspend (ObdUpdate) -> Unit
    ) {
        emitUpdate(ObdUpdate.DtcState(reading = true, message = "Apagando erros da ECU (14 FF 00)..."))
        try {
            val raw = exec("14FF00", 3500L, true)
            if (ObdDecoder.isKwpClearDtcPositive(raw)) {
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = emptyList(),
                        message = "Erros apagados com sucesso!"
                    )
                )
            } else {
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        message = "Falha ao apagar erros (resposta: ${raw.ifBlank { "vazia" }})"
                    )
                )
            }
        } finally {
            emitUpdate(ObdUpdate.DtcState(reading = false))
        }
    }

    private suspend fun runKwp21Scanner(
        transport: ObdTransport,
        exec: suspend (String, Long, Boolean) -> String,
        emitUpdate: suspend (ObdUpdate) -> Unit
    ) {
        emitUpdate(ObdUpdate.ScanState(true))
        emitUpdate(ObdUpdate.Log("=== Iniciando varredura 21 00 até 21 FF ==="))
        var foundCount = 0

        try {
            exec("3E", 1500L, false)
            delay(100L)

            for (id in 0x00..0xFF) {
                if (!currentCoroutineContext().isActive || !transport.isConnected) break

                val pidHex = String.format(Locale.US, "%02X", id)
                if (id % 16 == 0) {
                    emitUpdate(ObdUpdate.Status(true, "Varrendo 21 XX ($id/255) — $foundCount encontrados"))
                    if (id > 0) {
                        exec("3E", 1200L, false)
                        delay(60L)
                    }
                }

                val res = exec("21$pidHex", 650L, false)
                if (ObdDecoder.isPositiveKwp21Response(res, pidHex)) {
                    foundCount++
                    emitUpdate(ObdUpdate.Log("OK 21$pidHex -> $res"))
                }
                delay(35L)
            }

            emitUpdate(ObdUpdate.Log("=== Varredura concluída: $foundCount PIDs 21 XX ativos ==="))
            emitUpdate(ObdUpdate.Status(true, "Varredura concluída ($foundCount PIDs 21 XX)"))
        } finally {
            emitUpdate(ObdUpdate.ScanState(false))
        }
    }

    private suspend fun runStandardObdSession(
        transport: ObdTransport,
        protocol: ObdProtocol,
        metrics: MutableMap<MetricType, String>,
        fuelCalculator: FuelCalculator,
        readDtcTrigger: AtomicBoolean,
        clearDtcTrigger: AtomicBoolean,
        resetTripFuelTrigger: AtomicBoolean,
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

        var lastRpm = 0
        var lastSpeed = 0
        var lastMapKpa: Int? = null
        var lastIntakeTempC: Int? = null
        var lastThrottlePct: Int? = null
        var cycle = 0

        while (currentCoroutineContext().isActive && transport.isConnected) {
            if (resetTripFuelTrigger.compareAndSet(true, false)) {
                fuelCalculator.reset()
                metrics[MetricType.AVG_FUEL] = "--"
                emitUpdate(ObdUpdate.Log("Média de consumo zerada"))
            }

            if (readDtcTrigger.compareAndSet(true, false)) {
                emitUpdate(ObdUpdate.DtcState(reading = true, message = "Lendo erros OBD2 (03)..."))
                val raw = exec("03", 3500L, true)
                val dtcs = ObdDecoder.decodeStandard03Dtcs(raw)
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = dtcs ?: emptyList(),
                        message = when {
                            dtcs == null -> "Sem resposta para leitura de erros (03)"
                            dtcs.isEmpty() -> "Nenhum erro encontrado na ECU"
                            else -> "${dtcs.size} erro(s) encontrado(s)"
                        }
                    )
                )
                continue
            }

            if (clearDtcTrigger.compareAndSet(true, false)) {
                emitUpdate(ObdUpdate.DtcState(reading = true, message = "Apagando erros OBD2 (04)..."))
                val raw = exec("04", 3500L, true)
                emitUpdate(
                    ObdUpdate.DtcState(
                        reading = false,
                        dtcs = if (ObdDecoder.isStandardClearDtcPositive(raw)) emptyList() else null,
                        message = if (ObdDecoder.isStandardClearDtcPositive(raw)) "Erros apagados!" else "Falha ao apagar erros"
                    )
                )
                continue
            }

            val shouldLogSample = cycle < 3 || cycle % 15 == 0

            val rpmRaw = exec("010C", 2200L, shouldLogSample)
            ObdDecoder.decodeRpm(rpmRaw)?.let { lastRpm = it }
            delay(150L)

            val spdRaw = exec("010D", 2200L, shouldLogSample)
            ObdDecoder.decodeSpeed(spdRaw)?.let { lastSpeed = it }
            delay(150L)

            when (cycle % 7) {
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
                    ObdDecoder.decodeIntakeTemp(r)?.let {
                        lastIntakeTempC = it
                        metrics[MetricType.INTAKE_TEMP] = it.toString()
                    }
                }
                4 -> {
                    val r = exec("0111", 2200L, shouldLogSample)
                    ObdDecoder.decodeThrottle(r)?.let {
                        lastThrottlePct = it
                        metrics[MetricType.THROTTLE_POS] = it.toString()
                    }
                }
                5 -> {
                    val r = exec("012F", 2200L, shouldLogSample)
                    ObdDecoder.decodeFuelLevel(r)?.let { metrics[MetricType.FUEL_LEVEL] = it.toString() }
                }
                6 -> {
                    val r = exec("010B", 2200L, shouldLogSample)
                    ObdDecoder.decodeMapKpa(r)?.let { lastMapKpa = it }
                }
            }

            val fuel = fuelCalculator.update(
                rpm = lastRpm,
                speedKmh = lastSpeed,
                mapKpa = lastMapKpa,
                intakeTempC = lastIntakeTempC,
                throttlePct = lastThrottlePct
            )
            metrics[MetricType.INSTANT_FUEL] = fuel.instantKmL
            metrics[MetricType.AVG_FUEL] = fuel.avgKmL

            emitUpdate(
                ObdUpdate.Telemetry(
                    rpm = lastRpm,
                    speedKmh = lastSpeed,
                    metrics = metrics.toMap()
                )
            )

            cycle++
            delay(180L)
        }
    }
}
