package com.example

import com.example.data.obd.ObdProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdProtocolTest {

    @Test
    fun parseRpm_validHex() {
        // 41 0C 1A F8 -> ((0x1A * 256) + 0xF8) / 4 = 1726 RPM
        assertEquals(1726, ObdProtocol.parseRpm("41 0C 1A F8\r>"))
        assertEquals(0, ObdProtocol.parseRpm("410C0000"))
        assertEquals(4000, ObdProtocol.parseRpm("SEARCHING...\r41 0C 3E 80"))
    }

    @Test
    fun parseSpeed_and_Temperatures() {
        assertEquals(85, ObdProtocol.parseSpeedKmh("41 0D 55"))
        assertEquals(90, ObdProtocol.parseCoolantTempC("41 05 82")) // 0x82=130 -> 130-40=90C
        assertEquals(25, ObdProtocol.parseIntakeTempC("41 0F 41"))  // 0x41=65 -> 65-40=25C
    }

    @Test
    fun parseLoad_Throttle_Maf_Voltage() {
        assertEquals(50, ObdProtocol.parseEngineLoadPct("41 04 80")) // 128*100/255 = 50
        assertEquals(100, ObdProtocol.parseThrottlePct("41 11 FF"))
        assertEquals(12.34f, ObdProtocol.parseMafGramsPerSec("41 10 04 D2")!!, 0.01f)
        assertEquals(14.2f, ObdProtocol.parseModuleVoltage("41 42 37 78")!!, 0.01f)
        assertEquals(13.8f, ObdProtocol.parseAtrvVoltage("13.8V\r>")!!, 0.01f)
    }

    @Test
    fun parseMonitorStatus_milAndCount() {
        val (milOn, count) = ObdProtocol.parseMonitorStatus("41 01 82 07 65 00")!!
        assertTrue(milOn)
        assertEquals(2, count)

        val (milOff, zeroCount) = ObdProtocol.parseMonitorStatus("41 01 00 07 65 00")!!
        assertFalse(milOff)
        assertEquals(0, zeroCount)
    }

    @Test
    fun parseDtcResponse_decodesStandardCodes() {
        // 43 01 33 03 00 00 00 -> P0133, P0300
        val codes = ObdProtocol.parseDtcResponse("43 01 33 03 00 00 00\r>")
        assertEquals(listOf("P0133", "P0300"), codes.map { it.code })
        assertTrue(codes[0].description.contains("O2 Sensor"))
        assertTrue(codes[1].description.contains("Misfire"))
    }

    @Test
    fun parseErrorResponse_returnsNull() {
        assertNull(ObdProtocol.parseRpm("NO DATA\r>"))
        assertNull(ObdProtocol.parseSpeedKmh("UNABLE TO CONNECT"))
        assertTrue(ObdProtocol.parseDtcResponse("NO DATA").isEmpty())
    }

    @Test
    fun parseVinResponse_decodesCanMultiFrameVin() {
        val raw = "014\r0: 49 02 01 31 48 47\r1: 43 4D 38 32 36 33 33\r2: 41 30 30 34 33 35 32\r>"
        assertEquals("1HGCM82633A004352", ObdProtocol.parseVinResponse(raw))
        assertEquals(2003, ObdProtocol.decodeModelYearFromVin("1HGCM82633A004352"))
        assertEquals(2024, ObdProtocol.decodeModelYearFromVin("1FA6P8CF5R5100001"))
        assertNull(ObdProtocol.parseVinResponse("NO DATA"))
    }
}
