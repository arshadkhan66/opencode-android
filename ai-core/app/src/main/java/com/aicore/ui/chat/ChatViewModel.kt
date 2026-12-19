package com.aicore.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicore.core.orchestrator.AiOrchestrator
import com.aicore.core.provider.ProviderException
import com.aicore.data.connection.ConnectionTester
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.CloudProviderType
import com.aicore.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val orchestrator: AiOrchestrator,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val connectionTester: ConnectionTester
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            memoryRepository.observeMessages().collect { messages ->
                _uiState.update { it.copy(messages = messages) }
            }
        }
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                _uiState.update { state ->
                    if (state.showSettings) {
                        state.copy(settings = settings)
                    } else {
                        state.copy(
                            settings = settings,
                            draftProviderType = settings.providerType,
                            draftOpenRouterEndpoint = settings.openRouterEndpoint,
                            draftOpenRouterModel = settings.openRouterModel,
                            draftOpenRouterApiKey = settings.openRouterApiKey,
                            draftGeminiEndpoint = settings.geminiEndpoint,
                            draftGeminiModel = settings.geminiModel,
                            draftGeminiApiKey = settings.geminiApiKey
                        )
                    }
                }
            }
        }
    }

    fun onInputChanged(value: String) {
        _uiState.update { it.copy(input = value, error = null) }
    }

    fun sendMessage() {
        val text = uiState.value.input.trim()
        if (text.isBlank() || uiState.value.isSending) return

        _uiState.update { it.copy(input = "", isSending = true, error = null, settingsSaved = false) }
        viewModelScope.launch {
            try {
                orchestrator.sendUserMessage(text)
                _uiState.update { it.copy(isSending = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException) {
                _uiState.update { it.copy(isSending = false, error = e.message ?: "Request failed.") }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSending = false,
                        error = e.message?.takeIf { msg -> msg.isNotBlank() } ?: "Unexpected error."
                    )
                }
            }
        }
    }

    fun openSettings() {
        val settings = uiState.value.settings
        _uiState.update {
            it.copy(
                showSettings = true,
                draftProviderType = settings.providerType,
                draftOpenRouterEndpoint = settings.openRouterEndpoint,
                draftOpenRouterModel = settings.openRouterModel,
                draftOpenRouterApiKey = settings.openRouterApiKey,
                draftGeminiEndpoint = settings.geminiEndpoint,
                draftGeminiModel = settings.geminiModel,
                draftGeminiApiKey = settings.geminiApiKey,
                settingsSaved = false,
                error = null,
                connectionTestMessage = null,
                connectionTestSuccess = null
            )
        }
    }

    fun dismissSettings() {
        _uiState.update { it.copy(showSettings = false, settingsSaved = false, isTestingConnection = false) }
    }

    fun onDraftProviderTypeChanged(value: CloudProviderType) {
        _uiState.update { it.copy(draftProviderType = value, settingsSaved = false, connectionTestMessage = null, connectionTestSuccess = null) }
    }

    fun onDraftOpenRouterEndpointChanged(value: String) { _uiState.update { it.copy(draftOpenRouterEndpoint = value, settingsSaved = false, connectionTestMessage = null) } }
    fun onDraftOpenRouterModelChanged(value: String) { _uiState.update { it.copy(draftOpenRouterModel = value, settingsSaved = false, connectionTestMessage = null) } }
    fun onDraftOpenRouterApiKeyChanged(value: String) { _uiState.update { it.copy(draftOpenRouterApiKey = value, settingsSaved = false, connectionTestMessage = null) } }
    fun onDraftGeminiEndpointChanged(value: String) { _uiState.update { it.copy(draftGeminiEndpoint = value, settingsSaved = false, connectionTestMessage = null) } }
    fun onDraftGeminiModelChanged(value: String) { _uiState.update { it.copy(draftGeminiModel = value, settingsSaved = false, connectionTestMessage = null) } }
    fun onDraftGeminiApiKeyChanged(value: String) { _uiState.update { it.copy(draftGeminiApiKey = value, settingsSaved = false, connectionTestMessage = null) } }

    fun saveSettings() {
        val state = uiState.value
        viewModelScope.launch {
            try {
                settingsRepository.updateSettings(
                    providerType = state.draftProviderType,
                    openRouterEndpoint = state.draftOpenRouterEndpoint,
                    openRouterModel = state.draftOpenRouterModel,
                    openRouterApiKey = state.draftOpenRouterApiKey,
                    geminiEndpoint = state.draftGeminiEndpoint,
                    geminiModel = state.draftGeminiModel,
                    geminiApiKey = state.draftGeminiApiKey
                )
                _uiState.update { it.copy(showSettings = false, settingsSaved = true, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(error = "Could not save settings: ${e.message ?: "unknown error"}")
                }
            }
        }
    }

    fun testConnection() {
        val state = uiState.value
        if (state.isTestingConnection) return
        val draftSettings = AppSettings(
            providerType = state.draftProviderType,
            openRouterEndpoint = state.draftOpenRouterEndpoint,
            openRouterModel = state.draftOpenRouterModel,
            openRouterApiKey = state.draftOpenRouterApiKey,
            geminiEndpoint = state.draftGeminiEndpoint,
            geminiModel = state.draftGeminiModel,
            geminiApiKey = state.draftGeminiApiKey,
            routingPolicy = state.settings.routingPolicy
        )
        _uiState.update { it.copy(isTestingConnection = true, connectionTestMessage = null, connectionTestSuccess = null) }
        viewModelScope.launch {
            val result = connectionTester.test(draftSettings)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestMessage = result.message,
                    connectionTestSuccess = result.success
                )
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun factory(
            orchestrator: AiOrchestrator,
            settingsRepository: SettingsRepository,
            memoryRepository: MemoryRepository,
            connectionTester: ConnectionTester
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    orchestrator = orchestrator,
                    settingsRepository = settingsRepository,
                    memoryRepository = memoryRepository,
                    connectionTester = connectionTester
                ) as T
            }
        }
    }
}
