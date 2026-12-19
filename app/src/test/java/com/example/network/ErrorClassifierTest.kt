package com.example.network

import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorClassifierTest {
    @Test fun invalidKeyRequiresExplicitEvidence() {
        assertEquals("INVALID_API_KEY", ErrorClassifier.fromHttp(401, """{"message":"invalid api key"}""").code)
        assertEquals("UNAUTHORIZED", ErrorClassifier.fromHttp(401, """{"message":"authentication required"}""").code)
    }
    @Test fun quotaRequiresBodyEvidenceAndRateLimitStaysDistinct() {
        assertEquals("QUOTA_EXCEEDED", ErrorClassifier.fromHttp(403, """{"message":"insufficient quota"}""").code)
        assertEquals("RATE_LIMITED", ErrorClassifier.fromHttp(429, """{"message":"too many requests"}""").code)
    }
    @Test fun preservesNotFoundBadRequestAndServerErrors() {
        assertEquals("NOT_FOUND", ErrorClassifier.fromHttp(404, "").code)
        assertEquals("BAD_REQUEST", ErrorClassifier.fromHttp(422, "").code)
        assertEquals("SERVER_ERROR", ErrorClassifier.fromHttp(503, "").code)
    }
    @Test fun timeoutAndNetworkFailuresAreDifferent() {
        assertEquals("TIMEOUT", ErrorClassifier.fromThrowable(java.net.SocketTimeoutException()).code)
        assertEquals("NETWORK_ERROR", ErrorClassifier.fromThrowable(java.io.IOException("offline")).code)
    }
}
