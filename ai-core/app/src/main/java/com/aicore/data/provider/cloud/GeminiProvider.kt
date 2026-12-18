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
 * Native Google Gemini provider (generateContent REST API).
 *
 * Endpoint/model/API key are supplied by user settings at runtime.
 * Never hardcode or log secrets.
 */
class GeminiProvider(
    private val client: HttpClient = defaultHttpClient()
) : AiProvider {
    override val id: String = "gemini"
    override val displayName: String = "Google Gemini"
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

        val url = buildGenerateContentUrl(endpoint = endpoint, model = model)
        val payload = GeminiGenerateContentRequest(
            contents = request.messages.map { it.toGeminiContent() }
        )

        val response: HttpResponse = try {
            client.post(url) {
                contentType(ContentType.Application.Json)
                // Google API key header (never log).
                header("x-goog-api-key", apiKey)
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
                400 -> "Bad request. Check the model name and request settings${serverMessage?.let { ": $it" } ?: "."}"
                401, 403 -> "Authentication failed. Check your Google API key and Gemini API access."
                404 -> "Model or endpoint not found. Check the Gemini model name and endpoint."
                429 -> "Rate limited by Gemini. Try again later."
                in 500..599 -> "Gemini server error (${response.status.value}). Try again later."
                else -> "Gemini request failed (${response.status.value})${if (serverMessage != null) ": $serverMessage" else "."}"
            }
            throw ProviderException.ProviderRejected(message)
        }

        val parsed: GeminiGenerateContentResponse = try {
            json.decodeFromString(GeminiGenerateContentResponse.serializer(), rawBody)
        } catch (e: Exception) {
            throw ProviderException.InvalidResponse("Gemini returned an invalid response.", e)
        }

        val content = parsed.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.mapNotNull { it.text?.takeIf(String::isNotBlank) }
            ?.joinToString("")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: throw ProviderException.InvalidResponse("Gemini returned an empty response.")

        return ChatResponse(
            message = ChatMessage(
                role = ChatRole.ASSISTANT,
                content = content,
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
         * Builds Gemini generateContent URL.
         * Accepts a base endpoint (e.g. https://generativelanguage.googleapis.com/v1beta)
         * or a full generateContent URL.
         */
        fun buildGenerateContentUrl(endpoint: String, model: String): String {
            val trimmed = endpoint.trim().trimEnd('/')
            if (trimmed.contains(":generateContent")) return trimmed
            return "$trimmed/models/$model:generateContent"
        }

        internal fun extractServerError(rawBody: String): String? {
            return try {
                val err = json.decodeFromString(GeminiErrorEnvelope.serializer(), rawBody)
                err.error?.message?.takeIf { it.isNotBlank() }?.take(200)
            } catch (_: Exception) {
                null
            }
        }

        private fun ChatMessage.toGeminiContent(): GeminiContent {
            val geminiRole = when (role) {
                ChatRole.USER -> "user"
                ChatRole.ASSISTANT -> "model"
                ChatRole.SYSTEM -> "user"
            }
            val text = when (role) {
                ChatRole.SYSTEM -> "System instruction: $content"
                else -> content
            }
            return GeminiContent(
                role = geminiRole,
                parts = listOf(GeminiPart(text = text))
            )
        }
    }
}

@Serializable
private data class GeminiGenerateContentRequest(
    val contents: List<GeminiContent>
)

@Serializable
private data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart> = emptyList()
)

@Serializable
private data class GeminiPart(
    val text: String? = null
)

@Serializable
private data class GeminiGenerateContentResponse(
    val candidates: List<GeminiCandidate>? = null
)

@Serializable
private data class GeminiCandidate(
    val content: GeminiContent? = null
)

@Serializable
private data class GeminiErrorEnvelope(
    val error: GeminiError? = null
)

@Serializable
private data class GeminiError(
    val message: String? = null,
    val status: String? = null
)
