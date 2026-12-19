package com.aicore.data.connection

import kotlinx.serialization.Serializable

/** Supported provider adapter types. */
@Serializable
enum class ProviderType {
    OPENROUTER,
    GEMINI,
    OPENAI,
    ANTHROPIC,
    DEEPSEEK,
    MISTRAL,
    GROQ,
    CEREBRAS,
    OLLAMA,
    LM_STUDIO,
    GENERIC_OPENAI_COMPATIBLE,
    CUSTOM,
    LOCAL_ON_DEVICE
}

@Serializable
enum class ProviderCategory {
    CLOUD,
    LOCAL_NETWORK,
    ON_DEVICE
}

@Serializable
data class ProviderConnection(
    val id: String,
    val providerType: ProviderType,
    val name: String,
    val endpoint: String = "",
    val model: String = "",
    /** API key is stored separately in encrypted storage; this field is runtime-only. */
    val apiKey: String = "",
    val isActive: Boolean = false
) {
    val category: ProviderCategory
        get() = when (providerType) {
            ProviderType.OLLAMA, ProviderType.LM_STUDIO -> ProviderCategory.LOCAL_NETWORK
            ProviderType.LOCAL_ON_DEVICE -> ProviderCategory.ON_DEVICE
            else -> ProviderCategory.CLOUD
        }

    val requiresApiKey: Boolean get() = category == ProviderCategory.CLOUD
    val isConfigured: Boolean
        get() = endpoint.isNotBlank() && model.isNotBlank() && (!requiresApiKey || apiKey.isNotBlank())
}

@Serializable
data class ConnectionSettings(
    val activeConnectionId: String = DEFAULT_OPENROUTER_ID,
    val connections: List<ProviderConnection> = defaultConnections()
) {
    fun activeConnection(): ProviderConnection =
        connections.firstOrNull { it.id == activeConnectionId }
            ?: connections.firstOrNull { it.isActive }
            ?: connections.firstOrNull()
            ?: defaultConnections().first()

    companion object {
        const val DEFAULT_OPENROUTER_ID = "builtin-openrouter"
        const val DEFAULT_GEMINI_ID = "builtin-gemini"

        fun defaultConnections(): List<ProviderConnection> = listOf(
            ProviderConnection(
                id = DEFAULT_OPENROUTER_ID,
                providerType = ProviderType.OPENROUTER,
                name = "OpenRouter",
                endpoint = "https://openrouter.ai/api/v1",
                model = "",
                isActive = true
            ),
            ProviderConnection(
                id = DEFAULT_GEMINI_ID,
                providerType = ProviderType.GEMINI,
                name = "Google Gemini",
                endpoint = "https://generativelanguage.googleapis.com/v1beta",
                model = "gemini-4-hydrogen",
                isActive = false
            )
        )
    }
}

data class ConnectionTestResult(
    val success: Boolean,
    val message: String
)
