package com.example.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LegacyKeyMigrationIntegrationTest {
    @Test
    fun version2DatabaseMigratesToV5AndRepositoryEncryptsLegacyApiKey() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "pulsekey_legacy_key_migration_integration_test.db"
        context.deleteDatabase(databaseName)

        val legacyApiKey = "legacy-v2-api-key-for-integration-test"
        createVersion2Database(context, databaseName, legacyApiKey)

        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()

        try {
            // Opening Room must perform the real on-disk v2 -> v4 migration.
            val migratedRow = database.apiDao().getEndpointByIdSync(41L)
            assertNotNull(migratedRow)
            assertEquals(5, database.openHelper.readableDatabase.version)
            assertEquals(legacyApiKey, migratedRow!!.apiKey)

            // The repository startup migration must replace plaintext in the database.
            val secretStore = SecretStore()
            val repository = ApiRepository(database.apiDao(), secretStore)
            repository.migrateLegacyApiKeys()

            val persisted = database.apiDao().getEndpointByIdSync(41L)
            assertNotNull(persisted)
            assertTrue(secretStore.isEncrypted(persisted!!.apiKey))
            assertNotEquals(legacyApiKey, persisted.apiKey)
            assertEquals(legacyApiKey, secretStore.decrypt(persisted.apiKey))

            // Repository-facing entities must still expose the original usable key.
            val repositoryEndpoint = repository.getEndpointById(41L).first()
            assertNotNull(repositoryEndpoint)
            assertEquals(legacyApiKey, repositoryEndpoint!!.apiKey)
            assertEquals("Legacy profile", repositoryEndpoint.name)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun createVersion2Database(
        context: android.content.Context,
        databaseName: String,
        apiKey: String
    ) {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            sqlite.execSQL("""
                CREATE TABLE api_endpoints (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, provider TEXT NOT NULL,
                    baseUrl TEXT NOT NULL, apiKey TEXT NOT NULL, authHeaderStyle TEXT NOT NULL, isEnabled INTEGER NOT NULL,
                    lastCheckedAt INTEGER NOT NULL, healthScore INTEGER NOT NULL, latencyMs INTEGER NOT NULL,
                    status TEXT NOT NULL, errorMessage TEXT, selectedModel TEXT, modelsStatus TEXT NOT NULL,
                    chatStatus TEXT NOT NULL, inferenceLatencyMs INTEGER NOT NULL, inferencePreview TEXT,
                    discoveredModels TEXT NOT NULL, discoveryStatus TEXT NOT NULL, timeoutMs INTEGER NOT NULL, maxRetries INTEGER NOT NULL
                )
            """.trimIndent())
            sqlite.execSQL("""
                CREATE TABLE check_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, endpointId INTEGER NOT NULL, timestamp INTEGER NOT NULL,
                    latencyMs INTEGER NOT NULL, statusCode INTEGER NOT NULL, resultCode TEXT NOT NULL, message TEXT NOT NULL
                )
            """.trimIndent())
            val insert = sqlite.compileStatement("""
                INSERT INTO api_endpoints (
                    id,name,provider,baseUrl,apiKey,authHeaderStyle,isEnabled,lastCheckedAt,healthScore,latencyMs,status,
                    errorMessage,selectedModel,modelsStatus,chatStatus,inferenceLatencyMs,inferencePreview,discoveredModels,
                    discoveryStatus,timeoutMs,maxRetries
                ) VALUES (41,'Legacy profile','Custom','https://example.invalid/v1',?,'Bearer',
                    1,0,0,0,'UNTESTED',NULL,NULL,'NOT_TESTED','NOT_TESTED',0,NULL,'','UNTESTED',15000,1)
            """.trimIndent())
            insert.bindString(1, apiKey)
            insert.executeInsert()
            insert.close()
            sqlite.execSQL("INSERT INTO check_history VALUES (51,41,1700000000000,120,200,'OK','Preserved history')")
            sqlite.version = 2
        } finally {
            sqlite.close()
        }
    }
}
