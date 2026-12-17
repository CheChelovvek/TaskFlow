package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.data.db.CompletionLogEntity
import com.example.data.db.SmartListEntity
import com.example.model.AppPreferences
import com.example.model.SmartFilterConfig
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.IconCatalog
import com.example.ui.components.TaskCard
import com.example.ui.components.uiColor
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.ui.theme.SuccessGreen
import com.example.util.DateTimeUtils

@Composable
fun FavoritesScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  selectedTaskIds: Set<Long>,
  onEditTask: (TaskWithDetails) -> Unit,
  onToggleComplete: (Long) -> Unit,
  onToggleSelect: (Long) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onDuplicate: (Long) -> Unit,
  onReschedule: (Long, Long?) -> Unit,
  onArchive: (Long, Boolean) -> Unit,
  onDelete: (Long) -> Unit,
  onShowHistory: (TaskWithDetails) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  val favorites = remember(allTasks) {
    allTasks.filter { !it.task.isDeleted && !it.task.isArchived && it.task.isFavorite }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item {
      Text("Избранное (${favorites.size})", style = MaterialTheme.typography.headlineMedium)
    }
    if (favorites.isEmpty()) {
      item {
        EmptyStateView(
          title = "Избранных задач пока нет",
          subtitle = "Отметьте важные задачи сердечком, чтобы быстро возвращаться к ним.",
          icon = Icons.Rounded.Favorite,
        )
      }
    } else {
      items(favorites, key = { "fav_${it.task.id}" }) { item ->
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
          onDuplicate = { onDuplicate(item.task.id) },
          onRescheduleToday = { onReschedule(item.task.id, today) },
          onRescheduleTomorrow = { onReschedule(item.task.id, today + 1) },
          onArchive = { onArchive(item.task.id, !item.task.isArchived) },
          onDelete = { onDelete(item.task.id) },
          onShowHistory = { onShowHistory(item) },
        )
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }
}

@Composable
fun SmartListsScreen(
  prefs: AppPreferences,
  smartLists: List<SmartListEntity>,
  allTasks: List<TaskWithDetails>,
  activeSmartListId: Long?,
  selectedTaskIds: Set<Long>,
  parseSmartFilter: (SmartListEntity) -> SmartFilterConfig,
  filterAndSort: (List<TaskWithDetails>, SmartFilterConfig, AppPreferences) -> List<TaskWithDetails>,
  onOpenSmartList: (Long?) -> Unit,
  onDeleteSmartList: (Long) -> Unit,
  onGoToSearch: () -> Unit,
  onEditTask: (TaskWithDetails) -> Unit,
  onToggleComplete: (Long) -> Unit,
  onToggleSelect: (Long) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onDuplicate: (Long) -> Unit,
  onReschedule: (Long, Long?) -> Unit,
  onArchive: (Long, Boolean) -> Unit,
  onDelete: (Long) -> Unit,
  onShowHistory: (TaskWithDetails) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)

  if (activeSmartListId != null) {
    BackHandler { onOpenSmartList(null) }
    val smartList = smartLists.firstOrNull { it.id == activeSmartListId }
    if (smartList == null) {
      onOpenSmartList(null)
      return
    }
    val config = remember(smartList) { parseSmartFilter(smartList) }
    val matching = remember(allTasks, config, prefs) { filterAndSort(allTasks, config, prefs) }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
    ) {
      item {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = { onOpenSmartList(null) }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
          }
          Text(smartList.name, style = MaterialTheme.typography.headlineSmall)
        }
      }
      if (matching.isEmpty()) {
        item {
          EmptyStateView(
            title = "Нет подходящих задач",
            subtitle = "По заданным условиям умного списка сейчас нет задач.",
            icon = Icons.Rounded.FilterList,
          )
        }
      } else {
        items(matching, key = { "sl_${it.task.id}" }) { item ->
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
            onDuplicate = { onDuplicate(item.task.id) },
            onRescheduleToday = { onReschedule(item.task.id, today) },
            onRescheduleTomorrow = { onReschedule(item.task.id, today + 1) },
            onArchive = { onArchive(item.task.id, !item.task.isArchived) },
            onDelete = { onDelete(item.task.id) },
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
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Умные списки", style = MaterialTheme.typography.headlineMedium)
        TextButton(onClick = onGoToSearch) { Text("+ Настроить фильтр") }
      }
    }
    if (smartLists.isEmpty()) {
      item {
        EmptyStateView(
          title = "Нет сохранённых представлений",
          subtitle = "Откройте Поиск и фильтрацию, выберите нужные условия и сохраните их как умный список.",
          icon = Icons.Rounded.FilterList,
          actionLabel = "Открыть фильтры",
          onAction = onGoToSearch,
        )
      }
    } else {
      items(smartLists, key = { "smart_${it.id}" }) { smart ->
        val config = remember(smart) { parseSmartFilter(smart) }
        val count = remember(allTasks, config, prefs) { filterAndSort(allTasks, config, prefs).size }
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(style.mediumCorner))
              .clickable { onOpenSmartList(smart.id) },
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                IconCatalog.iconForKey(smart.iconKey),
                contentDescription = null,
                tint = Color(smart.colorHex),
              )
              Column {
                Text(smart.name, style = MaterialTheme.typography.titleMedium)
                Text(
                  "Совпадений: $count",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { onDeleteSmartList(smart.id) }) {
              Icon(Icons.Outlined.DeleteOutline, contentDescription = "Удалить умный список")
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }
}

