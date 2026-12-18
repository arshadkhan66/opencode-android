package com.aicore.core

import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.data.provider.cloud.GeminiProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class GeminiProviderTest {

    @Test
    fun successfulResponse_returnsAssistantText_andUsesGoogleApiKeyHeader() = runTest {
        var capturedRequest: HttpRequestData? = null
        val engine = MockEngine { request ->
            capturedRequest = request
            respond(
                content = """
                    {
                      "candidates": [
                        {
                          "content": {
                            "role": "model",
                            "parts": [ { "text": "Hello from Gemini" } ]
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val provider = GeminiProvider(mockClient(engine))

        val response = provider.sendMessage(request())

        assertEquals(ChatRole.ASSISTANT, response.message.role)
        assertEquals("Hello from Gemini", response.message.content)
        assertEquals("test-key", capturedRequest?.headers?.get("x-goog-api-key"))
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",
            capturedRequest?.url.toString()
        )
    }

    @Test
    fun missingApiKey_throwsMissingApiKey() = runTest {
        val provider = GeminiProvider(mockClient(MockEngine { respond("{}", HttpStatusCode.OK) }))
        try {
            provider.sendMessage(request(apiKey = ""))
            fail("Expected MissingApiKey")
        } catch (e: ProviderException.MissingApiKey) {
            assertTrue(e.message!!.contains("API key"))
        }
    }

    @Test
    fun authenticationFailure_throwsProviderRejected() = runTest {
        val provider = providerReturning(
            HttpStatusCode.Unauthorized,
            """{"error":{"message":"API key not valid","status":"UNAUTHENTICATED"}}"""
        )
        try {
            provider.sendMessage(request())
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Authentication failed"))
        }
    }

    @Test
    fun invalidModel_returnsNotFoundError() = runTest {
        val provider = providerReturning(
            HttpStatusCode.NotFound,
            """{"error":{"message":"models/unknown-model is not found","status":"NOT_FOUND"}}"""
        )
        try {
            provider.sendMessage(request(model = "unknown-model"))
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Model or endpoint not found"))
        }
    }

    @Test
    fun badRequest_returnsUsefulError() = runTest {
        val provider = providerReturning(
            HttpStatusCode.BadRequest,
            """{"error":{"message":"Invalid argument","status":"INVALID_ARGUMENT"}}"""
        )
        try {
            provider.sendMessage(request())
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Bad request"))
        }
    }

    @Test
    fun rateLimit_returnsUsefulError() = runTest {
        val provider = providerReturning(HttpStatusCode.TooManyRequests, """{"error":{"message":"quota"}}""")
        try {
            provider.sendMessage(request())
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Rate limited"))
        }
    }

    @Test
    fun serverError_returnsUsefulError() = runTest {
        val provider = providerReturning(HttpStatusCode.InternalServerError, """{"error":{"message":"boom"}}""")
        try {
            provider.sendMessage(request())
            fail("Expected ProviderRejected")
        } catch (e: ProviderException.ProviderRejected) {
            assertTrue(e.message!!.contains("Gemini server error (500)"))
        }
    }

    @Test
    fun networkFailure_throwsNetwork() = runTest {
        val engine = MockEngine { throw IOException("no route to host") }
        val provider = GeminiProvider(mockClient(engine))
        try {
            provider.sendMessage(request())
            fail("Expected Network")
        } catch (e: ProviderException.Network) {
            assertTrue(e.message!!.contains("Network"))
        }
    }

    @Test
    fun buildGenerateContentUrl_usesBaseEndpointAndModel() {
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",
            GeminiProvider.buildGenerateContentUrl(
                "https://generativelanguage.googleapis.com/v1beta",
                "gemini-4-hydrogen"
            )
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-4-hydrogen:generateContent",
            GeminiProvider.buildGenerateContentUrl(
                "https://generativelanguage.googleapis.com/v1beta/",
                "gemini-4-hydrogen"
            )
        )
    }

    @Test
    fun requestBody_mapsUserAssistantAndSystemRolesCorrectly() = runTest {
        var capturedBody = ""
        val engine = MockEngine { request ->
            capturedBody = (request.body as TextContent).text
            respond(
                content = """{"candidates":[{"content":{"role":"model","parts":[{"text":"ok"}]}}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        val provider = GeminiProvider(mockClient(engine))

        provider.sendMessage(
            ChatRequest(
                messages = listOf(
                    ChatMessage(ChatRole.SYSTEM, "Be helpful", 1L),
                    ChatMessage(ChatRole.USER, "Hi", 2L),
                    ChatMessage(ChatRole.ASSISTANT, "Hello", 3L),
                    ChatMessage(ChatRole.USER, "How are you?", 4L)
                ),
                model = "gemini-4-hydrogen",
                endpoint = "https://generativelanguage.googleapis.com/v1beta",
                apiKey = "test-key"
            )
        )

        assertTrue(capturedBody.contains("\"role\":\"user\",\"parts\":[{\"text\":\"System instruction: Be helpful\"}]"))
        assertTrue(capturedBody.contains("\"role\":\"user\",\"parts\":[{\"text\":\"Hi\"}]"))
        assertTrue(capturedBody.contains("\"role\":\"model\",\"parts\":[{\"text\":\"Hello\"}]"))
        assertTrue(capturedBody.contains("\"role\":\"user\",\"parts\":[{\"text\":\"How are you?\"}]"))
    }

    private fun request(
        endpoint: String = "https://generativelanguage.googleapis.com/v1beta",
        model: String = "gemini-4-hydrogen",
        apiKey: String = "test-key"
    ): ChatRequest {
        return ChatRequest(
            messages = listOf(ChatMessage(ChatRole.USER, "Hi", 1L)),
            model = model,
            endpoint = endpoint,
            apiKey = apiKey
        )
    }

    private fun providerReturning(status: HttpStatusCode, body: String): GeminiProvider {
        val engine = MockEngine {
            respond(
                content = body,
                status = status,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }
        return GeminiProvider(mockClient(engine))
    }

    private fun mockClient(engine: MockEngine): HttpClient {
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(GeminiProvider.json)
            }
            expectSuccess = false
        }
    }
}
