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
import com.aicore.core.router.DefaultModelRouter
import com.aicore.data.memory.MemoryRepository
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.SettingsRepository
import com.aicore.core.router.RoutingPolicy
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
                endpoint = "https://api.example.com/v1",
                model = "test-model",
                apiKey = "test-key",
                routingPolicy = RoutingPolicy.CLOUD_ONLY
            )
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider(
            responseText = "Hello back"
        )
        val orchestrator = AiOrchestrator(
            providers = listOf(provider),
            router = DefaultModelRouter(),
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
        assertEquals("https://api.example.com/v1", provider.requests[0].endpoint)
        assertEquals("test-key", provider.requests[0].apiKey)
    }

    @Test
    fun missingApiKey_throwsAndDoesNotSaveMessage() = runTest {
        val settings = FakeSettingsRepository(
            AppSettings(endpoint = "https://api.example.com/v1", model = "m", apiKey = "", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider("ok")
        val orchestrator = AiOrchestrator(listOf(provider), DefaultModelRouter(), settings, memory)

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
            AppSettings(endpoint = "", model = "m", apiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val orchestrator = AiOrchestrator(listOf(FakeCloudProvider("ok")), DefaultModelRouter(), settings, memory)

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
            AppSettings(endpoint = "https://api.example.com/v1", model = "m", apiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        val provider = FakeCloudProvider(throwOnSend = ProviderException.Network("offline"))
        val orchestrator = AiOrchestrator(listOf(provider), DefaultModelRouter(), settings, memory)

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
            AppSettings(endpoint = "https://api.example.com/v1", model = "m", apiKey = "k", routingPolicy = RoutingPolicy.CLOUD_ONLY)
        )
        val memory = FakeMemoryRepository()
        memory.addMessage(ChatMessage(ChatRole.USER, " earlier ", 1L))
        memory.addMessage(ChatMessage(ChatRole.ASSISTANT, "prev answer", 2L))
        val provider = FakeCloudProvider("next answer")
        val orchestrator = AiOrchestrator(listOf(provider), DefaultModelRouter(), settings, memory)

        orchestrator.sendUserMessage("new question")

        val sentMessages = provider.requests.single().messages
        assertEquals(3, sentMessages.size)
        assertEquals(" earlier ", sentMessages[0].content)
        assertEquals("prev answer", sentMessages[1].content)
        assertEquals("new question", sentMessages[2].content)
    }

    private class FakeCloudProvider(
        private val responseText: String = "",
        private val throwOnSend: ProviderException? = null
    ) : AiProvider {
        override val id: String = "fake-cloud"
        override val displayName: String = "Fake Cloud"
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
            endpoint: String?,
            model: String?,
            apiKey: String?,
            routingPolicy: RoutingPolicy?
        ) {
            val current = state.value
            state.value = current.copy(
                endpoint = endpoint ?: current.endpoint,
                model = model ?: current.model,
                apiKey = apiKey ?: current.apiKey,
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
