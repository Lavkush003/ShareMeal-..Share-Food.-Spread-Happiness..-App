package com.sharemeal.app.data.local.database

import android.database.Cursor
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        DonorProfileEntity::class,
        NgoProfileEntity::class,
        FoodDonationEntity::class,
        DonationRequestEntity::class,
        PickupEntity::class,
        NotificationEntity::class,
        DonationHistoryEntity::class,
        PendingSyncEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class ShareMealDatabase : RoomDatabase() {

    abstract fun shareMealDao(): ShareMealDao

    companion object {
        const val DATABASE_NAME = "sharemeal.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "users",
                    "donor_profiles",
                    "ngo_profiles",
                    "food_donations",
                    "donation_requests",
                    "pickups",
                    "notifications",
                    "donation_history"
                ).forEach { table ->
                    addColumnIfMissing(db, table, "sync_server_id", "TEXT")
                    addColumnIfMissing(db, table, "sync_server_updated_at", "INTEGER")
                    addColumnIfMissing(
                        db,
                        table,
                        "sync_state",
                        "TEXT NOT NULL DEFAULT 'SYNCED'"
                    )
                    addColumnIfMissing(
                        db,
                        table,
                        "sync_is_dirty",
                        "INTEGER NOT NULL DEFAULT 0"
                    )
                    addColumnIfMissing(db, table, "sync_last_error", "TEXT")
                }

                addColumnIfMissing(
                    db,
                    "food_donations",
                    "is_draft",
                    "INTEGER NOT NULL DEFAULT 0"
                )
                addColumnIfMissing(
                    db,
                    "food_donations",
                    "updated_at",
                    "INTEGER NOT NULL DEFAULT 0"
                )

                addColumnIfMissing(
                    db,
                    "pending_sync",
                    "path",
                    "TEXT NOT NULL DEFAULT ''"
                )
                addColumnIfMissing(
                    db,
                    "pending_sync",
                    "method",
                    "TEXT NOT NULL DEFAULT 'POST'"
                )
                addColumnIfMissing(
                    db,
                    "pending_sync",
                    "payload_json",
                    "TEXT NOT NULL DEFAULT '{}'"
                )
                addColumnIfMissing(
                    db,
                    "pending_sync",
                    "attempt_count",
                    "INTEGER NOT NULL DEFAULT 0"
                )
                addColumnIfMissing(db, "pending_sync", "next_retry_at", "INTEGER")
                addColumnIfMissing(db, "pending_sync", "last_error", "TEXT")
                addColumnIfMissing(db, "pending_sync", "server_snapshot_json", "TEXT")
                addColumnIfMissing(
                    db,
                    "pending_sync",
                    "status",
                    "TEXT NOT NULL DEFAULT 'PENDING'"
                )
            }

            private fun addColumnIfMissing(
                db: SupportSQLiteDatabase,
                table: String,
                column: String,
                definition: String
            ) {
                if (!tableExists(db, table) || columnExists(db, table, column)) return
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }

            private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
                val cursor = db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
                    arrayOf(table)
                )
                return cursor.use { it.count > 0 }
            }

            private fun columnExists(
                db: SupportSQLiteDatabase,
                table: String,
                column: String
            ): Boolean {
                val cursor: Cursor = db.query("PRAGMA table_info(`$table`)")
                return cursor.use {
                    val nameIndex = it.getColumnIndex("name")
                    if (nameIndex < 0) return false
                    while (it.moveToNext()) {
                        if (it.getString(nameIndex) == column) return true
                    }
                    false
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "food_donations", "latitude", "REAL")
                addColumnIfMissing(db, "food_donations", "longitude", "REAL")
                repairNotificationsRequestId(db)
            }

            private fun repairNotificationsRequestId(db: SupportSQLiteDatabase) {
                if (!tableExists(db, "notifications")) return

                if (!columnExists(db, "notifications", "request_id")) {
                    db.execSQL("ALTER TABLE `notifications` ADD COLUMN `request_id` TEXT")
                } else if (columnIsNotNull(db, "notifications", "request_id")) {
                    db.execSQL("DROP TABLE IF EXISTS `notifications_new`")
                    db.execSQL(
                        "CREATE TABLE `notifications_new` (" +
                            "`id` TEXT NOT NULL, " +
                            "`recipient_id` TEXT NOT NULL, " +
                            "`type` TEXT NOT NULL, " +
                            "`title` TEXT NOT NULL, " +
                            "`body` TEXT NOT NULL, " +
                            "`request_id` TEXT, " +
                            "`donation_id` TEXT, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "`is_read` INTEGER NOT NULL, " +
                            "`sync_server_id` TEXT, " +
                            "`sync_server_updated_at` INTEGER, " +
                            "`sync_state` TEXT NOT NULL, " +
                            "`sync_is_dirty` INTEGER NOT NULL, " +
                            "`sync_last_error` TEXT, " +
                            "PRIMARY KEY(`id`))"
                    )
                    db.execSQL(
                        "INSERT INTO `notifications_new` (" +
                            "`id`, `recipient_id`, `type`, `title`, `body`, `request_id`, " +
                            "`donation_id`, `created_at`, `is_read`, `sync_server_id`, " +
                            "`sync_server_updated_at`, `sync_state`, `sync_is_dirty`, `sync_last_error`" +
                            ") SELECT " +
                            "`id`, `recipient_id`, `type`, `title`, `body`, `request_id`, " +
                            "`donation_id`, `created_at`, `is_read`, `sync_server_id`, " +
                            "`sync_server_updated_at`, `sync_state`, `sync_is_dirty`, `sync_last_error` " +
                            "FROM `notifications`"
                    )
                    db.execSQL("DROP TABLE `notifications`")
                    db.execSQL("ALTER TABLE `notifications_new` RENAME TO `notifications`")
                }

                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_recipient_id_created_at` " +
                        "ON `notifications` (`recipient_id`, `created_at`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_request_id` " +
                        "ON `notifications` (`request_id`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_sync_state` " +
                        "ON `notifications` (`sync_state`)"
                )
            }

            private fun addColumnIfMissing(
                db: SupportSQLiteDatabase,
                table: String,
                column: String,
                definition: String
            ) {
                if (!tableExists(db, table) || columnExists(db, table, column)) return
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }

            private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
                val cursor = db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
                    arrayOf(table)
                )
                return cursor.use { it.count > 0 }
            }

            private fun columnExists(
                db: SupportSQLiteDatabase,
                table: String,
                column: String
            ): Boolean {
                val cursor: Cursor = db.query("PRAGMA table_info(`$table`)")
                return cursor.use {
                    val nameIndex = it.getColumnIndex("name")
                    if (nameIndex < 0) return false
                    while (it.moveToNext()) {
                        if (it.getString(nameIndex) == column) return true
                    }
                    false
                }
            }

            private fun columnIsNotNull(
                db: SupportSQLiteDatabase,
                table: String,
                column: String
            ): Boolean {
                val cursor: Cursor = db.query("PRAGMA table_info(`$table`)")
                return cursor.use {
                    val nameIndex = it.getColumnIndex("name")
                    val notNullIndex = it.getColumnIndex("notnull")
                    if (nameIndex < 0 || notNullIndex < 0) return false
                    while (it.moveToNext()) {
                        if (it.getString(nameIndex) == column) {
                            return it.getInt(notNullIndex) == 1
                        }
                    }
                    false
                }
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(
                    db,
                    "donor_profiles",
                    "verification_category",
                    "TEXT"
                )
                addColumnIfMissing(
                    db,
                    "donor_profiles",
                    "verification_status",
                    "TEXT NOT NULL DEFAULT 'NOT_SUBMITTED'"
                )
                addColumnIfMissing(
                    db,
                    "donor_profiles",
                    "verification_document_info",
                    "TEXT"
                )
                addColumnIfMissing(
                    db,
                    "ngo_profiles",
                    "verification_documents",
                    "TEXT NOT NULL DEFAULT '[]'"
                )
                addColumnIfMissing(
                    db,
                    "ngo_profiles",
                    "verification_rejection_reason",
                    "TEXT"
                )
                addColumnIfMissing(
                    db,
                    "ngo_profiles",
                    "verification_submitted_at",
                    "INTEGER"
                )
                addColumnIfMissing(
                    db,
                    "ngo_profiles",
                    "verification_reviewed_at",
                    "INTEGER"
                )
                addColumnIfMissing(
                    db,
                    "ngo_profiles",
                    "account_status",
                    "TEXT NOT NULL DEFAULT 'ACTIVE'"
                )
            }

            private fun addColumnIfMissing(
                db: SupportSQLiteDatabase,
                table: String,
                column: String,
                definition: String
            ) {
                if (!tableExists(db, table) || columnExists(db, table, column)) return
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }

            private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
                val cursor = db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
                    arrayOf(table)
                )
                return cursor.use { it.count > 0 }
            }

            private fun columnExists(
                db: SupportSQLiteDatabase,
                table: String,
                column: String
            ): Boolean {
                val cursor: Cursor = db.query("PRAGMA table_info(`$table`)")
                return cursor.use {
                    val nameIndex = it.getColumnIndex("name")
                    if (nameIndex < 0) return false
                    while (it.moveToNext()) {
                        if (it.getString(nameIndex) == column) return true
                    }
                    false
                }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(
                    db,
                    "food_donations",
                    "is_urgent",
                    "INTEGER NOT NULL DEFAULT 0"
                )
            }

            private fun addColumnIfMissing(
                db: SupportSQLiteDatabase,
                table: String,
                column: String,
                definition: String
            ) {
                if (!tableExists(db, table) || columnExists(db, table, column)) return
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }

            private fun tableExists(db: SupportSQLiteDatabase, table: String): Boolean {
                val cursor = db.query(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ? LIMIT 1",
                    arrayOf(table)
                )
                return cursor.use { it.count > 0 }
            }

            private fun columnExists(
                db: SupportSQLiteDatabase,
                table: String,
                column: String
            ): Boolean {
                val cursor: Cursor = db.query("PRAGMA table_info(`$table`)")
                return cursor.use {
                    val nameIndex = it.getColumnIndex("name")
                    if (nameIndex < 0) return false
                    while (it.moveToNext()) {
                        if (it.getString(nameIndex) == column) return true
                    }
                    false
                }
            }
        }
    }
}
