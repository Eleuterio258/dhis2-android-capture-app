package org.dhis2.mobile.realtime.data

import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.dhis2.mobile.realtime.model.AuthCredentials
import org.dhis2.mobile.realtime.model.ConnectionState
import org.dhis2.mobile.realtime.model.RealtimeEvent
import org.json.JSONObject
import timber.log.Timber
import java.net.URI

class SocketIORealtimeClient(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
) : RealtimeClient {

    private val state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 256)
    private val mutex = Mutex()

    private var socket: Socket? = null
    private var currentCredentials: AuthCredentials? = null

    override val connectionState: StateFlow<ConnectionState> = state.asStateFlow()
    override val incomingEvents: SharedFlow<RealtimeEvent> = events.asSharedFlow()

    override suspend fun connect(credentials: AuthCredentials) = mutex.withLock {
        currentCredentials = credentials
        socket?.disconnect()

        val options = IO.Options.builder()
            .setTransports(arrayOf("websocket", "polling"))
            .setReconnection(true)
            .setReconnectionDelay(2_000)
            .setReconnectionDelayMax(60_000)
            .build()

        state.value = ConnectionState.Connecting
        socket = IO.socket(URI.create(credentials.serverUrl), options).apply {
            on(Socket.EVENT_CONNECT) {
                Timber.tag(TAG).i("Socket.IO connected: $id")
                emit("authenticate", JSONObject().apply { put("token", credentials.token) })
            }
            on("authenticated") {
                state.value = ConnectionState.Connected
                Timber.tag(TAG).i("Realtime authenticated")
            }
            on("authentication_error") { args ->
                val reason = args.firstOrNull()?.toString() ?: "unknown"
                Timber.tag(TAG).w("Auth error: $reason")
                state.value = ConnectionState.Failed(IllegalStateException(reason))
            }
            on(Socket.EVENT_DISCONNECT) { args ->
                val reason = args.firstOrNull()?.toString()
                state.value = ConnectionState.Disconnected(reason)
            }
            on(Socket.EVENT_CONNECT_ERROR) { args ->
                val cause = args.firstOrNull() as? Throwable
                    ?: RuntimeException(args.firstOrNull()?.toString() ?: "connect_error")
                state.value = ConnectionState.Failed(cause)
            }
            on(EVENT_REALTIME) { args ->
                val payload = (args.firstOrNull() as? JSONObject)?.toString() ?: return@on
                runCatching {
                    json.decodeFromString(RealtimeEvent.serializer(), payload)
                }.onSuccess { events.tryEmit(it) }
                    .onFailure { error -> Timber.tag(TAG).w(error, "Bad realtime payload") }
            }
            connect()
        }
    }

    override suspend fun disconnect(reason: String?) = mutex.withLock {
        socket?.disconnect()
        socket?.off()
        socket = null
        state.value = ConnectionState.Disconnected(reason)
    }

    override suspend fun publish(event: RealtimeEvent): Boolean {
        val active = socket ?: return false
        if (!active.connected()) return false
        val payload = JSONObject(json.encodeToString(RealtimeEvent.serializer(), event))
        active.emit(EVENT_REALTIME, payload)
        return true
    }

    companion object {
        private const val TAG = "SocketIORealtime"
        private const val EVENT_REALTIME = "realtime_event"
    }
}
