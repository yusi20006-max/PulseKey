package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ApiEndpointEntity::class, CheckHistoryEntity::class, CapabilityEvidenceEntity::class],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun apiDao(): ApiDao

    companion object {
        const val DATABASE_NAME = "api_token_manager_db"

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_check_history_endpointId_timestamp` " +
                        "ON `check_history` (`endpointId`, `timestamp`)"
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `api_endpoints` ADD COLUMN `discoveryErrorCode` TEXT")
                database.execSQL("ALTER TABLE `api_endpoints` ADD COLUMN `inferenceErrorCode` TEXT")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `capability_evidence` (
                        `endpointId` INTEGER NOT NULL,
                        `provider` TEXT NOT NULL,
                        `baseUrl` TEXT NOT NULL,
                        `model` TEXT NOT NULL,
                        `capability` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `testedAt` INTEGER NOT NULL,
                        `summary` TEXT NOT NULL,
                        PRIMARY KEY(`endpointId`, `provider`, `baseUrl`, `model`, `capability`)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_capability_evidence_endpointId_testedAt` " +
                        "ON `capability_evidence` (`endpointId`, `testedAt`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
