package org.dhis2.mdm.ui

import android.app.Application
import android.app.admin.DevicePolicyManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dhis2.mdm.MdmCommandHandler
import org.dhis2.mdm.MdmDeviceAdminReceiver
import org.dhis2.mdm.MdmEnrollmentManager
import org.dhis2.mdm.MdmHeartbeatWorker
import org.dhis2.mdm.MdmPreferences
import org.json.JSONObject

class MdmMonitoringViewModel(app: Application) : AndroidViewModel(app) {

    data class State(
        val enrolled: Boolean = false,
        val mdmUrl: String? = null,
        val deviceId: String? = null,
        val dhis2Url: String? = null,
        val syncIntervalMin: Int = 15,
        val kioskEnabled: Boolean = false,
        val deviceAdminEnabled: Boolean = false,
        val lastHeartbeatAt: Long = 0L,
        val lastHeartbeatStatus: String? = null,
        val lastCommandsHandled: Int = 0,
        val batteryPct: Int? = null,
        val batteryCharging: Boolean? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val networkType: String? = null,
        val appVersion: String? = null,
        val busy: Boolean = false,
        val message: String? = null,
        val errorMessage: String? = null
    )

    private val prefs = MdmPreferences(app)
    private val handler = MdmCommandHandler(app, prefs)
    private val enrollment = MdmEnrollmentManager(app, prefs)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var pollJob: Job? = null

    init {
        refresh()
        startPolling()
    }

    fun refresh() {
        viewModelScope.launch {
            val telemetria = withContext(Dispatchers.IO) { handler.collectTelemetry() }
            val dpm = getApplication<Application>().getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val adminEnabled = dpm.isAdminActive(MdmDeviceAdminReceiver.componentName(getApplication()))
            _state.update {
                it.copy(
                    enrolled = prefs.isEnrolled,
                    mdmUrl = prefs.mdmUrl,
                    deviceId = prefs.deviceId,
                    dhis2Url = prefs.dhis2ServerUrl,
                    syncIntervalMin = prefs.syncIntervalMinutes,
                    kioskEnabled = prefs.kioskEnabled,
                    deviceAdminEnabled = adminEnabled,
                    lastHeartbeatAt = prefs.lastHeartbeatAt,
                    lastHeartbeatStatus = prefs.lastHeartbeatStatus,
                    lastCommandsHandled = prefs.lastCommandsHandled,
                    batteryPct = telemetria.optIntOrNull("bateria_pct"),
                    batteryCharging = telemetria.optBoolOrNull("bateria_carregando"),
                    latitude = telemetria.optDoubleOrNull("latitude"),
                    longitude = telemetria.optDoubleOrNull("longitude"),
                    networkType = telemetria.optString("rede_tipo").takeIf { v -> v.isNotBlank() },
                    appVersion = telemetria.optString("versao_app").takeIf { v -> v.isNotBlank() }
                )
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (true) {
                delay(5_000)
                refresh()
            }
        }
    }

    fun forceHeartbeat() {
        MdmHeartbeatWorker.runOnce(getApplication())
        _state.update { it.copy(message = "Heartbeat agendado") }
    }

    fun toggleKiosk() {
        prefs.kioskEnabled = !prefs.kioskEnabled
        _state.update {
            it.copy(
                kioskEnabled = prefs.kioskEnabled,
                message = if (prefs.kioskEnabled) "Kiosk ativado" else "Kiosk desativado"
            )
        }
    }

    fun unenroll() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { enrollment.unenroll() }
            _state.update { it.copy(message = "Dispositivo desenrolado") }
            refresh()
        }
    }

    fun enrollFromQrJson(json: String) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, errorMessage = null) }
            try {
                val payload = JSONObject(json)
                val result = enrollment.enrollFromQrPayload(payload)
                when (result) {
                    is MdmEnrollmentManager.EnrollResult.Success ->
                        _state.update { it.copy(message = "Enrolado com sucesso: ${result.deviceId}") }
                    is MdmEnrollmentManager.EnrollResult.Error ->
                        _state.update { it.copy(errorMessage = result.message) }
                }
            } catch (e: Exception) {
                _state.update { it.copy(errorMessage = "QR inválido: ${e.message}") }
            } finally {
                _state.update { it.copy(busy = false) }
                refresh()
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null, errorMessage = null) }
}

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (has(key) && !isNull(key)) optInt(key) else null
private fun JSONObject.optBoolOrNull(key: String): Boolean? =
    if (has(key) && !isNull(key)) optBoolean(key) else null
private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
