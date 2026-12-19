package com.aicore.core

import com.aicore.data.connection.ConnectionSettings
import com.aicore.data.connection.ProviderCategory
import com.aicore.data.connection.ProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionModelsTest {

    @Test
    fun defaultConnections_includeOpenRouterAndGemini() {
        val defaults = ConnectionSettings.defaultConnections()
        assertEquals(2, defaults.size)
        assertTrue(defaults.any { it.providerType == ProviderType.OPENROUTER && it.isActive })
        assertTrue(defaults.any { it.providerType == ProviderType.GEMINI && it.model == "gemini-4-hydrogen" })
    }

    @Test
    fun localNetworkProviders_doNotRequireApiKey() {
        val conn = ConnectionSettings.defaultConnections().first().copy(providerType = ProviderType.OLLAMA, apiKey = "")
        assertEquals(ProviderCategory.LOCAL_NETWORK, conn.category)
        assertFalse(conn.requiresApiKey)
    }

    @Test
    fun cloudProviders_requireApiKey() {
        val conn = ConnectionSettings.defaultConnections().first().copy(providerType = ProviderType.OPENAI, apiKey = "")
        assertEquals(ProviderCategory.CLOUD, conn.category)
        assertTrue(conn.requiresApiKey)
    }

    @Test
    fun activeConnection_usesActiveIdAndFallsBackSafely() {
        val defaults = ConnectionSettings.defaultConnections().map { it.copy(isActive = false) }
        val custom = com.aicore.data.connection.ProviderConnection(
            id = "custom-1",
            providerType = ProviderType.OPENAI,
            name = "OpenAI",
            endpoint = "https://api.openai.com/v1",
            model = "gpt-4o-mini",
            isActive = true
        )
        val settings = ConnectionSettings(
            activeConnectionId = "custom-1",
            connections = defaults + custom
        )
        assertEquals("custom-1", settings.activeConnection().id)

        val missing = settings.copy(activeConnectionId = "missing")
        // Falls back to a connection marked active, then first.
        assertEquals("custom-1", missing.activeConnection().id)
    }
}
