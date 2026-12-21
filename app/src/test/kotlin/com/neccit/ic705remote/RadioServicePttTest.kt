package com.neccit.ic705remote

import android.app.Application
import android.content.Context
import android.os.Looper
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.audio.BluetoothAudioRouter
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.data.db.entity.Profile
import com.neccit.ic705remote.data.repository.ProfileRepository
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.recording.QsoRecorder
import com.neccit.ic705remote.service.RadioService
import com.neccit.ic705remote.settings.AppSettings
import com.neccit.ic705remote.settings.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The transmitter must always be released, whatever ends the transmission. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RadioServicePttTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val sent = mutableListOf<List<Int>>()
    private val state = MutableStateFlow<SessionState>(SessionState.Idle)
    private val session = mockk<Ic705Session>(relaxUnitFun = true)
    private val capture = mockk<AudioCapture>(relaxed = true)
    private val recorder = mockk<QsoRecorder>(relaxed = true)
    private val civ = CivController()
    private lateinit var service: RadioService

    @Before
    fun connect() {
        every { session.state } returns state
        every { session.civCommands() } returns MutableSharedFlow()
        every { session.rxAudio() } returns emptyFlow()
        coEvery { session.connect(any(), any(), any(), any(), any()) } coAnswers {
            state.value = SessionState.Streaming("host")
            Result.success(Unit)
        }
        coEvery { session.disconnect() } answers { state.value = SessionState.Idle }
        coEvery { session.sendCiv(any()) } answers {
            val frame = firstArg<ByteArray>()
            sent += frame.slice(4 until frame.size - 1).map { it.toInt() and 0xFF }
        }
        val profiles = mockk<ProfileRepository>(relaxed = true)
        coEvery { profiles.getById(1) } returns
            Profile(id = 1, name = "Test", host = "host", username = "u", encryptedPassword = "")
        every { profiles.decryptPassword(any()) } returns ""

        // Built without Hilt: onCreate would try to inject from the application component.
        service = RadioService().also {
            it.session = session
            it.civController = civ
            it.audioCapture = capture
            it.audioPlayback = mockk<AudioPlayback>(relaxed = true)
            it.recorder = recorder
            it.btRouter = mockk<BluetoothAudioRouter>(relaxed = true)
            it.profileRepository = profiles
            it.settingsRepository = mockk<SettingsRepository> {
                every { settings } returns flowOf(AppSettings(maxTxSeconds = 30, micGainDb = 6))
            }
        }
        TestServices.attach(service, context)
        command { RadioService.connect(context, 1) }
        assertTrue(state.value is SessionState.Streaming)
    }

    /** Delivers the intent that a public RadioService call would start. */
    private fun command(call: () -> Unit) {
        call()
        val intent = shadowOf(context as Application).nextStartedService
        service.onStartCommand(intent, 0, 1)
        idle(0)
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun ptt(on: Boolean) = command { RadioService.setPtt(context, on) }
    private fun lastPtt() = sent.last { it.size == 3 && it[0] == 0x1C && it[1] == 0x00 }[2]

    @Test
    fun `press and release`() {
        coVerify { capture.setGainDb(6) }
        ptt(true)
        assertEquals(1, lastPtt())
        assertTrue(civ.radioState.value.pttOn)
        ptt(false)
        idle(200)
        assertEquals(0, lastPtt())
        coVerify { capture.stop() }
    }

    @Test
    fun `watchdog releases a stuck PTT`() {
        ptt(true)
        idle(29_000)
        assertEquals(1, lastPtt())
        idle(2_000)
        assertEquals(0, lastPtt())
        assertFalse(civ.radioState.value.pttOn)
        coVerify { capture.stop() }
    }

    @Test
    fun `disconnecting while transmitting releases PTT first`() {
        ptt(true)
        coEvery { session.disconnect() } answers {
            assertEquals(0, lastPtt())
            state.value = SessionState.Idle
        }
        command { RadioService.disconnect(context) }
        idle(500)
        assertEquals(SessionState.Idle, state.value)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `losing the link cleans up and stops the service`() {
        ptt(true)
        state.value = SessionState.Error("lost")
        idle(500)
        coVerify { capture.stop() }
        assertFalse(civ.radioState.value.pttOn)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `closing the app releases PTT and disconnects`() {
        ptt(true)
        coEvery { session.disconnect() } answers {
            assertEquals(0, lastPtt())
            state.value = SessionState.Idle
        }
        service.onTaskRemoved(null)
        idle(500)
        assertEquals(SessionState.Idle, state.value)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `recording is finished before logging out`() {
        command { RadioService.setRecording(context, true) }
        coVerify { recorder.start(any(), 16000) }
        command { RadioService.disconnect(context) }
        idle(500)
        coVerifyOrder {
            recorder.stop()
            session.disconnect()
        }
    }
}
