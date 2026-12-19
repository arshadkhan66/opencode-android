package com.aicore.di

import android.content.Context
import com.aicore.core.event.CoreEvent
import com.aicore.core.event.CoreEventBus
import com.aicore.core.orchestrator.AiOrchestrator
import com.aicore.core.provider.AiProvider
import com.aicore.core.registry.ProviderRegistry
import com.aicore.core.tool.CalculatorTool
import com.aicore.core.tool.CurrentTimeTool
import com.aicore.core.tool.ToolExecutor
import com.aicore.core.tool.ToolRegistry
import com.aicore.data.connection.ConnectionTester
import com.aicore.data.memory.AiCoreDatabase
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.memory.RoomMemoryRepository
import com.aicore.data.provider.cloud.AnthropicProvider
import com.aicore.data.provider.cloud.GeminiProvider
import com.aicore.data.provider.cloud.OpenAiCompatibleProvider
import com.aicore.data.provider.local.LocalLlmProvider
import com.aicore.data.settings.SecureSettingsRepository

/**
 * Simple manual DI container / composition root.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: AiCoreDatabase by lazy { AiCoreDatabase.create(appContext) }

    val eventBus: CoreEventBus by lazy { CoreEventBus() }

    val settingsRepository: SecureSettingsRepository by lazy {
        SecureSettingsRepository(appContext)
    }

    val memoryRepository: MemoryRepository by lazy {
        RoomMemoryRepository(database.chatMessageDao())
    }

    val providerRegistry: ProviderRegistry by lazy {
        ProviderRegistry(
            listOf(
                OpenAiCompatibleProvider(),
                GeminiProvider(),
                AnthropicProvider(),
                LocalLlmProvider()
            )
        ).also { registry ->
            registry.all().forEach { eventBus.publish(CoreEvent.ProviderRegistered(it.id)) }
        }
    }

    val toolRegistry: ToolRegistry by lazy {
        ToolRegistry(listOf(CalculatorTool(), CurrentTimeTool())).also { registry ->
            registry.list().forEach { eventBus.publish(CoreEvent.ToolRegistered(it.id)) }
        }
    }

    val toolExecutor: ToolExecutor by lazy {
        ToolExecutor(toolRegistry = toolRegistry, eventBus = eventBus)
    }

    val orchestrator: AiOrchestrator by lazy {
        AiOrchestrator(
            providerRegistry = providerRegistry,
            settingsRepository = settingsRepository,
            memoryRepository = memoryRepository,
            eventBus = eventBus
        )
    }

    val connectionTester: ConnectionTester by lazy {
        ConnectionTester(providers = providerRegistry.all())
    }
}
