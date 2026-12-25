package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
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
import com.example.data.ModelCapability
import com.example.data.ModelIdentity
import com.example.data.CapabilityState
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
    onBack: () -> Unit,
    onNavigateToModelCatalog: (Long) -> Unit
) {
    val endpoints by viewModel.allEndpoints.collectAsState()
    val endpoint = endpoints.find { it.id == endpointId }
    val history by viewModel.getHistory(endpointId).collectAsState(initial = emptyList())
    val activeLoadingId by viewModel.activeLoadingEndpointId.collectAsState()
    val inferenceLoadingId by viewModel.inferenceLoadingEndpointId.collectAsState()

    var modelInput by remember(endpoint?.selectedModel) { mutableStateOf(endpoint?.selectedModel ?: "") }
    var chatPrompt by remember { mutableStateOf("") }
    val chatResult by viewModel.chatResult.collectAsState()
    val capabilitySnapshots by viewModel.capabilitySnapshots.collectAsState()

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
                            Text("Model discovery and interactive chat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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

                        OutlinedButton(
                            onClick = { onNavigateToModelCatalog(endpoint.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Browse model catalog")
                        }

                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = {
                                modelInput = it
                                viewModel.updateEndpoint(endpoint.copy(selectedModel = it))
                            },
                            label = { Text("Selected model ID") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Text("Interactive chat test (separate from health checks)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = chatPrompt,
                            onValueChange = { chatPrompt = it },
                            label = { Text("Your message") },
                            placeholder = { Text("Write a prompt and send it to this model") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6
                        )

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


                        if (isInferencing) {
                            OutlinedButton(
                                onClick = { viewModel.cancelInference() },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cancel chat request")
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (modelInput.isNotBlank()) {
                                        viewModel.sendChatMessage(endpoint, modelInput, chatPrompt)
                                    }
                                },
                                enabled = modelInput.isNotBlank() && chatPrompt.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Send message")
                            }
                        }

                        if (chatResult != null) {
                            val result = chatResult!!
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (result.success) "Assistant response" else "Chat request failed", fontWeight = FontWeight.Bold)
                                    Text(result.preview ?: result.message)
                                    Text("HTTP ${result.statusCode} · ${result.latencyMs} ms", style = MaterialTheme.typography.labelSmall)
                                    if (!result.success) {
                                        Text("Check the model ID, API-key permissions, provider quota, and connection URL.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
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

                // Evidence is tied to this exact endpoint and model; catalog hints never set these states.
                val capabilitySnapshot = modelInput.takeIf { it.isNotBlank() }?.let {
                    capabilitySnapshots[ModelIdentity.from(endpoint, it)]
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Selected model capabilities", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Only a successful real chat response verifies text chat. Other capabilities remain untested until their dedicated probes are run.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ModelCapability.values().forEach { capability ->
                            val state = capabilitySnapshot?.evidence?.get(capability)?.state ?: CapabilityState.NOT_TESTED
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(capability.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(state.name, fontWeight = FontWeight.Bold, color = capabilityEvidenceColor(state))
                            }
                        }
                        capabilitySnapshot?.evidence?.get(ModelCapability.CHAT)?.let { evidence ->
                            Text(
                                "Evidence: ${evidence.summary} · ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(evidence.testedAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("Health-check history", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (history.isEmpty()) {
                    Text("No health-check history recorded yet.", color = MaterialTheme.colorScheme.outline)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        history.forEach { item -> HistoryItemCard(item) }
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

private fun capabilityEvidenceColor(state: CapabilityState): Color = when (state) {
    CapabilityState.SUPPORTED -> Color(0xFF10B981)
    CapabilityState.UNSUPPORTED -> Color(0xFFEF4444)
    CapabilityState.UNKNOWN -> Color(0xFFF59E0B)
    CapabilityState.NOT_TESTED -> Color(0xFF64748B)
}
