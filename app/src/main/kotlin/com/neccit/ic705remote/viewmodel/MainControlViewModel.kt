package com.neccit.ic705remote.viewmodel

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.civ.FunctionType
import com.neccit.ic705remote.civ.LevelType
import com.neccit.ic705remote.civ.MeterState
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.civ.ScopeFrame
import com.neccit.ic705remote.civ.ScopeMode
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.LinkStats
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.recording.QsoRecorder
import com.neccit.ic705remote.service.RadioService
import com.neccit.ic705remote.settings.AppSettings
import com.neccit.ic705remote.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val VU_REFRESH_MS = 50L // audio frames arrive up to 200 times a second
const val MIN_FREQUENCY_HZ = 30_000L
const val MAX_FREQUENCY_HZ = 1_300_000_000L

@HiltViewModel
class MainControlViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val civ: CivController,
    session: Ic705Session,
    audioCapture: AudioCapture,
    private val audioPlayback: AudioPlayback,
    private val recorder: QsoRecorder,
    private val settingsRepository: SettingsRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    val radioState: StateFlow<RadioState> = civ.radioState
    val meters: StateFlow<MeterState> = civ.meters
    val scope: StateFlow<ScopeFrame?> = civ.scope
    val sessionState: StateFlow<SessionState> = session.state
    val stats: StateFlow<LinkStats> = session.stats
    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** Microphone level while transmitting, 0..1. */
    @OptIn(FlowPreview::class)
    val txLevel: StateFlow<Float> = audioCapture.vu.sample(VU_REFRESH_MS).map { it.rmsNormalized }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), 0f)

    /** Silences the received audio on this device only; the radio is not affected. */
    val muted: StateFlow<Boolean> = audioPlayback.muted
    fun toggleMute() = audioPlayback.setMuted(!muted.value)

    /** Non-null while recording. */
    val recordingStartedMs: StateFlow<Long?> = recorder.startedMs
    val recordingMessage: StateFlow<String> = recorder.message
    fun recordingElapsedMs(): Long = recorder.elapsedMs()
    fun clearRecordingMessage() = recorder.clearMessage()

    fun toggleRecording() {
        if (sessionState.value is SessionState.Streaming) {
            RadioService.setRecording(context, on = recordingStartedMs.value == null)
        }
    }

    fun setShowWaterfall(show: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(showWaterfall = show) } }
    }

    fun setPtt(on: Boolean) {
        // Without a session the service isn't running and there is nothing to unkey.
        if (sessionState.value is SessionState.Streaming) RadioService.setPtt(context, on)
    }

    fun disconnect() = RadioService.disconnect(context)

    fun setFrequency(hz: Long) = civ.setFrequency(hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ))

    /** Moves relative to the current frequency, so fast dial events never work from a stale value. */
    fun tuneBy(deltaHz: Long) = setFrequency(radioState.value.frequencyHz + deltaHz)

    /** Switches band, returning to the frequency last used there. */
    fun selectBand(band: Band) {
        val current = radioState.value.frequencyHz
        Band.of(current)?.let { savedState[it.name] = current }
        setFrequency(savedState.get<Long>(band.name) ?: band.defaultHz)
    }

    fun setMode(mode: RadioMode, filter: Int) = civ.setMode(mode, filter)
    fun setDataMode(on: Boolean) = civ.setDataMode(on)
    fun selectVfo(vfo: Int) = civ.selectVfo(vfo)
    fun swapVfo() = civ.swapVfo()
    fun equalizeVfo() = civ.equalizeVfo()
    fun setSplit(on: Boolean) = civ.setSplit(on)
    fun setLevel(type: LevelType, value: Int) = civ.setLevel(type, value)
    fun setFunction(type: FunctionType, value: Int) = civ.setFunction(type, value)
    fun setAttenuator(on: Boolean) = civ.setAttenuator(on)
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    fun startTuner() {
        viewModelScope.launch {
            if (!civ.startTuner()) _message.value = "No match. TUNE needs an external antenna tuner, such as the AH-705."
        }
    }

    fun clearMessage() {
        _message.value = ""
    }

    fun startScope() = civ.startScope()
    fun stopScope() = civ.stopScope()
    fun setScopeMode(mode: ScopeMode) = civ.setScopeMode(mode)
    fun setScopeSpan(halfSpanHz: Long) = civ.setScopeSpan(halfSpanHz)
}
