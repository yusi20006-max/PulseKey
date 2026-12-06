package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "check_history")
data class CheckHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val endpointId: Long,
    val timestamp: Long = System.currentTimeMillis(),
    val latencyMs: Long,
    val statusCode: Int,
    val resultCode: String,
    val message: String
)
