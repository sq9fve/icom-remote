package com.neccit.ic705remote.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioPlayback @Inject constructor() {
    private var track: AudioTrack? = null
    private var job: Job? = null

    private val _vu = MutableStateFlow(VuReading.SILENCE)
    val vu: StateFlow<VuReading> = _vu.asStateFlow()

    private val vuMeter = VuMeter()
    private val jitterBuffer = JitterBuffer()

    private val _muted = MutableStateFlow(false)

    /** The user's choice; kept separate from [focusLost] so a phone call can't undo it. */
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    /** True while another app, such as a phone call, holds audio focus. */
    var focusLost: Boolean = false
        set(value) {
            field = value
            applyVolume()
        }

    fun setMuted(value: Boolean) {
        _muted.value = value
        applyVolume()
    }

    private fun applyVolume() {
        track?.setVolume(if (_muted.value || focusLost) 0f else 1f)
    }

    fun start(scope: CoroutineScope, rxAudio: Flow<ShortArray>, sampleRate: Int, jitterMs: Int) {
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, format.channelMask, format.encoding)
        // The jitter buffer absorbs network delay, so the track itself only needs ~40 ms.
        val bufSize = maxOf(minBuf, sampleRate * 40 / 1000 * 2)

        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(playbackAttributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufSize)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = newTrack
        applyVolume()
        newTrack.play()
        jitterBuffer.configure(sampleRate, jitterMs)

        job = scope.launch {
            launch { rxAudio.collect { jitterBuffer.push(it) } }
            launch(Dispatchers.IO) {
                while (isActive) {
                    val frame = jitterBuffer.pull(timeoutMs = 100)
                    if (frame == null) {
                        // AudioTrack plays silence by itself on underrun.
                        _vu.value = VuReading.SILENCE
                        continue
                    }
                    _vu.value = vuMeter.process(frame)
                    newTrack.write(frame, 0, frame.size)
                }
            }
        }
    }

    suspend fun stop() {
        job?.cancelAndJoin() // an in-progress write() must finish before release()
        job = null
        track?.run {
            pause()
            flush()
            release()
        }
        track = null
        jitterBuffer.clear()
        vuMeter.reset()
        _vu.value = VuReading.SILENCE
    }

    companion object {
        val playbackAttributes: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
