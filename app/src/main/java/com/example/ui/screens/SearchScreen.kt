package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ProjectEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskListEntity
import com.example.model.AppPreferences
import com.example.model.DateFilterOption
import com.example.model.SmartFilterConfig
import com.example.model.StatusFilterOption
import com.example.model.TaskPriority
import com.example.model.TaskSortOrder
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TaskCard
import com.example.ui.theme.AccentPaletteSwatches
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
  prefs: AppPreferences,
  filterConfig: SmartFilterConfig,
  allTasks: List<TaskWithDetails>,
  lists: List<TaskListEntity>,
  projects: List<ProjectEntity>,
  tags: List<TagEntity>,
  selectedTaskIds: Set<Long>,
  filterAndSort: (List<TaskWithDetails>, SmartFilterConfig, AppPreferences) -> List<TaskWithDetails>,
  onUpdateFilter: ((SmartFilterConfig) -> SmartFilterConfig) -> Unit,
  onSaveAsSmartList: (String, String, Long) -> Unit,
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
  var showSaveSmartDialog by remember { mutableStateOf(false) }

  val results = remember(allTasks, filterConfig, prefs) {
    filterAndSort(allTasks, filterConfig, prefs)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item(key = "search_header") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Поиск и фильтры", style = MaterialTheme.typography.headlineMedium)
          Row {
            TextButton(onClick = { onUpdateFilter { SmartFilterConfig() } }) { Text("Сброс") }
            TextButton(
              onClick = { showSaveSmartDialog = true },
              modifier = Modifier.testTag("save_smart_list_btn"),
            ) {
              Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
              Text("Сохранить")
            }
          }
        }

        OutlinedTextField(
          value = filterConfig.query,
          onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
          placeholder = { Text("Название, заметки, теги, проекты...") },
          leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
          trailingIcon = {
            if (filterConfig.query.isNotEmpty()) {
              IconButton(onClick = { onUpdateFilter { it.copy(query = "") } }) {
                Icon(Icons.Rounded.Clear, contentDescription = "Очистить")
              }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("global_search_input"),
        )

        // Status & Date Filter Row
        Text("Срок и статус", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusFilterOption.entries.forEach { st ->
            FilterChip(
              selected = filterConfig.statusFilter == st,
              onClick = { onUpdateFilter { it.copy(statusFilter = st) } },
              label = { Text(st.label) },
            )
          }
          DateFilterOption.entries.forEach { df ->
            if (df != DateFilterOption.ALL) {
              FilterChip(
                selected = filterConfig.dateFilter == df,
                onClick = {
                  onUpdateFilter {
                    it.copy(dateFilter = if (it.dateFilter == df) DateFilterOption.ALL else df)
                  }
                },
                label = { Text(df.label) },
              )
            }
          }
        }

        // Priority & Flags
        Text("Приоритет и параметры", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          TaskPriority.entries.forEach { p ->
            val selected = p in filterConfig.priorities
            FilterChip(
              selected = selected,
              onClick = {
                onUpdateFilter { cfg ->
                  cfg.copy(priorities = if (selected) cfg.priorities - p else cfg.priorities + p)
                }
              },
              label = { Text(p.label) },
            )
          }
          FilterChip(
            selected = filterConfig.onlyFavorites,
            onClick = { onUpdateFilter { it.copy(onlyFavorites = !it.onlyFavorites) } },
            label = { Text("Избранное") },
          )
          FilterChip(
            selected = filterConfig.onlyWithReminders,
            onClick = { onUpdateFilter { it.copy(onlyWithReminders = !it.onlyWithReminders) } },
            label = { Text("С напоминанием") },
          )
        }

        // Lists, Projects, Tags filters
        if (lists.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            lists.forEach { l ->
              val selected = l.id in filterConfig.listIds
              FilterChip(
                selected = selected,
                onClick = {
                  onUpdateFilter { cfg ->
                    cfg.copy(listIds = if (selected) cfg.listIds - l.id else cfg.listIds + l.id)
                  }
                },
                label = { Text(l.name) },
              )
            }
            projects.forEach { p ->
              val selected = p.id in filterConfig.projectIds
              FilterChip(
                selected = selected,
                onClick = {
                  onUpdateFilter { cfg ->
                    cfg.copy(projectIds = if (selected) cfg.projectIds - p.id else cfg.projectIds + p.id)
                  }
                },
                label = { Text("Проект: ${p.name}") },
              )
            }
            tags.forEach { t ->
              val selected = t.id in filterConfig.tagIds
              FilterChip(
                selected = selected,
                onClick = {
                  onUpdateFilter { cfg ->
                    cfg.copy(tagIds = if (selected) cfg.tagIds - t.id else cfg.tagIds + t.id)
                  }
                },
                label = { Text("#${t.name}") },
              )
            }
          }
        }

        // Sort order
        Text("Сортировка", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          TaskSortOrder.entries.forEach { sort ->
            FilterChip(
              selected = filterConfig.sortOrder == sort,
              onClick = { onUpdateFilter { it.copy(sortOrder = sort) } },
              label = { Text(sort.label) },
            )
          }
        }
      }
    }

    item(key = "results_count") {
      Text(
        text = "Найдено: ${results.size}",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    if (results.isEmpty()) {
      item {
        EmptyStateView(
          title = "Ничего не найдено",
          subtitle = "Измените поисковый запрос или параметры фильтрации.",
          icon = Icons.Rounded.Search,
        )
      }
    } else {
      items(results, key = { "sr_${it.task.id}" }) { item ->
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

  if (showSaveSmartDialog) {
    var smartName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showSaveSmartDialog = false },
      title = { Text("Сохранить как умный список") },
      text = {
        OutlinedTextField(
          value = smartName,
          onValueChange = { smartName = it },
          label = { Text("Название представления") },
          placeholder = { Text("Например: Важное на неделю") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onSaveAsSmartList(smartName.trim(), "filter", AccentPaletteSwatches[2])
            showSaveSmartDialog = false
          },
          enabled = smartName.isNotBlank(),
        ) { Text("Сохранить") }
      },
      dismissButton = {
        TextButton(onClick = { showSaveSmartDialog = false }) { Text("Отмена") }
      },
    )
  }
}
