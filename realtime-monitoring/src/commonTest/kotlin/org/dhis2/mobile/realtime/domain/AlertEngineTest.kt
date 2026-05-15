package org.dhis2.mobile.realtime.domain

import org.dhis2.mobile.realtime.model.AlertCondition
import org.dhis2.mobile.realtime.model.AlertRule
import org.dhis2.mobile.realtime.model.EventSeverity
import org.dhis2.mobile.realtime.model.EventSource
import org.dhis2.mobile.realtime.model.EventType
import org.dhis2.mobile.realtime.model.RealtimeEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlertEngineTest {

    private fun event(
        id: String = "evt",
        type: EventType = EventType.SyncFailed,
        severity: EventSeverity = EventSeverity.Error,
        at: Long = 1_000L,
        payload: Map<String, String> = emptyMap(),
    ) = RealtimeEvent(
        id = id,
        type = type,
        source = EventSource.DhisSdk,
        occurredAt = at,
        orgUnitUid = null,
        programUid = null,
        trackedEntityUid = null,
        payload = payload,
        severity = severity,
    )

    @Test
    fun triggers_on_event_type_match() {
        val rule = AlertRule(
            id = "r1",
            name = "Sync failed",
            description = "Sync error happened",
            condition = AlertCondition.EventTypeMatch(EventType.SyncFailed),
            severity = EventSeverity.Error,
        )
        val engine = AlertEngine(listOf(rule), clock = { 5_000L })

        val triggered = engine.evaluate(event())

        assertEquals(1, triggered.size)
        assertEquals("r1", triggered.first().rule.id)
    }

    @Test
    fun respects_cooldown_between_triggers() {
        var now = 1_000L
        val rule = AlertRule(
            id = "r2",
            name = "Critical",
            description = "Critical severity",
            condition = AlertCondition.SeverityAtLeast(EventSeverity.Error),
            severity = EventSeverity.Critical,
            cooldownMillis = 10_000L,
        )
        val engine = AlertEngine(listOf(rule), clock = { now })

        val first = engine.evaluate(event(id = "a", at = now))
        now += 1_000L
        val second = engine.evaluate(event(id = "b", at = now))
        now += 20_000L
        val third = engine.evaluate(event(id = "c", at = now))

        assertEquals(1, first.size)
        assertTrue(second.isEmpty())
        assertEquals(1, third.size)
    }

    @Test
    fun triggers_when_count_in_window_exceeded() {
        var now = 0L
        val rule = AlertRule(
            id = "r3",
            name = "Burst",
            description = "Too many failures",
            condition = AlertCondition.CountInWindow(
                type = EventType.SyncFailed,
                threshold = 3,
                windowMillis = 60_000L,
            ),
            severity = EventSeverity.Error,
        )
        val engine = AlertEngine(listOf(rule), clock = { now })

        val r1 = engine.evaluate(event(id = "1", at = now))
        now += 5_000L
        val r2 = engine.evaluate(event(id = "2", at = now))
        now += 5_000L
        val r3 = engine.evaluate(event(id = "3", at = now))

        assertTrue(r1.isEmpty())
        assertTrue(r2.isEmpty())
        assertEquals(1, r3.size)
    }
}
