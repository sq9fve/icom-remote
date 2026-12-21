package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** CI-V frames tunnelled over UDP. */
class SerialChannel(senderId: Int) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    internal val stream = PacketStream(senderId, channel)
    private val inboundChecker = InboundSequenceChecker()
    private val assembler = CivFrameAssembler()
    private val civSeq = SequenceTracker()

    private val _civFrames = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val civFrames: SharedFlow<ByteArray> = _civFrames

    val localPort: Int get() = channel.localPort

    fun open() = channel.open()

    suspend fun connect(host: String, rigCivPort: Int, knownRemoteId: Int) {
        channel.setRemote(host, rigCivPort)
        AuthHandler(stream).connectSecondaryPort(knownRemoteId)
        sendOpenClose(open = true)
    }

    fun startReceiving(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val pkt = channel.receiveRaw()?.toIcomPacket() ?: continue
                if (stream.handleMaintenance(pkt) || pkt.type != PacketType.DATA) continue
                val missing = inboundChecker.onReceive(pkt.sequence)
                if (missing.isNotEmpty()) stream.requestRetransmit(missing)
                pkt.payload.extractCivData()?.let { civ ->
                    assembler.feed(civ) { frame -> _civFrames.tryEmit(frame) }
                }
            }
        }
        scope.launch {
            while (isActive) {
                delay(100)
                stream.sendIdle()
            }
        }
    }

    suspend fun sendCivFrame(civBytes: ByteArray) = stream.sendTracked {
        buildCivDataPkt(stream.senderId, it, stream.remoteId, civSeq.next(), civBytes)
    }

    suspend fun disconnect() {
        if (stream.remoteId != 0) {
            sendOpenClose(open = false)
            stream.sendTracked { buildDisconnectPkt(stream.senderId, it, stream.remoteId) }
        }
        channel.close()
    }

    private suspend fun sendOpenClose(open: Boolean) = stream.sendTracked {
        buildOpenClosePkt(stream.senderId, it, stream.remoteId, civSeq.next(), open)
    }
}
