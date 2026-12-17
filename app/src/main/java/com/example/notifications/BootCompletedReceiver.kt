package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.db.TaskFlowDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val dao = TaskFlowDatabase.getInstance(context).dao()
        val tasksById = dao.getAllTasksOnce().associateBy { it.id }
        val reminders = dao.getAllRemindersOnce()
        reminders.forEach { reminder ->
          val task = tasksById[reminder.taskId] ?: return@forEach
          ReminderScheduler.scheduleReminder(context, task, reminder)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
