package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Upcoming
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.AppPreferences
import com.example.model.TaskSortOrder
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TaskCard
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

@Composable
fun TodayUpcomingScreen(
  isTodayOnly: Boolean,
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  selectedTaskIds: Set<Long>,
  sortTasks: (List<TaskWithDetails>, TaskSortOrder) -> List<TaskWithDetails>,
  onOpenNewTask: (Long?) -> Unit,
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

  val activeTasks = remember(allTasks) {
    allTasks.filter { !it.task.isDeleted && !it.task.isArchived }
  }

  val overdue = remember(activeTasks, today, prefs.defaultSortOrder) {
    sortTasks(
      activeTasks.filter {
        !it.task.isCompleted && it.task.dueDateEpochDay != null && it.task.dueDateEpochDay < today
      },
      prefs.defaultSortOrder,
    )
  }

  val todayList = remember(activeTasks, today, prefs.defaultSortOrder) {
    sortTasks(
      activeTasks.filter { it.task.dueDateEpochDay == today },
      prefs.defaultSortOrder,
    )
  }

  val tomorrowList = remember(activeTasks, today, prefs.defaultSortOrder) {
    sortTasks(
      activeTasks.filter { it.task.dueDateEpochDay == today + 1 },
      prefs.defaultSortOrder,
    )
  }

  val laterList = remember(activeTasks, today, prefs.defaultSortOrder) {
    sortTasks(
      activeTasks.filter { it.task.dueDateEpochDay != null && it.task.dueDateEpochDay > today + 1 },
      prefs.defaultSortOrder,
    )
  }

  val noDateList = remember(activeTasks, prefs.defaultSortOrder) {
    sortTasks(
      activeTasks.filter { it.task.dueDateEpochDay == null },
      prefs.defaultSortOrder,
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item(key = "screen_title") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = if (isTodayOnly) "Сегодня" else "Предстоящие",
            style = MaterialTheme.typography.headlineMedium,
          )
          Text(
            text = DateTimeUtils.currentFullDateLabel(prefs.timezoneId),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(onClick = { onOpenNewTask(if (isTodayOnly) today else today + 1) }) {
          Text("+ Задача")
        }
      }
    }

    if (overdue.isNotEmpty()) {
      item(key = "overdue_header") {
        Surface(
          shape = RoundedCornerShape(style.smallCorner),
          color = DangerRed.copy(alpha = 0.08f),
          border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.28f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = DangerRed)
              Text(
                text = "Просрочено (${overdue.size})",
                style = MaterialTheme.typography.titleSmall,
                color = DangerRed,
              )
            }
            TextButton(onClick = { overdue.forEach { onReschedule(it.task.id, today) } }) {
              Text("Всё на сегодня")
            }
          }
        }
      }

      items(overdue, key = { "over_${it.task.id}" }) { item ->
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

    if (isTodayOnly) {
      if (todayList.isEmpty() && overdue.isEmpty()) {
        item(key = "today_empty") {
          EmptyStateView(
            title = "На сегодня задач нет",
            subtitle = "Наслаждайтесь свободным днём или запланируйте новое дело.",
            icon = Icons.Rounded.Today,
            actionLabel = "Добавить на сегодня",
            onAction = { onOpenNewTask(today) },
          )
        }
      } else if (todayList.isNotEmpty()) {
        item(key = "today_section") {
          Text(
            text = "План на сегодня (${todayList.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 6.dp),
          )
        }
        items(todayList, key = { "td_${it.task.id}" }) { item ->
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
    } else {
      val groups = listOf(
        "Сегодня" to todayList,
        "Завтра" to tomorrowList,
        "Позже" to laterList,
        "Без срока" to noDateList,
      )
      val anyItems = overdue.isNotEmpty() || groups.any { it.second.isNotEmpty() }
      if (!anyItems) {
        item(key = "upcoming_empty") {
          EmptyStateView(
            title = "Нет предстоящих задач",
            subtitle = "Добавьте дела с датами или без срока.",
            icon = Icons.Rounded.Upcoming,
            actionLabel = "Создать задачу",
            onAction = { onOpenNewTask(today + 1) },
          )
        }
      } else {
        groups.forEach { (label, groupTasks) ->
          if (groupTasks.isNotEmpty()) {
            item(key = "grp_$label") {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
              ) {
                Icon(
                  Icons.Rounded.EventAvailable,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text("$label (${groupTasks.size})", style = MaterialTheme.typography.titleMedium)
              }
            }
            items(groupTasks, key = { "up_${label}_${it.task.id}" }) { item ->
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
        }
      }
    }

    item(key = "bottom_spacer") {
      Spacer(modifier = Modifier.height(72.dp))
    }
  }
}
