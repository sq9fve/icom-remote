package com.neccit.ic705remote.civ

import com.neccit.ic705remote.civ.commands.toSMeterString
import com.neccit.ic705remote.civ.commands.toSwr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CivParserTest {
    private val parser = CivParser()

    /** Parses a reply from the radio (A4) to the controller (E0). */
    private fun parse(vararg body: Int): CivResponse = parser.parse(replyFrame(*body))

    @Test
    fun `frequency reply`() {
        assertEquals(CivResponse.Frequency(14_100_000L), parse(0x03, 0x00, 0x00, 0x10, 0x14, 0x00))
        assertEquals(CivResponse.Frequency(14_100_000L), parse(0x00, 0x00, 0x00, 0x10, 0x14, 0x00))
        assertEquals(CivResponse.Frequency(7_074_000L, vfo = 1), parse(0x25, 0x01, 0x00, 0x40, 0x07, 0x07, 0x00))
    }

    @Test
    fun `blank memory frequency is not reported as 0 Hz`() {
        assertTrue(parse(0x03, 0xFF) is CivResponse.Raw)
    }

    @Test
    fun `mode replies`() {
        assertEquals(CivResponse.Mode(RadioMode.USB, 1), parse(0x04, 0x01, 0x01))
        assertEquals(CivResponse.Mode(RadioMode.CW, 2), parse(0x01, 0x03, 0x02))
        assertTrue(parse(0x04, 0x55, 0x01) is CivResponse.Raw)
    }

    @Test
    fun `extended mode carries data flag before filter`() {
        assertEquals(CivResponse.ModeExtended(0, RadioMode.USB, 2, dataMode = true), parse(0x26, 0x00, 0x01, 0x01, 0x02))
        assertEquals(CivResponse.ModeExtended(0, RadioMode.USB, 3, dataMode = false), parse(0x26, 0x00, 0x01, 0x00, 0x03))
    }

    @Test
    fun `meters and levels are big-endian BCD`() {
        assertEquals(CivResponse.Meter(MeterType.S_METER, 120), parse(0x15, 0x02, 0x01, 0x20))
        assertEquals(CivResponse.Level(LevelType.AF_GAIN, 255), parse(0x14, 0x01, 0x02, 0x55))
        assertEquals(CivResponse.Level(LevelType.NR, 128), parse(0x14, 0x06, 0x01, 0x28))
    }

    @Test
    fun `unknown sub-commands are not mistaken for known ones`() {
        assertTrue(parse(0x14, 0x09, 0x01, 0x28) is CivResponse.Raw)
        assertTrue(parse(0x15, 0x01, 0x01) is CivResponse.Raw)
    }

    @Test
    fun `functions, split, attenuator, tuner and PTT`() {
        assertEquals(CivResponse.Function(FunctionType.NB, 1), parse(0x16, 0x22, 0x01))
        assertEquals(CivResponse.Split(true), parse(0x0F, 0x01))
        assertEquals(CivResponse.Attenuator(true), parse(0x11, 0x20))
        assertEquals(CivResponse.TunerState(on = true, tuning = true), parse(0x1C, 0x01, 0x02))
        assertEquals(CivResponse.PttState(true), parse(0x1C, 0x00, 0x01))
        assertEquals(CivResponse.PttState(false), parse(0x1C, 0x00, 0x00))
    }

    @Test
    fun `ack and nak`() {
        assertEquals(CivResponse.Ack, parse(0xFB))
        assertEquals(CivResponse.Nak, parse(0xFA))
    }

    @Test
    fun `S-meter text`() {
        assertEquals("S0", 0.toSMeterString())
        assertEquals("S9", 120.toSMeterString())
        assertEquals("S9+30", 181.toSMeterString())
        assertEquals("S9+60", 241.toSMeterString())
        assertEquals("S9+60", 255.toSMeterString())
    }

    @Test
    fun `SWR calibration points`() {
        assertEquals(1f, 0.toSwr(), 0.001f)
        assertEquals(1.5f, 48.toSwr(), 0.001f)
        assertEquals(3f, 120.toSwr(), 0.001f)
    }

    @Test
    fun `scope sweep in center mode`() {
        val header = byteArrayOf(0, 1, 1, 0) + 14_074_000L.toFreqBcd() + 50_000L.toFreqBcd() + byteArrayOf(0)
        val frame = ScopeAssembler().feed(header + ByteArray(475) { 80 })!!
        assertEquals(14_024_000L, frame.startHz)
        assertEquals(14_124_000L, frame.endHz)
        assertEquals(475, frame.amplitudes.size)
    }

    @Test
    fun `scope sweep split into divisions`() {
        val assembler = ScopeAssembler()
        val header = byteArrayOf(0, 1, 3, 1) + 14_000_000L.toFreqBcd() + 14_350_000L.toFreqBcd() + byteArrayOf(0)
        assertNull(assembler.feed(header))
        assertNull(assembler.feed(byteArrayOf(0, 2, 3) + ByteArray(50)))
        val frame = assembler.feed(byteArrayOf(0, 3, 3) + ByteArray(25))
        assertNotNull(frame)
        assertEquals(75, frame!!.amplitudes.size)
        assertEquals(ScopeMode.FIXED, frame.mode)
        // A lost division drops the sweep instead of producing a shifted one.
        assertNull(assembler.feed(header))
        assertNull(assembler.feed(byteArrayOf(0, 3, 3) + ByteArray(25)))
    }
}

internal fun replyFrame(vararg body: Int): CivFrame =
    CivFrame(intArrayOf(0xFE, 0xFE, 0xE0, 0xA4, *body, 0xFD).map { it.toByte() }.toByteArray())
