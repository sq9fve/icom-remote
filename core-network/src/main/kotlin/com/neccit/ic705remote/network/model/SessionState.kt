package com.neccit.ic705remote.network.model

sealed interface SessionState {
    data object Idle : SessionState
    data class Probing(val host: String) : SessionState
    data class LoggingIn(val host: String) : SessionState
    data class TokenIssued(val host: String) : SessionState
    data class Connected(val host: String) : SessionState
    data class Streaming(val host: String) : SessionState
    data class Disconnecting(val host: String) : SessionState
    data class Error(val message: String, val cause: Throwable? = null) : SessionState
}

data class LinkStats(
    val rttMs: Float = 0f,
    val jitterMs: Float = 0f,
    val lossPercent: Float = 0f,
    val codec: AudioCodec = AudioCodec.LPCM_16BIT_16KHZ,
    val bitrateKbps: Float = 0f,
    val packetsSent: Long = 0,
    val packetsReceived: Long = 0,
)

enum class AudioCodec(val id: Int, val sampleRate: Int, val channels: Int, val bitsPerSample: Int) {
    LPCM_16BIT_8KHZ(0x01, 8000, 1, 16),
    LPCM_16BIT_16KHZ(0x02, 16000, 1, 16),
    LPCM_16BIT_24KHZ(0x04, 24000, 1, 16),
    LPCM_16BIT_48KHZ(0x08, 48000, 1, 16),
    ULAW_8KHZ(0x10, 8000, 1, 8),
    OPUS(0x20, 48000, 1, 16);

    companion object {
        fun fromId(id: Int): AudioCodec = entries.firstOrNull { it.id == id } ?: LPCM_16BIT_16KHZ
    }
}
