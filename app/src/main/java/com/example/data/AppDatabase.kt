package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MessageRecord::class, ChatControlEntity::class],
    version = 6,
    exportSchema = false,
)
@TypeConverters(AppSourceConverter::class, AttachmentKindConverter::class, ChatSoundModeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun chatControlDao(): ChatControlDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE message_records ADD COLUMN isGroupChat INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS chat_controls (
                        conversationKey TEXT NOT NULL PRIMARY KEY,
                        senderName TEXT NOT NULL,
                        source TEXT NOT NULL,
                        isGroupChat INTEGER NOT NULL DEFAULT 0,
                        enhancedNotificationEnabled INTEGER NOT NULL DEFAULT 1,
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentPath TEXT")
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentHash TEXT")
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentMimeType TEXT")
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentKind TEXT")
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentWidth INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE message_records ADD COLUMN attachmentHeight INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE chat_controls ADD COLUMN maxRetainedMessages INTEGER NOT NULL DEFAULT -1",
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE chat_controls ADD COLUMN retentionHours INTEGER NOT NULL DEFAULT -1",
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE chat_controls ADD COLUMN soundMode TEXT NOT NULL DEFAULT 'FOLLOW_GLOBAL'",
                )
                db.execSQL(
                    "ALTER TABLE chat_controls ADD COLUMN customSoundUri TEXT",
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "line_preview_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
