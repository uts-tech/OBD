package com.example.data.obd

import com.example.data.model.DtcCode
import com.example.data.model.EngineTelemetry

/**
 * Pure ELM327 / SAE J1979 OBD2 command definitions and response hex parsers.
 * All functions strip whitespace, echo, prompts ('>'), and search headers safely.
 */
object ObdProtocol {

    val INIT_COMMANDS: List<String> = listOf(
        "ATZ",   // Reset adapter
        "ATE0",  // Echo off
        "ATL0",  // Linefeeds off
        "ATS0",  // Spaces off
        "ATH0",  // Headers off
        "ATSP0", // Auto-detect vehicle protocol
    )

    const val CMD_PROTOCOL = "ATDP"
    const val CMD_VOLTAGE = "ATRV"
    const val CMD_READ_DTC = "03"
    const val CMD_CLEAR_DTC = "04"

    const val PID_MONITOR_STATUS = "0101"
    const val PID_ENGINE_LOAD = "0104"
    const val PID_COOLANT_TEMP = "0105"
    const val PID_MAP = "010B"
    const val PID_RPM = "010C"
    const val PID_SPEED = "010D"
    const val PID_TIMING_ADVANCE = "010E"
    const val PID_INTAKE_TEMP = "010F"
    const val PID_MAF = "0110"
    const val PID_THROTTLE = "0111"
    const val PID_FUEL_LEVEL = "012F"
    const val PID_MODULE_VOLTAGE = "0142"

    /** Fast loop PIDs polled on every cycle for smooth gauge response. */
    val FAST_PIDS = listOf(PID_RPM, PID_SPEED, PID_THROTTLE, PID_ENGINE_LOAD)

    /** Slower thermal/ancillary PIDs interleaved every few cycles. */
    val SLOW_PIDS = listOf(
        PID_COOLANT_TEMP,
        PID_MAP,
        PID_INTAKE_TEMP,
        PID_MAF,
        PID_TIMING_ADVANCE,
        PID_FUEL_LEVEL,
        PID_MODULE_VOLTAGE,
        PID_MONITOR_STATUS,
    )

    fun normalizeResponse(raw: String): String {
        return raw
            .replace("\r", "")
            .replace("\n", "")
            .replace(" ", "")
            .replace(">", "")
            .replace("SEARCHING...", "", ignoreCase = true)
            .replace("BUSINIT:OK", "", ignoreCase = true)
            .trim()
            .uppercase()
    }

    fun isErrorResponse(raw: String): Boolean {
        val upper = raw.uppercase()
        return upper.contains("NO DATA") ||
            upper.contains("UNABLE TO CONNECT") ||
            upper.contains("ERROR") ||
            upper.contains("CAN ERROR") ||
            upper.contains("STOPPED") ||
            upper.contains("?") ||
            upper.contains("FB ERROR")
    }

    /**
     * Extracts hex payload bytes after the expected Mode 01 response prefix (e.g. "410C").
     */
    private fun extractPayloadBytes(raw: String, modeByte: String, pidByte: String): IntArray? {
        if (isErrorResponse(raw)) return null
        val cleaned = normalizeResponse(raw)
        val header = "$modeByte$pidByte"
        val idx = cleaned.indexOf(header)
        if (idx < 0) return null
        val hexPayload = cleaned.substring(idx + header.length)
        if (hexPayload.length < 2) return null

        val byteCount = hexPayload.length / 2
        val bytes = IntArray(byteCount)
        for (i in 0 until byteCount) {
            val pair = hexPayload.substring(i * 2, i * 2 + 2)
            bytes[i] = pair.toIntOrNull(16) ?: return null
        }
        return bytes
    }

    fun parseRpm(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0C") ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]) / 4
    }

    fun parseSpeedKmh(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0D") ?: return null
        return b[0]
    }

