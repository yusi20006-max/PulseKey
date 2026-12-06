package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HealthGrade
import com.example.data.HealthScoreSummary
import com.example.data.InferenceHealthState
import com.example.data.ScoreBreakdownItem
import com.example.data.ScoreState

@Composable
fun HealthScoreCard(
    apiName: String,
    summary: HealthScoreSummary,
    latencyMs: Long? = null
) {
    val clampedScore = summary.score.coerceIn(0, 100)
    val (gradeLabel, badgeColor, barColor) = getGradeMeta(summary.grade)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = apiName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    val infLabel = getInferenceStateLabel(summary.inferenceState)
                    val latText = if (latencyMs != null && latencyMs > 0) " • تاخیر: ${latencyMs}ms" else ""
                    Text(
                        text = "وضعیت Inference: $infLabel$latText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = badgeColor.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = gradeLabel,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }

                    Text(
                        text = "$clampedScore",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "/100",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            // Progress bar
            LinearProgressIndicator(
                progress = { clampedScore / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            // Conflicting evidence warning
            if (summary.hasConflictingEvidence) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "CONFLICTING_EVIDENCE: دسترسی لیست مدل‌ها با نتیجه تست inference هم‌خوانی ندارد؛ مدل یا سطح دسترسی کلید را بررسی کنید.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF92400E)
                    )
                }
            }

            // Breakdown section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("جزئیات امتیازدهی (Score Breakdown)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)

                summary.breakdown.forEach { item ->
                    BreakdownItemRow(item, barColor)
                }
            }
        }
    }
}

@Composable
fun BreakdownItemRow(item: ScoreBreakdownItem, activeColor: Color) {
    val (stateText, stateColor) = getItemStateBadge(item.state)
    val ratio = if (item.maxScore > 0) (item.score.toFloat() / item.maxScore.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = stateColor.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = stateText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = stateColor
                        )
                    }
                }

                Text(
                    text = "${item.score} / ${item.maxScore}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = activeColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant
            )

            Text(
                text = item.reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun getGradeMeta(grade: HealthGrade): Triple<String, Color, Color> {
    return when (grade) {
        HealthGrade.HEALTHY -> Triple("سالم", Color(0xFF10B981), Color(0xFF10B981))
        HealthGrade.WARNING -> Triple("هشدار / ناقص", Color(0xFFF59E0B), Color(0xFFF59E0B))
        HealthGrade.FAILED -> Triple("ناموفق", Color(0xFFEF4444), Color(0xFFEF4444))
        HealthGrade.UNVERIFIED -> Triple("بررسی‌نشده", Color(0xFF64748B), Color(0xFF64748B))
    }
}

private fun getItemStateBadge(state: ScoreState): Pair<String, Color> {
    return when (state) {
        ScoreState.OK -> Pair("تاییدشده", Color(0xFF10B981))
        ScoreState.WARN -> Pair("هشدار", Color(0xFFF59E0B))
        ScoreState.FAIL -> Pair("خطا", Color(0xFFEF4444))
        ScoreState.UNKNOWN -> Pair("UNKNOWN", Color(0xFF64748B))
    }
}

private fun getInferenceStateLabel(state: InferenceHealthState): String {
    return when (state) {
        InferenceHealthState.VERIFIED_OK -> "تست واقعی موفق (VERIFIED_OK)"
        InferenceHealthState.FAILED -> "تست واقعی ناموفق (FAILED)"
        InferenceHealthState.UNKNOWN -> "تست‌نشده (UNKNOWN)"
    }
}
