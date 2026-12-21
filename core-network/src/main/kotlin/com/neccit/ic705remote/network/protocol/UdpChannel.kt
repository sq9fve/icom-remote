package com.neccit.ic705remote.network.protocol

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

private const val MAX_PACKET_SIZE = 1500
private const val ERROR_BACKOFF_MS = 50L

/** Thin UDP socket wrapper. Supports any number of senders but only one reader at a time. */
class UdpChannel(private val receiveTimeoutMs: Int = 500) {
    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var remoteAddr: InetAddress? = null
    @Volatile private var remotePort: Int = 0

    private val rxPacket = DatagramPacket(ByteArray(MAX_PACKET_SIZE), MAX_PACKET_SIZE)

    val remote: String get() = "${remoteAddr?.hostAddress}:$remotePort"
    val localPort: Int get() = socket?.localPort ?: 0

    /** [localPort] 0 picks a free one. */
    fun open(localPort: Int = 0) {
        socket?.close()
        socket = DatagramSocket(localPort).apply { soTimeout = receiveTimeoutMs }
    }

    fun setRemote(host: String, port: Int) {
        remoteAddr = InetAddress.getByName(host)
        remotePort = port
    }

    fun close() {
        socket?.close()
        socket = null
    }

    suspend fun send(data: ByteArray) {
        withContext(Dispatchers.IO) {
            val s = socket ?: return@withContext
            val addr = remoteAddr ?: return@withContext
            try {
                s.send(DatagramPacket(data, data.size, addr, remotePort))
            } catch (e: IOException) {
                // Usually transient; PingManager's silence check detects real disconnects.
                Log.w(TAG, "send to $addr:$remotePort failed: ${e.message}")
            }
        }
    }

    suspend fun sendPacket(pkt: IcomPacket) = send(pkt.toBytes())

    /** Returns the next datagram from the radio, or null on timeout, error or foreign sender. */
    suspend fun receiveRaw(): ByteArray? = withContext(Dispatchers.IO) {
        val s = socket
        if (s == null) {
            delay(ERROR_BACKOFF_MS)
            return@withContext null
        }
        try {
            rxPacket.length = MAX_PACKET_SIZE
            s.receive(rxPacket)
            val expected = remoteAddr
            if (expected != null && rxPacket.address != expected) {
                Log.w(TAG, "ignored a packet from ${rxPacket.address}, expected $expected")
                null
            } else {
                rxPacket.data.copyOf(rxPacket.length)
            }
        } catch (_: SocketTimeoutException) {
            null
        } catch (_: IOException) {
            // A dead socket fails instantly - back off so read loops don't spin the CPU.
            delay(ERROR_BACKOFF_MS)
            null
        }
    }
}
