package com.disasterconnect.core.offline

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.disasterconnect.data.repository.ReportRepository
import com.disasterconnect.domain.model.ReportCategory
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class OfflineSosPayload(
    @SerialName("client_uuid")
    val clientUuid: String,
    val category: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("created_at")
    val createdAt: String
)

@Singleton
class NearbySosManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reportRepository: ReportRepository,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isBroadcasting = MutableStateFlow(false)
    val isBroadcasting: StateFlow<Boolean> = _isBroadcasting.asStateFlow()

    private val _broadcastStatus = MutableStateFlow<String?>(null)
    val broadcastStatus: StateFlow<String?> = _broadcastStatus.asStateFlow()

    private val _peersDeliveredCount = MutableStateFlow(0)
    val peersDeliveredCount: StateFlow<Int> = _peersDeliveredCount.asStateFlow()

    private val _isRadarActive = MutableStateFlow(false)
    val isRadarActive: StateFlow<Boolean> = _isRadarActive.asStateFlow()

    private val _radarStatus = MutableStateFlow<String?>(null)
    val radarStatus: StateFlow<String?> = _radarStatus.asStateFlow()

    private val _receivedSosCount = MutableStateFlow(0)
    val receivedSosCount: StateFlow<Int> = _receivedSosCount.asStateFlow()

    @Volatile
    private var activeBroadcastPayload: OfflineSosPayload? = null

    private val connectionsClient by lazy { Nearby.getConnectionsClient(context) }

    fun hasRequiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
        return requiredPermissions(sdkInt).all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun startSosBroadcast(payload: OfflineSosPayload) {
        if (!hasRequiredPermissions()) {
            _isBroadcasting.value = false
            _broadcastStatus.value = "Bluetooth / Nearby permission is required to broadcast SOS."
            return
        }

        stopSosBroadcast()
        activeBroadcastPayload = payload
        _peersDeliveredCount.value = 0
        _broadcastStatus.value = "Starting nearby SOS broadcast..."

        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .build()

        val advertiserName = "SOS-${payload.clientUuid.take(8)}"
        try {
            connectionsClient
                .startAdvertising(advertiserName, SERVICE_ID, citizenConnectionCallback, options)
                .addOnSuccessListener {
                    _isBroadcasting.value = true
                    _broadcastStatus.value = "Broadcasting offline SOS to nearby responders..."
                }
                .addOnFailureListener { err ->
                    _isBroadcasting.value = false
                    _broadcastStatus.value = err.message ?: "Could not start nearby SOS broadcast."
                }
        } catch (se: SecurityException) {
            _isBroadcasting.value = false
            _broadcastStatus.value = se.message ?: "Missing Nearby permissions."
        }
    }

    fun stopSosBroadcast() {
        runCatching { connectionsClient.stopAdvertising() }
        runCatching { connectionsClient.stopAllEndpoints() }
        activeBroadcastPayload = null
        _isBroadcasting.value = false
        _broadcastStatus.value = null
    }

    fun startVolunteerRadar() {
        if (!hasRequiredPermissions()) {
            _isRadarActive.value = false
            _radarStatus.value = "Bluetooth / Nearby permission is required for Offline SOS Radar."
            return
        }

        stopVolunteerRadar()
        _radarStatus.value = "Scanning for nearby offline SOS broadcasts..."

        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_CLUSTER)
            .build()

        try {
            connectionsClient
                .startDiscovery(SERVICE_ID, volunteerDiscoveryCallback, options)
                .addOnSuccessListener {
                    _isRadarActive.value = true
                    _radarStatus.value = "Radar active: listening for nearby offline citizen SOS..."
                }
                .addOnFailureListener { err ->
                    _isRadarActive.value = false
                    _radarStatus.value = err.message ?: "Could not start Offline SOS Radar."
                }
        } catch (se: SecurityException) {
            _isRadarActive.value = false
            _radarStatus.value = se.message ?: "Missing Nearby permissions."
        }
    }

    fun stopVolunteerRadar() {
        runCatching { connectionsClient.stopDiscovery() }
        runCatching { connectionsClient.stopAllEndpoints() }
        _isRadarActive.value = false
        _radarStatus.value = null
    }

    private val citizenConnectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            try {
                connectionsClient.acceptConnection(endpointId, noopPayloadCallback)
            } catch (_: SecurityException) {
                _broadcastStatus.value = "Missing Nearby permission to accept peer connection."
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                val payload = activeBroadcastPayload ?: return
                val bytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
                connectionsClient.sendPayload(endpointId, Payload.fromBytes(bytes))
                    .addOnSuccessListener {
                        _peersDeliveredCount.value += 1
                        _broadcastStatus.value =
                            "Offline SOS delivered to ${_peersDeliveredCount.value} nearby peer(s)."
                    }
            }
        }

        override fun onDisconnected(endpointId: String) = Unit
    }

    private val volunteerDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            try {
                connectionsClient.requestConnection("DisasterConnect-Responder", endpointId, volunteerConnectionCallback)
            } catch (_: SecurityException) {
                _radarStatus.value = "Missing Nearby permissions to connect to citizen SOS."
            }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    private val volunteerConnectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            try {
                connectionsClient.acceptConnection(endpointId, volunteerPayloadCallback)
            } catch (_: SecurityException) {
                _radarStatus.value = "Missing Nearby permissions."
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) = Unit

        override fun onDisconnected(endpointId: String) = Unit
    }

    private val volunteerPayloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            val rawJson = bytes.toString(Charsets.UTF_8)
            scope.launch {
                runCatching {
                    val sos = json.decodeFromString<OfflineSosPayload>(rawJson)
                    val inserted = reportRepository.ingestOfflineP2pReport(
                        clientUuid = sos.clientUuid,
                        category = ReportCategory.fromApi(sos.category),
                        description = sos.description,
                        latitude = sos.latitude,
                        longitude = sos.longitude,
                        createdAt = sos.createdAt
                    )
                    if (inserted) {
                        _receivedSosCount.value += 1
                    }
                    _radarStatus.value =
                        "Received SOS (${ReportCategory.fromApi(sos.category).label}) — saved locally & queued for sync."
                }.onFailure { err ->
                    _radarStatus.value = "Failed to decode nearby SOS: ${err.message}"
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    private val noopPayloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) = Unit
        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) = Unit
    }

    companion object {
        const val SERVICE_ID = "com.disasterconnect.offline_sos"

        fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> = when {
            sdkInt >= Build.VERSION_CODES.TIRAMISU -> listOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.NEARBY_WIFI_DEVICES,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            sdkInt >= Build.VERSION_CODES.S -> listOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
            else -> listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
