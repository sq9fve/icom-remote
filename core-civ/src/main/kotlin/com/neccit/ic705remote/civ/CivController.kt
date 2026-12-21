package com.neccit.ic705remote.civ

import com.neccit.ic705remote.civ.commands.*
import com.neccit.ic705remote.civ.commands.readModeExtended
import com.neccit.ic705remote.civ.commands.setModeExtended
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class RadioState(
    val frequencyHz: Long = 14_100_000L,
    val mode: RadioMode = RadioMode.USB,
    val filter: Int = 1,
    val activeVfo: Int = 0,
    val splitOn: Boolean = false,
    val sMeter: Int = 0,
    val pwrMeter: Int = 0,
    val swrMeter: Int = 0,
    val alcMeter: Int = 0,
    val compMeter: Int = 0,
    val vdMeter: Int = 0,
    val idMeter: Int = 0,
    val afGain: Int = 128,
    val rfGain: Int = 255,
    val squelch: Int = 0,
    val micGain: Int = 100,
    val rfPower: Int = 100,
    val compLevel: Int = 0,
    val preamp: Int = 0,
    val attOn: Boolean = false,
    val nrOn: Boolean = false,
    val nbOn: Boolean = false,
    val notchOn: Boolean = false,
    val compOn: Boolean = false,
    val voxOn: Boolean = false,
    val monitorOn: Boolean = false,
    val bkInOn: Boolean = false,
    val agcSpeed: Int = 2,
    val pttOn: Boolean = false,
    val tunerOn: Boolean = false,
    val tuning: Boolean = false,
    val dataMode: Boolean = false,
)

@Singleton
class CivController @Inject constructor() {
    private val parser = CivParser()
    private var ra = 0xA4  // radio address (set per-session via attach)
    private val ca = 0xE0  // controller address

    private val _radioState = MutableStateFlow(RadioState())
    val radioState: StateFlow<RadioState> = _radioState.asStateFlow()

    private var sendCiv: (suspend (CivFrame) -> Unit)? = null

    fun attach(civBytes: kotlinx.coroutines.flow.SharedFlow<ByteArray>, sender: suspend (CivFrame) -> Unit, scope: CoroutineScope, civAddress: Int = 0xA4) {
        ra = civAddress
        sendCiv = sender
        scope.launch { civBytes.collect { onFrameReceived(CivFrame(it)) } }
    }

    private fun onFrameReceived(frame: CivFrame) {
        if (!frame.isValid) return
        when (val resp = parser.parse(frame)) {
            is CivResponse.Frequency -> _radioState.value = _radioState.value.copy(frequencyHz = resp.hz)
            is CivResponse.Mode -> _radioState.value = _radioState.value.copy(mode = resp.mode, filter = resp.filter)
            is CivResponse.Meter -> when (resp.type) {
                MeterType.S_METER -> _radioState.value = _radioState.value.copy(sMeter = resp.rawValue)
                MeterType.PWR  -> _radioState.value = _radioState.value.copy(pwrMeter = resp.rawValue)
                MeterType.SWR  -> _radioState.value = _radioState.value.copy(swrMeter = resp.rawValue)
                MeterType.ALC  -> _radioState.value = _radioState.value.copy(alcMeter = resp.rawValue)
                MeterType.COMP -> _radioState.value = _radioState.value.copy(compMeter = resp.rawValue)
                MeterType.VD   -> _radioState.value = _radioState.value.copy(vdMeter = resp.rawValue)
                MeterType.ID   -> _radioState.value = _radioState.value.copy(idMeter = resp.rawValue)
            }
            is CivResponse.Level -> when (resp.type) {
                LevelType.AF_GAIN  -> _radioState.value = _radioState.value.copy(afGain = resp.value)
                LevelType.RF_GAIN  -> _radioState.value = _radioState.value.copy(rfGain = resp.value)
                LevelType.SQL      -> _radioState.value = _radioState.value.copy(squelch = resp.value)
                LevelType.MIC      -> _radioState.value = _radioState.value.copy(micGain = resp.value)
                LevelType.RF_POWER -> _radioState.value = _radioState.value.copy(rfPower = resp.value)
                LevelType.COMP     -> _radioState.value = _radioState.value.copy(compLevel = resp.value)
                else -> {}
            }
            is CivResponse.ModeExtended -> _radioState.value = _radioState.value.copy(mode = resp.mode, filter = resp.filter, dataMode = resp.dataMode)
            is CivResponse.PttState -> _radioState.value = _radioState.value.copy(pttOn = resp.on)
            else -> {}
        }
    }

