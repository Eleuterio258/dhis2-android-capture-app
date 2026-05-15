package org.dhis2.mobile.realtime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.dhis2.mobile.realtime.model.MonitoringSnapshot
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.dhis2.mobile.realtime.model.TriggeredAlert

@Composable
fun RealtimeMonitoringScreen(viewModel: RealtimeMonitoringViewModel) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val events by viewModel.recentEvents.collectAsStateWithLifecycle()
    val alerts by viewModel.activeAlerts.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SnapshotPanel(snapshot)
            AlertsPanel(alerts)
            EventsPanel(events)
        }
    }
}

@Composable
private fun SnapshotPanel(snapshot: MonitoringSnapshot) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Status", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Conexão", fontWeight = FontWeight.SemiBold)
                Text(snapshot.connectionState)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Eventos/min", fontWeight = FontWeight.SemiBold)
                Text("%.1f".format(snapshot.eventsPerMinute))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Taxa sucesso sync", fontWeight = FontWeight.SemiBold)
                Text("%.1f%%".format(snapshot.syncSuccessRate * 100))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Latência média", fontWeight = FontWeight.SemiBold)
                Text("%.0f ms".format(snapshot.avgSyncLatencyMs))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Pendentes", fontWeight = FontWeight.SemiBold)
                Text(snapshot.pendingEvents.toString())
            }
        }
    }
}

@Composable
private fun AlertsPanel(alerts: List<TriggeredAlert>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Alertas ativos (${alerts.size})", style = MaterialTheme.typography.titleMedium)
            if (alerts.isEmpty()) {
                Text("Nenhum alerta no momento.", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(alerts) { alert ->
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Text(alert.rule.name, fontWeight = FontWeight.SemiBold)
                            Text(alert.rule.description, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun EventsPanel(events: List<RealtimeEvent>) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Eventos recentes", style = MaterialTheme.typography.titleMedium)
            if (events.isEmpty()) {
                Text("Aguardando atividade.", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(events.take(50)) { event ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(event.type.name, fontWeight = FontWeight.SemiBold)
                            Text(event.severity.name, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
