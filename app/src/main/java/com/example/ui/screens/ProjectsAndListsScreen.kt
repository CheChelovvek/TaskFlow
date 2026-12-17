package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ProjectEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskListEntity
import com.example.model.AppPreferences
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.IconCatalog
import com.example.ui.components.TaskCard
import com.example.ui.theme.AccentPaletteSwatches
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

@Composable
fun ProjectsScreen(
  prefs: AppPreferences,
  projects: List<ProjectEntity>,
  allTasks: List<TaskWithDetails>,
  activeProjectId: Long?,
  selectedTaskIds: Set<Long>,
  onOpenProject: (Long?) -> Unit,
  onOpenNewTaskForProject: (Long) -> Unit,
  onSaveProject: (Long?, String, String, Long, Long?, Boolean) -> Unit,
  onDuplicateProject: (Long) -> Unit,
  onDeleteProject: (Long) -> Unit,
  onEditTask: (TaskWithDetails) -> Unit,
  onToggleComplete: (Long) -> Unit,
  onToggleSelect: (Long) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onDuplicateTask: (Long) -> Unit,
  onReschedule: (Long, Long?) -> Unit,
  onArchiveTask: (Long, Boolean) -> Unit,
  onDeleteTask: (Long) -> Unit,
  onShowHistory: (TaskWithDetails) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  var editingProject by remember { mutableStateOf<ProjectEntity?>(null) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var confirmDeleteProject by remember { mutableStateOf<ProjectEntity?>(null) }

  if (activeProjectId != null) {
    BackHandler { onOpenProject(null) }
    val project = projects.firstOrNull { it.id == activeProjectId }
    if (project == null) {
      onOpenProject(null)
      return
    }
    val projectTasks = remember(allTasks, activeProjectId) {
      allTasks.filter { !it.task.isDeleted && !it.task.isArchived && it.task.projectId == activeProjectId }
    }
    val done = projectTasks.count { it.task.isCompleted }
    val total = projectTasks.size
    val progress = if (total == 0) 0f else done.toFloat() / total.toFloat()

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
    ) {
      item(key = "proj_detail_header") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              IconButton(onClick = { onOpenProject(null) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад к проектам")
              }
              Text(project.name, style = MaterialTheme.typography.headlineSmall)
            }
            FilledTonalButton(onClick = { onOpenNewTaskForProject(project.id) }) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Text("Задача")
            }
          }
          if (project.description.isNotBlank()) {
            Text(
              text = project.description,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            shape = RoundedCornerShape(style.mediumCorner),
            color = Color(project.colorHex).copy(alpha = 0.1f),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("Прогресс проекта", style = MaterialTheme.typography.labelLarge)
                Text("$done / $total (${(progress * 100).toInt()}%)", style = MaterialTheme.typography.labelLarge)
              }
              LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = Color(project.colorHex),
              )
            }
          }
        }
      }

      if (projectTasks.isEmpty()) {
        item(key = "proj_tasks_empty") {
          EmptyStateView(
            title = "В проекте пока нет задач",
            subtitle = "Добавьте первую задачу для отслеживания прогресса.",
            icon = Icons.Rounded.Folder,
            actionLabel = "Добавить задачу",
            onAction = { onOpenNewTaskForProject(project.id) },
          )
        }
      } else {
        items(projectTasks, key = { "pt_${it.task.id}" }) { item ->
          TaskCard(
            item = item,
            prefs = prefs,
            selectionMode = selectedTaskIds.isNotEmpty(),
            isSelected = item.task.id in selectedTaskIds,
            onToggleComplete = { onToggleComplete(item.task.id) },
            onClick = { onEditTask(item) },
            onLongClick = { onToggleSelect(item.task.id) },
            onToggleSelect = { onToggleSelect(item.task.id) },
            onTogglePin = { onTogglePin(item.task.id) },
            onToggleFavorite = { onToggleFavorite(item.task.id) },
            onDuplicate = { onDuplicateTask(item.task.id) },
            onRescheduleToday = { onReschedule(item.task.id, today) },
            onRescheduleTomorrow = { onReschedule(item.task.id, today + 1) },
            onArchive = { onArchiveTask(item.task.id, !item.task.isArchived) },
            onDelete = { onDeleteTask(item.task.id) },
            onShowHistory = { onShowHistory(item) },
          )
        }
      }
      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
    return
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item(key = "proj_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Проекты", style = MaterialTheme.typography.headlineMedium)
        Button(
          onClick = { showCreateDialog = true },
          modifier = Modifier.testTag("create_project_btn"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Text("Проект")
        }
      }
    }

    if (projects.isEmpty()) {
      item(key = "proj_empty") {
        EmptyStateView(
          title = "Проектов пока нет",
          subtitle = "Объединяйте задачи в проекты со сроками, цветами и общим прогрессом.",
          icon = Icons.Rounded.Folder,
          actionLabel = "Создать проект",
          onAction = { showCreateDialog = true },
        )
      }
    } else {
      items(projects, key = { "proj_${it.id}" }) { project ->
        val tasksForProj = allTasks.filter { !it.task.isDeleted && it.task.projectId == project.id }
        val done = tasksForProj.count { it.task.isCompleted }
        val total = tasksForProj.size
        val progress = if (total == 0) 0f else done.toFloat() / total.toFloat()
        var menuOpen by remember { mutableStateOf(false) }

        Surface(
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(style.mediumCorner)).clickable {
            onOpenProject(project.id)
          },
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(style.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
              ) {
                Box(
                  modifier =
                    Modifier.size(14.dp).clip(CircleShape).background(Color(project.colorHex))
                )
                Text(project.name, style = MaterialTheme.typography.titleMedium)
                if (project.isPinned) {
                  Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = "Закреплён",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                  )
                }
              }
              Box {
                IconButton(onClick = { menuOpen = true }) {
                  Icon(Icons.Rounded.MoreVert, contentDescription = "Меню проекта")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                  DropdownMenuItem(
                    text = { Text("Редактировать") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = {
                      menuOpen = false
                      editingProject = project
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Дублировать проект") },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = {
                      menuOpen = false
                      onDuplicateProject(project.id)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Удалить", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                      Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      menuOpen = false
                      confirmDeleteProject = project
                    },
                  )
                }
              }
            }

            if (project.description.isNotBlank()) {
              Text(
                text = project.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.weight(1f).height(6.dp).clip(CircleShape),
                color = Color(project.colorHex),
              )
              Text(
                text = "$done/$total",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              project.deadlineEpochDay?.let { dl ->
                Text(
                  text = DateTimeUtils.formatEpochDay(dl, prefs.dateFormat, prefs.timezoneId),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }

  if (showCreateDialog || editingProject != null) {
    ProjectEditDialog(
      initial = editingProject,
      prefs = prefs,
      onSave = { name, desc, color, deadline, pinned ->
        onSaveProject(editingProject?.id, name, desc, color, deadline, pinned)
        showCreateDialog = false
        editingProject = null
      },
      onDismiss = {
        showCreateDialog = false
        editingProject = null
      },
    )
  }

  confirmDeleteProject?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmDeleteProject = null },
      title = { Text("Удалить проект?") },
      text = {
        Text("Проект «${target.name}» будет удалён. Задачи из него останутся в ваших списках.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteProject(target.id)
            confirmDeleteProject = null
          }
        ) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        TextButton(onClick = { confirmDeleteProject = null }) { Text("Отмена") }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProjectEditDialog(
  initial: ProjectEntity?,
  prefs: AppPreferences,
  onSave: (String, String, Long, Long?, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var desc by remember { mutableStateOf(initial?.description ?: "") }
  var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: AccentPaletteSwatches[0]) }
  var deadline by remember { mutableStateOf(initial?.deadlineEpochDay) }
  var pinned by remember { mutableStateOf(initial?.isPinned ?: false) }
  var showDatePicker by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Новый проект" else "Редактировать проект") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Название *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = desc,
          onValueChange = { desc = it },
          label = { Text("Описание") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          OutlinedButton(onClick = { showDatePicker = true }) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              deadline?.let { DateTimeUtils.formatEpochDay(it, prefs.dateFormat, prefs.timezoneId, false) }
                ?: "Срок проекта"
            )
          }
          if (deadline != null) {
            IconButton(onClick = { deadline = null }) {
              Icon(Icons.Rounded.Close, contentDescription = "Убрать срок")
            }
          }
        }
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
                    width = if (colorHex == hex) 3.dp else 0.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                  )
                  .clickable { colorHex = hex }
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Закрепить проект")
          Switch(checked = pinned, onCheckedChange = { pinned = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, desc, colorHex, deadline, pinned) },
        enabled = name.isNotBlank(),
      ) { Text("Сохранить") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Отмена") }
    },
  )

  if (showDatePicker) {
    val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
    val state = rememberDatePickerState(initialSelectedDateMillis = (deadline ?: today) * 86_400_000L)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            state.selectedDateMillis?.let { deadline = it / 86_400_000L }
            showDatePicker = false
          }
        ) { Text("Выбрать") }
      },
      dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } },
    ) { DatePicker(state = state) }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListsScreen(
  prefs: AppPreferences,
  lists: List<TaskListEntity>,
  tags: List<TagEntity>,
  allTasks: List<TaskWithDetails>,
  activeListId: Long?,
  selectedTaskIds: Set<Long>,
  onOpenList: (Long?) -> Unit,
  onOpenNewTaskForList: (Long) -> Unit,
  onSaveList: (Long?, String, String, Long, Boolean, Boolean, Boolean) -> Unit,
  onMoveListOrder: (Long, Int) -> Unit,
  onDuplicateList: (Long) -> Unit,
  onDeleteList: (Long) -> Unit,
  onCreateTag: (String, Long) -> Unit,
  onDeleteTag: (Long) -> Unit,
  onEditTask: (TaskWithDetails) -> Unit,
  onToggleComplete: (Long) -> Unit,
  onToggleSelect: (Long) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onDuplicateTask: (Long) -> Unit,
  onReschedule: (Long, Long?) -> Unit,
  onArchiveTask: (Long, Boolean) -> Unit,
  onDeleteTask: (Long) -> Unit,
  onShowHistory: (TaskWithDetails) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  var editingList by remember { mutableStateOf<TaskListEntity?>(null) }
  var showCreateList by remember { mutableStateOf(false) }
  var confirmDeleteList by remember { mutableStateOf<TaskListEntity?>(null) }
  var showHiddenLists by remember { mutableStateOf(false) }
  var newTagName by remember { mutableStateOf("") }

  if (activeListId != null) {
    BackHandler { onOpenList(null) }
    val list = lists.firstOrNull { it.id == activeListId }
    if (list == null) {
      onOpenList(null)
      return
    }
    val listTasks = remember(allTasks, activeListId) {
      allTasks.filter { !it.task.isDeleted && !it.task.isArchived && it.task.listId == activeListId }
    }
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
    ) {
      item(key = "list_detail_header") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IconButton(onClick = { onOpenList(null) }) {
              Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад к спискам")
            }
            Icon(
              IconCatalog.iconForKey(list.iconKey),
              contentDescription = null,
              tint = Color(list.colorHex),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(list.name, style = MaterialTheme.typography.headlineSmall)
          }
          FilledTonalButton(onClick = { onOpenNewTaskForList(list.id) }) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Задача")
          }
        }
      }
      if (listTasks.isEmpty()) {
        item {
          EmptyStateView(
            title = "Список «${list.name}» пуст",
            subtitle = "Добавьте первую задачу в эту категорию.",
            icon = IconCatalog.iconForKey(list.iconKey),
            actionLabel = "Добавить задачу",
            onAction = { onOpenNewTaskForList(list.id) },
          )
        }
      } else {
        items(listTasks, key = { "lt_${it.task.id}" }) { item ->
          TaskCard(
            item = item,
            prefs = prefs,
            selectionMode = selectedTaskIds.isNotEmpty(),
            isSelected = item.task.id in selectedTaskIds,
            onToggleComplete = { onToggleComplete(item.task.id) },
            onClick = { onEditTask(item) },
            onLongClick = { onToggleSelect(item.task.id) },
            onToggleSelect = { onToggleSelect(item.task.id) },
            onTogglePin = { onTogglePin(item.task.id) },
            onToggleFavorite = { onToggleFavorite(item.task.id) },
            onDuplicate = { onDuplicateTask(item.task.id) },
            onRescheduleToday = { onReschedule(item.task.id, today) },
            onRescheduleTomorrow = { onReschedule(item.task.id, today + 1) },
            onArchive = { onArchiveTask(item.task.id, !item.task.isArchived) },
            onDelete = { onDeleteTask(item.task.id) },
            onShowHistory = { onShowHistory(item) },
          )
        }
      }
      item { Spacer(modifier = Modifier.height(72.dp)) }
    }
    return
  }

  val displayedLists = remember(lists, showHiddenLists) {
    lists.filter { showHiddenLists || !it.isHidden }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item(key = "lists_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Списки и категории", style = MaterialTheme.typography.headlineMedium)
        Button(
          onClick = { showCreateList = true },
          modifier = Modifier.testTag("create_list_btn"),
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Text("Список")
        }
      }
    }

    if (lists.any { it.isHidden }) {
      item(key = "hidden_toggle") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Показывать скрытые списки", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = showHiddenLists, onCheckedChange = { showHiddenLists = it })
        }
      }
    }

    if (displayedLists.isEmpty()) {
      item {
        EmptyStateView(
          title = "Списков нет",
          subtitle = "Создавайте категории для работы, дома, финансов и личных целей.",
          icon = Icons.Rounded.ListAlt,
          actionLabel = "Создать список",
          onAction = { showCreateList = true },
        )
      }
    } else {
      items(displayedLists, key = { "list_${it.id}" }) { list ->
        val openCount =
          allTasks.count { !it.task.isDeleted && !it.task.isArchived && !it.task.isCompleted && it.task.listId == list.id }
        var menuOpen by remember { mutableStateOf(false) }

        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .alpha(if (list.isHidden) 0.55f else 1f)
              .clip(RoundedCornerShape(style.mediumCorner))
              .clickable { onOpenList(list.id) },
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.weight(1f),
            ) {
              Box(
                modifier =
                  Modifier.size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(list.colorHex).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  IconCatalog.iconForKey(list.iconKey),
                  contentDescription = null,
                  tint = Color(list.colorHex),
                )
              }
              Column {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(list.name, style = MaterialTheme.typography.titleMedium)
                  if (list.isPinned) {
                    Icon(
                      Icons.Rounded.PushPin,
                      contentDescription = "Закреплён",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                  if (list.isHidden) {
                    Icon(
                      Icons.Rounded.VisibilityOff,
                      contentDescription = "Скрыт",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                  if (!list.notificationsEnabled) {
                    Icon(
                      Icons.Rounded.NotificationsOff,
                      contentDescription = "Уведомления выключены",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(14.dp),
                    )
                  }
                }
                Text(
                  text = "Активных задач: $openCount",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = { onMoveListOrder(list.id, -1) }) {
                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Выше", modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { onMoveListOrder(list.id, 1) }) {
                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Ниже", modifier = Modifier.size(18.dp))
              }
              Box {
                IconButton(onClick = { menuOpen = true }) {
                  Icon(Icons.Rounded.MoreVert, contentDescription = "Действия со списком")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                  DropdownMenuItem(
                    text = { Text("Настроить") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = {
                      menuOpen = false
                      editingList = list
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Дублировать список") },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = {
                      menuOpen = false
                      onDuplicateList(list.id)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(if (list.isHidden) "Показать" else "Скрыть") },
                    onClick = {
                      menuOpen = false
                      onSaveList(
                        list.id,
                        list.name,
                        list.iconKey,
                        list.colorHex,
                        list.isPinned,
                        !list.isHidden,
                        list.notificationsEnabled,
                      )
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Удалить", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                      Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      menuOpen = false
                      confirmDeleteList = list
                    },
                  )
                }
              }
            }
          }
        }
      }
    }

    // Tags Management Section
    item(key = "tags_section") {
      Surface(
        shape = RoundedCornerShape(style.mediumCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.padding(top = 8.dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text("Теги", style = MaterialTheme.typography.titleMedium)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = newTagName,
              onValueChange = { newTagName = it },
              placeholder = { Text("Новый тег...") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = {
                if (newTagName.isNotBlank()) {
                  val color = AccentPaletteSwatches[tags.size % AccentPaletteSwatches.size]
                  onCreateTag(newTagName.trim(), color)
                  newTagName = ""
                }
              }
            ) { Text("Добавить") }
          }
          if (tags.isNotEmpty()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              tags.forEach { tag ->
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = Color(tag.colorHex).copy(alpha = 0.14f),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      "#${tag.name}",
                      style = MaterialTheme.typography.labelLarge,
                      color = Color(tag.colorHex),
                    )
                    IconButton(onClick = { onDeleteTag(tag.id) }) {
                      Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Удалить тег",
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    item { Spacer(modifier = Modifier.height(72.dp)) }
  }

  if (showCreateList || editingList != null) {
    ListEditDialog(
      initial = editingList,
      onSave = { name, iconKey, colorHex, pinned, hidden, notifEnabled ->
        onSaveList(editingList?.id, name, iconKey, colorHex, pinned, hidden, notifEnabled)
        showCreateList = false
        editingList = null
      },
      onDismiss = {
        showCreateList = false
        editingList = null
      },
    )
  }

  confirmDeleteList?.let { target ->
    AlertDialog(
      onDismissRequest = { confirmDeleteList = null },
      title = { Text("Удалить список?") },
      text = { Text("Список «${target.name}» будет удалён. Задачи останутся без списка.") },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteList(target.id)
            confirmDeleteList = null
          }
        ) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = { TextButton(onClick = { confirmDeleteList = null }) { Text("Отмена") } },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListEditDialog(
  initial: TaskListEntity?,
  onSave: (String, String, Long, Boolean, Boolean, Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var iconKey by remember { mutableStateOf(initial?.iconKey ?: "inbox") }
  var colorHex by remember { mutableLongStateOf(initial?.colorHex ?: AccentPaletteSwatches[0]) }
  var pinned by remember { mutableStateOf(initial?.isPinned ?: false) }
  var hidden by remember { mutableStateOf(initial?.isHidden ?: false) }
  var notifEnabled by remember { mutableStateOf(initial?.notificationsEnabled ?: true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Новый список" else "Редактировать список") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Название *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text("Иконка", style = MaterialTheme.typography.labelLarge)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconCatalog.options.forEach { opt ->
            val selected = iconKey == opt.key
            Box(
              modifier =
                Modifier.size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(
                    if (selected) Color(colorHex).copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceContainer
                  )
                  .border(
                    width = if (selected) 1.5.dp else 0.dp,
                    color = if (selected) Color(colorHex) else Color.Transparent,
                    shape = RoundedCornerShape(10.dp),
                  )
                  .clickable { iconKey = opt.key },
              contentAlignment = Alignment.Center,
            ) {
              Icon(opt.icon, contentDescription = opt.label, tint = Color(colorHex), modifier = Modifier.size(20.dp))
            }
          }
        }
        Text("Цвет", style = MaterialTheme.typography.labelLarge)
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
                    width = if (colorHex == hex) 3.dp else 0.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    shape = CircleShape,
                  )
                  .clickable { colorHex = hex }
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Закрепить список")
          Switch(checked = pinned, onCheckedChange = { pinned = it })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Уведомления категории")
          Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, iconKey, colorHex, pinned, hidden, notifEnabled) },
        enabled = name.isNotBlank(),
      ) { Text("Сохранить") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
  )
}
