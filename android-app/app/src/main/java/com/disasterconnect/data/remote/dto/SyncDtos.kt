package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SyncReportItemRequestDto(
    @SerialName("client_uuid")
    val clientUuid: String,
    val category: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    @SerialName("created_at_client")
    val createdAtClient: String? = null
)

@Serializable
data class SyncReportsRequestDto(
    val reports: List<SyncReportItemRequestDto>
)

@Serializable
data class SyncReportItemResultDto(
    @SerialName("client_uuid")
    val clientUuid: String? = null,
    val status: String,
    @SerialName("server_id")
    val serverId: String? = null,
    val reason: String? = null
)

@Serializable
data class SyncReportsResponseDto(
    val results: List<SyncReportItemResultDto>
)
