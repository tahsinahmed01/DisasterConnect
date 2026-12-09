package com.disasterconnect.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.disasterconnect.BuildConfig
import com.disasterconnect.core.network.ServerConfig
import com.disasterconnect.ui.components.ErrorBanner
import com.disasterconnect.ui.components.SafetyDisclaimerBanner
import com.disasterconnect.ui.theme.DisasterConnectTheme

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loginSuccess.collect {
            onLoginSuccess()
        }
    }

    LoginContent(
        uiState = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submitLogin,
        onNavigateToRegister = onNavigateToRegister,
        showServerSettings = BuildConfig.DEBUG,
        onSaveServerUrl = viewModel::saveCustomServerUrl,
        onResetServerUrlToAuto = viewModel::resetServerUrlToAuto
    )
}

@Composable
fun LoginContent(
    uiState: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onNavigateToRegister: () -> Unit,
    showServerSettings: Boolean = false,
    onSaveServerUrl: (String) -> String? = { null },
    onResetServerUrlToAuto: () -> Unit = {}
) {
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var showServerDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "DisasterConnect",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sign in to report emergencies & sync updates",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))

            SafetyDisclaimerBanner()
            Spacer(modifier = Modifier.height(20.dp))

            if (uiState.errorMessage != null) {
                ErrorBanner(message = uiState.errorMessage)
                Spacer(modifier = Modifier.height(16.dp))
            }

            OutlinedTextField(
                value = uiState.email,
                onValueChange = onEmailChange,
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = uiState.password,
                onValueChange = onPasswordChange,
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onSubmit,
                enabled = !uiState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Sign In")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            TextButton(onClick = onNavigateToRegister, enabled = !uiState.isLoading) {
                Text("Don't have an account? Register")
            }

            if (showServerSettings) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { showServerDialog = true },
                    enabled = !uiState.isLoading
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Server Settings")
                }
                if (uiState.activeServerUrl.isNotBlank()) {
                    Text(
                        text = uiState.activeServerUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showServerSettings && showServerDialog) {
        ServerSettingsDialog(
            uiState = uiState,
            onDismiss = { showServerDialog = false },
            onSaveCustomUrl = onSaveServerUrl,
            onResetToAuto = onResetServerUrlToAuto
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerSettingsDialog(
    uiState: LoginUiState,
    onDismiss: () -> Unit,
    onSaveCustomUrl: (String) -> String?,
    onResetToAuto: () -> Unit
) {
    var selectedAuto by remember(uiState.customServerUrl) {
        mutableStateOf(uiState.customServerUrl == null)
    }
    var urlInput by remember(uiState.activeServerUrl, uiState.customServerUrl) {
        mutableStateOf(uiState.customServerUrl ?: uiState.activeServerUrl)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Server Settings (Debug)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val modeLabel = if (uiState.customServerUrl == null) {
                    "Auto (${if (uiState.isEmulator) "Emulator" else "USB Phone"})"
                } else {
                    "Custom override"
                }
                Text(
                    text = "Active ($modeLabel): ${uiState.activeServerUrl}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedAuto,
                        onClick = {
                            selectedAuto = true
                            validationError = null
                            urlInput = if (uiState.isEmulator) {
                                ServerConfig.EMULATOR_BASE_URL
                            } else {
                                ServerConfig.USB_PHONE_BASE_URL
                            }
                        },
                        label = { Text("Auto") }
                    )
                    FilterChip(
                        selected = !selectedAuto && urlInput == ServerConfig.USB_PHONE_BASE_URL,
                        onClick = {
                            selectedAuto = false
                            validationError = null
                            urlInput = ServerConfig.USB_PHONE_BASE_URL
                        },
                        label = { Text("USB Phone 127.0.0.1") }
                    )
                    FilterChip(
                        selected = !selectedAuto && urlInput == ServerConfig.EMULATOR_BASE_URL,
                        onClick = {
                            selectedAuto = false
                            validationError = null
                            urlInput = ServerConfig.EMULATOR_BASE_URL
                        },
                        label = { Text("Emulator 10.0.2.2") }
                    )
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        selectedAuto = false
                        validationError = null
                        urlInput = it
                    },
                    label = { Text("Custom Wi-Fi / Cloud URL") },
                    placeholder = { Text("http://192.168.1.50:3000/") },
                    singleLine = true,
                    isError = validationError != null,
                    supportingText = validationError?.let { err ->
                        { Text(err, color = MaterialTheme.colorScheme.error) }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedAuto) {
                        onResetToAuto()
                        onDismiss()
                    } else {
                        val err = onSaveCustomUrl(urlInput)
                        if (err == null) {
                            onDismiss()
                        } else {
                            validationError = err
                        }
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun LoginScreenPreview() {
    DisasterConnectTheme {
        LoginContent(
            uiState = LoginUiState(
                email = "citizen@example.com",
                password = "password123",
                activeServerUrl = "http://127.0.0.1:3000/"
            ),
            onEmailChange = {},
            onPasswordChange = {},
            onSubmit = {},
            onNavigateToRegister = {},
            showServerSettings = true
        )
    }
}
