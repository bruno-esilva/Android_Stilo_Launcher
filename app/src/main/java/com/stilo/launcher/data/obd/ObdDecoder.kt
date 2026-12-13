package com.stilo.launcher.data.obd

import com.stilo.launcher.domain.DtcItem
import java.util.Locale

object ObdDecoder {

    private val errorTokens = listOf("NO DATA", "UNABLE TO CONNECT", "ERROR", "STOPPED", "CAN ERROR", "?")

    private val commonDtcDescriptions = mapOf(
        "P0105" to "Sensor de pressão absoluta (MAP)",
        "P0106" to "Sensor MAP — faixa/desempenho",
        "P0110" to "Sensor de temperatura do ar (IAT)",
        "P0115" to "Sensor de temperatura do arrefecimento (ECT)",
        "P0120" to "Sensor de posição da borboleta (TPS 1)",
        "P0130" to "Sonda Lambda (Banco 1, Sensor 1)",
        "P0135" to "Aquecedor da Sonda Lambda (Sensor 1)",
        "P0136" to "Sonda Lambda pós-catalisador (Sensor 2)",
        "P0141" to "Aquecedor da Sonda Lambda (Sensor 2)",
        "P0170" to "Ajuste de mistura ar/combustível",
        "P0171" to "Mistura muito pobre",
        "P0172" to "Mistura muito rica",
        "P0201" to "Injetor cilindro 1 — circuito",
        "P0202" to "Injetor cilindro 2 — circuito",
        "P0203" to "Injetor cilindro 3 — circuito",
        "P0204" to "Injetor cilindro 4 — circuito",
        "P0220" to "Sensor de posição da borboleta (TPS 2)",
        "P0300" to "Falha de ignição aleatória/múltiplos cilindros",
        "P0301" to "Falha de ignição — cilindro 1",
        "P0302" to "Falha de ignição — cilindro 2",
        "P0303" to "Falha de ignição — cilindro 3",
        "P0304" to "Falha de ignição — cilindro 4",
        "P0325" to "Sensor de detonação",
        "P0335" to "Sensor de rotação do virabrequim (CKP)",
        "P0340" to "Sensor de fase do comando (CMP)",
        "P0351" to "Bobina de ignição A (cilindro 1)",
        "P0352" to "Bobina de ignição B (cilindro 2)",
        "P0353" to "Bobina de ignição C (cilindro 3)",
        "P0354" to "Bobina de ignição D (cilindro 4)",
        "P0420" to "Eficiência do catalisador abaixo do limite",
        "P0443" to "Válvula de purga do canister (EVAP)",
        "P0480" to "Relé do eletroventilador (1ª velocidade)",
        "P0481" to "Relé do eletroventilador (2ª velocidade)",
        "P0500" to "Sensor de velocidade do veículo (VSS)",
        "P0505" to "Controle de marcha lenta",
        "P0560" to "Tensão de alimentação do sistema",
        "P0571" to "Interruptor do pedal de freio",
        "P0601" to "Erro de memória interna da ECU",
        "P0606" to "Falha no processador da ECU",
        "P0704" to "Interruptor do pedal de embreagem",
        "P1120" to "Sensor do pedal do acelerador (Pista 1)",
        "P1122" to "Sensor do pedal do acelerador (Pista 2)",
        "P1550" to "Corpo de borboleta eletrônico em modo de emergência",
        "P1600" to "Falha de comunicação / programação ECU",
        "P1612" to "Sinal do imobilizador (Fiat Code)",
        "U1600" to "Imobilizador — chave não reconhecida",
        "U1601" to "Erro na linha de rede CAN",
        "U1700" to "Falha de comunicação ECU ↔ Body Computer"
    )

    fun isErrorResponse(raw: String): Boolean {
        val up = raw.uppercase(Locale.US)
        return up.isBlank() || errorTokens.any { up.contains(it) }
    }

    private fun cleanHex(raw: String): String {
        val cleanedText = raw.uppercase(Locale.US)
            .replace("SEARCHING...", "")
            .replace("BUS INIT:", "")
            .replace("OK", "")
        return cleanedText.replace(Regex("[^0-9A-F]"), "")
    }

    private fun extractPayloadBytes(raw: String, modeHex: String, pidHex: String, maxBytes: Int = 4): List<Int>? {
        if (isErrorResponse(raw)) return null
        val clean = cleanHex(raw)
        if (clean.startsWith("7F")) return null
        val header = modeHex + pidHex
        val idx = clean.indexOf(header)
        if (idx < 0) return null
        val dataHex = clean.substring(idx + header.length)
        if (dataHex.length < 2) return null
        val bytes = mutableListOf<Int>()
        var i = 0
        while (i + 1 < dataHex.length && bytes.size < maxBytes) {
            bytes.add(dataHex.substring(i, i + 2).toInt(16))
            i += 2
        }
        return bytes
    }

    fun isHandshakeValid(raw: String): Boolean {
        return extractPayloadBytes(raw, "41", "00") != null
    }

    // --- OBD2 padrão (Modo 01 -> Resposta 41) ---

    fun decodeRpm(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0C") ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]) / 4
    }

    fun decodeSpeed(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0D") ?: return null
        return b[0]
    }

