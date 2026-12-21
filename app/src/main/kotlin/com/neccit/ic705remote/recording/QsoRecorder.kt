package com.neccit.ic705remote.recording

import android.util.Log
import com.neccit.ic705remote.audio.AudioSink
import com.neccit.ic705remote.audio.M4aWriter
import com.neccit.ic705remote.audio.RecordingMixer
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.ui.components.formatKhz
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileDescriptor
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "IC705"
private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.ROOT)

/** Records both sides of a contact into one file. Encoding never blocks the audio threads. */
@Singleton
class QsoRecorder internal constructor(
    private val files: RecordingFiles,
    private val clockMs: () -> Long,
    private val openSink: (FileDescriptor, Int) -> AudioSink,
) {
    @Inject constructor(files: RecordingFiles) :
        this(files, { System.nanoTime() / 1_000_000 }, { fd, rate -> M4aWriter(fd, rate) })

    private class Frame(val samples: ShortArray, val atMs: Long, val transmitted: Boolean)
    private class Active(val frames: Channel<Frame>, val job: Job)

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()
    @Volatile private var active: Active? = null

    /** When the current recording started, on the elapsed-time clock; null when not recording. */
    private val _startedMs = MutableStateFlow<Long?>(null)
    val startedMs: StateFlow<Long?> = _startedMs.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    fun elapsedMs(): Long = _startedMs.value?.let { clockMs() - it } ?: 0

    suspend fun start(radio: RadioState, sampleRate: Int) = lock.withLock {
        if (active != null) return@withLock
        val name = "${FILE_TIME.format(LocalDateTime.now())}_${formatKhz(radio.frequencyHz)}_${radio.mode.label}.m4a"
        withContext(Dispatchers.IO) {
            var target: RecordingTarget? = null
            try {
                target = files.create(name)
                val sink = openSink(target.descriptor.fileDescriptor, sampleRate)
                val started = clockMs()
                val frames = Channel<Frame>(capacity = 1024, onBufferOverflow = BufferOverflow.DROP_OLDEST)
                val job = scope.launch { record(frames, sink, target, RecordingMixer(sampleRate, sink, started)) }
                active = Active(frames, job)
                _startedMs.value = started
            } catch (e: Exception) { // codec and storage errors come in many types
                Log.w(TAG, "recording: could not start", e)
                target?.discard()
                _message.value = "Recording could not start: ${e.message}"
            }
        }
    }

    /** Returns once the file is complete. */
    suspend fun stop() = lock.withLock {
        val current = active ?: return@withLock
        active = null
        current.frames.close()
        current.job.join()
    }

    fun onReceived(samples: ShortArray) = offer(samples, transmitted = false)
    fun onTransmitted(samples: ShortArray) = offer(samples, transmitted = true)

    private fun offer(samples: ShortArray, transmitted: Boolean) {
        active?.frames?.trySend(Frame(samples, clockMs(), transmitted))
    }

    private suspend fun record(frames: Channel<Frame>, sink: AudioSink, target: RecordingTarget, mixer: RecordingMixer) {
        var failure: Exception? = null
        try {
            for (f in frames) {
                if (f.transmitted) mixer.onTransmitted(f.samples, f.atMs) else mixer.onReceived(f.samples, f.atMs)
            }
        } catch (e: Exception) {
            failure = e
        }
        // Closed even after a failure: a full disk still leaves what was recorded before it.
        val complete = try {
            sink.close()
            true
        } catch (e: Exception) {
            failure = failure ?: e
            false
        }
        try {
            if (complete) target.keep() else target.discard()
        } catch (e: Exception) {
            failure = failure ?: e
        }
        failure?.let { Log.w(TAG, "recording: failed", it) }
        _message.value = when {
            failure == null -> "Recording saved in ${target.location}"
            complete -> "Recording stopped early: ${failure.message}"
            else -> "Recording failed: ${failure.message}"
        }
        _startedMs.value = null
        if (active?.frames === frames) active = null
    }

    fun clearMessage() {
        _message.value = ""
    }
}
