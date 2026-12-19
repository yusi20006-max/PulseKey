package com.example.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
            val id = runBlocking {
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
            runBlocking { repository.migrateLegacyApiKeys() }

            val persisted = runBlocking { dao.getEndpointByIdSync(id) }
            assertTrue(persisted != null)
            assertTrue(secretStore.isEncrypted(persisted!!.apiKey))
            assertNotEquals(legacyApiKey, persisted.apiKey)
            assertEquals(legacyApiKey, secretStore.decrypt(persisted.apiKey))
        } finally {
            database.close()
        }
    }

    @Test
    fun repositoryDeletesEndpointAfterDecryptingItsApiKey() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = database.apiDao()
            val secretStore = SecretStore()
            val apiKey = "encrypted-delete-test-key"
            val id = runBlocking {
                dao.insertEndpoint(
                    ApiEndpointEntity(
                        name = "Delete test",
                        provider = "Custom",
                        baseUrl = "https://example.invalid/v1",
                        apiKey = secretStore.encrypt(apiKey)
                    )
                )
            }
            val repository = ApiRepository(dao, secretStore)
            val repositoryView = runBlocking { repository.getEndpointById(id).first() }
            assertEquals(apiKey, repositoryView?.apiKey)

            runBlocking { repository.deleteEndpoint(repositoryView!!) }

            assertNull(runBlocking { dao.getEndpointByIdSync(id) })
        } finally {
            database.close()
        }
    }
}
