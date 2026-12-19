package com.aicore.data.connection

import kotlinx.coroutines.flow.Flow

interface ConnectionRepository {
    fun observeConnections(): Flow<ConnectionSettings>
    suspend fun getConnections(): ConnectionSettings
    suspend fun saveConnection(connection: ProviderConnection)
    suspend fun deleteConnection(connectionId: String)
    suspend fun setActiveConnection(connectionId: String)
}
