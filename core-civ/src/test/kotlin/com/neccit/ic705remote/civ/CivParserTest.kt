package com.neccit.ic705remote.civ

import com.neccit.ic705remote.civ.commands.toSMeterString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CivParserTest {
    private val parser = CivParser()

    private fun frame(vararg bytes: Int): CivFrame =
        CivFrame(byteArrayOf(0xFE, 0xFE, 0xA4, 0xE0, *bytes.map { it.toByte() }.toTypedArray(), 0xFD)
            .let { arr ->
                // Rebuild: FE FE [bytes from radio=0xA4 to ctrl=0xE0] ... FD
                // Actually for responses FROM radio, addr order is: radio=0xA4 -> ctrl=0xE0
                byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
                    *bytes.map { it.toByte() }.toTypedArray(), 0xFD.toByte())
            })

    @Test
    fun `parse frequency read response 14100000 Hz`() {
        // CI-V command 03, data = BCD 14.100.000
        val bcd = 14_100_000L.toFreqBcd()
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x03, *bcd, 0xFD.toByte()))
        val resp = parser.parse(frame)
        assertTrue(resp is CivResponse.Frequency)
        assertEquals(14_100_000L, (resp as CivResponse.Frequency).hz)
    }

    @Test
    fun `parse mode response USB filter 1`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x04, RadioMode.USB.id.toByte(), 0x01, 0xFD.toByte()))
        val resp = parser.parse(frame) as CivResponse.Mode
        assertEquals(RadioMode.USB, resp.mode)
        assertEquals(1, resp.filter)
    }

    @Test
    fun `parse mode response CW filter 2`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x04, RadioMode.CW.id.toByte(), 0x02, 0xFD.toByte()))
        val resp = parser.parse(frame) as CivResponse.Mode
        assertEquals(RadioMode.CW, resp.mode)
        assertEquals(2, resp.filter)
    }

    @Test
    fun `parse S-meter response`() {
        // 0x15 0x02 <value_hi> <value_lo>
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x15, 0x02, 0x00, 0xA0.toByte(), 0xFD.toByte()))
        val resp = parser.parse(frame) as CivResponse.Meter
        assertEquals(MeterType.S_METER, resp.type)
        assertEquals(0x00A0, resp.rawValue)
    }

    @Test
    fun `parse ACK frame`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xE0.toByte(), 0xA4.toByte(),
            0xFB.toByte(), 0xFD.toByte()))
        val resp = parser.parse(frame)
        assertTrue(resp is CivResponse.Ack)
    }

    @Test
    fun `parse NAK frame`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xE0.toByte(), 0xA4.toByte(),
            0xFA.toByte(), 0xFD.toByte()))
        val resp = parser.parse(frame)
        assertTrue(resp is CivResponse.Nak)
    }

    @Test
    fun `parse PTT on response`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x1C, 0x00, 0x01, 0xFD.toByte()))
        val resp = parser.parse(frame) as CivResponse.PttState
        assertTrue(resp.on)
    }

    @Test
    fun `parse PTT off response`() {
        val frame = CivFrame(byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(),
            0x1C, 0x00, 0x00, 0xFD.toByte()))
        val resp = parser.parse(frame) as CivResponse.PttState
        assertEquals(false, resp.on)
    }

    @Test
    fun `S-meter raw value to string S9`() {
        assertEquals("S9", 0x00A0.toSMeterString())
    }

    @Test
    fun `S-meter raw value to string S0`() {
        assertEquals("S0", 0x0000.toSMeterString())
    }

    @Test
    fun `S-meter raw value to string S9+60`() {
        assertEquals("S9+60", 0x0120.toSMeterString())
    }

    @Test
    fun `all RadioMode IDs are unique`() {
        val ids = RadioMode.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }
}
