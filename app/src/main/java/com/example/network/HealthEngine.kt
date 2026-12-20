package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class HealthResult(
    val statusCode: Int,
    val latencyMs: Long,
    val resultCode: String,
    val message: String,
    val healthScore: Int,
    val models: List<String> = emptyList()
)

data class DiscoveryResult(
    val state: String,
    val models: List<String>,
    val message: String,
    val statusCode: Int = 0,
    val errorCode: String = "UNKNOWN",
    val capabilityState: String = "UNKNOWN"
)

data class InferenceResult(
    val success: Boolean,
    val latencyMs: Long,
    val preview: String?,
    val statusCode: Int,
    val message: String,
    val errorCode: String = "UNKNOWN",
    val capabilityState: String = "UNKNOWN"
)

object HealthEngine {
    private fun client(timeoutMs: Long): OkHttpClient {
        val timeout = timeoutMs.coerceIn(1_000L, 120_000L)
        return OkHttpClient.Builder()
            .connectTimeout(timeout, TimeUnit.MILLISECONDS)
            .readTimeout(timeout, TimeUnit.MILLISECONDS)
            .writeTimeout(timeout, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun checkHealth(baseUrl: String, apiKey: String, authHeaderStyle: String, provider: String, timeoutMs: Long = 15_000L): HealthResult =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            try {
                val request = ProviderRegistry.resolve(provider).modelsRequest(baseUrl, apiKey, authHeaderStyle)
                client(timeoutMs).newCall(request.toOkHttpRequest()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val classified = ErrorClassifier.fromHttp(response.code, body)
                    val latency = (System.nanoTime() - started) / 1_000_000
                    val score = when (classified.code) {
                        "OK" -> 100
                        "RATE_LIMITED", "QUOTA_EXCEEDED" -> 60
                        "FORBIDDEN" -> 40
                        "UNAUTHORIZED", "INVALID_API_KEY" -> 30
                        "SERVER_ERROR" -> 20
                        else -> 0
                    }
                    HealthResult(response.code, latency, classified.code, classified.message, score)
                }
            } catch (error: Exception) {
                val classified = ErrorClassifier.fromThrowable(error)
                HealthResult(0, (System.nanoTime() - started) / 1_000_000, classified.code, classified.message, 0)
            }
        }

    suspend fun discoverModels(baseUrl: String, apiKey: String, authHeaderStyle: String, provider: String, timeoutMs: Long = 15_000L): DiscoveryResult =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            try {
                val adapter = ProviderRegistry.resolve(provider)
                val request = adapter.modelsRequest(baseUrl, apiKey, authHeaderStyle)
                client(timeoutMs).newCall(request.toOkHttpRequest()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    var classified = ErrorClassifier.fromHttp(response.code, body)
                    if (response.isSuccessful && !ProviderRegistry.isValidJsonObject(body)) {
                        classified = ClassifiedError("INVALID_RESPONSE", "Provider returned a successful HTTP status with invalid JSON.")
                    }
                    val models = if (response.isSuccessful && classified.code != "INVALID_RESPONSE") adapter.parseModels(body) else emptyList()
                    val capability = when {
                        !response.isSuccessful && classified.code == "UNSUPPORTED" -> "UNSUPPORTED"
                        response.isSuccessful && models.isNotEmpty() -> "SUPPORTED"
                        else -> "UNKNOWN"
                    }
                    val state = when {
                        response.isSuccessful && classified.code == "INVALID_RESPONSE" -> "DISCOVERY_INVALID_RESPONSE"
                        response.isSuccessful && models.isNotEmpty() -> "DISCOVERY_SUCCESS"
                        response.isSuccessful -> "DISCOVERY_EMPTY"
                        classified.code in listOf("UNAUTHORIZED", "INVALID_API_KEY", "FORBIDDEN") -> "DISCOVERY_AUTH_FAILED"
                        else -> "DISCOVERY_${classified.code}"
                    }
                    val message = if (response.isSuccessful && models.isEmpty() && classified.code == "OK") {
                        "No models with confirmed chat capability were returned. Select a model manually to run an explicit probe."
                    } else classified.message
                    DiscoveryResult(state, models, message, response.code, classified.code, capability)
                }
            } catch (error: Exception) {
                val classified = ErrorClassifier.fromThrowable(error)
                DiscoveryResult("DISCOVERY_${classified.code}", emptyList(), classified.message, 0, classified.code, "UNKNOWN")
            }
        }

    suspend fun probeChatCompletion(baseUrl: String, apiKey: String, authHeaderStyle: String, provider: String, model: String, prompt: String = "Reply with OK", timeoutMs: Long = 15_000L): InferenceResult =
        withContext(Dispatchers.IO) {
            val started = System.nanoTime()
            if (model.isBlank()) return@withContext InferenceResult(false, 0, null, 0, "A model must be selected explicitly.", "BAD_REQUEST", "NOT_TESTED")
            if (prompt.isBlank()) return@withContext InferenceResult(false, 0, null, 0, "Enter a message before sending.", "BAD_REQUEST", "NOT_TESTED")
            try {
                val adapter = ProviderRegistry.resolve(provider)
                val request = adapter.inferenceRequest(baseUrl, apiKey, authHeaderStyle, model, prompt.trim())
                client(timeoutMs).newCall(request.toOkHttpRequest()).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    val latency = (System.nanoTime() - started) / 1_000_000
                    val classified = ErrorClassifier.fromHttp(response.code, body)
                    if (!response.isSuccessful) {
                        val state = if (classified.code == "UNSUPPORTED") "UNSUPPORTED" else "UNKNOWN"
                        return@withContext InferenceResult(false, latency, null, response.code, classified.message, classified.code, state)
                    }
                    if (!ProviderRegistry.isValidJsonObject(body)) {
                        return@withContext InferenceResult(false, latency, null, response.code, "Provider returned invalid JSON after a successful HTTP response.", "INVALID_RESPONSE", "UNKNOWN")
                    }
                    val preview = adapter.parseInferenceText(body)?.trim()?.takeIf { it.isNotEmpty() }
                    if (preview == null) {
                        return@withContext InferenceResult(false, latency, null, response.code, "HTTP succeeded but no model output was found in the response.", "INVALID_RESPONSE", "UNKNOWN")
                    }
                    InferenceResult(true, latency, preview.take(4000), response.code, "Inference returned actual model output.", "OK", "SUPPORTED")
                }
            } catch (error: Exception) {
                val classified = ErrorClassifier.fromThrowable(error)
                InferenceResult(false, (System.nanoTime() - started) / 1_000_000, null, 0, classified.message, classified.code, "UNKNOWN")
            }
        }
}
