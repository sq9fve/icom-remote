package com.neccit.ic705remote.network.protocol

import android.util.Log
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** adb logcat IC705:D *:S - connection steps. Never log credentials or tokens here. */
internal const val TAG = "IC705"
private const val AUTH_TIMEOUT_MS = 8000L
private const val LOGOUT_TIMEOUT_MS = 1000L
private const val AYT_TIMEOUT_MS = 500L
private const val AYT_MAX_ATTEMPTS = 20
private const val ERR_BAD_CREDENTIALS = 0xFFFFFFFE.toInt()

/** The radio never answered. Unlike other failures this is worth retrying. */
class RadioUnreachableException : IOException("Radio did not respond. Check the address and Wi-Fi connection.")

data class AuthResult(val rigCivPort: Int, val rigAudioPort: Int)

class AuthHandler(private val stream: PacketStream) {
    private val channel = stream.channel
    private val senderId get() = stream.senderId
    private val innerSeq = SequenceTracker(start = 0x30)
    var localToken = 0; private set
    var rigToken = 0; private set

    suspend fun login(
        username: String,
        password: String,
        localCivPort: Int,
        localAudioPort: Int,
        sampleRate: Int,
    ): AuthResult {
        Log.d(TAG, "control: looking for the radio at ${channel.remote} from local port ${channel.localPort}, id=%08x".format(senderId))
        stream.remoteId = findRadio() ?: throw RadioUnreachableException()
        awaitReady()
        Log.d(TAG, "control: radio ready, sending login")

        localToken = (System.currentTimeMillis() and 0xFFFFL).toInt()
        stream.sendTracked {
            buildLoginPkt(senderId, it, stream.remoteId, username, password, innerSeq.next(), localToken, 0)
        }
        val loginResp = await { it.isData(PacketSize.LOGIN_RESP) }
            ?: throw IOException("No login response from radio")
        val authErr = loginResp.payload.getBEInt(32)
        Log.d(TAG, "control: login answer, error=0x%08x".format(authErr))
        if (authErr == ERR_BAD_CREDENTIALS) throw IOException("Wrong username or password")
        if (authErr != 0) throw IOException("Login rejected (error 0x%08x)".format(authErr))
        rigToken = loginResp.payload.getBEInt(12)
        sendToken(TOKEN_CONFIRM)

        Log.d(TAG, "control: waiting for connection info")
        // The radio announces itself with ConnInfo; busy != 0 means another client holds it.
        var sawBusy = false
        val connInfo = await { pkt ->
            pkt.isData(PacketSize.CONN_INFO) && (pkt.payload[80].toInt() == 0).also { free -> if (!free) sawBusy = true }
        } ?: throw IOException(if (sawBusy) "Radio is in use by another client" else "No connection info from radio")

        Log.d(TAG, "control: radio is free, requesting CI-V and audio ports")
        val rigName = String(connInfo.payload, 48, 32, Charsets.UTF_8).substringBefore('\u0000').trim()
        stream.sendTracked {
            buildConnInfoResponsePkt(
                senderId, it, stream.remoteId, innerSeq.next(), localToken, rigToken,
                connInfo.toBytes(), rigName, username, localCivPort, localAudioPort, sampleRate,
            )
        }

        val status = await { pkt ->
            pkt.isData(PacketSize.STATUS) && pkt.payload.getBEInt(32) == 0 && pkt.payload[48].toInt() == 0
        } ?: throw IOException("Radio did not open the CI-V and audio ports")
        val result = AuthResult(status.payload.getBEShort(50), status.payload.getBEShort(54))
        Log.d(TAG, "control: login complete, rig='$rigName' civPort=${result.rigCivPort} audioPort=${result.rigAudioPort}")
        return result
    }

    /** Handshake for the serial and audio ports, which need no login of their own. */
    suspend fun connectSecondaryPort(knownRemoteId: Int) {
        val found = findRadio()
        Log.d(TAG, "port ${channel.localPort}: ${if (found == null) "no answer, trying anyway" else "radio found"}")
        stream.remoteId = found ?: knownRemoteId
        awaitReady()
        Log.d(TAG, "port ${channel.localPort}: ready")
    }

    /** No-op until the radio has issued a token. */
    suspend fun sendToken(requestType: Int) {
        if (rigToken == 0) return
        stream.sendTracked {
            buildTokenPkt(senderId, it, stream.remoteId, requestType, innerSeq.next(), localToken, rigToken)
        }
    }

    /** Logs out and gives the radio time to confirm. Nothing else may be reading the channel. */
    suspend fun releaseToken(): Boolean {
        if (rigToken == 0) return true
        sendToken(TOKEN_DELETE)
        val answer = await(LOGOUT_TIMEOUT_MS) { it.isData(PacketSize.TOKEN) }
        Log.d(TAG, if (answer != null) "control: logout confirmed" else "control: logout not confirmed")
        return answer != null
    }

    private suspend fun findRadio(): Int? {
        repeat(AYT_MAX_ATTEMPTS) {
            channel.sendPacket(buildAreYouTherePkt(senderId, seq = 0))
            await(AYT_TIMEOUT_MS) { it.type == PacketType.I_AM_HERE && it.senderId != 0 }
                ?.let { return it.senderId }
        }
        return null
    }

    private suspend fun awaitReady() {
        channel.sendPacket(buildAreYouReadyPkt(senderId, stream.remoteId))
        await { it.type == PacketType.I_AM_READY } ?: throw IOException("Radio is not ready to connect")
    }

    private suspend fun await(
        timeoutMs: Long = AUTH_TIMEOUT_MS,
        match: (IcomPacket) -> Boolean,
    ): IcomPacket? = withTimeoutOrNull(timeoutMs) {
        var found: IcomPacket? = null
        while (found == null) {
            val pkt = channel.receiveRaw()?.toIcomPacket() ?: continue
            if (pkt.type != PacketType.PING && pkt.totalSize > HEADER_SIZE || pkt.type != PacketType.DATA && pkt.type != PacketType.PING) {
                Log.d(TAG, "port ${channel.localPort}: received type=${pkt.type} size=${pkt.totalSize}${pkt.statusNote()}")
            }
            if (!stream.handleMaintenance(pkt) && match(pkt)) found = pkt
        }
        found
    }

    /** The fields that decide whether these packets are accepted. */
    private fun IcomPacket.statusNote(): String = when {
        isData(PacketSize.CONN_INFO) -> " busy=${payload[80]}"
        isData(PacketSize.STATUS) -> " error=0x%08x disconnect=%d".format(payload.getBEInt(32), payload[48])
        else -> ""
    }

    private fun IcomPacket.isData(size: Int) = type == PacketType.DATA && totalSize == size
}
