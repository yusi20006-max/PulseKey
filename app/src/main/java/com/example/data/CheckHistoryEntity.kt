package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "check_history",
    indices = [Index(value = ["endpointId", "timestamp"])]
)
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
