package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ApiEndpointEntity
import com.example.data.ConnectionPortability
import com.example.ui.ApiTokenViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortabilityScreen(viewModel: ApiTokenViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val endpoints by viewModel.allEndpoints.collectAsState()
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var secrets by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var pasted by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<List<ApiEndpointEntity>?>(null) }
    var pendingFile by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    fun parse(text: String) {
        preview = null
        try {
            preview = ConnectionPortability.decode(text)
            message = "Review connections before importing."
        } catch (_: Exception) { message = "Invalid or unsupported connection file." }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                val content = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                        val buffer = CharArray(ConnectionPortability.MAX_CHARS + 1)
                        var count = 0
                        while (count < buffer.size) {
                            val n = reader.read(buffer, count, buffer.size - count)
                            if (n < 0) break
                            count += n
                        }
                        String(buffer, 0, count)
                    } ?: error("Cannot read")
                }
                parse(content)
            } catch (_: Exception) { message = "Could not read file." }
            finally { busy = false }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val content = pendingFile
        pendingFile = null
        if (uri != null && content != null) scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                        ?: error("Cannot write")
                }
                message = "Export saved."
            } catch (_: Exception) { message = "Could not save export." }
            finally { busy = false }
        }
    }
    fun export(destination: String) {
        try {
            val content = ConnectionPortability.encode(endpoints.filter { it.id in selected }, secrets, secrets)
            if (destination == "clipboard") {
                clipboard.setPrimaryClip(ClipData.newPlainText("PulseKey connections", content))
                message = "Copied to clipboard."
            } else {
                pendingFile = content
                save.launch("pulsekey-connections.json")
            }
        } catch (_: Exception) { message = "Export failed." }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Connection portability") }, navigationIcon = {
            TextButton(onClick = onBack) { Text("Back") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Export connections", style = MaterialTheme.typography.titleLarge)
            Text("Select connections. History and test results are never included.")
            endpoints.forEach { ep ->
                Row {
                    Checkbox(checked = ep.id in selected, onCheckedChange = {
                        selected = if (it) selected + ep.id else selected - ep.id
                    })
                    Text(ep.name, Modifier.padding(12.dp))
                }
            }
            Row {
                Checkbox(checked = secrets, onCheckedChange = { secrets = it })
                Text("Include API keys", Modifier.padding(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = selected.isNotEmpty() && !busy, onClick = {
                    if (secrets) confirm = "clipboard" else export("clipboard")
                }) { Text("Copy") }
                Button(enabled = selected.isNotEmpty() && !busy, onClick = {
                    if (secrets) confirm = "file" else export("file")
                }) { Text("Save file") }
            }
            HorizontalDivider()
            Text("Import connections", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = pasted, onValueChange = { if (it.length <= ConnectionPortability.MAX_CHARS) pasted = it },
                label = { Text("Paste connection JSON") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy && pasted.isNotBlank(), onClick = { parse(pasted) }) { Text("Preview") }
                Button(enabled = !busy, onClick = { open.launch(arrayOf("application/json", "text/plain")) }) { Text("Open file") }
            }
            preview?.let { profiles ->
                Text("Import ${profiles.size} connections: " + profiles.joinToString { it.name })
                Text("Existing names are not overwritten. Duplicate names reject the entire import.")
                Button(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        try {
                            viewModel.importConnections(profiles)
                            preview = null
                            pasted = ""
                            message = "Connections imported."
                        } catch (_: Exception) { message = "Import failed. Check for duplicate names or storage errors." }
                        finally { busy = false }
                    }
                }) { Text("Confirm import") }
                TextButton(onClick = { preview = null }) { Text("Cancel") }
            }
            if (message.isNotEmpty()) Text(message)
        }
    }
    confirm?.let { destination ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Export API keys?") },
            text = { Text("Keys will be readable in the exported data. Anyone with access to the clipboard or file may use them.") },
            confirmButton = { TextButton(onClick = { confirm = null; export(destination) }) { Text("Export keys") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } })
    }
}
