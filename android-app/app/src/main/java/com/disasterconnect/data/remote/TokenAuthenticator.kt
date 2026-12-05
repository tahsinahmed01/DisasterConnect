package com.disasterconnect.data.remote

import com.disasterconnect.data.local.dao.UserDao
import com.disasterconnect.data.remote.api.AuthApi
import com.disasterconnect.data.remote.dto.RefreshRequestDto
import com.disasterconnect.data.security.TokenStore
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

class TokenAuthenticator @Inject constructor(
    private val tokenStore: TokenStore,
    private val authApi: AuthApi,
    private val userDao: UserDao
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.url.encodedPath.startsWith("/auth/")) {
            return null
        }

        // Only attempt refresh once per failing request chain
        if (responseCount(response) >= 2) {
            return null
        }

        val failedToken = response.request.header("Authorization")
            ?.removePrefix("Bearer ")
            ?.trim()

        synchronized(lock) {
            val currentToken = tokenStore.getAccessTokenBlocking()
            if (!currentToken.isNullOrBlank() && currentToken != failedToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val refreshToken = tokenStore.getRefreshTokenBlocking()
            if (refreshToken.isNullOrBlank()) {
                tokenStore.clearTokensBlocking()
                tokenStore.notifySessionExpired()
                return null
            }

            val refreshResponse = runCatching {
                authApi.refreshCall(RefreshRequestDto(refreshToken)).execute()
            }.getOrNull()

            val tokens = if (refreshResponse != null && refreshResponse.isSuccessful) {
                refreshResponse.body()
            } else {
                null
            }

            return if (tokens != null) {
                tokenStore.saveTokensBlocking(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    userId = tokens.user.id
                )
                runBlocking {
                    userDao.upsert(tokens.user.toEntity())
                }
                response.request.newBuilder()
                    .header("Authorization", "Bearer ${tokens.accessToken}")
                    .build()
            } else {
                tokenStore.clearTokensBlocking()
                tokenStore.notifySessionExpired()
                null
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
