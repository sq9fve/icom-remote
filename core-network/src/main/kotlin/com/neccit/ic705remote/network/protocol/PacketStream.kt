package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val HISTORY_SIZE = 256
private const val GOODBYE_REPEATS = 3
private const val GOODBYE_GAP_MS = 40L

/**
 * Sequencing shared by the control, serial and audio streams: numbers outgoing packets,
 * remembers recent ones, and answers the radio's pings and retransmit requests.
 */
class PacketStream(private val addressId: Int, val channel: UdpChannel) {
    /**
     * Our name for this stream: part of our address plus the local port, so it is new for every
     * connection. The radio ignores an id that has said goodbye for a while afterwards; a fixed one
     * made every reconnect fail until the radio was restarted. Valid once the channel is open.
     */
    val senderId: Int get() = (addressId shl 16) or (channel.localPort and 0xFFFF)

    @Volatile var remoteId: Int = 0

    private val seqTracker = SequenceTracker(start = 1)
    private val sendLock = Mutex()
    private val history = arrayOfNulls<ByteArray>(HISTORY_SIZE)
    private val historySeq = IntArray(HISTORY_SIZE) { -1 }

    /** Sends a packet with the next sequence number; the lock keeps wire order equal to sequence order. */
    suspend fun sendTracked(build: (seq: Int) -> IcomPacket) = sendLock.withLock {
        val seq = seqTracker.next()
        val bytes = build(seq).toBytes()
        history[seq % HISTORY_SIZE] = bytes
        historySeq[seq % HISTORY_SIZE] = seq
        channel.send(bytes)
    }

    suspend fun sendIdle() = sendTracked { buildIdlePkt(senderId, it, remoteId) }

    /**
     * Ends this stream. The radio wants sequence number 0 here, outside the tracked numbering, and
     * keeps refusing new clients if it misses the packet - hence the repeats.
     */
    suspend fun sayGoodbye() = repeat(GOODBYE_REPEATS) {
        channel.sendPacket(buildDisconnectPkt(senderId, 0, remoteId))
        delay(GOODBYE_GAP_MS)
    }

    suspend fun requestRetransmit(missing: List<Int>) {
        missing.forEach { channel.sendPacket(buildRetransmitPkt(senderId, it, remoteId)) }
    }

    /** Handles ping and retransmit requests. Returns true if [pkt] needs no further processing. */
    suspend fun handleMaintenance(pkt: IcomPacket): Boolean = when {
        pkt.type == PacketType.PING && !pkt.isPingReply -> {
            val time = if (pkt.payload.size >= 5) pkt.payload.copyOfRange(1, 5) else ByteArray(4)
            channel.sendPacket(buildPingReplyPkt(senderId, remoteId, pkt.sequence, time))
            true
        }
        pkt.type == PacketType.RETRANSMIT -> {
            pkt.requestedSequences().forEach { resend(it) }
            true
        }
        else -> false
    }

    private suspend fun resend(seq: Int) {
        val bytes = sendLock.withLock {
            if (historySeq[seq % HISTORY_SIZE] == seq) history[seq % HISTORY_SIZE] else null
        }
        // For packets we no longer hold, an idle with the same number stops the radio asking again.
        channel.send(bytes ?: buildIdlePkt(senderId, seq, remoteId).toBytes())
    }
}

val IcomPacket.isPingReply: Boolean
    get() = type == PacketType.PING && payload.isNotEmpty() && payload[0].toInt() != 0

/** One sequence number in the header, or a list of little-endian shorts in the payload. */
fun IcomPacket.requestedSequences(): List<Int> {
    if (payload.size < 2) return listOf(sequence)
    return (0 until payload.size / 2).map { i ->
        (payload[i * 2].toInt() and 0xFF) or ((payload[i * 2 + 1].toInt() and 0xFF) shl 8)
    }.distinct()
}
