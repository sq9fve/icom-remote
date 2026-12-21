package com.neccit.ic705remote.audio

import java.io.Closeable

/** Destination for 16-bit mono audio. Closing it completes the file. */
interface AudioSink : Closeable {
    fun write(samples: ShortArray)
}

/** After our own audio, received audio is ignored for this long. */
private const val TX_HOLD_MS = 150L

/** Shorter gaps are ordinary network jitter, not missing audio. */
private const val MAX_GAP_MS = 300L

/**
 * Turns received and transmitted audio into one continuous recording: our own voice while
 * transmitting, the radio otherwise, and silence where neither arrived, so that positions in the
 * file match real time. Not thread-safe.
 */
class RecordingMixer(private val sampleRate: Int, private val sink: AudioSink, private val startMs: Long) {
    private var written = 0L
    private var lastTxMs = Long.MIN_VALUE / 2

    fun onReceived(samples: ShortArray, atMs: Long) {
        if (atMs - lastTxMs >= TX_HOLD_MS) append(samples, atMs)
    }

    fun onTransmitted(samples: ShortArray, atMs: Long) {
        lastTxMs = atMs
        append(samples, atMs)
    }

    private fun append(samples: ShortArray, atMs: Long) {
        // [atMs] is when the frame's last sample arrived
        var gap = (atMs - startMs) * sampleRate / 1000 - samples.size - written
        if (gap > MAX_GAP_MS * sampleRate / 1000) {
            while (gap > 0) {
                val n = minOf(gap, sampleRate.toLong()).toInt()
                sink.write(ShortArray(n))
                written += n
                gap -= n
            }
        }
        sink.write(samples)
        written += samples.size
    }
}
