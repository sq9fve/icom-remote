package com.neccit.ic705remote

import android.os.ParcelFileDescriptor
import com.neccit.ic705remote.audio.AudioSink
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.recording.QsoRecorder
import com.neccit.ic705remote.recording.RecordingTarget
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class QsoRecorderTest {
    private val events = mutableListOf<String>()
    private var name = ""
    private var samples = 0
    private var failWrites = false
    private var failClose = false

    private val recorder = QsoRecorder(
        files = { n ->
            name = n
            object : RecordingTarget {
                override val descriptor = mockk<ParcelFileDescriptor>(relaxed = true)
                override val location = "Music/Icom Remote"
                override fun keep() { events += "keep" }
                override fun discard() { events += "discard" }
            }
        },
        clockMs = { 0 },
        openSink = { _, _ ->
            object : AudioSink {
                override fun write(samples: ShortArray) {
                    if (failWrites) throw IOException("disk full")
                    this@QsoRecorderTest.samples += samples.size
                }

                override fun close() {
                    if (failClose) throw IOException("no audio")
                    events += "close"
                }
            }
        },
    )

    private fun record() = runBlocking {
        recorder.start(RadioState(frequencyHz = 14_172_400), 16000)
        assertNotNull(recorder.startedMs.value)
        recorder.onReceived(ShortArray(320))
        recorder.onReceived(ShortArray(320))
        recorder.stop()
        assertNull(recorder.startedMs.value)
    }

    @Test
    fun `everything received before stop is saved`() {
        record()
        assertEquals(640, samples)
        assertEquals(listOf("close", "keep"), events)
        assertTrue(name, name.endsWith("_14172.4_USB.m4a"))
        assertEquals("Recording saved in Music/Icom Remote", recorder.message.value)
    }

    @Test
    fun `a full disk keeps what was recorded and says so`() {
        failWrites = true
        record()
        assertEquals(listOf("close", "keep"), events)
        assertEquals("Recording stopped early: disk full", recorder.message.value)
    }

    @Test
    fun `an unusable file is removed`() {
        failClose = true
        record()
        assertEquals(listOf("discard"), events)
    }

    @Test
    fun `can record again and ignores audio in between`() {
        record()
        recorder.onReceived(ShortArray(999))
        record()
        assertEquals(1280, samples)
    }
}
