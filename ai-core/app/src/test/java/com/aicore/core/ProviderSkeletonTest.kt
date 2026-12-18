package com.aicore.core

import com.aicore.core.permissions.PermissionDecision
import com.aicore.core.permissions.Sensitivity
import com.aicore.core.provider.ProviderKind
import com.aicore.core.router.RoutingPolicy
import com.aicore.core.tools.ToolCategory
import com.aicore.data.provider.cloud.GeminiProvider
import com.aicore.data.provider.cloud.OpenAiCompatibleProvider
import com.aicore.data.provider.local.LocalLlmProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSkeletonTest {

    @Test
    fun cloudProvider_isConfiguredAsCloud_andNotOnDevice() {
        val provider = OpenAiCompatibleProvider()

        assertEquals("openai-compatible", provider.id)
        assertEquals(ProviderKind.CLOUD, provider.kind)
        assertFalse(provider.capabilities().isOnDevice)
        assertFalse(provider.capabilities().supportsStreaming)
    }

    @Test
    fun geminiProvider_isConfiguredAsCloud_andNotOnDevice() {
        val provider = GeminiProvider()

        assertEquals("gemini", provider.id)
        assertEquals(ProviderKind.CLOUD, provider.kind)
        assertFalse(provider.capabilities().isOnDevice)
        assertFalse(provider.capabilities().supportsStreaming)
    }

    @Test
    fun localProvider_isConfiguredAsOnDevice() {
        val provider = LocalLlmProvider()

        assertEquals("local-llm", provider.id)
        assertEquals(ProviderKind.LOCAL, provider.kind)
        assertTrue(provider.capabilities().isOnDevice)
    }

    @Test
    fun routingPolicies_includeHybridAndLocalOnly() {
        val policies = RoutingPolicy.values().toSet()

        assertTrue(policies.contains(RoutingPolicy.LOCAL_ONLY))
        assertTrue(policies.contains(RoutingPolicy.HYBRID_PREFER_LOCAL))
        assertTrue(policies.contains(RoutingPolicy.HYBRID_PREFER_CLOUD))
        assertTrue(policies.contains(RoutingPolicy.CLOUD_ONLY))
    }

    @Test
    fun permissionDecisions_includeExplicitApproval() {
        val decisions = PermissionDecision.values().toSet()

        assertTrue(decisions.contains(PermissionDecision.REQUIRE_APPROVAL))
        assertTrue(decisions.contains(PermissionDecision.DENY))
        assertTrue(decisions.contains(PermissionDecision.ALLOW))
        assertEquals(3, Sensitivity.values().size)
    }

    @Test
    fun toolCategories_coverPlannedMediaTools() {
        val categories = ToolCategory.values().toSet()

        assertTrue(categories.contains(ToolCategory.MEDIA_IMAGE))
        assertTrue(categories.contains(ToolCategory.MEDIA_AUDIO))
        assertTrue(categories.contains(ToolCategory.MEDIA_3D))
        assertTrue(categories.contains(ToolCategory.MEDIA_VIDEO))
    }
}
