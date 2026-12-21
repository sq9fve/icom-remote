package com.neccit.ic705remote.network

import android.util.Log
import com.neccit.ic705remote.network.protocol.PacketStream
import com.neccit.ic705remote.network.protocol.TAG
import com.neccit.ic705remote.network.protocol.TOKEN_DELETE
import com.neccit.ic705remote.network.protocol.UdpChannel
import com.neccit.ic705remote.network.protocol.buildDisconnectPkt
import com.neccit.ic705remote.network.protocol.buildTokenPkt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

/** Persists one line of text describing the latest session; survives the process being killed. */
interface SessionStore {
    fun load(): String?
    fun save(session: String)
}

internal class InMemorySessionStore(private var value: String? = null) : SessionStore {
    override fun load() = value
    override fun save(session: String) { value = session }
}

/** One UDP stream as the radio knows it. */
internal data class StreamTrace(val localPort: Int, val remotePort: Int, val senderId: Int, val remoteId: Int)

/**
 * What is needed to log out of a session that this process no longer has. The radio accepts a
 * single client and stays silent to everybody else until that one says goodbye - which an app
 * killed by the system or by an update never does.
 */
internal data class SessionTrace(
    val host: String,
    val localToken: Int,
    val rigToken: Int,
    val streams: List<StreamTrace>, // control first
) {
    fun encode(): String = (listOf(host, localToken, rigToken) +
        streams.flatMap { listOf(it.localPort, it.remotePort, it.senderId, it.remoteId) }).joinToString(" ")

    /** The radio identifies a client by address and port, so this must use the old local ports. */
    suspend fun logOut() = withContext(Dispatchers.IO) {
        Log.d(TAG, "connect: saying goodbye to the previous session again")
        streams.reversed().forEach { s ->
            val channel = UdpChannel()
            try {
                channel.open(s.localPort)
                channel.setRemote(host, s.remotePort)
                val isControl = s === streams.first()
                repeat(LOGOUT_REPEATS) { i ->
                    if (isControl) channel.sendPacket(
                        buildTokenPkt(s.senderId, i, s.remoteId, TOKEN_DELETE, i, localToken, rigToken)
                    )
                    channel.sendPacket(buildDisconnectPkt(s.senderId, 0, s.remoteId))
                    delay(LOGOUT_GAP_MS)
                }
            } catch (e: IOException) {
                Log.w(TAG, "connect: could not close old port ${s.localPort}", e)
            } finally {
                channel.close()
            }
        }
        delay(SETTLE_MS)
    }

    companion object {
        private const val LOGOUT_REPEATS = 2
        private const val LOGOUT_GAP_MS = 50L
        private const val SETTLE_MS = 300L

        fun decode(text: String): SessionTrace? {
            val parts = text.split(' ')
            val n = parts.drop(1).map { it.toIntOrNull() ?: return null }
            if (n.size < 6 || n.size % 4 != 2) return null
            return SessionTrace(parts[0], n[0], n[1], n.drop(2).chunked(4) { StreamTrace(it[0], it[1], it[2], it[3]) })
        }
    }
}

internal fun PacketStream.trace(remotePort: Int) = StreamTrace(channel.localPort, remotePort, senderId, remoteId)