    fun decodeCoolantTemp(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "05") ?: return null
        return b[0] - 40
    }

    fun decodeEngineLoad(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "04") ?: return null
        return (b[0] * 100) / 255
    }

    fun decodeMapKpa(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0B") ?: return null
        return b[0]
    }

    fun decodeIntakeTemp(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0F") ?: return null
        return b[0] - 40
    }

    fun decodeThrottle(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "11") ?: return null
        return (b[0] * 100) / 255
    }

    fun decodeFuelLevel(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "2F") ?: return null
        return (b[0] * 100) / 255
    }

    // --- Fiat KWP2000 / Delphi 55194067 (Modo 21 -> Resposta 61) ---

    fun isPositiveKwp21Response(raw: String, pidHex: String): Boolean {
        if (isErrorResponse(raw)) return false
        val clean = cleanHex(raw)
        if (clean.startsWith("7F") || clean.contains("7F21")) return false
        val expected = "61" + pidHex.uppercase(Locale.US)
        return clean.contains(expected)
    }

    fun decodeKwp21Rpm(raw: String, pidHex: String = "30"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]) / 4
    }

    fun decodeKwp21Speed(raw: String, pidHex: String = "3C"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0]
    }

    fun decodeKwp21CoolantTemp(raw: String, pidHex: String = "35"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0] - 40
    }

    fun decodeKwp21IntakeTemp(raw: String, pidHex: String = "33"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0] - 40
    }

    fun decodeKwp21MapKpa(raw: String, pidHex: String = "31"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0]
    }

    fun mapKpaToLoadPercent(mapKpa: Int): Int {
        // Pressão atmosférica local ~92–96 kPa = 100% de carga em motor aspirado
        return ((mapKpa * 100) / 96).coerceIn(0, 100)
    }

    fun decodeKwp21BatteryVoltage(raw: String, pidHex: String = "56"): String? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return String.format(Locale.US, "%.1f", b[0] / 10.0)
    }

    fun decodeKwp21Throttle(raw: String, pidHex: String = "37"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return (b[0] * 100) / 255
    }

    fun decodeBatteryVoltage(raw: String): String? {
        val match = Regex("(\\d+\\.\\d+)").find(raw) ?: return null
        return match.groupValues[1]
    }

    // --- Leitura e Limpeza de Erros (DTCs) ---

    private fun formatDtcCode(highByte: Int, lowByte: Int): String {
        val prefix = when ((highByte shr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val d1 = (highByte shr 4) and 0x03
        val d2 = highByte and 0x0F
        return String.format(Locale.US, "%c%d%X%02X", prefix, d1, d2, lowByte)
    }

    private fun describeDtc(code: String): String {
        return commonDtcDescriptions[code] ?: "Código de falha da ECU ($code)"
    }

    /**
     * Decodifica resposta KWP2000 do serviço 18 00 FF 00 -> 58 <qtd> (<hi><lo><status>)...
     */
    fun decodeKwp18Dtcs(raw: String): List<DtcItem>? {
        if (isErrorResponse(raw)) return null
        val clean = cleanHex(raw)
        if (clean.startsWith("7F") || clean.contains("7F18")) return null
        val idx = clean.indexOf("58")
        if (idx < 0 || idx + 4 > clean.length) return null

        val count = clean.substring(idx + 2, idx + 4).toInt(16)
        if (count == 0) return emptyList()

        val result = mutableListOf<DtcItem>()
        var pos = idx + 4
        var parsed = 0
        while (parsed < count && pos + 6 <= clean.length) {
            val hi = clean.substring(pos, pos + 2).toInt(16)
            val lo = clean.substring(pos + 2, pos + 4).toInt(16)
            val status = clean.substring(pos + 4, pos + 6).toInt(16)
            pos += 6
            parsed++

            if (hi == 0 && lo == 0) continue
            val code = formatDtcCode(hi, lo)
            val statusText = when {
                (status and 0x60) == 0x60 -> "Presente (0x${String.format(Locale.US, "%02X", status)})"
                (status and 0x40) != 0 || (status and 0x20) != 0 -> "Ativo/Memória (0x${String.format(Locale.US, "%02X", status)})"
                else -> "Intermitente (0x${String.format(Locale.US, "%02X", status)})"
            }
            result.add(DtcItem(code = code, statusLabel = statusText, description = describeDtc(code)))
        }
        return result
    }

    fun isKwpClearDtcPositive(raw: String): Boolean {
        if (isErrorResponse(raw)) return false
        val clean = cleanHex(raw)
        return !clean.startsWith("7F") && clean.contains("54")
    }

    /**
     * Decodifica resposta OBD2 padrão do serviço 03 -> 43 (<hi><lo>)...
     */
    fun decodeStandard03Dtcs(raw: String): List<DtcItem>? {
        if (isErrorResponse(raw)) return null
        val clean = cleanHex(raw)
        if (clean.startsWith("7F")) return null
        val idx = clean.indexOf("43")
        if (idx < 0) return null
        val data = clean.substring(idx + 2)
        val result = mutableListOf<DtcItem>()
        var pos = 0
        while (pos + 4 <= data.length) {
            val hi = data.substring(pos, pos + 2).toInt(16)
            val lo = data.substring(pos + 2, pos + 4).toInt(16)
            pos += 4
            if (hi == 0 && lo == 0) continue
            val code = formatDtcCode(hi, lo)
            result.add(DtcItem(code = code, statusLabel = "Armazenado", description = describeDtc(code)))
        }
        return result
    }

    fun isStandardClearDtcPositive(raw: String): Boolean {
        if (isErrorResponse(raw)) return false
        val clean = cleanHex(raw)
        return clean.contains("44")
    }
}
