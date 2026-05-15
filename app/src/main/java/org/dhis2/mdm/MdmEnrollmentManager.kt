package org.dhis2.mdm

import android.content.Context
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Encapsula o enrollment do dispositivo no servidor MDM (sistema-presenca-backend).
 *
 * Fluxo típico:
 *   1. Admin gera dispositivo no painel → retorna { mdm_url, enrollment_token }
 *   2. App lê QR ou config injetada → chama `enrollFromQrPayload(json)`
 *   3. Manager faz POST /api/mdm/enroll → guarda access_token + agenda worker
 */
class MdmEnrollmentManager(
    private val context: Context,
    private val prefs: MdmPreferences = MdmPreferences(context)
) {

    /**
     * Aceita o payload do QR no formato:
     * { "mdm_url": "https://meu-backend", "enrollment_token": "abc..." }
     */
    suspend fun enrollFromQrPayload(qr: JSONObject): EnrollResult = withContext(Dispatchers.IO) {
        val mdmUrl = qr.optString("mdm_url").takeIf { it.isNotBlank() }
            ?: return@withContext EnrollResult.Error("mdm_url ausente no QR")
        val enrollmentToken = qr.optString("enrollment_token").takeIf { it.isNotBlank() }
            ?: return@withContext EnrollResult.Error("enrollment_token ausente no QR")

        prefs.mdmUrl = mdmUrl
        prefs.enrollmentToken = enrollmentToken
        val api = MdmApiClient(prefs)

        val payload = JSONObject().apply {
            put("enrollment_token", enrollmentToken)
            put("device_id", deviceIdentifier())
            put("modelo", Build.MODEL)
            put("fabricante", Build.MANUFACTURER)
            put("android_version", Build.VERSION.RELEASE)
            put("app_version", appVersion())
            put("nome_dispositivo", "${Build.MANUFACTURER} ${Build.MODEL}")
        }

        try {
            val resp = api.enroll(payload)
            val accessToken = resp.optString("access_token").takeIf { it.isNotBlank() }
                ?: return@withContext EnrollResult.Error("Servidor não retornou access_token")
            prefs.accessToken = accessToken
            val dispositivo = resp.optJSONObject("dispositivo")
            prefs.deviceId = dispositivo?.optString("device_id") ?: payload.getString("device_id")

            resp.optJSONObject("politica")?.let { politica ->
                politica.optString("dhis2_url").takeIf { it.isNotBlank() }?.let { prefs.dhis2ServerUrl = it }
                if (politica.has("sync_interval_min")) prefs.syncIntervalMinutes = politica.getInt("sync_interval_min")
                if (politica.has("kiosk_default")) prefs.kioskEnabled = politica.getInt("kiosk_default") == 1
            }

            // Agenda o heartbeat periódico
            MdmHeartbeatWorker.schedule(context, prefs.syncIntervalMinutes.toLong())
            EnrollResult.Success(prefs.deviceId ?: "", accessToken)
        } catch (e: MdmHttpException) {
            EnrollResult.Error("HTTP ${e.code}: ${e.body}")
        } catch (e: Exception) {
            EnrollResult.Error(e.message ?: e.javaClass.simpleName)
        }
    }

    fun unenroll() {
        MdmHeartbeatWorker.cancel(context)
        prefs.clearEnrollment()
    }

    @Suppress("HardwareIds")
    private fun deviceIdentifier(): String {
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "DHIS2-${System.currentTimeMillis()}"
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
    } catch (_: Exception) { "unknown" }

    sealed class EnrollResult {
        data class Success(val deviceId: String, val accessToken: String) : EnrollResult()
        data class Error(val message: String) : EnrollResult()
    }
}
