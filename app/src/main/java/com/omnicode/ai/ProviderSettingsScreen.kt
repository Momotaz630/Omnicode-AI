package com.omnicode.ai

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.DisposableEffect
import androidx.core.content.ContextCompat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ProviderSettingsScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { ProviderConfigStore.load(context) }

    var providerName by remember {
        mutableStateOf(saved?.providerName ?: "OmniRoute")
    }
    var baseUrl by remember {
        mutableStateOf(saved?.baseUrl ?: "http://127.0.0.1:20128/v1")
    }
    var apiKey by remember {
        mutableStateOf(saved?.apiKey ?: "")
    }
    var model by remember {
        mutableStateOf(saved?.model ?: "")
    }
    var status by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var availableModels by remember { mutableStateOf(emptyList<String>()) }
    var serverStatus by remember {
        mutableStateOf(OpenCodeServerManager.lastMessage(context))
    }
    var serverRunning by remember {
        mutableStateOf(OpenCodeServerManager.isRunning(context))
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?
            ) {
                if (intent?.action != OpenCodeServerService.ACTION_STATUS) {
                    return
                }

                serverRunning = intent.getBooleanExtra(
                    OpenCodeServerService.EXTRA_RUNNING,
                    false
                )

                serverStatus = intent.getStringExtra(
                    OpenCodeServerService.EXTRA_MESSAGE
                ) ?: "Server status unavailable"
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(OpenCodeServerService.ACTION_STATUS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Text(
            "Provider Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Configure the AI provider used by the OpenCode agent.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = providerName,
                    onValueChange = { providerName = it },
                    label = { Text("Provider Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://your-provider.example/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model ID") },
                    placeholder = { Text("Enter exact model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        status = ""
                        try {
                            ProviderConfigStore.save(
                                context,
                                ProviderConfig(
                                    providerName = providerName.trim(),
                                    baseUrl = baseUrl.trim(),
                                    apiKey = apiKey,
                                    model = model.trim()
                                )
                            )
                            statusIsError = false
                            status = "Configuration saved securely on this device."
                        } catch (e: Exception) {
                            statusIsError = true
                            status = e.message ?: "Could not save configuration."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("Save Configuration")
                }

                Button(
                    onClick = {
                        scope.launch {
                            testing = true
                            status = ""
                            availableModels = emptyList()

                            try {
                                val result = ProviderConnectionTester.test(
                                    baseUrl.trim(),
                                    apiKey
                                )
                                statusIsError = !result.success
                                status = result.message
                                availableModels = result.models
                            } catch (_: Exception) {
                                statusIsError = true
                                status = "Connection test failed."
                            } finally {
                                testing = false
                            }
                        }
                    },
                    enabled = !testing && baseUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Testing connection…")
                    } else {
                        Text("Test Connection")
                    }
                }

                if (status.isNotBlank()) {
                    Text(
                        status,
                        color = if (statusIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                if (availableModels.isNotEmpty()) {
                    Text(
                        "Available Models",
                        fontWeight = FontWeight.SemiBold
                    )
                    availableModels.take(30).forEach { modelId ->
                        TextButton(onClick = { model = modelId }) {
                            Text(modelId)
                        }
                    }
                    Text(
                        "Tap a model to use its ID in the Model field.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "OpenCode Server",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "Local endpoint: http://127.0.0.1:4096",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    if (serverRunning) "Running" else "Not running",
                    color = if (serverRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.SemiBold
                )

                Button(
                    onClick = {
                        try {
                            OpenCodeServerManager.start(context)
                            serverStatus = "Start request sent. Refresh status shortly."
                        } catch (e: Exception) {
                            serverStatus = e.message ?: "Could not start server."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Start OpenCode Server")
                }

                Button(
                    onClick = {
                        try {
                            OpenCodeServerManager.stop(context)
                            serverStatus = "Stop request sent."
                        } catch (e: Exception) {
                            serverStatus = e.message ?: "Could not stop server."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Stop OpenCode Server")
                }

                TextButton(
                    onClick = {
                        serverRunning =
                            OpenCodeServerManager.isRunning(context)
                        serverStatus =
                            OpenCodeServerManager.lastMessage(context)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Server Status")
                }

                Text(
                    serverStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            "API keys are encrypted using Android Keystore. Connection testing calls the provider's /models endpoint. OpenCode server controls are available above.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
