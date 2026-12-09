package com.disasterconnect.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val name: String,
    val email: String,
    val phone: String? = null,
    val role: String,
    @SerialName("is_approved")
    val isApproved: Boolean,
    @SerialName("created_at")
    val createdAt: String
)

@Serializable
data class UpdateMeRequestDto(
    val name: String,
    val phone: String?
)

@Serializable
data class DeviceTokenRequestDto(
    @SerialName("fcm_token")
    val fcmToken: String,
    val platform: String = "android",
    @SerialName("device_id")
    val deviceId: String? = null
)

@Serializable
data class DeviceTokenResponseDto(
    val id: String,
    @SerialName("user_id")
    val userId: String,
    @SerialName("fcm_token")
    val fcmToken: String,
    val platform: String,
    @SerialName("device_id")
    val deviceId: String? = null,
    @SerialName("updated_at")
    val updatedAt: String
)
