package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.NoteEntity
import com.example.model.AppPreferences
import com.example.model.TaskPriority
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.AccentPaletteSwatches
import com.example.ui.theme.LocalTaskFlowStyle
import com.example.util.DateTimeUtils

private enum class NoteFilterMode(val label: String) {
  ALL("Все"),
  PINNED("Закреплённые"),
  FAVORITES("Избранные"),
}

@Composable
fun NotesScreen(
  prefs: AppPreferences,
  notes: List<NoteEntity>,
  onSaveNote: (id: Long?, title: String, content: String, colorHex: Long, isPinned: Boolean, isFavorite: Boolean, onSaved: () -> Unit) -> Unit,
  onTogglePin: (Long) -> Unit,
  onToggleFavorite: (Long) -> Unit,
  onDeleteNote: (Long) -> Unit,
  onConvertNoteToTask: (noteId: Long, dueDateEpochDay: Long?, priority: TaskPriority, deleteSourceNote: Boolean) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  var query by remember { mutableStateOf("") }
  var filterMode by remember { mutableStateOf(NoteFilterMode.ALL) }
  var showEditor by remember { mutableStateOf(false) }
  var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
  var deleteTarget by remember { mutableStateOf<NoteEntity?>(null) }
  var convertTarget by remember { mutableStateOf<NoteEntity?>(null) }

  val filteredNotes =
    remember(notes, query, filterMode) {
      val q = query.trim().lowercase()
      notes.filter { note ->
        val modeMatch =
          when (filterMode) {
            NoteFilterMode.ALL -> true
            NoteFilterMode.PINNED -> note.isPinned
            NoteFilterMode.FAVORITES -> note.isFavorite
          }
        val queryMatch =
          q.isEmpty() ||
            note.title.lowercase().contains(q) ||
            note.content.lowercase().contains(q)
        modeMatch && queryMatch
      }
    }

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column {
        Text("Заметки", style = MaterialTheme.typography.headlineMedium)
        Text(
          text = "Отдельный раздел для идей, диктовок и конспектов (${notes.size})",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Button(
        onClick = {
          editingNote = null
          showEditor = true
        },
        modifier = Modifier.testTag("add_note_btn"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Создать")
      }
    }

    OutlinedTextField(
      value = query,
      onValueChange = { query = it },
      placeholder = { Text("Поиск по заголовку и тексту заметок...") },
      leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
      trailingIcon = {
        if (query.isNotEmpty()) {
          IconButton(onClick = { query = "" }) {
            Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
          }
        }
      },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("notes_search_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      NoteFilterMode.entries.forEach { mode ->
        FilterChip(
          selected = filterMode == mode,
          onClick = { filterMode = mode },
          label = { Text(mode.label) },
        )
      }
    }

    if (filteredNotes.isEmpty()) {
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        EmptyStateView(
          title = if (notes.isEmpty()) "Пока нет заметок" else "Ничего не найдено",
          subtitle =
            if (notes.isEmpty())
              "Создавайте текстовые заметки вручную или диктуйте идеи — задачи и заметки хранятся отдельно."
            else "Попробуйте изменить строку поиска или фильтр.",
          showIllustration = false,
          actionLabel = if (notes.isEmpty()) "Создать заметку" else null,
          onAction = {
            editingNote = null
            showEditor = true
          },
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(style.itemSpacing + 2.dp),
      ) {
        items(filteredNotes, key = { it.id }) { note ->
          NoteCard(
            note = note,
            prefs = prefs,
            onClick = {
              editingNote = note
              showEditor = true
            },
            onTogglePin = { onTogglePin(note.id) },
            onToggleFavorite = { onToggleFavorite(note.id) },
            onConvertToTask = { convertTarget = note },
            onDelete = { deleteTarget = note },
          )
        }
      }
    }
  }

  if (showEditor) {
    NoteEditorSheet(
      initialNote = editingNote,
      onSave = { title, content, colorHex, isPinned, isFavorite ->
        onSaveNote(editingNote?.id, title, content, colorHex, isPinned, isFavorite) {
          showEditor = false
        }
      },
      onDismiss = { showEditor = false },
    )
  }

  deleteTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
      title = { Text("Удалить заметку?") },
      text = { Text("Заметка «${target.title}» будет удалена без возможности восстановления.") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteNote(target.id)
            deleteTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("Удалить") }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text("Отмена") }
      },
    )
  }

  convertTarget?.let { note ->
    ConvertNoteToTaskDialog(
      note = note,
      timezoneId = prefs.timezoneId,
      onConfirm = { dueDay, priority, deleteSource ->
        onConvertNoteToTask(note.id, dueDay, priority, deleteSource)
        convertTarget = null
      },
      onDismiss = { convertTarget = null },
    )
  }
}

