package com.aicore.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicore.core.orchestrator.AiOrchestrator
import com.aicore.core.provider.ProviderException
import com.aicore.data.memory.MemoryRepository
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
    private val memoryRepository: MemoryRepository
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
                    val draftsUninitialized = !state.showSettings &&
                        state.draftEndpoint.isEmpty() &&
                        state.draftModel.isEmpty() &&
                        state.draftApiKey.isEmpty()
                    if (draftsUninitialized) {
                        state.copy(
                            settings = settings,
                            draftEndpoint = settings.endpoint,
                            draftModel = settings.model,
                            draftApiKey = settings.apiKey
                        )
                    } else {
                        state.copy(settings = settings)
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
                draftEndpoint = settings.endpoint,
                draftModel = settings.model,
                draftApiKey = settings.apiKey,
                settingsSaved = false,
                error = null
            )
        }
    }

    fun dismissSettings() {
        _uiState.update { it.copy(showSettings = false, settingsSaved = false) }
    }

    fun onDraftEndpointChanged(value: String) {
        _uiState.update { it.copy(draftEndpoint = value, settingsSaved = false) }
    }

    fun onDraftModelChanged(value: String) {
        _uiState.update { it.copy(draftModel = value, settingsSaved = false) }
    }

    fun onDraftApiKeyChanged(value: String) {
        _uiState.update { it.copy(draftApiKey = value, settingsSaved = false) }
    }

    fun saveSettings() {
        val state = uiState.value
        viewModelScope.launch {
            try {
                settingsRepository.updateSettings(
                    endpoint = state.draftEndpoint,
                    model = state.draftModel,
                    apiKey = state.draftApiKey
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

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    companion object {
        fun factory(
            orchestrator: AiOrchestrator,
            settingsRepository: SettingsRepository,
            memoryRepository: MemoryRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(
                    orchestrator = orchestrator,
                    settingsRepository = settingsRepository,
                    memoryRepository = memoryRepository
                ) as T
            }
        }
    }
}
