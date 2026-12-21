package com.neccit.ic705remote.viewmodel

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neccit.ic705remote.audio.AudioCapture
import com.neccit.ic705remote.audio.AudioPlayback
import com.neccit.ic705remote.civ.CivController
import com.neccit.ic705remote.civ.RadioMode
import com.neccit.ic705remote.civ.RadioState
import com.neccit.ic705remote.network.Ic705Session
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.service.RadioService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainControlViewModel @Inject constructor(
    private val civController: CivController,
    private val session: Ic705Session,
    private val audioCapture: AudioCapture,
    private val audioPlayback: AudioPlayback,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val radioState: StateFlow<RadioState> = civController.radioState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RadioState())

    val sessionState: StateFlow<SessionState> = session.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Idle)

    private val _txVuDb = MutableStateFlow(Float.NEGATIVE_INFINITY)
    val txVuDb: StateFlow<Float> = _txVuDb.asStateFlow()

    private val _rxVuDb = MutableStateFlow(Float.NEGATIVE_INFINITY)
    val rxVuDb: StateFlow<Float> = _rxVuDb.asStateFlow()

    init {
        viewModelScope.launch {
            audioCapture.vuReadings.collect { _txVuDb.value = it.rmsDbfs }
        }
        viewModelScope.launch {
            audioPlayback.vuReadings.collect { _rxVuDb.value = it.rmsDbfs }
        }
    }

    fun setFrequency(hz: Long) {
        viewModelScope.launch {
            civController.setFrequency(hz)
        }
    }

    fun setMode(mode: RadioMode, filter: Int = 1) {
        viewModelScope.launch {
            civController.setMode(mode, filter)
        }
    }

    fun setAfGain(value: Int) {
        viewModelScope.launch {
            civController.setAfGain(value)
        }
    }

    fun setRfGain(value: Int) {
        viewModelScope.launch {
            civController.setRfGain(value)
        }
    }

    fun setSql(value: Int) {
        viewModelScope.launch {
            civController.setSquelch(value)
        }
    }

    fun setMicGain(value: Int) {
        viewModelScope.launch {
            civController.setMicGain(value)
        }
    }

    fun setRfPower(value: Int) {
        viewModelScope.launch {
            civController.setRfPower(value)
        }
    }

    fun setCompLevel(value: Int) {
        viewModelScope.launch {
            civController.setCompLevel(value)
        }
    }

    fun setPtt(on: Boolean, service: RadioService) {
        val intent = Intent(service, RadioService::class.java).apply {
            action = if (on) RadioService.ACTION_PTT_ON else RadioService.ACTION_PTT_OFF
        }
        service.startService(intent)
    }

    fun setNr(on: Boolean) {
        viewModelScope.launch { civController.setNr(on) }
    }

    fun setNb(on: Boolean) {
        viewModelScope.launch { civController.setNb(on) }
    }

    fun setNotch(on: Boolean) {
        viewModelScope.launch { civController.setNotch(on) }
    }

    fun setComp(on: Boolean) {
        viewModelScope.launch { civController.setComp(on) }
    }

    fun setVox(on: Boolean) {
        viewModelScope.launch { civController.setVox(on) }
    }

    fun setMonitor(on: Boolean) {
        viewModelScope.launch { civController.setMonitor(on) }
    }

    fun setBkIn(on: Boolean) {
        viewModelScope.launch { civController.setBkIn(on) }
    }

    fun setAgc(speed: Int) {
        viewModelScope.launch { civController.setAgc(speed) }
    }

    fun startTuner() {
        viewModelScope.launch { civController.startTuner() }
    }

    fun selectVfo(vfo: Int) {
        viewModelScope.launch { civController.selectVfo(vfo) }
    }

    fun swapVfo() {
        viewModelScope.launch { civController.swapVfo() }
    }

    fun equalizeVfo() {
        viewModelScope.launch { civController.equalizeVfo() }
    }

    fun setSplit(on: Boolean) {
        viewModelScope.launch { civController.setSplit(on) }
    }

    fun setDataMode(on: Boolean) {
        viewModelScope.launch { civController.setDataMode(on) }
    }

    fun startScopeStream() {
        viewModelScope.launch { civController.startScopeStream() }
    }

    /**
     * Jump to a band by MHz. Restores the last-used frequency on that band,
     * or falls back to a sensible band-centre default.
     */
    fun setFrequencyByBand(bandMhz: Int) {
        val key = "band_$bandMhz"
        val savedHz = savedStateHandle.get<Long>(key)
        val targetHz = savedHz ?: defaultFreqForBand(bandMhz)
        setFrequency(targetHz)
    }

    /**
     * Called whenever the operator dials a new frequency. Stores it per-band
     * so [setFrequencyByBand] can restore it later.
     */
    fun rememberFrequencyForBand(hz: Long) {
        val bandMhz = hz / 1_000_000L
        val key = "band_$bandMhz"
        savedStateHandle[key] = hz
    }

    private fun defaultFreqForBand(bandMhz: Int): Long = when (bandMhz) {
        1 -> 1_900_000L
        3 -> 3_750_000L
        5 -> 5_357_000L
        7 -> 7_100_000L
        10 -> 10_125_000L
        14 -> 14_225_000L
        18 -> 18_130_000L
        21 -> 21_300_000L
        24 -> 24_940_000L
        28 -> 28_500_000L
        50 -> 50_125_000L
        144 -> 144_200_000L
        430 -> 432_100_000L
        else -> bandMhz * 1_000_000L
    }
}
