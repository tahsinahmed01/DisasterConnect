package com.disasterconnect.domain

import com.disasterconnect.domain.model.AdminStats
import com.disasterconnect.domain.model.User

interface AuthGateway {
    suspend fun login(email: String, password: String): Result<User>
}

interface AdminStatsDataSource {
    suspend fun fetchAdminStats(): Result<AdminStats>
}

interface ServerEndpointConfig {
    val isEmulator: Boolean
    fun getBaseUrl(): String
    fun getCustomBaseUrl(): String?
    fun setCustomBaseUrl(rawUrl: String): Result<String>
    fun clearCustomBaseUrl()
    fun getEmergencySmsNumber(): String
    fun setEmergencySmsNumber(phoneNumber: String)
}
