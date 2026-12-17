package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.model.AppPreferences
import com.example.model.HomeViewMode
import com.example.model.HomeWidgetType
import com.example.model.TaskPriority
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TaskCard
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

@Composable
fun HomeScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  selectedTaskIds: Set<Long>,
  onQuickAdd: (String) -> Unit,
  onOpenNewTask: () -> Unit,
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
  onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
  onOpenAiAssistant: () -> Unit = {},
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  val activeTasks = remember(allTasks) { allTasks.filter { !it.task.isDeleted && !it.task.isArchived } }

  val todayTasks = remember(activeTasks, today) {
    activeTasks.filter { it.task.dueDateEpochDay == today }
  }
  val todayCompletedCount = todayTasks.count { it.task.isCompleted }
  val todayRemainingCount = todayTasks.count { !it.task.isCompleted }
  val todayTotalCount = todayTasks.size

  val overdueTasks = remember(activeTasks, today) {
    activeTasks.filter {
      !it.task.isCompleted && it.task.dueDateEpochDay != null && it.task.dueDateEpochDay < today
    }
  }

  val pinnedImportant = remember(activeTasks) {
    activeTasks.filter {
      !it.task.isCompleted && (it.task.isPinned || it.task.priority == TaskPriority.CRITICAL)
    }
  }

  val upcomingTasks = remember(activeTasks, today, prefs.showCompletedOnHome) {
    activeTasks
      .filter { item ->
        val t = item.task
        val due = t.dueDateEpochDay
        val isDueSoon = due == null || due >= today
        isDueSoon && (prefs.showCompletedOnHome || !t.isCompleted)
      }
      .sortedWith(
        compareBy<TaskWithDetails> { it.task.isCompleted }
          .thenBy { it.task.dueDateEpochDay ?: Long.MAX_VALUE }
          .thenByDescending { it.task.priority.weight }
      )
      .take(10)
  }

  var quickTitle by remember { mutableStateOf("") }
  var showCustomizeDialog by remember { mutableStateOf(false) }

  val visibleWidgets = prefs.homeWidgetOrder.filter { it !in prefs.hiddenHomeWidgets }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(
      horizontal = 16.dp,
      vertical = 12.dp,
    ),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing + 4.dp),
  ) {
    // Greeting Header
    item(key = "greeting_header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = DateTimeUtils.currentFullDateLabel(prefs.timezoneId),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "${DateTimeUtils.greetingForCurrentHour(prefs.timezoneId)}, ${prefs.userName}",
            style = MaterialTheme.typography.headlineMedium,
          )
          val planBrief =
            when {
              todayRemainingCount == 0 && overdueTasks.isEmpty() ->
                "На сегодня всё запланированное выполнено"
              overdueTasks.isNotEmpty() ->
                "На сегодня задач: $todayRemainingCount · Просрочено: ${overdueTasks.size}"
              else -> "Запланировано на сегодня: $todayRemainingCount"
            }
          Text(
            text = planBrief,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        IconButton(
          onClick = { showCustomizeDialog = true },
          modifier = Modifier.testTag("home_customize_btn"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DashboardCustomize,
            contentDescription = "Настроить виджеты главной",
          )
        }
      }
    }

    if (prefs.aiEnabled) {
      item(key = "home_ai_entry_banner") {
        Surface(
          onClick = onOpenAiAssistant,
          shape = RoundedCornerShape(style.largeCorner),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
          modifier = Modifier.fillMaxWidth().testTag("home_ai_entry_btn"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(
                    Brush.linearGradient(
                      listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                    )
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "TaskFlow AI",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(15.dp),
                )
              }
              Text(
                text = "Голосовой и текстовый помощник для задач и заметок",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = "Открыть",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Dynamic customizable widgets
    visibleWidgets.forEach { widgetType ->
      when (widgetType) {
        HomeWidgetType.PROGRESS_SUMMARY -> {
          item(key = "widget_progress") {
            TodayProgressHeroCard(
              total = todayTotalCount,
              completed = todayCompletedCount,
              remaining = todayRemainingCount,
              isCompact = prefs.homeViewMode == HomeViewMode.COMPACT,
              animationsEnabled = prefs.animationsEnabled,
            )
          }
        }

        HomeWidgetType.QUICK_ADD -> {
          item(key = "widget_quick_add") {
            Surface(
              shape = RoundedCornerShape(style.mediumCorner),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = quickTitle,
                  onValueChange = { quickTitle = it },
                  placeholder = { Text("Быстро добавить задачу на сегодня...") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                  keyboardActions =
                    KeyboardActions(
                      onDone = {
                        if (quickTitle.isNotBlank()) {
                          onQuickAdd(quickTitle)
                          quickTitle = ""
                        }
                      }
                    ),
                  modifier = Modifier.weight(1f).testTag("home_quick_add_input"),
                )
                FilledTonalIconButton(
                  onClick = {
                    if (quickTitle.isNotBlank()) {
                      onQuickAdd(quickTitle)
                      quickTitle = ""
                    } else {
                      onOpenNewTask()
                    }
                  },
                  modifier = Modifier.testTag("home_quick_add_btn"),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = "Добавить задачу")
                }
              }
            }
          }
        }

        HomeWidgetType.OVERDUE_ALERT -> {
          if (overdueTasks.isNotEmpty()) {
            item(key = "widget_overdue") {
              Surface(
                shape = RoundedCornerShape(style.mediumCorner),
                color = DangerRed.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.35f)),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(style.cardPadding),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      Icons.Rounded.WarningAmber,
                      contentDescription = null,
                      tint = DangerRed,
                    )
                    Text(
                      text = "Просроченные задачи (${overdueTasks.size})",
                      style = MaterialTheme.typography.titleMedium,
                      color = DangerRed,
                    )
                  }
                  overdueTasks.take(3).forEach { item ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = item.task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                      )
                      TextButton(onClick = { onReschedule(item.task.id, today) }) {
                        Text("На сегодня")
                      }
                    }
                  }
                }
              }
            }
          }
        }

        HomeWidgetType.PINNED_IMPORTANT -> {
          if (pinnedImportant.isNotEmpty()) {
            item(key = "widget_pinned_header") {
              SectionHeaderRow(
                title = "Важные и закреплённые",
                icon = Icons.Rounded.PushPin,
                count = pinnedImportant.size,
              )
            }
            items(pinnedImportant, key = { "pinned_${it.task.id}" }) { item ->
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

        HomeWidgetType.UPCOMING_TASKS -> {
          item(key = "widget_upcoming_header") {
            SectionHeaderRow(
              title = "Ближайшие задачи",
              icon = Icons.Rounded.Schedule,
              count = upcomingTasks.size,
            )
          }
          if (upcomingTasks.isEmpty()) {
            item(key = "widget_upcoming_empty") {
              EmptyStateView(
                title = "Пространство свободно",
                subtitle = "Создайте первую задачу через поле быстрого ввода или кнопку ниже.",
                showIllustration = prefs.homeViewMode == HomeViewMode.DETAILED,
                actionLabel = "Создать задачу",
                onAction = onOpenNewTask,
              )
            }
          } else {
            items(upcomingTasks, key = { "home_up_${it.task.id}" }) { item ->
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

    item(key = "home_bottom_spacer") {
      Spacer(modifier = Modifier.height(72.dp))
    }
  }

  if (showCustomizeDialog) {
    HomeCustomizeDialog(
      prefs = prefs,
      onUpdatePrefs = onUpdatePrefs,
      onDismiss = { showCustomizeDialog = false },
    )
  }
}

@Composable
private fun TodayProgressHeroCard(
  total: Int,
  completed: Int,
  remaining: Int,
  isCompact: Boolean,
  animationsEnabled: Boolean,
) {
  val style = LocalTaskFlowStyle.current
  val ratio = if (total == 0) 0f else completed.toFloat() / total.toFloat()
  val animatedRatio by
    animateFloatAsState(
      targetValue = ratio,
      animationSpec = if (animationsEnabled) tween(500) else tween(0),
      label = "today_ring",
    )

  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary

  Surface(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(style.largeCorner)),
    shape = RoundedCornerShape(style.largeCorner),
    color = Color.Transparent,
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors = listOf(primary, secondary)
            )
          )
          .padding(if (isCompact) 14.dp else 20.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Прогресс на сегодня",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatMiniColumn("Всего", total.toString())
            StatMiniColumn("Готово", completed.toString())
            StatMiniColumn("Осталось", remaining.toString())
          }
        }

        Box(
          modifier = Modifier.size(if (isCompact) 58.dp else 74.dp),
          contentAlignment = Alignment.Center,
        ) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            drawArc(
              color = Color.White.copy(alpha = 0.24f),
              startAngle = -90f,
              sweepAngle = 360f,
              useCenter = false,
              style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
              color = Color.White,
              startAngle = -90f,
              sweepAngle = 360f * animatedRatio,
              useCenter = false,
              style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
          }
          Text(
            text = "${(ratio * 100).toInt()}%",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
          )
        }
      }
    }
  }
}

