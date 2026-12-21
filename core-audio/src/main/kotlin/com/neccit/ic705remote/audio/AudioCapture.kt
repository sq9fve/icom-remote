package com.neccit.ic705remote.audio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

class AudioCapture @Inject constructor() {
    private var record: AudioRecord? = null

    private val _frames = MutableSharedFlow<ShortArray>(replay = 0, extraBufferCapacity = 32)
    val frames: SharedFlow<ShortArray> = _frames

    private val _vuReadings = MutableSharedFlow<VuReading>(
        replay = 1,
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val vuReadings: SharedFlow<VuReading> = _vuReadings

    private val vuMeter = VuMeter()
    private var captureJob: Job? = null

    fun start(scope: CoroutineScope, sampleRate: Int = 16000) {
        if (captureJob?.isActive == true) return
        val frameSize = sampleRate * 5 / 1000   // 5ms = 80 samples = 160 bytes: RS-BA1 standard frame
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return
        val bufSize = maxOf(minBuf, frameSize * 2 * 4)

        val ar = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufSize,
        )
        if (ar.state == AudioRecord.STATE_UNINITIALIZED) { ar.release(); return }
        ar.startRecording()
        record = ar

        captureJob = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(frameSize)
            while (isActive) {
                val read = record?.read(buf, 0, frameSize) ?: break
                if (read > 0) {
                    val frame = buf.copyOf(read)
                    val vu = vuMeter.process(frame)
                    _vuReadings.tryEmit(vu)
                    _frames.emit(frame)
                }
            }
        }
    }

    suspend fun stop() {
        record?.stop()               // unblock any blocking AudioRecord.read() first
        captureJob?.cancelAndJoin()  // now the read() returns quickly and the coroutine exits
        captureJob = null
        record?.release()
        record = null
        vuMeter.reset()
    }
}
