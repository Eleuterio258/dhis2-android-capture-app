package org.dhis2.mobile.realtime.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.dhis2.mobile.realtime.model.ConnectionState
import org.dhis2.mobile.realtime.model.EventType
import org.dhis2.mobile.realtime.model.MonitoringSnapshot
import org.dhis2.mobile.realtime.model.RealtimeEvent

class MetricsCollector(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val rollingWindowMillis: Long = 60_000L,
) {
    private val snapshot = MutableStateFlow(emptySnapshot())
    val state: StateFlow<MonitoringSnapshot> = snapshot

    private val timestamps = ArrayDeque<Long>()
    private val syncDurations = ArrayDeque<Long>()
    private var syncSuccess = 0L
    private var syncFailure = 0L
    private var pendingSyncStartedAt: Long? = null
    private var pending: Int = 0
    private var activeAlerts: Int = 0
    private var connection: String = ConnectionState.Idle.label()

    fun onEvent(event: RealtimeEvent) {
        val now = clock()
        timestamps.addLast(now)
        evictOld(now)

        when (event.type) {
            EventType.SyncStarted -> pendingSyncStartedAt = now
            EventType.SyncCompleted -> {
                syncSuccess++
                pendingSyncStartedAt?.let { syncDurations.addLast(now - it) }
                pendingSyncStartedAt = null
            }
            EventType.SyncFailed -> {
                syncFailure++
                pendingSyncStartedAt = null
            }
            else -> Unit
        }
        publish(now)
    }

    fun onConnectionState(state: ConnectionState) {
        connection = state.label()
        publish(clock())
    }

    fun onPendingChanged(count: Int) {
        pending = count
        publish(clock())
    }

    fun onActiveAlerts(count: Int) {
        activeAlerts = count
        publish(clock())
    }

    private fun evictOld(now: Long) {
        val cutoff = now - rollingWindowMillis
        while (timestamps.isNotEmpty() && timestamps.first() < cutoff) {
            timestamps.removeFirst()
        }
        while (syncDurations.size > 50) {
            syncDurations.removeFirst()
        }
    }

    private fun publish(now: Long) {
        val total = syncSuccess + syncFailure
        val rate = if (total > 0L) syncSuccess.toDouble() / total.toDouble() else 1.0
        val avgLatency = if (syncDurations.isNotEmpty()) syncDurations.average() else 0.0
        val perMinute = timestamps.size.toDouble() * (60_000.0 / rollingWindowMillis)

        snapshot.update {
            it.copy(
                connectionState = connection,
                eventsPerMinute = perMinute,
                syncSuccessRate = rate,
                avgSyncLatencyMs = avgLatency,
                pendingEvents = pending,
                activeAlerts = activeAlerts,
                takenAt = now,
            )
        }
    }

    private fun ConnectionState.label(): String = when (this) {
        ConnectionState.Idle -> "idle"
        ConnectionState.Connecting -> "connecting"
        ConnectionState.Connected -> "connected"
        is ConnectionState.Reconnecting -> "reconnecting:$attempt"
        is ConnectionState.Disconnected -> "disconnected"
        is ConnectionState.Failed -> "failed"
    }

    private fun emptySnapshot() = MonitoringSnapshot(
        connectionState = "idle",
        eventsPerMinute = 0.0,
        syncSuccessRate = 1.0,
        avgSyncLatencyMs = 0.0,
        pendingEvents = 0,
        activeAlerts = 0,
        takenAt = clock(),
    )
}
