package com.aicore.di

import android.content.Context
import com.aicore.core.orchestrator.AiOrchestrator
import com.aicore.core.provider.AiProvider
import com.aicore.data.connection.ConnectionTester
import com.aicore.data.memory.AiCoreDatabase
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.memory.RoomMemoryRepository
import com.aicore.data.provider.cloud.AnthropicProvider
import com.aicore.data.provider.cloud.GeminiProvider
import com.aicore.data.provider.cloud.OpenAiCompatibleProvider
import com.aicore.data.provider.local.LocalLlmProvider
import com.aicore.data.settings.SecureSettingsRepository
import com.aicore.data.settings.SettingsRepository

/**
 * Simple manual DI container.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: AiCoreDatabase by lazy { AiCoreDatabase.create(appContext) }

    val settingsRepository: SecureSettingsRepository by lazy {
        SecureSettingsRepository(appContext)
    }

    val memoryRepository: MemoryRepository by lazy {
        RoomMemoryRepository(database.chatMessageDao())
    }

    private val providers: List<AiProvider> by lazy {
        listOf(
            OpenAiCompatibleProvider(),
            GeminiProvider(),
            AnthropicProvider(),
            LocalLlmProvider()
        )
    }

    val orchestrator: AiOrchestrator by lazy {
        AiOrchestrator(
            providers = providers,
            settingsRepository = settingsRepository,
            memoryRepository = memoryRepository
        )
    }

    val connectionTester: ConnectionTester by lazy {
        ConnectionTester(providers = providers)
    }
}
