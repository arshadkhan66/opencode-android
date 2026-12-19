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
import com.aicore.data.connection.ConnectionRepository
import com.aicore.data.connection.ConnectionSettings
import com.aicore.data.connection.ProviderConnection
import com.aicore.data.connection.ProviderType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsDataStore by preferencesDataStore(name = "aicore_settings")

/**
 * Stores settings/connection profiles in the existing DataStore and API keys in
 * EncryptedSharedPreferences backed by the Android Keystore (MasterKey).
 * No secrets are logged.
 */
class SecureSettingsRepository(
    private val context: Context
) : SettingsRepository, ConnectionRepository {

    private object Keys {
        // Legacy keys preserved as OpenRouter/Gemini settings for backward compatibility.
        val OPENROUTER_ENDPOINT = stringPreferencesKey("endpoint")
        val OPENROUTER_MODEL = stringPreferencesKey("model")
        val PROVIDER_TYPE = stringPreferencesKey("provider_type")
        val GEMINI_ENDPOINT = stringPreferencesKey("gemini_endpoint")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val ROUTING_POLICY = stringPreferencesKey("routing_policy")

        // Profile persistence (same existing DataStore, no duplicate delegate).
        val PROFILES_JSON = stringPreferencesKey("connection_profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_connection_id")
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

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

    internal data class StoredState(
        val activeId: String = ConnectionSettings.DEFAULT_OPENROUTER_ID,
        val connections: List<ProviderConnection> = emptyList(),
        val routingPolicy: RoutingPolicy = RoutingPolicy.CLOUD_ONLY,
        val legacy: LegacyState = LegacyState()
    )

    internal data class LegacyState(
        val providerType: String? = null,
        val openRouterEndpoint: String = "",
        val openRouterModel: String = "",
        val geminiEndpoint: String = "",
        val geminiModel: String = "",
        val hasAny: Boolean = false
    )

    private val storedStateFlow: Flow<StoredState> = context.settingsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val legacy = LegacyState(
                providerType = prefs[Keys.PROVIDER_TYPE],
                openRouterEndpoint = prefs[Keys.OPENROUTER_ENDPOINT].orEmpty(),
                openRouterModel = prefs[Keys.OPENROUTER_MODEL].orEmpty(),
                geminiEndpoint = prefs[Keys.GEMINI_ENDPOINT].orEmpty(),
                geminiModel = prefs[Keys.GEMINI_MODEL].orEmpty(),
                hasAny = prefs.asMap().isNotEmpty()
            )
            val profilesJson = prefs[Keys.PROFILES_JSON]
            val routing = prefs[Keys.ROUTING_POLICY].toRoutingPolicy()
            if (profilesJson != null) {
                val stored = runCatching { json.decodeFromString(StoredProfiles.serializer(), profilesJson) }.getOrNull()
                if (stored != null) {
                    StoredState(
                        activeId = stored.activeConnectionId,
                        connections = stored.connections,
                        routingPolicy = routing,
                        legacy = legacy
                    )
                } else {
                    migrateLegacy(legacy, routing)
                }
            } else {
                migrateLegacy(legacy, routing)
            }
        }

    private val secureKeysFlow: Flow<Map<String, String>> = callbackFlow {
        val prefs = runCatching { securePrefs }.getOrNull()
        if (prefs == null) {
            trySend(emptyMap())
            awaitClose { }
            return@callbackFlow
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(readAllApiKeys(prefs))
        }
        trySend(readAllApiKeys(prefs))
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    override fun observeConnections(): Flow<ConnectionSettings> {
        return combine(storedStateFlow, secureKeysFlow) { state, keys ->
            val connections = state.connections.map { c ->
                c.copy(apiKey = keys[apiKeyKey(c.id)].orEmpty(), isActive = c.id == state.activeId)
            }
            ConnectionSettings(activeConnectionId = state.activeId, connections = connections)
        }.distinctUntilChanged()
    }

    override suspend fun getConnections(): ConnectionSettings = observeConnections().first()

    override suspend fun saveConnection(connection: ProviderConnection) {
        val current = getConnections()
        val updated = current.connections.toMutableList()
        val idx = updated.indexOfFirst { it.id == connection.id }
        val sanitized = connection.copy(apiKey = "")
        if (idx >= 0) updated[idx] = sanitized else updated.add(sanitized)
        val activeId = if (connection.isActive) connection.id else current.activeConnectionId
        persistProfiles(activeId = activeId, connections = updated.map { it.copy(isActive = it.id == activeId) }, routingPolicy = readRoutingPolicy())
        // Persist key. Avoid accidental wipe: only overwrite when a non-blank key is provided,
        // or when there is no existing key stored for this connection.
        val keyName = apiKeyKey(connection.id)
        val incomingKey = connection.apiKey.trim()
        val existingKey = securePrefs.getString(keyName, null)
        if (incomingKey.isNotBlank() || existingKey.isNullOrEmpty()) {
            securePrefs.edit().putString(keyName, incomingKey).apply()
        }
        persistLegacyFromProfiles(activeId, updated.map { it.copy(apiKey = securePrefs.getString(apiKeyKey(it.id), "").orEmpty()) })
    }

    override suspend fun deleteConnection(connectionId: String) {
        if (connectionId == ConnectionSettings.DEFAULT_OPENROUTER_ID || connectionId == ConnectionSettings.DEFAULT_GEMINI_ID) return
        val current = getConnections()
        val remaining = current.connections.filterNot { it.id == connectionId }
        val activeId = if (current.activeConnectionId == connectionId) remaining.firstOrNull()?.id ?: ConnectionSettings.DEFAULT_OPENROUTER_ID else current.activeConnectionId
        persistProfiles(activeId, remaining.map { it.copy(apiKey = "", isActive = it.id == activeId) }, readRoutingPolicy())
        runCatching { securePrefs.edit().remove(apiKeyKey(connectionId)).apply() }
        persistLegacyFromProfiles(activeId, remaining)
    }

    override suspend fun setActiveConnection(connectionId: String) {
        val current = getConnections()
        if (current.connections.none { it.id == connectionId }) return
        val updated = current.connections.map { it.copy(apiKey = "", isActive = it.id == connectionId) }
        persistProfiles(connectionId, updated, readRoutingPolicy())
        persistLegacyFromProfiles(connectionId, current.connections)
    }

    // ---- Legacy compatibility API used by existing chat flow ----

    override fun observeSettings(): Flow<AppSettings> {
        return combine(observeConnections(), storedStateFlow) { cs, state ->
            val active = cs.activeConnection()
            val openRouter = cs.connections.firstOrNull { it.id == ConnectionSettings.DEFAULT_OPENROUTER_ID }
            val gemini = cs.connections.firstOrNull { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
            val isGemini = active.providerType == ProviderType.GEMINI
            val isAnthropic = active.providerType == ProviderType.ANTHROPIC
            val providerType = when {
                isGemini -> CloudProviderType.GEMINI
                isAnthropic -> CloudProviderType.ANTHROPIC
                else -> CloudProviderType.OPENROUTER
            }
            AppSettings(
                providerType = providerType,
                // For OpenAI-compatible/Anthropic active profiles, expose active profile as the "openrouter" slot so existing chat flow works.
                openRouterEndpoint = if (isGemini) (openRouter?.endpoint ?: "") else active.endpoint,
                openRouterModel = if (isGemini) (openRouter?.model ?: "") else active.model,
                openRouterApiKey = if (isGemini) (openRouter?.apiKey ?: "") else active.apiKey,
                geminiEndpoint = gemini?.endpoint ?: AppSettings.DEFAULT_GEMINI_ENDPOINT,
                geminiModel = gemini?.model ?: AppSettings.DEFAULT_GEMINI_MODEL,
                geminiApiKey = gemini?.apiKey ?: "",
                routingPolicy = state.routingPolicy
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
        val current = getConnections()
        val updated = current.connections.map { c ->
            when (c.id) {
                ConnectionSettings.DEFAULT_OPENROUTER_ID -> c.copy(
                    endpoint = openRouterEndpoint ?: c.endpoint,
                    model = openRouterModel ?: c.model,
                    apiKey = openRouterApiKey ?: c.apiKey
                )
                ConnectionSettings.DEFAULT_GEMINI_ID -> c.copy(
                    endpoint = geminiEndpoint ?: c.endpoint,
                    model = geminiModel ?: c.model,
                    apiKey = geminiApiKey ?: c.apiKey
                )
                else -> c
            }
        }.toMutableList()
        val activeId = when (providerType) {
            CloudProviderType.GEMINI -> ConnectionSettings.DEFAULT_GEMINI_ID
            CloudProviderType.OPENROUTER -> ConnectionSettings.DEFAULT_OPENROUTER_ID
            CloudProviderType.ANTHROPIC -> current.activeConnectionId
            null -> current.activeConnectionId
        }
        val normalized = updated.map { it.copy(isActive = it.id == activeId, apiKey = "") }
        val effectiveRoutingPolicy = routingPolicy ?: readRoutingPolicy()
        persistProfiles(activeId, normalized, effectiveRoutingPolicy)
        // Save keys
        val editor = securePrefs.edit()
        val or = updated.firstOrNull { it.id == ConnectionSettings.DEFAULT_OPENROUTER_ID }
        val gm = updated.firstOrNull { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
        if (openRouterApiKey != null) editor.putString(apiKeyKey(ConnectionSettings.DEFAULT_OPENROUTER_ID), openRouterApiKey.trim())
        if (geminiApiKey != null) editor.putString(apiKeyKey(ConnectionSettings.DEFAULT_GEMINI_ID), geminiApiKey.trim())
        if (openRouterApiKey != null || geminiApiKey != null) editor.apply()
        // Keep legacy fields in sync
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_TYPE] = (providerType ?: if (activeId == ConnectionSettings.DEFAULT_GEMINI_ID) CloudProviderType.GEMINI else CloudProviderType.OPENROUTER).name
            (openRouterEndpoint ?: or?.endpoint)?.let { prefs[Keys.OPENROUTER_ENDPOINT] = it.trim() }
            (openRouterModel ?: or?.model)?.let { prefs[Keys.OPENROUTER_MODEL] = it.trim() }
            (geminiEndpoint ?: gm?.endpoint)?.let { prefs[Keys.GEMINI_ENDPOINT] = it.trim() }
            (geminiModel ?: gm?.model)?.let { prefs[Keys.GEMINI_MODEL] = it.trim() }
            prefs[Keys.ROUTING_POLICY] = effectiveRoutingPolicy.name
            prefs[Keys.ACTIVE_PROFILE_ID] = activeId
        }
    }

    private suspend fun persistLegacyFromProfiles(activeId: String, connections: List<ProviderConnection>) {
        val or = connections.firstOrNull { it.id == ConnectionSettings.DEFAULT_OPENROUTER_ID }
        val gm = connections.firstOrNull { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_TYPE] = if (activeId == ConnectionSettings.DEFAULT_GEMINI_ID) CloudProviderType.GEMINI.name else CloudProviderType.OPENROUTER.name
            or?.let { prefs[Keys.OPENROUTER_ENDPOINT] = it.endpoint; prefs[Keys.OPENROUTER_MODEL] = it.model }
            gm?.let { prefs[Keys.GEMINI_ENDPOINT] = it.endpoint; prefs[Keys.GEMINI_MODEL] = it.model }
            prefs[Keys.ACTIVE_PROFILE_ID] = activeId
        }
    }

    private suspend fun readRoutingPolicy(): RoutingPolicy {
        return context.settingsDataStore.data.first()[Keys.ROUTING_POLICY].toRoutingPolicy()
    }

    private suspend fun persistProfiles(activeId: String, connections: List<ProviderConnection>, routingPolicy: RoutingPolicy) {
        val stored = StoredProfiles(activeConnectionId = activeId, connections = connections.map { it.copy(apiKey = "") })
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PROFILES_JSON] = json.encodeToString(StoredProfiles.serializer(), stored)
            prefs[Keys.ACTIVE_PROFILE_ID] = activeId
            prefs[Keys.ROUTING_POLICY] = routingPolicy.name
        }
    }

    private fun migrateLegacy(legacy: LegacyState, routingPolicy: RoutingPolicy): StoredState {
        return migrateLegacyState(
            providerType = legacy.providerType,
            openRouterEndpoint = legacy.openRouterEndpoint,
            openRouterModel = legacy.openRouterModel,
            geminiEndpoint = legacy.geminiEndpoint,
            geminiModel = legacy.geminiModel,
            hasAny = legacy.hasAny,
            routingPolicy = routingPolicy
        )
    }

    private fun readAllApiKeys(prefs: SharedPreferences): Map<String, String> {
        return try {
            migrateApiKeys(prefs.all.mapValues { it.value?.toString() ?: "" })
        } catch (_: Exception) {
            emptyMap()
        }
    }

    internal companion object {
        const val LEGACY_OPENROUTER_API_KEY = "api_key"
        const val LEGACY_GEMINI_API_KEY = "gemini_api_key"

        internal fun apiKeyKey(connectionId: String): String = "conn_api_key_$connectionId"

        internal fun migrateApiKeys(all: Map<String, String?>): Map<String, String> {
            return buildMap {
                for ((k, v) in all) {
                    if (k.startsWith("conn_api_key_") && !v.isNullOrEmpty()) put(k, v)
                }
                val legacyOr = all[LEGACY_OPENROUTER_API_KEY]
                val legacyGm = all[LEGACY_GEMINI_API_KEY]
                val orKey = apiKeyKey(ConnectionSettings.DEFAULT_OPENROUTER_ID)
                val gmKey = apiKeyKey(ConnectionSettings.DEFAULT_GEMINI_ID)
                if (!containsKey(orKey) && !legacyOr.isNullOrEmpty()) put(orKey, legacyOr)
                if (!containsKey(gmKey) && !legacyGm.isNullOrEmpty()) put(gmKey, legacyGm)
            }
        }

        internal fun migrateLegacyState(
            providerType: String?,
            openRouterEndpoint: String,
            openRouterModel: String,
            geminiEndpoint: String,
            geminiModel: String,
            hasAny: Boolean,
            routingPolicy: RoutingPolicy = RoutingPolicy.CLOUD_ONLY
        ): StoredState {
            val defaults = ConnectionSettings.defaultConnections().toMutableList()
            if (hasAny) {
                val orIdx = defaults.indexOfFirst { it.id == ConnectionSettings.DEFAULT_OPENROUTER_ID }
                if (orIdx >= 0) defaults[orIdx] = defaults[orIdx].copy(
                    endpoint = openRouterEndpoint.ifBlank { defaults[orIdx].endpoint },
                    model = openRouterModel
                )
                val gmIdx = defaults.indexOfFirst { it.id == ConnectionSettings.DEFAULT_GEMINI_ID }
                if (gmIdx >= 0) defaults[gmIdx] = defaults[gmIdx].copy(
                    endpoint = geminiEndpoint.ifBlank { defaults[gmIdx].endpoint },
                    model = geminiModel.ifBlank { defaults[gmIdx].model }
                )
            }
            val activeId = when (providerType) {
                "GEMINI" -> ConnectionSettings.DEFAULT_GEMINI_ID
                else -> ConnectionSettings.DEFAULT_OPENROUTER_ID
            }
            return StoredState(
                activeId = activeId,
                connections = defaults.map { it.copy(isActive = it.id == activeId) },
                routingPolicy = routingPolicy,
                legacy = LegacyState(providerType, openRouterEndpoint, openRouterModel, geminiEndpoint, geminiModel, hasAny)
            )
        }
    }
}

@kotlinx.serialization.Serializable
private data class StoredProfiles(
    val activeConnectionId: String = ConnectionSettings.DEFAULT_OPENROUTER_ID,
    val connections: List<ProviderConnection> = emptyList()
)

private fun String?.toRoutingPolicy(): RoutingPolicy {
    return this?.let { runCatching { RoutingPolicy.valueOf(it) }.getOrNull() } ?: RoutingPolicy.CLOUD_ONLY
}
