package com.example.data

import com.example.network.DiscoveryResult
import com.example.network.InferenceResult
import com.example.network.HealthResult

/** Applies only fields owned by an operation to a freshly re-read Room entity. */
internal object EndpointStateMerger {
    fun afterHealthCheck(latest: ApiEndpointEntity, result: HealthResult, checkedAt: Long): ApiEndpointEntity =
        latest.copy(
            lastCheckedAt = checkedAt,
            latencyMs = result.latencyMs,
            status = result.resultCode,
            errorMessage = if (result.resultCode == "OK") null else result.message
        )

    fun afterDiscovery(latest: ApiEndpointEntity, result: DiscoveryResult): ApiEndpointEntity =
        latest.copy(
            discoveryStatus = result.state,
            discoveryErrorCode = result.errorCode,
            modelsStatus = result.capabilityState,
            discoveredModels = result.models.joinToString(",")
        )

    fun afterInference(latest: ApiEndpointEntity, result: InferenceResult): ApiEndpointEntity =
        latest.copy(
            chatStatus = result.capabilityState,
            inferenceLatencyMs = result.latencyMs,
            inferencePreview = result.preview,
            inferenceErrorCode = result.errorCode,
            errorMessage = if (result.success) null else result.message
        )
}
