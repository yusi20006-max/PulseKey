package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    @Test
    fun catalogHasUniqueProviderAndModelPairs() {
        val keys = ModelCatalog.models.map { "${it.provider}:${it.modelId}" }
        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun catalogContainsMultipleProviderGroupsAndCapabilities() {
        assertTrue(ModelCatalog.providers().containsAll(listOf("OpenAI", "Anthropic", "Google Gemini", "DeepSeek")))
        assertTrue(ModelCatalog.models.all { it.modelId.isNotBlank() && it.capabilities.isNotEmpty() })
    }

    @Test
    fun curatedCatalogDoesNotClaimAccountAvailability() {
        assertTrue(ModelCatalog.metadataStatus.contains("not verified"))
        assertFalse(ModelCatalog.models.any { it.notes.contains("available for your account", ignoreCase = true) })
    }
}
