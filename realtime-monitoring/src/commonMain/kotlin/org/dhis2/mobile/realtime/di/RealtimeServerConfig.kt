package org.dhis2.mobile.realtime.di

data class RealtimeServerConfig(
    val baseUrl: String,
    val loginPath: String = "/api/auth/login",
    val tokenProvider: TokenProvider = TokenProvider.None,
)

sealed class TokenProvider {
    data object None : TokenProvider()
    data class Static(val token: String) : TokenProvider()
    data class Credentials(val email: String, val password: String, val deviceId: String? = null) : TokenProvider()
}
