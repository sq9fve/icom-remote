package com.neccit.ic705remote.audio

import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs

const val MIN_JITTER_MS = 20
const val MAX_JITTER_MS = 300
const val DEFAULT_JITTER_MS = 60

/** Buffered audio beyond the target by more than this is dropped, so latency can't creep up. */
private const val MAX_EXCESS_MS = 120

/**
 * Smooths out network jitter. Playback starts once [targetMs] of audio is queued and re-buffers
 * after an underrun. The target grows with measured jitter but never falls below the user's setting.
 */
class JitterBuffer(private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val queue = ArrayDeque<ShortArray>()

    private var sampleRate = 16000
    private var baseTargetMs = DEFAULT_JITTER_MS
    private var queuedSamples = 0
    private var buffering = true
    private var lastArrivalMs = -1L
    private var jitterMs = 0f

    val targetMs: Int get() = lock.withLock { target() }
    val bufferedMs: Int get() = lock.withLock { toMs(queuedSamples) }

    fun configure(sampleRate: Int, targetMs: Int) = lock.withLock {
        this.sampleRate = sampleRate
        baseTargetMs = targetMs.coerceIn(MIN_JITTER_MS, MAX_JITTER_MS)
        reset()
    }

    fun push(samples: ShortArray) {
        if (samples.isEmpty()) return
        lock.withLock {
            val now = clockMs()
            if (lastArrivalMs >= 0) {
                val deviation = abs(now - lastArrivalMs - toMs(samples.size)).toFloat()
                jitterMs += (deviation - jitterMs) * 0.05f
            }
            lastArrivalMs = now

            queue.addLast(samples)
            queuedSamples += samples.size
            if (toMs(queuedSamples) > target() + MAX_EXCESS_MS) {
                while (queue.size > 1 && toMs(queuedSamples) > target()) queuedSamples -= queue.removeFirst().size
            }
            changed.signalAll()
        }
    }

    /** Blocks up to [timeoutMs]; null means there is nothing to play yet. */
    fun pull(timeoutMs: Long = 50): ShortArray? = lock.withLock {
        var remaining = timeoutMs * 1_000_000
        while (!ready()) {
            if (remaining <= 0) {
                if (queue.isEmpty()) buffering = true
                return null
            }
            remaining = changed.awaitNanos(remaining)
        }
        buffering = false
        queue.removeFirst().also { queuedSamples -= it.size }
    }

    fun clear() = lock.withLock { reset() }

    private fun ready() = queue.isNotEmpty() && (!buffering || toMs(queuedSamples) >= target())
    private fun target() = maxOf(baseTargetMs, (jitterMs * 2).toInt()).coerceAtMost(MAX_JITTER_MS)
    private fun toMs(samples: Int) = samples * 1000 / sampleRate

    private fun reset() {
        queue.clear()
        queuedSamples = 0
        buffering = true
        lastArrivalMs = -1
        jitterMs = 0f
    }
}
