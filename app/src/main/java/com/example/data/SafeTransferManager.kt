package com.example.data

import org.json.JSONArray
import org.json.JSONObject

object SafeTransferManager {

    fun sanitizeText(input: String?): String {
        if (input.isNullOrBlank()) return ""
        return input
            .replace(Regex("Bearer\\s+[A-Za-z0-9._\\-~+/=]+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
            .replace(Regex("sk-[A-Za-z0-9_-]{10,}"), "sk-[REDACTED]")
            .replace(Regex("AIza[0-9A-Za-z\\-_]{10,}"), "AIza[REDACTED]")
            .take(300)
    }

    fun exportSafeSnapshot(
        endpoints: List<ApiEndpointEntity>,
        history: List<CheckHistoryEntity>,
        includeSecrets: Boolean,
        explicitWarningConfirmed: Boolean
    ): String {
        val allowSecrets = includeSecrets && explicitWarningConfirmed
        val root = JSONObject()
        root.put("schemaVersion", 1)
        root.put("exportedAt", java.time.Instant.now().toString())
        root.put("includesSecrets", allowSecrets)

        val profilesArray = JSONArray()
        for (ep in endpoints) {
            val obj = JSONObject()
            obj.put("id", ep.id)
            obj.put("name", sanitizeText(ep.name))
            obj.put("provider", ep.provider)
            obj.put("baseUrl", ep.baseUrl.trim())
            obj.put("selectedModel", ep.selectedModel)
            obj.put("enabled", ep.isEnabled)
            if (allowSecrets && ep.apiKey.isNotBlank()) {
                obj.put("apiKey", ep.apiKey)
            }
            profilesArray.put(obj)
        }
        root.put("profiles", profilesArray)

        val historyArray = JSONArray()
        for (h in history) {
            val obj = JSONObject()
            obj.put("id", h.id)
            obj.put("apiId", h.endpointId)
            obj.put("timestamp", java.time.Instant.ofEpochMilli(h.timestamp).toString())
            obj.put("statusCode", h.statusCode)
            obj.put("resultCode", h.resultCode)
            obj.put("latencyMs", h.latencyMs)
            obj.put("message", sanitizeText(h.message))
            historyArray.put(obj)
        }
        root.put("history", historyArray)

        return root.toString(2)
    }
}
