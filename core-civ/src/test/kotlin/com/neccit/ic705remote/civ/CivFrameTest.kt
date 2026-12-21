package com.neccit.ic705remote.civ

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CivFrameTest {

    // --- Frequency BCD encoding (fixtures from Icom CI-V Reference) ---

    @Test
    fun `encode 14100000 Hz to BCD`() {
        val bcd = 14_100_000L.toFreqBcd()
        // 0014100000 -> digit pairs from the least significant end
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x10, 0x14, 0x00), bcd)
    }

    @Test
    fun `encode 7074000 Hz to BCD`() {
        val bcd = 7_074_000L.toFreqBcd()
        assertArrayEquals(byteArrayOf(0x00, 0x40.toByte(), 0x07, 0x07, 0x00), bcd)
    }

    @Test
    fun `decode BCD back to frequency roundtrip`() {
        val freqs = listOf(
            14_100_000L, 7_074_000L, 144_200_000L, 430_500_000L,
            3_750_000L, 28_074_000L, 50_313_000L, 1_840_000L
        )
        for (hz in freqs) {
            val bcd = hz.toFreqBcd()
            val decoded = bcd.toFreqHz()
            assertEquals("Roundtrip failed for $hz", hz, decoded)
        }
    }

    @Test
    fun `encode 144200000 Hz to BCD`() {
        val bcd = 144_200_000L.toFreqBcd()
        val decoded = bcd.toFreqHz()
        assertEquals(144_200_000L, decoded)
    }

    // --- Frame building ---

    @Test
    fun `buildCivFrame produces valid frame`() {
        val frame = buildCivFrame(0xA4, 0xE0, 0x03)
        assertTrue(frame.isValid)
        assertEquals(0xA4, frame.destAddr)
        assertEquals(0xE0, frame.sourceAddr)
        assertEquals(0x03, frame.command)
    }

    @Test
    fun `buildCivFrame with subcommand`() {
        val frame = buildCivFrame(0xA4, 0xE0, 0x14, 0x01)
        assertTrue(frame.isValid)
        assertEquals(0x14, frame.command)
        assertEquals(0x01, frame.subCommand)
    }

    @Test
    fun `buildCivFrame with payload`() {
        val data = byteArrayOf(0x01, 0x02)
        val frame = buildCivFrame(0xA4, 0xE0, 0x05, data = data)
        assertTrue(frame.isValid)
        assertArrayEquals(data, frame.payloadBytes)
    }

    @Test
    fun `frame isAck returns true for 0xFB`() {
        val frame = CivFrame(byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xE0.toByte(), 0xA4.toByte(), 0xFB.toByte(), 0xFD.toByte()))
        assertTrue(frame.isAck)
        assertFalse(frame.isNak)
    }

    @Test
    fun `frame isNak returns true for 0xFA`() {
        val frame = CivFrame(byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xE0.toByte(), 0xA4.toByte(), 0xFA.toByte(), 0xFD.toByte()))
        assertTrue(frame.isNak)
        assertFalse(frame.isAck)
    }

    @Test
    fun `frame isValid rejects missing preamble`() {
        val frame = CivFrame(byteArrayOf(0x00, 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(), 0x03, 0xFD.toByte()))
        assertFalse(frame.isValid)
    }

    @Test
    fun `frame isValid rejects missing terminator`() {
        val frame = CivFrame(byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(), 0x03, 0x00))
        assertFalse(frame.isValid)
    }

    @Test
    fun `power-on frame is terminated`() {
        assertTrue(com.neccit.ic705remote.civ.commands.powerOn().isValid)
    }
}
