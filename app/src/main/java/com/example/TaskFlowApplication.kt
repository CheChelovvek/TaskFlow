package com.example

import android.app.Application
import com.example.ai.FirebaseTaskAiRepository
import com.example.ai.TaskAiRepository
import com.example.data.db.TaskFlowDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.data.sync.LocalOnlySyncEngine
import com.example.data.sync.SyncEngine
import com.example.notifications.ReminderScheduler

class TaskFlowApplication : Application() {
  val database: TaskFlowDatabase by lazy { TaskFlowDatabase.getInstance(this) }
  val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
  val syncEngine: SyncEngine by lazy { LocalOnlySyncEngine() }
  val taskRepository: TaskRepository by lazy {
    TaskRepository(
      context = this,
      dao = database.dao(),
      settingsRepository = settingsRepository,
      syncEngine = syncEngine,
    )
  }
  val taskAiRepository: TaskAiRepository by lazy {
    FirebaseTaskAiRepository(
      context = this,
      dao = database.dao(),
      taskRepository = taskRepository,
    )
  }

  override fun onCreate() {
    super.onCreate()
    ReminderScheduler.ensureChannels(this)
  }
}
