package com.neccit.ic705remote.network.protocol

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DEFAULT_CONTROL_PORT = 50001
private const val IDLE_INTERVAL_MS = 100L
private const val TOKEN_RENEWAL_MS = 60_000L

class ControlChannel(
    private val host: String,
    senderId: Int,
    private val port: Int = DEFAULT_CONTROL_PORT,
    silenceTimeoutMs: Long = RADIO_SILENCE_TIMEOUT_MS,
) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    internal val stream = PacketStream(senderId, channel)
    internal val authHandler = AuthHandler(stream)
    private val pingManager = PingManager(stream, silenceTimeoutMs)

    val remoteId: Int get() = stream.remoteId
    var rigCivPort: Int = 0; private set
    var rigAudioPort: Int = 0; private set
    val rttMs: Float get() = pingManager.lastRttMs

    suspend fun connect(
        username: String,
        password: String,
        localCivPort: Int,
        localAudioPort: Int,
        sampleRate: Int,
    ) {
        try {
            withContext(Dispatchers.IO) {
                channel.open()
                channel.setRemote(host, port)
            }
            val result = authHandler.login(username, password, localCivPort, localAudioPort, sampleRate)
            rigCivPort = result.rigCivPort
            rigAudioPort = result.rigAudioPort
        } catch (e: Exception) {
            // Also reached on cancellation; release the radio's session slot either way.
            withContext(NonCancellable) { disconnect() }
            throw e
        }
    }

    /** Runs until [scope] is cancelled. [onDisconnect] is called at most once. */
    fun startKeepalive(scope: CoroutineScope, onDisconnect: () -> Unit) {
        pingManager.start(scope)
        scope.launch {
            while (isActive) {
                delay(IDLE_INTERVAL_MS)
                stream.sendIdle()
            }
        }
        scope.launch {
            while (isActive) {
                delay(TOKEN_RENEWAL_MS)
                authHandler.sendToken(TOKEN_RENEWAL)
            }
        }
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                // Must run on receive timeouts too: a vanished radio sends nothing at all.
                if (!pingManager.isHealthy) {
                    Log.w(TAG, "control: nothing heard from the radio, giving up")
                    onDisconnect()
                    break
                }
                val pkt = channel.receiveRaw()?.toIcomPacket() ?: continue
                pingManager.onRadioContact()
                when {
                    stream.handleMaintenance(pkt) -> Unit
                    pkt.isPingReply -> pingManager.onPingReply(pkt.sequence)
                    pkt.type == PacketType.DISCONNECT -> {
                        Log.w(TAG, "control: the radio closed the connection")
                        onDisconnect()
                        break
                    }
                }
            }
        }
    }

    suspend fun disconnect() {
        if (stream.remoteId != 0) {
            Log.d(TAG, "control: logging out")
            // Deleting the token frees the radio's single session slot immediately.
            authHandler.sendToken(TOKEN_DELETE)
            // Twice: if this one packet is lost, the radio refuses every new client.
            repeat(2) { stream.sendTracked { buildDisconnectPkt(stream.senderId, it, stream.remoteId) } }
        }
        channel.close()
    }
}
