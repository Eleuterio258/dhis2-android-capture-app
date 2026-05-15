package org.dhis2.mobile.realtime.model

import kotlinx.serialization.Serializable

@Serializable
data class AlertRule(
    val id: String,
    val name: String,
    val description: String,
    val condition: AlertCondition,
    val severity: EventSeverity,
    val enabled: Boolean = true,
    val cooldownMillis: Long = 60_000L,
)

@Serializable
sealed class AlertCondition {
    @Serializable
    data class EventTypeMatch(val type: EventType) : AlertCondition()

    @Serializable
    data class SeverityAtLeast(val minSeverity: EventSeverity) : AlertCondition()

    @Serializable
    data class CountInWindow(
        val type: EventType,
        val threshold: Int,
        val windowMillis: Long,
    ) : AlertCondition()

    @Serializable
    data class PayloadMatch(val key: String, val value: String) : AlertCondition()
}

@Serializable
data class TriggeredAlert(
    val rule: AlertRule,
    val triggeringEvent: RealtimeEvent,
    val triggeredAt: Long,
)
