package com.neccit.ic705remote.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

class AudioPlayback @Inject constructor() {
    private var track: AudioTrack? = null
    private var playbackJob: Job? = null
    private var feedJob: Job? = null

    private val _vuReadings = MutableSharedFlow<VuReading>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val vuReadings: SharedFlow<VuReading> = _vuReadings

    private val vuMeter = VuMeter()
    val jitterBuffer = JitterBuffer()

    fun start(scope: CoroutineScope, rxAudio: Flow<ShortArray>, sampleRate: Int = 16000) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufSize = maxOf(minBuf, sampleRate * 200 / 1000 * 2)

        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufSize)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.play() }

        feedJob = scope.launch {
            rxAudio.collect { samples -> jitterBuffer.push(samples) }
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            val silence = ShortArray(sampleRate * 20 / 1000)
            while (isActive && jitterBuffer.bufferedMs() < jitterBuffer.targetMs) {
                val frame = jitterBuffer.pull(timeoutMs = 20) ?: continue
                val vu = vuMeter.process(frame)
                _vuReadings.tryEmit(vu)
                track?.write(frame, 0, frame.size)
            }
            while (isActive) {
                val frame = jitterBuffer.pull(timeoutMs = 50) ?: silence
                val vu = vuMeter.process(frame)
                _vuReadings.tryEmit(vu)
                track?.write(frame, 0, frame.size)
            }
        }
    }

    suspend fun stop() {
        feedJob?.cancel()
        feedJob = null
        playbackJob?.cancelAndJoin()  // wait for any in-progress write() to finish before releasing
        playbackJob = null
        track?.pause()
        track?.flush()
        track?.release()
        track = null
        jitterBuffer.clear()
        vuMeter.reset()
    }
}
