package com.aicore.data.connection

import com.aicore.core.provider.AiProvider
import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRequest
import com.aicore.core.provider.ChatRole
import com.aicore.core.provider.ProviderException
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.CloudProviderType
import kotlinx.coroutines.CancellationException

class ConnectionTester(
    private val providers: List<AiProvider>
) {
    suspend fun test(settings: AppSettings): ConnectionTestResult {
        val provider = selectProvider(settings.providerType)
            ?: return ConnectionTestResult(false, "No provider selected.")
        return testProvider(provider, settings.activeEndpoint, settings.activeModel, settings.activeApiKey)
    }

    suspend fun test(connection: ProviderConnection): ConnectionTestResult {
        val provider = selectProvider(connection.providerType)
            ?: return ConnectionTestResult(false, "No adapter for ${connection.providerType.name}.")
        return testProvider(provider, connection.endpoint, connection.model, connection.apiKey, requiresApiKey = connection.requiresApiKey)
    }

    private suspend fun testProvider(provider: AiProvider, endpoint: String, model: String, apiKey: String, requiresApiKey: Boolean = provider.kind == com.aicore.core.provider.ProviderKind.CLOUD): ConnectionTestResult {
        val ep = endpoint.trim()
        val mdl = model.trim()
        if (ep.isBlank()) return ConnectionTestResult(false, "Endpoint is missing.")
        if (mdl.isBlank()) return ConnectionTestResult(false, "Model is missing.")
        if (requiresApiKey && apiKey.isBlank()) {
            return ConnectionTestResult(false, "API key is missing.")
        }
        return try {
            val response = provider.sendMessage(
                ChatRequest(
                    messages = listOf(ChatMessage(ChatRole.USER, "Reply with the word OK.", System.currentTimeMillis())),
                    model = mdl,
                    endpoint = ep,
                    apiKey = apiKey
                )
            )
            val preview = response.message.content.trim().take(60)
            ConnectionTestResult(true, "Connected. Model replied: ${preview.ifBlank { "(empty reply)" }}")
        } catch (e: ProviderException.MissingApiKey) {
            ConnectionTestResult(false, e.message ?: "API key is missing.")
        } catch (e: ProviderException.MissingConfiguration) {
            ConnectionTestResult(false, e.message ?: "Configuration is incomplete.")
        } catch (e: ProviderException.Network) {
            ConnectionTestResult(false, "Network error: ${e.message ?: "check endpoint and internet connection."}")
        } catch (e: ProviderException.InvalidResponse) {
            ConnectionTestResult(false, "Invalid response: ${e.message ?: "provider returned an unexpected format."}")
        } catch (e: ProviderException.ProviderRejected) {
            ConnectionTestResult(false, e.message ?: "Provider rejected the request.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ConnectionTestResult(false, "Unexpected error: ${e.message ?: "unknown error"}")
        }
    }

    private fun selectProvider(providerType: CloudProviderType): AiProvider? {
        return when (providerType) {
            CloudProviderType.OPENROUTER -> providers.firstOrNull { it.id == "openai-compatible" }
            CloudProviderType.GEMINI -> providers.firstOrNull { it.id == "gemini" }
            CloudProviderType.ANTHROPIC -> providers.firstOrNull { it.id == "anthropic" }
        }
    }

    private fun selectProvider(providerType: ProviderType): AiProvider? {
        return when (providerType) {
            ProviderType.OPENROUTER, ProviderType.OPENAI, ProviderType.DEEPSEEK, ProviderType.MISTRAL,
            ProviderType.GROQ, ProviderType.CEREBRAS, ProviderType.GENERIC_OPENAI_COMPATIBLE,
            ProviderType.CUSTOM, ProviderType.OLLAMA, ProviderType.LM_STUDIO -> providers.firstOrNull { it.id == "openai-compatible" }
            ProviderType.GEMINI -> providers.firstOrNull { it.id == "gemini" }
            ProviderType.ANTHROPIC -> providers.firstOrNull { it.id == "anthropic" }
            ProviderType.LOCAL_ON_DEVICE -> providers.firstOrNull { it.id == "local-llm" }
        }
    }
}
