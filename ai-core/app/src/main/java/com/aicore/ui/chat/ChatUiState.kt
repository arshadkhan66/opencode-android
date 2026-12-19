package com.aicore.ui.chat

import com.aicore.core.provider.ChatMessage
import com.aicore.data.settings.AppSettings
import com.aicore.data.settings.CloudProviderType

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val isSending: Boolean = false,
    val error: String? = null,
    val settings: AppSettings = AppSettings(),
    val showSettings: Boolean = false,
    val draftProviderType: CloudProviderType = CloudProviderType.OPENROUTER,
    val draftOpenRouterEndpoint: String = "",
    val draftOpenRouterModel: String = "",
    val draftOpenRouterApiKey: String = "",
    val draftGeminiEndpoint: String = AppSettings.DEFAULT_GEMINI_ENDPOINT,
    val draftGeminiModel: String = AppSettings.DEFAULT_GEMINI_MODEL,
    val draftGeminiApiKey: String = "",
    val settingsSaved: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null
)
