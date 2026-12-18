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
 * Stores non-secret settings in DataStore and the API key in EncryptedSharedPreferences
 * backed by the Android Keystore (MasterKey). Secrets are never logged.
 */
class SecureSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private object Keys {
        val ENDPOINT = stringPreferencesKey("endpoint")
        val MODEL = stringPreferencesKey("model")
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
                endpoint = prefs[Keys.ENDPOINT].orEmpty(),
                model = prefs[Keys.MODEL].orEmpty(),
                routingPolicy = prefs[Keys.ROUTING_POLICY].toRoutingPolicy()
            )
        }

    private val apiKeyFlow: Flow<String> = callbackFlow {
        val prefs = runCatching { securePrefs }.getOrNull()
        if (prefs == null) {
            // Fail closed: no key exposure/fabrication.
            trySend("")
            awaitClose { }
            return@callbackFlow
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_API_KEY) {
                trySend(readApiKey())
            }
        }
        trySend(readApiKey())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override fun observeSettings(): Flow<AppSettings> {
        return combine(nonSecretFlow, apiKeyFlow) { base, apiKey ->
            AppSettings(
                endpoint = base.endpoint,
                model = base.model,
                apiKey = apiKey,
                routingPolicy = base.routingPolicy
            )
        }.distinctUntilChanged()
    }

    override suspend fun getSettings(): AppSettings = observeSettings().first()

    override suspend fun updateSettings(
        endpoint: String?,
        model: String?,
        apiKey: String?,
        routingPolicy: RoutingPolicy?
    ) {
        // Persist secret separately in Keystore-backed encrypted storage.
        if (apiKey != null) {
            securePrefs.edit().putString(KEY_API_KEY, apiKey.trim()).apply()
        }

        val needsDataStoreUpdate = endpoint != null || model != null || routingPolicy != null
        if (needsDataStoreUpdate) {
            context.settingsDataStore.edit { prefs ->
                endpoint?.let { prefs[Keys.ENDPOINT] = it.trim() }
                model?.let { prefs[Keys.MODEL] = it.trim() }
                routingPolicy?.let { prefs[Keys.ROUTING_POLICY] = it.name }
            }
        }
    }

    private fun readApiKey(): String {
        return try {
            securePrefs.getString(KEY_API_KEY, "").orEmpty()
        } catch (_: Exception) {
            // Fail closed: do not expose or fabricate secrets.
            ""
        }
    }

    private data class NonSecretSettings(
        val endpoint: String,
        val model: String,
        val routingPolicy: RoutingPolicy
    )

    private companion object {
        const val KEY_API_KEY = "api_key"
    }
}

private fun String?.toRoutingPolicy(): RoutingPolicy {
    return this?.let { runCatching { RoutingPolicy.valueOf(it) }.getOrNull() } ?: RoutingPolicy.CLOUD_ONLY
}
