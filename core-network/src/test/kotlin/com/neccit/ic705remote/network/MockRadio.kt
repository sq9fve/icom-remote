package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.protocol.IcomPacket
import com.neccit.ic705remote.network.protocol.PacketSize
import com.neccit.ic705remote.network.protocol.PacketType
import com.neccit.ic705remote.network.protocol.SequenceTracker
import com.neccit.ic705remote.network.protocol.buildIAmHerePkt
import com.neccit.ic705remote.network.protocol.getBEInt
import com.neccit.ic705remote.network.protocol.putBEInt
import com.neccit.ic705remote.network.protocol.toIcomPacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

// Minimal mock radio for unit testing the Icom handshake.
class MockRadio(private val tokenToIssue: Int = 0x12345678) {
    private val controlSocket = DatagramSocket(50001)

    private val seqCtrl = SequenceTracker()

    private val scope = CoroutineScope(Dispatchers.IO)
    private var jobs: List<Job> = emptyList()

    var connectedClientAddr: InetAddress? = null

    fun start() {
        jobs = listOf(scope.launch { serveControl() })
    }

    suspend fun stop() {
        jobs.forEach { it.cancelAndJoin() }
        controlSocket.close()
    }

    private fun serveControl() {
        val buf = ByteArray(1500)
        while (!controlSocket.isClosed) {
            val dp = DatagramPacket(buf, buf.size)
            try { controlSocket.receive(dp) } catch (_: Exception) { break }
            val data = buf.copyOf(dp.length)
            val pkt = data.toIcomPacket() ?: continue
            val addr = dp.address
            val port = dp.port
            connectedClientAddr = addr

            when {
                pkt.type == PacketType.ARE_YOU_THERE ->
                    sendTo(controlSocket,
                        buildIAmHerePkt(RADIO_ID, seqCtrl.next(), pkt.senderId), addr, port)

                pkt.type == PacketType.ARE_YOU_READY ->
                    sendTo(controlSocket,
                        IcomPacket(PacketType.I_AM_READY, seqCtrl.next(),
                            senderId = RADIO_ID, remoteId = pkt.senderId), addr, port)

                pkt.type == PacketType.DATA && pkt.totalSize == PacketSize.LOGIN -> {
                    // Send LOGIN_RESPONSE with token
                    val p = ByteArray(PacketSize.LOGIN_RESP - 16)
                    p.putBEInt(12, tokenToIssue)  // token at payload offset 12
                    // authOK: leave payload offset 32 as 0
                    sendTo(controlSocket,
                        IcomPacket(PacketType.DATA, seqCtrl.next(),
                            senderId = RADIO_ID, remoteId = pkt.senderId, payload = p), addr, port)
                }

                pkt.type == PacketType.DISCONNECT -> return
            }
        }
    }

    private fun sendTo(socket: DatagramSocket, pkt: IcomPacket, addr: InetAddress, port: Int) {
        val bytes = pkt.toBytes()
        socket.send(DatagramPacket(bytes, bytes.size, addr, port))
    }

    companion object {
        private const val RADIO_ID = 0x0000CAFE.toInt()
    }
}
