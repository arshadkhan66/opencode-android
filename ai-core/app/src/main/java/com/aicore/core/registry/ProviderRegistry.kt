package com.aicore.core.registry

import com.aicore.core.provider.AiProvider

/**
 * Simple provider registry. Keeps provider lookup out of orchestration logic.
 * Providers are registered at startup; future adapters can be added without
 * rewriting the orchestrator.
 */
class ProviderRegistry(
    providers: List<AiProvider> = emptyList()
) {
    private val byId = linkedMapOf<String, AiProvider>().also { map ->
        providers.forEach { map[it.id] = it }
    }

    fun register(provider: AiProvider) {
        byId[provider.id] = provider
    }

    fun get(id: String): AiProvider? = byId[id]

    fun all(): List<AiProvider> = byId.values.toList()

    fun remove(id: String) {
        byId.remove(id)
    }
}
