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
    val allEndpoints: Flow<List<ApiEndpointEntity>> = apiDao.getAllEndpoints().map { rows ->
        rows.map { decryptAndMigrate(it) }
    }

    fun getEndpointById(id: Long): Flow<ApiEndpointEntity?> =
        apiDao.getEndpointById(id).map { it?.let { row -> decryptAndMigrate(row) } }

    suspend fun migrateLegacyApiKeys() {
        apiDao.getAllEndpointsSnapshot().forEach { row ->
            if (row.apiKey.isNotEmpty() && !secretStore.isEncrypted(row.apiKey)) {
                apiDao.migrateApiKey(row.id, row.apiKey, secretStore.encrypt(row.apiKey))
            }
        }
    }

    private suspend fun decryptAndMigrate(row: ApiEndpointEntity): ApiEndpointEntity {
        if (row.apiKey.isEmpty()) return row
        if (secretStore.isEncrypted(row.apiKey)) return row.copy(apiKey = secretStore.decrypt(row.apiKey))
        val encrypted = secretStore.encrypt(row.apiKey)
        val updatedRows = apiDao.migrateApiKey(row.id, row.apiKey, encrypted)
        if (updatedRows == 1) return row
        val latest = apiDao.getEndpointByIdSync(row.id) ?: return row
        return if (secretStore.isEncrypted(latest.apiKey)) latest.copy(apiKey = secretStore.decrypt(latest.apiKey)) else decryptAndMigrate(latest)
    }

    private suspend fun latestEndpoint(id: Long): ApiEndpointEntity? =
        apiDao.getEndpointByIdSync(id)?.let { decryptAndMigrate(it) }

    private fun encryptedApiKey(apiKey: String): String =
        if (secretStore.isEncrypted(apiKey)) apiKey else secretStore.encrypt(apiKey)

    private suspend fun persistEndpoint(endpoint: ApiEndpointEntity) {
        apiDao.updateEndpoint(endpoint.copy(apiKey = encryptedApiKey(endpoint.apiKey)))
    }

    fun getHistoryForEndpoint(endpointId: Long): Flow<List<CheckHistoryEntity>> = apiDao.getHistoryForEndpoint(endpointId)

    fun getCapabilityEvidence(identity: ModelIdentity): Flow<List<CapabilityEvidenceEntity>> =
        apiDao.getCapabilityEvidence(identity.endpointId, identity.provider, identity.baseUrl, identity.model)

    suspend fun saveCapabilityEvidence(identity: ModelIdentity, evidence: Collection<CapabilityEvidence>) {
        val rows = evidence.filter { it.testedAt > 0L }.map { item ->
            CapabilityEvidenceEntity(
                endpointId = identity.endpointId,
                provider = identity.provider,
                baseUrl = identity.baseUrl,
                model = identity.model,
                capability = item.capability.name,
                state = item.state.name,
                testedAt = item.testedAt,
                summary = item.summary.take(240)
            )
        }
        if (rows.isNotEmpty()) apiDao.upsertCapabilityEvidence(rows)
    }

    suspend fun addEndpoint(name: String, provider: String, baseUrl: String, apiKey: String, authHeaderStyle: String): Long {
        val entity = ApiEndpointEntity(name = name, provider = provider, baseUrl = baseUrl, apiKey = encryptedApiKey(apiKey), authHeaderStyle = authHeaderStyle)
        val id = apiDao.insertEndpoint(entity)
        val inserted = latestEndpoint(id)
        if (inserted != null) {
            runCheck(inserted)
            discoverModels(inserted)
        }
        return id
    }

    suspend fun importConnections(profiles: List<ApiEndpointEntity>) {
        require(profiles.isNotEmpty())
        val existing = apiDao.getAllEndpointsSnapshot().map { it.name.trim().lowercase() }.toSet()
        val names = profiles.map { it.name.trim().lowercase() }
        require(names.distinct().size == names.size && names.none { it in existing }) {
            "Duplicate connection name"
        }
        val rows = profiles.map { it.copy(id = 0, apiKey = secretStore.encrypt(it.apiKey)) }
        apiDao.insertImportedEndpoints(rows)
    }

    suspend fun updateEndpoint(endpoint: ApiEndpointEntity) {
        persistEndpoint(endpoint)
        refreshScore(endpoint.id)
    }

    suspend fun deleteEndpoint(endpoint: ApiEndpointEntity) {
        val stored = apiDao.getEndpointByIdSync(endpoint.id) ?: return
        apiDao.deleteEndpoint(stored)
    }

    suspend fun runCheck(endpoint: ApiEndpointEntity): HealthResult {
        val current = latestEndpoint(endpoint.id) ?: endpoint
        val result = HealthEngine.checkHealth(current.baseUrl, current.apiKey, current.authHeaderStyle, current.provider, current.timeoutMs)
        val latest = latestEndpoint(endpoint.id) ?: current
        persistEndpoint(EndpointStateMerger.afterHealthCheck(latest, result, System.currentTimeMillis()))
        refreshScore(endpoint.id)
        apiDao.insertHistory(CheckHistoryEntity(
            endpointId = endpoint.id, timestamp = System.currentTimeMillis(), latencyMs = result.latencyMs,
            statusCode = result.statusCode, resultCode = result.resultCode, message = result.message
        ))
        return result
    }

    suspend fun discoverModels(endpoint: ApiEndpointEntity): DiscoveryResult {
        val current = latestEndpoint(endpoint.id) ?: endpoint
        val result = HealthEngine.discoverModels(current.baseUrl, current.apiKey, current.authHeaderStyle, current.provider, current.timeoutMs)
        val latest = latestEndpoint(endpoint.id) ?: current
        persistEndpoint(EndpointStateMerger.afterDiscovery(latest, result))
        refreshScore(endpoint.id)
        return result
    }

    /**
     * Executes a user-initiated chat request without changing health-check state,
     * health scores, endpoint metadata, or health-check history.
     */
    suspend fun sendChatMessage(endpoint: ApiEndpointEntity, model: String, prompt: String): InferenceResult {
        val current = latestEndpoint(endpoint.id) ?: endpoint
        return HealthEngine.probeChatCompletion(
            current.baseUrl,
            current.apiKey,
            current.authHeaderStyle,
            current.provider,
            model,
            prompt,
            current.timeoutMs
        )
    }

    suspend fun probeInference(endpoint: ApiEndpointEntity, model: String, prompt: String = "Reply with OK"): InferenceResult {
        val current = latestEndpoint(endpoint.id) ?: endpoint
        val result = HealthEngine.probeChatCompletion(current.baseUrl, current.apiKey, current.authHeaderStyle, current.provider, model, prompt, current.timeoutMs)
        val latest = latestEndpoint(endpoint.id) ?: current
        persistEndpoint(EndpointStateMerger.afterInference(latest, result))
        refreshScore(endpoint.id)
        // Interactive chat is deliberately excluded from health-check history.
        return result
    }

    private suspend fun refreshScore(endpointId: Long) {
        val current = latestEndpoint(endpointId) ?: return
        val inferenceOk = when (current.chatStatus) {
            "SUPPORTED" -> true
            "UNSUPPORTED" -> false
            else -> null
        }
        val modelCount = current.discoveredModels.split(",").count { it.isNotBlank() }
        val summary = HealthScoreCalculator.calculateHealthScore(
            discoveryStatus = current.discoveryStatus.takeIf { it != "UNTESTED" },
            discoveryMessage = current.errorMessage,
            discoveryLatency = current.latencyMs.takeIf { it > 0 },
            modelCount = modelCount,
            inferenceOk = inferenceOk,
            inferenceCode = current.inferenceErrorCode,
            inferenceLatency = current.inferenceLatencyMs.takeIf { it > 0 },
            inferenceMessage = current.errorMessage
        )
        val latest = latestEndpoint(endpointId) ?: return
        persistEndpoint(latest.copy(
            healthScore = summary.score,
            status = if (summary.hasConflictingEvidence) "CONFLICTING_EVIDENCE" else latest.status
        ))
    }

    suspend fun getAllHistorySnapshot(): List<CheckHistoryEntity> = apiDao.getAllHistorySnapshot()

    suspend fun clearHistory() { apiDao.clearAllHistory() }
}
