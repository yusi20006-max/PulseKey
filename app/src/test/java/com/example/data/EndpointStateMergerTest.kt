package com.example.data

import com.example.network.DiscoveryResult
import com.example.network.InferenceResult
import org.junit.Assert.assertEquals
import org.junit.Test

class EndpointStateMergerTest {
    private fun latest() = ApiEndpointEntity(
        id = 9L, name = "Renamed endpoint", provider = "OpenAI",
        baseUrl = "https://api.example.test/v1", apiKey = "new-key",
        selectedModel = "gpt-4.1", chatStatus = "NOT_TESTED"
    )

    @Test fun discoveryResultDoesNotOverwriteConcurrentProfileEdits() {
        val updated = EndpointStateMerger.afterDiscovery(
            latest(), DiscoveryResult("DISCOVERY_SUCCESS", listOf("gpt-4o-mini"), "ok", 200, "OK", "SUPPORTED")
        )
        assertEquals("Renamed endpoint", updated.name)
        assertEquals("new-key", updated.apiKey)
        assertEquals("gpt-4.1", updated.selectedModel)
        assertEquals("SUPPORTED", updated.modelsStatus)
    }

    @Test fun inferenceResultDoesNotOverwriteConcurrentProfileEdits() {
        val updated = EndpointStateMerger.afterInference(
            latest(), InferenceResult(true, 123, "OK", 200, "ok", "OK", "SUPPORTED")
        )
        assertEquals("Renamed endpoint", updated.name)
        assertEquals("new-key", updated.apiKey)
        assertEquals("gpt-4.1", updated.selectedModel)
        assertEquals("SUPPORTED", updated.chatStatus)
    }
}
