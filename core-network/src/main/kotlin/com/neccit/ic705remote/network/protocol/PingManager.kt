package com.neccit.ic705remote.network.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

private const val PING_INTERVAL_MS = 1000L
private const val IDLE_INTERVAL_MS = 100L
private const val PING_TIMEOUT_MS = 3000L
private const val RADIO_SILENCE_TIMEOUT_MS = 15_000L

class PingManager(
    private val senderId: Int,
    private val remoteId: Int,
    private val seqTracker: SequenceTracker,
    private val channel: UdpChannel,
) {
    private val pingTimes = ConcurrentHashMap<Int, Long>()
    var lastRttMs: Float = 0f
        private set

    // Updated whenever any packet arrives from the radio (ping request, reply, idle, etc.)
    @Volatile private var lastHeardFromRadioMs: Long = System.currentTimeMillis()

    private var pingJob: Job? = null
    private var idleJob: Job? = null

    fun start(scope: CoroutineScope) {
        pingJob = scope.launch {
            while (isActive) {
                val seq = seqTracker.next()
                pingTimes[seq] = System.currentTimeMillis()
                channel.sendPacket(buildPingPkt(senderId, seq, remoteId))
                delay(PING_INTERVAL_MS)
                // Clean up stale entries but don't use them for health — radio may not reply to our pings
                val now = System.currentTimeMillis()
                pingTimes.entries.removeIf { now - it.value > PING_TIMEOUT_MS }
            }
        }
        idleJob = scope.launch {
            while (isActive) {
                delay(IDLE_INTERVAL_MS)
                channel.sendPacket(buildIdlePkt(senderId, seqTracker.next(), remoteId))
            }
        }
    }

    fun stop() {
        pingJob?.cancel()
        idleJob?.cancel()
        pingJob = null
        idleJob = null
    }

    /** Called when the radio replies to one of our outgoing pings. */
    fun onPingReply(seq: Int) {
        val sentAt = pingTimes.remove(seq) ?: return
        val rtt = (System.currentTimeMillis() - sentAt).toFloat()
        lastRttMs = lastRttMs * 0.875f + rtt * 0.125f
        lastHeardFromRadioMs = System.currentTimeMillis()
    }

    /** Called whenever ANY packet (ping request, idle, etc.) arrives from the radio. */
    fun onRadioContact() {
        lastHeardFromRadioMs = System.currentTimeMillis()
    }

    // Healthy as long as we heard something from the radio in the last 15 seconds.
    // Radio sends ping requests to us ~every second, so 15s means ~15 missed pings.
    val isHealthy: Boolean get() = System.currentTimeMillis() - lastHeardFromRadioMs < RADIO_SILENCE_TIMEOUT_MS
}
