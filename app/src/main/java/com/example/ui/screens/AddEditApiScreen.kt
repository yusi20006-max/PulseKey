package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.ApiTokenViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditApiScreen(
    viewModel: ApiTokenViewModel,
    onBack: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf("OpenAI") }
    var baseUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var apiKey by remember { mutableStateOf("") }
    var authHeaderStyle by remember { mutableStateOf("Bearer") }
    var passwordVisible by remember { mutableStateOf(false) }

    val providers = listOf("OpenAI", "Anthropic", "Google Gemini", "OpenRouter", "DeepSeek", "Groq", "Custom")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add API Endpoint", fontWeight = FontWeight.Bold) },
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Configuration Name") },
                modifier = Modifier.fillMaxWidth().testTag("api_name_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Text("Provider", style = MaterialTheme.typography.labelLarge)
            var expanded by remember { mutableStateOf(false) }

            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    value = provider,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) }
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    providers.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p) },
                            onClick = {
                                provider = p
                                expanded = false
                                when (p) {
                                    "OpenAI" -> { baseUrl = "https://api.openai.com/v1"; authHeaderStyle = "Bearer" }
                                    "Anthropic" -> { baseUrl = "https://api.anthropic.com/v1"; authHeaderStyle = "X-Api-Key" }
                                    "Google Gemini" -> { baseUrl = "https://generativelanguage.googleapis.com/v1beta"; authHeaderStyle = "X-Goog-Api-Key" }
                                    "OpenRouter" -> { baseUrl = "https://openrouter.ai/api/v1"; authHeaderStyle = "Bearer" }
                                    "DeepSeek" -> { baseUrl = "https://api.deepseek.com/v1"; authHeaderStyle = "Bearer" }
                                    "Groq" -> { baseUrl = "https://api.groq.com/openai/v1"; authHeaderStyle = "Bearer" }
                                    else -> { baseUrl = "https://api.custom.com/v1"; authHeaderStyle = "Bearer" }
                                }
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                modifier = Modifier.fillMaxWidth().testTag("base_url_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key / Token") },
                modifier = Modifier.fillMaxWidth().testTag("api_key_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    val image = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(image, contentDescription = "Toggle password visibility")
                    }
                }
            )

            OutlinedTextField(
                value = authHeaderStyle,
                onValueChange = { authHeaderStyle = it },
                label = { Text("Auth Header Style (Bearer, X-Goog-Api-Key, etc.)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (name.isNotBlank() && baseUrl.isNotBlank() && apiKey.isNotBlank()) {
                        viewModel.addEndpoint(name, provider, baseUrl, apiKey, authHeaderStyle)
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_api_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save & Test Connection", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
