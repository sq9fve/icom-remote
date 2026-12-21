package com.neccit.ic705remote.audio

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

private const val PEAK_HOLD_FRAMES = 30

class VuMeter {
    private var rmsSmoothed: Float = 0f
    private var peakHold: Float = 0f
    private var peakHoldFrames: Int = 0

    fun process(samples: ShortArray): VuReading {
        if (samples.isEmpty()) return VuReading.SILENCE
        var sumSq = 0.0
        var peak = 0.0
        for (s in samples) {
            val f = s / 32768.0
            sumSq += f * f
            if (abs(f) > peak) peak = abs(f)
        }
        val rms = sqrt(sumSq / samples.size).toFloat()
        rmsSmoothed = rmsSmoothed * 0.7f + rms * 0.3f

        if (peak.toFloat() >= peakHold) {
            peakHold = peak.toFloat()
            peakHoldFrames = PEAK_HOLD_FRAMES
        } else {
            if (peakHoldFrames > 0) peakHoldFrames--
            else peakHold = peakHold * 0.99f
        }

        val dbfs = if (rmsSmoothed > 0f) 20f * log10(rmsSmoothed) else Float.NEGATIVE_INFINITY
        val peakDbfs = if (peakHold > 0f) 20f * log10(peakHold) else Float.NEGATIVE_INFINITY
        return VuReading(dbfs, peakDbfs)
    }

    fun reset() {
        rmsSmoothed = 0f
        peakHold = 0f
        peakHoldFrames = 0
    }
}

data class VuReading(
    val rmsDbfs: Float,
    val peakDbfs: Float,
) {
    val rmsNormalized: Float get() = ((rmsDbfs + 60f) / 60f).coerceIn(0f, 1f)
    val peakNormalized: Float get() = ((peakDbfs + 60f) / 60f).coerceIn(0f, 1f)

    companion object {
        val SILENCE = VuReading(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)
    }
}
