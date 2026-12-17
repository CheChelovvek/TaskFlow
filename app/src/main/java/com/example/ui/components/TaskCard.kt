package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppPreferences
import com.example.model.RecurrenceType
import com.example.model.TaskDisplayStyle
import com.example.model.TaskWithDetails
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
  item: TaskWithDetails,
  prefs: AppPreferences,
  selectionMode: Boolean,
  isSelected: Boolean,
  onToggleComplete: () -> Unit,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  onToggleSelect: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleFavorite: () -> Unit,
  onDuplicate: () -> Unit,
  onRescheduleToday: () -> Unit,
  onRescheduleTomorrow: () -> Unit,
  onArchive: () -> Unit,
  onDelete: () -> Unit,
  onShowHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val style = LocalTaskFlowStyle.current
  val task = item.task
  val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
  val isOverdue = !task.isCompleted && task.dueDateEpochDay != null && task.dueDateEpochDay < today
  val priorityColor = task.priority.uiColor()

  val checkScale by
    animateFloatAsState(
      targetValue = if (task.isCompleted) 1.0f else 0.96f,
      animationSpec =
        if (style.animationsEnabled) spring(dampingRatio = Spring.DampingRatioMediumBouncy)
        else spring(stiffness = Spring.StiffnessHigh),
      label = "task_check_scale",
    )

  val containerColor by
    animateColorAsState(
      targetValue =
        when {
          isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
          style.taskDisplayStyle == TaskDisplayStyle.CARDS -> MaterialTheme.colorScheme.surface
          else -> Color.Transparent
        },
      label = "task_container_color",
    )

  var menuExpanded by remember { mutableStateOf(false) }

  val shape = RoundedCornerShape(style.mediumCorner)
  val cardBorder =
    when {
      isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
      style.taskDisplayStyle == TaskDisplayStyle.CARDS ->
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      else -> null
    }

  val cardContent: @Composable () -> Unit = {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            horizontal =
              if (style.taskDisplayStyle == TaskDisplayStyle.COMPACT_LIST) 6.dp
              else style.cardPadding,
            vertical =
              if (style.taskDisplayStyle == TaskDisplayStyle.COMPACT_LIST) 6.dp
              else (style.cardPadding * 0.8f),
          ),
      verticalAlignment = Alignment.Top,
    ) {
      // Priority edge indicator
      Box(
        modifier =
          Modifier.padding(top = 6.dp, end = 10.dp)
            .width(3.5.dp)
            .height(if (style.taskDisplayStyle == TaskDisplayStyle.COMPACT_LIST) 22.dp else 34.dp)
            .clip(CircleShape)
            .background(if (task.isCompleted) priorityColor.copy(alpha = 0.35f) else priorityColor)
      )

      if (selectionMode) {
        Checkbox(
          checked = isSelected,
          onCheckedChange = { onToggleSelect() },
          modifier = Modifier.testTag("task_select_${task.id}"),
        )
      } else {
        // Custom animated completion toggle with guaranteed 48.dp touch target
        Box(
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .size(28.dp)
              .clip(CircleShape)
              .combinedClickable(onClick = onToggleComplete)
              .testTag("task_checkbox_${task.id}"),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier.size(24.dp)
                .scale(checkScale)
                .clip(CircleShape)
                .background(if (task.isCompleted) priorityColor else Color.Transparent)
                .border(
                  width = 2.dp,
                  color = if (task.isCompleted) priorityColor else priorityColor.copy(alpha = 0.7f),
                  shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (task.isCompleted) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Выполнено",
                tint = Color.White,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.width(6.dp))

      Column(
        modifier =
          Modifier.weight(1f)
            .padding(top = 2.dp)
            .alpha(if (task.isCompleted) 0.62f else 1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = task.title,
            style = MaterialTheme.typography.titleMedium,
            textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
            maxLines = if (style.taskDisplayStyle == TaskDisplayStyle.COMPACT_LIST) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (task.isPinned) {
            Icon(
              imageVector = Icons.Rounded.PushPin,
              contentDescription = "Закреплено",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(15.dp),
            )
          }
          if (task.isFavorite) {
            Icon(
              imageVector = Icons.Rounded.Favorite,
              contentDescription = "Избранное",
              tint = Color(0xFFE11D48),
              modifier = Modifier.size(15.dp),
            )
          }
        }

        if (style.taskDisplayStyle != TaskDisplayStyle.COMPACT_LIST && task.description.isNotBlank()) {
          Text(
            text = task.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // Subtasks progress indicator
        if (item.subtasks.isNotEmpty() && style.taskDisplayStyle != TaskDisplayStyle.COMPACT_LIST) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 2.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Checklist,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LinearProgressIndicator(
              progress = { item.subtaskProgress },
              modifier = Modifier.weight(1f).height(5.dp).clip(CircleShape),
              color = MaterialTheme.colorScheme.primary,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(
              text = "${item.subtaskDone}/${item.subtaskTotal}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Metadata row: date, time, list, project, recurrence, reminders, attachments, tags
        val hasMeta =
          task.dueDateEpochDay != null ||
            item.list != null ||
            item.project != null ||
            task.recurrenceType != RecurrenceType.NONE ||
            item.reminders.isNotEmpty() ||
            item.attachments.isNotEmpty() ||
            (style.taskDisplayStyle != TaskDisplayStyle.COMPACT_LIST && item.tags.isNotEmpty())

        if (hasMeta) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 2.dp),
          ) {
            if (task.dueDateEpochDay != null) {
              val dateLabel =
                DateTimeUtils.formatEpochDay(
                  task.dueDateEpochDay,
                  prefs.dateFormat,
                  prefs.timezoneId,
                )
              val timePart =
                task.dueTimeMinutes?.let { " · ${DateTimeUtils.formatTimeMinutes(it, prefs.timeFormat)}" }
                  ?: ""
              MetaPill(
                text = dateLabel + timePart,
                icon = Icons.Rounded.Schedule,
                tint = if (isOverdue) DangerRed else MaterialTheme.colorScheme.primary,
                background =
                  if (isOverdue) DangerRed.copy(alpha = 0.12f)
                  else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
              )
            }

            item.list?.let { list ->
              val c = Color(list.colorHex)
              MetaPill(
                text = list.name,
                icon = IconCatalog.iconForKey(list.iconKey),
                tint = c,
                background = c.copy(alpha = 0.12f),
              )
            }

            item.project?.let { proj ->
              val c = Color(proj.colorHex)
              MetaPill(
                text = proj.name,
                icon = null,
                tint = c,
                background = c.copy(alpha = 0.12f),
              )
            }

            if (task.recurrenceType != RecurrenceType.NONE) {
              MetaPill(
                text =
                  if (task.recurrenceType == RecurrenceType.CUSTOM)
                    "Каждые ${task.recurrenceIntervalDays} дн."
                  else task.recurrenceType.label,
                icon = Icons.Rounded.Repeat,
                tint = MaterialTheme.colorScheme.secondary,
                background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
              )
            }

            if (item.reminders.isNotEmpty()) {
              MetaPill(
                text = "${item.reminders.size}",
                icon = Icons.Rounded.NotificationsActive,
                tint = MaterialTheme.colorScheme.tertiary,
                background = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
              )
            }

            if (item.attachments.isNotEmpty()) {
              MetaPill(
                text = "${item.attachments.size}",
                icon = Icons.Rounded.AttachFile,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                background = MaterialTheme.colorScheme.surfaceVariant,
              )
            }

            if (style.taskDisplayStyle != TaskDisplayStyle.COMPACT_LIST) {
              item.tags.forEach { tag ->
                val tc = Color(tag.colorHex)
                MetaPill(
                  text = "#${tag.name}",
                  icon = null,
                  tint = tc,
                  background = tc.copy(alpha = 0.12f),
                )
              }
            }
          }
        }
      }

      if (!selectionMode) {
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.testTag("task_menu_${task.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "Действия с задачей",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }

          DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
          ) {
            DropdownMenuItem(
              text = { Text("Редактировать") },
              leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onClick()
              },
            )
            DropdownMenuItem(
              text = { Text(if (task.isPinned) "Открепить" else "Закрепить на главной") },
              leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onTogglePin()
              },
            )
            DropdownMenuItem(
              text = { Text(if (task.isFavorite) "Убрать из избранного" else "В избранное") },
              leadingIcon = { Icon(Icons.Outlined.FavoriteBorder, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onToggleFavorite()
              },
            )
            DropdownMenuItem(
              text = { Text("Перенести на сегодня") },
              leadingIcon = { Icon(Icons.Outlined.Event, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRescheduleToday()
              },
            )
            DropdownMenuItem(
              text = { Text("Перенести на завтра") },
              leadingIcon = { Icon(Icons.Outlined.Event, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onRescheduleTomorrow()
              },
            )
            DropdownMenuItem(
              text = { Text("Дублировать") },
              leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onDuplicate()
              },
            )
            DropdownMenuItem(
              text = { Text("История изменений") },
              leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onShowHistory()
              },
            )
            HorizontalDivider()
            DropdownMenuItem(
              text = { Text(if (task.isArchived) "Вернуть из архива" else "В архив") },
              leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
              onClick = {
                menuExpanded = false
                onArchive()
              },
            )
            DropdownMenuItem(
              text = { Text("Удалить в корзину", color = MaterialTheme.colorScheme.error) },
              leadingIcon = {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.error,
                )
              },
              onClick = {
                menuExpanded = false
                onDelete()
              },
            )
          }
        }
      }
    }
  }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .combinedClickable(
          onClick = if (selectionMode) onToggleSelect else onClick,
          onLongClick = onLongClick,
        )
        .testTag("task_card_${task.id}"),
    shape = shape,
    color = containerColor,
    border = cardBorder,
    tonalElevation = if (style.taskDisplayStyle == TaskDisplayStyle.CARDS) 1.dp else 0.dp,
  ) {
    Column {
      cardContent()
      if (style.taskDisplayStyle != TaskDisplayStyle.CARDS) {
        HorizontalDivider(
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
          thickness = 0.75.dp,
        )
      }
    }
  }
}

@Composable
private fun MetaPill(
  text: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector?,
  tint: Color,
  background: Color,
) {
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(8.dp))
        .background(background)
        .padding(horizontal = 7.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(12.dp),
      )
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
