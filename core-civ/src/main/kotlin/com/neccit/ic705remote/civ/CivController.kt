package com.neccit.ic705remote.civ

import com.neccit.ic705remote.civ.CivResponse.Raw
import com.neccit.ic705remote.civ.commands.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

data class RadioState(
    val frequencyHz: Long = 14_100_000L,
    val mode: RadioMode = RadioMode.USB,
    val filter: Int = 1,
    val dataMode: Boolean = false,
    val activeVfo: Int = 0,
    val splitOn: Boolean = false,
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
    val tuning: Boolean = false,
)

/** Raw 0..255 meter readings. Separate from [RadioState] because they change several times a second. */
data class MeterState(
    val sMeter: Int = 0,
    val power: Int = 0,
    val swr: Int = 0,
    val alc: Int = 0,
    val comp: Int = 0,
)

data class MemorySlot(val channel: Int, val frequencyHz: Long, val mode: RadioMode, val filter: Int)

private const val SEND_GAP_MS = 20L
private const val REPLY_TIMEOUT_MS = 500L
private const val TUNE_TIMEOUT_MS = 20_000L
private const val TUNE_POLL_MS = 250L
private const val TUNE_MAX_UNANSWERED = 3

/** Readbacks this soon after a local change may still carry the old value, so they are ignored. */
private const val LOCAL_EDIT_HOLD_MS = 600L

/**
 * Mirrors the radio's state. The radio only ACKs writes, so setters update [radioState] at once;
 * periodic reads then correct it if the radio disagrees.
 */
@Singleton
class CivController @Inject constructor() {
    private val parser = CivParser()
    private val scopeAssembler = ScopeAssembler()
    @Volatile private var ra = 0xA4
    private val ca = 0xE0

    private val _radioState = MutableStateFlow(RadioState())
    val radioState: StateFlow<RadioState> = _radioState.asStateFlow()

    private val _meters = MutableStateFlow(MeterState())
    val meters: StateFlow<MeterState> = _meters.asStateFlow()

    private val _scope = MutableStateFlow<ScopeFrame?>(null)
    val scope: StateFlow<ScopeFrame?> = _scope.asStateFlow()

    private val responses = MutableSharedFlow<CivResponse>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile private var sendCiv: (suspend (CivFrame) -> Unit)? = null

    // Latest unsent frame per control: dragging a slider or spinning the dial never builds a backlog.
    private val pending = LinkedHashMap<String, CivFrame>()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var freqEditMs = 0L
    @Volatile private var modeEditMs = 0L
    @Volatile private var pttEditMs = 0L

    /** Starts a session; everything launched here ends with [scope]. */
    fun attach(civBytes: Flow<ByteArray>, sender: suspend (CivFrame) -> Unit, scope: CoroutineScope, civAddress: Int = 0xA4) {
        ra = civAddress
        synchronized(pending) { pending.clear() }
        _radioState.value = RadioState()
        _meters.value = MeterState()
        _scope.value = null
        sendCiv = sender
        // Undispatched, so replies to the first commands can't arrive before we listen.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { civBytes.collect { onFrameReceived(CivFrame(it)) } }
        scope.launch {
            for (signal in wake) {
                while (true) {
                    val frame = nextPending() ?: break
                    sender(frame)
                    delay(SEND_GAP_MS)
                }
            }
        }
        resumeScope() // a screen may have asked for it before the session was attached
    }

    fun detach() {
        sendCiv = null
        _radioState.update { it.copy(pttOn = false, tuning = false) }
        _meters.value = MeterState()
        _scope.value = null
    }

    private fun enqueue(key: String, frame: CivFrame) {
        if (sendCiv == null) return
        synchronized(pending) { pending[key] = frame }
        wake.trySend(Unit)
    }

    private fun nextPending(): CivFrame? = synchronized(pending) {
        val it = pending.entries.iterator()
        if (it.hasNext()) it.next().value.also { _ -> it.remove() } else null
    }

