package com.aicore.core.orchestrator

import com.aicore.core.event.CoreEvent
import com.aicore.core.event.CoreEventBus
import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import com.aicore.core.registry.ProviderRegistry
import com.aicore.core.router.RoutingPolicy
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.CloudProviderType
import com.aicore.data.settings.SettingsRepository

/**
 * Orchestrates a chat turn: load settings, select provider, persist history.
 * No secrets are logged.
 */
class AiOrchestrator(
    private val providerRegistry: ProviderRegistry,
    private val settingsRepository: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val eventBus: CoreEventBus = CoreEventBus()
) {
    constructor(
        providers: List<AiProvider>,
        settingsRepository: SettingsRepository,
        memoryRepository: MemoryRepository
    ) : this(ProviderRegistry(providers), settingsRepository, memoryRepository)

    fun registeredProviders(): List<AiProvider> = providerRegistry.all()

    suspend fun sendUserMessage(userText: String): ChatMessage {
        val text = userText.trim()
        if (text.isBlank()) throw ProviderException.MissingConfiguration("Message cannot be empty.")

        val settings = settingsRepository.getSettings()
        val provider = selectProvider(settings.providerType, settings.routingPolicy)
            ?: throw ProviderException.MissingConfiguration("No AI provider is available for the selected routing policy.")
        eventBus.publish(CoreEvent.ProviderSelected(provider.id, settings.routingPolicy.name))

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
        val local = providerRegistry.byKind(ProviderKind.LOCAL).firstOrNull()
        val cloud = when (providerType) {
            CloudProviderType.OPENROUTER -> providerRegistry.get(OPENROUTER_PROVIDER_ID)
            CloudProviderType.GEMINI -> providerRegistry.get(GEMINI_PROVIDER_ID)
            CloudProviderType.ANTHROPIC -> providerRegistry.get(ANTHROPIC_PROVIDER_ID)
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
