package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Local-first Room SQLite database (v5) with strict non-destructive migrations (`1 -> 5`).
 *
 * Schema versioning:
 * - `exportSchema = true` exports JSON snapshots to `app/schemas/com.example.data.local.AppDatabase/`
 *   (configured via KSP `room.schemaLocation` in `app/build.gradle.kts`). Commit every `<version>.json`
 *   file in version control to enable automated migration validation.
 * - `fallbackToDestructiveMigration(...)` is intentionally absent so a missing migration fails fast
 *   during development/testing instead of silently erasing user health history on device.
 *
 * Recommended next-phase local encryption architecture (SQLCipher + Android Keystore):
 * 1. Dependency: `net.zetetic:sqlcipher-android` (replaces legacy `android-database-sqlcipher`).
 * 2. Key management: generate a 32-byte cryptographically secure random passphrase once via
 *    `SecureRandom`, wrap it using an `AndroidKeyStore` AES-256/GCM key (`KeyGenParameterSpec`),
 *    and persist only the encrypted ciphertext + IV in device-private storage.
 * 3. Startup wiring: unwrap the passphrase into a temporary `ByteArray`, pass
 *    `SupportOpenHelperFactory(passphrase)` to `Room.databaseBuilder(...).openHelperFactory(...)`,
 *    and immediately zero the `ByteArray` in a `finally` block.
 * 4. One-time plaintext upgrade: detect an existing unencrypted `equilibre_ebm_local.db`, export
 *    all tables into a temporary encrypted file via `PRAGMA sqlcipher_export('encrypted')`, verify
 *    integrity, and atomically swap files before opening Room.
 */
@Database(
    entities = [
        UserProfileEntity::class,
        MealEntryEntity::class,
        WeightEntryEntity::class,
        WaistEntryEntity::class,
        DailyLogEntity::class,
        OfflineMealDraftEntity::class,
        CachedFoodProductEntity::class
    ],
    version = 6,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun mealEntryDao(): MealEntryDao
    abstract fun weightEntryDao(): WeightEntryDao
    abstract fun waistEntryDao(): WaistEntryDao
    abstract fun dailyLogDao(): DailyLogDao
    abstract fun offlineMealDraftDao(): OfflineMealDraftDao
    abstract fun foodCatalogDao(): FoodCatalogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN weeklyWorkoutSessions INTEGER NOT NULL DEFAULT 2")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN customDeficitKcal INTEGER NOT NULL DEFAULT 400")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN healthConnectEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN activeCaloriesBurned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN checklistCompletedMask INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN showMenstrualCycleContext INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN activitySource TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("ALTER TABLE daily_logs ADD COLUMN checklistDismissedMask INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN pinIfThenOnHome INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN appLanguage TEXT NOT NULL DEFAULT 'fr'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_meal_drafts (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dateEpochDay INTEGER NOT NULL,
                        mealType TEXT NOT NULL,
                        promptText TEXT NOT NULL,
                        photoUriString TEXT,
                        failureReason TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS waist_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dateEpochDay INTEGER NOT NULL,
                        waistCm REAL NOT NULL,
                        timestampMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO waist_entries (dateEpochDay, waistCm, timestampMs)
                    SELECT dateEpochDay, waistCm, timestampMs
                    FROM weight_entries
                    WHERE waistCm IS NOT NULL
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS food_catalog_cache (
                        code TEXT NOT NULL PRIMARY KEY,
                        source TEXT NOT NULL,
                        name TEXT NOT NULL,
                        normalizedName TEXT NOT NULL,
                        brand TEXT NOT NULL,
                        normalizedBrand TEXT NOT NULL,
                        category TEXT NOT NULL,
                        kcalPer100g REAL NOT NULL,
                        proteinPer100g REAL NOT NULL,
                        carbsPer100g REAL NOT NULL,
                        fatPer100g REAL NOT NULL,
                        fiberPer100g REAL NOT NULL,
                        servingGrams REAL NOT NULL,
                        servingLabel TEXT NOT NULL,
                        novaGroup INTEGER,
                        nutriScore TEXT,
                        imageSmallUrl TEXT,
                        cachedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_food_catalog_cache_normalizedName ON food_catalog_cache (normalizedName)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_food_catalog_cache_source ON food_catalog_cache (source)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "equilibre_ebm_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
