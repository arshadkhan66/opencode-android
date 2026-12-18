package com.aicore.data.memory

import com.aicore.core.provider.ChatMessage
import com.aicore.core.provider.ChatRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomMemoryRepository(
    private val dao: ChatMessageDao
) : MemoryRepository {

    override fun observeMessages(): Flow<List<ChatMessage>> {
        return dao.observeAll().map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getMessages(): List<ChatMessage> {
        return dao.getAll().map { it.toDomain() }
    }

    override suspend fun addMessage(message: ChatMessage) {
        dao.insert(message.toEntity())
    }

    override suspend fun clear() {
        dao.clear()
    }
}

private fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
    role = runCatching { ChatRole.valueOf(role) }.getOrDefault(ChatRole.USER),
    content = content,
    timestampMs = timestampMs
)

private fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
    role = role.name,
    content = content,
    timestampMs = timestampMs
)
