package org.dhis2.mobile.realtime.domain

import org.dhis2.mobile.realtime.model.ConnectionState
import org.dhis2.mobile.realtime.model.EventSource
import org.dhis2.mobile.realtime.model.EventType
import org.dhis2.mobile.realtime.model.RealtimeEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MetricsCollectorTest {

    private fun event(type: EventType, at: Long) = RealtimeEvent(
        id = "$type-$at",
        type = type,
        source = EventSource.DhisSdk,
        occurredAt = at,
        orgUnitUid = null,
        programUid = null,
        trackedEntityUid = null,
    )

    @Test
    fun computes_sync_success_rate() {
        var now = 0L
        val collector = MetricsCollector(clock = { now })

        now = 1_000L
        collector.onEvent(event(EventType.SyncStarted, now))
        now = 2_000L
        collector.onEvent(event(EventType.SyncCompleted, now))

        now = 3_000L
        collector.onEvent(event(EventType.SyncStarted, now))
        now = 4_000L
        collector.onEvent(event(EventType.SyncFailed, now))

        val snapshot = collector.state.value
        assertEquals(0.5, snapshot.syncSuccessRate)
    }

    @Test
    fun reports_connection_state_label() {
        val collector = MetricsCollector(clock = { 1L })
        collector.onConnectionState(ConnectionState.Connected)
        assertEquals("connected", collector.state.value.connectionState)
    }

    @Test
    fun tracks_average_sync_latency() {
        var now = 0L
        val collector = MetricsCollector(clock = { now })

        now = 1_000L
        collector.onEvent(event(EventType.SyncStarted, now))
        now = 1_500L
        collector.onEvent(event(EventType.SyncCompleted, now))

        assertTrue(collector.state.value.avgSyncLatencyMs > 0)
    }
}
