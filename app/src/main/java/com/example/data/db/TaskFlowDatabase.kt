package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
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
  ],
  version = 1,
  exportSchema = false,
)
@TypeConverters(TaskFlowTypeConverters::class)
abstract class TaskFlowDatabase : RoomDatabase() {
  abstract fun dao(): TaskFlowDao

  companion object {
    @Volatile private var INSTANCE: TaskFlowDatabase? = null

    fun getInstance(context: Context): TaskFlowDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                TaskFlowDatabase::class.java,
                "taskflow_db",
              )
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
