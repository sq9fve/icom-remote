package com.neccit.ic705remote.audio

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val SAMPLE_RATE = 16000
private const val FRAME_MS = 20
private const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000
private const val MIN_TARGET_MS = 20
private const val MAX_TARGET_MS = 200
private const val DEFAULT_TARGET_MS = 60

class JitterBuffer(
    private val sampleRate: Int = SAMPLE_RATE,
    private val channelCount: Int = 1,
    initialTargetMs: Int = DEFAULT_TARGET_MS,
) {
    var targetMs: Int = initialTargetMs
        private set

    private val frameSamples = sampleRate * FRAME_MS / 1000 * channelCount
    private val bufferCapacity = MAX_TARGET_MS / FRAME_MS * 4
    private val queue = ArrayBlockingQueue<ShortArray>(bufferCapacity)

    private var lastArrivalMs = 0L
    private var jitterEstimateMs = 0f
    private var underrunCount = 0
    private var overrunCount = 0

    fun push(samples: ShortArray) {
        val now = System.currentTimeMillis()
        if (lastArrivalMs > 0) {
            val interval = (now - lastArrivalMs).toFloat()
            val expectedInterval = (frameSamples.toFloat() / (sampleRate * channelCount)) * 1000f
            val jitter = abs(interval - expectedInterval)
            jitterEstimateMs = jitterEstimateMs * 0.9f + jitter * 0.1f
            adaptTarget()
        }
        lastArrivalMs = now
        if (!queue.offer(samples)) overrunCount++
    }

    fun pull(timeoutMs: Long = 50): ShortArray? {
        val result = queue.poll(timeoutMs, TimeUnit.MILLISECONDS)
        if (result == null) underrunCount++
        return result
    }

    fun bufferedMs(): Int = (queue.size * FRAME_MS)

    fun clear() {
        queue.clear()
        underrunCount = 0
        overrunCount = 0
    }

    private fun adaptTarget() {
        val desired = (jitterEstimateMs * 2).toInt().coerceIn(MIN_TARGET_MS, MAX_TARGET_MS)
        // Slow adaptation to avoid audio artifacts
        targetMs = (targetMs * 0.95f + desired * 0.05f).toInt()
    }

    val stats: JitterStats get() = JitterStats(targetMs, jitterEstimateMs, underrunCount, overrunCount, queue.size)
}

data class JitterStats(
    val targetMs: Int,
    val jitterMs: Float,
    val underruns: Int,
    val overruns: Int,
    val queueDepth: Int,
)
