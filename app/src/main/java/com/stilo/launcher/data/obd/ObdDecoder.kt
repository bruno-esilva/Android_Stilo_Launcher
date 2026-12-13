package com.stilo.launcher.data.obd

import java.util.Locale

object ObdDecoder {

    private val errorTokens = listOf("NO DATA", "UNABLE TO CONNECT", "ERROR", "STOPPED", "CAN ERROR", "?")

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

    fun decodeKwp21Speed(raw: String, pidHex: String = "36"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0]
    }

    fun decodeKwp21CoolantTemp(raw: String, pidHex: String = "34"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0] - 40
    }

    fun decodeKwp21IntakeTemp(raw: String, pidHex: String = "35"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return b[0] - 40
    }

    fun decodeKwp21Throttle(raw: String, pidHex: String = "38"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return (b[0] * 100) / 255
    }

    fun decodeKwp21EngineLoad(raw: String, pidHex: String = "32"): Int? {
        val b = extractPayloadBytes(raw, "61", pidHex.uppercase(Locale.US)) ?: return null
        return (b[0] * 100) / 255
    }

    fun decodeBatteryVoltage(raw: String): String? {
        val match = Regex("(\\d+\\.\\d+)").find(raw) ?: return null
        return match.groupValues[1]
    }
}
