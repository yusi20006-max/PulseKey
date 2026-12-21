package com.example.network

import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

internal data class ProviderRequest(val url: String, val method: String, val headers: Map<String, String>, val body: String? = null) {
    fun toOkHttpRequest(): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.header(name, value) }
        if (method == "POST") builder.post((body ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType())) else builder.get()
        return builder.build()
    }
}

internal interface ProviderAdapter {
    val id: String
    fun modelsRequest(baseUrl: String, apiKey: String, authStyle: String): ProviderRequest
    fun inferenceRequest(baseUrl: String, apiKey: String, authStyle: String, model: String, prompt: String): ProviderRequest
    fun parseModels(json: String): List<String>
    fun parseInferenceText(json: String): String?
}

internal object ProviderRegistry {
    private val mapAdapter = Moshi.Builder().build().adapter(Map::class.java)

    fun resolve(provider: String): ProviderAdapter {
        val id = provider.trim().lowercase()
        return when {
            id.contains("gemini") || id.contains("google") -> GeminiAdapter
            id.contains("anthropic") || id.contains("claude") -> AnthropicAdapter
            else -> OpenAiCompatibleAdapter(id.ifBlank { "custom" })
        }
    }

    private fun parseObject(json: String): Map<*, *>? = try { mapAdapter.fromJson(json) as? Map<*, *> } catch (_: Exception) { null }
    fun isValidJsonObject(json: String): Boolean = parseObject(json) != null
    private fun base(baseUrl: String) = baseUrl.trim().trimEnd('/')

    private fun authHeaders(provider: String, apiKey: String, authStyle: String): Map<String, String> {
        val headers = linkedMapOf("Accept" to "application/json")
        when {
            provider == "anthropic" -> {
                headers["x-api-key"] = apiKey
                headers["anthropic-version"] = "2023-06-01"
            }
            provider == "gemini" -> headers["x-goog-api-key"] = apiKey
            authStyle.equals("X-Goog-Api-Key", true) -> headers["x-goog-api-key"] = apiKey
            authStyle.equals("X-Api-Key", true) -> headers["x-api-key"] = apiKey
            else -> headers["Authorization"] = "Bearer $apiKey"
        }
        return headers
    }

    private fun modelIds(json: String, provider: String): List<String> {
        val root = parseObject(json) ?: return emptyList()
        val entries = (root["data"] as? List<*>) ?: (root["models"] as? List<*>) ?: return emptyList()
        return entries.mapNotNull { item ->
            val value = item as? Map<*, *> ?: return@mapNotNull null
            val rawId = (value["id"] as? String) ?: (value["name"] as? String) ?: return@mapNotNull null
            val id = if (provider == "gemini") rawId.removePrefix("models/") else rawId
            val chatEvidence = when (provider) {
                "gemini" -> {
                    val methods = (value["supportedGenerationMethods"] ?: value["supported_generation_methods"]) as? List<*>
                    methods?.contains("generateContent") == true
                }
                "anthropic" -> id.startsWith("claude-")
                else -> id.startsWith("gpt-") || id.startsWith("o1") || id.startsWith("o3") ||
                    id.startsWith("o4") || id.startsWith("deepseek-chat") || id.startsWith("llama-") ||
                    id.startsWith("mixtral") || id.startsWith("qwen") || id.startsWith("command-r")
            }
            id.takeIf { chatEvidence && it.isNotBlank() }
        }.distinct().take(100)
    }

    private object GeminiAdapter : ProviderAdapter {
        override val id = "gemini"
        override fun modelsRequest(baseUrl: String, apiKey: String, authStyle: String) =
            ProviderRequest("${ProviderRegistry.base(baseUrl)}/models", "GET", ProviderRegistry.authHeaders(id, apiKey, authStyle))
        override fun inferenceRequest(baseUrl: String, apiKey: String, authStyle: String, model: String, prompt: String): ProviderRequest {
            val cleanModel = model.trim().removePrefix("models/").trim('/')
            val encodedModel = URLEncoder.encode(cleanModel, StandardCharsets.UTF_8.name()).replace("+", "%20")
            val body = ProviderRegistry.mapAdapter.toJson(mapOf("contents" to listOf(mapOf("parts" to listOf(mapOf("text" to prompt)))), "generationConfig" to mapOf("maxOutputTokens" to 1024, "temperature" to 0.2)))
            return ProviderRequest("${ProviderRegistry.base(baseUrl)}/models/$encodedModel:generateContent", "POST", ProviderRegistry.authHeaders(id, apiKey, authStyle), body)
        }
        override fun parseModels(json: String) = ProviderRegistry.modelIds(json, id)
        override fun parseInferenceText(json: String): String? {
            val candidates = ProviderRegistry.parseObject(json)?.get("candidates") as? List<*> ?: return null
            val content = (candidates.firstOrNull() as? Map<*, *>)?.get("content") as? Map<*, *> ?: return null
            val parts = content["parts"] as? List<*> ?: return null
            return parts.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }.joinToString(" ").trim().takeIf { it.isNotEmpty() }
        }
    }

    private object AnthropicAdapter : ProviderAdapter {
        override val id = "anthropic"
        override fun modelsRequest(baseUrl: String, apiKey: String, authStyle: String) =
            ProviderRequest("${ProviderRegistry.base(baseUrl)}/models", "GET", ProviderRegistry.authHeaders(id, apiKey, authStyle))
        override fun inferenceRequest(baseUrl: String, apiKey: String, authStyle: String, model: String, prompt: String): ProviderRequest {
            val body = mapOf("model" to model, "max_tokens" to 1024, "messages" to listOf(mapOf("role" to "user", "content" to prompt)))
            return ProviderRequest("${ProviderRegistry.base(baseUrl)}/messages", "POST", ProviderRegistry.authHeaders(id, apiKey, authStyle), ProviderRegistry.mapAdapter.toJson(body))
        }
        override fun parseModels(json: String) = ProviderRegistry.modelIds(json, id)
        override fun parseInferenceText(json: String): String? {
            val content = ProviderRegistry.parseObject(json)?.get("content") as? List<*> ?: return null
            return content.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }.joinToString(" ").trim().takeIf { it.isNotEmpty() }
        }
    }

    private class OpenAiCompatibleAdapter(override val id: String) : ProviderAdapter {
        override fun modelsRequest(baseUrl: String, apiKey: String, authStyle: String) =
            ProviderRequest("${ProviderRegistry.base(baseUrl)}/models", "GET", ProviderRegistry.authHeaders(id, apiKey, authStyle))
        override fun inferenceRequest(baseUrl: String, apiKey: String, authStyle: String, model: String, prompt: String): ProviderRequest {
            val body = mapOf("model" to model, "messages" to listOf(mapOf("role" to "user", "content" to prompt)), "max_tokens" to 1024, "temperature" to 0.0)
            return ProviderRequest("${ProviderRegistry.base(baseUrl)}/chat/completions", "POST", ProviderRegistry.authHeaders(id, apiKey, authStyle), ProviderRegistry.mapAdapter.toJson(body))
        }
        override fun parseModels(json: String) = ProviderRegistry.modelIds(json, id)
        override fun parseInferenceText(json: String): String? {
            val choices = ProviderRegistry.parseObject(json)?.get("choices") as? List<*> ?: return null
            val message = (choices.firstOrNull() as? Map<*, *>)?.get("message") as? Map<*, *> ?: return null
            return message["content"] as? String
        }
    }
}
