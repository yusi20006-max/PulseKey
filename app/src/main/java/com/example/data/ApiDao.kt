package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ApiDao {
    @Query("SELECT * FROM api_endpoints ORDER BY id DESC")
    fun getAllEndpoints(): Flow<List<ApiEndpointEntity>>

    @Query("SELECT * FROM api_endpoints WHERE id = :id")
    fun getEndpointById(id: Long): Flow<ApiEndpointEntity?>

    @Query("SELECT * FROM api_endpoints WHERE id = :id")
    suspend fun getEndpointByIdSync(id: Long): ApiEndpointEntity?

    @Query("SELECT * FROM api_endpoints")
    suspend fun getAllEndpointsSnapshot(): List<ApiEndpointEntity>

    @Query("UPDATE api_endpoints SET apiKey = :encryptedApiKey WHERE id = :id AND apiKey = :expectedApiKey")
    suspend fun migrateApiKey(id: Long, expectedApiKey: String, encryptedApiKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEndpoint(endpoint: ApiEndpointEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertImportedEndpoints(endpoints: List<ApiEndpointEntity>): List<Long>

    @Update
    suspend fun updateEndpoint(endpoint: ApiEndpointEntity)

    @Delete
    suspend fun deleteEndpoint(endpoint: ApiEndpointEntity)

    @Query("SELECT * FROM check_history WHERE endpointId = :endpointId ORDER BY timestamp DESC LIMIT 50")
    fun getHistoryForEndpoint(endpointId: Long): Flow<List<CheckHistoryEntity>>

    @Query("SELECT * FROM check_history ORDER BY timestamp DESC")
    suspend fun getAllHistorySnapshot(): List<CheckHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: CheckHistoryEntity)

    @Query("DELETE FROM check_history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM capability_evidence WHERE endpointId = :endpointId AND provider = :provider AND baseUrl = :baseUrl AND model = :model ORDER BY capability")
    fun getCapabilityEvidence(endpointId: Long, provider: String, baseUrl: String, model: String): Flow<List<CapabilityEvidenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCapabilityEvidence(evidence: List<CapabilityEvidenceEntity>)

    @Query("DELETE FROM capability_evidence WHERE endpointId = :endpointId")
    suspend fun deleteCapabilityEvidenceForEndpoint(endpointId: Long)
}
