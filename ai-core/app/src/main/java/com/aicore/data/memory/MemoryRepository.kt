package com.aicore.data.memory

import com.aicore.core.provider.ChatMessage
import kotlinx.coroutines.flow.Flow

/**
 * Local conversation/memory storage boundary.
 */
interface MemoryRepository {
    fun observeMessages(): Flow<List<ChatMessage>>
    suspend fun getMessages(): List<ChatMessage>
    suspend fun addMessage(message: ChatMessage)
    suspend fun clear()
}
