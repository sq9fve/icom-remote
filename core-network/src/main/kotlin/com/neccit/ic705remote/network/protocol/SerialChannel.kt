package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SerialChannel(private val senderId: Int) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    private val seqTracker = SequenceTracker()
    private val inboundChecker = InboundSequenceChecker()
    private val authHandler = AuthHandler(senderId, seqTracker)

    private val _civFrames = MutableSharedFlow<ByteArray>(replay = 0, extraBufferCapacity = 128)
    val civFrames: SharedFlow<ByteArray> = _civFrames

    private var remoteId: Int = 0
    private var civSeq = 0
    private var receiveJob: Job? = null
    private var idleJob: Job? = null

    val localPort: Int get() = channel.localPort

    fun open() = channel.open()

    suspend fun connect(host: String, rigCivPort: Int, knownRemoteId: Int) {
        channel.setRemote(host, rigCivPort)
        remoteId = authHandler.connectSecondaryPort(channel, knownRemoteId)
        channel.sendPacket(buildOpenClosePkt(senderId, seqTracker.next(), remoteId, civSeq++, open = true))
    }

    fun startReceiving(scope: CoroutineScope) {
        receiveJob = scope.launch(Dispatchers.IO) {
            val civBuffer = mutableListOf<Byte>()
            while (isActive) {
                val raw = channel.receiveRaw() ?: continue
                val pkt = raw.toIcomPacket() ?: continue
                when (pkt.type) {
                    PacketType.DATA -> {
                        val missing = inboundChecker.onReceive(pkt.sequence)
                        if (missing.isNotEmpty()) {
                            channel.sendPacket(buildRetransmitPkt(senderId, seqTracker.next(), remoteId, missing))
                        }
                        val civData = pkt.payload.extractCivData() ?: continue
                        parseCivFrames(civData, civBuffer)
                    }
                    PacketType.PING -> {
                        val payload = pkt.payload
                        val time = if (payload.size >= 5) payload.copyOfRange(1, 5) else byteArrayOf(0, 0, 0, 0)
                        channel.sendPacket(buildPingReplyPkt(senderId, remoteId, pkt.sequence, time))
                    }
                }
            }
        }
        idleJob = scope.launch {
            while (isActive) {
                delay(100)
                channel.sendPacket(buildIdlePkt(senderId, seqTracker.next(), remoteId))
            }
        }
    }

    suspend fun sendCivFrame(civBytes: ByteArray) {
        channel.sendPacket(buildCivDataPkt(senderId, seqTracker.next(), remoteId, civSeq++, civBytes))
    }

    suspend fun disconnect() {
        channel.sendPacket(buildOpenClosePkt(senderId, seqTracker.next(), remoteId, civSeq++, open = false))
        channel.sendPacket(buildDisconnectPkt(senderId, seqTracker.next(), remoteId))
        receiveJob?.cancel()
        idleJob?.cancel()
        channel.close()
    }

    private fun parseCivFrames(data: ByteArray, buffer: MutableList<Byte>) {
        for (b in data) {
            buffer.add(b)
            if (b == 0xFD.toByte() && buffer.size >= 5) {
                val frame = buffer.toByteArray()
                buffer.clear()
                if (frame[0] == 0xFE.toByte() && frame[1] == 0xFE.toByte()) {
                    _civFrames.tryEmit(frame)
                }
            }
            if (buffer.size > 256) buffer.clear()
        }
    }
}
