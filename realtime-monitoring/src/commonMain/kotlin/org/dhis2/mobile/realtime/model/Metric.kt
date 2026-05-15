package org.dhis2.mobile.realtime.model

import kotlinx.serialization.Serializable

@Serializable
data class Metric(
    val key: String,
    val value: Double,
    val unit: MetricUnit,
    val tags: Map<String, String> = emptyMap(),
    val timestamp: Long,
)

@Serializable
enum class MetricUnit {
    Count,
    Milliseconds,
    Percent,
    Bytes,
    Ratio,
}

@Serializable
data class MonitoringSnapshot(
    val connectionState: String,
    val eventsPerMinute: Double,
    val syncSuccessRate: Double,
    val avgSyncLatencyMs: Double,
    val pendingEvents: Int,
    val activeAlerts: Int,
    val takenAt: Long,
)
