package com.aicore.core

import com.aicore.core.orchestrator.AiOrchestrator
import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import com.aicore.core.router.RoutingPolicy
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.CloudProviderType
import com.aicore.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AiOrchestratorTest {

    @Test
    fun sendUserMessage_savesUserAndAssistant_andReturnsAssistant() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(
                providerType = CloudProviderType.OPENROUTER,
                openRouterEndpoint = "https://openrouter.ai/api/v1",
                openRouterModel = "test-model",
                openRouterApiKey = "test-key",
                routingPolicy = RoutingPolicy.CLOUD_ONLY
            )
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider(id = "openai-compatible", responseText = "Hello back")
        val orchestrator = AiOrchestrator(
            providers = listOf(provider),
            settingsRepository = settings,
            memoryRepository = memory
        )

        val result = orchestrator.sendUserMessage("Hi there")

        assertEquals(ChatRole.ASSISTANT, result.role)
        assertEquals("Hello back", result.content)
        assertEquals(2, memory.messages.size)
        assertEquals(ChatRole.USER, memory.messages[0].role)
        assertEquals("Hi there", memory.messages[0].content)
        assertEquals(ChatRole.ASSISTANT, memory.messages[1].role)
        assertEquals("Hello back", memory.messages[1].content)
        assertEquals(1, provider.requests.size)
        assertEquals("test-model", provider.requests[0].model)
        assertEquals("https://openrouter.ai/api/v1", provider.requests[0].endpoint)
        assertEquals("test-key", provider.requests[0].apiKey)
    }

    @Test
    fun missingApiKey_throwsAndDoesNotSaveMessage() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(providerType = CloudProviderType.OPENROUTER, openRouterEndpoint = "https://api.example.com/v1", openRouterModel = "m", openRouterApiKey = "", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider(id = "openai-compatible", responseText = "ok")
        val orchestrator = AiOrchestrator(listOf(provider), settings, memory)

        try {
            orchestrator.sendUserMessage("Hi")
            fail("Expected MissingApiKey")
        } catch (e: ProviderException.MissingApiKey) {
            assertTrue(e.message!!.contains("API key"))
        }

        assertTrue(memory.messages.isEmpty())
        assertEquals(0, provider.requests.size)
    }

    @Test
    fun missingEndpoint_throwsClearError() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(providerType = CloudProviderType.OPENROUTER, openRouterEndpoint = "", openRouterModel = "m", openRouterApiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val orchestrator = AiOrchestrator(listOf(FakeCloudProvider(id = "openai-compatible", responseText = "ok")), settings, memory)

        try {
            orchestrator.sendUserMessage("Hi")
            fail("Expected MissingConfiguration")
        } catch (e: ProviderException.MissingConfiguration) {
            assertTrue(e.message!!.contains("Endpoint"))
        }
    }

    @Test
    fun providerFailure_preservesUserMessageAndPropagatesError() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(providerType = CloudProviderType.OPENROUTER, openRouterEndpoint = "https://api.example.com/v1", openRouterModel = "m", openRouterApiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider(id = "openai-compatible", throwOnSend = ProviderException.Network("offline"))
        val orchestrator = AiOrchestrator(listOf(provider), settings, memory)

        try {
            orchestrator.sendUserMessage("Hi")
            fail("Expected Network")
        } catch (e: ProviderException.Network) {
            assertEquals("offline", e.message)
        }

        assertEquals(1, memory.messages.size)
        assertEquals(ChatRole.USER, memory.messages[0].role)
    }

    @Test
    fun sendUserMessage_includesConversationHistory() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(providerType = CloudProviderType.OPENROUTER, openRouterEndpoint = "https://api.example.com/v1", openRouterModel = "m", openRouterApiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        memory.addMessage(ChatMessage(ChatRole.USER, " earlier ", 1L))
        memory.addMessage(ChatMessage(ChatRole.ASSISTANT, "prev answer", 2L))
        val provider = FakeCloudProvider(id = "openai-compatible", responseText = "next answer")
        val orchestrator = AiOrchestrator(listOf(provider), settings, memory)

        orchestrator.sendUserMessage("new question")

        val sentMessages = provider.requests.single().messages
        assertEquals(3, sentMessages.size)
        assertEquals(" earlier ", sentMessages[0].content)
        assertEquals("prev answer", sentMessages[1].content)
        assertEquals("new question", sentMessages[2].content)
    }

    @Test
    fun geminiProvider_selectedWhenProviderTypeIsGemini() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(
                providerType = CloudProviderType.GEMINI,
                geminiEndpoint = "https://generativelanguage.googleapis.com/v1beta",
                geminiModel = "gemini-4-hydrogen",
                geminiApiKey = "g-key",
                routingPolicy = RoutingPolicy.CLOUD_ONLY
            )
        )
        val memory = FakeMemoryRepository()
        val gemini = FakeCloudProvider(id = "gemini", responseText = "gemini ok")
        val openRouter = FakeCloudProvider(id = "openai-compatible", responseText = "openrouter ok")
        val orchestrator = AiOrchestrator(listOf(openRouter, gemini), settings, memory)

        val result = orchestrator.sendUserMessage("Hi")

        assertEquals("gemini ok", result.content)
        assertEquals(1, gemini.requests.size)
        assertEquals(0, openRouter.requests.size)
        assertEquals("gemini-4-hydrogen", gemini.requests.single().model)
    }

    @Test
    fun sendUserMessage_usesAnthropicProviderWhenSelected() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(
                providerType = CloudProviderType.ANTHROPIC,
                openRouterEndpoint = "https://api.anthropic.com",
                openRouterModel = "claude-3-5-haiku-latest",
                openRouterApiKey = "anthropic-key",
                routingPolicy = RoutingPolicy.CLOUD_ONLY
            )
        )
        val memory = FakeMemoryRepository()
        val openRouter = FakeCloudProvider(id = "openai-compatible", responseText = "wrong")
        val gemini = FakeCloudProvider(id = "gemini", responseText = "wrong")
        val anthropic = FakeCloudProvider(id = "anthropic", responseText = "hello from anthropic")
        val orchestrator = AiOrchestrator(listOf(openRouter, gemini, anthropic), settings, memory)

        val result = orchestrator.sendUserMessage("Hi")

        assertEquals("hello from anthropic", result.content)
        assertEquals(1, anthropic.requests.size)
        assertEquals(0, openRouter.requests.size)
        assertEquals(0, gemini.requests.size)
    }

    private class FakeCloudProvider(
        override val id: String,
        private val responseText: String = "",
        private val throwOnSend: ProviderException? = null
    ) : AiProvider {
        override val displayName: String = id
        override val kind: ProviderKind = ProviderKind.CLOUD
        val requests = mutableListOf<ChatRequest>()

        override fun capabilities(): ProviderCapabilities = ProviderCapabilities()

        override suspend fun sendMessage(request: ChatRequest): ChatResponse {
            requests += request
            throwOnSend?.let { throw it }
            return ChatResponse(ChatMessage(ChatRole.ASSISTANT, responseText, timestampMs = 999L))
        }
    }

    private class FakeSettingsRepository(initial: AppSettings) : SettingsRepository {
        private val state = MutableStateFlow(initial)

        override fun observeSettings(): Flow<AppSettings> = state

        override suspend fun getSettings(): AppSettings = state.value

        override suspend fun updateSettings(
            providerType: CloudProviderType?,
            openRouterEndpoint: String?,
            openRouterModel: String?,
            openRouterApiKey: String?,
            geminiEndpoint: String?,
            geminiModel: String?,
            geminiApiKey: String?,
            routingPolicy: RoutingPolicy?
        ) {
            val current = state.value
            state.value = current.copy(
                providerType = providerType ?: current.providerType,
                openRouterEndpoint = openRouterEndpoint ?: current.openRouterEndpoint,
                openRouterModel = openRouterModel ?: current.openRouterModel,
                openRouterApiKey = openRouterApiKey ?: current.openRouterApiKey,
                geminiEndpoint = geminiEndpoint ?: current.geminiEndpoint,
                geminiModel = geminiModel ?: current.geminiModel,
                geminiApiKey = geminiApiKey ?: current.geminiApiKey,
                routingPolicy = routingPolicy ?: current.routingPolicy
            )
        }
    }

    private class FakeMemoryRepository : MemoryRepository {
        val messages = mutableListOf<ChatMessage>()
        private val state = MutableStateFlow<List<ChatMessage>>(emptyList())

        override fun observeMessages(): Flow<List<ChatMessage>> = state

        override suspend fun getMessages(): List<ChatMessage> = messages.toList()

        override suspend fun addMessage(message: ChatMessage) {
            messages += message
            state.value = messages.toList()
        }

        override suspend fun clear() {
            messages.clear()
            state.value = emptyList()
        }
    }
}
