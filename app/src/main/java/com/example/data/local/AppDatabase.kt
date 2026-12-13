package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [PeerDeviceEntity::class, ChatMessageEntity::class],
  version = 3,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun chatDao(): ChatDao

  companion object {
    @Volatile private var INSTANCE: AppDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN replyToId TEXT")
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN replyToSender TEXT")
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN replyToText TEXT")
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN reactionEmoji TEXT")
          db.execSQL(
            "ALTER TABLE chat_messages ADD COLUMN deletedForEveryone INTEGER NOT NULL DEFAULT 0"
          )
        }
      }

    private val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN messageType TEXT NOT NULL DEFAULT 'TEXT'")
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN fileName TEXT")
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN fileMimeType TEXT")
          db.execSQL(
            "ALTER TABLE chat_messages ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0"
          )
          db.execSQL("ALTER TABLE chat_messages ADD COLUMN mediaBase64 TEXT")
          db.execSQL(
            "ALTER TABLE chat_messages ADD COLUMN audioDurationMs INTEGER NOT NULL DEFAULT 0"
          )
        }
      }

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "bluechat_local.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
