package org.dhis2.mobile.realtime.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.dhis2.mobile.realtime.di.RealtimeServerConfig
import org.dhis2.mobile.realtime.di.TokenProvider
import org.dhis2.mobile.realtime.model.AuthCredentials
import org.hisp.dhis.android.core.D2
import org.json.JSONObject
import timber.log.Timber
import java.util.concurrent.TimeUnit

class DhisAuthenticationHandler(
    private val d2: D2,
    private val config: RealtimeServerConfig,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) : AuthenticationHandler {

    @Volatile
    private var cached: AuthCredentials? = null

    override suspend fun currentCredentials(): AuthCredentials? {
        val now = clock()
        cached?.takeIf { !it.isExpired(now) }?.let { return it }
        return refresh()
    }

    override suspend fun refresh(): AuthCredentials? = withContext(Dispatchers.IO) {
        val userUid = d2.userModule().user().blockingGet()?.uid() ?: return@withContext null
        val token = when (val provider = config.tokenProvider) {
            TokenProvider.None -> null
            is TokenProvider.Static -> provider.token
            is TokenProvider.Credentials -> fetchToken(provider)
        } ?: return@withContext null

        AuthCredentials(
            token = token,
            serverUrl = config.baseUrl,
            userUid = userUid,
            expiresAtMillis = null,
        ).also { cached = it }
    }

    override suspend fun invalidate() {
        cached = null
    }

    private fun fetchToken(credentials: TokenProvider.Credentials): String? {
        val body = JSONObject().apply {
            put("email", credentials.email)
            put("password", credentials.password)
            credentials.deviceId?.let { put("device_id", it) }
        }.toString().toRequestBody(JSON_MEDIA)

        return runCatching {
            val request = Request.Builder()
                .url("${config.baseUrl.trimEnd('/')}${config.loginPath}")
                .post(body)
                .build()
            httpClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return null
                JSONObject(res.body?.string().orEmpty())
                    .optString("token")
                    .takeIf { it.isNotBlank() }
            }
        }.getOrElse { error ->
            Timber.tag(TAG).w(error, "Failed to fetch realtime token")
            null
        }
    }

    companion object {
        private const val TAG = "RealtimeAuth"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
