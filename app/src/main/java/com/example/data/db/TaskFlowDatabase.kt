package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
  entities = [
    TaskEntity::class,
    SubtaskEntity::class,
    TaskListEntity::class,
    ProjectEntity::class,
    TagEntity::class,
    TaskTagCrossRef::class,
    ReminderEntity::class,
    AttachmentEntity::class,
    TaskHistoryEntity::class,
    CompletionLogEntity::class,
    SmartListEntity::class,
    NoteEntity::class,
    AiCommandHistoryEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
@TypeConverters(TaskFlowTypeConverters::class)
abstract class TaskFlowDatabase : RoomDatabase() {
  abstract fun dao(): TaskFlowDao

  companion object {
    @Volatile private var INSTANCE: TaskFlowDatabase? = null

    val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `notes` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `syncId` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `content` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `isPinned` INTEGER NOT NULL,
              `isFavorite` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isDeleted` ON `notes` (`isDeleted`)")
          db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_isPinned` ON `notes` (`isPinned`)")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ai_command_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `userInput` TEXT NOT NULL,
              `assistantReply` TEXT NOT NULL,
              `executedActionsSummary` TEXT NOT NULL,
              `isVoiceInput` INTEGER NOT NULL,
              `isPlaceholderResponse` INTEGER NOT NULL,
              `timestampMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ai_command_history_timestampMillis` ON `ai_command_history` (`timestampMillis`)"
          )
        }
      }

    fun getInstance(context: Context): TaskFlowDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                TaskFlowDatabase::class.java,
                "taskflow_db",
              )
              .addMigrations(MIGRATION_1_2)
              .addCallback(
                object : Callback() {
                  override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    CoroutineScope(Dispatchers.IO).launch {
                      seedDefaultCategoriesIfEmpty(getInstance(context).dao())
                    }
                  }
                }
              )
              .build()
              .also { INSTANCE = it }
        }
    }

    private suspend fun seedDefaultCategoriesIfEmpty(dao: TaskFlowDao) {
      if (dao.getAllListsOnce().isEmpty()) {
        dao.insertList(
          TaskListEntity(
            name = "Входящие",
            iconKey = "inbox",
            colorHex = 0xFF4F46E5,
            isPinned = true,
            sortOrder = 0,
          )
        )
        dao.insertList(
          TaskListEntity(
            name = "Работа",
            iconKey = "work",
            colorHex = 0xFF0284C7,
            sortOrder = 1,
          )
        )
        dao.insertList(
          TaskListEntity(
            name = "Личное",
            iconKey = "person",
            colorHex = 0xFF059669,
            sortOrder = 2,
          )
        )
        dao.insertList(
          TaskListEntity(
            name = "Дом",
            iconKey = "home",
            colorHex = 0xFFD97706,
            sortOrder = 3,
          )
        )
      }
    }
  }
}