    private fun onFrameReceived(frame: CivFrame) {
        if (!frame.isValid || frame.sourceAddr == ca) return // our own frames echoed back
        val resp = parser.parse(frame)
        when (resp) {
            is CivResponse.Frequency ->
                if (resp.vfo == 0 && !heldSince(freqEditMs)) _radioState.update { it.copy(frequencyHz = resp.hz) }
            is CivResponse.Mode ->
                if (!heldSince(modeEditMs)) _radioState.update { it.copy(mode = resp.mode, filter = resp.filter) }
            is CivResponse.ModeExtended ->
                if (resp.vfo == 0 && !heldSince(modeEditMs)) {
                    _radioState.update { it.copy(mode = resp.mode, filter = resp.filter, dataMode = resp.dataMode) }
                }
            is CivResponse.Meter -> _meters.update {
                when (resp.type) {
                    MeterType.S_METER -> it.copy(sMeter = resp.rawValue)
                    MeterType.PWR -> it.copy(power = resp.rawValue)
                    MeterType.SWR -> it.copy(swr = resp.rawValue)
                    MeterType.ALC -> it.copy(alc = resp.rawValue)
                    MeterType.COMP -> it.copy(comp = resp.rawValue)
                    MeterType.VD, MeterType.ID -> it
                }
            }
            is CivResponse.Level -> _radioState.update { it.withLevel(resp.type, resp.value) }
            is CivResponse.Function -> _radioState.update { it.withFunction(resp.type, resp.value) }
            is CivResponse.Attenuator -> _radioState.update { it.copy(attOn = resp.on) }
            is CivResponse.Split -> _radioState.update { it.copy(splitOn = resp.on) }
            is CivResponse.PttState -> if (!heldSince(pttEditMs)) _radioState.update { it.copy(pttOn = resp.on) }
            is CivResponse.ScopeData -> scopeAssembler.feed(resp.data)?.let { _scope.value = it }
            CivResponse.Ack, CivResponse.Nak, is CivResponse.TunerState, is Raw -> Unit
        }
        responses.tryEmit(resp)
    }

    private fun nowMs() = System.nanoTime() / 1_000_000
    private fun heldSince(editMs: Long) = editMs != 0L && nowMs() - editMs < LOCAL_EDIT_HOLD_MS

    // ── Tuning ──────────────────────────────────────────────────────────────
    fun setFrequency(hz: Long) {
        freqEditMs = nowMs()
        _radioState.update { it.copy(frequencyHz = hz) }
        enqueue("freq", setFrequency(hz, ra, ca))
    }

    fun setMode(mode: RadioMode, filter: Int = 1) {
        modeEditMs = nowMs()
        _radioState.update { it.copy(mode = mode, filter = filter) }
        enqueue("mode", setMode(mode, filter, ra, ca))
    }

    fun setDataMode(on: Boolean) {
        modeEditMs = nowMs()
        val s = _radioState.value
        _radioState.update { it.copy(dataMode = on) }
        enqueue("data", setModeExtended(0, s.mode, s.filter, on, ra, ca))
    }

    fun selectVfo(vfo: Int) {
        _radioState.update { it.copy(activeVfo = vfo) }
        enqueue("vfo", selectVfo(vfo, ra, ca))
        readTuning()
    }

    fun swapVfo() {
        enqueue("vfoSwap", swapVfo(ra, ca))
        readTuning()
    }

    fun equalizeVfo() = enqueue("vfoEqual", equalizeVfo(ra, ca))

    fun setSplit(on: Boolean) {
        _radioState.update { it.copy(splitOn = on) }
        enqueue("split", setSplit(on, ra, ca))
    }

    // ── Levels and functions ────────────────────────────────────────────────
    fun setLevel(type: LevelType, value: Int) {
        val v = value.coerceIn(0, 255)
        _radioState.update { it.withLevel(type, v) }
        enqueue("level$type", setLevel(type, v, ra, ca))
    }

    fun setFunction(type: FunctionType, value: Int) {
        _radioState.update { it.withFunction(type, value) }
        enqueue("func$type", setFunction(type, value, ra, ca))
    }

    fun setAttenuator(on: Boolean) {
        _radioState.update { it.copy(attOn = on) }
        enqueue("att", setAttenuator(on, ra, ca))
    }

    // ── TX ──────────────────────────────────────────────────────────────────
    /** Bypasses the queue: keying must never wait behind other traffic. */
    suspend fun setPtt(on: Boolean) {
        pttEditMs = nowMs()
        _radioState.update { it.copy(pttOn = on) }
        sendCiv?.invoke(setPtt(on, ra, ca))
    }

    /**
     * Runs the external antenna tuner and waits until it finishes. False if the radio refuses or
     * stops without a match - the usual answer when no tuner is connected.
     */
    suspend fun startTuner(): Boolean {
        _radioState.update { it.copy(tuning = true) }
        try {
            val answer = request(startTuner(ra, ca)) { it is CivResponse.Ack || it is CivResponse.Nak }
            if (answer !is CivResponse.Ack) return false
            return withTimeoutOrNull(TUNE_TIMEOUT_MS) {
                var unanswered = 0
                var result: Boolean? = null
                while (result == null) {
                    delay(TUNE_POLL_MS)
                    val state = request(readTunerState(ra, ca)) { it is CivResponse.TunerState } as? CivResponse.TunerState
                    if (state == null) {
                        if (++unanswered >= TUNE_MAX_UNANSWERED) result = false
                    } else if (!state.tuning) {
                        result = state.on
                    }
                }
                result
            } ?: false
        } finally {
            _radioState.update { it.copy(tuning = false) }
        }
    }

