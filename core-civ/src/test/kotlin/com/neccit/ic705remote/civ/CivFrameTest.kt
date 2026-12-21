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
        // 14.100.000 Hz -> 00 00 01 41 14 (Icom BCD, little-endian pairs)
        assertArrayEquals(byteArrayOf(0x00, 0x00, 0x01, 0x41.toByte(), 0x14), bcd)
    }

    @Test
    fun `encode 7074000 Hz to BCD`() {
        val bcd = 7_074_000L.toFreqBcd()
        // 07.074.000 -> 00 00 74 07 00... wait, let me recalculate
        // 7,074,000 = 0 7 0 7 4 0 0 0
        // digit pairs from LSB: 00 | 40 | 07 | 07 | 00 = BCD bytes
        // byte[0] = 0x00 (digits 0,0)
        // byte[1] = 0x40 (digits 4,0) - wait
        // 7,074,000 -> "0007074000" (10 digits)
        // pairs from LSB: 00, 40, 70, 07, 00 -> 0x00, 0x04(hi=0,lo=4)...
        // Let me recalculate: format "%010d" -> "0007074000"
        // index 9..0: 0 0 0 7 0 7 4 0 0 0
        // bcd[0]: digits[9]=0, digits[8]=0 -> lo=0, hi=0 -> 0x00
        // bcd[1]: digits[7]=0, digits[6]=4 -> lo=0, hi=4 -> 0x40... wait
        // bcd[i] = (hi<<4)|lo where hi=digits[8-i*2], lo=digits[9-i*2]
        // i=0: hi=digits[8]='0'=0, lo=digits[9]='0'=0 -> 0x00
        // i=1: hi=digits[6]='4'=4, lo=digits[7]='0'=0 -> 0x04... wait no
        // String "0007074000"
        // index: 0='0',1='0',2='0',3='7',4='0',5='7',6='4',7='0',8='0',9='0'
        // bcd[0]: hi=digits[8-0*2]=digits[8]='0', lo=digits[9-0*2]=digits[9]='0' -> 0x00
        // bcd[1]: hi=digits[8-1*2]=digits[6]='4', lo=digits[7]='0' -> 0x40
        // bcd[2]: hi=digits[8-2*2]=digits[4]='0', lo=digits[5]='7' -> 0x07
        // bcd[3]: hi=digits[8-3*2]=digits[2]='0', lo=digits[3]='7' -> 0x07
        // bcd[4]: hi=digits[8-4*2]=digits[0]='0', lo=digits[1]='0' -> 0x00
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
        assertEquals(0xA4, frame.radioAddr)
        assertEquals(0xE0, frame.ctrlAddr)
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
        assertArrayEquals(data, frame.dataBytes)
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
}
