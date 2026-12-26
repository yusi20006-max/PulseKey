package com.example.data

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "capability_evidence",
    primaryKeys = ["endpointId", "provider", "baseUrl", "model", "capability"],
    indices = [Index(value = ["endpointId", "testedAt"])]
)
data class CapabilityEvidenceEntity(
    val endpointId: Long,
    val provider: String,
    val baseUrl: String,
    val model: String,
    val capability: String,
    val state: String,
    val testedAt: Long,
    val summary: String
) {
    fun identity() = ModelIdentity(endpointId, provider, baseUrl, model)
}
