package com.aicore.core

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import com.aicore.data.connection.ConnectionTester
import com.aicore.data.connection.ProviderConnection
import com.aicore.data.connection.ProviderType
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.CloudProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTesterTest {

    @Test
    fun missingApiKey_returnsClearFailure() = runTest {
        val tester = ConnectionTester(listOf(FakeProvider("openai-compatible")))
        val result = tester.test(
            AppSettings(
                providerType = CloudProviderType.OPENROUTER,
                openRouterEndpoint = "https://openrouter.ai/api/v1",
                openRouterModel = "model",
                openRouterApiKey = ""
            )
        )
        assertFalse(result.success)
        assertTrue(result.message.contains("API key"))
    }

    @Test
    fun successfulReply_returnsSuccess() = runTest {
        val tester = ConnectionTester(listOf(FakeProvider("openai-compatible", reply = "OK")))
        val result = tester.test(
            AppSettings(
                providerType = CloudProviderType.OPENROUTER,
                openRouterEndpoint = "https://openrouter.ai/api/v1",
                openRouterModel = "model",
                openRouterApiKey = "key"
            )
        )
        assertTrue(result.success)
        assertTrue(result.message.contains("Connected"))
    }

    @Test
    fun providerRejected_returnsUsefulMessage() = runTest {
        val tester = ConnectionTester(listOf(FakeProvider("openai-compatible", error = ProviderException.ProviderRejected("Authentication failed. Check your API key."))))
        val result = tester.test(
            AppSettings(
                providerType = CloudProviderType.OPENROUTER,
                openRouterEndpoint = "https://openrouter.ai/api/v1",
                openRouterModel = "model",
                openRouterApiKey = "key"
            )
        )
        assertFalse(result.success)
        assertTrue(result.message.contains("Authentication failed"))
    }

    @Test
    fun localNetworkProfile_doesNotRequireApiKey() = runTest {
        val tester = ConnectionTester(listOf(FakeProvider("openai-compatible", reply = "OK")))
        val result = tester.test(
            ProviderConnection(
                id = "ollama-1",
                providerType = ProviderType.OLLAMA,
                name = "Ollama",
                endpoint = "http://127.0.0.1:11434/v1",
                model = "llama3.2",
                apiKey = ""
            )
        )
        assertTrue(result.success)
    }

    private class FakeProvider(
        override val id: String,
        private val reply: String = "",
        private val error: ProviderException? = null
    ) : AiProvider {
        override val displayName: String = id
        override val kind: ProviderKind = ProviderKind.CLOUD
        override fun capabilities(): ProviderCapabilities = ProviderCapabilities()
        override suspend fun sendMessage(request: ChatRequest): ChatResponse {
            error?.let { throw it }
            return ChatResponse(ChatMessage(ChatRole.ASSISTANT, reply, 0L))
        }
    }
}
