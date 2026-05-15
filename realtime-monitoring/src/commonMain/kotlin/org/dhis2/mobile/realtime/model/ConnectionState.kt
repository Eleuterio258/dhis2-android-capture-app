package org.dhis2.mobile.realtime.model

sealed class ConnectionState {
    data object Idle : ConnectionState()
    data object Connecting : ConnectionState()
    data object Connected : ConnectionState()
    data class Reconnecting(val attempt: Int) : ConnectionState()
    data class Disconnected(val reason: String?) : ConnectionState()
    data class Failed(val cause: Throwable) : ConnectionState()
}
