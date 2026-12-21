package com.neccit.ic705remote.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class JitterBufferTest {
    private var now = 0L
    private val buffer = JitterBuffer { now }.apply { configure(sampleRate = 16000, targetMs = 60) }
    private fun frame() = ShortArray(320) // 20 ms
    private fun push(everyMs: Long = 20) = frame().also { now += everyMs; buffer.push(it) }

    @Test
    fun `holds playback until the target is buffered`() {
        val first = push()
        push()
        assertNull(buffer.pull(0))
        push()
        assertSame(first, buffer.pull(0))
        assertNotNull(buffer.pull(0)) // keeps playing below the target
    }

    @Test
    fun `re-buffers after an underrun`() {
        repeat(3) { push() }
        repeat(3) { assertNotNull(buffer.pull(0)) }
        assertNull(buffer.pull(0))
        push()
        assertNull(buffer.pull(0))
    }

    @Test
    fun `latency stays bounded and newest audio survives`() {
        var last = frame()
        repeat(100) { last = push() }
        assertTrue("${buffer.bufferedMs} ms", buffer.bufferedMs <= 60 + 120)
        var out: ShortArray? = null
        while (true) out = buffer.pull(0) ?: break
        assertSame(last, out)
    }

    @Test
    fun `target follows jitter but not below the setting`() {
        repeat(200) { push() }
        assertEquals(60, buffer.targetMs)
        repeat(200) { push(everyMs = if (it % 2 == 0) 0 else 160) }
        assertTrue("${buffer.targetMs} ms", buffer.targetMs > 60)
        buffer.clear()
        assertEquals(60, buffer.targetMs)
    }

    @Test
    fun `peak meter sees negative half-waves`() {
        assertEquals(0f, VuMeter().process(ShortArray(10) { Short.MIN_VALUE }).peakDbfs, 0.01f)
    }
}
