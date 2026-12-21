package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 16-bit little-endian mono PCM in both directions. */
class AudioChannel(senderId: Int) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    internal val stream = PacketStream(senderId, channel)
    private val audioSeq = SequenceTracker()

    private val _rxAudio = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rxAudio: SharedFlow<ByteArray> = _rxAudio

    val localPort: Int get() = channel.localPort

    fun open() = channel.open()

    suspend fun connect(host: String, rigAudioPort: Int, knownRemoteId: Int) {
        channel.setRemote(host, rigAudioPort)
        AuthHandler(stream).connectSecondaryPort(knownRemoteId)
    }

    fun startReceiving(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                val pkt = channel.receiveRaw()?.toIcomPacket() ?: continue
                if (stream.handleMaintenance(pkt) || pkt.type != PacketType.DATA) continue
                pkt.payload.extractAudioData()?.let { _rxAudio.tryEmit(it) }
            }
        }
        scope.launch {
            while (isActive) {
                delay(100)
                stream.sendIdle()
            }
        }
    }

    suspend fun sendTxAudio(pcmBytes: ByteArray) = stream.sendTracked {
        buildAudioPkt(stream.senderId, it, stream.remoteId, audioSeq.next(), pcmBytes)
    }

    suspend fun disconnect() {
        if (stream.remoteId != 0) {
            stream.sendTracked { buildDisconnectPkt(stream.senderId, it, stream.remoteId) }
        }
        channel.close()
    }
}
