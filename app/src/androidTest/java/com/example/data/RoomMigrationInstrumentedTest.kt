package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomMigrationInstrumentedTest {
    @Test
    fun migratesVersion2WithoutDroppingProfilesOrHistory() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
        createVersion2Database(context)

        val database = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            AppDatabase.DATABASE_NAME
        )
            .addMigrations(AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val endpoint = database.apiDao().getEndpointByIdSync(41L)
            assertNotNull(endpoint)
            assertEquals("Legacy profile", endpoint!!.name)
            assertEquals("legacy-key-placeholder", endpoint.apiKey)

            val history = database.apiDao().getAllHistorySnapshot()
            assertEquals(1, history.size)
            assertEquals("OK", history.single().resultCode)

            val indexCursor = database.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' " +
                    "AND name = 'index_check_history_endpointId_timestamp'"
            )
            indexCursor.use { assertTrue(it.moveToFirst()) }
        } finally {
            database.close()
            context.deleteDatabase(AppDatabase.DATABASE_NAME)
        }
    }

    private fun createVersion2Database(context: Context) {
        val file = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        file.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            sqlite.execSQL(
                """
                CREATE TABLE IF NOT EXISTS api_endpoints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL,
                    provider TEXT NOT NULL,
                    baseUrl TEXT NOT NULL,
                    apiKey TEXT NOT NULL,
                    authHeaderStyle TEXT NOT NULL,
                    isEnabled INTEGER NOT NULL,
                    lastCheckedAt INTEGER NOT NULL,
                    healthScore INTEGER NOT NULL,
                    latencyMs INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    errorMessage TEXT,
                    selectedModel TEXT,
                    modelsStatus TEXT NOT NULL,
                    chatStatus TEXT NOT NULL,
                    inferenceLatencyMs INTEGER NOT NULL,
                    inferencePreview TEXT,
                    discoveredModels TEXT NOT NULL,
                    discoveryStatus TEXT NOT NULL,
                    timeoutMs INTEGER NOT NULL,
                    maxRetries INTEGER NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                CREATE TABLE IF NOT EXISTS check_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    endpointId INTEGER NOT NULL,
                    timestamp INTEGER NOT NULL,
                    latencyMs INTEGER NOT NULL,
                    statusCode INTEGER NOT NULL,
                    resultCode TEXT NOT NULL,
                    message TEXT NOT NULL
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO api_endpoints (
                    id, name, provider, baseUrl, apiKey, authHeaderStyle, isEnabled,
                    lastCheckedAt, healthScore, latencyMs, status, errorMessage,
                    selectedModel, modelsStatus, chatStatus, inferenceLatencyMs,
                    inferencePreview, discoveredModels, discoveryStatus, timeoutMs, maxRetries
                ) VALUES (
                    41, 'Legacy profile', 'Custom', 'https://example.invalid/v1',
                    'legacy-key-placeholder', 'Bearer', 1, 0, 0, 0, 'UNTESTED',
                    NULL, NULL, 'NOT_TESTED', 'NOT_TESTED', 0, NULL, '',
                    'UNTESTED', 15000, 1
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO check_history (
                    id, endpointId, timestamp, latencyMs, statusCode, resultCode, message
                ) VALUES (51, 41, 1700000000000, 120, 200, 'OK', 'Preserved history')
                """.trimIndent()
            )
            sqlite.version = 2
        } finally {
            sqlite.close()
        }
    }
}
