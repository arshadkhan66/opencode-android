package com.aicore.core

import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.data.provider.cloud.OpenAiCompatibleProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class OpenAiCompatibleProviderTest {

    @Test
    fun missingApiKey_throwsMissingApiKey() = runTest {
        val provider = providerReturning(HttpStatusCode.OK, """{}""")
        try {
            provider.sendMessage(request(apiKey = ""))
            fail("Expected MissingApiKey")
        } catch (e: ProviderException.MissingApiKey) {
            assertTrue(e.message!!.contains("API key"))
        }
    }

    @Test
    fun missingEndpoint_throwsMissingConfiguration() = runTest {
        val provider = providerReturning(HttpStatusCode.OK, """{}""")
        try {
            provider.sendMessage(request(endpoint = ""))
            fail("Expected MissingConfiguration")
        } catch (e: ProviderException.MissingConfiguration) {
            assertTrue(e.message!!.contains("Endpoint"))
        }
    }

    @Test
    fun missingModel_throwsMissingConfiguration() = runTest {
        val provider = providerReturning(HttpStatusCode.OK, """{}""")
        try {
            provider.sendMessage(request(model = ""))
            fail("Expected MissingConfiguration")
        } catch (e: ProviderException.MissingConfiguration) {
            assertTrue(e.message!!.contains("Model"))
        }
    }

    @Test
    fun successfulResponse_returnsAssistantMessage() = runTest {
        val provider = providerReturning(
            HttpStatusCode.OK,
            """
            {
              "choices": [
                { "message": { "role": "assistant", "content": "Hello from AI Core" } }
              ]
            }
            """.trimIndent()
        )

        val response = provider.sendMessage(request())

        assertEquals(ChatRole.ASSISTANT, response.message.role)
        assertEquals("Hello from AI Core", response.message.content)
    }

    @Test
    fun invalidJson_throwsInvalidResponse() = runTest {
        val provider = providerReturning(HttpStatusCode.OK, "not-json")
        try {
            provider.sendMessage(request())
            fail("Expected InvalidResponse")
        } catch (e: ProviderException.InvalidResponse) {
            assertTrue(e.message!!.contains("invalid response"))
        }
    }

    @Test
    fun unauthorized_throwsProviderRejectedWithHelpfulMessage() = runTest {
        val provider = providerReturning(HttpStatusCode.Unauthorized, """{"error":{"message":"bad key"}}""")
        try {
            provider.sendMessage(request())
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Authentication failed"))
        }
    }

    @Test
    fun networkFailure_throwsNetwork() = runTest {
        val engine = MockEngine { throw IOException("no route to host") }
        val provider = OpenAiCompatibleProvider(mockClient(engine))
        try {
            provider.sendMessage(request())
            fail("Expected Network")
        } catch (e: ProviderException.Network) {
            assertTrue(e.message!!.contains("Network"))
        }
    }

    @Test
    fun buildChatCompletionsUrl_normalizesBaseAndFullUrls() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            OpenAiCompatibleProvider.buildChatCompletionsUrl("https://api.example.com/v1")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            OpenAiCompatibleProvider.buildChatCompletionsUrl("https://api.example.com/v1/")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            OpenAiCompatibleProvider.buildChatCompletionsUrl("https://api.example.com/v1/chat/completions")
        )
    }

    private fun request(
        endpoint: String = "https://api.example.com/v1",
        model: String = "test-model",
        apiKey: String = "test-key"
    ): ChatRequest {
        return ChatRequest(
            messages = listOf(ChatMessage(ChatRole.USER, "Hi", 1L)),
            model = model,
            endpoint = endpoint,
            apiKey = apiKey
        )
    }

    private fun providerReturning(status: HttpStatusCode, body: String): OpenAiCompatibleProvider {
        val engine = MockEngine {
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        return OpenAiCompatibleProvider(mockClient(engine))
    }

    private fun mockClient(engine: MockEngine): HttpClient {
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(OpenAiCompatibleProvider.json)
            }
            expectSuccess = false
        }
    }
}
