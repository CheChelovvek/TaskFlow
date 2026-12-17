package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupPreview
import com.example.data.sync.SyncState
import com.example.model.AppFontFamily
import com.example.model.AppPreferences
import com.example.model.ColorSchemePreset
import com.example.model.CornerStyle
import com.example.model.DateFormatOption
import com.example.model.NotificationSoundOption
import com.example.model.TaskDisplayStyle
import com.example.model.TaskSortOrder
import com.example.model.ThemeMode
import com.example.model.TimeFormatOption
import com.example.model.UiDensity
import com.example.model.WeekStartDay
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AccentPaletteSwatches
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  prefs: AppPreferences,
  syncState: SyncState,
  backupPreview: BackupPreview?,
  onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
  onResetDefaults: () -> Unit,
  onExportBackup: (android.net.Uri) -> Unit,
  onInspectBackup: (android.net.Uri) -> Unit,
  onConfirmRestoreBackup: () -> Unit,
  onDismissBackupPreview: () -> Unit,
  onToggleDemoMode: (Boolean) -> Unit,
  onRequestCloudSync: () -> Unit,
) {
  val context = LocalContext.current
  val style = LocalTaskFlowStyle.current
  var showResetConfirm by remember { mutableStateOf(false) }
  var showHomeCustomize by remember { mutableStateOf(false) }
  var hasNotifPermission by remember {
    mutableStateOf(ReminderScheduler.hasNotificationPermission(context))
  }

  val notifPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted
    }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) onExportBackup(uri)
    }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onInspectBackup(uri)
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text("Настройки", style = MaterialTheme.typography.headlineMedium)
    }

    // 1. Personalization & Profile
    item {
      SettingsCard(title = "Профиль и интерфейс", icon = Icons.Rounded.Palette) {
        OutlinedTextField(
          value = prefs.userName,
          onValueChange = { name -> onUpdatePrefs { it.copy(userName = name) } },
          label = { Text("Ваше имя для приветствия") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Text("Тема оформления", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ThemeMode.entries.forEach { mode ->
            FilterChip(
              selected = prefs.themeMode == mode,
              onClick = { onUpdatePrefs { it.copy(themeMode = mode) } },
              label = { Text(mode.label) },
              modifier = Modifier.testTag("theme_${mode.name}"),
            )
          }
        }

        Text("Цветовая схема", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ColorSchemePreset.entries.forEach { preset ->
            FilterChip(
              selected = prefs.colorPreset == preset,
              onClick = { onUpdatePrefs { it.copy(colorPreset = preset) } },
              label = { Text(preset.label) },
              leadingIcon = {
                Box(
                  modifier =
                    Modifier.size(12.dp)
                      .clip(CircleShape)
                      .background(
                        Color(
                          if (preset == ColorSchemePreset.CUSTOM) prefs.customPrimaryHex
                          else preset.primaryHex
                        )
                      )
                )
              },
            )
          }
        }

        if (prefs.colorPreset == ColorSchemePreset.CUSTOM) {
          Text("Основной акцентный цвет", style = MaterialTheme.typography.labelMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AccentPaletteSwatches.forEach { hex ->
              Box(
                modifier =
                  Modifier.size(30.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                      width = if (prefs.customPrimaryHex == hex) 3.dp else 0.dp,
                      color = MaterialTheme.colorScheme.onSurface,
                      shape = CircleShape,
                    )
                    .clickable { onUpdatePrefs { it.copy(customPrimaryHex = hex) } }
              )
            }
          }
          Text("Дополнительный оттенок", style = MaterialTheme.typography.labelMedium)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AccentPaletteSwatches.forEach { hex ->
              Box(
                modifier =
                  Modifier.size(28.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                      width = if (prefs.customSecondaryHex == hex) 3.dp else 0.dp,
                      color = MaterialTheme.colorScheme.onSurface,
                      shape = CircleShape,
                    )
                    .clickable { onUpdatePrefs { it.copy(customSecondaryHex = hex) } }
              )
            }
          }
        }

        Text("Шрифт", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AppFontFamily.entries.forEach { font ->
            FilterChip(
              selected = prefs.fontFamily == font,
              onClick = { onUpdatePrefs { it.copy(fontFamily = font) } },
              label = { Text(font.label) },
            )
          }
        }

        Text(
          "Размер текста: ${(prefs.textScale * 100).toInt()}%",
          style = MaterialTheme.typography.labelLarge,
        )
        Slider(
          value = prefs.textScale,
          onValueChange = { scale -> onUpdatePrefs { it.copy(textScale = scale) } },
          valueRange = 0.85f..1.25f,
          steps = 7,
        )

        Text("Плотность интерфейса", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          UiDensity.entries.forEach { d ->
            FilterChip(
              selected = prefs.uiDensity == d,
              onClick = { onUpdatePrefs { it.copy(uiDensity = d) } },
              label = { Text(d.label) },
            )
          }
        }

        Text("Скругления элементов", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          CornerStyle.entries.forEach { c ->
            FilterChip(
              selected = prefs.cornerStyle == c,
              onClick = { onUpdatePrefs { it.copy(cornerStyle = c) } },
              label = { Text(c.label) },
            )
          }
        }

        Text("Стиль отображения задач", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TaskDisplayStyle.entries.forEach { s ->
            FilterChip(
              selected = prefs.taskDisplayStyle == s,
              onClick = { onUpdatePrefs { it.copy(taskDisplayStyle = s) } },
              label = { Text(s.label) },
            )
          }
        }

        SettingsSwitchRow(
          label = "Плавные анимации",
          checked = prefs.animationsEnabled,
          onCheckedChange = { v -> onUpdatePrefs { it.copy(animationsEnabled = v) } },
        )
        SettingsSwitchRow(
          label = "Показывать выполненные на главной",
          checked = prefs.showCompletedOnHome,
          onCheckedChange = { v -> onUpdatePrefs { it.copy(showCompletedOnHome = v) } },
        )
        SettingsSwitchRow(
          label = "Блок просроченных в календаре",
          checked = prefs.showCalendarOverdueStrip,
          onCheckedChange = { v -> onUpdatePrefs { it.copy(showCalendarOverdueStrip = v) } },
        )

        OutlinedButton(
          onClick = { showHomeCustomize = true },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, modifier = Modifier.size(18.dp))
          Text("  Настроить виджеты и порядок на главной")
        }
      }
    }

    // 2. Regional, Dates & Sorting
    item {
      SettingsCard(title = "Формат времени и сортировка", icon = Icons.Rounded.Schedule) {
        Text("Сортировка задач по умолчанию", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TaskSortOrder.entries.forEach { sort ->
            FilterChip(
              selected = prefs.defaultSortOrder == sort,
              onClick = { onUpdatePrefs { it.copy(defaultSortOrder = sort) } },
              label = { Text(sort.label) },
            )
          }
        }

        Text("Формат даты", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DateFormatOption.entries.forEach { df ->
            FilterChip(
              selected = prefs.dateFormat == df,
              onClick = { onUpdatePrefs { it.copy(dateFormat = df) } },
              label = { Text(df.label) },
            )
          }
        }

        Text("Формат времени", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TimeFormatOption.entries.forEach { tf ->
            FilterChip(
              selected = prefs.timeFormat == tf,
              onClick = { onUpdatePrefs { it.copy(timeFormat = tf) } },
              label = { Text(tf.label) },
            )
          }
        }

        Text("Первый день недели", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          WeekStartDay.entries.forEach { wd ->
            FilterChip(
              selected = prefs.weekStartDay == wd,
              onClick = { onUpdatePrefs { it.copy(weekStartDay = wd) } },
              label = { Text(wd.label) },
            )
          }
        }

        Text("Часовой пояс", style = MaterialTheme.typography.labelLarge)
        val commonZones =
          listOf(
            TimeZone.getDefault().id,
            "Europe/Moscow",
            "Europe/London",
            "America/New_York",
            "Asia/Tokyo",
          ).distinct()
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          commonZones.forEach { tz ->
            FilterChip(
              selected = prefs.timezoneId == tz,
              onClick = { onUpdatePrefs { it.copy(timezoneId = tz) } },
              label = { Text(tz) },
            )
          }
        }
      }
    }

    // 3. Notifications & Quiet Mode
    item {
      SettingsCard(title = "Напоминания и режим тишины", icon = Icons.Rounded.NotificationsActive) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                "Уведомления запрещены в системе Android. Включите разрешение, чтобы получать напоминания.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
              ) { Text("Разрешить") }
            }
          }
        } else {
          Text(
            "Системные уведомления Android активны (AlarmManager + NotificationChannel).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        SettingsSwitchRow(
          label = "Включить напоминания",
          checked = prefs.notificationsEnabled,
          onCheckedChange = { v -> onUpdatePrefs { it.copy(notificationsEnabled = v) } },
        )

        SettingsSwitchRow(
          label = "Режим тишины (${prefs.quietHoursStart}:00 – ${prefs.quietHoursEnd}:00)",
          checked = prefs.quietModeEnabled,
          onCheckedChange = { v -> onUpdatePrefs { it.copy(quietModeEnabled = v) } },
        )

        Text("Отключить уведомления на время", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = false,
            onClick = {
              onUpdatePrefs { it.copy(quietUntilMillis = System.currentTimeMillis() + 3_600_000L) }
            },
            label = { Text("На 1 час") },
          )
          FilterChip(
            selected = false,
            onClick = {
              onUpdatePrefs { it.copy(quietUntilMillis = System.currentTimeMillis() + 3 * 3_600_000L) }
            },
            label = { Text("На 3 часа") },
          )
          if (prefs.quietUntilMillis != null && prefs.quietUntilMillis > System.currentTimeMillis()) {
            FilterChip(
              selected = true,
              onClick = { onUpdatePrefs { it.copy(quietUntilMillis = null) } },
              label = { Text("Возобновить сейчас") },
            )
          }
        }

        Text("Звук уведомлений", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          NotificationSoundOption.entries.forEach { sound ->
            FilterChip(
              selected = prefs.notificationSound == sound,
              onClick = { onUpdatePrefs { it.copy(notificationSound = sound) } },
              label = { Text(sound.label) },
            )
          }
        }
      }
    }

    // 4. Backup, Sync Readiness & Demo Mode
    item {
      SettingsCard(title = "Данные, резервные копии и синхронизация", icon = Icons.Rounded.Backup) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.CloudQueue, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(syncState.providerName, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              "Архитектура репозитория готова к подключению облачной синхронизации (SyncEngine). Сейчас все изменения надёжно сохраняются локально в SQLite и DataStore.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onRequestCloudSync) {
              Text("Проверить статус облачной синхронизации")
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { exportLauncher.launch("taskflow_backup_${System.currentTimeMillis()}.json") },
            modifier = Modifier.weight(1f).testTag("export_json_btn"),
          ) { Text("Экспорт JSON") }

          OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            modifier = Modifier.weight(1f).testTag("import_json_btn"),
          ) { Text("Импорт JSON") }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.Science, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
              Column {
                Text("Демонстрационный режим", style = MaterialTheme.typography.titleSmall)
                Text(
                  "Добавляет примеры задач, проекта и графиков для ознакомления. Можно выключить в любой момент.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = prefs.demoModeActive,
              onCheckedChange = onToggleDemoMode,
              modifier = Modifier.testTag("demo_mode_switch"),
            )
          }
        }
      }
    }

    // 5. Reset Defaults
    item {
      Surface(
        shape = RoundedCornerShape(style.mediumCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Сбросить настройки", style = MaterialTheme.typography.titleSmall)
            Text(
              "Вернуть тему, шрифты, плотность и параметры по умолчанию (задачи сохранятся).",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = { showResetConfirm = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("reset_settings_btn"),
          ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Сбросить")
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(72.dp)) }
  }

  if (showResetConfirm) {
    AlertDialog(
      onDismissRequest = { showResetConfirm = false },
      icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null) },
      title = { Text("Восстановить настройки по умолчанию?") },
      text = {
        Text("Все параметры оформления, уведомлений и отображения вернутся к исходным значениям. Ваши задачи и проекты не будут удалены.")
      },
      confirmButton = {
        Button(
          onClick = {
            onResetDefaults()
            showResetConfirm = false
          }
        ) { Text("Подтвердить") }
      },
      dismissButton = {
        TextButton(onClick = { showResetConfirm = false }) { Text("Отмена") }
      },
    )
  }

  if (showHomeCustomize) {
    HomeCustomizeDialog(
      prefs = prefs,
      onUpdatePrefs = onUpdatePrefs,
      onDismiss = { showHomeCustomize = false },
    )
  }

  backupPreview?.let { preview ->
    AlertDialog(
      onDismissRequest = onDismissBackupPreview,
      icon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
      title = { Text("Восстановление резервной копии") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Файл проверен и готов к импорту:",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            "• Задач: ${preview.tasksCount}\n• Списков: ${preview.listsCount}\n• Проектов: ${preview.projectsCount}\n• Тегов: ${preview.tagsCount}\n• Умных списков: ${preview.smartListsCount}",
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            "Внимание: текущие локальные данные будут полностью заменены содержимым этого файла!",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
          Text(
            "Дата создания копии: ${
              DateTimeUtils.formatTimestamp(
                preview.exportedAtMillis,
                prefs.dateFormat,
                prefs.timeFormat,
                prefs.timezoneId,
              )
            }",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = onConfirmRestoreBackup,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("Заменить и восстановить") }
      },
      dismissButton = {
        TextButton(onClick = onDismissBackupPreview) { Text("Отмена") }
      },
    )
  }
}

@Composable
private fun SettingsCard(
  title: String,
  icon: ImageVector,
  content: @Composable () -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  Surface(
    shape = RoundedCornerShape(style.mediumCorner),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium)
      }
      content()
    }
  }
}

@Composable
private fun SettingsSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
