package com.aicore.ui.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.aicore.data.connection.ConnectionRepository
import com.aicore.data.connection.ConnectionSettings
import com.aicore.data.connection.ConnectionTester
import com.aicore.data.connection.ProviderConnection
import com.aicore.data.connection.ProviderType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

data class ConnectionsUiState(
    val settings: ConnectionSettings = ConnectionSettings(),
    val editing: ProviderConnection? = null,
    val isTesting: Boolean = false,
    val testMessage: String? = null,
    val testSuccess: Boolean? = null,
    val error: String? = null
)

class ConnectionsViewModel(
    private val repository: ConnectionRepository,
    private val tester: ConnectionTester
) : ViewModel() {
    private val _uiState = MutableStateFlow(ConnectionsUiState())
    val uiState: StateFlow<ConnectionsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeConnections().collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }
    }

    fun startAdd() {
        _uiState.update {
            it.copy(
                editing = ProviderConnection(
                    id = "conn-" + UUID.randomUUID().toString(),
                    providerType = ProviderType.OPENROUTER,
                    name = "New connection",
                    endpoint = "https://openrouter.ai/api/v1",
                    model = ""
                ),
                testMessage = null, testSuccess = null, error = null
            )
        }
    }

    fun startEdit(connection: ProviderConnection) {
        _uiState.update { it.copy(editing = connection, testMessage = null, testSuccess = null, error = null) }
    }

    fun cancelEdit() { _uiState.update { it.copy(editing = null, testMessage = null, testSuccess = null) } }

    fun updateEditing(updater: (ProviderConnection) -> ProviderConnection) {
        _uiState.update { it.copy(editing = it.editing?.let(updater), testMessage = null, testSuccess = null) }
    }

    fun saveEditing() {
        val conn = _uiState.value.editing ?: return
        viewModelScope.launch {
            try {
                repository.saveConnection(conn)
                _uiState.update { it.copy(editing = null, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: "Could not save connection.") }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteConnection(id)
                _uiState.update { state ->
                    if (state.editing?.id == id) state.copy(editing = null, testMessage = null, testSuccess = null) else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: "Could not delete connection.") }
            }
        }
    }

    fun activate(id: String) {
        viewModelScope.launch {
            try { repository.setActiveConnection(id) } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: "Could not activate connection.") }
            }
        }
    }

    fun testEditing() {
        val conn = _uiState.value.editing ?: return
        if (_uiState.value.isTesting) return
        _uiState.update { it.copy(isTesting = true, testMessage = null, testSuccess = null) }
        viewModelScope.launch {
            try {
                val result = tester.test(conn)
                _uiState.update { it.copy(isTesting = false, testMessage = result.message, testSuccess = result.success) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isTesting = false, testMessage = e.message ?: "Unexpected error.", testSuccess = false) }
            }
        }
    }

    companion object {
        fun factory(repository: ConnectionRepository, tester: ConnectionTester): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ConnectionsViewModel(repository, tester) as T
                }
            }
    }
}
