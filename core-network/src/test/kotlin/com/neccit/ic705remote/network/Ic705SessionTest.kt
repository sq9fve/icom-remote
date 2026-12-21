package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.network.protocol.IcomPacket
import com.neccit.ic705remote.network.protocol.PacketSize
import com.neccit.ic705remote.network.protocol.PacketType
import com.neccit.ic705remote.network.protocol.buildCivDataPkt
import com.neccit.ic705remote.network.protocol.buildPingPkt
import com.neccit.ic705remote.network.protocol.buildRetransmitPkt
import com.neccit.ic705remote.network.protocol.extractCivData
import com.neccit.ic705remote.network.protocol.isPingReply
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Ic705SessionTest {
    private val civ = byteArrayOf(0xFE.toByte(), 0xFE.toByte(), 0xA4.toByte(), 0xE0.toByte(), 0x03, 0xFD.toByte())

    private fun test(radio: MockRadio = MockRadio(), silenceMs: Long = 15_000, block: suspend (MockRadio, Ic705Session) -> Unit) =
        radio.use {
            runBlocking(Dispatchers.Default) {
                val session = Ic705Session(silenceMs)
                try { withTimeout(20_000) { block(radio, session) } } finally { session.disconnect() }
            }
        }

    private suspend fun Ic705Session.open(radio: MockRadio) =
        connect("127.0.0.1", "user", "pass", controlPort = radio.controlPort)

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(10) }

    private val IcomPacket.tokenRequest get() =
        if (type == PacketType.DATA && totalSize == PacketSize.TOKEN) payload[5].toInt() else null

    @Test
    fun `connects, exchanges CI-V and releases the token on disconnect`() = test { radio, session ->
        assertTrue(session.open(radio).isSuccess)
        assertTrue(session.state.value is SessionState.Streaming)

        session.sendCiv(civ)
        eventually { radio.serial.received.any { it.payload.extractCivData()?.contentEquals(civ) == true } }

        runBlocking {
            val frame = async(start = CoroutineStart.UNDISPATCHED) { session.civCommands().first() }
            radio.serial.send(buildCivDataPkt(MockRadio.RADIO_ID, 1, 0, 0, civ))
            assertArrayEquals(civ, withTimeout(3_000) { frame.await() })
        }

        session.disconnect()
        assertEquals(SessionState.Idle, session.state.value)
        eventually { radio.control.received.any { it.tokenRequest == 0x01 } }
        eventually { radio.control.received.any { it.type == PacketType.DISCONNECT } }
    }

    @Test
    fun `reports a silent radio as lost connection and can reconnect`() = test(silenceMs = 700) { radio, session ->
        // Pings from the mock are absent, so silence starts right after the handshake.
        assertTrue(session.open(radio).isSuccess)
        radio.silent = true
        withTimeout(5_000) { session.state.first { it is SessionState.Error } }
        radio.silent = false
        assertTrue(session.open(radio).isSuccess)
    }

    @Test
    fun `bad credentials fail immediately with a readable message`() = test(MockRadio(loginError = -2)) { radio, session ->
        assertEquals("Wrong username or password", session.open(radio).exceptionOrNull()?.message)
        assertTrue(session.state.value is SessionState.Error)
    }

    @Test
    fun `cancelling connect returns to idle`() = test { radio, session ->
        radio.silent = true
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { session.open(radio) }
        session.state.first { it is SessionState.LoggingIn }
        job.cancelAndJoin()
        assertEquals(SessionState.Idle, session.state.value)
        radio.silent = false
        assertTrue(session.open(radio).isSuccess)
    }

    @Test
    fun `answers pings on all ports and retransmits on request`() = test { radio, session ->
        assertTrue(session.open(radio).isSuccess)
        for (port in listOf(radio.control, radio.serial, radio.audio)) {
            port.send(buildPingPkt(MockRadio.RADIO_ID, 77))
            eventually { port.received.any { it.isPingReply && it.sequence == 77 } }
        }

        session.sendCiv(civ)
        fun copies() = radio.serial.received.filter { it.payload.extractCivData() != null }
        eventually { copies().size == 1 }
        radio.serial.send(buildRetransmitPkt(MockRadio.RADIO_ID, copies().first().sequence, 0))
        eventually { copies().size == 2 }
        assertEquals(copies()[0], copies()[1])
    }

    @Test
    fun `tracked packets have no sequence gaps`() = test { radio, session ->
        assertTrue(session.open(radio).isSuccess)
        delay(1_500) // spans at least two pings
        val seqs = radio.control.received.filter { it.type == PacketType.DATA }.map { it.sequence }
        assertEquals((1..seqs.size).toList(), seqs)
    }

    @Test
    fun `logs out of a session left by a killed app before connecting`() = MockRadio().use { radio ->
        runBlocking(Dispatchers.Default) {
            val store = InMemorySessionStore()
            val first = Ic705Session(15_000, store)
            assertTrue(first.open(radio).isSuccess)
            val trace = store.load()
            val oldClient = radio.control.client
            first.disconnect()
            assertTrue("goodbye must use sequence 0", listOf(radio.control, radio.serial, radio.audio).all { port ->
                port.received.any { it.type == PacketType.DISCONNECT && it.sequence == 0 }
            })

            // As if the process had been killed, or the radio had missed the goodbye
            radio.staleClient = oldClient
            val second = Ic705Session(15_000, InMemorySessionStore(trace))
            withTimeout(5_000) { assertTrue(second.open(radio).isSuccess) }
            second.disconnect()
        }
    }

    @Test
    fun `reconnects at once after a clean disconnect`() = test { radio, session ->
        repeat(3) {
            withTimeout(5_000) { assertTrue(session.open(radio).isSuccess) }
            session.disconnect()
        }
        val ids = listOf(radio.control, radio.serial, radio.audio)
            .flatMap { it.received }.filter { it.type == PacketType.ARE_YOU_READY }.map { it.senderId }
        assertEquals("every stream of every connection needs its own id", 9, ids.toSet().size)
    }

    @Test
    fun `damaged session trace is ignored`() {
        assertEquals(null, SessionTrace.decode("host 1 2 x"))
        assertEquals(null, SessionTrace.decode(""))
        val trace = SessionTrace("10.0.0.1", -5, 1, listOf(StreamTrace(1, 2, 3, -4)))
        assertEquals(trace, SessionTrace.decode(trace.encode()))
    }
}
