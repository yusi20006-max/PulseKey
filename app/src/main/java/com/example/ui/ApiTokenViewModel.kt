package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ApiEndpointEntity
import com.example.data.ApiRepository
import com.example.data.AppDatabase
import com.example.data.CheckHistoryEntity
import com.example.data.CapabilityEvidencePolicy
import com.example.data.CapabilitySnapshot
import com.example.data.CapabilityEvidenceEntity
import com.example.data.ModelIdentity
import com.example.data.SafeTransferManager
import com.example.data.SecretStore
import com.example.network.InferenceResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ApiTokenViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: ApiRepository

    private var discoveryJob: Job? = null
    private var inferenceJob: Job? = null
    private var batchJob: Job? = null

    init {
        val db = AppDatabase.getDatabase(application)
        repository = ApiRepository(db.apiDao(), SecretStore())
        viewModelScope.launch {
            repository.migrateLegacyApiKeys()
        }
    }

    val allEndpoints: StateFlow<List<ApiEndpointEntity>> = repository.allEndpoints
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchQuery = MutableStateFlow("")
    val selectedProvider = MutableStateFlow("All")
    val selectedStatus = MutableStateFlow("All")
    val isCheckingAll = MutableStateFlow(false)

    val activeLoadingEndpointId = MutableStateFlow<Long?>(null)
    val inferenceLoadingEndpointId = MutableStateFlow<Long?>(null)
    val chatResult = MutableStateFlow<InferenceResult?>(null)
    // Evidence is scoped to the exact endpoint/provider/base URL/model identity.
    // It is intentionally session-scoped until the dedicated Room history phase.
    val capabilitySnapshots = MutableStateFlow<Map<ModelIdentity, CapabilitySnapshot>>(emptyMap())

    val filteredEndpoints: StateFlow<List<ApiEndpointEntity>> = combine(
        allEndpoints,
        searchQuery,
        selectedProvider,
        selectedStatus
    ) { endpoints, query, provider, status ->
        endpoints.filter { endpoint ->
            val matchesSearch = query.isBlank() ||
                    endpoint.name.contains(query, ignoreCase = true) ||
                    endpoint.provider.contains(query, ignoreCase = true) ||
                    endpoint.baseUrl.contains(query, ignoreCase = true)

            val matchesProvider = provider == "All" || endpoint.provider.equals(provider, ignoreCase = true)
            val matchesStatus = status == "All" || endpoint.status.equals(status, ignoreCase = true)

            matchesSearch && matchesProvider && matchesStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addEndpoint(
        name: String,
        provider: String,
        baseUrl: String,
        apiKey: String,
        authHeaderStyle: String
    ) {
        viewModelScope.launch {
            repository.addEndpoint(name, provider, baseUrl, apiKey, authHeaderStyle)
        }
    }

    fun updateEndpoint(endpoint: ApiEndpointEntity) {
        viewModelScope.launch {
            repository.updateEndpoint(endpoint)
        }
    }

    fun deleteEndpoint(endpoint: ApiEndpointEntity) {
        viewModelScope.launch {
            repository.deleteEndpoint(endpoint)
        }
    }

    fun runCheck(endpoint: ApiEndpointEntity) {
        viewModelScope.launch {
            activeLoadingEndpointId.value = endpoint.id
            repository.runCheck(endpoint)
            repository.discoverModels(endpoint)
            activeLoadingEndpointId.value = null
        }
    }

    fun discoverModels(endpoint: ApiEndpointEntity) {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            activeLoadingEndpointId.value = endpoint.id
            try {
                repository.discoverModels(endpoint)
            } finally {
                activeLoadingEndpointId.value = null
            }
        }
    }

    fun cancelDiscovery() {
        discoveryJob?.cancel()
        activeLoadingEndpointId.value = null
    }

    fun sendChatMessage(endpoint: ApiEndpointEntity, model: String, prompt: String) {
        inferenceJob?.cancel()
        inferenceJob = viewModelScope.launch {
            inferenceLoadingEndpointId.value = endpoint.id
            chatResult.value = null
            try {
                val result = repository.sendChatMessage(endpoint, model, prompt)
                chatResult.value = result
                val identity = ModelIdentity.from(endpoint, model)
                val snapshot = CapabilityEvidencePolicy.afterChatTest(identity, result, System.currentTimeMillis())
                capabilitySnapshots.value = capabilitySnapshots.value + (identity to snapshot)
                repository.saveCapabilityEvidence(identity, snapshot.evidence.values)
            } finally {
                inferenceLoadingEndpointId.value = null
            }
        }
    }

    fun cancelInference() {
        inferenceJob?.cancel()
        inferenceLoadingEndpointId.value = null
    }

    fun runAllChecks() {
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            isCheckingAll.value = true
            try {
                for (endpoint in allEndpoints.value) {
                    if (endpoint.isEnabled) {
                        repository.runCheck(endpoint)
                        repository.discoverModels(endpoint)
                    }
                }
            } finally {
                isCheckingAll.value = false
            }
        }
    }

    fun cancelBatchCheck() {
        batchJob?.cancel()
        isCheckingAll.value = false
    }

    fun getHistory(endpointId: Long): Flow<List<CheckHistoryEntity>> {
        return repository.getHistoryForEndpoint(endpointId)
    }

    fun getCapabilityEvidence(identity: ModelIdentity): Flow<List<CapabilityEvidenceEntity>> =
        repository.getCapabilityEvidence(identity)

    suspend fun exportSnapshot(
        endpoints: List<ApiEndpointEntity>,
        includeSecrets: Boolean,
        explicitWarningConfirmed: Boolean
    ): String {
        val history = repository.getAllHistorySnapshot()
        return SafeTransferManager.exportSafeSnapshot(
            endpoints = endpoints,
            history = history,
            includeSecrets = includeSecrets,
            explicitWarningConfirmed = explicitWarningConfirmed
        )
    }

    suspend fun importConnections(profiles: List<ApiEndpointEntity>) {
        repository.importConnections(profiles)
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }
}
