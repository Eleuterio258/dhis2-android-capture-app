package org.dhis2.mdm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MdmMonitoringScreen(
    viewModel: MdmMonitoringViewModel,
    onBack: () -> Unit,
    onScanQr: () -> Unit,
    onRequestDeviceAdmin: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message, state.errorMessage) {
        val msg = state.errorMessage ?: state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(msg)
        viewModel.consumeMessage()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Monitoramento MDM") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Atualizar")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EnrollmentCard(state, onScanQr = onScanQr, onUnenroll = { viewModel.unenroll() })
            if (state.enrolled) {
                DeviceAdminCard(state, onRequest = onRequestDeviceAdmin)
                TelemetryCard(state)
                KioskCard(state, onToggle = { viewModel.toggleKiosk() })
                HeartbeatCard(state, onForce = { viewModel.forceHeartbeat() })
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EnrollmentCard(
    state: MdmMonitoringViewModel.State,
    onScanQr: () -> Unit,
    onUnenroll: () -> Unit
) {
    SectionCard(title = "Enrollment", accent = if (state.enrolled) Color(0xFF22C55E) else Color(0xFFEF4444)) {
        StatusRow("Status", if (state.enrolled) "Enrolado" else "Não enrolado")
        if (state.enrolled) {
            StatusRow("Device ID", state.deviceId ?: "—")
            StatusRow("Servidor MDM", state.mdmUrl ?: "—")
            state.dhis2Url?.let { StatusRow("DHIS2 (política)", it) }
            StatusRow("Intervalo de sync", "${state.syncIntervalMin} min")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onUnenroll,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB91C1C))
            ) { Text("Desenrolar dispositivo") }
        } else {
            Spacer(Modifier.height(8.dp))
            Text(
                "Escaneie o QR de enrollment gerado no painel admin para registrar este dispositivo.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onScanQr, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.height(0.dp))
                Text("  Escanear QR de enrollment")
            }
        }
    }
}

@Composable
private fun DeviceAdminCard(state: MdmMonitoringViewModel.State, onRequest: () -> Unit) {
    SectionCard(
        title = "Device Admin",
        accent = if (state.deviceAdminEnabled) Color(0xFF22C55E) else Color(0xFFF59E0B)
    ) {
        StatusRow("Habilitado", if (state.deviceAdminEnabled) "Sim" else "Não")
        if (!state.deviceAdminEnabled) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Sem Device Admin habilitado, os comandos LOCK, WIPE e REBOOT não podem ser executados.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRequest, modifier = Modifier.fillMaxWidth()) {
                Text("Solicitar ativação")
            }
        }
    }
}

@Composable
private fun TelemetryCard(state: MdmMonitoringViewModel.State) {
    SectionCard(title = "Telemetria atual", accent = Color(0xFF3B82F6)) {
        StatusRow("Bateria", state.batteryPct?.let { "$it%" + if (state.batteryCharging == true) " (carregando)" else "" } ?: "—")
        StatusRow(
            "Localização",
            if (state.latitude != null && state.longitude != null)
                "%.5f, %.5f".format(state.latitude, state.longitude)
            else "—"
        )
        StatusRow("Rede", state.networkType ?: "—")
        StatusRow("Versão do app", state.appVersion ?: "—")
    }
}

@Composable
private fun KioskCard(state: MdmMonitoringViewModel.State, onToggle: () -> Unit) {
    SectionCard(
        title = "Modo Kiosk",
        accent = if (state.kioskEnabled) Color(0xFFF59E0B) else Color(0xFF94A3B8)
    ) {
        StatusRow("Estado", if (state.kioskEnabled) "Ativo" else "Desativado")
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.kioskEnabled) "Desativar kiosk" else "Ativar kiosk")
        }
    }
}

@Composable
private fun HeartbeatCard(state: MdmMonitoringViewModel.State, onForce: () -> Unit) {
    SectionCard(title = "Heartbeat", accent = Color(0xFF06B6D4)) {
        StatusRow(
            "Último envio",
            if (state.lastHeartbeatAt > 0)
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(state.lastHeartbeatAt))
            else "—"
        )
        StatusRow("Resultado", state.lastHeartbeatStatus ?: "—")
        StatusRow("Comandos processados", state.lastCommandsHandled.toString())
        Spacer(Modifier.height(8.dp))
        Button(onClick = onForce, modifier = Modifier.fillMaxWidth()) {
            Text("Enviar heartbeat agora")
        }
    }
}

// ─────────────────────────────────────────────────────────────────────
@Composable
private fun SectionCard(
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(
                    Modifier
                        .height(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            content()
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
