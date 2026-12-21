package com.neccit.ic705remote.network

import android.util.Log
import com.neccit.ic705remote.network.model.LinkStats
import com.neccit.ic705remote.network.model.SessionState
import com.neccit.ic705remote.network.protocol.AudioChannel
import com.neccit.ic705remote.network.protocol.ControlChannel
import com.neccit.ic705remote.network.protocol.DEFAULT_CONTROL_PORT
import com.neccit.ic705remote.network.protocol.RADIO_SILENCE_TIMEOUT_MS
import com.neccit.ic705remote.network.protocol.RadioUnreachableException
import com.neccit.ic705remote.network.protocol.SerialChannel
import com.neccit.ic705remote.network.protocol.TAG
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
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
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

const val MAX_ATTEMPTS = 4
private const val RETRY_DELAY_MS = 10_000L

@Singleton
class Ic705Session internal constructor(
    private val silenceTimeoutMs: Long,
    private val store: SessionStore = InMemorySessionStore(),
) {
    @Inject constructor(store: SessionStore) : this(RADIO_SILENCE_TIMEOUT_MS, store)

    private class Link(val control: ControlChannel, val serial: SerialChannel, val audio: AudioChannel) {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

        /** Returns whether the radio confirmed the logout. */
        suspend fun close(): Boolean = withContext(NonCancellable) {
            scope.coroutineContext.job.cancelAndJoin() // stops the readers; logging out reads answers itself
            runCatching { audio.disconnect() }
            runCatching { serial.disconnect() }
            runCatching { control.disconnect() }.getOrDefault(false)
        }
    }

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _stats = MutableStateFlow(LinkStats())
    val stats: StateFlow<LinkStats> = _stats.asStateFlow()

    private val _civBytes = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    private val cleanupScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val connectLock = Mutex()

    // Whoever takes the link out of this reference owns closing it, so it is closed exactly once.
    private val link = AtomicReference<Link?>(null)

    fun civCommands(): SharedFlow<ByteArray> = _civBytes.asSharedFlow()

    /** Cancelling the caller aborts the attempt and returns the session to Idle. */
    suspend fun connect(
        host: String,
        user: String,
        pass: String,
        sampleRate: Int = 16000,
        controlPort: Int = DEFAULT_CONTROL_PORT,
    ): Result<Unit> {
        if (link.get() != null || !connectLock.tryLock()) {
            Log.w(TAG, "connect: ignored, already connected or connecting")
            return Result.failure(IllegalStateException("Already connected or connecting"))
        }
        try {
            // Right after an unclean disconnect the radio can stay silent for ~30 s, so retry.
            var attempt = 1
            while (true) {
                Log.d(TAG, "connect: attempt $attempt of $MAX_ATTEMPTS")
                // Left over if the app was killed or the radio did not confirm the logout.
                store.load()?.let { SessionTrace.decode(it) }?.let { old ->
                    _state.value = SessionState.Probing(host, attempt)
                    old.logOut()
                }
                try {
                    openLink(host, controlPort, user, pass, sampleRate, attempt)
                    Log.d(TAG, "connect: connected")
                    return Result.success(Unit)
                } catch (e: RadioUnreachableException) {
                    Log.w(TAG, "connect: no answer from the radio")
                    if (attempt++ >= MAX_ATTEMPTS) throw e
                    _state.value = SessionState.Probing(host, attempt)
                    delay(RETRY_DELAY_MS)
                }
            }
        } catch (e: CancellationException) {
            Log.d(TAG, "connect: cancelled")
            _state.value = SessionState.Idle
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "connect: failed", e)
            _state.value = SessionState.Error(e.message ?: "Connection failed", e)
            return Result.failure(e)
        } finally {
            connectLock.unlock()
        }
    }

    private suspend fun openLink(host: String, port: Int, user: String, pass: String, sampleRate: Int, attempt: Int) {
        val addressId = withContext(Dispatchers.IO) { deriveAddressId() }
        val l = Link(ControlChannel(host, addressId, port, silenceTimeoutMs), SerialChannel(addressId), AudioChannel(addressId))
        try {
            withContext(Dispatchers.IO) {
                _state.value = SessionState.Probing(host, attempt)
                l.serial.open()
                l.audio.open()

                _state.value = SessionState.LoggingIn(host, attempt)
                l.control.connect(user, pass, l.serial.localPort, l.audio.localPort, sampleRate)

                _state.value = SessionState.TokenIssued(host)
                link.set(l)
                // Keep the control stream alive while the other two ports are being opened.
                l.control.startKeepalive(l.scope) { onLinkLost(l) }
                l.serial.connect(host, l.control.rigCivPort, l.control.remoteId)
                l.audio.connect(host, l.control.rigAudioPort, l.control.remoteId)

                l.scope.launch { l.serial.civFrames.collect { _civBytes.emit(it) } }
                l.serial.startReceiving(l.scope)
                l.audio.startReceiving(l.scope)
                startStatsUpdater(l)
            }
            store.save(traceOf(host, port, l))
            if (link.get() !== l) throw IOException("Connection to the radio was lost")
            _state.value = SessionState.Streaming(host)
        } catch (e: Exception) {
            link.compareAndSet(l, null)
            closeLink(l)
            throw e
        }
    }

    suspend fun sendCiv(civBytes: ByteArray) {
        link.get()?.serial?.sendCivFrame(civBytes)
    }

    fun rxAudio(): Flow<ShortArray> {
        val audio = link.get()?.audio ?: throw IllegalStateException("Not connected")
        return audio.rxAudio.map { bytes ->
            ShortArray(bytes.size / 2) { i ->
                ((bytes[i * 2].toInt() and 0xFF) or (bytes[i * 2 + 1].toInt() shl 8)).toShort()
            }
        }
    }

    suspend fun sendTxAudio(pcm: ShortArray) {
        val audio = link.get()?.audio ?: return
        val bytes = ByteArray(pcm.size * 2)
        for (i in pcm.indices) {
            val s = pcm[i].toInt()
            bytes[i * 2] = s.toByte()
            bytes[i * 2 + 1] = (s shr 8).toByte()
        }
        audio.sendTxAudio(bytes)
    }

    /** Closes an established session. To abort one still connecting, cancel [connect]. */
    suspend fun disconnect() {
        val l = link.getAndSet(null) ?: return
        _state.value = SessionState.Disconnecting((_state.value as? SessionState.Streaming)?.host.orEmpty())
        closeLink(l)
        _state.value = SessionState.Idle
    }

    private fun onLinkLost(l: Link) {
        if (!link.compareAndSet(l, null)) return
        // Not on the link's own scope: closing the link cancels that.
        cleanupScope.launch {
            closeLink(l)
            _state.value = SessionState.Error("Connection to the radio was lost")
        }
    }

    /** The trace is kept unless the radio confirmed, so the next connect can say goodbye again. */
    private suspend fun closeLink(l: Link) {
        if (l.close()) store.save("")
    }

    private fun traceOf(host: String, controlPort: Int, l: Link) = SessionTrace(
        host = host,
        localToken = l.control.authHandler.localToken,
        rigToken = l.control.authHandler.rigToken,
        streams = listOf(
            l.control.stream.trace(controlPort),
            l.serial.stream.trace(l.control.rigCivPort),
            l.audio.stream.trace(l.control.rigAudioPort),
        ),
    ).encode()

    private fun startStatsUpdater(l: Link) {
        l.scope.launch {
            while (isActive) {
                _stats.value = LinkStats(rttMs = l.control.rttMs)
                delay(1000)
            }
        }
    }

    /** The last two bytes of our address; the ids of the streams are built from it. */
    private fun deriveAddressId(): Int {
        val address = try {
            java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { !it.isLoopback && it.isUp }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is java.net.Inet4Address }?.address
        } catch (_: java.net.SocketException) {
            null
        } ?: return (System.currentTimeMillis() and 0xFFFF).toInt()
        return ((address[2].toInt() and 0xFF) shl 8) or (address[3].toInt() and 0xFF)
    }
}
