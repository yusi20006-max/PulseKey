package com.example.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecretStoreInstrumentedTest {
    @Test
    fun encryptsAndDecryptsApiKeyWithoutPersistingPlaintext() {
        val secretStore = SecretStore()
        val apiKey = "pulsekey-test-credential-123456"

        val encrypted = secretStore.encrypt(apiKey)

        assertTrue(secretStore.isEncrypted(encrypted))
        assertNotEquals(apiKey, encrypted)
        assertEquals(apiKey, secretStore.decrypt(encrypted))
    }

    @Test
    fun repositoryMigratesLegacyPlaintextRowsToCiphertext() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = database.apiDao()
            val legacyApiKey = "legacy-credential-for-migration"
            val id = runBlockingTest {
                dao.insertEndpoint(
                    ApiEndpointEntity(
                        name = "Legacy profile",
                        provider = "Custom",
                        baseUrl = "https://example.invalid/v1",
                        apiKey = legacyApiKey
                    )
                )
            }

            val secretStore = SecretStore()
            val repository = ApiRepository(dao, secretStore)
            runBlockingTest { repository.migrateLegacyApiKeys() }

            val persisted = runBlockingTest { dao.getEndpointByIdSync(id) }
            assertTrue(persisted != null)
            assertTrue(secretStore.isEncrypted(persisted!!.apiKey))
            assertNotEquals(legacyApiKey, persisted.apiKey)
            assertEquals(legacyApiKey, secretStore.decrypt(persisted.apiKey))
        } finally {
            database.close()
        }
    }

    private fun <T> runBlockingTest(block: suspend () -> T): T =
        kotlinx.coroutines.runBlocking { block() }
}
