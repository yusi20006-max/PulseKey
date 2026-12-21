package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

object ConnectionPortability {
    const val MAX_CHARS = 1_000_000
    fun encode(profiles: List<ApiEndpointEntity>, includeSecrets: Boolean, confirmed: Boolean): String {
        require(profiles.isNotEmpty() && profiles.size <= 100)
        require(!includeSecrets || confirmed) { "Secret export requires confirmation" }
        val entries = JSONArray()
        profiles.forEach { p ->
            val item = JSONObject().put("name", p.name).put("provider", p.provider)
                .put("baseUrl", p.baseUrl).put("authHeaderStyle", p.authHeaderStyle)
                .put("enabled", p.isEnabled).put("timeoutMs", p.timeoutMs)
                .put("maxRetries", p.maxRetries)
            p.selectedModel?.let { item.put("selectedModel", it) }
            if (includeSecrets) item.put("apiKey", p.apiKey)
            entries.put(item)
        }
        return JSONObject().put("format", "pulsekey-connections").put("version", 1)
            .put("includesSecrets", includeSecrets).put("profiles", entries).toString(2)
            .also { require(it.length <= MAX_CHARS) }
    }
    fun decode(json: String): List<ApiEndpointEntity> {
        require(json.length <= MAX_CHARS) { "File too large" }
        val root = JSONObject(json)
        require(root.getString("format") == "pulsekey-connections" && root.getInt("version") == 1) {
            "Unsupported connection format"
        }
        val secrets = root.get("includesSecrets") as? Boolean ?: error("Invalid secret flag")
        val entries = root.getJSONArray("profiles")
        require(entries.length() in 1..100) { "Invalid profile count" }
        val profiles = (0 until entries.length()).map { i ->
            val p = entries.getJSONObject(i)
            fun field(key: String, max: Int): String {
                val value = p.get(key) as? String ?: error("Invalid field")
                require(value.isNotBlank() && value.length <= max) { "Invalid field" }
                return value.trim()
            }
            val name = field("name", 200)
            val provider = field("provider", 100)
            val url = field("baseUrl", 2048)
            val uri = URI(url)
            require(uri.scheme in listOf("https", "http") && !uri.host.isNullOrBlank() &&
                uri.userInfo == null && uri.fragment == null && uri.query == null) { "Invalid base URL" }
            val style = field("authHeaderStyle", 100)
            val key = if (secrets) (p.get("apiKey") as? String ?: error("Invalid key")) else {
                require(!p.has("apiKey")) { "Unexpected key" }; ""
            }
            require(key.length <= 16384)
            val timeout = p.getLong("timeoutMs")
            val retries = p.getInt("maxRetries")
            require(timeout in 1..300000 && retries in 0..10) { "Invalid limits" }
            val enabled = p.get("enabled") as? Boolean ?: error("Invalid enabled flag")
            val model = if (p.has("selectedModel")) field("selectedModel", 512) else null
            ApiEndpointEntity(name = name, provider = provider, baseUrl = url, apiKey = key,
                authHeaderStyle = style, isEnabled = enabled, timeoutMs = timeout,
                maxRetries = retries, selectedModel = model)
        }
        require(profiles.map { it.name.lowercase() }.distinct().size == profiles.size) { "Duplicate names" }
        return profiles
    }
}
