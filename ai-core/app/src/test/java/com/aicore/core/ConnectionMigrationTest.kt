package com.aicore.core

import com.aicore.data.connection.ConnectionSettings
import com.aicore.data.connection.ProviderType
import com.aicore.data.settings.SecureSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionMigrationTest {

    @Test
    fun migrateLegacyState_mapsOpenRouterSettingsAndActiveProvider() {
        val state = SecureSettingsRepository.migrateLegacyState(
            providerType = "OPENROUTER",
            openRouterEndpoint = "https://openrouter.ai/api/v1",
            openRouterModel = "openai/gpt-4o-mini",
            geminiEndpoint = "",
            geminiModel = "",
            hasAny = true
        )

        assertEquals(ConnectionSettings.DEFAULT_OPENROUTER_ID, state.activeId)
        val openRouter = state.connections.first { it.id == ConnectionSettings.DEFAULT_OPENROUTER_ID }
        val gemini = state.connections.first { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
        assertEquals("https://openrouter.ai/api/v1", openRouter.endpoint)
        assertEquals("openai/gpt-4o-mini", openRouter.model)
        assertTrue(openRouter.isActive)
        assertFalse(gemini.isActive)
        assertEquals("gemini-4-hydrogen", gemini.model)
    }

    @Test
    fun migrateLegacyState_preservesGeminiSelectionAndModel() {
        val state = SecureSettingsRepository.migrateLegacyState(
            providerType = "GEMINI",
            openRouterEndpoint = "https://openrouter.ai/api/v1",
            openRouterModel = "old-model",
            geminiEndpoint = "https://generativelanguage.googleapis.com/v1beta",
            geminiModel = "gemini-4-hydrogen",
            hasAny = true
        )

        assertEquals(ConnectionSettings.DEFAULT_GEMINI_ID, state.activeId)
        val gemini = state.connections.first { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
        assertTrue(gemini.isActive)
        assertEquals("gemini-4-hydrogen", gemini.model)
    }

    @Test
    fun migrateApiKeys_mapsLegacyKeysWithoutOverwritingNewKeys() {
        val mapped = SecureSettingsRepository.migrateApiKeys(
            mapOf(
                "api_key" to "legacy-openrouter-key",
                "gemini_api_key" to "legacy-gemini-key",
                "conn_api_key_${ConnectionSettings.DEFAULT_OPENROUTER_ID}" to "new-openrouter-key",
                "conn_api_key_custom" to "custom-key"
            )
        )

        assertEquals("new-openrouter-key", mapped[SecureSettingsRepository.apiKeyKey(ConnectionSettings.DEFAULT_OPENROUTER_ID)])
        assertEquals("legacy-gemini-key", mapped[SecureSettingsRepository.apiKeyKey(ConnectionSettings.DEFAULT_GEMINI_ID)])
        assertEquals("custom-key", mapped["conn_api_key_custom"])
    }

    @Test
    fun migrateApiKeys_keepsKeysIsolatedPerConnectionId() {
        val mapped = SecureSettingsRepository.migrateApiKeys(
            mapOf(
                "conn_api_key_conn-a" to "key-a",
                "conn_api_key_conn-b" to "key-b"
            )
        )

        assertEquals("key-a", mapped[SecureSettingsRepository.apiKeyKey("conn-a")])
        assertEquals("key-b", mapped[SecureSettingsRepository.apiKeyKey("conn-b")])
        assertEquals(null, mapped[SecureSettingsRepository.apiKeyKey("conn-c")])
    }
}
