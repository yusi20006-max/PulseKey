package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CatalogModel
import com.example.data.ModelCatalog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelCatalogScreen(
    selectedProvider: String?,
    selectedModel: String?,
    onBack: () -> Unit,
    onSelectModel: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val groups = ModelCatalog.models
        .filter { model ->
            query.isBlank() ||
                model.modelId.contains(query, ignoreCase = true) ||
                model.provider.contains(query, ignoreCase = true) ||
                model.notes.contains(query, ignoreCase = true)
        }
        .groupBy { it.provider }
        .toList()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Model catalog", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
        ) {
            Text(
                ModelCatalog.metadataStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search provider or model ID") },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                groups.forEach { (provider, models) ->
                    item(key = "header-$provider") {
                        Text(
                            provider,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(models, key = { it.modelId }) { model ->
                        CatalogModelCard(
                            model = model,
                            isSelected = selectedModel == model.modelId,
                            canSelect = providerMatches(selectedProvider, provider),
                            onSelect = { onSelectModel(model.modelId) }
                        )
                    }
                }
                if (groups.isEmpty()) {
                    item { Text("No matching models.", color = MaterialTheme.colorScheme.outline) }
                }
            }
        }
    }
}

@Composable
private fun CatalogModelCard(
    model: CatalogModel,
    isSelected: Boolean,
    canSelect: Boolean,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(model.modelId, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(model.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                model.capabilities.forEach { capability ->
                    AssistChip(onClick = {}, label = { Text(capability) }, enabled = false)
                }
            }
            Text(
                "Account availability: not checked",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Button(
                onClick = onSelect,
                enabled = canSelect,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when {
                        isSelected -> "Selected model"
                        canSelect -> "Use this model"
                        else -> "Different provider"
                    }
                )
            }
        }
    }
}

private fun providerMatches(selectedProvider: String?, catalogProvider: String): Boolean {
    val selected = selectedProvider?.lowercase()?.trim().orEmpty()
    val catalog = catalogProvider.lowercase()
    if (selected.isBlank()) return false
    return when (catalog) {
        "google gemini" -> selected.contains("google") || selected.contains("gemini")
        "openai" -> selected == "openai"
        "anthropic" -> selected.contains("anthropic") || selected.contains("claude")
        "deepseek" -> selected.contains("deepseek")
        "groq" -> selected.contains("groq")
        "openrouter" -> selected.contains("openrouter")
        else -> selected == catalog
    }
}
