package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.protocol.IcomPacket
import com.neccit.ic705remote.network.protocol.PacketSize
import com.neccit.ic705remote.network.protocol.PacketType
import com.neccit.ic705remote.network.protocol.putBEInt
import com.neccit.ic705remote.network.protocol.putBEShort
import com.neccit.ic705remote.network.protocol.toIcomPacket
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.SocketAddress
import java.net.SocketException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Loopback stand-in for the radio: full login handshake plus the serial and audio ports. */
class MockRadio(private val loginError: Int = 0) : AutoCloseable {
    inner class Port(private val onPacket: Port.(IcomPacket) -> Unit) {
        val socket = DatagramSocket(0)
        val received = CopyOnWriteArrayList<IcomPacket>()
        @Volatile var client: SocketAddress? = null

        init {
            thread(isDaemon = true) {
                val dp = DatagramPacket(ByteArray(1500), 1500)
                while (true) {
                    dp.length = 1500
                    try { socket.receive(dp) } catch (_: SocketException) { break }
                    val pkt = dp.data.copyOf(dp.length).toIcomPacket() ?: continue
                    client = dp.socketAddress
                    received += pkt
                    if (!silent) onPacket(pkt)
                }
            }
        }

        fun send(pkt: IcomPacket) {
            val bytes = pkt.toBytes()
            socket.send(DatagramPacket(bytes, bytes.size, client!!))
        }

        private val retiredIds = CopyOnWriteArrayList<Int>()

        /** Like the real radio, ignores a client id that has already said goodbye. */
        fun handshake(pkt: IcomPacket) {
            if (pkt.type == PacketType.DISCONNECT) retiredIds += pkt.senderId
            if (pkt.senderId in retiredIds) return
            when (pkt.type) {
                PacketType.ARE_YOU_THERE -> send(IcomPacket(PacketType.I_AM_HERE, 0, RADIO_ID, pkt.senderId))
                PacketType.ARE_YOU_READY -> send(IcomPacket(PacketType.I_AM_READY, 1, RADIO_ID, pkt.senderId))
            }
        }
    }

    @Volatile var silent = false

    /** Like the real radio: while set, everybody else is ignored until this client says goodbye. */
    @Volatile var staleClient: SocketAddress? = null

    val serial = Port { handshake(it) }
    val audio = Port { handshake(it) }
    val control: Port = Port port@{ pkt ->
        staleClient?.let {
            if (client == it && pkt.type == PacketType.DISCONNECT && pkt.sequence == 0) staleClient = null
            return@port
        }
        handshake(pkt)
        if (pkt.type == PacketType.DATA) when (pkt.totalSize) {
            PacketSize.LOGIN -> reply(PacketSize.LOGIN_RESP) { putBEInt(12, TOKEN); putBEInt(32, loginError) }
            PacketSize.TOKEN -> when (pkt.payload[5].toInt()) {
                0x02 -> reply(PacketSize.CONN_INFO) { "IC-705".toByteArray().copyInto(this, 48) }
                0x01 -> reply(PacketSize.TOKEN) { this[5] = 0x01 }
            }
            PacketSize.CONN_INFO -> reply(PacketSize.STATUS) {
                putBEShort(50, serial.socket.localPort)
                putBEShort(54, audio.socket.localPort)
            }
        }
    }

    val controlPort: Int get() = control.socket.localPort

    private fun Port.reply(size: Int, fill: ByteArray.() -> Unit) =
        send(IcomPacket(PacketType.DATA, 1, RADIO_ID, 0, ByteArray(size - 16).apply(fill)))

    override fun close() {
        listOf(control, serial, audio).forEach { it.socket.close() }
    }

    companion object {
        const val RADIO_ID = 0xCAFE
        const val TOKEN = 0x12345678
    }
}
