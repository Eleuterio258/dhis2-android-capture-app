package org.dhis2.mobile.realtime.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RealtimeEvent(
    val id: String,
    val type: EventType,
    val source: EventSource,
    @SerialName("occurred_at")
    val occurredAt: Long,
    val orgUnitUid: String?,
    val programUid: String?,
    val trackedEntityUid: String?,
    val payload: Map<String, String> = emptyMap(),
    val severity: EventSeverity = EventSeverity.Info,
)

@Serializable
enum class EventType {
    SyncStarted,
    SyncCompleted,
    SyncFailed,
    EnrollmentCreated,
    EnrollmentUpdated,
    EventCaptured,
    DataValueWritten,
    AttendanceMarked,
    ConnectionLost,
    ConnectionRestored,
    Custom,
}

@Serializable
enum class EventSource {
    DhisSdk,
    AppUi,
    BackgroundJob,
    AlertEngine,
    System,
}

@Serializable
enum class EventSeverity {
    Info,
    Warning,
    Error,
    Critical,
}
