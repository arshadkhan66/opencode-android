package com.aicore.core.registry

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderRegistryTest {

    @Test
    fun registerGetAndReplaceById() {
        val registry = ProviderRegistry(listOf(FakeProvider("a")))
        assertEquals("a", registry.get("a")?.id)

        registry.register(FakeProvider("b"))
        registry.register(FakeProvider("a"))
        assertEquals(listOf("a", "b"), registry.all().map { it.id })
        assertNull(registry.get("missing"))
    }

    private class FakeProvider(override val id: String) : AiProvider {
        override val displayName: String = id
        override val kind: ProviderKind = ProviderKind.CLOUD
        override fun capabilities(): ProviderCapabilities = ProviderCapabilities()
        override suspend fun sendMessage(request: ChatRequest): ChatResponse = error("unused")
    }
}
