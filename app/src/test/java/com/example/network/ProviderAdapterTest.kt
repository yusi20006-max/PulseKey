package com.example.network

import org.junit.Assert.*
import org.junit.Test

class ProviderAdapterTest {
    @Test fun geminiNormalizesModelPathAndUsesGeminiAuth() {
        val request = ProviderRegistry.resolve("Google Gemini").inferenceRequest(
            "https://generativelanguage.googleapis.com/v1beta/", "secret", "Bearer", "models/gemini-2.5-flash", "Explain photosynthesis"
        )
        assertEquals("/v1beta/models/gemini-2.5-flash:generateContent", java.net.URI(request.url).rawPath)
        assertEquals("secret", request.headers["x-goog-api-key"])
        assertFalse(request.headers.containsKey("Authorization"))
    }
    @Test fun anthropicNeverSendsBearerAuthorization() {
        val request = ProviderRegistry.resolve("Anthropic").inferenceRequest(
            "https://api.anthropic.com/v1", "secret", "Bearer", "claude-3-5-sonnet", "Explain photosynthesis"
        )
        assertEquals("secret", request.headers["x-api-key"])
        assertEquals("2023-06-01", request.headers["anthropic-version"])
        assertFalse(request.headers.containsKey("Authorization"))
        assertTrue(request.body!!.contains("Explain photosynthesis"))
    }
    @Test fun openAiCompatibleAdapterUsesCallerPrompt() {
        val request = ProviderRegistry.resolve("OpenAI").inferenceRequest("https://api.openai.com/v1", "secret", "Bearer", "gpt-4o-mini", "Summarize this paragraph")
        assertTrue(request.body!!.contains("Summarize this paragraph"))
        assertTrue(request.body!!.contains("gpt-4o-mini"))
    }
    @Test fun onlyModelsWithChatEvidenceAreOffered() {
        val models = ProviderRegistry.resolve("Google Gemini").parseModels("""{"models":[
            {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},
            {"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]}
        ]}""")
        assertEquals(listOf("gemini-2.5-flash"), models)
    }
}
