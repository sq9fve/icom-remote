package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private const val PING_INTERVAL_MS = 1000L
private const val PING_TIMEOUT_MS = 3000L
const val RADIO_SILENCE_TIMEOUT_MS = 15_000L

private fun nowMs() = System.nanoTime() / 1_000_000

class PingManager(
    private val stream: PacketStream,
    private val silenceTimeoutMs: Long = RADIO_SILENCE_TIMEOUT_MS,
) {
    // Pings are numbered separately: taking numbers from the tracked sequence would look like
    // lost packets to the radio.
    private val pingSeq = SequenceTracker()
    private val pingTimes = ConcurrentHashMap<Int, Long>()

    @Volatile var lastRttMs: Float = 0f
        private set

    @Volatile private var lastHeardMs: Long = nowMs()

    fun start(scope: CoroutineScope) {
        lastHeardMs = nowMs()
        scope.launch {
            while (isActive) {
                val seq = pingSeq.next()
                pingTimes[seq] = nowMs()
                stream.channel.sendPacket(buildPingPkt(stream.senderId, seq, stream.remoteId))
                delay(PING_INTERVAL_MS)
                val now = nowMs()
                pingTimes.entries.removeIf { now - it.value > PING_TIMEOUT_MS }
            }
        }
    }

    /** Called when the radio replies to one of our outgoing pings. */
    fun onPingReply(seq: Int) {
        val sentAt = pingTimes.remove(seq) ?: return
        val rtt = (nowMs() - sentAt).toFloat()
        lastRttMs = if (lastRttMs == 0f) rtt else lastRttMs * 0.875f + rtt * 0.125f
    }

    /** Called whenever any packet arrives from the radio. */
    fun onRadioContact() {
        lastHeardMs = nowMs()
    }

    val isHealthy: Boolean get() = nowMs() - lastHeardMs < silenceTimeoutMs
}
