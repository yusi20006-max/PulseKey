package com.example.data

enum class InferenceHealthState { VERIFIED_OK, FAILED, UNKNOWN }
enum class ScoreState { OK, WARN, FAIL, UNKNOWN }
enum class HealthGrade { HEALTHY, WARNING, FAILED, UNVERIFIED }

data class ScoreBreakdownItem(
    val key: String,
    val label: String,
    val score: Int,
    val maxScore: Int,
    val state: ScoreState,
    val reason: String
)

data class HealthScoreSummary(
    val score: Int,
    val grade: HealthGrade,
    val inferenceState: InferenceHealthState,
    val hasConflictingEvidence: Boolean,
    val breakdown: List<ScoreBreakdownItem>
)

object HealthScoreCalculator {
    private fun scoreLatency(latencyMs: Long?): Triple<Int, ScoreState, String> {
        if (latencyMs == null || latencyMs <= 0L) return Triple(0, ScoreState.UNKNOWN, "تاخیر معتبری برای امتیازدهی ثبت نشده است.")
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
        val discoveryNetDown = discoveryStatus == "DISCOVERY_NETWORK_ERROR" || discoveryStatus == "DISCOVERY_TIMEOUT"
        val inferenceNetDown = inferenceCode == "NETWORK_ERROR" || inferenceCode == "TIMEOUT"
        val untested = discoveryStatus == null && inferenceOk == null

        val reachability = when {
            untested -> ScoreBreakdownItem("reachability", "دسترسی شبکه", 0, 25, ScoreState.UNKNOWN, "هنوز هیچ چکی انجام نشده است.")
            discoveryNetDown || (inferenceOk == false && inferenceNetDown) ->
                ScoreBreakdownItem("reachability", "دسترسی شبکه", 0, 25, ScoreState.FAIL, "خطای شبکه یا اتمام زمان انتظار در ارتباط با endpoint.")
            else -> ScoreBreakdownItem("reachability", "دسترسی شبکه", 25, 25, ScoreState.OK, "ارتباط HTTP برقرار شده است.")
        }

        val authFailure = discoveryStatus == "DISCOVERY_AUTH_FAILED" ||
            inferenceCode == "INVALID_API_KEY" || inferenceCode == "UNAUTHORIZED" || inferenceCode == "FORBIDDEN"
        val auth = when {
            untested -> ScoreBreakdownItem("auth", "احراز هویت", 0, 25, ScoreState.UNKNOWN, "وضعیت احراز هویت هنوز بررسی نشده است.")
            authFailure -> ScoreBreakdownItem("auth", "احراز هویت", 0, 25, ScoreState.FAIL, "Provider احراز هویت یا مجوز را رد کرده است.")
            else -> ScoreBreakdownItem("auth", "احراز هویت", 25, 25, ScoreState.OK, "خطای احراز هویت گزارش نشد.")
        }

        val models = when {
            discoveryStatus == null -> ScoreBreakdownItem("models", "کشف مدل‌ها", 0, 20, ScoreState.UNKNOWN, "کشف مدل‌ها اجرا نشده است.")
            discoveryStatus == "DISCOVERY_SUCCESS" -> ScoreBreakdownItem("models", "کشف مدل‌ها", 20, 20, ScoreState.OK, "$modelCount مدل دارای شواهد پشتیبانی از چت دریافت شد.")
            discoveryStatus == "DISCOVERY_EMPTY" -> ScoreBreakdownItem("models", "کشف مدل‌ها", 8, 20, ScoreState.WARN, "پاسخ موفق بود اما مدل چتِ تأییدشده‌ای پیدا نشد.")
            discoveryStatus == "DISCOVERY_UNSUPPORTED" -> ScoreBreakdownItem("models", "کشف مدل‌ها", 0, 20, ScoreState.WARN, "Provider صراحتاً این قابلیت را پشتیبانی نمی‌کند.")
            else -> ScoreBreakdownItem("models", "کشف مدل‌ها", 0, 20, ScoreState.UNKNOWN, discoveryMessage ?: "نتیجه کشف مدل‌ها قطعی نیست.")
        }

        val inferenceState: InferenceHealthState
        val inference = when {
            inferenceOk == null -> {
                inferenceState = InferenceHealthState.UNKNOWN
                ScoreBreakdownItem("inference", "تست Inference", 0, 20, ScoreState.UNKNOWN, "تست واقعی چت هنوز انجام نشده یا نتیجه قطعی نیست.")
            }
            inferenceOk -> {
                inferenceState = InferenceHealthState.VERIFIED_OK
                ScoreBreakdownItem("inference", "تست Inference", 20, 20, ScoreState.OK, "خروجی واقعی از مدل دریافت شد.")
            }
            else -> {
                inferenceState = InferenceHealthState.FAILED
                ScoreBreakdownItem("inference", "تست Inference", 0, 20, ScoreState.FAIL, inferenceMessage ?: "قابلیت چت صراحتاً پشتیبانی نمی‌شود.")
            }
        }

        val (latencyScore, latencyState, latencyReason) = scoreLatency(if (inferenceOk == true) inferenceLatency else discoveryLatency ?: inferenceLatency)
        val latency = ScoreBreakdownItem("latency", "تاخیر (Latency)", latencyScore, 10, latencyState, latencyReason)
        val breakdown = listOf(reachability, auth, models, inference, latency)
        val conflicting = discoveryStatus == "DISCOVERY_SUCCESS" && inferenceOk == false &&
            (inferenceCode == "INVALID_API_KEY" || inferenceCode == "UNAUTHORIZED" || inferenceCode == "FORBIDDEN" || inferenceCode == "NOT_FOUND")
        val score = breakdown.sumOf { it.score }.coerceIn(0, 100)
        val grade = when {
            untested -> HealthGrade.UNVERIFIED
            reachability.state == ScoreState.FAIL || auth.state == ScoreState.FAIL || inferenceState == InferenceHealthState.FAILED -> HealthGrade.FAILED
            conflicting || models.state == ScoreState.WARN || inferenceState == InferenceHealthState.UNKNOWN || latency.state == ScoreState.WARN -> HealthGrade.WARNING
            else -> HealthGrade.HEALTHY
        }
        return HealthScoreSummary(score, grade, inferenceState, conflicting, breakdown)
    }
}
