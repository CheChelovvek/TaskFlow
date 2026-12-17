package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.TaskListEntity
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils

@Composable
fun BulkSelectionBar(
  selectedCount: Int,
  lists: List<TaskListEntity>,
  timezoneId: String,
  onSelectAll: () -> Unit,
  onClearSelection: () -> Unit,
  onCompleteSelected: () -> Unit,
  onSetPriority: (TaskPriority) -> Unit,
  onMoveToList: (Long?) -> Unit,
  onReschedule: (Long?) -> Unit,
  onDeleteSelected: () -> Unit,
) {
  var showPriorityMenu by remember { mutableStateOf(false) }
  var showListMenu by remember { mutableStateOf(false) }
  var showDateMenu by remember { mutableStateOf(false) }

  AnimatedVisibility(visible = selectedCount > 0) {
    Surface(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      tonalElevation = 4.dp,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onClearSelection, modifier = Modifier.testTag("bulk_clear")) {
            Icon(Icons.Rounded.Close, contentDescription = "Снять выделение")
          }
          Text(
            text = "Выбрано: $selectedCount",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(onClick = onSelectAll, modifier = Modifier.testTag("bulk_select_all")) {
            Icon(Icons.Rounded.SelectAll, contentDescription = "Выбрать все")
          }
          IconButton(onClick = onCompleteSelected, modifier = Modifier.testTag("bulk_complete")) {
            Icon(Icons.Rounded.DoneAll, contentDescription = "Завершить выбранные")
          }

          Box {
            IconButton(onClick = { showPriorityMenu = true }, modifier = Modifier.testTag("bulk_priority")) {
              Icon(Icons.Rounded.Flag, contentDescription = "Приоритет")
            }
            DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
              TaskPriority.entries.forEach { p ->
                DropdownMenuItem(
                  text = { Text(p.label, color = p.uiColor()) },
                  onClick = {
                    showPriorityMenu = false
                    onSetPriority(p)
                  },
                )
              }
            }
          }

          Box {
            IconButton(onClick = { showListMenu = true }, modifier = Modifier.testTag("bulk_move")) {
              Icon(Icons.Rounded.DriveFileMove, contentDescription = "Переместить в список")
            }
            DropdownMenu(expanded = showListMenu, onDismissRequest = { showListMenu = false }) {
              DropdownMenuItem(
                text = { Text("Без списка") },
                onClick = {
                  showListMenu = false
                  onMoveToList(null)
                },
              )
              lists.forEach { list ->
                DropdownMenuItem(
                  text = { Text(list.name) },
                  onClick = {
                    showListMenu = false
                    onMoveToList(list.id)
                  },
                )
              }
            }
          }

          Box {
            IconButton(onClick = { showDateMenu = true }, modifier = Modifier.testTag("bulk_date")) {
              Icon(Icons.Rounded.Event, contentDescription = "Перенести дату")
            }
            DropdownMenu(expanded = showDateMenu, onDismissRequest = { showDateMenu = false }) {
              val today = DateTimeUtils.currentEpochDay(timezoneId)
              DropdownMenuItem(
                text = { Text("Сегодня") },
                onClick = {
                  showDateMenu = false
                  onReschedule(today)
                },
              )
              DropdownMenuItem(
                text = { Text("Завтра") },
                onClick = {
                  showDateMenu = false
                  onReschedule(today + 1)
                },
              )
              DropdownMenuItem(
                text = { Text("Через неделю") },
                onClick = {
                  showDateMenu = false
                  onReschedule(today + 7)
                },
              )
              DropdownMenuItem(
                text = { Text("Убрать срок") },
                onClick = {
                  showDateMenu = false
                  onReschedule(null)
                },
              )
            }
          }

          IconButton(onClick = onDeleteSelected, modifier = Modifier.testTag("bulk_delete")) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = "Удалить выбранные",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        }
      }
    }
  }
}
