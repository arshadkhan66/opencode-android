package com.aicore.core.provider

/**
 * Provider abstraction for AI backends.
 *
 * Implementations may be cloud (OpenAI-compatible, etc.) or local (on-device LLM).
 * This keeps the orchestrator independent of any specific vendor or runtime.
 */
interface AiProvider {
    val id: String
    val displayName: String
    val kind: ProviderKind

    fun capabilities(): ProviderCapabilities

    /**
     * Sends a chat completion request and returns the assistant response.
     * Implementations must not log secrets (API keys).
     */
    suspend fun sendMessage(request: ChatRequest): ChatResponse
}

enum class ProviderKind {
    CLOUD,
    LOCAL
}

data class ProviderCapabilities(
    val supportsStreaming: Boolean = false,
    val supportsToolCalls: Boolean = false,
    val supportsImageInput: Boolean = false,
    val isOnDevice: Boolean = false
)
