package com.aicore.core

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderKind
import com.aicore.core.router.DefaultModelRouter
import com.aicore.core.router.RoutingPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultModelRouterTest {

    private val cloud = FakeProvider("cloud", ProviderKind.CLOUD)
    private val local = FakeProvider("local", ProviderKind.LOCAL)
    private val router = DefaultModelRouter()

    @Test
    fun cloudOnly_selectsCloud() {
        val selected = router.select(listOf(local, cloud), RoutingPolicy.CLOUD_ONLY)
        assertEquals("cloud", selected?.id)
    }

    @Test
    fun localOnly_selectsLocal() {
        val selected = router.select(listOf(local, cloud), RoutingPolicy.LOCAL_ONLY)
        assertEquals("local", selected?.id)
    }

    @Test
    fun hybridPreferCloud_selectsCloudWhenPresent() {
        val selected = router.select(listOf(local, cloud), RoutingPolicy.HYBRID_PREFER_CLOUD)
        assertEquals("cloud", selected?.id)
    }

    @Test
    fun hybridPreferLocal_selectsLocalWhenPresent() {
        val selected = router.select(listOf(local, cloud), RoutingPolicy.HYBRID_PREFER_LOCAL)
        assertEquals("local", selected?.id)
    }

    @Test
    fun hybridPreferCloud_fallsBackToLocal() {
        val selected = router.select(listOf(local), RoutingPolicy.HYBRID_PREFER_CLOUD)
        assertEquals("local", selected?.id)
    }

    @Test
    fun cloudOnly_returnsNullWhenNoCloud() {
        val selected = router.select(listOf(local), RoutingPolicy.CLOUD_ONLY)
        assertNull(selected)
    }

    @Test
    fun emptyProviders_returnsNull() {
        val selected = router.select(emptyList(), RoutingPolicy.CLOUD_ONLY)
        assertNull(selected)
    }

    private class FakeProvider(
        override val id: String,
        override val kind: ProviderKind
    ) : AiProvider {
        override val displayName: String = id
        override fun capabilities(): ProviderCapabilities = ProviderCapabilities()
        override suspend fun sendMessage(request: ChatRequest): ChatResponse {
            throw UnsupportedOperationException("Not used in router tests")
        }
    }
}
