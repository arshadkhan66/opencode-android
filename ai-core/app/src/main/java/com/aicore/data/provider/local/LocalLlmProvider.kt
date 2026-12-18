package com.aicore.data.provider.local

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind

/**
 * Stub for future on-device inference (e.g., llama.cpp JNI or MediaPipe LLM Inference).
 * Intentionally non-functional in Phase 1.
 */
class LocalLlmProvider : AiProvider {
    override val id: String = "local-llm"
    override val displayName: String = "Local LLM (On-device)"
    override val kind: ProviderKind = ProviderKind.LOCAL

    override fun capabilities(): ProviderCapabilities = ProviderCapabilities(
        supportsStreaming = false,
        supportsToolCalls = false,
        supportsImageInput = false,
        isOnDevice = true
    )

    override suspend fun sendMessage(request: ChatRequest): ChatResponse {
        throw ProviderException.MissingConfiguration(
            "Local LLM is not configured yet. Select a cloud provider or configure a local model in a future phase."
        )
    }
}
