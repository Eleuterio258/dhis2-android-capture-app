package org.dhis2.mobile.realtime.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert
import java.util.ArrayDeque

class InMemoryRealtimeRepository(
    private val maxBuffer: Int = 1_000,
    private val maxAlerts: Int = 100,
    private val maxRecentEvents: Int = 200,
) : RealtimeRepository {

    private val mutex = Mutex()
    private val pending = ArrayDeque<RealtimeEvent>()
    private val pendingIds = HashSet<String>()

    private val recentEvents = MutableStateFlow<List<RealtimeEvent>>(emptyList())
    private val alerts = MutableStateFlow<List<TriggeredAlert>>(emptyList())

    override suspend fun queueEvent(event: RealtimeEvent) = mutex.withLock {
        if (pendingIds.add(event.id)) {
            pending.addLast(event)
            while (pending.size > maxBuffer) {
                pending.pollFirst()?.let { pendingIds.remove(it.id) }
            }
        }
        recentEvents.update { current ->
            (listOf(event) + current).take(maxRecentEvents)
        }
    }

    override suspend fun nextPending(limit: Int): List<RealtimeEvent> = mutex.withLock {
        pending.take(limit)
    }

    override suspend fun markDelivered(ids: List<String>) = mutex.withLock {
        val idSet = ids.toHashSet()
        val iterator = pending.iterator()
        while (iterator.hasNext()) {
            val event = iterator.next()
            if (event.id in idSet) {
                iterator.remove()
                pendingIds.remove(event.id)
            }
        }
    }

    override suspend fun pendingCount(): Int = mutex.withLock { pending.size }

    override suspend fun saveAlert(alert: TriggeredAlert) {
        alerts.update { current -> (listOf(alert) + current).take(maxAlerts) }
    }

    override fun observeAlerts(): Flow<List<TriggeredAlert>> = alerts.asStateFlow()

    override fun observeRecentEvents(limit: Int): Flow<List<RealtimeEvent>> = recentEvents.asStateFlow()
}
