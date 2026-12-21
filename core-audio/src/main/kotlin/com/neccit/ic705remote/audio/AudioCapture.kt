package com.neccit.ic705remote.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val FRAME_MS = 5 // RS-BA1 standard frame

@Singleton
class AudioCapture @Inject constructor() {
    private var record: AudioRecord? = null
    private var captureJob: Job? = null

    private val _vu = MutableStateFlow(VuReading.SILENCE)
    val vu: StateFlow<VuReading> = _vu.asStateFlow()

    private val vuMeter = VuMeter()

    /** Returns false if the microphone is unavailable, including when permission was denied. */
    @SuppressLint("MissingPermission") // a missing permission leaves the recorder uninitialised
    fun start(scope: CoroutineScope, sampleRate: Int, onFrame: suspend (ShortArray) -> Unit): Boolean {
        if (captureJob?.isActive == true) return true
        val frameSize = sampleRate * FRAME_MS / 1000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return false

        val ar = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, // enables the platform's AEC and NS
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuf, frameSize * 2 * 4),
        )
        if (ar.state != AudioRecord.STATE_INITIALIZED) {
            ar.release()
            return false
        }
        ar.startRecording()
        record = ar

        captureJob = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(frameSize)
            while (isActive) {
                val read = ar.read(buf, 0, frameSize)
                if (read < 0) break
                if (read == 0) continue
                val frame = buf.copyOf(read)
                _vu.value = vuMeter.process(frame)
                onFrame(frame)
            }
        }
        return true
    }

    suspend fun stop() {
        val ar = record ?: return
        record = null
        ar.stop() // unblocks a pending read()
        captureJob?.cancelAndJoin()
        captureJob = null
        ar.release()
        vuMeter.reset()
        _vu.value = VuReading.SILENCE
    }
}
