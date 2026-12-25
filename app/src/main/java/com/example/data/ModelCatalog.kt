package com.example.data

/**
 * Curated reference catalog only. Entries are not proof that a model is currently
 * offered by an endpoint or enabled for a particular API account.
 */
data class CatalogModel(
    val provider: String,
    val modelId: String,
    val capabilities: List<String>,
    val notes: String
)

object ModelCatalog {
    const val metadataStatus = "Curated reference · account access not verified"

    val models = listOf(
        CatalogModel("OpenAI", "gpt-4.1", listOf("Text chat", "Vision"), "General-purpose model"),
        CatalogModel("OpenAI", "gpt-4.1-mini", listOf("Text chat", "Vision"), "Lower-latency, lower-cost variant"),
        CatalogModel("OpenAI", "gpt-4o", listOf("Text chat", "Vision"), "Multimodal model"),
        CatalogModel("OpenAI", "gpt-4o-mini", listOf("Text chat", "Vision"), "Compact multimodal model"),
        CatalogModel("OpenAI", "o3", listOf("Text reasoning"), "Reasoning-focused model"),
        CatalogModel("OpenAI", "o4-mini", listOf("Text reasoning", "Vision"), "Compact reasoning model"),
        CatalogModel("Anthropic", "claude-opus-4-1-20250805", listOf("Text chat", "Vision"), "Opus family"),
        CatalogModel("Anthropic", "claude-sonnet-4-20250514", listOf("Text chat", "Vision"), "Sonnet family"),
        CatalogModel("Anthropic", "claude-3-5-haiku-latest", listOf("Text chat", "Vision"), "Haiku family"),
        CatalogModel("Google Gemini", "gemini-2.5-pro", listOf("Text chat", "Vision"), "Gemini Pro family"),
        CatalogModel("Google Gemini", "gemini-2.5-flash", listOf("Text chat", "Vision"), "Gemini Flash family"),
        CatalogModel("Google Gemini", "gemini-2.0-flash", listOf("Text chat", "Vision"), "Gemini Flash family"),
        CatalogModel("DeepSeek", "deepseek-chat", listOf("Text chat"), "General chat model"),
        CatalogModel("DeepSeek", "deepseek-reasoner", listOf("Text reasoning"), "Reasoning model"),
        CatalogModel("Groq", "llama-3.3-70b-versatile", listOf("Text chat"), "Llama hosted through Groq"),
        CatalogModel("Groq", "qwen/qwen3-32b", listOf("Text chat", "Text reasoning"), "Qwen hosted through Groq"),
        CatalogModel("OpenRouter", "openai/gpt-4o", listOf("Text chat", "Vision"), "Provider-qualified model route"),
        CatalogModel("OpenRouter", "anthropic/claude-sonnet-4", listOf("Text chat", "Vision"), "Provider-qualified model route"),
        CatalogModel("OpenRouter", "google/gemini-2.5-flash", listOf("Text chat", "Vision"), "Provider-qualified model route")
    )

    fun providers(): List<String> = models.map { it.provider }.distinct()
}
