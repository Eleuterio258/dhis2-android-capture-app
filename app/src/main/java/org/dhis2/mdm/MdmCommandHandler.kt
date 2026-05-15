package org.dhis2.mdm

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.util.Log
import org.json.JSONObject

/**
 * Executa os comandos recebidos via /heartbeat. Cada handler é "best effort":
 * em caso de falta de permissão / device admin não habilitado, retorna o
 * motivo no Result.failure para o backend marcar o comando como failed.
 */
class MdmCommandHandler(
    private val context: Context,
    private val prefs: MdmPreferences
) {

    data class Result(val success: Boolean, val erro: String? = null, val resultado: JSONObject? = null) {
        companion object {
            fun ok(resultado: JSONObject? = null) = Result(true, null, resultado)
            fun failure(motivo: String) = Result(false, motivo, null)
        }
    }

    fun execute(tipo: String, payload: JSONObject?): Result = try {
        when (tipo) {
            "LOCK"         -> lockDevice()
            "UNLOCK"       -> unlock()  // marca estado; o usuário ainda precisa digitar PIN
            "WIPE"         -> wipeData()
            "KIOSK_ON"     -> setKiosk(true)
            "KIOSK_OFF"    -> setKiosk(false)
            "SYNC"         -> forceSync()
            "LOCATE"       -> locate()
            "PING"         -> Result.ok(JSONObject().put("pong", System.currentTimeMillis()))
            "REBOOT"       -> reboot()
            "UPDATE_CONFIG"-> updateConfig(payload)
            else           -> Result.failure("Tipo de comando desconhecido: $tipo")
        }
    } catch (e: SecurityException) {
        Log.e(TAG, "Permissão negada para $tipo", e)
        Result.failure("Permissão negada: ${e.message}")
    } catch (e: Exception) {
        Log.e(TAG, "Erro ao executar $tipo", e)
        Result.failure(e.message ?: e.javaClass.simpleName)
    }

    // ──────────────────────────────────────────────────────────────────
    private fun dpm(): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private fun adminEnabled(): Boolean =
        dpm().isAdminActive(MdmDeviceAdminReceiver.componentName(context))

    private fun lockDevice(): Result {
        if (!adminEnabled()) return Result.failure("Device admin não habilitado")
        dpm().lockNow()
        return Result.ok()
    }

    private fun unlock(): Result {
        // Sem Device Owner pleno, não é possível desbloquear remotamente —
        // apenas marcamos o estado para que o backend saiba.
        return Result.ok(JSONObject().put("nota", "Desbloqueio requer ação do usuário"))
    }

    private fun wipeData(): Result {
        if (!adminEnabled()) return Result.failure("Device admin não habilitado")
        // WIPE_EXTERNAL_STORAGE limpa o cartão SD; sem o flag só apaga dados do app
        dpm().wipeData(DevicePolicyManager.WIPE_EXTERNAL_STORAGE)
        return Result.ok()
    }

    private fun setKiosk(enabled: Boolean): Result {
        prefs.kioskEnabled = enabled
        // O modo kiosk real (startLockTask) é ativado pela Activity quando
        // detecta este flag. Sem Device Owner o app pedirá confirmação do usuário.
        return Result.ok(JSONObject().put("kiosk_enabled", enabled))
    }

    private fun forceSync(): Result {
        // Dispara um broadcast interno que outras camadas (ex. SyncService DHIS2)
        // podem ouvir. Implementação dedicada fica no consumidor.
        val intent = android.content.Intent("org.dhis2.mdm.FORCE_SYNC").apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent)
        return Result.ok()
    }

    private fun locate(): Result {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (p in providers) {
            try {
                val loc = lm.getLastKnownLocation(p) ?: continue
                if (best == null || loc.accuracy < best.accuracy) best = loc
            } catch (_: SecurityException) { /* sem permissão para esse provider */ }
        }
        if (best == null) return Result.failure("Localização indisponível")
        val payload = JSONObject()
            .put("latitude", best.latitude)
            .put("longitude", best.longitude)
            .put("precisao_m", best.accuracy)
            .put("timestamp", best.time)
        return Result.ok(payload)
    }

    private fun reboot(): Result {
        if (!adminEnabled()) return Result.failure("Device admin não habilitado")
        return try {
            // Reboot só funciona se o app for Device Owner (DPC)
            dpm().reboot(MdmDeviceAdminReceiver.componentName(context))
            Result.ok()
        } catch (e: SecurityException) {
            Result.failure("REBOOT requer Device Owner")
        }
    }

    private fun updateConfig(payload: JSONObject?): Result {
        if (payload == null) return Result.failure("payload ausente")
        payload.optString("dhis2_url").takeIf { it.isNotBlank() }?.let { prefs.dhis2ServerUrl = it }
        if (payload.has("sync_interval_min")) prefs.syncIntervalMinutes = payload.getInt("sync_interval_min")
        if (payload.has("kiosk")) prefs.kioskEnabled = payload.getBoolean("kiosk")
        return Result.ok()
    }

    // ──────────────────────────────────────────────────────────────────
    /** Telemetria a ser enviada no /heartbeat. */
    fun collectTelemetry(): JSONObject {
        val out = JSONObject()
        val battery = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        if (battery != null) {
            val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) out.put("bateria_pct", (level * 100) / scale)
            val plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            out.put("bateria_carregando", plugged != 0)
        }
        val locResult = locate()
        if (locResult.success && locResult.resultado != null) {
            out.put("latitude", locResult.resultado.optDouble("latitude"))
            out.put("longitude", locResult.resultado.optDouble("longitude"))
            out.put("precisao_m", locResult.resultado.optDouble("precisao_m"))
        }
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val active = cm.activeNetworkInfo
        if (active != null) {
            out.put("rede_tipo", active.typeName)
            if (!active.extraInfo.isNullOrBlank()) out.put("rede_operadora", active.extraInfo)
        }
        try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            out.put("versao_app", pi.versionName)
        } catch (_: Exception) { /* ignorar */ }
        return out
    }

    companion object {
        private const val TAG = "MdmCommandHandler"
    }
}
