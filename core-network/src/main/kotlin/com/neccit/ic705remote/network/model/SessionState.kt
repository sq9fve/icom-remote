package com.neccit.ic705remote.network.model

sealed interface SessionState {
    data object Idle : SessionState
    /** [attempt] is above 1 when the radio has not answered yet and we are trying again. */
    data class Probing(val host: String, val attempt: Int = 1) : SessionState
    data class LoggingIn(val host: String, val attempt: Int = 1) : SessionState
    data class TokenIssued(val host: String) : SessionState
    data class Streaming(val host: String) : SessionState
    data class Disconnecting(val host: String) : SessionState
    data class Error(val message: String, val cause: Throwable? = null) : SessionState
}

data class LinkStats(val rttMs: Float = 0f)
