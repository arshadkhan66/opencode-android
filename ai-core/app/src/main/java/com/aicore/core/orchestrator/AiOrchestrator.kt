package com.aicore.core.orchestrator

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import com.aicore.core.router.RoutingPolicy
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.CloudProviderType
import com.aicore.data.settings.SettingsRepository

/**
 * Orchestrates a chat turn: load settings, select provider, persist history.
 * No secrets are logged.
 */
class AiOrchestrator(
    private val providers: List<AiProvider>,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository
) {
    suspend fun sendUserMessage(userText: String): ChatMessage {
        val text = userText.trim()
        if (text.isBlank()) throw ProviderException.MissingConfiguration("Message cannot be empty.")

        val settings = settingsRepository.getSettings()
        val provider = selectProvider(settings.providerType, settings.routingPolicy)
            ?: throw ProviderException.MissingConfiguration("No AI provider is available for the selected routing policy.")

        val endpoint = settings.activeEndpoint
        val model = settings.activeModel
        val apiKey = settings.activeApiKey

        // Validate configuration before persisting/sending.
        if (provider.kind == ProviderKind.CLOUD) {
            if (endpoint.isBlank()) {
                throw ProviderException.MissingConfiguration("Endpoint is missing. Add it in Settings.")
            }
            if (model.isBlank()) {
                throw ProviderException.MissingConfiguration("Model is missing. Add it in Settings.")
            }
            if (apiKey.isBlank()) {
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
            model = model,
            endpoint = endpoint,
            apiKey = apiKey
        )

        val response = provider.sendMessage(request)
        val assistantMessage = response.message
        memoryRepository.addMessage(assistantMessage)
        return assistantMessage
    }

    private fun selectProvider(providerType: CloudProviderType, policy: RoutingPolicy): AiProvider? {
        val local = providers.firstOrNull { it.kind == ProviderKind.LOCAL }
        val cloud = when (providerType) {
            CloudProviderType.OPENROUTER -> providers.firstOrNull { it.id == OPENROUTER_PROVIDER_ID }
            CloudProviderType.GEMINI -> providers.firstOrNull { it.id == GEMINI_PROVIDER_ID }
            CloudProviderType.ANTHROPIC -> providers.firstOrNull { it.id == ANTHROPIC_PROVIDER_ID }
        }
        return when (policy) {
            RoutingPolicy.LOCAL_ONLY -> local
            RoutingPolicy.CLOUD_ONLY -> cloud
            RoutingPolicy.HYBRID_PREFER_LOCAL -> local ?: cloud
            RoutingPolicy.HYBRID_PREFER_CLOUD -> cloud ?: local
        }
    }

    companion object {
        const val OPENROUTER_PROVIDER_ID = "openai-compatible"
        const val GEMINI_PROVIDER_ID = "gemini"
        const val ANTHROPIC_PROVIDER_ID = "anthropic"
    }
}
