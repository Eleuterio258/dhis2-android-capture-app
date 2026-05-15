package org.dhis2.mobile.realtime.domain

import io.reactivex.disposables.CompositeDisposable
import io.reactivex.schedulers.Schedulers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.dhis2.mobile.realtime.model.EventSeverity
import org.dhis2.mobile.realtime.model.EventSource
import org.dhis2.mobile.realtime.model.EventType
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.hisp.dhis.android.core.D2
import timber.log.Timber

class AndroidDhisEventBridge(
    private val d2: D2,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { java.util.UUID.randomUUID().toString() },
) : DhisEventBridge {

    private val disposables = CompositeDisposable()
    private val stream = MutableSharedFlow<RealtimeEvent>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override fun start() {
        if (disposables.size() > 0) return
        observeTrackedEntities()
        observeEnrollments()
        observeEvents()
    }

    override fun stop() {
        disposables.clear()
    }

    override fun emissions(): Flow<RealtimeEvent> = stream.asSharedFlow()

    private fun observeTrackedEntities() {
        disposables.add(
            d2.trackedEntityModule().trackedEntityInstances().get()
                .subscribeOn(Schedulers.io())
                .subscribe(
                    { entities ->
                        entities.forEach { entity ->
                            stream.tryEmit(
                                RealtimeEvent(
                                    id = idGenerator(),
                                    type = EventType.AttendanceMarked,
                                    source = EventSource.DhisSdk,
                                    occurredAt = clock(),
                                    orgUnitUid = entity.organisationUnit(),
                                    programUid = null,
                                    trackedEntityUid = entity.uid(),
                                    severity = EventSeverity.Info,
                                ),
                            )
                        }
                    },
                    { error -> Timber.tag(TAG).w(error, "Tracked entity observation failed") },
                ),
        )
    }

    private fun observeEnrollments() {
        disposables.add(
            d2.enrollmentModule().enrollments().get()
                .subscribeOn(Schedulers.io())
                .subscribe(
                    { enrollments ->
                        enrollments.forEach { enrollment ->
                            stream.tryEmit(
                                RealtimeEvent(
                                    id = idGenerator(),
                                    type = EventType.EnrollmentCreated,
                                    source = EventSource.DhisSdk,
                                    occurredAt = clock(),
                                    orgUnitUid = enrollment.organisationUnit(),
                                    programUid = enrollment.program(),
                                    trackedEntityUid = enrollment.trackedEntityInstance(),
                                ),
                            )
                        }
                    },
                    { error -> Timber.tag(TAG).w(error, "Enrollment observation failed") },
                ),
        )
    }

    private fun observeEvents() {
        disposables.add(
            d2.eventModule().events().get()
                .subscribeOn(Schedulers.io())
                .subscribe(
                    { events ->
                        events.forEach { event ->
                            stream.tryEmit(
                                RealtimeEvent(
                                    id = idGenerator(),
                                    type = EventType.EventCaptured,
                                    source = EventSource.DhisSdk,
                                    occurredAt = clock(),
                                    orgUnitUid = event.organisationUnit(),
                                    programUid = event.program(),
                                    trackedEntityUid = null,
                                    payload = mapOf(
                                        "eventUid" to (event.uid() ?: ""),
                                        "status" to (event.status()?.name ?: "UNKNOWN"),
                                    ),
                                ),
                            )
                        }
                    },
                    { error -> Timber.tag(TAG).w(error, "Event observation failed") },
                ),
        )
    }

    companion object {
        private const val TAG = "DhisEventBridge"
    }
}
