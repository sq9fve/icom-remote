package com.neccit.ic705remote.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingMixerTest {
    private val out = mutableListOf<Short>()
    private val sink = object : AudioSink {
        override fun write(samples: ShortArray) { out += samples.toList() }
        override fun close() = Unit
    }
    private val mixer = RecordingMixer(sampleRate = 1000, sink, startMs = 0) // 1 sample = 1 ms
    private fun frame(value: Int) = ShortArray(20) { value.toShort() }

    @Test
    fun `jitter adds nothing`() {
        mixer.onReceived(frame(1), 20)
        mixer.onReceived(frame(1), 90)
        mixer.onReceived(frame(1), 91)
        assertEquals(60, out.size)
    }

    @Test
    fun `missing audio becomes silence, so positions match real time`() {
        mixer.onReceived(frame(1), 20)
        mixer.onReceived(frame(2), 5020)
        assertEquals(5020, out.size)
        assertEquals(0, out[2500].toInt())
        assertEquals(2, out.last().toInt())
    }

    @Test
    fun `our own voice replaces the radio while transmitting`() {
        mixer.onReceived(frame(1), 20)
        mixer.onTransmitted(frame(2), 40)
        mixer.onReceived(frame(1), 45)
        mixer.onTransmitted(frame(2), 60)
        mixer.onReceived(frame(1), 205)
        mixer.onReceived(frame(1), 225)
        assertEquals(listOf(1, 2, 2, 1), out.chunked(20).map { it.first().toInt() })
    }

    @Test
    fun `microphone gain clips instead of wrapping around`() {
        val samples = shortArrayOf(100, -100, 20000, -20000)
        samples.amplify(2f)
        assertEquals(listOf<Short>(200, -200, Short.MAX_VALUE, Short.MIN_VALUE), samples.toList())
    }
}
