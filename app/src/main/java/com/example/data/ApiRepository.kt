package com.example.data

import com.example.network.DiscoveryResult
import com.example.network.HealthEngine
import com.example.network.HealthResult
import com.example.network.InferenceResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ApiRepository(
    private val apiDao: ApiDao,
    private val secretStore: SecretStore
) {
    val allEndpoints: Flow<List<ApiEndpointEntity>> = apiDao.getAllEndpoints().map { endpoints ->
        endpoints.map { decryptAndMigrate(it) }
    }

    fun getEndpointById(id: Long): Flow<ApiEndpointEntity?> =
        apiDao.getEndpointById(id).map { endpoint -> endpoint?.let { decryptAndMigrate(it) } }

    /** Encrypts any credentials left in plaintext by versions predating SecretStore. */
    suspend fun migrateLegacyApiKeys() {
        apiDao.getAllEndpointsSnapshot().forEach { endpoint ->
            if (endpoint.apiKey.isNotEmpty() && !secretStore.isEncrypted(endpoint.apiKey)) {
                apiDao.migrateApiKey(endpoint.id, endpoint.apiKey, secretStore.encrypt(endpoint.apiKey))
            }
        }
    }

    private suspend fun decryptAndMigrate(endpoint: ApiEndpointEntity): ApiEndpointEntity {
        if (endpoint.apiKey.isEmpty()) return endpoint
        if (secretStore.isEncrypted(endpoint.apiKey)) {
            return endpoint.copy(apiKey = secretStore.decrypt(endpoint.apiKey))
        }
        val encrypted = secretStore.encrypt(endpoint.apiKey)
        val updatedRows = apiDao.migrateApiKey(endpoint.id, endpoint.apiKey, encrypted)
        if (updatedRows == 1) return endpoint

        // A concurrent edit may have replaced the legacy key while migration was running.
        val latest = apiDao.getEndpointByIdSync(endpoint.id) ?: return endpoint
        return if (secretStore.isEncrypted(latest.apiKey)) {
            latest.copy(apiKey = secretStore.decrypt(latest.apiKey))
        } else {
            decryptAndMigrate(latest)
        }
    }

    private fun encryptedApiKey(apiKey: String): String =
        if (secretStore.isEncrypted(apiKey)) apiKey else secretStore.encrypt(apiKey)

    private suspend fun persistEndpoint(endpoint: ApiEndpointEntity) {
        apiDao.updateEndpoint(endpoint.copy(apiKey = encryptedApiKey(endpoint.apiKey)))
    }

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
            apiKey = encryptedApiKey(apiKey),
            authHeaderStyle = authHeaderStyle,
            isEnabled = true,
            lastCheckedAt = 0L,
            healthScore = 0,
            latencyMs = 0L,
            status = "UNTESTED"
        )
        val id = apiDao.insertEndpoint(entity)
        val inserted = apiDao.getEndpointByIdSync(id)?.let { decryptAndMigrate(it) }
        if (inserted != null) {
            runCheck(inserted)
            discoverModels(inserted)
        }
        return id
    }

    suspend fun updateEndpoint(endpoint: ApiEndpointEntity) {
        persistEndpoint(endpoint)
        refreshScore(endpoint.id)
    }

    suspend fun deleteEndpoint(endpoint: ApiEndpointEntity) {
        // AES-GCM uses a fresh IV on every encryption, so delete the exact stored row.
        val storedEndpoint = apiDao.getEndpointByIdSync(endpoint.id) ?: return
        apiDao.deleteEndpoint(storedEndpoint)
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
        persistEndpoint(updated)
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
        persistEndpoint(updated)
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
        persistEndpoint(updated)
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
