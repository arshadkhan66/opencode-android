package com.aicore.core

import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.data.provider.cloud.AnthropicProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnthropicProviderTest {

    @Test
    fun sendMessage_parsesContent() = runTest {
        val engine = MockEngine { request ->
            assertEquals("test-key", request.headers["x-api-key"])
            assertEquals("2023-06-01", request.headers["anthropic-version"])
            respond(
                content = """{"content":[{"type":"text","text":"Hello from Claude"}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val provider = AnthropicProvider(client(engine))
        val response = provider.sendMessage(
            ChatRequest(
                messages = listOf(ChatMessage(ChatRole.USER, "Hi", 1L)),
                model = "claude-3-5-haiku-latest",
                endpoint = "https://api.anthropic.com",
                apiKey = "test-key"
            )
        )
        assertEquals("Hello from Claude", response.message.content)
    }

    @Test
    fun sendMessage_mapsAuthError() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"error":{"message":"invalid x-api-key"}}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val provider = AnthropicProvider(client(engine))
        val err = runCatching {
            provider.sendMessage(
                ChatRequest(
                    messages = listOf(ChatMessage(ChatRole.USER, "Hi", 1L)),
                    model = "claude-3-5-haiku-latest",
                    endpoint = "https://api.anthropic.com",
                    apiKey = "bad-secret-key"
                )
            )
        }.exceptionOrNull()
        assertTrue(err is ProviderException.ProviderRejected)
        val msg = err?.message.orEmpty()
        assertTrue(msg.contains("Authentication"))
        assertTrue(!msg.contains("bad-secret-key"))
    }

    @Test
    fun buildMessagesUrl_normalizes() {
        assertEquals("https://api.anthropic.com/v1/messages", AnthropicProvider.buildMessagesUrl("https://api.anthropic.com"))
        assertEquals("https://api.anthropic.com/v1/messages", AnthropicProvider.buildMessagesUrl("https://api.anthropic.com/v1"))
    }

    private fun client(engine: MockEngine): HttpClient = HttpClient(engine) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }
}
