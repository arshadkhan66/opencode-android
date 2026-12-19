package com.aicore.ui.corediag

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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CoreDiagnosticsScreen(viewModel: CoreDiagnosticsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsState(initial = CoreDiagnosticsUiState())
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Core Diagnostics", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Active configuration", style = MaterialTheme.typography.titleMedium)
                        Text("Provider: ${state.activeProvider}")
                        Text("Model: ${state.activeModel.ifBlank { "(not set)" }}")
                        Text("Endpoint configured: ${state.endpointConfigured}")
                        Text("API key configured: ${state.apiKeyConfigured}")
                    }
                }
            }
            item { Text("Registered providers", style = MaterialTheme.typography.titleMedium) }
            items(state.providers) { p -> Text("• $p", style = MaterialTheme.typography.bodySmall) }
            item { Spacer(Modifier.height(8.dp)); Text("Registered tools", style = MaterialTheme.typography.titleMedium) }
            items(state.tools) { t -> Text("• $t", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
