package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ApiEndpointEntity
import com.example.data.CheckHistoryEntity
import com.example.data.HealthScoreCalculator
import com.example.ui.ApiTokenViewModel
import com.example.ui.components.HealthScoreCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    endpointId: Long,
    viewModel: ApiTokenViewModel,
    onBack: () -> Unit
) {
    val endpoints by viewModel.allEndpoints.collectAsState()
    val endpoint = endpoints.find { it.id == endpointId }
    val history by viewModel.getHistory(endpointId).collectAsState(initial = emptyList())
    val activeLoadingId by viewModel.activeLoadingEndpointId.collectAsState()
    val inferenceLoadingId by viewModel.inferenceLoadingEndpointId.collectAsState()

    var modelInput by remember(endpoint?.selectedModel) { mutableStateOf(endpoint?.selectedModel ?: "") }
    var chatPrompt by remember { mutableStateOf("") }
    val chatResult by viewModel.chatResult.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(endpoint?.name ?: "Diagnostics", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (endpoint != null) {
                        IconButton(onClick = { viewModel.runCheck(endpoint) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Run Test")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    ) { padding ->
        if (endpoint == null) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Endpoint not found")
            }
        } else {
            val isDiscovering = activeLoadingId == endpoint.id
            val isInferencing = inferenceLoadingId == endpoint.id
            val discoveredList = if (endpoint.discoveredModels.isNotBlank()) endpoint.discoveredModels.split(",") else emptyList()

            val inferenceOk = when (endpoint.chatStatus) {
                "SUPPORTED" -> true
                "UNSUPPORTED" -> false
                else -> null
            }
            val modelCount = if (endpoint.discoveredModels.isNotBlank()) endpoint.discoveredModels.split(",").size else 0
            val summary = HealthScoreCalculator.calculateHealthScore(
                discoveryStatus = endpoint.discoveryStatus.takeIf { it != "UNTESTED" },
                discoveryMessage = endpoint.errorMessage,
                discoveryLatency = endpoint.latencyMs.takeIf { it > 0 },
                modelCount = modelCount,
                inferenceOk = inferenceOk,
                inferenceCode = endpoint.inferenceErrorCode,
                inferenceLatency = endpoint.inferenceLatencyMs.takeIf { it > 0 },
                inferenceMessage = endpoint.errorMessage
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Health Score Card
                HealthScoreCard(
                    apiName = endpoint.name,
                    summary = summary,
                    latencyMs = endpoint.latencyMs.takeIf { it > 0 }
                )

                // Actionable Error Resolution Guide
                TroubleshootingGuideCard(status = endpoint.status, message = endpoint.errorMessage)

                // Model Discovery & Inference Probe Section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Model Discovery & Test Inference", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (isDiscovering) {
                                OutlinedButton(onClick = { viewModel.cancelDiscovery() }, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Cancel")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.discoverModels(endpoint) }
                                ) {
                                    Text("Discover Models")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = {
                                modelInput = it
                                viewModel.updateEndpoint(endpoint.copy(selectedModel = it))
                            },
                            label = { Text("Model ID (for Inference Probe)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(value = chatPrompt, onValueChange = { chatPrompt = it }, label = { Text("Chat message") }, placeholder = { Text("Write a prompt for the selected model") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6)

                        if (discoveredList.isNotEmpty()) {
                            Text("Discovered Models (${discoveredList.size}):", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                discoveredList.forEach { m ->
                                    AssistChip(
                                        onClick = {
                                            modelInput = m
                                            viewModel.updateEndpoint(endpoint.copy(selectedModel = m))
                                        },
                                        label = { Text(m, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        val knownModels = when {
                            endpoint.provider.contains("gemini", true) || endpoint.provider.contains("google", true) -> listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
                            endpoint.provider.contains("anthropic", true) || endpoint.provider.contains("claude", true) -> listOf("claude-sonnet-4-20250514", "claude-3-7-sonnet-latest", "claude-3-5-haiku-latest")
                            else -> listOf("gpt-4o-mini", "gpt-4o", "o3-mini")
                        }
                        Text("Known model suggestions (not live-verified)", style = MaterialTheme.typography.labelMedium)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            knownModels.filterNot { it in discoveredList }.forEach { model ->
                                TextButton(onClick = { modelInput = model; viewModel.updateEndpoint(endpoint.copy(selectedModel = model)) }) { Text(model) }
                            }
                        }

                        if (isInferencing) {
                            OutlinedButton(
                                onClick = { viewModel.cancelInference() },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cancel Inference Probe")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (modelInput.isNotBlank()) {
                                        viewModel.probeInference(endpoint, modelInput, chatPrompt)
                                    }
                                },
                                enabled = modelInput.isNotBlank() && chatPrompt.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Test Inference ('Reply with OK')")
                            }
                        }

                        if (chatResult != null) { val result = chatResult!!; Card(modifier = Modifier.fillMaxWidth()) { Column(modifier = Modifier.padding(12.dp)) { Text(if (result.success) "Model response" else "Request failed", fontWeight = FontWeight.Bold); Text(result.preview ?: result.message); Text("HTTP " + result.statusCode + " · " + result.latencyMs + " ms") } } }
                        if (!endpoint.inferencePreview.isNullOrBlank()) {
                            Text("Last Inference Success: \"${endpoint.inferencePreview}\" (${endpoint.inferenceLatencyMs}ms)", style = MaterialTheme.typography.bodySmall, color = Color(0xFF10B981))
                        }
                    }
                }

                // Capability Matrix
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Capability Matrix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Models Endpoint (/models):")
                            Text(endpoint.modelsStatus, fontWeight = FontWeight.Bold, color = capabilityColor(endpoint.modelsStatus))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Chat Inference (/chat or generate):")
                            Text(endpoint.chatStatus, fontWeight = FontWeight.Bold, color = capabilityColor(endpoint.chatStatus))
                        }
                    }
                }

                Text("Check History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (history.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text("No check history recorded yet.", color = MaterialTheme.colorScheme.outline)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(history) { item ->
                            HistoryItemCard(item)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TroubleshootingGuideCard(status: String, message: String?) {
    val guideText = when (status) {
        "UNAUTHORIZED" -> "راهنمای رفع خطا: کلید API نامعتبر است یا منقضی شده. لطفاً کلید جدیدی از پنل پرووایدر دریافت و وارد کنید."
        "FORBIDDEN" -> "راهنمای رفع خطا: دسترسی به این سرویس ممنوع است. بررسی کنید که آیا پروژه یا کلید شما مجوز دسترسی به این مدل/منطقه را دارد یا خیر."
        "NOT_FOUND" -> "راهنمای رفع خطا: آدرس Base URL یا مسیر درخواست اشتباه است (خطای 404). بررسی کنید که پیشوند /v1 یا مسیرهای اختصاصی به درستی وارد شده باشند."
        "RATE_LIMITED" -> "راهنمای رفع خطا: محدودیت تعداد درخواست (Rate Limit) فعال شده است. چند لحظه صبر کنید یا بازه بررسی خودکار را افزایش دهید."
        "TIMEOUT" -> "راهنمای رفع خطا: اتمام زمان انتظار (Timeout). اتصال اینترنت خود را بررسی کنید یا مقدار Timeout را در تنظیمات افزایش دهید."
        "CONFLICTING_EVIDENCE" -> "راهنمای رفع خطا: لیست مدل‌ها بارگذاری شد اما اجرای چت ناموفق بود. ممکن است کلید شما دسترسی خواندن مدل‌ها را داشته باشد اما اجازه inference نداشته باشد."
        "CORS_BLOCKED" -> "راهنمای رفع خطا: مسدودسازی CORS. مطمئن شوید درخواست‌ها به درستی پروکسی یا مجاز شده‌اند."
        else -> return
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Text(text = guideText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
fun HistoryItemCard(item: CheckHistoryEntity) {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    val dateStr = dateFormat.format(Date(item.timestamp))

    val statusColor = when (item.resultCode) {
        "OK" -> Color(0xFF10B981)
        else -> Color(0xFFEF4444)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.resultCode, fontWeight = FontWeight.Bold, color = statusColor)
                Text(item.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${item.latencyMs}ms", fontWeight = FontWeight.SemiBold)
                Text("HTTP ${item.statusCode}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


private fun capabilityColor(state: String): Color = when (state) {
    "SUPPORTED" -> Color(0xFF10B981)
    "UNSUPPORTED" -> Color(0xFFEF4444)
    "UNKNOWN" -> Color(0xFFF59E0B)
    else -> Color(0xFF64748B)
}
