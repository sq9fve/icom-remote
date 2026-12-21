package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.io.IOException

private const val MAX_PACKET_SIZE = 1500

class UdpChannel(private val receiveTimeoutMs: Int = 500) {
    private var socket: DatagramSocket? = null
    private var remoteAddr: InetAddress? = null
    private var remotePort: Int = 0

    val localPort: Int get() = socket?.localPort ?: 0

    fun open() {
        socket?.close()
        socket = DatagramSocket().apply { soTimeout = receiveTimeoutMs }
    }

    fun setRemote(host: String, port: Int) {
        remoteAddr = InetAddress.getByName(host)
        remotePort = port
    }

    fun close() {
        socket?.close()
        socket = null
    }

    suspend fun send(data: ByteArray) = withContext(Dispatchers.IO) {
        val s = socket ?: return@withContext
        val addr = remoteAddr ?: return@withContext
        val dp = DatagramPacket(data, data.size, addr, remotePort)
        try {
            s.send(dp)
        } catch (_: IOException) {
            // Transient network error (ENETUNREACH, EBADF on close, etc.)
            // PingManager liveness check will handle genuine disconnects
        }
    }

    suspend fun sendPacket(pkt: IcomPacket) = send(pkt.toBytes())

    suspend fun receiveRaw(): ByteArray? = withContext(Dispatchers.IO) {
        val s = socket ?: return@withContext null
        val buf = ByteArray(MAX_PACKET_SIZE)
        val dp = DatagramPacket(buf, buf.size)
        try {
            s.receive(dp)
            buf.copyOf(dp.length)
        } catch (_: IOException) {
            null  // covers SocketTimeoutException and SocketException (e.g. EBADF on close)
        }
    }

    fun incomingPackets(): Flow<IcomPacket> = flow {
        while (true) {
            val raw = receiveRaw() ?: continue
            val pkt = raw.toIcomPacket() ?: continue
            emit(pkt)
        }
    }.flowOn(Dispatchers.IO)
}
