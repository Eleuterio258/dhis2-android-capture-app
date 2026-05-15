package org.dhis2.mobile.realtime.data

import kotlinx.coroutines.flow.Flow
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert

interface RealtimeRepository {
    suspend fun queueEvent(event: RealtimeEvent)
    suspend fun nextPending(limit: Int = 50): List<RealtimeEvent>
    suspend fun markDelivered(ids: List<String>)
    suspend fun pendingCount(): Int

    suspend fun saveAlert(alert: TriggeredAlert)
    fun observeAlerts(): Flow<List<TriggeredAlert>>
    fun observeRecentEvents(limit: Int = 100): Flow<List<RealtimeEvent>>
}
