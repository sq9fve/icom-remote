package com.neccit.ic705remote.network

import com.neccit.ic705remote.network.model.LinkStats
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.network.protocol.AudioChannel
import com.neccit.ic705remote.network.protocol.ControlChannel
import com.neccit.ic705remote.network.protocol.SerialChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Ic705Session @Inject constructor() {
    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(LinkStats())
    val stats: StateFlow<LinkStats> = _stats.asStateFlow()

    private val _civBytes = MutableSharedFlow<ByteArray>(replay = 0, extraBufferCapacity = 256)

    private var sessionScope: CoroutineScope? = null
    private var controlChannel: ControlChannel? = null
    private var serialChannel: SerialChannel? = null
    private var audioChannel: AudioChannel? = null
    private var statsJob: Job? = null
    private var senderId: Int = 0
    private var civAddr: Int = 0xA4

    fun civCommands(): SharedFlow<ByteArray> = _civBytes.asSharedFlow()

    suspend fun connect(
        host: String,
        user: String,
        pass: String,
        civAddr: Int = 0xA4,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (_state.value !is SessionState.Idle && _state.value !is SessionState.Error) {
            return@withContext Result.failure(IllegalStateException("Already connected or connecting"))
        }
        val session = this@Ic705Session
        session.civAddr = civAddr
        senderId = deriveSenderId()

        // The IC-705 RS-BA1 server holds a session lock for ~30s after disconnect.
        // Retry up to 4 times with 10s delay so the user never has to tap Connect twice.
        val maxAttempts = 4
        val retryDelayMs = 10_000L
        var lastError: Exception = IllegalStateException("Connection failed")

        for (attempt in 1..maxAttempts) {
            if (attempt > 1) {
                _state.value = SessionState.Probing(host)
                delay(retryDelayMs)
            }
            try {
                _state.value = SessionState.Probing(host)

                val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

                val serial = SerialChannel(senderId)
                serial.open()
                val audio = AudioChannel(senderId)
                audio.open()

                _state.value = SessionState.LoggingIn(host)
                val ctrl = ControlChannel(host, senderId)
                ctrl.connect(user, pass, serial.localPort, audio.localPort)

                // Auth succeeded — commit to instance state
                sessionScope = scope
                serialChannel = serial
                audioChannel = audio
                controlChannel = ctrl

                _state.value = SessionState.TokenIssued(host)
                serial.connect(host, ctrl.rigCivPort, ctrl.remoteId)
                audio.connect(host, ctrl.rigAudioPort, ctrl.remoteId)

                _state.value = SessionState.Connected(host)
                ctrl.startKeepalive(scope) { handleDisconnect() }
                serial.startReceiving(scope)
                audio.startReceiving(scope)
                scope.launch { serial.civFrames.collect { bytes -> _civBytes.emit(bytes) } }
                startStatsUpdater(scope)

                _state.value = SessionState.Streaming(host)
                return@withContext Result.success(Unit)
            } catch (e: Exception) {
                lastError = e
                // clean up this attempt's resources before next retry
                try { audioChannel?.disconnect() } catch (_: Exception) {}
                try { serialChannel?.disconnect() } catch (_: Exception) {}
                try { controlChannel?.disconnect() } catch (_: Exception) {}
                sessionScope?.cancel()
                audioChannel = null; serialChannel = null; controlChannel = null; sessionScope = null

                val isAytTimeout = e.message?.contains("ARE_YOU_THERE") == true
                if (!isAytTimeout || attempt >= maxAttempts) break
            }
        }

        _state.value = SessionState.Error(lastError.message ?: "Connection failed", lastError)
        Result.failure(lastError)
    }

    suspend fun sendCiv(civBytes: ByteArray) {
        serialChannel?.sendCivFrame(civBytes)
    }

    fun rxAudio(): Flow<ShortArray> {
        val ch = audioChannel ?: throw IllegalStateException("Not connected")
        return ch.rxAudio.map { bytes ->
            ShortArray(bytes.size / 2) { i ->
                ((bytes[i * 2].toInt() and 0xFF) or ((bytes[i * 2 + 1].toInt() and 0xFF) shl 8)).toShort()
            }
        }
    }

    suspend fun sendTxAudio(pcm: ShortArray) {
        val bytes = ByteArray(pcm.size * 2)
        pcm.forEachIndexed { i, s ->
            bytes[i * 2]     = (s.toInt() and 0xFF).toByte()
            bytes[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        audioChannel?.sendTxAudio(bytes)
    }

    suspend fun setPtt(on: Boolean) {
        val civBytes = byteArrayOf(
            0xFE.toByte(), 0xFE.toByte(),
            civAddr.toByte(), 0xE0.toByte(),
            0x1C, 0x00,
            if (on) 0x01 else 0x00,
            0xFD.toByte(),
        )
        sendCiv(civBytes)
    }

    suspend fun disconnect() {
        if (_state.value is SessionState.Idle) return
        val host = when (val s = _state.value) {
            is SessionState.Connected    -> s.host
            is SessionState.Streaming   -> s.host
            is SessionState.Disconnecting -> return
            else -> ""
        }
        _state.value = SessionState.Disconnecting(host)
        cleanup()
        _state.value = SessionState.Idle
    }

    private fun handleDisconnect() {
        CoroutineScope(Dispatchers.IO).launch {
            cleanup()
            _state.value = SessionState.Error("Connection lost", null)
        }
    }

    private suspend fun cleanup() {
        statsJob?.cancel()
        try { audioChannel?.disconnect() } catch (_: Exception) {}
        try { serialChannel?.disconnect() } catch (_: Exception) {}
        try { controlChannel?.disconnect() } catch (_: Exception) {}
        sessionScope?.cancel()
        audioChannel = null
        serialChannel = null
        controlChannel = null
        sessionScope = null
    }

    private fun startStatsUpdater(scope: CoroutineScope) {
        statsJob = scope.launch {
            while (isActive) {
                delay(1000)
                val ctrl = controlChannel ?: break
                val audio = audioChannel ?: break
                _stats.value = _stats.value.copy(
                    rttMs = ctrl.rttMs,
                    codec = audio.negotiatedCodec,
                )
            }
        }
    }

    private fun deriveSenderId(): Int = try {
        val iface = java.net.NetworkInterface.getNetworkInterfaces()?.toList()
            ?.firstOrNull { !it.isLoopback && it.isUp }
        val addr = iface?.inetAddresses?.toList()
            ?.firstOrNull { it is java.net.Inet4Address }
        if (addr != null) {
            val raw = addr.address
            ((raw[0].toInt() and 0xFF) shl 24) or
            ((raw[1].toInt() and 0xFF) shl 16) or
            ((raw[2].toInt() and 0xFF) shl 8)  or
             (raw[3].toInt() and 0xFF)
        } else (System.currentTimeMillis() and 0xFFFFFFFFL).toInt()
    } catch (_: Exception) {
        (System.currentTimeMillis() and 0xFFFFFFFFL).toInt()
    }
}
