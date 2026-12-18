package com.aicore.data.provider.cloud

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderKind

/**
 * Skeleton for the first real cloud provider (generic OpenAI-compatible API).
 * Network/config/streaming implementation is added in Phase 2.
 * Endpoint and API key are supplied by user settings at runtime; never hardcoded.
 */
class OpenAiCompatibleProvider : AiProvider {
    override val id: String = "openai-compatible"
    override val displayName: String = "OpenAI-Compatible (Cloud)"
    override val kind: ProviderKind = ProviderKind.CLOUD

    override fun capabilities(): ProviderCapabilities = ProviderCapabilities(
        supportsStreaming = true,
        supportsToolCalls = true,
        supportsImageInput = false,
        isOnDevice = false
    )
}