    fun parseCoolantTempC(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "05") ?: return null
        return b[0] - 40
    }

    fun parseIntakeTempC(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0F") ?: return null
        return b[0] - 40
    }

    fun parseEngineLoadPct(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "04") ?: return null
        return ((b[0] * 100) / 255).coerceIn(0, 100)
    }

    fun parseThrottlePct(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "11") ?: return null
        return ((b[0] * 100) / 255).coerceIn(0, 100)
    }

    fun parseFuelLevelPct(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "2F") ?: return null
        return ((b[0] * 100) / 255).coerceIn(0, 100)
    }

    fun parseMapKpa(raw: String): Int? {
        val b = extractPayloadBytes(raw, "41", "0B") ?: return null
        return b[0]
    }

    fun parseMafGramsPerSec(raw: String): Float? {
        val b = extractPayloadBytes(raw, "41", "10") ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]) / 100f
    }

    fun parseTimingAdvanceDeg(raw: String): Float? {
        val b = extractPayloadBytes(raw, "41", "0E") ?: return null
        return (b[0] / 2f) - 64f
    }

    fun parseModuleVoltage(raw: String): Float? {
        val b = extractPayloadBytes(raw, "41", "42") ?: return null
        if (b.size < 2) return null
        return ((b[0] * 256) + b[1]) / 1000f
    }

    fun parseAtrvVoltage(raw: String): Float? {
        val cleaned = raw.uppercase()
            .replace("V", "")
            .replace(">", "")
            .trim()
        val match = Regex("""\d+(\.\d+)?""").find(cleaned) ?: return null
        return match.value.toFloatOrNull()
    }

    /** Returns Pair(milOn, storedDtcCount). */
    fun parseMonitorStatus(raw: String): Pair<Boolean, Int>? {
        val b = extractPayloadBytes(raw, "41", "01") ?: return null
        if (b.isEmpty()) return null
        val milOn = (b[0] and 0x80) != 0
        val count = b[0] and 0x7F
        return milOn to count
    }

    /** Applies a parsed Mode 01 response to an existing [EngineTelemetry] snapshot. */
    fun applyPidResponse(
        pid: String,
        raw: String,
        current: EngineTelemetry,
        timestampMs: Long = System.currentTimeMillis(),
    ): EngineTelemetry {
        return when (pid.uppercase()) {
            PID_RPM -> parseRpm(raw)?.let { current.copy(rpm = it, lastUpdatedMs = timestampMs) } ?: current
            PID_SPEED -> parseSpeedKmh(raw)?.let { current.copy(speedKmh = it, lastUpdatedMs = timestampMs) } ?: current
            PID_COOLANT_TEMP -> parseCoolantTempC(raw)?.let { current.copy(coolantTempC = it, lastUpdatedMs = timestampMs) } ?: current
            PID_ENGINE_LOAD -> parseEngineLoadPct(raw)?.let { current.copy(engineLoadPct = it, lastUpdatedMs = timestampMs) } ?: current
            PID_THROTTLE -> parseThrottlePct(raw)?.let { current.copy(throttlePct = it, lastUpdatedMs = timestampMs) } ?: current
            PID_INTAKE_TEMP -> parseIntakeTempC(raw)?.let { current.copy(intakeTempC = it, lastUpdatedMs = timestampMs) } ?: current
            PID_MAP -> parseMapKpa(raw)?.let { current.copy(mapKpa = it, lastUpdatedMs = timestampMs) } ?: current
            PID_MAF -> parseMafGramsPerSec(raw)?.let { current.copy(mafGramsPerSec = it, lastUpdatedMs = timestampMs) } ?: current
            PID_TIMING_ADVANCE -> parseTimingAdvanceDeg(raw)?.let { current.copy(timingAdvanceDeg = it, lastUpdatedMs = timestampMs) } ?: current
            PID_FUEL_LEVEL -> parseFuelLevelPct(raw)?.let { current.copy(fuelLevelPct = it, lastUpdatedMs = timestampMs) } ?: current
            PID_MODULE_VOLTAGE -> parseModuleVoltage(raw)?.let { current.copy(batteryVoltage = it, lastUpdatedMs = timestampMs) } ?: current
            CMD_VOLTAGE -> parseAtrvVoltage(raw)?.let { current.copy(batteryVoltage = it, lastUpdatedMs = timestampMs) } ?: current
            PID_MONITOR_STATUS -> parseMonitorStatus(raw)?.let { (mil, count) ->
                current.copy(milOn = mil, dtcCount = count, lastUpdatedMs = timestampMs)
            } ?: current
            else -> current
        }
    }

    /**
     * Decodes Mode 03 ("43...") responses into standardized 5-character DTC strings
     * (e.g. "P0300", "P0420", "C0035", "U0100").
     */
    fun parseDtcResponse(raw: String): List<DtcCode> {
        if (isErrorResponse(raw)) return emptyList()
        val lines = raw.split('\r', '\n')
            .map { normalizeResponse(it) }
            .filter { it.isNotEmpty() }

        val codes = linkedSetOf<String>()
        for (line in lines) {
            val idx = line.indexOf("43")
            if (idx < 0) continue
            var payload = line.substring(idx + 2)
            // On ISO 15765-4 CAN, some adapters prefix the count byte right after 43 if odd-grouped
            if (payload.length % 4 == 2) {
                payload = payload.substring(2)
            }
            var pos = 0
            while (pos + 4 <= payload.length) {
                val chunk = payload.substring(pos, pos + 4)
                pos += 4
                if (chunk == "0000") continue
                decodeDtcWord(chunk)?.let { codes.add(it) }
            }
        }
        return codes.map { DtcDictionary.describe(it) }
    }

    private fun decodeDtcWord(fourHex: String): String? {
        val value = fourHex.toIntOrNull(16) ?: return null
        val typeChar = when ((value shr 14) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val d2 = (value shr 12) and 0x03
        val d3 = (value shr 8) and 0x0F
        val d4 = (value shr 4) and 0x0F
        val d5 = value and 0x0F
        return "%c%X%X%X%X".format(typeChar, d2, d3, d4, d5)
    }

    fun isLikelyObdDevice(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val upper = name.uppercase()
        val keywords = listOf(
            "OBD", "ELM", "VGATE", "VEEPEAK", "KONNWEI", "BLUEDRIVER",
            "CARISTA", "FIXD", "SCAN", "ICAR", "V-LINK", "VLINK",
            "TORQUE", "AUTEL", "ANSEL", "FOXWELL", "LAUNCH", "ECU",
        )
        return keywords.any { upper.contains(it) }
    }
}
