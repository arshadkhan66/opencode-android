package com.aicore.data.settings

import com.aicore.core.router.RoutingPolicy
import kotlinx.coroutines.flow.Flow

/** User-configurable runtime settings. No secrets are hardcoded. */
data class AppSettings(
    val endpoint: String = "",
    val model: String = "",
    val apiKey: String = "",
    val routingPolicy: RoutingPolicy = RoutingPolicy.CLOUD_ONLY
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
    val hasEndpoint: Boolean get() = endpoint.isNotBlank()
    val hasModel: Boolean get() = model.isNotBlank()
    val isCloudConfigured: Boolean get() = hasApiKey && hasEndpoint && hasModel
}

/**
 * Local settings storage boundary.
 * API keys must be stored using Android Keystore-backed encryption.
 */
interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(
        endpoint: String? = null,
        model: String? = null,
        apiKey: String? = null,
        routingPolicy: RoutingPolicy? = null
    )
}
