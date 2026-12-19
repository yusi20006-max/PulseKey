package com.example.data

enum class ProviderId {
    openai, anthropic, openrouter, deepseek, gemini, groq, zenmux, orcarouter, custom
}

enum class CapabilityState {
    SUPPORTED, UNSUPPORTED, UNKNOWN, NOT_TESTED
}

enum class DiscoveryStatus {
    DISCOVERY_SUCCESS,
    DISCOVERY_EMPTY,
    DISCOVERY_AUTH_FAILED,
    DISCOVERY_CORS_BLOCKED,
    DISCOVERY_NETWORK_ERROR
}

enum class InferenceErrorCode {
    OK,
    INVALID_API_KEY,
    UNAUTHORIZED,
    FORBIDDEN,
    RATE_LIMITED,
    QUOTA_EXCEEDED,
    NOT_FOUND,
    BAD_REQUEST,
    SERVER_ERROR,
    TIMEOUT,
    CORS_BLOCKED,
    NETWORK_ERROR,
    INVALID_RESPONSE,
    UNSUPPORTED,
    UNKNOWN,
    ABORTED
}

enum class PricingTier {
    FREE, PAID, UNKNOWN
}

data class DiscoveredModel(
    val id: String,
    val name: String,
    val pricing: PricingTier
)

data class ApiTargetConfig(
    val id: String,
    val name: String,
    val provider: ProviderId,
    val baseUrl: String,
    val apiKey: String,
    val model: String? = null,
    val timeoutMs: Long = 15000L,
    val anthropicVersion: String = "2023-06-01"
)

data class DiscoverModelsResult(
    val status: DiscoveryStatus,
    val models: List<DiscoveredModel>,
    val latencyMs: Long,
    val httpStatus: Int? = null,
    val message: String,
    val rawCount: Int
)

data class ProbeChatResult(
    val ok: Boolean,
    val code: InferenceErrorCode,
    val latencyMs: Long,
    val ttfbMs: Long? = null,
    val httpStatus: Int? = null,
    val modelUsed: String,
    val replyPreview: String? = null,
    val message: String
)
