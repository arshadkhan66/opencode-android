package com.aicore

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aicore.ui.chat.ChatScreen
import com.aicore.ui.chat.ChatViewModel
import com.aicore.ui.connections.ConnectionsScreen
import com.aicore.ui.connections.ConnectionsViewModel
import com.aicore.ui.corediag.CoreDiagnosticsScreen
import com.aicore.ui.corediag.CoreDiagnosticsViewModel
import com.aicore.ui.theme.AiCoreTheme

private enum class Screen { CHAT, CONNECTIONS, DIAGNOSTICS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AiCoreApp).container
        setContent {
            AiCoreTheme(darkTheme = true) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var screen by remember { mutableStateOf(Screen.CHAT) }
                    when (screen) {
                        Screen.CONNECTIONS -> {
                            val vm: ConnectionsViewModel = viewModel(
                                factory = ConnectionsViewModel.factory(
                                    repository = container.settingsRepository,
                                    tester = container.connectionTester
                                )
                            )
                            ConnectionsScreen(viewModel = vm, onBack = { screen = Screen.CHAT })
                        }
                        Screen.DIAGNOSTICS -> {
                            val vm: CoreDiagnosticsViewModel = viewModel(
                                factory = CoreDiagnosticsViewModel.factory(
                                    providerRegistry = container.providerRegistry,
                                    toolRegistry = container.toolRegistry,
                                    settingsRepository = container.settingsRepository
                                )
                            )
                            CoreDiagnosticsScreen(viewModel = vm, onBack = { screen = Screen.CHAT })
                        }
                        Screen.CHAT -> {
                            val vm: ChatViewModel = viewModel(
                                factory = ChatViewModel.factory(
                                    orchestrator = container.orchestrator,
                                    settingsRepository = container.settingsRepository,
                                    memoryRepository = container.memoryRepository,
                                    connectionTester = container.connectionTester
                                )
                            )
                            ChatScreen(
                                viewModel = vm,
                                onOpenConnections = { screen = Screen.CONNECTIONS },
                                onOpenDiagnostics = { screen = Screen.DIAGNOSTICS }
                            )
                        }
                    }
                }
            }
        }
    }
}
