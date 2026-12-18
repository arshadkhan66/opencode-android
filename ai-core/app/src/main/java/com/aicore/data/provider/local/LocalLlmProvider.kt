package com.aicore.data.provider.local

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderKind

/**
 * Skeleton for future on-device inference (e.g., llama.cpp JNI or MediaPipe LLM Inference).
 * No local model runtime is bundled in v0.1.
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
}
