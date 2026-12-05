package com.disasterconnect.data.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "disasterconnect_auth_prefs"
)

@Singleton
class TokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: CryptoManager
) {
    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredEvents: SharedFlow<Unit> = _sessionExpiredEvents.asSharedFlow()

    suspend fun saveTokens(accessToken: String, refreshToken: String, userId: String) {
        val encAccess = cryptoManager.encrypt(accessToken)
        val encRefresh = cryptoManager.encrypt(refreshToken)
        val encUserId = cryptoManager.encrypt(userId)
        context.authDataStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = encAccess
            prefs[KEY_REFRESH_TOKEN] = encRefresh
            prefs[KEY_USER_ID] = encUserId
        }
    }

    suspend fun getAccessToken(): String? = readDecrypted(KEY_ACCESS_TOKEN)

    suspend fun getRefreshToken(): String? = readDecrypted(KEY_REFRESH_TOKEN)

    suspend fun getUserId(): String? = readDecrypted(KEY_USER_ID)

    suspend fun clearTokens() {
        context.authDataStore.edit { prefs ->
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_REFRESH_TOKEN)
            prefs.remove(KEY_USER_ID)
        }
    }

    fun getAccessTokenBlocking(): String? = runBlocking { getAccessToken() }

    fun getRefreshTokenBlocking(): String? = runBlocking { getRefreshToken() }

    fun saveTokensBlocking(accessToken: String, refreshToken: String, userId: String) {
        runBlocking { saveTokens(accessToken, refreshToken, userId) }
    }

    fun clearTokensBlocking() {
        runBlocking { clearTokens() }
    }

    fun notifySessionExpired() {
        _sessionExpiredEvents.tryEmit(Unit)
    }

    private suspend fun readDecrypted(key: Preferences.Key<String>): String? {
        val prefs = context.authDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        val encrypted = prefs[key] ?: return null
        return cryptoManager.decrypt(encrypted)
    }

    private companion object {
        val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val KEY_USER_ID = stringPreferencesKey("user_id")
    }
}
