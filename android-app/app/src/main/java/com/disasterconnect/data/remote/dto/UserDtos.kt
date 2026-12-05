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
