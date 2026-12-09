package com.example.data

import com.example.network.DiscoveryResult
import com.example.network.HealthEngine
import com.example.network.HealthResult
import com.example.network.InferenceResult
import kotlinx.coroutines.flow.Flow

class ApiRepository(private val apiDao: ApiDao) {
    val allEndpoints: Flow<List<ApiEndpointEntity>> = apiDao.getAllEndpoints()

    fun getEndpointById(id: Long): Flow<ApiEndpointEntity?> = apiDao.getEndpointById(id)

    fun getHistoryForEndpoint(endpointId: Long): Flow<List<CheckHistoryEntity>> =
        apiDao.getHistoryForEndpoint(endpointId)

    suspend fun addEndpoint(
        name: String,
        provider: String,
        baseUrl: String,
        apiKey: String,
        authHeaderStyle: String
    ): Long {
        val entity = ApiEndpointEntity(
            name = name,
            provider = provider,
            baseUrl = baseUrl,
            apiKey = apiKey,
            authHeaderStyle = authHeaderStyle,
            isEnabled = true,
            lastCheckedAt = 0L,
            healthScore = 0,
            latencyMs = 0L,
            status = "UNTESTED"
        )
        val id = apiDao.insertEndpoint(entity)
        val inserted = apiDao.getEndpointByIdSync(id)
        if (inserted != null) {
            runCheck(inserted)
            discoverModels(inserted)
        }
        return id
    }

    suspend fun updateEndpoint(endpoint: ApiEndpointEntity) {
        apiDao.updateEndpoint(endpoint)
        refreshScore(endpoint.id)
    }

    suspend fun deleteEndpoint(endpoint: ApiEndpointEntity) {
        apiDao.deleteEndpoint(endpoint)
    }

    suspend fun runCheck(endpoint: ApiEndpointEntity): HealthResult {
        val result = HealthEngine.checkHealth(
            baseUrl = endpoint.baseUrl,
            apiKey = endpoint.apiKey,
            authHeaderStyle = endpoint.authHeaderStyle,
            provider = endpoint.provider
        )

        val updated = endpoint.copy(
            lastCheckedAt = System.currentTimeMillis(),
            latencyMs = result.latencyMs,
            status = result.resultCode,
            errorMessage = if (result.resultCode == "OK") null else result.message
        )
        apiDao.updateEndpoint(updated)
        refreshScore(endpoint.id)

        val history = CheckHistoryEntity(
            endpointId = endpoint.id,
            timestamp = System.currentTimeMillis(),
            latencyMs = result.latencyMs,
            statusCode = result.statusCode,
            resultCode = result.resultCode,
            message = result.message
        )
        apiDao.insertHistory(history)

        return result
    }

    suspend fun discoverModels(endpoint: ApiEndpointEntity): DiscoveryResult {
        val res = HealthEngine.discoverModels(
            baseUrl = endpoint.baseUrl,
            apiKey = endpoint.apiKey,
            authHeaderStyle = endpoint.authHeaderStyle,
            provider = endpoint.provider
        )

        val modelsStr = res.models.joinToString(",")
        val modelsStatus = if (res.state == "DISCOVERY_SUCCESS") "SUPPORTED" else "UNSUPPORTED"
        val selected = if (endpoint.selectedModel.isNullOrBlank() && res.models.isNotEmpty()) res.models.first() else endpoint.selectedModel

        val updated = endpoint.copy(
            discoveryStatus = res.state,
            modelsStatus = modelsStatus,
            discoveredModels = modelsStr,
            selectedModel = selected
        )
        apiDao.updateEndpoint(updated)
        refreshScore(endpoint.id)
        return res
    }

    suspend fun probeInference(endpoint: ApiEndpointEntity, model: String): InferenceResult {
        val res = HealthEngine.probeChatCompletion(
            baseUrl = endpoint.baseUrl,
            apiKey = endpoint.apiKey,
            authHeaderStyle = endpoint.authHeaderStyle,
            provider = endpoint.provider,
            model = model
        )

        val chatStatus = if (res.success) "SUPPORTED" else "UNSUPPORTED"
        val status = if (!res.success && endpoint.discoveryStatus == "DISCOVERY_SUCCESS" && (res.statusCode == 401 || res.statusCode == 403 || res.statusCode == 404)) {
            "CONFLICTING_EVIDENCE"
        } else {
            endpoint.status
        }

        val updated = endpoint.copy(
            chatStatus = chatStatus,
            inferenceLatencyMs = res.latencyMs,
            inferencePreview = res.preview,
            status = status,
            errorMessage = if (res.success) null else res.message
        )
        apiDao.updateEndpoint(updated)
        refreshScore(endpoint.id)

        val history = CheckHistoryEntity(
            endpointId = endpoint.id,
            timestamp = System.currentTimeMillis(),
            latencyMs = res.latencyMs,
            statusCode = res.statusCode,
            resultCode = if (res.success) "OK" else "INFERENCE_FAILED",
            message = res.message
        )
        apiDao.insertHistory(history)

        return res
    }

    private suspend fun refreshScore(endpointId: Long) {
        val current = apiDao.getEndpointByIdSync(endpointId) ?: return
        val inferenceOk = when (current.chatStatus) {
            "SUPPORTED" -> true
            "UNSUPPORTED" -> false
            else -> null
        }
        val modelCount = if (current.discoveredModels.isNotBlank()) current.discoveredModels.split(",").size else 0
        val summary = HealthScoreCalculator.calculateHealthScore(
            discoveryStatus = current.discoveryStatus.takeIf { it != "UNTESTED" },
            discoveryMessage = current.errorMessage,
            discoveryLatency = current.latencyMs.takeIf { it > 0 },
            modelCount = modelCount,
            inferenceOk = inferenceOk,
            inferenceCode = if (current.chatStatus == "UNSUPPORTED") "SERVER_ERROR" else null,
            inferenceLatency = current.inferenceLatencyMs.takeIf { it > 0 },
            inferenceMessage = current.errorMessage
        )
        val updated = current.copy(
            healthScore = summary.score,
            status = if (summary.hasConflictingEvidence) "CONFLICTING_EVIDENCE" else current.status
        )
        apiDao.updateEndpoint(updated)
    }

    suspend fun getAllHistorySnapshot(): List<CheckHistoryEntity> =
        apiDao.getAllHistorySnapshot()

    suspend fun clearHistory() {
        apiDao.clearAllHistory()
    }
}
