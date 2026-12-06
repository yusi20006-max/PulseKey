package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class HealthResult(
    val statusCode: Int,
    val latencyMs: Long,
    val resultCode: String, // OK, UNAUTHORIZED, FORBIDDEN, NOT_FOUND, RATE_LIMITED, SERVER_ERROR, TIMEOUT, CORS_BLOCKED, NETWORK_ERROR, CONFLICTING_EVIDENCE
    val message: String,
    val healthScore: Int,
    val models: List<String> = emptyList()
)

data class DiscoveryResult(
    val state: String, // DISCOVERY_SUCCESS, DISCOVERY_EMPTY, DISCOVERY_AUTH_FAILED, DISCOVERY_CORS_BLOCKED, DISCOVERY_NETWORK_ERROR
    val models: List<String>,
    val message: String
)

data class InferenceResult(
    val success: Boolean,
    val latencyMs: Long,
    val preview: String?,
    val statusCode: Int,
    val message: String
)

object HealthEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(
        baseUrl: String,
        apiKey: String,
        authHeaderStyle: String,
        provider: String
    ): HealthResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val cleanUrl = baseUrl.trimEnd('/')
        val testUrl = "$cleanUrl/models"

        val builder = Request.Builder().url(testUrl)
        setAuthHeaders(builder, apiKey, authHeaderStyle, provider)
        val request = builder.build()

        try {
            val response = client.newCall(request).execute()
            val latency = System.currentTimeMillis() - startTime
            val code = response.code
            val bodyString = response.body?.string() ?: ""
            response.close()

            val models = parseModels(bodyString)
            val (resultCode, score, msg) = classifyResponse(code, bodyString)

            HealthResult(
                statusCode = code,
                latencyMs = latency,
                resultCode = resultCode,
                message = msg,
                healthScore = score,
                models = models
            )
        } catch (e: SocketTimeoutException) {
            val latency = System.currentTimeMillis() - startTime
            HealthResult(
                statusCode = 408,
                latencyMs = latency,
                resultCode = "TIMEOUT",
                message = "Connection timed out",
                healthScore = 10,
                models = emptyList()
            )
        } catch (e: IOException) {
            val latency = System.currentTimeMillis() - startTime
            val errMessage = e.localizedMessage ?: "Network error"
            val isCors = errMessage.contains("CORS", ignoreCase = true) || errMessage.contains("Policy", ignoreCase = true)
            val resultCode = if (isCors) "CORS_BLOCKED" else "NETWORK_ERROR"
            val score = if (isCors) 20 else 0

            HealthResult(
                statusCode = 0,
                latencyMs = latency,
                resultCode = resultCode,
                message = errMessage,
                healthScore = score,
                models = emptyList()
            )
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            HealthResult(
                statusCode = 0,
                latencyMs = latency,
                resultCode = "NETWORK_ERROR",
                message = e.localizedMessage ?: "Unknown error",
                healthScore = 0,
                models = emptyList()
            )
        }
    }

    suspend fun discoverModels(
        baseUrl: String,
        apiKey: String,
        authHeaderStyle: String,
        provider: String
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trimEnd('/')
        val testUrl = "$cleanUrl/models"

        val builder = Request.Builder().url(testUrl)
        setAuthHeaders(builder, apiKey, authHeaderStyle, provider)
        val request = builder.build()

        try {
            val response = client.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""
            response.close()

            if (code == 401 || code == 403) {
                return@withContext DiscoveryResult(
                    state = "DISCOVERY_AUTH_FAILED",
                    models = emptyList(),
                    message = "Authentication failed ($code)"
                )
            }

            if (code in 200..299) {
                val models = parseModels(bodyString)
                if (models.isEmpty()) {
                    return@withContext DiscoveryResult(
                        state = "DISCOVERY_EMPTY",
                        models = emptyList(),
                        message = "Models endpoint returned empty list"
                    )
                } else {
                    return@withContext DiscoveryResult(
                        state = "DISCOVERY_SUCCESS",
                        models = models,
                        message = "Discovered ${models.size} models successfully"
                    )
                }
            }

            DiscoveryResult(
                state = "DISCOVERY_NETWORK_ERROR",
                models = emptyList(),
                message = "Unexpected status code $code"
            )
        } catch (e: IOException) {
            val err = e.localizedMessage ?: "Network error"
            val isCors = err.contains("CORS", ignoreCase = true)
            val state = if (isCors) "DISCOVERY_CORS_BLOCKED" else "DISCOVERY_NETWORK_ERROR"
            DiscoveryResult(
                state = state,
                models = emptyList(),
                message = err
            )
        } catch (e: Exception) {
            DiscoveryResult(
                state = "DISCOVERY_NETWORK_ERROR",
                models = emptyList(),
                message = e.localizedMessage ?: "Unknown error"
            )
        }
    }

    suspend fun probeChatCompletion(
        baseUrl: String,
        apiKey: String,
        authHeaderStyle: String,
        provider: String,
        model: String
    ): InferenceResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val cleanUrl = baseUrl.trimEnd('/')

        val (url, jsonBody) = when {
            provider.equals("Google Gemini", ignoreCase = true) -> {
                "$cleanUrl/models/$model:generateContent" to """
                    {
                      "contents": [{"parts": [{"text": "Reply with OK"}]}],
                      "generationConfig": {
                        "maxOutputTokens": 5,
                        "temperature": 0.0
                      }
                    }
                """.trimIndent()
            }
            provider.equals("Anthropic", ignoreCase = true) -> {
                "$cleanUrl/messages" to """
                    {
                      "model": "$model",
                      "max_tokens": 5,
                      "messages": [{"role": "user", "content": "Reply with OK"}]
                    }
                """.trimIndent()
            }
            else -> {
                "$cleanUrl/chat/completions" to """
                    {
                      "model": "$model",
                      "messages": [{"role": "user", "content": "Reply with OK"}],
                      "max_tokens": 5,
                      "temperature": 0.0
                    }
                """.trimIndent()
            }
        }

        val requestBody = jsonBody.toRequestBody(jsonMediaType)
        val builder = Request.Builder().url(url).post(requestBody)
        setAuthHeaders(builder, apiKey, authHeaderStyle, provider)

        if (provider.equals("Anthropic", ignoreCase = true)) {
            builder.addHeader("anthropic-version", "2023-06-01")
            builder.addHeader("x-api-key", apiKey)
        }

        val request = builder.build()

        try {
            val response = client.newCall(request).execute()
            val latency = System.currentTimeMillis() - startTime
            val code = response.code
            val bodyString = response.body?.string() ?: ""
            response.close()

            if (code in 200..299) {
                val preview = extractTextPreview(bodyString, provider)
                InferenceResult(
                    success = true,
                    latencyMs = latency,
                    preview = preview,
                    statusCode = code,
                    message = "Inference probe succeeded"
                )
            } else {
                InferenceResult(
                    success = false,
                    latencyMs = latency,
                    preview = null,
                    statusCode = code,
                    message = "Inference failed with status $code"
                )
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - startTime
            InferenceResult(
                success = false,
                latencyMs = latency,
                preview = null,
                statusCode = 0,
                message = e.localizedMessage ?: "Inference error"
            )
        }
    }

    private fun setAuthHeaders(builder: Request.Builder, apiKey: String, authHeaderStyle: String, provider: String) {
        when {
            provider.equals("Google Gemini", ignoreCase = true) || authHeaderStyle.equals("X-Goog-Api-Key", ignoreCase = true) -> {
                builder.addHeader("x-goog-api-key", apiKey)
            }
            authHeaderStyle.equals("Bearer", ignoreCase = true) -> {
                builder.addHeader("Authorization", "Bearer $apiKey")
            }
            else -> {
                builder.addHeader("Authorization", "Bearer $apiKey")
                builder.addHeader("x-goog-api-key", apiKey)
            }
        }
        if (provider.equals("Anthropic", ignoreCase = true)) {
            builder.addHeader("anthropic-version", "2023-06-01")
            builder.addHeader("x-api-key", apiKey)
        }
    }

    private fun classifyResponse(code: Int, body: String): Triple<String, Int, String> {
        return when (code) {
            in 200..299 -> Triple("OK", 100, "Connection successful")
            401 -> Triple("UNAUTHORIZED", 30, "Unauthorized: Invalid API key")
            403 -> Triple("FORBIDDEN", 40, "Forbidden: Access denied")
            404 -> Triple("NOT_FOUND", 50, "Endpoint not found (404)")
            429 -> Triple("RATE_LIMITED", 60, "Rate limit exceeded (429)")
            in 500..599 -> Triple("SERVER_ERROR", 20, "Server error ($code)")
            else -> {
                if (body.contains("error", ignoreCase = true) && (body.contains("key", ignoreCase = true) || body.contains("auth", ignoreCase = true))) {
                    Triple("UNAUTHORIZED", 30, "Authentication error detected in response")
                } else {
                    Triple("SERVER_ERROR", 40, "Unexpected HTTP status: $code")
                }
            }
        }
    }

    private fun parseModels(jsonBody: String): List<String> {
        val list = mutableListOf<String>()
        try {
            val regex = """"id"\s*:\s*"([^"]+)"""".toRegex()
            for (match in regex.findAll(jsonBody)) {
                match.groups[1]?.value?.let { list.add(it) }
            }
            if (list.isEmpty()) {
                val nameRegex = """"name"\s*:\s*"([^"]+)"""".toRegex()
                for (match in nameRegex.findAll(jsonBody)) {
                    match.groups[1]?.value?.let { list.add(it) }
                }
            }
        } catch (_: Exception) {}
        return list.distinct().take(30)
    }

    private fun extractTextPreview(jsonBody: String, provider: String): String {
        try {
            if (provider.equals("Google Gemini", ignoreCase = true)) {
                val regex = """"text"\s*:\s*"([^"]+)"""".toRegex()
                val match = regex.find(jsonBody)
                return match?.groups?.get(1)?.value?.take(30) ?: "OK"
            } else if (provider.equals("Anthropic", ignoreCase = true)) {
                val regex = """"text"\s*:\s*"([^"]+)"""".toRegex()
                val match = regex.find(jsonBody)
                return match?.groups?.get(1)?.value?.take(30) ?: "OK"
            } else {
                val regex = """"content"\s*:\s*"([^"]+)"""".toRegex()
                val match = regex.find(jsonBody)
                return match?.groups?.get(1)?.value?.take(30) ?: "OK"
            }
        } catch (_: Exception) {}
        return "OK"
    }
}
