package com.neccit.ic705remote.network.protocol

import com.neccit.ic705remote.network.model.AudioCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AudioChannel(private val senderId: Int) {
    private val channel = UdpChannel(receiveTimeoutMs = 500)
    private val seqTracker = SequenceTracker()
    private val authHandler = AuthHandler(senderId, seqTracker)

    private val _rxAudio = MutableSharedFlow<ByteArray>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val rxAudio: SharedFlow<ByteArray> = _rxAudio

    val negotiatedCodec: AudioCodec = AudioCodec.LPCM_16BIT_16KHZ

    private var remoteId: Int = 0
    private var audioSeq = 0
    private var receiveJob: Job? = null
    private var idleJob: Job? = null

    val localPort: Int get() = channel.localPort

    fun open() = channel.open()

    suspend fun connect(host: String, rigAudioPort: Int, knownRemoteId: Int) {
        channel.setRemote(host, rigAudioPort)
        remoteId = authHandler.connectSecondaryPort(channel, knownRemoteId)
    }

    fun startReceiving(scope: CoroutineScope) {
        receiveJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val raw = channel.receiveRaw() ?: continue
                val pkt = raw.toIcomPacket() ?: continue
                if (pkt.type != PacketType.DATA) continue
                val audioData = pkt.payload.extractAudioData() ?: continue
                _rxAudio.tryEmit(audioData)
            }
        }
        idleJob = scope.launch {
            while (isActive) {
                delay(100)
                channel.sendPacket(buildIdlePkt(senderId, seqTracker.next(), remoteId))
            }
        }
    }

    suspend fun sendTxAudio(pcmBytes: ByteArray) {
        channel.sendPacket(buildAudioPkt(senderId, seqTracker.next(), remoteId, audioSeq++, pcmBytes))
    }

    suspend fun disconnect() {
        channel.sendPacket(buildDisconnectPkt(senderId, seqTracker.next(), remoteId))
        receiveJob?.cancel()
        idleJob?.cancel()
        channel.close()
    }
}
