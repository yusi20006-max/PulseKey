package com.example.data

enum class InferenceHealthState {
    VERIFIED_OK, FAILED, UNKNOWN
}

enum class ScoreState {
    OK, WARN, FAIL, UNKNOWN
}

enum class HealthGrade {
    HEALTHY, WARNING, FAILED, UNVERIFIED
}

data class ScoreBreakdownItem(
    val key: String, // "reachability", "auth", "models", "inference", "latency"
    val label: String,
    val score: Int,
    val maxScore: Int,
    val state: ScoreState,
    val reason: String
)

data class HealthScoreSummary(
    val score: Int, // 0..100
    val grade: HealthGrade,
    val inferenceState: InferenceHealthState,
    val hasConflictingEvidence: Boolean,
    val breakdown: List<ScoreBreakdownItem>
)

object HealthScoreCalculator {

    private fun scoreLatency(latencyMs: Long?): Triple<Int, ScoreState, String> {
        if (latencyMs == null || latencyMs <= 0L) {
            return Triple(0, ScoreState.UNKNOWN, "تاخیر معتبری برای امتیازدهی ثبت نشده است.")
        }
        return when {
            latencyMs <= 400L -> Triple(10, ScoreState.OK, "تاخیر بسیار سریع (${latencyMs}ms).")
            latencyMs <= 1200L -> Triple(7, ScoreState.OK, "تاخیر قابل قبول (${latencyMs}ms).")
            latencyMs <= 2500L -> Triple(4, ScoreState.WARN, "تاخیر نسبتاً بالا (${latencyMs}ms).")
            else -> Triple(1, ScoreState.FAIL, "تاخیر بالا (${latencyMs}ms).")
        }
    }

    fun calculateHealthScore(
        discoveryStatus: String?,
        discoveryMessage: String?,
        discoveryLatency: Long?,
        modelCount: Int,
        inferenceOk: Boolean?,
        inferenceCode: String?,
        inferenceLatency: Long?,
        inferenceMessage: String?
    ): HealthScoreSummary {
        val discoveryNetDown = discoveryStatus == "DISCOVERY_NETWORK_ERROR"
        val inferenceNetDown = inferenceOk == false && (inferenceCode == "NETWORK_ERROR" || inferenceCode == "TIMEOUT")

        val reachabilityItem = when {
            discoveryStatus == null && inferenceOk == null -> ScoreBreakdownItem(
                "reachability", "دسترسی شبکه", 0, 25, ScoreState.UNKNOWN, "هنوز هیچ چکی انجام نشده است."
            )
            discoveryNetDown || inferenceNetDown -> ScoreBreakdownItem(
                "reachability", "دسترسی شبکه", 0, 25, ScoreState.FAIL, "خطای شبکه یا اتمام زمان انتظار در ارتباط با endpoint."
            )
            else -> ScoreBreakdownItem(
                "reachability", "دسترسی شبکه", 25, 25, ScoreState.OK, "ارتباط با endpoint برقرار شد."
            )
        }

        val discoveryAuthFailed = discoveryStatus == "DISCOVERY_AUTH_FAILED"
        val inferenceAuthFailed = inferenceOk == false && (inferenceCode == "UNAUTHORIZED" || inferenceCode == "FORBIDDEN")

        val authItem = when {
            discoveryAuthFailed || inferenceAuthFailed -> ScoreBreakdownItem(
                "auth", "احراز هویت", 0, 25, ScoreState.FAIL, "کلید API نامعتبر است یا مجوز لازم را ندارد."
            )
            discoveryStatus == null && inferenceOk == null -> ScoreBreakdownItem(
                "auth", "احراز هویت", 0, 25, ScoreState.UNKNOWN, "وضعیت احراز هویت هنوز بررسی نشده است."
            )
            else -> ScoreBreakdownItem(
                "auth", "احراز هویت", 25, 25, ScoreState.OK, "خطای احراز هویت گزارش نشد."
            )
        }

        val modelsItem = when {
            discoveryStatus == null -> ScoreBreakdownItem(
                "models", "کشف مدل‌ها", 0, 20, ScoreState.UNKNOWN, "کشف مدل‌ها اجرا نشده است."
            )
            discoveryStatus == "DISCOVERY_SUCCESS" -> ScoreBreakdownItem(
                "models", "کشف مدل‌ها", 20, 20, ScoreState.OK, "$modelCount مدل دریافت شد."
            )
            discoveryStatus == "DISCOVERY_EMPTY" -> ScoreBreakdownItem(
                "models", "کشف مدل‌ها", 8, 20, ScoreState.WARN, "پاسخ موفق بود اما لیست مدل‌ها خالی است."
            )
            else -> ScoreBreakdownItem(
                "models", "کشف مدل‌ها", 0, 20, ScoreState.FAIL, discoveryMessage ?: "خطا در کشف مدل‌ها"
            )
        }

        val inferenceItem: ScoreBreakdownItem
        val inferenceState: InferenceHealthState

        when {
            inferenceOk == null -> {
                inferenceState = InferenceHealthState.UNKNOWN
                inferenceItem = ScoreBreakdownItem(
                    "inference", "تست Inference", 0, 20, ScoreState.UNKNOWN, "تست واقعی chat/completions هنوز انجام نشده است."
                )
            }
            inferenceOk == true -> {
                inferenceState = InferenceHealthState.VERIFIED_OK
                inferenceItem = ScoreBreakdownItem(
                    "inference", "تست Inference", 20, 20, ScoreState.OK, "پاسخ واقعی از مدل دریافت شد."
                )
            }
            else -> {
                inferenceState = InferenceHealthState.FAILED
                inferenceItem = ScoreBreakdownItem(
                    "inference", "تست Inference", 0, 20, ScoreState.FAIL, inferenceMessage ?: "تست Inference ناموفق بود."
                )
            }
        }

        val effectiveLatency = if (inferenceOk == true) inferenceLatency else discoveryLatency ?: inferenceLatency
        val (latScore, latState, latReason) = scoreLatency(effectiveLatency)
        val latencyItem = ScoreBreakdownItem(
            "latency", "تاخیر (Latency)", latScore, 10, latState, latReason
        )

        val breakdown = listOf(reachabilityItem, authItem, modelsItem, inferenceItem, latencyItem)

        val hasConflictingEvidence = discoveryStatus == "DISCOVERY_SUCCESS" &&
                inferenceOk == false &&
                (inferenceCode == "UNAUTHORIZED" || inferenceCode == "FORBIDDEN" || inferenceCode == "NOT_FOUND")

        val rawScore = breakdown.sumOf { it.score }
        val score = rawScore.coerceIn(0, 100)

        val grade = when {
            discoveryStatus == null && inferenceOk == null -> HealthGrade.UNVERIFIED
            reachabilityItem.state == ScoreState.FAIL || authItem.state == ScoreState.FAIL || inferenceState == InferenceHealthState.FAILED -> HealthGrade.FAILED
            hasConflictingEvidence || modelsItem.state == ScoreState.WARN || inferenceState == InferenceHealthState.UNKNOWN || latencyItem.state == ScoreState.WARN -> HealthGrade.WARNING
            else -> HealthGrade.HEALTHY
        }

        return HealthScoreSummary(
            score = score,
            grade = grade,
            inferenceState = inferenceState,
            hasConflictingEvidence = hasConflictingEvidence,
            breakdown = breakdown
        )
    }
}
