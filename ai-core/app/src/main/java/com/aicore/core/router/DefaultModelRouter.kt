package com.aicore.core.router

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ProviderKind

/**
 * Simple policy-based router.
 *
 * Phase 1: selects among registered providers by policy; does not hardcode a specific vendor.
 * Local provider remains a non-functional stub and will be selected only by local-preferred policies.
 */
class DefaultModelRouter : ModelRouter {
    override fun select(providers: List<AiProvider>, policy: RoutingPolicy): AiProvider? {
        if (providers.isEmpty()) return null

        val local = providers.firstOrNull { it.kind == ProviderKind.LOCAL }
        val cloud = providers.firstOrNull { it.kind == ProviderKind.CLOUD }

        return when (policy) {
            RoutingPolicy.LOCAL_ONLY -> local
            RoutingPolicy.CLOUD_ONLY -> cloud
            RoutingPolicy.HYBRID_PREFER_LOCAL -> local ?: cloud
            RoutingPolicy.HYBRID_PREFER_CLOUD -> cloud ?: local
        }
    }
}