    // Each suspend fun adds ra/ca to the call so Kotlin resolves to the imported top-level
    // command builder rather than calling itself recursively.
    suspend fun setFrequency(hz: Long)           { sendCiv?.invoke(setFrequency(hz, ra, ca)) }
    suspend fun setMode(mode: RadioMode, filter: Int = 1) { sendCiv?.invoke(setMode(mode, filter, ra, ca)) }
    suspend fun setPtt(on: Boolean)              { sendCiv?.invoke(setPtt(on, ra, ca)) }
    suspend fun setAfGain(v: Int)                { sendCiv?.invoke(setAfGain(v, ra, ca)) }
    suspend fun setRfGain(v: Int)                { sendCiv?.invoke(setRfGain(v, ra, ca)) }
    suspend fun setSquelch(v: Int)               { sendCiv?.invoke(setSquelch(v, ra, ca)) }
    suspend fun setMicGain(v: Int)               { sendCiv?.invoke(setMicGain(v, ra, ca)) }
    suspend fun setRfPower(v: Int)               { sendCiv?.invoke(setRfPower(v, ra, ca)) }
    suspend fun setCompLevel(v: Int)             { sendCiv?.invoke(setCompLevel(v, ra, ca)) }
    suspend fun setNr(on: Boolean)               { sendCiv?.invoke(setNr(on, ra, ca)) }
    suspend fun setNb(on: Boolean)               { sendCiv?.invoke(setNb(on, ra, ca)) }
    suspend fun setNotch(on: Boolean)            { sendCiv?.invoke(setNotch(on, ra, ca)) }
    suspend fun setComp(on: Boolean)             { sendCiv?.invoke(setComp(on, ra, ca)) }
    suspend fun setVox(on: Boolean)              { sendCiv?.invoke(setVox(on, ra, ca)) }
    suspend fun setMonitor(on: Boolean)          { sendCiv?.invoke(setMonitor(on, ra, ca)) }
    suspend fun setBkIn(on: Boolean)             { sendCiv?.invoke(setBkIn(on, ra, ca)) }
    suspend fun setAgc(speed: Int)               { sendCiv?.invoke(setAgc(speed, ra, ca)) }
    suspend fun startTuner()                     { sendCiv?.invoke(startTuner(ra, ca)) }
    suspend fun selectVfo(vfo: Int)              { sendCiv?.invoke(selectVfo(vfo, ra, ca)) }
    suspend fun swapVfo()                        { sendCiv?.invoke(swapVfo(ra, ca)) }
    suspend fun equalizeVfo()                    { sendCiv?.invoke(equalizeVfo(ra, ca)) }
    suspend fun setSplit(on: Boolean)            { sendCiv?.invoke(setSplit(on, ra, ca)) }
    suspend fun setDataMode(on: Boolean) {
        val s = _radioState.value
        _radioState.value = s.copy(dataMode = on)   // optimistic — radio ACKs only, no echo
        sendCiv?.invoke(setModeExtended(0, s.mode, s.filter, on, ra, ca))
    }
    suspend fun startScopeStream()               { sendCiv?.invoke(startScopeStream(ra, ca)) }
    suspend fun selectMemoryChannel(channel: Int){ sendCiv?.invoke(selectMemoryChannel(channel, ra, ca)) }

    suspend fun pollFrequency() {
        sendCiv?.invoke(readFrequency(ra, ca))
    }

    suspend fun pollMeters() {
        sendCiv?.let { s ->
            s(readSmeter(ra, ca))
            s(readPwrMeter(ra, ca))
            s(readSwrMeter(ra, ca))
        }
    }

    suspend fun pollAll() {
        sendCiv?.let { s ->
            s(readFrequency(ra, ca))
            s(readMode(ra, ca))
            s(readModeExtended(0, ra, ca))
            s(readAfGain(ra, ca))
            s(readRfGain(ra, ca))
            s(readSmeter(ra, ca))
        }
    }
}
