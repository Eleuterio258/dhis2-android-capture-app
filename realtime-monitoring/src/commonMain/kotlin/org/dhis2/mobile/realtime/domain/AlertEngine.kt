package org.dhis2.mobile.realtime.domain

import org.dhis2.mobile.realtime.model.AlertCondition
import org.dhis2.mobile.realtime.model.AlertRule
import org.dhis2.mobile.realtime.model.EventSeverity
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert

class AlertEngine(
    initialRules: List<AlertRule> = emptyList(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val rules = mutableListOf<AlertRule>().apply { addAll(initialRules) }
    private val cooldowns = mutableMapOf<String, Long>()
    private val eventHistory = ArrayDeque<RealtimeEvent>()
    private val historyWindowMillis: Long = 5 * 60 * 1000L

    fun replaceRules(newRules: List<AlertRule>) {
        rules.clear()
        rules.addAll(newRules)
    }

    fun evaluate(event: RealtimeEvent): List<TriggeredAlert> {
        recordHistory(event)
        val now = clock()
        return rules
            .filter { rule -> rule.enabled && notInCooldown(rule, now) }
            .mapNotNull { rule ->
                if (rule.condition.matches(event, eventHistory, now)) {
                    cooldowns[rule.id] = now + rule.cooldownMillis
                    TriggeredAlert(rule, event, now)
                } else {
                    null
                }
            }
    }

    private fun recordHistory(event: RealtimeEvent) {
        eventHistory.addLast(event)
        val cutoff = clock() - historyWindowMillis
        while (eventHistory.isNotEmpty() && eventHistory.first().occurredAt < cutoff) {
            eventHistory.removeFirst()
        }
    }

    private fun notInCooldown(rule: AlertRule, now: Long): Boolean =
        (cooldowns[rule.id] ?: 0L) <= now

    private fun AlertCondition.matches(
        event: RealtimeEvent,
        history: ArrayDeque<RealtimeEvent>,
        now: Long,
    ): Boolean = when (this) {
        is AlertCondition.EventTypeMatch -> event.type == type
        is AlertCondition.SeverityAtLeast -> event.severity.ordinalAtLeast(minSeverity)
        is AlertCondition.PayloadMatch -> event.payload[key] == value
        is AlertCondition.CountInWindow -> {
            val from = now - windowMillis
            history.count { it.type == type && it.occurredAt >= from } >= threshold
        }
    }

    private fun EventSeverity.ordinalAtLeast(min: EventSeverity): Boolean = ordinal >= min.ordinal
}
