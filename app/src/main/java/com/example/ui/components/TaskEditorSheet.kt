package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SubdirectoryArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ProjectEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskListEntity
import com.example.data.repository.AttachmentDraft
import com.example.data.repository.SubtaskDraft
import com.example.data.repository.TaskSaveRequest
import com.example.model.AppPreferences
import com.example.model.RecurrenceType
import com.example.model.TaskPriority
import com.example.model.TaskWithDetails
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AccentPaletteSwatches
import com.example.util.DateTimeUtils
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
  initialTask: TaskWithDetails?,
  initialDueEpochDay: Long?,
  initialListId: Long?,
  initialProjectId: Long?,
  prefs: AppPreferences,
  lists: List<TaskListEntity>,
  projects: List<ProjectEntity>,
  tags: List<TagEntity>,
  onCreateTag: (String, Long) -> Unit,
  onResolveFileName: (android.net.Uri) -> String,
  onSave: (TaskSaveRequest) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var title by remember { mutableStateOf(initialTask?.task?.title ?: "") }
  var description by remember { mutableStateOf(initialTask?.task?.description ?: "") }
  var notes by remember { mutableStateOf(initialTask?.task?.notes ?: "") }
  var dueDateEpochDay by remember {
    mutableStateOf(initialTask?.task?.dueDateEpochDay ?: initialDueEpochDay)
  }
  var dueTimeMinutes by remember { mutableStateOf(initialTask?.task?.dueTimeMinutes) }
  var priority by remember { mutableStateOf(initialTask?.task?.priority ?: TaskPriority.NORMAL) }
  var selectedListId by remember {
    mutableStateOf(initialTask?.task?.listId ?: initialListId)
  }
  var selectedProjectId by remember {
    mutableStateOf(initialTask?.task?.projectId ?: initialProjectId)
  }
  var isPinned by remember { mutableStateOf(initialTask?.task?.isPinned ?: false) }
  var isFavorite by remember { mutableStateOf(initialTask?.task?.isFavorite ?: false) }
  var recurrenceType by remember {
    mutableStateOf(initialTask?.task?.recurrenceType ?: RecurrenceType.NONE)
  }
  var recurrenceIntervalDays by remember {
    mutableIntStateOf(initialTask?.task?.recurrenceIntervalDays ?: 3)
  }

  val selectedTagIds = remember {
    mutableStateListOf<Long>().apply {
      initialTask?.tags?.forEach { add(it.id) }
    }
  }

  val reminderOffsets = remember {
    mutableStateListOf<Int>().apply {
      initialTask?.reminders?.forEach { add(it.offsetMinutesBefore) }
    }
  }

  val subtasks = remember {
    mutableStateListOf<SubtaskDraft>().apply {
      val source = initialTask?.subtasks.orEmpty()
      val realIdToTemp = source.associate { it.id to UUID.randomUUID().toString() }
      source.forEach { sub ->
        add(
          SubtaskDraft(
            tempId = realIdToTemp[sub.id] ?: UUID.randomUUID().toString(),
            existingId = sub.id,
            parentTempId = sub.parentSubtaskId?.let { realIdToTemp[it] },
            title = sub.title,
            isCompleted = sub.isCompleted,
          )
        )
      }
    }
  }

  val attachments = remember {
    mutableStateListOf<AttachmentDraft>().apply {
      initialTask?.attachments?.forEach {
        add(AttachmentDraft(it.displayName, it.uriString, it.mimeType))
      }
    }
  }

  var newSubtaskTitle by remember { mutableStateOf("") }
  var addingChildForTempId by remember { mutableStateOf<String?>(null) }
  var newChildTitle by remember { mutableStateOf("") }
  var showNewTagDialog by remember { mutableStateOf(false) }
  var showDatePicker by remember { mutableStateOf(false) }
  var showTimePicker by remember { mutableStateOf(false) }
  var showHistoryDialog by remember { mutableStateOf(false) }
  var hasNotifPermission by remember {
    mutableStateOf(ReminderScheduler.hasNotificationPermission(context))
  }

  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted
    }

  val filePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        try {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        } catch (_: SecurityException) {
        }
        val name = onResolveFileName(uri)
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        attachments.add(AttachmentDraft(name, uri.toString(), mime))
      }
    }

  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    dragHandle = null,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = if (initialTask == null) "Новая задача" else "Редактирование",
          style = MaterialTheme.typography.headlineSmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (initialTask != null) {
            IconButton(
              onClick = { showHistoryDialog = true },
              modifier = Modifier.testTag("editor_history_btn"),
            ) {
              Icon(Icons.Outlined.History, contentDescription = "История изменений")
            }
          }
          IconButton(
            onClick = { isPinned = !isPinned },
            modifier = Modifier.testTag("editor_pin_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PushPin,
              contentDescription = "Закрепить",
              tint =
                if (isPinned) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = { isFavorite = !isFavorite },
            modifier = Modifier.testTag("editor_favorite_btn"),
          ) {
            Icon(
              imageVector =
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = "Избранное",
              tint = if (isFavorite) Color(0xFFE11D48) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("editor_close_btn")) {
            Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
          }
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Название задачи *") },
        placeholder = { Text("Например: Подготовить отчёт за месяц") },
        singleLine = false,
        maxLines = 3,
        modifier = Modifier.fillMaxWidth().testTag("editor_title_input"),
      )

      OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        label = { Text("Описание") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("editor_description_input"),
      )

      // Priority
      SectionLabel("Приоритет")
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TaskPriority.entries.forEach { p ->
          val selected = priority == p
          FilterChip(
            selected = selected,
            onClick = { priority = p },
            label = { Text(p.label) },
            leadingIcon = {
              Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(p.uiColor())
              )
            },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = p.uiColor().copy(alpha = 0.16f),
                selectedLabelColor = p.uiColor(),
              ),
            modifier = Modifier.testTag("priority_chip_${p.name}"),
          )
        }
      }

      // Schedule: Date & Time
      SectionLabel("Дата и время")
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = dueDateEpochDay == today,
          onClick = { dueDateEpochDay = today },
          label = { Text("Сегодня") },
        )
        FilterChip(
          selected = dueDateEpochDay == today + 1,
          onClick = { dueDateEpochDay = today + 1 },
          label = { Text("Завтра") },
        )
        FilterChip(
          selected = dueDateEpochDay == today + 7,
          onClick = { dueDateEpochDay = today + 7 },
          label = { Text("Через неделю") },
        )
        FilterChip(
          selected = dueDateEpochDay == null,
          onClick = {
            dueDateEpochDay = null
            dueTimeMinutes = null
          },
          label = { Text("Без срока") },
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = { showDatePicker = true },
          modifier = Modifier.weight(1f).testTag("editor_date_btn"),
        ) {
          Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            dueDateEpochDay?.let {
              DateTimeUtils.formatEpochDay(it, prefs.dateFormat, prefs.timezoneId, false)
            } ?: "Выбрать дату"
          )
        }
        OutlinedButton(
          onClick = {
            if (dueDateEpochDay == null) dueDateEpochDay = today
            showTimePicker = true
          },
          modifier = Modifier.weight(1f).testTag("editor_time_btn"),
        ) {
          Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            dueTimeMinutes?.let { DateTimeUtils.formatTimeMinutes(it, prefs.timeFormat) }
              ?: "Время"
          )
        }
        if (dueTimeMinutes != null) {
          IconButton(onClick = { dueTimeMinutes = null }) {
            Icon(Icons.Rounded.Close, contentDescription = "Сбросить время")
          }
        }
      }

      // Recurrence
      SectionLabel("Повторение")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        RecurrenceType.entries.forEach { rec ->
          FilterChip(
            selected = recurrenceType == rec,
            onClick = { recurrenceType = rec },
            label = { Text(rec.label) },
            leadingIcon =
              if (rec != RecurrenceType.NONE) {
                { Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) }
              } else null,
          )
        }
      }
      if (recurrenceType == RecurrenceType.CUSTOM) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("Повторять каждые:", style = MaterialTheme.typography.bodyMedium)
          OutlinedButton(
            onClick = { if (recurrenceIntervalDays > 1) recurrenceIntervalDays-- },
          ) { Text("-") }
          Text(
            text = "$recurrenceIntervalDays дн.",
            style = MaterialTheme.typography.titleMedium,
          )
          OutlinedButton(
            onClick = { recurrenceIntervalDays++ },
          ) { Text("+") }
        }
      }

      // Reminders
      SectionLabel("Напоминания")
      if (dueDateEpochDay == null) {
        Text(
          "Выберите дату выполнения, чтобы настроить напоминания.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                "Разрешение на уведомления отключено — напоминания не будут показаны.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
              ) { Text("Разрешить") }
            }
          }
        }
        val offsetPresets =
          listOf(0 to "Вовремя", 10 to "За 10 мин", 15 to "За 15 мин", 30 to "За 30 мин", 60 to "За 1 час", 1440 to "За 1 день")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          offsetPresets.forEach { (mins, label) ->
            val active = mins in reminderOffsets
            FilterChip(
              selected = active,
              onClick = {
                if (active) reminderOffsets.remove(mins) else reminderOffsets.add(mins)
              },
              label = { Text(label) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.NotificationsActive,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
            )
          }
        }
      }

      // List / Category & Project
      SectionLabel("Список и проект")
      Text("Список / категория", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = selectedListId == null,
          onClick = { selectedListId = null },
          label = { Text("Без списка") },
        )
        lists.filter { !it.isHidden }.forEach { list ->
          FilterChip(
            selected = selectedListId == list.id,
            onClick = { selectedListId = list.id },
            label = { Text(list.name) },
            leadingIcon = {
              Icon(
                IconCatalog.iconForKey(list.iconKey),
                contentDescription = null,
                tint = Color(list.colorHex),
                modifier = Modifier.size(16.dp),
              )
            },
          )
        }
      }

      if (projects.isNotEmpty()) {
        Text("Проект", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedProjectId == null,
            onClick = { selectedProjectId = null },
            label = { Text("Без проекта") },
          )
          projects.filter { !it.isArchived }.forEach { project ->
            FilterChip(
              selected = selectedProjectId == project.id,
              onClick = { selectedProjectId = project.id },
              label = { Text(project.name) },
            )
          }
        }
      }

      // Tags
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        SectionLabel("Теги")
        TextButton(onClick = { showNewTagDialog = true }) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Новый тег")
        }
      }
      if (tags.isEmpty()) {
        Text(
          "Тегов пока нет. Создайте первый тег.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          tags.forEach { tag ->
            val selected = tag.id in selectedTagIds
            FilterChip(
              selected = selected,
              onClick = {
                if (selected) selectedTagIds.remove(tag.id) else selectedTagIds.add(tag.id)
              },
              label = { Text("#${tag.name}") },
            )
          }
        }
      }

      // Multi-level Subtasks / Checklists
      SectionLabel("Чек-лист и подзадачи")
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = newSubtaskTitle,
          onValueChange = { newSubtaskTitle = it },
          placeholder = { Text("Добавить шаг или подзадачу...") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("editor_subtask_input"),
        )
        Button(
          onClick = {
            if (newSubtaskTitle.isNotBlank()) {
              subtasks.add(
                SubtaskDraft(
                  tempId = UUID.randomUUID().toString(),
                  title = newSubtaskTitle.trim(),
                )
              )
              newSubtaskTitle = ""
            }
          },
          modifier = Modifier.testTag("editor_add_subtask_btn"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = "Добавить подзадачу")
        }
      }

      val topLevelSubs = subtasks.filter { it.parentTempId == null }
      topLevelSubs.forEach { parent ->
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = parent.isCompleted,
              onCheckedChange = { checked ->
                val idx = subtasks.indexOfFirst { it.tempId == parent.tempId }
                if (idx >= 0) subtasks[idx] = subtasks[idx].copy(isCompleted = checked)
              },
            )
            Text(
              text = parent.title,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                addingChildForTempId =
                  if (addingChildForTempId == parent.tempId) null else parent.tempId
              },
            ) {
              Icon(
                Icons.Rounded.SubdirectoryArrowRight,
                contentDescription = "Добавить вложенный пункт",
                modifier = Modifier.size(18.dp),
              )
            }
            IconButton(
              onClick = {
                subtasks.removeAll { it.tempId == parent.tempId || it.parentTempId == parent.tempId }
              },
            ) {
              Icon(
                Icons.Rounded.DeleteOutline,
                contentDescription = "Удалить подзадачу",
                modifier = Modifier.size(18.dp),
              )
            }
          }

          // Nested level-2 subtasks
          subtasks
            .filter { it.parentTempId == parent.tempId }
            .forEach { child ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = child.isCompleted,
                  onCheckedChange = { checked ->
                    val idx = subtasks.indexOfFirst { it.tempId == child.tempId }
                    if (idx >= 0) subtasks[idx] = subtasks[idx].copy(isCompleted = checked)
                  },
                )
                Text(
                  text = child.title,
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.weight(1f),
                )
                IconButton(
                  onClick = { subtasks.removeAll { it.tempId == child.tempId } },
                ) {
                  Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Удалить пункт",
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }

          if (addingChildForTempId == parent.tempId) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 36.dp, bottom = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = newChildTitle,
                onValueChange = { newChildTitle = it },
                placeholder = { Text("Вложенный шаг...") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = {
                  if (newChildTitle.isNotBlank()) {
                    subtasks.add(
                      SubtaskDraft(
                        tempId = UUID.randomUUID().toString(),
                        parentTempId = parent.tempId,
                        title = newChildTitle.trim(),
                      )
                    )
                    newChildTitle = ""
                    addingChildForTempId = null
                  }
                }
              ) { Text("Ок") }
            }
          }
        }
      }

      // Notes & File Attachments
      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text("Дополнительные заметки") },
        minLines = 2,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth().testTag("editor_notes_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        SectionLabel("Файлы и вложения")
        TextButton(onClick = { filePickerLauncher.launch(arrayOf("*/*")) }) {
          Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Прикрепить файл")
        }
      }
      attachments.forEach { att ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
              Text(att.displayName, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = { attachments.remove(att) }) {
              Icon(Icons.Rounded.Close, contentDescription = "Убрать вложение", modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("Отмена")
        }
        Button(
          onClick = {
            onSave(
              TaskSaveRequest(
                existingId = initialTask?.task?.id,
                title = title,
                description = description,
                notes = notes,
                dueDateEpochDay = dueDateEpochDay,
                dueTimeMinutes = dueTimeMinutes,
                priority = priority,
                listId = selectedListId,
                projectId = selectedProjectId,
                isPinned = isPinned,
                isFavorite = isFavorite,
                recurrenceType = recurrenceType,
                recurrenceIntervalDays = recurrenceIntervalDays,
                tagIds = selectedTagIds.toSet(),
                reminderOffsetsMinutes = reminderOffsets.toList(),
                subtasks = subtasks.toList(),
                attachments = attachments.toList(),
              )
            )
          },
          enabled = title.isNotBlank(),
          modifier = Modifier.weight(1f).testTag("editor_save_btn"),
        ) {
          Text(if (initialTask == null) "Создать" else "Сохранить")
        }
      }
      Spacer(modifier = Modifier.height(8.dp))
    }
  }

  if (showDatePicker) {
    val initialMillis =
      (dueDateEpochDay ?: today) * 86_400_000L
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
              dueDateEpochDay = millis / 86_400_000L
            }
            showDatePicker = false
          }
        ) { Text("Выбрать") }
      },
      dismissButton = {
        TextButton(onClick = { showDatePicker = false }) { Text("Отмена") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showTimePicker) {
    val startHour = (dueTimeMinutes ?: (9 * 60)) / 60
    val startMin = (dueTimeMinutes ?: 0) % 60
    val timePickerState =
      rememberTimePickerState(
        initialHour = startHour,
        initialMinute = startMin,
        is24Hour = prefs.timeFormat.is24Hour,
      )
    AlertDialog(
      onDismissRequest = { showTimePicker = false },
      title = { Text("Время выполнения") },
      text = { TimePicker(state = timePickerState) },
      confirmButton = {
        TextButton(
          onClick = {
            dueTimeMinutes = timePickerState.hour * 60 + timePickerState.minute
            showTimePicker = false
          }
        ) { Text("Ок") }
      },
      dismissButton = {
        TextButton(onClick = { showTimePicker = false }) { Text("Отмена") }
      },
    )
  }

  if (showNewTagDialog) {
    var tagName by remember { mutableStateOf("") }
    var tagColor by remember { mutableStateOf(AccentPaletteSwatches.first()) }
    AlertDialog(
      onDismissRequest = { showNewTagDialog = false },
      title = { Text("Новый тег") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = tagName,
            onValueChange = { tagName = it },
            label = { Text("Название тега") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AccentPaletteSwatches.forEach { hex ->
              Box(
                modifier =
                  Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(Color(hex))
                    .border(
                      width = if (tagColor == hex) 3.dp else 0.dp,
                      color = MaterialTheme.colorScheme.onSurface,
                      shape = CircleShape,
                    )
                    .clickable { tagColor = hex }
              )
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (tagName.isNotBlank()) {
              onCreateTag(tagName.trim(), tagColor)
              showNewTagDialog = false
            }
          }
        ) { Text("Создать") }
      },
      dismissButton = {
        TextButton(onClick = { showNewTagDialog = false }) { Text("Отмена") }
      },
    )
  }

  if (showHistoryDialog && initialTask != null) {
    TaskHistoryDialog(
      taskTitle = initialTask.task.title,
      history = initialTask.history,
      prefs = prefs,
      onDismiss = { showHistoryDialog = false },
    )
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}
