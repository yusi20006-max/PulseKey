package com.example.network

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProviderHealthEngineTest {
    @Test
    fun successfulHttpWithoutModelOutputIsInvalidResponse() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"choices":[{"message":{}}]}"""))
        server.start()
        try {
            val result = HealthEngine.probeChatCompletion(
                server.url("/v1").toString().trimEnd('/'), "key", "Bearer", "OpenAI", "gpt-test"
            )
            assertFalse(result.success)
            assertEquals("INVALID_RESPONSE", result.errorCode)
            assertEquals("UNKNOWN", result.capabilityState)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun discovery404RetainsHttpClassificationInsteadOfNetworkError() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"route missing"}"""))
        server.start()
        try {
            val result = HealthEngine.discoverModels(
                server.url("/v1").toString().trimEnd('/'), "key", "Bearer", "OpenAI"
            )
            assertEquals(404, result.statusCode)
            assertEquals("NOT_FOUND", result.errorCode)
            assertEquals("DISCOVERY_NOT_FOUND", result.state)
            assertNotEquals("NETWORK_ERROR", result.errorCode)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun discovery429RetainsRateLimitClassification() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"too many requests"}"""))
        server.start()
        try {
            val result = HealthEngine.discoverModels(
                server.url("/v1").toString().trimEnd('/'), "key", "Bearer", "OpenAI"
            )
            assertEquals(429, result.statusCode)
            assertEquals("RATE_LIMITED", result.errorCode)
            assertEquals("DISCOVERY_RATE_LIMITED", result.state)
            assertEquals("UNKNOWN", result.capabilityState)
        } finally {
            server.shutdown()
        }
    }
}
