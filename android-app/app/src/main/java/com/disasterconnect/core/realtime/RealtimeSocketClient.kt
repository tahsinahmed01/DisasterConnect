package com.disasterconnect.core.realtime

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.disasterconnect.core.network.NetworkMonitor
import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.data.remote.dto.ReportDto
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.data.security.TokenStore
import io.socket.client.IO
import io.socket.client.Socket
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@Singleton
class RealtimeSocketClient @Inject constructor(
    private val tokenStore: TokenStore,
    private val networkMonitor: NetworkMonitor,
    private val reportRepository: ReportRepository,
    private val serverConfig: ServerConfig,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var isInForeground = false

    @Volatile
    private var startedObserving = false

    fun startObservingLifecycle() {
        if (startedObserving) return
        startedObserving = true

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                isInForeground = true
                connectIfAuthenticated()
            }

            override fun onStop(owner: LifecycleOwner) {
                isInForeground = false
                disconnect()
            }
        })

        scope.launch {
            networkMonitor.isOnline
                .drop(1)
                .collect { online ->
                    if (online && isInForeground) {
                        reconnect()
                    } else if (!online) {
                        _isConnected.value = false
                    }
                }
        }

        scope.launch {
            serverConfig.activeBaseUrl
                .drop(1)
                .collect {
                    if (isInForeground && networkMonitor.isCurrentlyOnline()) {
                        reconnect()
                    }
                }
        }
    }

    fun connectIfAuthenticated() {
        if (!isInForeground || !networkMonitor.isCurrentlyOnline()) return
        if (socket?.connected() == true) return
        scope.launch {
            val token = tokenStore.getAccessToken()
            if (token.isNullOrBlank()) return@launch
            if (!isInForeground || !networkMonitor.isCurrentlyOnline()) return@launch
            if (socket?.connected() == true) return@launch

            reconnectWithToken(token)
        }
    }

    fun reconnect() {
        disconnect()
        connectIfAuthenticated()
    }

    @Synchronized
    private fun reconnectWithToken(token: String) {
        socket?.let { existing ->
            existing.off()
            existing.disconnect()
        }

        val options = IO.Options.builder()
            .setAuth(mapOf("token" to token))
            .setForceNew(true)
            .setReconnection(true)
            .setReconnectionAttempts(Integer.MAX_VALUE)
            .setReconnectionDelay(2_000)
            .setReconnectionDelayMax(30_000)
            .build()

        val baseUrl = serverConfig.getBaseUrl()
            .ifBlank { ServerConfig.DEFAULT_CLOUD_BASE_URL }
            .trimEnd('/')
        val created = runCatching { IO.socket(baseUrl, options) }.getOrNull() ?: return

        created.on(Socket.EVENT_CONNECT) {
            _isConnected.value = true
        }
        created.on(Socket.EVENT_DISCONNECT) {
            _isConnected.value = false
        }
        created.on(Socket.EVENT_CONNECT_ERROR) {
            _isConnected.value = false
        }
        created.on("report:created") { args ->
            handleReportPayload(args)
        }
        created.on("report:status_changed") { args ->
            handleReportPayload(args)
        }

        socket = created
        created.connect()
    }

    @Synchronized
    fun disconnect() {
        socket?.let { current ->
            current.off()
            current.disconnect()
        }
        socket = null
        _isConnected.value = false
    }

    private fun handleReportPayload(args: Array<Any>) {
        val raw = args.firstOrNull()?.toString() ?: return
        scope.launch {
            runCatching {
                val dto = json.decodeFromString<ReportDto>(raw)
                reportRepository.upsertRealtimeReport(dto)
            }
        }
    }
}
