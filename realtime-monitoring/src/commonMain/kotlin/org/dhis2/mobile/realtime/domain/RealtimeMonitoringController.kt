package org.dhis2.mobile.realtime.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.dhis2.mobile.realtime.data.RealtimeClient
import org.dhis2.mobile.realtime.data.RealtimeRepository
import org.dhis2.mobile.realtime.model.AlertRule
import org.dhis2.mobile.realtime.model.MonitoringSnapshot
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert

class RealtimeMonitoringController(
    private val client: RealtimeClient,
    private val bridge: DhisEventBridge,
    private val repository: RealtimeRepository,
    private val alerts: AlertEngine,
    private val metrics: MetricsCollector,
    private val auth: AuthenticationHandler,
    private val onAlertTriggered: (TriggeredAlert) -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {

    val snapshot: StateFlow<MonitoringSnapshot> get() = metrics.state
    val recentEvents: Flow<List<RealtimeEvent>> get() = repository.observeRecentEvents()
    val activeAlerts: Flow<List<TriggeredAlert>> get() = repository.observeAlerts()

    fun start() {
        bridge.start()

        scope.launch {
            val credentials = auth.currentCredentials() ?: return@launch
            client.connect(credentials)
        }

        client.connectionState
            .onEach(metrics::onConnectionState)
            .launchIn(scope)

        bridge.emissions()
            .onEach { event -> handleLocalEvent(event) }
            .launchIn(scope)

        client.incomingEvents
            .onEach { event -> repository.queueEvent(event) }
            .launchIn(scope)
    }

    fun stop() {
        bridge.stop()
        scope.launch { client.disconnect("monitoring_stopped") }
    }

    fun updateAlertRules(rules: List<AlertRule>) {
        alerts.replaceRules(rules)
    }

    private suspend fun handleLocalEvent(event: RealtimeEvent) {
        repository.queueEvent(event)
        metrics.onEvent(event)
        metrics.onPendingChanged(repository.pendingCount())

        val triggered = alerts.evaluate(event)
        if (triggered.isNotEmpty()) {
            triggered.forEach { alert ->
                repository.saveAlert(alert)
                onAlertTriggered(alert)
            }
        }

        val delivered = client.publish(event)
        if (delivered) {
            repository.markDelivered(listOf(event.id))
            metrics.onPendingChanged(repository.pendingCount())
        }
    }
}
