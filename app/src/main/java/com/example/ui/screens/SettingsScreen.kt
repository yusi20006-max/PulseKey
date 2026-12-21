package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.ApiTokenViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ApiTokenViewModel,
    onBack: () -> Unit
) {
    var showPortability by remember { mutableStateOf(false) }
    if (showPortability) {
        PortabilityScreen(viewModel = viewModel, onBack = { showPortability = false })
        return
    }
    val scope = rememberCoroutineScope()
    var showClearedDialog by remember { mutableStateOf(false) }
    var exportJsonResult by remember { mutableStateOf<String?>(null) }
    var includeSecrets by remember { mutableStateOf(false) }
    var showSecretConfirmation by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val endpoints by viewModel.allEndpoints.collectAsState()

    fun createExport(includeSecretsConfirmed: Boolean) {
        scope.launch {
            exportJsonResult = viewModel.exportSnapshot(
                endpoints = endpoints,
                includeSecrets = includeSecretsConfirmed,
                explicitWarningConfirmed = includeSecretsConfirmed
            )
            showExportDialog = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Storage", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(onClick = { showPortability = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Import / Export Connections")
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Secure Export & Snapshot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Export API endpoints, configuration and check history as JSON. API keys are excluded unless you separately confirm their inclusion.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { includeSecrets = !includeSecrets }
                    ) {
                        Checkbox(
                            checked = includeSecrets,
                            onCheckedChange = { includeSecrets = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Include API Keys (Secrets)", style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = {
                            if (includeSecrets) {
                                showSecretConfirmation = true
                            } else {
                                createExport(includeSecretsConfirmed = false)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Export JSON Snapshot")
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Local Storage Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("API keys and check histories are stored locally on this device using Room Database.", style = MaterialTheme.typography.bodyMedium)

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                viewModel.clearHistory()
                                showClearedDialog = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear All Check History", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("About PulseKey", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Version 1.0.0", style = MaterialTheme.typography.bodyMedium)
                    Text("Designed for mobile-friendly API health checks, latency monitoring, and multi-provider token management.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                }
            }
        }
    }

    if (showSecretConfirmation) {
        AlertDialog(
            onDismissRequest = { showSecretConfirmation = false },
            title = { Text("Confirm secret export") },
            text = {
                Text("This export will contain API keys in readable form. Anyone who receives the JSON file may use those credentials. Continue only if you trust the destination and have a secure way to store the file.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSecretConfirmation = false
                        createExport(includeSecretsConfirmed = true)
                    }
                ) {
                    Text("Include keys and export")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSecretConfirmation = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showClearedDialog) {
        AlertDialog(
            onDismissRequest = { showClearedDialog = false },
            title = { Text("History Cleared") },
            text = { Text("All check history logs have been successfully cleared.") },
            confirmButton = {
                TextButton(onClick = { showClearedDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    if (showExportDialog && exportJsonResult != null) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exported JSON Snapshot") },
            text = {
                Box(modifier = Modifier.heightIn(max = 300.dp)) {
                    Text(exportJsonResult ?: "", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