@Composable
private fun NoteCard(
  note: NoteEntity,
  prefs: AppPreferences,
  onClick: () -> Unit,
  onTogglePin: () -> Unit,
  onToggleFavorite: () -> Unit,
  onConvertToTask: () -> Unit,
  onDelete: () -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val accentColor = Color(note.colorHex)

  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(style.mediumCorner))
        .clickable(onClick = onClick)
        .testTag("note_card_${note.id}"),
    shape = RoundedCornerShape(style.mediumCorner),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.width(6.dp)
            .height(116.dp)
            .background(accentColor)
      )
      Column(
        modifier = Modifier.weight(1f).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = note.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Text(
            text =
              DateTimeUtils.formatTimestamp(
                note.updatedAtMillis,
                prefs.dateFormat,
                prefs.timeFormat,
                prefs.timezoneId,
              ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (note.content.isNotBlank()) {
          Text(
            text = note.content,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTogglePin) {
              Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = if (note.isPinned) "Открепить заметку" else "Закрепить заметку",
                tint =
                  if (note.isPinned) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(onClick = onToggleFavorite) {
              Icon(
                imageVector =
                  if (note.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription =
                  if (note.isFavorite) "Убрать из избранного" else "Добавить в избранное",
                tint =
                  if (note.isFavorite) MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onConvertToTask) {
              Icon(
                imageVector = Icons.Rounded.AddTask,
                contentDescription = "Преобразовать в задачу",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(onClick = onClick) {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Редактировать заметку",
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(onClick = onDelete) {
              Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Удалить заметку",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteEditorSheet(
  initialNote: NoteEntity?,
  onSave: (title: String, content: String, colorHex: Long, isPinned: Boolean, isFavorite: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  var title by remember(initialNote) { mutableStateOf(initialNote?.title ?: "") }
  var content by remember(initialNote) { mutableStateOf(initialNote?.content ?: "") }
  var colorHex by remember(initialNote) { mutableLongStateOf(initialNote?.colorHex ?: 0xFF4F46E5) }
  var isPinned by remember(initialNote) { mutableStateOf(initialNote?.isPinned ?: false) }
  var isFavorite by remember(initialNote) { mutableStateOf(initialNote?.isFavorite ?: false) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = if (initialNote == null) "Новая заметка" else "Редактировать заметку",
        style = MaterialTheme.typography.titleLarge,
      )

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("Заголовок (необязательно)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("note_title_input"),
      )

      OutlinedTextField(
        value = content,
        onValueChange = { content = it },
        label = { Text("Текст заметки") },
        minLines = 4,
        maxLines = 10,
        modifier = Modifier.fillMaxWidth().testTag("note_content_input"),
      )

      Text("Цветовая метка", style = MaterialTheme.typography.labelLarge)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AccentPaletteSwatches.take(6).forEach { hex ->
          Box(
            modifier =
              Modifier.size(32.dp)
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
        Text("Закрепить сверху", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = isPinned, onCheckedChange = { isPinned = it })
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text("В избранное", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = isFavorite, onCheckedChange = { isFavorite = it })
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Отмена") }
        Button(
          onClick = { onSave(title, content, colorHex, isPinned, isFavorite) },
          enabled = title.isNotBlank() || content.isNotBlank(),
          modifier = Modifier.weight(1f).testTag("note_save_btn"),
        ) { Text("Сохранить") }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConvertNoteToTaskDialog(
  note: NoteEntity,
  timezoneId: String,
  onConfirm: (dueDateEpochDay: Long?, priority: TaskPriority, deleteSourceNote: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val today = DateTimeUtils.currentEpochDay(timezoneId)
  var selectedDueDay by remember { mutableStateOf<Long?>(today) }
  var selectedPriority by remember { mutableStateOf(TaskPriority.NORMAL) }
  var deleteSource by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Rounded.AddTask, contentDescription = null) },
    title = { Text("Преобразовать в задачу") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Создать задачу «${note.title}» на основе заметки:", style = MaterialTheme.typography.bodySmall)
        Text("Срок", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedDueDay == null,
            onClick = { selectedDueDay = null },
            label = { Text("Без срока") },
          )
          FilterChip(
            selected = selectedDueDay == today,
            onClick = { selectedDueDay = today },
            label = { Text("Сегодня") },
          )
          FilterChip(
            selected = selectedDueDay == today + 1,
            onClick = { selectedDueDay = today + 1 },
            label = { Text("Завтра") },
          )
        }
        Text("Приоритет", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TaskPriority.entries.forEach { prio ->
            FilterChip(
              selected = selectedPriority == prio,
              onClick = { selectedPriority = prio },
              label = { Text(prio.label) },
            )
          }
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().clickable { deleteSource = !deleteSource },
        ) {
          Checkbox(checked = deleteSource, onCheckedChange = { deleteSource = it })
          Spacer(Modifier.width(4.dp))
          Text("Удалить исходную заметку", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(selectedDueDay, selectedPriority, deleteSource) }) {
        Text("Создать задачу")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
  )
}
