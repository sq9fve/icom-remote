package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val CONTROL_PORT = 50001

class ControlChannel(
    private val host: String,
    private val senderId: Int,
) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    private val seqTracker = SequenceTracker()
    private val authHandler = AuthHandler(senderId, seqTracker)
    private var pingManager: PingManager? = null
    private var receiveJob: Job? = null
    private var scope: CoroutineScope? = null

    var remoteId: Int = 0; private set
    var token: Int = 0; private set
    var rigCivPort: Int = 0; private set
    var rigAudioPort: Int = 0; private set

    suspend fun connect(
        username: String,
        password: String,
        localCivPort: Int,
        localAudioPort: Int,
    ) {
        channel.open()
        channel.setRemote(host, CONTROL_PORT)
        try {
            val result = authHandler.login(channel, username, password, localCivPort, localAudioPort)
            remoteId = result.remoteId
            token = result.token
            rigCivPort = result.rigCivPort
            rigAudioPort = result.rigAudioPort
        } catch (e: Exception) {
            channel.close()
            throw e
        }
    }

    fun startKeepalive(parentScope: CoroutineScope, onDisconnect: () -> Unit) {
        val job = SupervisorJob(parentScope.coroutineContext[Job])
        scope = CoroutineScope(parentScope.coroutineContext + job)
        val pm = PingManager(senderId, remoteId, seqTracker, channel)
        pingManager = pm
        pm.start(scope!!)

        receiveJob = scope!!.launch(Dispatchers.IO) {
            while (isActive) {
                val raw = channel.receiveRaw() ?: continue
                val pkt = raw.toIcomPacket() ?: continue
                pm.onRadioContact()
                when (pkt.type) {
                    PacketType.PING -> {
                        val reply = pkt.payload.getOrNull(0)?.toInt()?.and(0xFF) ?: 0
                        if (reply == 0x00) {
                            // Radio pinged us — must echo back
                            val time = if (pkt.payload.size >= 5) pkt.payload.copyOfRange(1, 5) else byteArrayOf(0,0,0,0)
                            channel.sendPacket(buildPingReplyPkt(senderId, remoteId, pkt.sequence, time))
                        } else {
                            pm.onPingReply(pkt.sequence)
                        }
                    }
                    PacketType.DISCONNECT -> { onDisconnect(); break }
                }
                if (!pm.isHealthy) { onDisconnect(); break }
            }
        }
    }

    suspend fun disconnect() {
        channel.sendPacket(buildDisconnectPkt(senderId, seqTracker.next(), remoteId))
        pingManager?.stop()
        receiveJob?.cancelAndJoin()
        channel.close()
    }

    val rttMs: Float get() = pingManager?.lastRttMs ?: 0f
}
