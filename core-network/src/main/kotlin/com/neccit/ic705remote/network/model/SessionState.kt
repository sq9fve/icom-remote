package com.neccit.ic705remote.network.model

sealed interface SessionState {
    data object Idle : SessionState
    data class Probing(val host: String) : SessionState
    data class LoggingIn(val host: String) : SessionState
    data class TokenIssued(val host: String) : SessionState
    data class Streaming(val host: String) : SessionState
    data class Disconnecting(val host: String) : SessionState
    data class Error(val message: String, val cause: Throwable? = null) : SessionState
}

data class LinkStats(val rttMs: Float = 0f)
