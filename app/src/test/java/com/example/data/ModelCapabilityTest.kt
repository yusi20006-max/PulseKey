package com.example.data

import com.example.network.InferenceResult
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelCapabilityTest {
    private val identity = ModelIdentity(7L, "openai", "https://api.openai.com/v1", "gpt-test")

    @Test
    fun newModelStartsWithEveryCapabilityNotTested() {
        val snapshot = CapabilityEvidencePolicy.empty(identity)
        assertEquals(ModelCapability.values().toSet(), snapshot.evidence.keys)
        assertEquals(setOf(CapabilityState.NOT_TESTED), snapshot.evidence.values.map { it.state }.toSet())
    }

    @Test
    fun successfulChatProvesOnlyTextChat() {
        val snapshot = CapabilityEvidencePolicy.afterChatTest(identity, success(), 1234L)
        assertEquals(CapabilityState.SUPPORTED, snapshot.evidence.getValue(ModelCapability.CHAT).state)
        assertEquals(CapabilityState.NOT_TESTED, snapshot.evidence.getValue(ModelCapability.VISION).state)
        assertEquals(CapabilityState.NOT_TESTED, snapshot.evidence.getValue(ModelCapability.TOOL_CALLING).state)
    }

    @Test
    fun explicitUnsupportedChatEvidenceIsUnsupported() {
        val result = InferenceResult(false, 10L, null, 400, "Unsupported", "UNSUPPORTED", "UNSUPPORTED")
        val snapshot = CapabilityEvidencePolicy.afterChatTest(identity, result, 1234L)
        assertEquals(CapabilityState.UNSUPPORTED, snapshot.evidence.getValue(ModelCapability.CHAT).state)
    }

    @Test
    fun transportAndAuthenticationFailuresRemainUnknown() {
        listOf("TIMEOUT", "NETWORK_ERROR", "UNAUTHORIZED", "RATE_LIMITED", "QUOTA_EXCEEDED").forEach { code ->
            val result = InferenceResult(false, 10L, null, 429, "Request failed", code, "UNKNOWN")
            val snapshot = CapabilityEvidencePolicy.afterChatTest(identity, result, 1234L)
            assertEquals(code, CapabilityState.UNKNOWN, snapshot.evidence.getValue(ModelCapability.CHAT).state)
        }
    }

    @Test
    fun locallyRejectedRequestRemainsNotTested() {
        val result = InferenceResult(false, 0L, null, 0, "Select a model", "BAD_REQUEST", "NOT_TESTED")
        val snapshot = CapabilityEvidencePolicy.afterChatTest(identity, result, 1234L)
        assertEquals(CapabilityState.NOT_TESTED, snapshot.evidence.getValue(ModelCapability.CHAT).state)
    }

    @Test
    fun evidenceIsScopedToExactModelAndEndpointIdentity() {
        val first = CapabilityEvidencePolicy.empty(identity)
        val anotherModel = identity.copy(model = "gpt-other")
        assertEquals(null, mapOf(identity to first)[anotherModel])
    }

    private fun success() = InferenceResult(
        success = true,
        latencyMs = 10L,
        preview = "ok",
        statusCode = 200,
        message = "ok",
        errorCode = "OK",
        capabilityState = "SUPPORTED"
    )
}
