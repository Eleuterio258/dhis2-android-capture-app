package org.dhis2.mdm

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Worker periódico que envia telemetria para /api/mdm/heartbeat e processa
 * comandos pendentes retornados pela resposta.
 *
 * Mínimo do WorkManager para periodicidade é 15 minutos. Para entrega mais
 * rápida em modo kiosk, uma Foreground Service dedicada pode ser somada.
 */
class MdmHeartbeatWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val prefs = MdmPreferences(applicationContext)
        if (!prefs.isEnrolled) {
            Log.d(TAG, "Dispositivo não enrolado — pulando heartbeat")
            return@withContext Result.success()
        }
        val api = MdmApiClient(prefs)
        val handler = MdmCommandHandler(applicationContext, prefs)
        try {
            val telemetria = handler.collectTelemetry()
            val resp = api.heartbeat(telemetria)
            val comandos = resp.optJSONArray("comandos")
            var executados = 0
            if (comandos != null) {
                for (i in 0 until comandos.length()) {
                    val cmd = comandos.getJSONObject(i)
                    val id = cmd.getLong("id")
                    val tipo = cmd.getString("tipo")
                    val payload = cmd.optJSONObject("payload")
                    Log.i(TAG, "Executando comando #$id tipo=$tipo")
                    val r = handler.execute(tipo, payload)
                    try {
                        api.ackComando(id, r.success, r.erro, r.resultado)
                    } catch (e: Exception) {
                        Log.w(TAG, "Falha ao enviar ack do comando $id", e)
                    }
                    executados++
                }
            }
            prefs.lastHeartbeatAt = System.currentTimeMillis()
            prefs.lastHeartbeatStatus = "OK"
            prefs.lastCommandsHandled = executados
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Heartbeat falhou — será reagendado", e)
            prefs.lastHeartbeatAt = System.currentTimeMillis()
            prefs.lastHeartbeatStatus = "ERRO: ${e.message ?: e.javaClass.simpleName}"
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "MdmHeartbeatWorker"
        const val WORK_NAME = "mdm_heartbeat"

        fun schedule(context: Context, intervalMinutes: Long = 15) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<MdmHeartbeatWorker>(
                intervalMinutes.coerceAtLeast(15), TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        /** Dispara um heartbeat único (ex.: botão "Sincronizar agora" da UI). */
        fun runOnce(context: Context) {
            val req = OneTimeWorkRequestBuilder<MdmHeartbeatWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("${WORK_NAME}_once", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
