package com.disasterconnect.data.repository

import com.disasterconnect.core.notifications.FcmTokenManager
import com.disasterconnect.core.realtime.RealtimeSocketClient
import com.disasterconnect.data.local.dao.ReportDao
import com.disasterconnect.data.local.dao.UserDao
import com.disasterconnect.data.remote.ApiErrorParser
import com.disasterconnect.data.remote.api.AuthApi
import com.disasterconnect.data.remote.api.DisasterConnectApi
import com.disasterconnect.data.remote.dto.LoginRequestDto
import com.disasterconnect.data.remote.dto.RefreshRequestDto
import com.disasterconnect.data.remote.dto.RegisterRequestDto
import com.disasterconnect.data.remote.dto.UpdateMeRequestDto
import com.disasterconnect.data.remote.toDomain
import com.disasterconnect.data.remote.toEntity
import com.disasterconnect.data.security.TokenStore
import com.disasterconnect.domain.AuthGateway
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class AuthRepository @Inject constructor(
    private val authApi: AuthApi,
    private val api: DisasterConnectApi,
    private val tokenStore: TokenStore,
    private val userDao: UserDao,
    private val reportDao: ReportDao,
    private val errorParser: ApiErrorParser,
    private val fcmTokenManager: FcmTokenManager,
    private val realtimeSocketClient: RealtimeSocketClient
) : AuthGateway {
    fun observeCurrentUser(): Flow<User?> =
        userDao.observeCurrentUser().map { it?.toDomain() }

    override suspend fun login(email: String, password: String): Result<User> = runCatching {
        val tokens = authApi.login(
            LoginRequestDto(
                email = email.trim(),
                password = password
            )
        )
        tokenStore.saveTokens(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            userId = tokens.user.id
        )
        userDao.clearAll()
        userDao.upsert(tokens.user.toEntity())
        fcmTokenManager.syncCurrentToken()
        realtimeSocketClient.connectIfAuthenticated()
        tokens.user.toDomain()
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun register(
        name: String,
        email: String,
        phone: String?,
        password: String,
        role: UserRole
    ): Result<User> = runCatching {
        val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }
        authApi.register(
            RegisterRequestDto(
                name = name.trim(),
                email = email.trim(),
                phone = cleanPhone,
                password = password,
                role = role.apiValue
            )
        )
        val tokens = authApi.login(
            LoginRequestDto(
                email = email.trim(),
                password = password
            )
        )
        tokenStore.saveTokens(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            userId = tokens.user.id
        )
        userDao.clearAll()
        userDao.upsert(tokens.user.toEntity())
        fcmTokenManager.syncCurrentToken()
        realtimeSocketClient.connectIfAuthenticated()
        tokens.user.toDomain()
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun checkStartupSession(): Boolean {
        val accessToken = tokenStore.getAccessToken()
        val refreshToken = tokenStore.getRefreshToken()
        if (accessToken.isNullOrBlank() && refreshToken.isNullOrBlank()) {
            return false
        }

        return try {
            val me = api.getMe()
            userDao.clearAll()
            userDao.upsert(me.toEntity())
            true
        } catch (io: IOException) {
            // Allow offline entry if we still have a locally stored user and token
            userDao.getCurrentUser() != null && !tokenStore.getAccessToken().isNullOrBlank()
        } catch (_: Throwable) {
            tokenStore.clearTokens()
            userDao.clearAll()
            false
        }
    }

    suspend fun refreshProfile(): Result<User> = runCatching {
        val me = api.getMe()
        userDao.upsert(me.toEntity())
        me.toDomain()
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun updateProfile(name: String, phone: String?): Result<User> = runCatching {
        val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }
        val updated = api.updateMe(
            UpdateMeRequestDto(
                name = name.trim(),
                phone = cleanPhone
            )
        )
        userDao.upsert(updated.toEntity())
        updated.toDomain()
    }.recoverCatching { throwable ->
        throw IllegalStateException(errorParser.parse(throwable).message, throwable)
    }

    suspend fun logout() {
        realtimeSocketClient.disconnect()
        val refreshToken = tokenStore.getRefreshToken()
        if (!refreshToken.isNullOrBlank()) {
            runCatching { authApi.logout(RefreshRequestDto(refreshToken)) }
        }
        tokenStore.clearTokens()
        userDao.clearAll()
        reportDao.clearAll()
    }
}
