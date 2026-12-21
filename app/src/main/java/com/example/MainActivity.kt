package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.ui.ApiTokenViewModel
import com.example.ui.screens.AddEditApiScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.ModelCatalogScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme

sealed class Screen {
    data object Dashboard : Screen()
    data object Add : Screen()
    data class Diagnostics(val endpointId: Long) : Screen()
    data class ModelCatalog(val endpointId: Long) : Screen()
    data object Settings : Screen()
}

class MainActivity : ComponentActivity() {
    private val viewModel: ApiTokenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf<Screen>(Screen.Dashboard) }

                    when (val screen = currentScreen) {
                        is Screen.Dashboard -> {
                            DashboardScreen(
                                viewModel = viewModel,
                                onNavigateToAdd = { currentScreen = Screen.Add },
                                onNavigateToDiagnostics = { id -> currentScreen = Screen.Diagnostics(id) },
                                onNavigateToSettings = { currentScreen = Screen.Settings },
                                onNavigateToModelCatalog = { id -> currentScreen = Screen.ModelCatalog(id) }
                            )
                        }
                        is Screen.Add -> {
                            BackHandler { currentScreen = Screen.Dashboard }
                            AddEditApiScreen(
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Dashboard }
                            )
                        }
                        is Screen.Diagnostics -> {
                            BackHandler { currentScreen = Screen.Dashboard }
                            DiagnosticsScreen(
                                endpointId = screen.endpointId,
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Dashboard },
                                onNavigateToModelCatalog = { id -> currentScreen = Screen.ModelCatalog(id) }
                            )
                        }
                        is Screen.ModelCatalog -> {
                            BackHandler { currentScreen = Screen.Diagnostics(screen.endpointId) }
                            val endpoints by viewModel.allEndpoints.collectAsState()
                            val selectedEndpoint = endpoints.find { it.id == screen.endpointId }
                            ModelCatalogScreen(
                                selectedProvider = selectedEndpoint?.provider,
                                selectedModel = selectedEndpoint?.selectedModel,
                                onBack = { currentScreen = Screen.Diagnostics(screen.endpointId) },
                                onSelectModel = { model ->
                                    selectedEndpoint?.let { viewModel.updateEndpoint(it.copy(selectedModel = model)) }
                                    currentScreen = Screen.Diagnostics(screen.endpointId)
                                }
                            )
                        }
                        is Screen.Settings -> {
                            BackHandler { currentScreen = Screen.Dashboard }
                            SettingsScreen(
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Dashboard }
                            )
                        }
                    }
                }
            }
        }
    }
}
