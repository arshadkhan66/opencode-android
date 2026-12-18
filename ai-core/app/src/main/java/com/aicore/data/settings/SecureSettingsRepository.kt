package com.aicore.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.aicore.core.router.RoutingPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "aicore_settings")

/**
 * Stores non-secret settings in DataStore and API keys in EncryptedSharedPreferences
 * backed by the Android Keystore (MasterKey). Secrets are never logged.
 *
 * Backward compatibility: legacy keys (endpoint/model/api_key) are preserved as OpenRouter settings.
 */
class SecureSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private object Keys {
        // Legacy keys preserved as OpenRouter settings for backward compatibility.
        val OPENROUTER_ENDPOINT = stringPreferencesKey("endpoint")
        val OPENROUTER_MODEL = stringPreferencesKey("model")
        val PROVIDER_TYPE = stringPreferencesKey("provider_type")
        val GEMINI_ENDPOINT = stringPreferencesKey("gemini_endpoint")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val ROUTING_POLICY = stringPreferencesKey("routing_policy")
    }

    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val securePrefs: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            context,
            "aicore_secure_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private val nonSecretFlow: Flow<NonSecretSettings> = context.settingsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs ->
            NonSecretSettings(
                providerType = prefs[Keys.PROVIDER_TYPE].toProviderType(),
                openRouterEndpoint = prefs[Keys.OPENROUTER_ENDPOINT].orEmpty(),
                openRouterModel = prefs[Keys.OPENROUTER_MODEL].orEmpty(),
                geminiEndpoint = prefs[Keys.GEMINI_ENDPOINT] ?: AppSettings.DEFAULT_GEMINI_ENDPOINT,
                geminiModel = prefs[Keys.GEMINI_MODEL] ?: AppSettings.DEFAULT_GEMINI_MODEL,
                routingPolicy = prefs[Keys.ROUTING_POLICY].toRoutingPolicy()
            )
        }

    private val apiKeysFlow: Flow<ApiKeys> = callbackFlow {
        val prefs = runCatching { securePrefs }.getOrNull()
        if (prefs == null) {
            // Fail closed: no key exposure/fabrication.
            trySend(ApiKeys())
            awaitClose { }
            return@callbackFlow
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_OPENROUTER_API_KEY || key == KEY_GEMINI_API_KEY) {
                trySend(readApiKeys())
            }
        }
        trySend(readApiKeys())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override fun observeSettings(): Flow<AppSettings> {
        return combine(nonSecretFlow, apiKeysFlow) { base, keys ->
            AppSettings(
                providerType = base.providerType,
                openRouterEndpoint = base.openRouterEndpoint,
                openRouterModel = base.openRouterModel,
                openRouterApiKey = keys.openRouterApiKey,
                geminiEndpoint = base.geminiEndpoint,
                geminiModel = base.geminiModel,
                geminiApiKey = keys.geminiApiKey,
                routingPolicy = base.routingPolicy
            )
        }.distinctUntilChanged()
    }

    override suspend fun getSettings(): AppSettings = observeSettings().first()

    override suspend fun updateSettings(
        providerType: CloudProviderType?,
        openRouterEndpoint: String?,
        openRouterModel: String?,
        openRouterApiKey: String?,
        geminiEndpoint: String?,
        geminiModel: String?,
        geminiApiKey: String?,
        routingPolicy: RoutingPolicy?
    ) {
        // Persist secrets separately in Keystore-backed encrypted storage.
        if (openRouterApiKey != null || geminiApiKey != null) {
            val editor = securePrefs.edit()
            openRouterApiKey?.let { editor.putString(KEY_OPENROUTER_API_KEY, it.trim()) }
            geminiApiKey?.let { editor.putString(KEY_GEMINI_API_KEY, it.trim()) }
            editor.apply()
        }

        val needsDataStoreUpdate = providerType != null ||
            openRouterEndpoint != null ||
            openRouterModel != null ||
            geminiEndpoint != null ||
            geminiModel != null ||
            routingPolicy != null

        if (needsDataStoreUpdate) {
            context.settingsDataStore.edit { prefs ->
                providerType?.let { prefs[Keys.PROVIDER_TYPE] = it.name }
                openRouterEndpoint?.let { prefs[Keys.OPENROUTER_ENDPOINT] = it.trim() }
                openRouterModel?.let { prefs[Keys.OPENROUTER_MODEL] = it.trim() }
                geminiEndpoint?.let { prefs[Keys.GEMINI_ENDPOINT] = it.trim() }
                geminiModel?.let { prefs[Keys.GEMINI_MODEL] = it.trim() }
                routingPolicy?.let { prefs[Keys.ROUTING_POLICY] = it.name }
            }
        }
    }

    private fun readApiKeys(): ApiKeys {
        return try {
            ApiKeys(
                openRouterApiKey = securePrefs.getString(KEY_OPENROUTER_API_KEY, "").orEmpty(),
                geminiApiKey = securePrefs.getString(KEY_GEMINI_API_KEY, "").orEmpty()
            )
        } catch (_: Exception) {
            // Fail closed: do not expose or fabricate secrets.
            ApiKeys()
        }
    }

    private data class NonSecretSettings(
        val providerType: CloudProviderType,
        val openRouterEndpoint: String,
        val openRouterModel: String,
        val geminiEndpoint: String,
        val geminiModel: String,
        val routingPolicy: RoutingPolicy
    )

    private data class ApiKeys(
        val openRouterApiKey: String = "",
        val geminiApiKey: String = ""
    )

    private companion object {
        // Legacy key preserved for backward compatibility.
        const val KEY_OPENROUTER_API_KEY = "api_key"
        const val KEY_GEMINI_API_KEY = "gemini_api_key"
    }
}

private fun String?.toRoutingPolicy(): RoutingPolicy {
    return this?.let { runCatching { RoutingPolicy.valueOf(it) }.getOrNull() } ?: RoutingPolicy.CLOUD_ONLY
}

private fun String?.toProviderType(): CloudProviderType {
    return this?.let { runCatching { CloudProviderType.valueOf(it) }.getOrNull() } ?: CloudProviderType.OPENROUTER
}
