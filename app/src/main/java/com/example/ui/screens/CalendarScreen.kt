package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AppPreferences
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TaskCard
import com.example.ui.components.uiColor
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils
import java.util.Calendar
import java.util.TimeZone

enum class CalendarViewMode(val label: String) {
  MONTH("Месяц"),
  WEEK("Неделя"),
  DAY("День"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  selectedTaskIds: Set<Long>,
  onOpenNewTaskForDate: (Long) -> Unit,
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
  var selectedEpochDay by remember { mutableLongStateOf(today) }
  var viewMode by remember { mutableStateOf(CalendarViewMode.MONTH) }

  val initialCal = remember(prefs.timezoneId) {
    Calendar.getInstance(TimeZone.getTimeZone(prefs.timezoneId))
  }
  var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
  var displayMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }

  var reschedulingTask by remember { mutableStateOf<TaskWithDetails?>(null) }

  val activeTasks = remember(allTasks) {
    allTasks.filter { !it.task.isDeleted && !it.task.isArchived }
  }
  val tasksByDay = remember(activeTasks) {
    activeTasks.filter { it.task.dueDateEpochDay != null }.groupBy { it.task.dueDateEpochDay!! }
  }
  val overdueTasks = remember(activeTasks, today) {
    activeTasks.filter {
      !it.task.isCompleted && it.task.dueDateEpochDay != null && it.task.dueDateEpochDay < today
    }
  }
  val selectedDayTasks = remember(tasksByDay, selectedEpochDay) {
    tasksByDay[selectedEpochDay].orEmpty().sortedWith(
      compareBy<TaskWithDetails> { it.task.isCompleted }
        .thenBy { it.task.dueTimeMinutes ?: Int.MAX_VALUE }
        .thenByDescending { it.task.priority.weight }
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(style.itemSpacing),
  ) {
    item(key = "cal_header") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Календарь", style = MaterialTheme.typography.headlineMedium)
          Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
              onClick = {
                selectedEpochDay = today
                val c = DateTimeUtils.epochDayToCalendar(today, prefs.timezoneId)
                displayYear = c.get(Calendar.YEAR)
                displayMonth = c.get(Calendar.MONTH)
              }
            ) { Text("Сегодня") }
            Button(
              onClick = { onOpenNewTaskForDate(selectedEpochDay) },
              modifier = Modifier.testTag("calendar_add_for_day"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Text("На дату")
            }
          }
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          CalendarViewMode.entries.forEachIndexed { idx, mode ->
            SegmentedButton(
              selected = viewMode == mode,
              onClick = { viewMode = mode },
              shape = SegmentedButtonDefaults.itemShape(idx, CalendarViewMode.entries.size),
              modifier = Modifier.testTag("cal_mode_${mode.name}"),
            ) {
              Text(mode.label)
            }
          }
        }
      }
    }

    if (viewMode == CalendarViewMode.MONTH) {
      item(key = "cal_month_grid") {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              IconButton(
                onClick = {
                  if (displayMonth == 0) {
                    displayMonth = 11
                    displayYear--
                  } else {
                    displayMonth--
                  }
                }
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Предыдущий месяц")
              }
              Text(
                text = DateTimeUtils.monthYearTitle(displayYear, displayMonth),
                style = MaterialTheme.typography.titleMedium,
              )
              IconButton(
                onClick = {
                  if (displayMonth == 11) {
                    displayMonth = 0
                    displayYear++
                  } else {
                    displayMonth++
                  }
                }
              ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Следующий месяц")
              }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
              DateTimeUtils.weekdayHeaders(prefs.weekStartDay).forEach { wd ->
                Text(
                  text = wd,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.weight(1f),
                )
              }
            }

            val cells =
              DateTimeUtils.monthGridEpochDays(
                displayYear,
                displayMonth,
                prefs.weekStartDay,
                prefs.timezoneId,
              )
            cells.chunked(7).forEach { week ->
              Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { (epochDay, inMonth) ->
                  val dayTasks = tasksByDay[epochDay].orEmpty()
                  val isSelected = epochDay == selectedEpochDay
                  val isToday = epochDay == today
                  Column(
                    modifier =
                      Modifier.weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                          when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else -> Color.Transparent
                          }
                        )
                        .clickable { selectedEpochDay = epochDay }
                        .alpha(if (inMonth) 1f else 0.35f)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                  ) {
                    Text(
                      text = DateTimeUtils.dayOfMonthNumber(epochDay, prefs.timezoneId).toString(),
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                      color =
                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    if (dayTasks.isNotEmpty()) {
                      Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(top = 2.dp),
                      ) {
                        dayTasks.take(3).forEach { t ->
                          val dotColor =
                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else t.list?.let { Color(it.colorHex) } ?: t.task.priority.uiColor()
                          Box(
                            modifier = Modifier.size(5.dp).clip(CircleShape).background(dotColor)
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
      }
    } else if (viewMode == CalendarViewMode.WEEK) {
      item(key = "cal_week_strip") {
        val weekStart =
          DateTimeUtils.startOfWeekEpochDay(selectedEpochDay, prefs.weekStartDay, prefs.timezoneId)
        val headers = DateTimeUtils.weekdayHeaders(prefs.weekStartDay)
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(onClick = { selectedEpochDay -= 7 }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Неделя назад")
              }
              Text(
                text =
                  "${DateTimeUtils.shortDayLabel(weekStart, prefs.timezoneId)} – ${
                    DateTimeUtils.shortDayLabel(weekStart + 6, prefs.timezoneId)
                  }",
                style = MaterialTheme.typography.titleMedium,
              )
              IconButton(onClick = { selectedEpochDay += 7 }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Неделя вперёд")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              for (offset in 0..6) {
                val day = weekStart + offset
                val count = tasksByDay[day]?.count { !it.task.isCompleted } ?: 0
                val isSelected = day == selectedEpochDay
                Column(
                  modifier =
                    Modifier.weight(1f)
                      .height(64.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                        if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerLow
                      )
                      .clickable { selectedEpochDay = day }
                      .padding(vertical = 6.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = headers[offset],
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = DateTimeUtils.dayOfMonthNumber(day, prefs.timezoneId).toString(),
                    style = MaterialTheme.typography.titleSmall,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = if (count > 0) "$count" else "·",
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }
    } else {
      // DAY switcher bar
      item(key = "cal_day_bar") {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(onClick = { selectedEpochDay -= 1 }) {
              Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Предыдущий день")
            }
            Text(
              text =
                DateTimeUtils.formatEpochDay(selectedEpochDay, prefs.dateFormat, prefs.timezoneId),
              style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = { selectedEpochDay += 1 }) {
              Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Следующий день")
            }
          }
        }
      }
    }

    // Overdue strip
    if (prefs.showCalendarOverdueStrip && overdueTasks.isNotEmpty()) {
      item(key = "cal_overdue_strip") {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = DangerRed.copy(alpha = 0.08f),
          border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.3f)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = DangerRed, modifier = Modifier.size(18.dp))
              Text(
                text = "Просрочено (${overdueTasks.size})",
                style = MaterialTheme.typography.titleSmall,
                color = DangerRed,
              )
            }
            overdueTasks.take(4).forEach { over ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(over.task.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { onReschedule(over.task.id, today) }) { Text("Сегодня") }
                TextButton(onClick = { onReschedule(over.task.id, today + 1) }) { Text("Завтра") }
                IconButton(onClick = { reschedulingTask = over }) {
                  Icon(Icons.Rounded.SwapHoriz, contentDescription = "Выбрать дату", modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }

    // Selected Day Tasks Header
    item(key = "selected_day_header") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            "${DateTimeUtils.formatEpochDay(selectedEpochDay, prefs.dateFormat, prefs.timezoneId)} · ${selectedDayTasks.size} дел",
          style = MaterialTheme.typography.titleMedium,
        )
        TextButton(onClick = { onOpenNewTaskForDate(selectedEpochDay) }) {
          Text("+ Добавить")
        }
      }
    }

    if (selectedDayTasks.isEmpty()) {
      item(key = "selected_day_empty") {
        EmptyStateView(
          title = "На этот день дел нет",
          subtitle = "Нажмите «На дату», чтобы запланировать задачу.",
          icon = Icons.Rounded.CalendarMonth,
          actionLabel = "Создать на выбранную дату",
          onAction = { onOpenNewTaskForDate(selectedEpochDay) },
        )
      }
    } else {
      items(selectedDayTasks, key = { "cal_task_${it.task.id}" }) { item ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
          // Quick date transfer bar for fast planning in calendar
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(onClick = { onReschedule(item.task.id, selectedEpochDay + 1) }) {
              Text("На +1 день")
            }
            TextButton(onClick = { reschedulingTask = item }) {
              Text("Перенести на дату...")
            }
          }
        }
      }
    }

    item(key = "cal_bottom_spacer") {
      Spacer(modifier = Modifier.height(72.dp))
    }
  }

  reschedulingTask?.let { target ->
    val pickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = (target.task.dueDateEpochDay ?: today) * 86_400_000L
      )
    DatePickerDialog(
      onDismissRequest = { reschedulingTask = null },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { millis ->
              val newDay = millis / 86_400_000L
              onReschedule(target.task.id, newDay)
              selectedEpochDay = newDay
            }
            reschedulingTask = null
          }
        ) { Text("Перенести") }
      },
      dismissButton = {
        TextButton(onClick = { reschedulingTask = null }) { Text("Отмена") }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}
