package com.aicore.core.registry

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ProviderKind

/**
 * Provider registry. Keeps provider lookup out of orchestration logic.
 * Providers are registered at startup; future adapters can be added without
 * rewriting the orchestrator.
 */
class ProviderRegistry(
    providers: List<AiProvider> = emptyList()
) {
    private val byId = linkedMapOf<String, AiProvider>().also { map ->
        providers.forEach { map[it.id] = it }
    }

    @Synchronized
    fun register(provider: AiProvider) {
        byId[provider.id] = provider
    }

    @Synchronized
    fun get(id: String): AiProvider? = byId[id]

    @Synchronized
    fun all(): List<AiProvider> = byId.values.toList()

    @Synchronized
    fun byKind(kind: ProviderKind): List<AiProvider> = byId.values.filter { it.kind == kind }

    @Synchronized
    fun remove(id: String) {
        byId.remove(id)
    }
}