@Composable
fun CompletedHistoryScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  completionLogs: List<CompletionLogEntity>,
  onToggleComplete: (Long) -> Unit,
  onEditTask: (TaskWithDetails) -> Unit,
  onArchive: (Long, Boolean) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val completedTasks = remember(allTasks) {
    allTasks.filter { !it.task.isDeleted && it.task.isCompleted }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item {
      Text("История выполнения", style = MaterialTheme.typography.headlineMedium)
      Text(
        "Все выполненные задачи и сохранённые повторения (${completionLogs.size})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (completionLogs.isEmpty() && completedTasks.isEmpty()) {
      item {
        EmptyStateView(
          title = "История пока пуста",
          subtitle = "Завершённые задачи появятся здесь с точной датой и временем.",
          icon = Icons.Rounded.CheckCircle,
        )
      }
    } else {
      items(completionLogs, key = { "log_${it.id}" }) { log ->
        val taskMatch = completedTasks.firstOrNull { it.task.id == log.taskId }
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier =
            Modifier.fillMaxWidth().let { mod ->
              if (taskMatch != null) mod.clickable { onEditTask(taskMatch) } else mod
            },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
              )
              Column {
                Text(log.taskTitle, style = MaterialTheme.typography.titleSmall)
                Text(
                  text =
                    "Выполнено: ${
                      DateTimeUtils.formatTimestamp(
                        log.completedAtMillis,
                        prefs.dateFormat,
                        prefs.timeFormat,
                        prefs.timezoneId,
                      )
                    }",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (taskMatch != null) {
              TextButton(onClick = { onToggleComplete(taskMatch.task.id) }) {
                Text("Вернуть")
              }
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }
}

@Composable
fun ArchiveScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  onRestoreFromArchive: (Long) -> Unit,
  onDeleteToTrash: (Long) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val archived = remember(allTasks) {
    allTasks.filter { !it.task.isDeleted && it.task.isArchived }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item {
      Text("Архив (${archived.size})", style = MaterialTheme.typography.headlineMedium)
    }
    if (archived.isEmpty()) {
      item {
        EmptyStateView(
          title = "Архив пуст",
          subtitle = "Здесь хранятся завершённые или отложенные на время задачи.",
          icon = Icons.Rounded.Archive,
        )
      }
    } else {
      items(archived, key = { "arch_${it.task.id}" }) { item ->
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(item.task.title, style = MaterialTheme.typography.titleMedium)
              item.list?.let {
                Text(
                  it.name,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { onRestoreFromArchive(item.task.id) }) {
              Icon(Icons.Outlined.Unarchive, contentDescription = "Вернуть из архива")
            }
            IconButton(onClick = { onDeleteToTrash(item.task.id) }) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "В корзину",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }
}

@Composable
fun TrashScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  onRestore: (Long) -> Unit,
  onDeletePermanently: (Long) -> Unit,
  onEmptyTrash: () -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val trashed = remember(allTasks) { allTasks.filter { it.task.isDeleted } }
  var showEmptyConfirm by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("Корзина (${trashed.size})", style = MaterialTheme.typography.headlineMedium)
        if (trashed.isNotEmpty()) {
          TextButton(onClick = { showEmptyConfirm = true }) {
            Text("Очистить всё", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
    if (trashed.isEmpty()) {
      item {
        EmptyStateView(
          title = "Корзина пуста",
          subtitle = "Удалённые задачи можно восстановить отсюда до окончательного удаления.",
          icon = Icons.Rounded.DeleteSweep,
        )
      }
    } else {
      items(trashed, key = { "trash_${it.task.id}" }) { item ->
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(item.task.title, style = MaterialTheme.typography.titleMedium)
              item.task.deletedAtMillis?.let { ts ->
                Text(
                  "Удалено: ${
                    DateTimeUtils.formatTimestamp(ts, prefs.dateFormat, prefs.timeFormat, prefs.timezoneId)
                  }",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            IconButton(onClick = { onRestore(item.task.id) }) {
              Icon(Icons.Outlined.RestoreFromTrash, contentDescription = "Восстановить")
            }
            IconButton(onClick = { onDeletePermanently(item.task.id) }) {
              Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Удалить навсегда",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(72.dp)) }
  }

  if (showEmptyConfirm) {
    AlertDialog(
      onDismissRequest = { showEmptyConfirm = false },
      title = { Text("Очистить корзину?") },
      text = { Text("Все задачи в корзине (${trashed.size}) будут удалены безвозвратно.") },
      confirmButton = {
        TextButton(
          onClick = {
            onEmptyTrash()
            showEmptyConfirm = false
          }
        ) { Text("Удалить навсегда", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = { TextButton(onClick = { showEmptyConfirm = false }) { Text("Отмена") } },
    )
  }
}
