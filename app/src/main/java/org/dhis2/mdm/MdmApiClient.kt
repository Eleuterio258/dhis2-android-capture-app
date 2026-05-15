package org.dhis2.mdm

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Cliente HTTP simples para os endpoints /api/mdm/* do backend sistema-presenca-backend.
 * Usa OkHttp (já dependência do projeto) — sem Retrofit para não acoplar a novos módulos.
 */
class MdmApiClient(private val prefs: MdmPreferences) {

    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun baseUrl(): String =
        prefs.mdmUrl?.trimEnd('/')
            ?: throw IllegalStateException("MDM URL não configurada — execute enrollment primeiro")

    /**
     * Faz POST /api/mdm/enroll.
     * Retorna o JSONObject de resposta (contém access_token, dispositivo, politica).
     */
    fun enroll(payload: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("${baseUrl()}/api/mdm/enroll")
            .post(payload.toString().toRequestBody(JSON))
            .build()
        return execute(req)
    }

    /**
     * Envia heartbeat com telemetria. Retorna { comandos: [...] }.
     */
    fun heartbeat(telemetry: JSONObject): JSONObject {
        val req = Request.Builder()
            .url("${baseUrl()}/api/mdm/heartbeat")
            .header("Authorization", "Bearer ${requireToken()}")
            .post(telemetry.toString().toRequestBody(JSON))
            .build()
        return execute(req)
    }

    /**
     * Confirma execução de um comando. sucesso=false marca como failed.
     */
    fun ackComando(commandId: Long, sucesso: Boolean, erro: String? = null, resultado: JSONObject? = null) {
        val body = JSONObject().apply {
            put("sucesso", sucesso)
            if (erro != null) put("erro", erro)
            if (resultado != null) put("resultado", resultado)
        }
        val req = Request.Builder()
            .url("${baseUrl()}/api/mdm/comandos/$commandId/ack")
            .header("Authorization", "Bearer ${requireToken()}")
            .post(body.toString().toRequestBody(JSON))
            .build()
        execute(req)
    }

    private fun execute(req: Request): JSONObject {
        http.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw MdmHttpException(resp.code, raw)
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun requireToken(): String =
        prefs.accessToken ?: throw IllegalStateException("Access token MDM ausente — dispositivo não enrolado")

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

class MdmHttpException(val code: Int, val body: String) :
    RuntimeException("HTTP $code: $body")
