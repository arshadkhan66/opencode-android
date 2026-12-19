package com.aicore.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRole
import com.aicore.data.settings.CloudProviderType

@Composable
fun ChatScreen(viewModel: ChatViewModel, onOpenConnections: () -> Unit = {}, onOpenDiagnostics: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.isSending) {
        val lastIndex = (state.messages.size - 1 + if (state.isSending) 1 else 0).coerceAtLeast(0)
        if (lastIndex > 0) {
            listState.animateScrollToItem(lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Header(
            isConfigured = state.settings.isActiveProviderConfigured,
            onSettingsClick = viewModel::openSettings,
            onConnectionsClick = onOpenConnections,
            onDiagnosticsClick = onOpenDiagnostics
        )

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            if (state.messages.isEmpty() && !state.isSending) {
                EmptyState(isConfigured = state.settings.isActiveProviderConfigured)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(
                        items = state.messages,
                        key = { index, msg -> "${msg.timestampMs}-${msg.role}-${msg.content.hashCode()}-$index" }
                    ) { _, message ->
                        MessageBubble(message = message)
                    }
                    if (state.isSending) {
                        item(key = "loading") {
                            LoadingBubble()
                        }
                    }
                }
            }
        }

        if (state.error != null) {
            Spacer(modifier = Modifier.height(8.dp))
            ErrorBanner(message = state.error ?: "", onDismiss = viewModel::clearError)
        }

        Spacer(modifier = Modifier.height(10.dp))

        InputRow(
            value = state.input,
            isSending = state.isSending,
            onValueChange = viewModel::onInputChanged,
            onSend = viewModel::sendMessage
        )
    }

    if (state.showSettings) {
        SettingsDialog(
            providerType = state.draftProviderType,
            openRouterEndpoint = state.draftOpenRouterEndpoint,
            openRouterModel = state.draftOpenRouterModel,
            openRouterApiKey = state.draftOpenRouterApiKey,
            geminiEndpoint = state.draftGeminiEndpoint,
            geminiModel = state.draftGeminiModel,
            geminiApiKey = state.draftGeminiApiKey,
            onProviderTypeChange = viewModel::onDraftProviderTypeChanged,
            onOpenRouterEndpointChange = viewModel::onDraftOpenRouterEndpointChanged,
            onOpenRouterModelChange = viewModel::onDraftOpenRouterModelChanged,
            onOpenRouterApiKeyChange = viewModel::onDraftOpenRouterApiKeyChanged,
            onGeminiEndpointChange = viewModel::onDraftGeminiEndpointChanged,
            onGeminiModelChange = viewModel::onDraftGeminiModelChanged,
            onGeminiApiKeyChange = viewModel::onDraftGeminiApiKeyChanged,
            isTestingConnection = state.isTestingConnection,
            connectionTestMessage = state.connectionTestMessage,
            connectionTestSuccess = state.connectionTestSuccess,
            onTestConnection = viewModel::testConnection,
            onDismiss = viewModel::dismissSettings,
            onSave = viewModel::saveSettings
        )
    }
}

@Composable
private fun Header(isConfigured: Boolean, onSettingsClick: () -> Unit, onConnectionsClick: () -> Unit, onDiagnosticsClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AI Core",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (isConfigured) "Cloud chat ready" else "Set provider, model, and API key",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row {
            TextButton(onClick = onDiagnosticsClick) { Text("Core") }
            TextButton(onClick = onConnectionsClick) { Text("Connections") }
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun EmptyState(isConfigured: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "First AI conversation",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (isConfigured) {
                "Send a message to start chatting. Your conversation is stored locally on this device."
            } else {
                "Open Settings to choose OpenRouter or Google Gemini, then configure endpoint/model/API key. Keys are stored encrypted on-device (Android Keystore-backed)."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == ChatRole.USER
    val alignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
    val containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val contentColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Surface(
            modifier = Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(16.dp),
            color = containerColor
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = if (isUser) "You" else "AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.8f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
private fun LoadingBubble() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "Thinking...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun InputRow(
    value: String,
    isSending: Boolean,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message AI Core...") },
            minLines = 1,
            maxLines = 5,
            enabled = !isSending
        )
        FilledIconButton(
            onClick = onSend,
            enabled = value.isNotBlank() && !isSending
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send"
            )
        }
    }
}

@Composable
private fun SettingsDialog(
    providerType: CloudProviderType,
    openRouterEndpoint: String,
    openRouterModel: String,
    openRouterApiKey: String,
    geminiEndpoint: String,
    geminiModel: String,
    geminiApiKey: String,
    isTestingConnection: Boolean,
    connectionTestMessage: String?,
    connectionTestSuccess: Boolean?,
    onProviderTypeChange: (CloudProviderType) -> Unit,
    onOpenRouterEndpointChange: (String) -> Unit,
    onOpenRouterModelChange: (String) -> Unit,
    onOpenRouterApiKeyChange: (String) -> Unit,
    onGeminiEndpointChange: (String) -> Unit,
    onGeminiModelChange: (String) -> Unit,
    onGeminiApiKeyChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cloud provider settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose a provider. API keys are encrypted on-device (Android Keystore-backed).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = providerType == CloudProviderType.OPENROUTER,
                        onClick = { onProviderTypeChange(CloudProviderType.OPENROUTER) },
                        label = { Text("OpenRouter") }
                    )
                    FilterChip(
                        selected = providerType == CloudProviderType.GEMINI,
                        onClick = { onProviderTypeChange(CloudProviderType.GEMINI) },
                        label = { Text("Google Gemini") }
                    )
                }

                if (providerType == CloudProviderType.OPENROUTER) {
                    OutlinedTextField(
                        value = openRouterEndpoint,
                        onValueChange = onOpenRouterEndpointChange,
                        label = { Text("Endpoint (base URL)") },
                        placeholder = { Text("https://openrouter.ai/api/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = openRouterModel,
                        onValueChange = onOpenRouterModelChange,
                        label = { Text("Model") },
                        placeholder = { Text("provider/model-name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = openRouterApiKey,
                        onValueChange = onOpenRouterApiKeyChange,
                        label = { Text("API key") },
                        placeholder = { Text("Paste your OpenRouter API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = geminiEndpoint,
                        onValueChange = onGeminiEndpointChange,
                        label = { Text("Gemini endpoint (base URL)") },
                        placeholder = { Text("https://generativelanguage.googleapis.com/v1beta") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = onGeminiModelChange,
                        label = { Text("Gemini model") },
                        placeholder = { Text("gemini-4-hydrogen") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = geminiApiKey,
                        onValueChange = onGeminiApiKeyChange,
                        label = { Text("Google API key") },
                        placeholder = { Text("Paste your Google API key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (connectionTestMessage != null) {
                    val color = if (connectionTestSuccess == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    Text(
                        text = connectionTestMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onTestConnection, enabled = !isTestingConnection) {
                    Text(if (isTestingConnection) "Testing..." else "Test connection")
                }
                TextButton(onClick = onSave) { Text("Save") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
