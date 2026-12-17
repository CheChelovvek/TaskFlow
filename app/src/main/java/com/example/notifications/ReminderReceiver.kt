package com.example.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.TaskFlowDatabase
import com.example.data.preferences.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

class ReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
    val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
    val fallbackTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE) ?: "Задача TaskFlow"
    if (taskId <= 0L) return

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val prefs = SettingsRepository(context).preferencesFlow.first()
        if (!prefs.notificationsEnabled) return@launch
        if (!ReminderScheduler.hasNotificationPermission(context)) return@launch

        // Check manual snooze or quiet hours
        val now = System.currentTimeMillis()
        if (prefs.quietUntilMillis != null && now < prefs.quietUntilMillis) return@launch
        if (prefs.quietModeEnabled) {
          val cal = Calendar.getInstance()
          val hour = cal.get(Calendar.HOUR_OF_DAY)
          val start = prefs.quietHoursStart
          val end = prefs.quietHoursEnd
          val inQuiet =
            if (start <= end) hour in start until end else (hour >= start || hour < end)
          if (inQuiet) return@launch
        }

        val dao = TaskFlowDatabase.getInstance(context).dao()
        val task = dao.getTaskById(taskId)
        if (task == null || task.isCompleted || task.isDeleted || task.isArchived) return@launch

        val list = task.listId?.let { dao.getListById(it) }
        if (list != null && !list.notificationsEnabled) return@launch

        ReminderScheduler.ensureChannels(context)
        val channelId = ReminderScheduler.channelIdFor(prefs.notificationSound)

        val openIntent =
          Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
          }
        val contentPendingIntent =
          PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )

        val subtitle =
          list?.name?.let { "$it • Напоминание о задаче" } ?: "Напоминание о задаче"

        val notification =
          NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(task.title.ifBlank { fallbackTitle })
            .setContentText(subtitle)
            .setStyle(
              NotificationCompat.BigTextStyle()
                .bigText(task.description.ifBlank { subtitle })
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(context)
          .notify((reminderId.takeIf { it > 0 } ?: taskId).toInt(), notification)
      } catch (_: SecurityException) {
        // Permission revoked between check and notify
      } finally {
        pendingResult.finish()
      }
    }
  }
}
