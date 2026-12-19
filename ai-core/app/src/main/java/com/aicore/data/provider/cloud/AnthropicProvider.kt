package com.aicore.data.provider.cloud

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatResponse
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderCapabilities
import com.aicore.core.provider.ProviderException
import com.aicore.core.provider.ProviderKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Anthropic Messages API adapter.
 * Uses x-api-key auth and anthropic-version header.
 */
class AnthropicProvider(
    private val client: HttpClient = defaultClient()
) : AiProvider {

    override val id: String = "anthropic"
    override val displayName: String = "Anthropic"
    override val kind: ProviderKind = ProviderKind.CLOUD

    override fun capabilities(): ProviderCapabilities = ProviderCapabilities(
        supportsStreaming = false,
        supportsToolCalls = false,
        supportsImageInput = false,
        isOnDevice = false
    )

    override suspend fun sendMessage(request: ChatRequest): ChatResponse {
        val endpoint = request.endpoint.trim()
        val model = request.model.trim()
        val apiKey = request.apiKey.trim()

        if (endpoint.isBlank()) throw ProviderException.MissingConfiguration("Anthropic endpoint is missing. Set it in Settings.")
        if (model.isBlank()) throw ProviderException.MissingConfiguration("Anthropic model is missing. Set it in Settings.")
        if (apiKey.isBlank()) throw ProviderException.MissingApiKey("Anthropic API key is missing. Add it in Settings.")

        val url = buildMessagesUrl(endpoint)
        val system = request.messages.filter { it.role == ChatRole.SYSTEM }.joinToString("\n\n") { it.content }.ifBlank { null }
        val messages = request.messages.filter { it.role != ChatRole.SYSTEM }.map { it.toAnthropicMessage() }

        val response: HttpResponse = try {
            client.post(url) {
                contentType(ContentType.Application.Json)
                header("x-api-key", apiKey)
                header("anthropic-version", "2023-06-01")
                setBody(
                    AnthropicRequest(
                        model = model,
                        max_tokens = 1024,
                        system = system,
                        messages = messages
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ProviderException.Network("Anthropic request timed out. Check the endpoint or try again.", e)
        } catch (e: IOException) {
            throw ProviderException.Network("Could not reach Anthropic. Check your connection and endpoint.", e)
        } catch (e: Exception) {
            throw ProviderException.Network("Network error while contacting Anthropic.", e)
        }

        val rawBody = try { response.bodyAsText() } catch (_: Exception) { "" }
        if (!response.status.isSuccess()) {
            val serverMessage = extractServerError(rawBody)
            val message = when (response.status.value) {
                401, 403 -> "Authentication failed. Check your Anthropic API key."
                404 -> "Anthropic endpoint/model was not found. Check the API URL and model name."
                429 -> "Anthropic rate limit/quota exceeded. Try again later."
                400 -> "Anthropic rejected the request. ${serverMessage ?: "Check model name and request."}"
                in 500..599 -> "Anthropic server error (${response.status.value}). Try again later."
                else -> "Anthropic request failed (${response.status.value}). ${serverMessage ?: ""}".trim()
            }
            throw ProviderException.ProviderRejected(message)
        }

        val parsed = try {
            json.decodeFromString(AnthropicResponse.serializer(), rawBody)
        } catch (e: Exception) {
            throw ProviderException.InvalidResponse("Anthropic returned an unreadable response.", e)
        }

        val content = parsed.content.orEmpty()
            .filter { it.type == "text" }
            .mapNotNull { it.text?.takeIf(String::isNotBlank) }
            .joinToString("\n")
            .trim()
        if (content.isBlank()) {
            throw ProviderException.InvalidResponse("Anthropic returned no message content.")
        }

        return ChatResponse(
            message = ChatMessage(
                role = ChatRole.ASSISTANT,
                content = content
            )
        )
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

        fun defaultClient(): HttpClient = HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            expectSuccess = false
        }

        fun buildMessagesUrl(endpoint: String): String {
            val trimmed = endpoint.trim().trimEnd('/')
            return when {
                trimmed.endsWith("/v1/messages") -> trimmed
                trimmed.endsWith("/messages") -> trimmed
                trimmed.endsWith("/v1") -> "$trimmed/messages"
                else -> "$trimmed/v1/messages"
            }
        }

        internal fun extractServerError(rawBody: String): String? {
            return try {
                val err = json.decodeFromString(AnthropicErrorEnvelope.serializer(), rawBody)
                err.error?.message?.takeIf { it.isNotBlank() }?.take(200)
            } catch (_: Exception) {
                null
            }
        }

        private fun ChatMessage.toAnthropicMessage(): AnthropicMessage {
            val role = when (role) {
                ChatRole.USER, ChatRole.SYSTEM -> "user"
                ChatRole.ASSISTANT -> "assistant"
            }
            return AnthropicMessage(role = role, content = content)
        }
    }
}

@Serializable
internal data class AnthropicRequest(
    val model: String,
    val max_tokens: Int,
    val system: String? = null,
    val messages: List<AnthropicMessage>
)

@Serializable
internal data class AnthropicMessage(val role: String, val content: String)

@Serializable
internal data class AnthropicResponse(val content: List<AnthropicContentBlock>? = null)

@Serializable
internal data class AnthropicContentBlock(val type: String? = null, val text: String? = null)

@Serializable
internal data class AnthropicErrorEnvelope(val error: AnthropicError? = null)

@Serializable
internal data class AnthropicError(val message: String? = null)
