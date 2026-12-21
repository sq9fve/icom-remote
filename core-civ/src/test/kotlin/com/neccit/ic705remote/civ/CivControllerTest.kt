package com.neccit.ic705remote.civ

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class CivControllerTest {
    private val sent = CopyOnWriteArrayList<CivFrame>()
    private val fromRadio = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    private val civ = CivController()

    private fun session(onSend: suspend (CivFrame) -> Unit = {}, block: suspend () -> Unit) = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        civ.attach(fromRadio, { sent += it; onSend(it) }, scope)
        try { withTimeout(10_000) { block() } } finally { scope.cancel() }
    }

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(3_000) { while (!condition()) delay(5) }
    private suspend fun reply(vararg body: Int) = fromRadio.emit(replyFrame(*body).bytes)
    private fun body(f: CivFrame) = f.bytes.copyOfRange(4, f.bytes.size - 1).map { it.toInt() and 0xFF }

    @Test
    fun `setters update state at once and send only the latest value`() = session {
        repeat(200) { civ.setLevel(LevelType.AF_GAIN, it) }
        civ.setLevel(LevelType.AF_GAIN, 255)
        assertEquals(255, civ.radioState.value.afGain)
        eventually { sent.isNotEmpty() && body(sent.last()) == listOf(0x14, 0x01, 0x02, 0x55) }
        assertTrue("sent ${sent.size} frames", sent.size < 20)
    }

    @Test
    fun `stale readback does not undo a local change`() = session {
        civ.setFrequency(7_074_000L)
        reply(0x03, 0x00, 0x00, 0x10, 0x14, 0x00)
        reply(0x15, 0x02, 0x01, 0x20)
        eventually { civ.meters.value.sMeter == 120 }
        assertEquals(7_074_000L, civ.radioState.value.frequencyHz)
    }

    @Test
    fun `unselected VFO does not overwrite the displayed frequency`() = session {
        reply(0x25, 0x01, 0x00, 0x40, 0x07, 0x07, 0x00)
        reply(0x15, 0x02, 0x00, 0x01)
        eventually { civ.meters.value.sMeter == 1 }
        assertEquals(14_100_000L, civ.radioState.value.frequencyHz)
    }

    @Test
    fun `VFO and memory commands match the CI-V reference`() = session {
        civ.equalizeVfo()
        civ.swapVfo()
        eventually { sent.any { body(it) == listOf(0x07, 0xA0) } && sent.any { body(it) == listOf(0x07, 0xB0) } }
        assertArrayEquals(byteArrayOf(0x00, 0x42), 42.toBcd2())
    }

    @Test
    fun `reads used memories and skips blank ones`() {
        var channel = -1
        session(onSend = { f ->
            when (f.command) {
                0x08 -> { channel = f.payloadBytes.fromBcd(); reply(0xFB) }
                0x03 -> if (channel == 5) reply(0x03, 0x00, 0x40, 0x07, 0x07, 0x00) else reply(0x03, 0xFF)
                0x04 -> reply(0x04, 0x01, 0x02)
            }
        }) {
            assertEquals(MemorySlot(5, 7_074_000L, RadioMode.USB, 2), civ.readMemory(5))
            assertNull(civ.readMemory(6))
        }
    }

    @Test
    fun `nothing is sent after detach`() = session {
        civ.detach()
        civ.setPtt(true)
        civ.setLevel(LevelType.SQL, 10)
        delay(100)
        assertTrue(sent.isEmpty())
    }

    private fun tune(startReply: Int, vararg states: Int): Boolean {
        val left = ArrayDeque(states.toList())
        var result = false
        session(onSend = { f ->
            when (body(f)) {
                listOf(0x1C, 0x01, 0x02) -> reply(startReply)
                listOf(0x1C, 0x01) -> left.removeFirstOrNull()?.let { reply(0x1C, 0x01, it) }
            }
        }) {
            result = civ.startTuner()
            assertEquals(false, civ.radioState.value.tuning)
        }
        return result
    }

    @Test
    fun `tuning always ends`() {
        assertEquals("tuned", true, tune(0xFB, 2, 2, 1))
        assertEquals("refused", false, tune(0xFA))
        assertEquals("no tuner", false, tune(0xFB, 0))
        assertEquals("no answer", false, tune(0xFB))
    }

    @Test
    fun `scope runs until its last user stops, even if requested before the session`() {
        civ.startScope()
        session {
            val on = listOf(0x27, 0x11, 0x01)
            val off = listOf(0x27, 0x11, 0x00)
            eventually { sent.any { body(it) == on } }
            civ.startScope()
            civ.stopScope()
            delay(100)
            assertTrue(sent.none { body(it) == off })
            civ.stopScope()
            eventually { sent.any { body(it) == off } }
        }
    }
}
