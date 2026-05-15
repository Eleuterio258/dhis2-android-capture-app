package org.dhis2.mobile.realtime.data

import kotlinx.coroutines.flow.Flow
import org.dhis2.mobile.realtime.model.AuthCredentials
import org.dhis2.mobile.realtime.model.ConnectionState
import org.dhis2.mobile.realtime.model.RealtimeEvent

interface RealtimeClient {
    val connectionState: Flow<ConnectionState>
    val incomingEvents: Flow<RealtimeEvent>

    suspend fun connect(credentials: AuthCredentials)
    suspend fun disconnect(reason: String? = null)
    suspend fun publish(event: RealtimeEvent): Boolean
}
