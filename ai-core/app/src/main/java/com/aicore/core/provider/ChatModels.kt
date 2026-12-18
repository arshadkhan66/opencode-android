package com.aicore.core.provider

/** Role of a chat message in a conversation. */
enum class ChatRole {
    USER,
    ASSISTANT,
    SYSTEM
}

/** A single chat message. */
data class ChatMessage(
    val role: ChatRole,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Provider-agnostic chat request.
 *
 * [endpoint], [model], and [apiKey] are user-configured at runtime.
 * Secrets must never be hardcoded or logged.
 */
data class ChatRequest(
    val messages: List<ChatMessage>,
    val model: String,
    val endpoint: String,
    val apiKey: String
)

/** Provider-agnostic chat response. */
data class ChatResponse(
    val message: ChatMessage
)

/** Typed provider errors for graceful UI handling. */
sealed class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class MissingApiKey(message: String = "API key is missing. Add it in Settings.") : ProviderException(message)
    class MissingConfiguration(message: String) : ProviderException(message)
    class Network(message: String = "Network error. Check your connection and endpoint.", cause: Throwable? = null) :
        ProviderException(message, cause)

    class InvalidResponse(message: String = "The provider returned an invalid response.", cause: Throwable? = null) :
        ProviderException(message, cause)

    class ProviderRejected(message: String, cause: Throwable? = null) : ProviderException(message, cause)
}
