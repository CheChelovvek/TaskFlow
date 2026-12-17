package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.CompletionLogEntity
import com.example.data.db.ProjectEntity
import com.example.data.db.TaskListEntity
import com.example.model.AppPreferences
import com.example.model.TaskPriority
import com.example.model.TaskWithDetails
import com.example.ui.components.EmptyStateView
import com.example.ui.components.uiColor
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

enum class StatsPeriod(val label: String, val days: Int) {
  WEEK("7 дней", 7),
  MONTH("30 дней", 30),
  ALL("Всё время", 90),
}

@Composable
fun StatisticsScreen(
  prefs: AppPreferences,
  allTasks: List<TaskWithDetails>,
  completionLogs: List<CompletionLogEntity>,
  lists: List<TaskListEntity>,
  projects: List<ProjectEntity>,
) {
  val style = LocalTaskFlowStyle.current
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  var period by remember { mutableStateOf(StatsPeriod.WEEK) }

  val nonDeletedTasks = remember(allTasks) { allTasks.filter { !it.task.isDeleted } }

  val completedDay = remember(completionLogs, today) {
    completionLogs.count { it.completedEpochDay == today }
  }
  val completedWeek = remember(completionLogs, today) {
    completionLogs.count { it.completedEpochDay in (today - 6)..today }
  }
  val completedMonth = remember(completionLogs, today) {
    completionLogs.count { it.completedEpochDay in (today - 29)..today }
  }
  val completedAll = completionLogs.size

  val plannedTasks = remember(nonDeletedTasks) {
    nonDeletedTasks.filter { it.task.dueDateEpochDay != null }
  }
  val plannedDone = plannedTasks.count { it.task.isCompleted }
  val plannedRate = if (plannedTasks.isEmpty()) 0 else ((plannedDone * 100f) / plannedTasks.size).toInt()

  // Daily activity series for selected period
  val logsByDay = remember(completionLogs) { completionLogs.groupingBy { it.completedEpochDay }.eachCount() }
  val trendDays = remember(period, today) {
    val count = if (period == StatsPeriod.ALL) 30 else period.days
    ((today - count + 1)..today).map { day -> day to (logsByDay[day] ?: 0) }
  }

  // Priority distribution across all real completion logs (or active tasks if logs empty)
  val priorityCounts = remember(completionLogs, nonDeletedTasks) {
    val sourcePriorities =
      if (completionLogs.isNotEmpty()) completionLogs.map { it.priority }
      else nonDeletedTasks.map { it.task.priority }
    TaskPriority.entries.associateWith { p -> sourcePriorities.count { it == p } }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Статистика и продуктивность", style = MaterialTheme.typography.headlineMedium)
        Text(
          "Все показатели рассчитываются только по вашим реальным задачам и завершениям.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          StatsPeriod.entries.forEachIndexed { idx, p ->
            SegmentedButton(
              selected = period == p,
              onClick = { period = p },
              shape = SegmentedButtonDefaults.itemShape(idx, StatsPeriod.entries.size),
            ) { Text(p.label) }
          }
        }
      }
    }

    // KPI Cards Grid
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiBox("За сегодня", completedDay.toString(), Modifier.weight(1f))
          KpiBox("За 7 дней", completedWeek.toString(), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          KpiBox("За 30 дней", completedMonth.toString(), Modifier.weight(1f))
          KpiBox("За всё время", completedAll.toString(), Modifier.weight(1f))
        }
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Выполнение запланированного", style = MaterialTheme.typography.titleSmall)
              Text(
                text = "$plannedRate% ($plannedDone/${plannedTasks.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            LinearProgressIndicator(
              progress = { if (plannedTasks.isEmpty()) 0f else plannedDone.toFloat() / plannedTasks.size },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            )
          }
        }
      }
    }

    if (completionLogs.isEmpty() && nonDeletedTasks.isEmpty()) {
      item {
        EmptyStateView(
          title = "Данных для графиков пока нет",
          subtitle = "Создавайте и выполняйте задачи — здесь появится ваша реальная динамика активности.",
          icon = Icons.Rounded.Analytics,
        )
      }
    } else {
      // Activity Trend Bar Chart (Canvas)
      item {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              "Динамика выполнения (${if (period == StatsPeriod.WEEK) "7 дней" else "30 дней"})",
              style = MaterialTheme.typography.titleMedium,
            )
            val barColor = MaterialTheme.colorScheme.primary
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val maxVal = (trendDays.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

            Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
              val count = trendDays.size.coerceAtLeast(1)
              val slotW = size.width / count
              val barW = (slotW * 0.62f).coerceAtMost(28.dp.toPx())
              trendDays.forEachIndexed { idx, (_, value) ->
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                  color = trackColor,
                  topLeft = Offset(x, 0f),
                  size = Size(barW, size.height),
                  cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                if (value > 0) {
                  val barH = (value.toFloat() / maxVal.toFloat()) * size.height
                  drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, size.height - barH),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                  )
                }
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                DateTimeUtils.shortDayLabel(trendDays.first().first, prefs.timezoneId),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                "Пик: $maxVal в день",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                "Сегодня",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      // Calendar Activity Heatmap (12 weeks = 84 days)
      item {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text("Тепловая карта активности (12 недель)", style = MaterialTheme.typography.titleMedium)
            val baseColor = MaterialTheme.colorScheme.primary
            val emptyColor = MaterialTheme.colorScheme.surfaceVariant
            val totalDays = 84
            val maxHeat = (0 until totalDays).maxOfOrNull { logsByDay[today - it] ?: 0 }?.coerceAtLeast(1) ?: 1

            Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
              val cols = 12
              val rows = 7
              val gap = 4.dp.toPx()
              val cellW = (size.width - gap * (cols - 1)) / cols
              val cellH = (size.height - gap * (rows - 1)) / rows
              val cellSide = minOf(cellW, cellH)
              val offsetX = (size.width - (cellSide * cols + gap * (cols - 1))) / 2f

              val startDay = today - (totalDays - 1)
              for (i in 0 until totalDays) {
                val col = i / rows
                val row = i % rows
                val day = startDay + i
                val count = logsByDay[day] ?: 0
                val color =
                  if (count == 0) emptyColor
                  else {
                    val alpha = (0.28f + 0.72f * (count.toFloat() / maxHeat.toFloat())).coerceIn(0.28f, 1f)
                    baseColor.copy(alpha = alpha)
                  }
                drawRoundRect(
                  color = color,
                  topLeft = Offset(offsetX + col * (cellSide + gap), row * (cellSide + gap)),
                  size = Size(cellSide, cellSide),
                  cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
              }
            }
          }
        }
      }

      // Priority Distribution
      item {
        Surface(
          shape = RoundedCornerShape(style.mediumCorner),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text("Распределение по приоритетам", style = MaterialTheme.typography.titleMedium)
            val totalP = priorityCounts.values.sum().coerceAtLeast(1)
            TaskPriority.entries.forEach { p ->
              val count = priorityCounts[p] ?: 0
              Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(p.label, style = MaterialTheme.typography.bodySmall)
                  Text("$count", style = MaterialTheme.typography.labelMedium)
                }
                LinearProgressIndicator(
                  progress = { count.toFloat() / totalP.toFloat() },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                  color = p.uiColor(),
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
              }
            }
          }
        }
      }

      // Breakdown by Categories & Projects
      if (lists.isNotEmpty() || projects.isNotEmpty()) {
        item {
          Surface(
            shape = RoundedCornerShape(style.mediumCorner),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text("По категориям и проектам", style = MaterialTheme.typography.titleMedium)
              lists.forEach { list ->
                val listTasks = nonDeletedTasks.filter { it.task.listId == list.id }
                val done = listTasks.count { it.task.isCompleted }
                if (listTasks.isNotEmpty()) {
                  BreakdownRow(
                    title = list.name,
                    done = done,
                    total = listTasks.size,
                    color = Color(list.colorHex),
                  )
                }
              }
              projects.forEach { proj ->
                val projTasks = nonDeletedTasks.filter { it.task.projectId == proj.id }
                val done = projTasks.count { it.task.isCompleted }
                if (projTasks.isNotEmpty()) {
                  BreakdownRow(
                    title = "Проект: ${proj.name}",
                    done = done,
                    total = projTasks.size,
                    color = Color(proj.colorHex),
                  )
                }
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
private fun KpiBox(label: String, value: String, modifier: Modifier = Modifier) {
  val style = LocalTaskFlowStyle.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(style.mediumCorner),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BreakdownRow(title: String, done: Int, total: Int, color: Color) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(title, style = MaterialTheme.typography.bodySmall)
      Text("$done / $total", style = MaterialTheme.typography.labelSmall)
    }
    LinearProgressIndicator(
      progress = { if (total == 0) 0f else done.toFloat() / total.toFloat() },
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
      color = color,
    )
  }
}
