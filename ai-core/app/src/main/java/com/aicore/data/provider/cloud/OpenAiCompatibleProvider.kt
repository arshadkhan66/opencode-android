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
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Generic OpenAI-compatible chat-completions provider.
 *
 * Endpoint/model/API key are supplied by user settings at runtime.
 * Never hardcode or log secrets.
 */
class OpenAiCompatibleProvider(
    private val client: HttpClient = defaultHttpClient()
) : AiProvider {
    override val id: String = "openai-compatible"
    override val displayName: String = "OpenAI-Compatible (Cloud)"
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
        val apiKey = request.apiKey

        if (apiKey.isBlank()) throw ProviderException.MissingApiKey()
        if (endpoint.isBlank()) throw ProviderException.MissingConfiguration("Endpoint is missing. Add it in Settings.")
        if (model.isBlank()) throw ProviderException.MissingConfiguration("Model is missing. Add it in Settings.")

        val url = buildChatCompletionsUrl(endpoint)
        val payload = OpenAiChatRequest(
            model = model,
            messages = request.messages.map { it.toDto() },
            stream = false
        )

        val response: HttpResponse = try {
            client.post(url) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $apiKey")
                setBody(payload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            throw ProviderException.Network("Request timed out. Check your connection and try again.", e)
        } catch (e: IOException) {
            throw ProviderException.Network("Network error. Check your connection and endpoint.", e)
        } catch (e: Exception) {
            throw ProviderException.Network("Network error. Check your connection and endpoint.", e)
        }

        val rawBody = try {
            response.bodyAsText()
        } catch (e: Exception) {
            throw ProviderException.InvalidResponse("Could not read the provider response.", e)
        }

        if (!response.status.isSuccess()) {
            val serverMessage = extractServerError(rawBody)
            val message = when (response.status.value) {
                401, 403 -> "Authentication failed. Check your API key."
                404 -> "Endpoint not found. Check the API endpoint."
                429 -> "Rate limited by provider. Try again later."
                in 500..599 -> "Provider server error (${response.status.value}). Try again later."
                else -> "Provider request failed (${response.status.value})${if (serverMessage != null) ": $serverMessage" else "."}"
            }
            throw ProviderException.ProviderRejected(message)
        }

        val parsed: OpenAiChatResponse = try {
            json.decodeFromString(OpenAiChatResponse.serializer(), rawBody)
        } catch (e: Exception) {
            throw ProviderException.InvalidResponse("The provider returned an invalid response.", e)
        }

        val content = parsed.choices?.firstOrNull()?.message?.content?.takeIf { it.isNotBlank() }
            ?: throw ProviderException.InvalidResponse("The provider returned an empty response.")

        return ChatResponse(
            message = ChatMessage(
                role = ChatRole.ASSISTANT,
                content = content.trim(),
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    companion object {
        internal val json: Json = Json {
            ignoreUnknownKeys = true
            isLenient = false
            explicitNulls = false
        }

        fun defaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(json)
            }
            expectSuccess = false
        }

        /**
         * Builds a chat-completions URL from a user-supplied endpoint.
         * Accepts either a base URL (.../v1) or a full chat-completions URL.
         */
        fun buildChatCompletionsUrl(endpoint: String): String {
            val trimmed = endpoint.trim().trimEnd('/')
            return when {
                trimmed.endsWith("/chat/completions") -> trimmed
                trimmed.endsWith("/v1") -> "$trimmed/chat/completions"
                else -> "$trimmed/v1/chat/completions"
            }
        }

        internal fun extractServerError(rawBody: String): String? {
            return try {
                val err = json.decodeFromString(OpenAiErrorEnvelope.serializer(), rawBody)
                err.error?.message?.takeIf { it.isNotBlank() }?.take(200)
            } catch (_: Exception) {
                null
            }
        }

        private fun ChatMessage.toDto(): OpenAiMessageDto = OpenAiMessageDto(
            role = when (role) {
                ChatRole.USER -> "user"
                ChatRole.ASSISTANT -> "assistant"
                ChatRole.SYSTEM -> "system"
            },
            content = content
        )
    }
}

@Serializable
private data class OpenAiChatRequest(
    val model: String,
    val messages: List<OpenAiMessageDto>,
    val stream: Boolean = false
)

@Serializable
private data class OpenAiMessageDto(
    val role: String,
    val content: String
)

@Serializable
private data class OpenAiChatResponse(
    val choices: List<OpenAiChoiceDto>? = null
)

@Serializable
private data class OpenAiChoiceDto(
    val message: OpenAiMessageDto? = null
)

@Serializable
private data class OpenAiErrorEnvelope(
    val error: OpenAiErrorDto? = null
)

@Serializable
private data class OpenAiErrorDto(
    val message: String? = null,
    @SerialName("type") val type: String? = null
)
