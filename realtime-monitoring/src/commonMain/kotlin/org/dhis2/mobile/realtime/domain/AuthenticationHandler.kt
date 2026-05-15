package org.dhis2.mobile.realtime.domain

import org.dhis2.mobile.realtime.model.AuthCredentials

interface AuthenticationHandler {
    suspend fun currentCredentials(): AuthCredentials?
    suspend fun refresh(): AuthCredentials?
    suspend fun invalidate()
}
