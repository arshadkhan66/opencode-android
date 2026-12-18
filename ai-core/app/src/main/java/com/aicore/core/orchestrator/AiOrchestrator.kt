package com.aicore.core.orchestrator

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import com.aicore.core.router.ModelRouter
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.SettingsRepository

/**
 * Orchestrates a chat turn: load settings, route to provider, persist history.
 * No secrets are logged.
 */
class AiOrchestrator(
    private val providers: List<AiProvider>,
    private val router: ModelRouter,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository
) {
    suspend fun sendUserMessage(userText: String): ChatMessage {
        val text = userText.trim()
        if (text.isBlank()) throw ProviderException.MissingConfiguration("Message cannot be empty.")

        val settings = settingsRepository.getSettings()
        val provider = router.select(providers, settings.routingPolicy)
            ?: throw ProviderException.MissingConfiguration("No AI provider is available for the selected routing policy.")

        // Validate configuration before persisting/sending.
        if (provider.kind == ProviderKind.CLOUD) {
            if (settings.endpoint.isBlank()) {
                throw ProviderException.MissingConfiguration("Endpoint is missing. Add it in Settings.")
            }
            if (settings.model.isBlank()) {
                throw ProviderException.MissingConfiguration("Model is missing. Add it in Settings.")
            }
            if (settings.apiKey.isBlank()) {
                throw ProviderException.MissingApiKey()
            }
        }

        val userMessage = ChatMessage(
            role = ChatRole.USER,
            content = text,
            timestampMs = System.currentTimeMillis()
        )
        memoryRepository.addMessage(userMessage)

        val history = memoryRepository.getMessages()
        val request = ChatRequest(
            messages = history,
            model = settings.model,
            endpoint = settings.endpoint,
            apiKey = settings.apiKey
        )

        val response = provider.sendMessage(request)
        val assistantMessage = response.message
        memoryRepository.addMessage(assistantMessage)
        return assistantMessage
    }
}
