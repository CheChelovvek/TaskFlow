package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.db.ReminderEntity
import com.example.data.db.TaskEntity
import com.example.model.NotificationSoundOption

object ReminderScheduler {
  const val CHANNEL_DEFAULT = "taskflow_reminders_default"
  const val CHANNEL_GENTLE = "taskflow_reminders_gentle"
  const val CHANNEL_SILENT = "taskflow_reminders_silent"

  const val EXTRA_TASK_ID = "extra_task_id"
  const val EXTRA_REMINDER_ID = "extra_reminder_id"
  const val EXTRA_TASK_TITLE = "extra_task_title"
  const val EXTRA_LIST_ID = "extra_list_id"

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val defaultChannel =
      NotificationChannel(
        CHANNEL_DEFAULT,
        "Напоминания о задачах",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Своевременные уведомления по задачам TaskFlow"
        enableVibration(true)
      }

    val gentleUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val gentleChannel =
      NotificationChannel(
        CHANNEL_GENTLE,
        "Мягкие напоминания",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "Спокойные напоминания без навязчивого сигнала"
        setSound(
          gentleUri,
          AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
        )
      }

    val silentChannel =
      NotificationChannel(
        CHANNEL_SILENT,
        "Тихие уведомления",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Беззвучные уведомления в шторке"
        setSound(null, null)
        enableVibration(false)
      }

    manager.createNotificationChannel(defaultChannel)
    manager.createNotificationChannel(gentleChannel)
    manager.createNotificationChannel(silentChannel)
  }

  fun channelIdFor(soundOption: NotificationSoundOption): String =
    when (soundOption) {
      NotificationSoundOption.DEFAULT -> CHANNEL_DEFAULT
      NotificationSoundOption.GENTLE_CHIME -> CHANNEL_GENTLE
      NotificationSoundOption.SILENT -> CHANNEL_SILENT
    }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun scheduleReminder(context: Context, task: TaskEntity, reminder: ReminderEntity) {
    if (!reminder.isEnabled || task.isCompleted || task.isDeleted || task.isArchived) {
      cancelReminder(context, reminder.id)
      return
    }
    if (reminder.triggerAtMillis <= System.currentTimeMillis()) return

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pendingIntent = buildPendingIntent(context, task, reminder)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      alarmManager.setAndAllowWhileIdle(
        AlarmManager.RTC_WAKEUP,
        reminder.triggerAtMillis,
        pendingIntent,
      )
    } else {
      alarmManager.set(AlarmManager.RTC_WAKEUP, reminder.triggerAtMillis, pendingIntent)
    }
  }

  fun cancelReminder(context: Context, reminderId: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, ReminderReceiver::class.java)
    val pi =
      PendingIntent.getBroadcast(
        context,
        reminderId.toInt(),
        intent,
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
      )
    if (pi != null) {
      alarmManager.cancel(pi)
      pi.cancel()
    }
  }

  private fun buildPendingIntent(
    context: Context,
    task: TaskEntity,
    reminder: ReminderEntity,
  ): PendingIntent {
    val intent =
      Intent(context, ReminderReceiver::class.java).apply {
        putExtra(EXTRA_TASK_ID, task.id)
        putExtra(EXTRA_REMINDER_ID, reminder.id)
        putExtra(EXTRA_TASK_TITLE, task.title)
        putExtra(EXTRA_LIST_ID, task.listId ?: -1L)
      }
    return PendingIntent.getBroadcast(
      context,
      reminder.id.toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
