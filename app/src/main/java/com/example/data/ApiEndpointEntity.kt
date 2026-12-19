package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "api_endpoints")
data class ApiEndpointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val provider: String,
    val baseUrl: String,
    // Room stores the versioned Android Keystore ciphertext; repository-facing entities are decrypted.
    val apiKey: String,
    val authHeaderStyle: String = "Bearer",
    val isEnabled: Boolean = true,
    val lastCheckedAt: Long = 0L,
    val healthScore: Int = 0,
    val latencyMs: Long = 0L,
    val status: String = "UNTESTED",
    val errorMessage: String? = null,
    val selectedModel: String? = null,
    val modelsStatus: String = "NOT_TESTED",
    val chatStatus: String = "NOT_TESTED",
    val inferenceLatencyMs: Long = 0L,
    val inferencePreview: String? = null,
    val discoveredModels: String = "",
    val discoveryStatus: String = "UNTESTED",
    val timeoutMs: Long = 15000L,
    val maxRetries: Int = 1,
    val discoveryErrorCode: String? = null,
    val inferenceErrorCode: String? = null
)
