package org.dhis2.mobile.realtime.model

data class AuthCredentials(
    val token: String,
    val serverUrl: String,
    val userUid: String,
    val expiresAtMillis: Long?,
) {
    fun isExpired(now: Long): Boolean = expiresAtMillis?.let { it <= now } ?: false
}
