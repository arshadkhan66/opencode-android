package com.aicore.ui.connections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aicore.data.connection.ProviderConnection
import com.aicore.data.connection.ProviderType

@Composable
fun ConnectionsScreen(viewModel: ConnectionsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("AI Connections", style = MaterialTheme.typography.headlineSmall)
            Row {
                TextButton(onClick = viewModel::startAdd) { Text("Add") }
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
        Text("Saved connections. Active connection is used for chat.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            items(state.settings.connections, key = { it.id }) { conn ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(conn.name + if (conn.isActive) " (Active)" else "", style = MaterialTheme.typography.titleMedium)
                        Text("${conn.providerType.name} • ${conn.endpoint}", style = MaterialTheme.typography.bodySmall)
                        Text("Model: ${conn.model.ifBlank { "(not set)" }}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { viewModel.activate(conn.id) }) { Text("Activate") }
                            TextButton(onClick = { viewModel.startEdit(conn) }) { Text("Edit") }
                            if (conn.id !in setOf("builtin-openrouter", "builtin-gemini")) {
                                TextButton(onClick = { viewModel.delete(conn.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
        if (state.error != null) {
            Text(state.error ?: "", color = MaterialTheme.colorScheme.error)
        }
    }

    val editing = state.editing
    if (editing != null) {
        EditConnectionDialog(
            connection = editing,
            isTesting = state.isTesting,
            testMessage = state.testMessage,
            testSuccess = state.testSuccess,
            onChange = viewModel::updateEditing,
            onTest = viewModel::testEditing,
            onSave = viewModel::saveEditing,
            onDismiss = viewModel::cancelEdit
        )
    }
}

@Composable
private fun EditConnectionDialog(
    connection: ProviderConnection,
    isTesting: Boolean,
    testMessage: String?,
    testSuccess: Boolean?,
    onChange: ((ProviderConnection) -> ProviderConnection) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connection") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("Provider type")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ProviderType.OPENROUTER, ProviderType.GEMINI, ProviderType.ANTHROPIC, ProviderType.OPENAI, ProviderType.OLLAMA, ProviderType.LM_STUDIO, ProviderType.GENERIC_OPENAI_COMPATIBLE).forEach { type ->
                        FilterChip(
                            selected = connection.providerType == type,
                            onClick = {
                                onChange {
                                    val switching = it.providerType != type
                                    it.copy(
                                        providerType = type,
                                        endpoint = if (switching) defaultEndpointFor(type) else it.endpoint,
                                        model = if (switching) defaultModelFor(type) else it.model,
                                        name = if (switching) defaultName(type, it.name) else it.name
                                    )
                                }
                            },
                            label = { Text(shortName(type)) }
                        )
                    }
                }
                OutlinedTextField(value = connection.name, onValueChange = { v -> onChange { it.copy(name = v) } }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = connection.endpoint, onValueChange = { v -> onChange { it.copy(endpoint = v) } }, label = { Text("Endpoint") }, singleLine = true)
                OutlinedTextField(value = connection.model, onValueChange = { v -> onChange { it.copy(model = v) } }, label = { Text("Model") }, singleLine = true)
                OutlinedTextField(value = connection.apiKey, onValueChange = { v -> onChange { it.copy(apiKey = v) } }, label = { Text("API key (encrypted on-device)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (testMessage != null) {
                    Text(testMessage, color = if (testSuccess == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onTest, enabled = !isTesting) { Text(if (isTesting) "Testing..." else "Test") }
                Button(onClick = onSave) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun shortName(type: ProviderType): String = when (type) {
    ProviderType.OPENROUTER -> "OpenRouter"
    ProviderType.GEMINI -> "Gemini"
    ProviderType.ANTHROPIC -> "Anthropic"
    ProviderType.OPENAI -> "OpenAI"
    ProviderType.OLLAMA -> "Ollama"
    ProviderType.LM_STUDIO -> "LM Studio"
    ProviderType.GENERIC_OPENAI_COMPATIBLE -> "OpenAI-compatible"
    else -> type.name
}

private fun defaultName(type: ProviderType, current: String): String = if (current.isBlank() || current == "New connection") shortName(type) else current
private fun defaultEndpointFor(type: ProviderType): String = when (type) {
    ProviderType.OPENROUTER -> "https://openrouter.ai/api/v1"
    ProviderType.GEMINI -> "https://generativelanguage.googleapis.com/v1beta"
    ProviderType.ANTHROPIC -> "https://api.anthropic.com"
    ProviderType.OPENAI -> "https://api.openai.com/v1"
    ProviderType.GROQ -> "https://api.groq.com/openai/v1"
    ProviderType.DEEPSEEK -> "https://api.deepseek.com/v1"
    ProviderType.MISTRAL -> "https://api.mistral.ai/v1"
    ProviderType.CEREBRAS -> "https://api.cerebras.ai/v1"
    ProviderType.OLLAMA -> "http://127.0.0.1:11434/v1"
    ProviderType.LM_STUDIO -> "http://127.0.0.1:1234/v1"
    else -> ""
}
private fun defaultModelFor(type: ProviderType): String = when (type) {
    ProviderType.GEMINI -> "gemini-4-hydrogen"
    ProviderType.ANTHROPIC -> "claude-3-5-haiku-latest"
    ProviderType.OPENAI -> "gpt-4o-mini"
    ProviderType.GROQ -> "llama-3.3-70b-versatile"
    else -> ""
}
