package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HealthScoreTest {
    @Test fun rateLimitDoesNotBecomeAuthenticationFailure() {
        val result = HealthScoreCalculator.calculateHealthScore(
            "DISCOVERY_RATE_LIMITED", "Rate limited", 200, 0, null, "RATE_LIMITED", null, "Rate limited"
        )
        assertNotEquals(ScoreState.FAIL, result.breakdown.first { it.key == "auth" }.state)
    }
    @Test fun neverTestedInferenceRemainsUnknown() {
        val result = HealthScoreCalculator.calculateHealthScore(null, null, null, 0, null, null, null, null)
        assertEquals(InferenceHealthState.UNKNOWN, result.inferenceState)
        assertEquals(HealthGrade.UNVERIFIED, result.grade)
    }
}
