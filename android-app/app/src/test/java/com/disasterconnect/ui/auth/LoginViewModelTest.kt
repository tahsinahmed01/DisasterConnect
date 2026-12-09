package com.disasterconnect.ui.auth

import androidx.lifecycle.SavedStateHandle
import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.domain.AuthGateway
import com.disasterconnect.domain.ServerEndpointConfig
import com.disasterconnect.domain.model.User
import com.disasterconnect.domain.model.UserRole
import com.disasterconnect.util.MainDispatcherRule
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeAuthGateway(
        var result: Result<User> = Result.failure(IllegalStateException("Unconfigured"))
    ) : AuthGateway {
        var callCount = 0
        var lastEmail: String? = null
        var lastPassword: String? = null

        override suspend fun login(email: String, password: String): Result<User> {
            callCount++
            lastEmail = email
            lastPassword = password
            return result
        }
    }

    private class FakeServerEndpointConfig(
        override val isEmulator: Boolean = false
    ) : ServerEndpointConfig {
        private var custom: String? = null
        var cleared = false

        override fun getBaseUrl(): String = custom ?: "http://127.0.0.1:3000/"
        override fun getCustomBaseUrl(): String? = custom

        override fun setCustomBaseUrl(rawUrl: String): Result<String> {
            val normalized = ServerConfig.normalizeBaseUrl(rawUrl)
                ?: return Result.failure(IllegalArgumentException("Invalid URL"))
            custom = normalized
            return Result.success(normalized)
        }

        override fun clearCustomBaseUrl() {
            custom = null
            cleared = true
        }

        override fun getEmergencySmsNumber(): String = ServerConfig.DEFAULT_EMERGENCY_SMS_NUMBER

        override fun setEmergencySmsNumber(phoneNumber: String) = Unit
    }

    @Test
    fun `rejects invalid email and empty password before calling repository`() {
        val authRepo = FakeAuthGateway()
        val vm = LoginViewModel(SavedStateHandle(), authRepo, FakeServerEndpointConfig())

        vm.onEmailChange("not-an-email")
        vm.submitLogin()
        assertEquals("Please enter a valid email address.", vm.uiState.value.errorMessage)
        assertEquals(0, authRepo.callCount)

        vm.onEmailChange("citizen1@disasterconnect.dev")
        vm.onPasswordChange("")
        vm.submitLogin()
        assertEquals("Password is required.", vm.uiState.value.errorMessage)
        assertEquals(0, authRepo.callCount)
    }

    @Test
    fun `successful login emits loginSuccess and clears loading`() = runTest {
        val fakeUser = User(
            id = "u-1",
            name = "Ayesha Citizen",
            email = "citizen1@disasterconnect.dev",
            phone = null,
            role = UserRole.CITIZEN,
            isApproved = true,
            createdAt = "2026-12-09T00:00:00Z"
        )
        val authRepo = FakeAuthGateway(Result.success(fakeUser))
        val vm = LoginViewModel(SavedStateHandle(), authRepo, FakeServerEndpointConfig())
        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) { vm.loginSuccess.first() }

        vm.onEmailChange("  citizen1@disasterconnect.dev ")
        vm.onPasswordChange("Citizen@123")
        vm.submitLogin()

        eventDeferred.await()
        assertEquals("citizen1@disasterconnect.dev", authRepo.lastEmail)
        assertEquals("Citizen@123", authRepo.lastPassword)
        assertFalse(vm.uiState.value.isLoading)
        assertNull(vm.uiState.value.errorMessage)
    }

    @Test
    fun `failed login displays repository error message`() = runTest {
        val authRepo = FakeAuthGateway(Result.failure(Exception("Invalid credentials")))
        val vm = LoginViewModel(SavedStateHandle(), authRepo, FakeServerEndpointConfig())

        vm.onEmailChange("citizen1@disasterconnect.dev")
        vm.onPasswordChange("WrongPass1")
        vm.submitLogin()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals("Invalid credentials", vm.uiState.value.errorMessage)
    }

    @Test
    fun `server settings save and reset delegate to ServerConfig`() {
        val serverConfig = FakeServerEndpointConfig()
        val savedState = SavedStateHandle(mapOf("login_email" to "restored@example.com"))
        val vm = LoginViewModel(savedState, FakeAuthGateway(), serverConfig)
        assertEquals("restored@example.com", vm.uiState.value.email)

        val err = vm.saveCustomServerUrl("ftp://invalid")
        assertNotNull(err)

        val ok = vm.saveCustomServerUrl("192.168.1.20:3000")
        assertNull(ok)
        assertEquals("http://192.168.1.20:3000/", vm.uiState.value.activeServerUrl)

        vm.resetServerUrlToAuto()
        assertTrue(serverConfig.cleared)
        assertNull(vm.uiState.value.customServerUrl)
        assertEquals("http://127.0.0.1:3000/", vm.uiState.value.activeServerUrl)
    }
}
