package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ApiEndpointEntity
import com.example.ui.ApiTokenViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: ApiTokenViewModel,
    onNavigateToAdd: () -> Unit,
    onNavigateToDiagnostics: (Long) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val endpoints by viewModel.filteredEndpoints.collectAsState()
    val allEndpoints by viewModel.allEndpoints.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedProvider by viewModel.selectedProvider.collectAsState()
    val isCheckingAll by viewModel.isCheckingAll.collectAsState()

    val totalCount = allEndpoints.size
    val healthyCount = allEndpoints.count { it.status == "OK" }
    val warningCount = allEndpoints.count { it.status == "RATE_LIMITED" || it.status == "NOT_FOUND" }
    val failedCount = allEndpoints.count { it.status == "UNAUTHORIZED" || it.status == "FORBIDDEN" || it.status == "SERVER_ERROR" || it.status == "TIMEOUT" || it.status == "NETWORK_ERROR" }
    val avgLatency = if (allEndpoints.isNotEmpty()) allEndpoints.map { it.latencyMs }.average().toLong() else 0L

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("API Token Manager", fontWeight = FontWeight.Bold) },
                actions = {
                    if (isCheckingAll) {
                        OutlinedButton(
                            onClick = { viewModel.cancelBatchCheck() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("لغو بررسی")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.runAllChecks() },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("بررسی همه APIها")
                        }
                    }
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("add_api_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add API Endpoint")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SummaryItem(label = "Total", value = totalCount.toString(), color = MaterialTheme.colorScheme.primary)
                    SummaryItem(label = "Healthy", value = healthyCount.toString(), color = Color(0xFF10B981))
                    SummaryItem(label = "Warning", value = warningCount.toString(), color = Color(0xFFF59E0B))
                    SummaryItem(label = "Failed", value = failedCount.toString(), color = Color(0xFFEF4444))
                    SummaryItem(label = "Latency", value = "${avgLatency}ms", color = MaterialTheme.colorScheme.secondary)
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.searchQuery.value = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_input"),
                placeholder = { Text("Search APIs, providers, URLs...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear Search")
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            val providers = listOf("All", "OpenAI", "Anthropic", "Google Gemini", "OpenRouter", "DeepSeek", "Groq", "Custom")
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(providers) { provider ->
                    FilterChip(
                        selected = selectedProvider == provider,
                        onClick = { viewModel.selectedProvider.value = provider },
                        label = { Text(provider) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (endpoints.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.Api,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "No API endpoints found",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Tap the + button to add and monitor your first API key.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(endpoints) { endpoint ->
                        ApiEndpointCard(
                            endpoint = endpoint,
                            onTest = { viewModel.runCheck(endpoint) },
                            onClick = { onNavigateToDiagnostics(endpoint.id) },
                            onDelete = { viewModel.deleteEndpoint(endpoint) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun ApiEndpointCard(
    endpoint: ApiEndpointEntity,
    onTest: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (endpoint.status) {
        "OK" -> Color(0xFF10B981)
        "RATE_LIMITED", "NOT_FOUND" -> Color(0xFFF59E0B)
        "UNAUTHORIZED", "FORBIDDEN", "SERVER_ERROR", "TIMEOUT", "CORS_BLOCKED", "NETWORK_ERROR" -> Color(0xFFEF4444)
        else -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("api_card_${endpoint.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = endpoint.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = endpoint.provider,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = endpoint.baseUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "Score: ${endpoint.healthScore}%",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                    Text(
                        text = "Latency: ${endpoint.latencyMs}ms",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row {
                    IconButton(onClick = onTest, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Run Test", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
