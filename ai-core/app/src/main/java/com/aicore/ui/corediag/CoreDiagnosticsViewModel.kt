package com.aicore.ui.corediag

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.aicore.core.registry.ProviderRegistry
import com.aicore.core.tool.ToolRegistry
import com.aicore.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class CoreDiagnosticsUiState(
    val providers: List<String> = emptyList(),
    val tools: List<String> = emptyList(),
    val activeProvider: String = "",
    val activeModel: String = "",
    val endpointConfigured: Boolean = false,
    val apiKeyConfigured: Boolean = false
)

class CoreDiagnosticsViewModel(
    private val providerRegistry: ProviderRegistry,
    private val toolRegistry: ToolRegistry,
    settingsRepository: SettingsRepository
) : ViewModel() {
    val uiState: Flow<CoreDiagnosticsUiState> = settingsRepository.observeSettings().map { settings ->
        CoreDiagnosticsUiState(
            providers = providerRegistry.all().map { "${it.displayName} (${it.id}, ${it.kind})" },
            tools = toolRegistry.list().map { "${it.name} (${it.id}) - ${it.description}" },
            activeProvider = settings.providerType.name,
            activeModel = settings.activeModel,
            endpointConfigured = settings.activeEndpoint.isNotBlank(),
            apiKeyConfigured = settings.activeApiKey.isNotBlank()
        )
    }

    companion object {
        fun factory(
            providerRegistry: ProviderRegistry,
            toolRegistry: ToolRegistry,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return CoreDiagnosticsViewModel(providerRegistry, toolRegistry, settingsRepository) as T
            }
        }
    }
}
