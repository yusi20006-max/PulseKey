package com.example.data

import com.example.data.ApiEndpointEntity
import com.example.data.CheckHistoryEntity
import com.example.data.SafeTransferManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafeTransferManagerTest {
    private val secret = "sk-pulsekey-test-secret-1234567890"

    private val endpoint = ApiEndpointEntity(
        id = 7L,
        name = "Test endpoint",
        provider = "OpenAI",
        baseUrl = "https://api.example.invalid/v1",
        apiKey = secret
    )

    private val history = CheckHistoryEntity(
        id = 11L,
        endpointId = 7L,
        timestamp = 1_700_000_000_000L,
        latencyMs = 245L,
        statusCode = 200,
        resultCode = "OK",
        message = "Healthy"
    )

    @Test
    fun secretsAreExcludedByDefaultAndHistoryIsIncluded() {
        val json = SafeTransferManager.exportSafeSnapshot(
            endpoints = listOf(endpoint),
            history = listOf(history),
            includeSecrets = false,
            explicitWarningConfirmed = false
        )

        assertFalse(json.contains(secret))
        assertTrue(json.contains("\"includesSecrets\": false"))
        assertTrue(json.contains("\"history\""))
        assertTrue(json.contains("\"Healthy\""))
    }

    @Test
    fun includeSecretsToggleAloneDoesNotAuthorizeExport() {
        val json = SafeTransferManager.exportSafeSnapshot(
            endpoints = listOf(endpoint),
            history = listOf(history),
            includeSecrets = true,
            explicitWarningConfirmed = false
        )

        assertFalse(json.contains(secret))
        assertTrue(json.contains("\"includesSecrets\": false"))
    }

    @Test
    fun secretsAreIncludedOnlyAfterSeparateConfirmation() {
        val json = SafeTransferManager.exportSafeSnapshot(
            endpoints = listOf(endpoint),
            history = listOf(history),
            includeSecrets = true,
            explicitWarningConfirmed = true
        )

        assertTrue(json.contains(secret))
        assertTrue(json.contains("\"includesSecrets\": true"))
    }
}