    // ── Scope ───────────────────────────────────────────────────────────────
    private var scopeUsers = 0

    /** Each call must be paired with [stopScope]; the stream runs while anyone needs it. */
    @Synchronized
    fun startScope() {
        if (scopeUsers++ == 0) enableScope()
    }

    @Synchronized
    fun stopScope() {
        if (scopeUsers == 0 || --scopeUsers > 0) return
        enqueue("scopeData", setScopeDataOutput(false, ra, ca))
        _scope.value = null
    }

    @Synchronized
    private fun resumeScope() {
        if (scopeUsers > 0) enableScope()
    }

    private fun enableScope() {
        enqueue("scopeOn", setScopeOn(true, ra, ca))
        enqueue("scopeData", setScopeDataOutput(true, ra, ca))
    }

    fun setScopeMode(mode: ScopeMode) = enqueue("scopeMode", setScopeMode(mode, ra, ca))
    fun setScopeSpan(halfSpanHz: Long) = enqueue("scopeSpan", setScopeSpan(halfSpanHz, ra, ca))

    // ── Polling ─────────────────────────────────────────────────────────────
    fun pollMeters() {
        val wanted = if (_radioState.value.pttOn) {
            listOf(MeterType.PWR, MeterType.SWR, MeterType.ALC, MeterType.COMP)
        } else {
            listOf(MeterType.S_METER)
        }
        wanted.forEach { enqueue("read$it", readMeter(it, ra, ca)) }
    }

    /** What can change on the radio's own front panel while we are connected. */
    fun pollStatus() {
        readTuning()
        enqueue("readPtt", readPttState(ra, ca))
    }

    fun pollAll() {
        pollStatus()
        LevelType.entries.forEach { enqueue("read$it", readLevel(it, ra, ca)) }
        FunctionType.entries.forEach { enqueue("readFunc$it", readFunction(it, ra, ca)) }
        enqueue("readAtt", readAttenuator(ra, ca))
        enqueue("readSplit", readSplit(ra, ca))
    }

    private fun readTuning() {
        enqueue("readFreq", readFrequency(ra, ca))
        enqueue("readMode", readMode(ra, ca))
        enqueue("readModeExt", readModeExtended(0, ra, ca))
    }

    // ── Memories ────────────────────────────────────────────────────────────
    /** Recalls [channel] on the radio and reads it back; null if it is blank or doesn't exist. */
    suspend fun readMemory(channel: Int): MemorySlot? {
        val ack = request(selectMemoryChannel(channel, ra, ca)) { it is CivResponse.Ack || it is CivResponse.Nak }
        if (ack !is CivResponse.Ack) return null
        // A blank channel answers with a short frame, which parses as Raw.
        val freq = request(readFrequency(ra, ca)) { it is CivResponse.Frequency || it.isRaw(0x03) }
            as? CivResponse.Frequency ?: return null
        val mode = request(readMode(ra, ca)) { it is CivResponse.Mode || it.isRaw(0x04) }
            as? CivResponse.Mode ?: return null
        return MemorySlot(channel, freq.hz, mode.mode, mode.filter)
    }

    /** Leaves memory mode after [readMemory]. */
    fun returnToVfo() {
        enqueue("vfoMode", selectVfoMode(ra, ca))
        readTuning()
    }

    private fun CivResponse.isRaw(command: Int) = this is Raw && frame.command == command

    private suspend fun request(frame: CivFrame, match: (CivResponse) -> Boolean): CivResponse? =
        withTimeoutOrNull(REPLY_TIMEOUT_MS) {
            responses.onSubscription { sendCiv?.invoke(frame) }.first(match)
        }
}

private fun RadioState.withLevel(type: LevelType, v: Int): RadioState = when (type) {
    LevelType.AF_GAIN -> copy(afGain = v)
    LevelType.RF_GAIN -> copy(rfGain = v)
    LevelType.SQL -> copy(squelch = v)
    LevelType.MIC -> copy(micGain = v)
    LevelType.RF_POWER -> copy(rfPower = v)
    LevelType.COMP -> copy(compLevel = v)
    LevelType.NR, LevelType.NB -> this
}

private fun RadioState.withFunction(type: FunctionType, v: Int): RadioState = when (type) {
    FunctionType.PREAMP -> copy(preamp = v)
    FunctionType.AGC -> copy(agcSpeed = v)
    FunctionType.NB -> copy(nbOn = v != 0)
    FunctionType.NR -> copy(nrOn = v != 0)
    FunctionType.NOTCH -> copy(notchOn = v != 0)
    FunctionType.COMP -> copy(compOn = v != 0)
    FunctionType.MONITOR -> copy(monitorOn = v != 0)
    FunctionType.VOX -> copy(voxOn = v != 0)
    FunctionType.BK_IN -> copy(bkInOn = v != 0)
}
