package com.example.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConnectionPortabilityInstrumentedTest {
    private val profile = ApiEndpointEntity(name = "Example", provider = "OpenAI",
        baseUrl = "https://example.com/v1", apiKey = "test-key", authHeaderStyle = "Bearer",
        selectedModel = "model", status = "OK", healthScore = 99)

    @Test fun roundTripOnlyConnectionFields() {
        val json = ConnectionPortability.encode(listOf(profile), true, true)
        val result = ConnectionPortability.decode(json).single()
        assertEquals(profile.apiKey, result.apiKey)
        assertEquals(profile.selectedModel, result.selectedModel)
        assertEquals(profile.authHeaderStyle, result.authHeaderStyle)
        assertEquals(0L, result.id)
        assertEquals("UNTESTED", result.status)
        assertEquals(0, result.healthScore)
        assertFalse(json.contains("healthScore"))
    }

    @Test fun secretsRequireConfirmationAndAreExcludedByDefault() {
        assertTrue(runCatching { ConnectionPortability.encode(listOf(profile), true, false) }.isFailure)
        val json = ConnectionPortability.encode(listOf(profile), false, false)
        assertFalse(json.contains("test-key"))
        assertEquals("", ConnectionPortability.decode(json).single().apiKey)
    }

    @Test fun invalidAndDuplicateProfilesRejected() {
        assertTrue(runCatching { ConnectionPortability.decode("not json") }.isFailure)
        val json = ConnectionPortability.encode(listOf(profile, profile), false, false)
        assertTrue(runCatching { ConnectionPortability.decode(json) }.isFailure)
        val invalid = ConnectionPortability.encode(listOf(profile.copy(baseUrl = "file:///tmp/x")), false, false)
        assertTrue(runCatching { ConnectionPortability.decode(invalid) }.isFailure)
    }
}
