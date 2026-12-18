package com.aicore.ui.chat

import com.aicore.core.provider.ChatMessage
import com.aicore.data.settings.AppSettings

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val isSending: Boolean = false,
    val error: String? = null,
    val settings: AppSettings = AppSettings(),
    val showSettings: Boolean = false,
    val draftEndpoint: String = "",
    val draftModel: String = "",
    val draftApiKey: String = "",
    val settingsSaved: Boolean = false
)
