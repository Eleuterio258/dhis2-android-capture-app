package org.dhis2.mobile.realtime.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.dhis2.mobile.realtime.model.AuthCredentials
import org.dhis2.mobile.realtime.model.ConnectionState
import org.dhis2.mobile.realtime.model.RealtimeEvent
import timber.log.Timber
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.pow

class OkHttpRealtimeClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : RealtimeClient {

    private val state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 256)
    private val mutex = Mutex()

    private var socket: WebSocket? = null
    private var heartbeat: Job? = null
    private var reconnectJob: Job? = null
    private var currentCredentials: AuthCredentials? = null

    override val connectionState: StateFlow<ConnectionState> = state.asStateFlow()
    override val incomingEvents: SharedFlow<RealtimeEvent> = events.asSharedFlow()

    override suspend fun connect(credentials: AuthCredentials) = mutex.withLock {
        currentCredentials = credentials
        openSocket(credentials)
    }

    override suspend fun disconnect(reason: String?) = mutex.withLock {
        reconnectJob?.cancel()
        heartbeat?.cancel()
        socket?.close(NORMAL_CLOSE, reason ?: "client_disconnect")
        socket = null
        state.value = ConnectionState.Disconnected(reason)
    }

    override suspend fun publish(event: RealtimeEvent): Boolean {
        val active = socket ?: return false
        val payload = json.encodeToString(RealtimeEvent.serializer(), event)
        return active.send(payload)
    }

    private fun openSocket(credentials: AuthCredentials) {
        state.value = ConnectionState.Connecting
        val request = Request.Builder()
            .url(credentials.serverUrl.toWebSocketUrl())
            .header("Authorization", "Bearer ${credentials.token}")
            .header("X-DHIS2-User", credentials.userUid)
            .build()

        socket = httpClient.newWebSocket(request, SocketListener())
    }

    private fun scheduleReconnect(attempt: Int) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            val backoffSeconds = min(MAX_BACKOFF_SECONDS, 2.0.pow(attempt.coerceAtMost(8)).toLong())
            state.value = ConnectionState.Reconnecting(attempt)
            delay(TimeUnit.SECONDS.toMillis(backoffSeconds))
            currentCredentials?.let { openSocket(it) }
        }
    }

    private fun startHeartbeat() {
        heartbeat?.cancel()
        heartbeat = scope.launch {
            while (true) {
                delay(HEARTBEAT_INTERVAL_MS)
                socket?.send("""{"type":"ping"}""")
            }
        }
    }

    private inner class SocketListener : WebSocketListener() {
        private var attempt = 0

        override fun onOpen(webSocket: WebSocket, response: Response) {
            attempt = 0
            state.value = ConnectionState.Connected
            startHeartbeat()
            Timber.tag(TAG).i("Realtime connected")
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching {
                json.decodeFromString(RealtimeEvent.serializer(), text)
            }.onSuccess { event ->
                events.tryEmit(event)
            }.onFailure { error ->
                Timber.tag(TAG).w(error, "Failed to parse realtime message")
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Timber.tag(TAG).w(t, "Realtime socket failure")
            state.value = ConnectionState.Failed(t)
            heartbeat?.cancel()
            scheduleReconnect(++attempt)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            heartbeat?.cancel()
            if (code != NORMAL_CLOSE) {
                scheduleReconnect(++attempt)
            } else {
                state.value = ConnectionState.Disconnected(reason)
            }
        }
    }

    private fun String.toWebSocketUrl(): String =
        replace("http://", "ws://").replace("https://", "wss://").trimEnd('/') + "/realtime"

    companion object {
        private const val TAG = "RealtimeClient"
        private const val HEARTBEAT_INTERVAL_MS = 25_000L
        private const val MAX_BACKOFF_SECONDS = 60L
        private const val NORMAL_CLOSE = 1000

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }
}