@Composable
private fun StatMiniColumn(label: String, value: String) {
  Column {
    Text(
      text = value,
      style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
      color = Color.White,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = Color.White.copy(alpha = 0.85f),
    )
  }
}

@Composable
private fun SectionHeaderRow(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  count: Int,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(18.dp),
    )
    Text(text = title, style = MaterialTheme.typography.titleMedium)
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
    ) {
      Text(
        text = count.toString(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      )
    }
  }
}

@Composable
fun HomeCustomizeDialog(
  prefs: AppPreferences,
  onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Настройка главного экрана") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Режим отображения", style = MaterialTheme.typography.labelLarge)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          HomeViewMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
              selected = prefs.homeViewMode == mode,
              onClick = { onUpdatePrefs { it.copy(homeViewMode = mode) } },
              shape = SegmentedButtonDefaults.itemShape(index, HomeViewMode.entries.size),
            ) {
              Text(mode.label)
            }
          }
        }

        Text("Виджеты и порядок", style = MaterialTheme.typography.labelLarge)
        prefs.homeWidgetOrder.forEachIndexed { idx, widget ->
          val visible = widget !in prefs.hiddenHomeWidgets
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = widget.label,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                if (idx > 0) {
                  onUpdatePrefs { current ->
                    val list = current.homeWidgetOrder.toMutableList()
                    val item = list.removeAt(idx)
                    list.add(idx - 1, item)
                    current.copy(homeWidgetOrder = list)
                  }
                }
              },
              enabled = idx > 0,
            ) {
              Icon(Icons.Rounded.ArrowUpward, contentDescription = "Выше")
            }
            IconButton(
              onClick = {
                if (idx < prefs.homeWidgetOrder.lastIndex) {
                  onUpdatePrefs { current ->
                    val list = current.homeWidgetOrder.toMutableList()
                    val item = list.removeAt(idx)
                    list.add(idx + 1, item)
                    current.copy(homeWidgetOrder = list)
                  }
                }
              },
              enabled = idx < prefs.homeWidgetOrder.lastIndex,
            ) {
              Icon(Icons.Rounded.ArrowDownward, contentDescription = "Ниже")
            }
            Switch(
              checked = visible,
              onCheckedChange = { checked ->
                onUpdatePrefs { current ->
                  val nextHidden =
                    if (checked) current.hiddenHomeWidgets - widget
                    else current.hiddenHomeWidgets + widget
                  current.copy(hiddenHomeWidgets = nextHidden)
                }
              },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = onDismiss) { Text("Готово") }
    },
  )
}
