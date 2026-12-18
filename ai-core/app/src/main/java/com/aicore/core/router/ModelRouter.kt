package com.aicore.core.router

import com.aicore.core.provider.AiProvider

/**
 * Selects the appropriate provider/model based on routing policy.
 * Hybrid local/cloud routing will be implemented in later phases.
 */
interface ModelRouter {
    fun select(providers: List<AiProvider>, policy: RoutingPolicy): AiProvider?
}

enum class RoutingPolicy {
    LOCAL_ONLY,
    CLOUD_ONLY,
    HYBRID_PREFER_LOCAL,
    HYBRID_PREFER_CLOUD
}
