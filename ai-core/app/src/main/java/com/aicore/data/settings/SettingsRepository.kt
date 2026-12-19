package com.aicore.data.settings

import com.aicore.core.router.RoutingPolicy
import kotlinx.coroutines.flow.Flow

/** Supported cloud provider backends. */
enum class CloudProviderType {
    OPENROUTER,
    GEMINI,
    ANTHROPIC
}

/** User-configurable runtime settings. No secrets are hardcoded. */
data class AppSettings(
    val providerType: CloudProviderType = CloudProviderType.OPENROUTER,
    // OpenRouter / OpenAI-compatible settings (preserves existing stored settings).
    val openRouterEndpoint: String = "",
    val openRouterModel: String = "",
    val openRouterApiKey: String = "",
    // Google Gemini native settings.
    val geminiEndpoint: String = DEFAULT_GEMINI_ENDPOINT,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val geminiApiKey: String = "",
    val routingPolicy: RoutingPolicy = RoutingPolicy.CLOUD_ONLY
) {
    val hasOpenRouterApiKey: Boolean get() = openRouterApiKey.isNotBlank()
    val hasGeminiApiKey: Boolean get() = geminiApiKey.isNotBlank()

    val activeEndpoint: String
        get() = when (providerType) {
            CloudProviderType.OPENROUTER -> openRouterEndpoint
            CloudProviderType.GEMINI -> geminiEndpoint
            CloudProviderType.ANTHROPIC -> openRouterEndpoint
        }

    val activeModel: String
        get() = when (providerType) {
            CloudProviderType.OPENROUTER -> openRouterModel
            CloudProviderType.GEMINI -> geminiModel
            CloudProviderType.ANTHROPIC -> openRouterModel
        }

    val activeApiKey: String
        get() = when (providerType) {
            CloudProviderType.OPENROUTER -> openRouterApiKey
            CloudProviderType.GEMINI -> geminiApiKey
            CloudProviderType.ANTHROPIC -> openRouterApiKey
        }

    val isActiveProviderConfigured: Boolean
        get() = activeEndpoint.isNotBlank() && activeModel.isNotBlank() && activeApiKey.isNotBlank()

    companion object {
        const val DEFAULT_GEMINI_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta"
        const val DEFAULT_GEMINI_MODEL = "gemini-4-hydrogen"
    }
}

/**
 * Local settings storage boundary.
 * API keys must be stored using Android Keystore-backed encryption.
 */
interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(
        providerType: CloudProviderType? = null,
        openRouterEndpoint: String? = null,
        openRouterModel: String? = null,
        openRouterApiKey: String? = null,
        geminiEndpoint: String? = null,
        geminiModel: String? = null,
        geminiApiKey: String? = null,
        routingPolicy: RoutingPolicy? = null
    )
}
