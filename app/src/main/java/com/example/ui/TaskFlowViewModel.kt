package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.TaskFlowApplication
import com.example.ai.AiActionStatus
import com.example.ai.AiChatMessage
import com.example.ai.AiContextSnapshot
import com.example.ai.AiTurnRole
import com.example.ai.VoiceInputManager
import com.example.ai.VoiceInputState
import com.example.ai.VoiceOption
import com.example.ai.VoiceOutputManager
import com.example.data.backup.BackupPreview
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.SmartFilterSerializer
import com.example.data.db.AiCommandHistoryEntity
import com.example.data.db.CompletionLogEntity
import com.example.data.db.NoteEntity
import com.example.data.db.ProjectEntity
import com.example.data.db.SmartListEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskListEntity
import com.example.data.repository.TaskSaveRequest
import com.example.data.sync.SyncState
import com.example.model.AppPreferences
import com.example.model.DateFilterOption
import com.example.model.NavDestination
import com.example.model.SmartFilterConfig
import com.example.model.StatusFilterOption
import com.example.model.TaskPriority
import com.example.model.TaskSortOrder
import com.example.model.TaskWithDetails
import com.example.model.UndoableAction
import com.example.util.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiFeedback(
  val message: String,
  val canUndo: Boolean = false,
  val isError: Boolean = false,
)

class TaskFlowViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as TaskFlowApplication
  private val repo = app.taskRepository
  private val settingsRepo = app.settingsRepository
  private val syncEngine = app.syncEngine
  private val aiRepo = app.taskAiRepository
  private val voiceInput = VoiceInputManager(application)
  private val voiceOutput = VoiceOutputManager(application)

  val preferences: StateFlow<AppPreferences> =
    settingsRepo.preferencesFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = AppPreferences(),
    )

  val allTasks: StateFlow<List<TaskWithDetails>> =
    repo.allTasksWithDetails.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val lists: StateFlow<List<TaskListEntity>> =
    repo.allLists.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val projects: StateFlow<List<ProjectEntity>> =
    repo.allProjects.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val tags: StateFlow<List<TagEntity>> =
    repo.allTags.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val smartLists: StateFlow<List<SmartListEntity>> =
    repo.allSmartLists.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val notes: StateFlow<List<NoteEntity>> =
    repo.allNotes.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val aiCommandHistory: StateFlow<List<AiCommandHistoryEntity>> =
    repo.aiCommandHistory.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val voiceInputState: StateFlow<VoiceInputState> = voiceInput.state
  val isAiSpeaking: StateFlow<Boolean> = voiceOutput.isSpeaking
  val availableVoices: StateFlow<List<VoiceOption>> = voiceOutput.availableVoices

  fun isAiConfigured(prefs: AppPreferences): Boolean = aiRepo.isConfiguredForKey(prefs.geminiApiKey)

  fun aiStatusNotice(prefs: AppPreferences): String =
    if (isAiConfigured(prefs)) {
      "TaskFlow AI подключён напрямую к Gemini API (без Firebase)."
    } else {
      aiRepo.statusNotice
    }

  private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
  val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

  private val _aiProcessing = MutableStateFlow(false)
  val aiProcessing: StateFlow<Boolean> = _aiProcessing.asStateFlow()

  private val _aiDraftInput = MutableStateFlow("")
  val aiDraftInput: StateFlow<String> = _aiDraftInput.asStateFlow()

  private val _aiLastWasVoice = MutableStateFlow(false)
  val aiLastWasVoice: StateFlow<Boolean> = _aiLastWasVoice.asStateFlow()

  private var lastAiTaskId: Long? = null
  private var lastAiTaskTitle: String? = null
  private var lastAiNoteId: Long? = null
  private var lastAiNoteTitle: String? = null

  val completionLogs: StateFlow<List<CompletionLogEntity>> =
    repo.allCompletionLogs.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val syncState: StateFlow<SyncState> =
    syncEngine.syncState.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = SyncState(),
    )

  private val _currentDestination = MutableStateFlow(NavDestination.HOME)
  val currentDestination: StateFlow<NavDestination> = _currentDestination.asStateFlow()

  private val _activeListId = MutableStateFlow<Long?>(null)
  val activeListId: StateFlow<Long?> = _activeListId.asStateFlow()

  private val _activeProjectId = MutableStateFlow<Long?>(null)
  val activeProjectId: StateFlow<Long?> = _activeProjectId.asStateFlow()

  private val _activeSmartListId = MutableStateFlow<Long?>(null)
  val activeSmartListId: StateFlow<Long?> = _activeSmartListId.asStateFlow()

  private val _selectedTaskIds = MutableStateFlow<Set<Long>>(emptySet())
  val selectedTaskIds: StateFlow<Set<Long>> = _selectedTaskIds.asStateFlow()

  private val _undoStack = MutableStateFlow<List<UndoableAction>>(emptyList())
  val undoStack: StateFlow<List<UndoableAction>> = _undoStack.asStateFlow()

  private val _searchFilter = MutableStateFlow(SmartFilterConfig())
  val searchFilter: StateFlow<SmartFilterConfig> = _searchFilter.asStateFlow()

  private val _backupPreview = MutableStateFlow<BackupPreview?>(null)
  val backupPreview: StateFlow<BackupPreview?> = _backupPreview.asStateFlow()

  private val _feedback = MutableSharedFlow<UiFeedback>(extraBufferCapacity = 8)
  val feedback = _feedback.asSharedFlow()

  private var restoredInitialRoute = false

  init {
    viewModelScope.launch {
      val prefs = settingsRepo.preferencesFlow.first()
      if (!restoredInitialRoute) {
        restoredInitialRoute = true
        val restored =
          NavDestination.entries.firstOrNull { it.route == prefs.lastSelectedRoute }
            ?: NavDestination.HOME
        _currentDestination.value = restored
      }
    }
    viewModelScope.launch {
      voiceInput.state.collect { vState ->
        val spoken = vState.finalTranscript
        if (!spoken.isNullOrBlank()) {
          voiceInput.consumeFinalTranscript()
          _aiLastWasVoice.value = true
          if (preferences.value.aiShowTranscriptBeforeSend) {
            _aiDraftInput.value = spoken
          } else {
            submitAiPrompt(spoken, isVoice = true)
          }
        }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    voiceInput.destroy()
    voiceOutput.shutdown()
  }

  fun navigateTo(destination: NavDestination) {
    _currentDestination.value = destination
    if (destination != NavDestination.LISTS) _activeListId.value = null
    if (destination != NavDestination.PROJECTS) _activeProjectId.value = null
    if (destination != NavDestination.SMART_LISTS) _activeSmartListId.value = null
    clearSelection()
    viewModelScope.launch {
      settingsRepo.updatePreferences { it.copy(lastSelectedRoute = destination.route) }
    }
  }

  fun openListDetail(listId: Long?) {
    _activeListId.value = listId
    navigateTo(NavDestination.LISTS)
  }

  fun openProjectDetail(projectId: Long?) {
    _activeProjectId.value = projectId
    navigateTo(NavDestination.PROJECTS)
  }

  fun openSmartList(smartListId: Long?) {
    _activeSmartListId.value = smartListId
    navigateTo(NavDestination.SMART_LISTS)
  }

  // --- Settings Updates ---
  fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
    viewModelScope.launch { settingsRepo.updatePreferences(transform) }
  }

  fun resetSettingsToDefaults() {
    viewModelScope.launch {
      settingsRepo.resetToDefaults()
      emitFeedback("Настройки сброшены по умолчанию")
    }
  }

  fun toggleDemoMode(enabled: Boolean) {
    viewModelScope.launch {
      repo.setDemoMode(enabled)
      emitFeedback(if (enabled) "Демо-режим включён" else "Демо-данные очищены")
    }
  }

  fun requestCloudSync() {
    viewModelScope.launch {
      val res = syncEngine.requestSync()
      emitFeedback(
        message = res.exceptionOrNull()?.message ?: "Синхронизация выполнена",
        isError = res.isFailure,
      )
    }
  }

  // --- Task Actions ---
  fun quickAddTask(
    title: String,
    dueDateEpochDay: Long? = null,
    listId: Long? = null,
    projectId: Long? = null,
    priority: TaskPriority = TaskPriority.NORMAL,
    isFavorite: Boolean = false,
  ) {
    viewModelScope.launch {
      val result = repo.quickAddTask(title, dueDateEpochDay, listId, projectId, priority, isFavorite)
      result.onSuccess { emitFeedback("Задача добавлена") }
        .onFailure { emitFeedback(it.message ?: "Не удалось создать задачу", isError = true) }
    }
  }

  fun saveTask(request: TaskSaveRequest, onSaved: () -> Unit = {}) {
    viewModelScope.launch {
      val result = repo.saveTask(request)
      result.onSuccess {
        emitFeedback(if (request.existingId != null) "Задача обновлена" else "Задача создана")
        onSaved()
      }.onFailure {
        emitFeedback(it.message ?: "Ошибка сохранения задачи", isError = true)
      }
    }
  }

  fun toggleTaskCompletion(taskId: Long) {
    viewModelScope.launch {
      repo.toggleTaskCompletion(taskId)
        .onSuccess { action ->
          _undoStack.value = _undoStack.value + action
          val msg =
            if (!action.previousCompleted) "Задача выполнена" else "Задача возвращена в работу"
          emitFeedback(msg, canUndo = true)
        }
        .onFailure { emitFeedback(it.message ?: "Ошибка обновления", isError = true) }
    }
  }

  fun toggleSubtask(subtask: SubtaskEntity) {
    viewModelScope.launch { repo.toggleSubtask(subtask) }
  }

  fun togglePin(taskId: Long) {
    viewModelScope.launch { repo.togglePin(taskId) }
  }

  fun toggleFavorite(taskId: Long) {
    viewModelScope.launch { repo.toggleFavorite(taskId) }
  }

  fun rescheduleTask(taskId: Long, newEpochDay: Long?, newTimeMinutes: Int? = null) {
    viewModelScope.launch {
      repo.rescheduleTask(taskId, newEpochDay, newTimeMinutes)
        .onSuccess { action ->
          _undoStack.value = _undoStack.value + action
          emitFeedback("Дата задачи обновлена", canUndo = true)
        }
    }
  }

  fun archiveTask(taskId: Long, archive: Boolean) {
    viewModelScope.launch {
      repo.archiveTask(taskId, archive).onSuccess { action ->
        _undoStack.value = _undoStack.value + action
        emitFeedback(
          if (archive) "Перемещено в архив" else "Восстановлено из архива",
          canUndo = true,
        )
      }
    }
  }

  fun moveToTrash(taskId: Long) {
    viewModelScope.launch {
      repo.moveToTrash(taskId).onSuccess { action ->
        _undoStack.value = _undoStack.value + action
        emitFeedback("Перемещено в корзину", canUndo = true)
      }
    }
  }

  fun restoreFromTrash(taskId: Long) {
    viewModelScope.launch {
      repo.restoreFromTrash(taskId)
      emitFeedback("Задача восстановлена")
    }
  }

  fun deletePermanently(taskId: Long) {
    viewModelScope.launch {
      repo.deletePermanently(taskId)
      emitFeedback("Задача удалена навсегда")
    }
  }

  fun emptyTrash() {
    viewModelScope.launch {
      repo.emptyTrash()
      emitFeedback("Корзина очищена")
    }
  }

  fun duplicateTask(taskId: Long) {
    viewModelScope.launch {
      repo.duplicateTask(taskId)
        .onSuccess { emitFeedback("Задача дублирована") }
        .onFailure { emitFeedback("Ошибка дублирования", isError = true) }
    }
  }

  fun undoLastAction() {
    val stack = _undoStack.value
    val last = stack.lastOrNull() ?: return
    _undoStack.value = stack.dropLast(1)
    viewModelScope.launch {
      repo.undoAction(last)
      emitFeedback("Действие отменено")
    }
  }

  // --- Bulk Selection ---
  fun toggleTaskSelection(taskId: Long) {
    val current = _selectedTaskIds.value
    _selectedTaskIds.value = if (taskId in current) current - taskId else current + taskId
  }

  fun selectAll(ids: Collection<Long>) {
    _selectedTaskIds.value = ids.toSet()
  }

  fun clearSelection() {
    _selectedTaskIds.value = emptySet()
  }

  fun bulkComplete(completed: Boolean) {
    val ids = _selectedTaskIds.value
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repo.bulkComplete(ids, completed)
      clearSelection()
      emitFeedback("Обновлено задач: ${ids.size}")
    }
  }

  fun bulkSetPriority(priority: TaskPriority) {
    val ids = _selectedTaskIds.value
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repo.bulkSetPriority(ids, priority)
      clearSelection()
      emitFeedback("Приоритет обновлён")
    }
  }

  fun bulkMoveToList(listId: Long?) {
    val ids = _selectedTaskIds.value
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repo.bulkMoveToList(ids, listId)
      clearSelection()
      emitFeedback("Задачи перемещены")
    }
  }

  fun bulkReschedule(epochDay: Long?) {
    val ids = _selectedTaskIds.value
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repo.bulkReschedule(ids, epochDay)
      clearSelection()
      emitFeedback("Дата обновлена для выбранных задач")
    }
  }

  fun bulkTrash() {
    val ids = _selectedTaskIds.value
    if (ids.isEmpty()) return
    viewModelScope.launch {
      repo.bulkTrash(ids)
      clearSelection()
      emitFeedback("Задачи удалены в корзину")
    }
  }

  // --- Lists, Projects, Tags, Smart Lists ---
  fun saveList(
    id: Long? = null,
    name: String,
    iconKey: String,
    colorHex: Long,
    isPinned: Boolean,
    isHidden: Boolean,
    notificationsEnabled: Boolean,
  ) {
    viewModelScope.launch {
      if (name.isBlank()) {
        emitFeedback("Введите название списка", isError = true)
        return@launch
      }
      repo.saveList(id, name, iconKey, colorHex, isPinned, isHidden, notificationsEnabled)
      emitFeedback(if (id == null) "Список создан" else "Список обновлён")
    }
  }

  fun moveListOrder(listId: Long, delta: Int) {
    viewModelScope.launch { repo.moveListOrder(listId, delta) }
  }

  fun duplicateList(listId: Long) {
    viewModelScope.launch {
      repo.duplicateList(listId)
      emitFeedback("Список дублирован")
    }
  }

  fun deleteList(listId: Long) {
    viewModelScope.launch {
      if (_activeListId.value == listId) _activeListId.value = null
      repo.deleteList(listId)
      emitFeedback("Список удалён")
    }
  }

  fun saveProject(
    id: Long? = null,
    name: String,
    description: String,
    colorHex: Long,
    deadlineEpochDay: Long?,
    isPinned: Boolean,
    isArchived: Boolean = false,
  ) {
    viewModelScope.launch {
      if (name.isBlank()) {
        emitFeedback("Введите название проекта", isError = true)
        return@launch
      }
      repo.saveProject(id, name, description, colorHex, deadlineEpochDay, isPinned, isArchived)
      emitFeedback(if (id == null) "Проект создан" else "Проект обновлён")
    }
  }

  fun duplicateProject(projectId: Long) {
    viewModelScope.launch {
      repo.duplicateProject(projectId)
      emitFeedback("Проект дублирован")
    }
  }

  fun deleteProject(projectId: Long) {
    viewModelScope.launch {
      if (_activeProjectId.value == projectId) _activeProjectId.value = null
      repo.deleteProject(projectId)
      emitFeedback("Проект удалён")
    }
  }

  fun createTag(name: String, colorHex: Long) {
    viewModelScope.launch {
      if (name.isBlank()) return@launch
      repo.saveTag(name = name, colorHex = colorHex)
      emitFeedback("Тег \"$name\" добавлен")
    }
  }

  fun deleteTag(tagId: Long) {
    viewModelScope.launch { repo.deleteTag(tagId) }
  }

  fun updateSearchFilter(transform: (SmartFilterConfig) -> SmartFilterConfig) {
    _searchFilter.value = transform(_searchFilter.value)
  }

  fun saveCurrentFilterAsSmartList(name: String, iconKey: String, colorHex: Long) {
    viewModelScope.launch {
      if (name.isBlank()) {
        emitFeedback("Введите название умного списка", isError = true)
        return@launch
      }
      repo.saveSmartList(name, iconKey, colorHex, _searchFilter.value)
      emitFeedback("Умный список сохранён")
    }
  }

  fun deleteSmartList(id: Long) {
    viewModelScope.launch {
      if (_activeSmartListId.value == id) _activeSmartListId.value = null
      repo.deleteSmartList(id)
      emitFeedback("Умный список удалён")
    }
  }

  // --- Backup Export & Import via Android SAF ---
  fun exportBackupToUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      try {
        val json = withContext(Dispatchers.IO) { repo.exportBackupJson() }
        withContext(Dispatchers.IO) {
          context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toByteArray(Charsets.UTF_8))
          } ?: error("Не удалось открыть файл для записи")
        }
        emitFeedback("Резервная копия успешно сохранена")
      } catch (e: Exception) {
        emitFeedback("Ошибка экспорта: ${e.message ?: "неизвестно"}", isError = true)
      }
    }
  }

  fun inspectBackupFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      try {
        val raw =
          withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
              ?: error("Не удалось прочитать файл")
          }
        when (val validation = repo.validateBackupJson(raw)) {
          is BackupValidationResult.Valid -> _backupPreview.value = validation.preview
          is BackupValidationResult.Invalid -> emitFeedback(validation.reason, isError = true)
        }
      } catch (e: Exception) {
        emitFeedback("Ошибка чтения файла: ${e.message ?: "неизвестно"}", isError = true)
      }
    }
  }

  fun confirmRestoreBackup() {
    val preview = _backupPreview.value ?: return
    viewModelScope.launch {
      try {
        repo.restoreBackup(preview.payload)
        _backupPreview.value = null
        emitFeedback("Данные восстановлены (${preview.tasksCount} задач)")
      } catch (e: Exception) {
        emitFeedback("Ошибка восстановления: ${e.message ?: "неизвестно"}", isError = true)
      }
    }
  }

  fun dismissBackupPreview() {
    _backupPreview.value = null
  }

  fun resolveFileName(context: Context, uri: Uri): String {
    var name = "Вложение"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (idx >= 0 && cursor.moveToFirst()) {
        name = cursor.getString(idx) ?: name
      }
    }
    return name
  }

  // --- Shared Filtering & Sorting Engine ---
  fun filterAndSort(
    source: List<TaskWithDetails>,
    config: SmartFilterConfig,
    prefs: AppPreferences,
  ): List<TaskWithDetails> {
    val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
    val q = config.query.trim().lowercase()

    val filtered =
      source.filter { item ->
        val t = item.task
        if (t.isDeleted || t.isArchived) return@filter false

        val statusMatch =
          when (config.statusFilter) {
            StatusFilterOption.ACTIVE -> !t.isCompleted
            StatusFilterOption.COMPLETED -> t.isCompleted
            StatusFilterOption.ALL -> true
          }
        if (!statusMatch) return@filter false

        if (config.onlyFavorites && !t.isFavorite) return@filter false
        if (config.onlyWithReminders && item.reminders.isEmpty()) return@filter false
        if (config.priorities.isNotEmpty() && t.priority !in config.priorities) return@filter false
        if (config.listIds.isNotEmpty() && t.listId !in config.listIds) return@filter false
        if (config.projectIds.isNotEmpty() && t.projectId !in config.projectIds) return@filter false
        if (config.tagIds.isNotEmpty() && item.tags.none { it.id in config.tagIds }) return@filter false

        val dateMatch =
          when (config.dateFilter) {
            DateFilterOption.ALL -> true
            DateFilterOption.TODAY -> t.dueDateEpochDay == today
            DateFilterOption.TOMORROW -> t.dueDateEpochDay == today + 1
            DateFilterOption.THIS_WEEK ->
              t.dueDateEpochDay != null && t.dueDateEpochDay in today..(today + 6)
            DateFilterOption.OVERDUE ->
              !t.isCompleted && t.dueDateEpochDay != null && t.dueDateEpochDay < today
            DateFilterOption.NO_DATE -> t.dueDateEpochDay == null
          }
        if (!dateMatch) return@filter false

        if (q.isNotEmpty()) {
          val matchesText =
            t.title.lowercase().contains(q) ||
              t.description.lowercase().contains(q) ||
              t.notes.lowercase().contains(q) ||
              (item.list?.name?.lowercase()?.contains(q) == true) ||
              (item.project?.name?.lowercase()?.contains(q) == true) ||
              item.tags.any { it.name.lowercase().contains(q) } ||
              item.subtasks.any { it.title.lowercase().contains(q) }
          if (!matchesText) return@filter false
        }

        true
      }

    return sortTasks(filtered, config.sortOrder)
  }

  fun sortTasks(
    tasks: List<TaskWithDetails>,
    sortOrder: TaskSortOrder,
  ): List<TaskWithDetails> {
    return when (sortOrder) {
      TaskSortOrder.DUE_DATE ->
        tasks.sortedWith(
          compareBy<TaskWithDetails> { it.task.isCompleted }
            .thenByDescending { it.task.isPinned }
            .thenBy { it.task.dueDateEpochDay ?: Long.MAX_VALUE }
            .thenBy { it.task.dueTimeMinutes ?: Int.MAX_VALUE }
            .thenByDescending { it.task.priority.weight }
        )
      TaskSortOrder.PRIORITY ->
        tasks.sortedWith(
          compareBy<TaskWithDetails> { it.task.isCompleted }
            .thenByDescending { it.task.priority.weight }
            .thenBy { it.task.dueDateEpochDay ?: Long.MAX_VALUE }
        )
      TaskSortOrder.CREATED_AT ->
        tasks.sortedWith(
          compareBy<TaskWithDetails> { it.task.isCompleted }
            .thenByDescending { it.task.createdAtMillis }
        )
      TaskSortOrder.ALPHABETICAL ->
        tasks.sortedWith(
          compareBy<TaskWithDetails> { it.task.isCompleted }
            .thenBy { it.task.title.lowercase() }
        )
      TaskSortOrder.MANUAL ->
        tasks.sortedWith(
          compareBy<TaskWithDetails> { it.task.isCompleted }
            .thenBy { it.task.sortOrder }
            .thenByDescending { it.task.createdAtMillis }
        )
    }
  }

  // --- Notes Operations ---
  fun saveNote(
    id: Long? = null,
    title: String,
    content: String,
    colorHex: Long = 0xFF4F46E5,
    isPinned: Boolean = false,
    isFavorite: Boolean = false,
    onSaved: () -> Unit = {},
  ) {
    viewModelScope.launch {
      repo.saveNote(id, title, content, colorHex, isPinned, isFavorite)
        .onSuccess {
          emitFeedback(if (id == null) "Заметка создана" else "Заметка обновлена")
          onSaved()
        }
        .onFailure { emitFeedback(it.message ?: "Ошибка сохранения заметки", isError = true) }
    }
  }

  fun toggleNotePin(noteId: Long) {
    viewModelScope.launch { repo.toggleNotePin(noteId) }
  }

  fun toggleNoteFavorite(noteId: Long) {
    viewModelScope.launch { repo.toggleNoteFavorite(noteId) }
  }

  fun deleteNote(noteId: Long) {
    viewModelScope.launch {
      repo.deleteNote(noteId)
      emitFeedback("Заметка удалена")
    }
  }

  fun convertNoteToTask(
    noteId: Long,
    dueDateEpochDay: Long?,
    priority: TaskPriority,
    deleteSourceNote: Boolean,
  ) {
    viewModelScope.launch {
      repo.convertNoteToTask(noteId, dueDateEpochDay, priority, deleteSourceNote)
        .onSuccess { emitFeedback("Создана задача из заметки") }
        .onFailure { emitFeedback(it.message ?: "Не удалось преобразовать заметку", isError = true) }
    }
  }

  // --- TaskFlow AI & Voice Controls ---
  fun updateAiDraftInput(text: String) {
    _aiDraftInput.value = text
    if (text.isBlank()) _aiLastWasVoice.value = false
  }

  fun hasRecordAudioPermission(): Boolean = voiceInput.hasRecordPermission()

  fun startVoiceListening() {
    if (!preferences.value.aiEnabled) {
      emitFeedback("Голосовой помощник отключён в настройках", isError = true)
      return
    }
    voiceOutput.stop()
    voiceInput.clearError()
    voiceInput.startListening(preferences.value.aiLanguageTag)
  }

  fun stopVoiceListening() {
    voiceInput.stopListening()
  }

  fun cancelVoiceListening() {
    voiceInput.cancelListening()
  }

  fun clearVoiceError() {
    voiceInput.clearError()
  }

  fun speakAiText(text: String) {
    val prefs = preferences.value
    voiceOutput.refreshVoices()
    voiceOutput.speak(
      text = text,
      languageTag = prefs.aiLanguageTag,
      voiceName = prefs.aiVoiceName,
      speechRate = prefs.aiSpeechRate,
      volume = prefs.aiVolume,
    )
  }

  fun testAiVoiceSample() {
    speakAiText("Привет! Это проверка голоса помощника TaskFlow AI.")
  }

  fun stopAiSpeaking() {
    voiceOutput.stop()
  }

  fun startNewAiConversation() {
    voiceOutput.stop()
    voiceInput.cancelListening()
    _aiMessages.value = emptyList()
    _aiDraftInput.value = ""
    _aiLastWasVoice.value = false
    lastAiTaskId = null
    lastAiTaskTitle = null
    lastAiNoteId = null
    lastAiNoteTitle = null
  }

  private fun buildAiContextSnapshot(prefs: AppPreferences): AiContextSnapshot {
    val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
    val active = allTasks.value.filter { !it.task.isDeleted && !it.task.isArchived }
    return AiContextSnapshot(
      userName = prefs.userName,
      activeTasksCount = active.count { !it.task.isCompleted },
      todayTasksCount = active.count { it.task.dueDateEpochDay == today && !it.task.isCompleted },
      overdueTasksCount =
        active.count {
          !it.task.isCompleted &&
            it.task.dueDateEpochDay != null &&
            it.task.dueDateEpochDay < today
        },
      notesCount = notes.value.size,
      listsCount = lists.value.size,
      projectsCount = projects.value.size,
      timezoneId = prefs.timezoneId,
      confirmDestructiveActions = prefs.aiConfirmDestructiveActions,
      previewSimpleCommands = prefs.aiPreviewSimpleCommands,
      lastTaskId = lastAiTaskId,
      lastTaskTitle = lastAiTaskTitle,
      lastNoteId = lastAiNoteId,
      lastNoteTitle = lastAiNoteTitle,
      userApiKey = prefs.geminiApiKey,
    )
  }

  fun submitAiPrompt(rawText: String = _aiDraftInput.value, isVoice: Boolean = _aiLastWasVoice.value) {
    val prompt = rawText.trim()
    if (prompt.isEmpty() || _aiProcessing.value) return
    val prefs = preferences.value
    if (!prefs.aiEnabled) {
      emitFeedback("Включите TaskFlow AI в настройках", isError = true)
      return
    }

    _aiDraftInput.value = ""
    _aiLastWasVoice.value = false

    val userMessage =
      AiChatMessage(
        role = AiTurnRole.USER,
        text = prompt,
        isVoiceInput = isVoice,
      )
    val historyBefore = _aiMessages.value
    _aiMessages.value = historyBefore + userMessage
    _aiProcessing.value = true

    viewModelScope.launch {
      try {
        val contextSnapshot = buildAiContextSnapshot(prefs)
        val reply = aiRepo.processPrompt(prompt, historyBefore, contextSnapshot)
        if (reply.updatedLastTaskId != null) {
          lastAiTaskId = reply.updatedLastTaskId
          lastAiTaskTitle = reply.updatedLastTaskTitle
        }
        if (reply.updatedLastNoteId != null) {
          lastAiNoteId = reply.updatedLastNoteId
          lastAiNoteTitle = reply.updatedLastNoteTitle
        }

        val assistantMessage =
          AiChatMessage(
            role = AiTurnRole.ASSISTANT,
            text = reply.replyText,
            isError = reply.isError,
            actionPreviews = reply.actionPreviews,
            pendingActions = reply.pendingActions,
            needsConfirmation = reply.needsConfirmation,
          )
        _aiMessages.value = _aiMessages.value + assistantMessage

        repo.recordAiCommand(
          userInput = prompt,
          assistantReply = reply.replyText,
          executedActionsSummary = reply.actionPreviews.joinToString("; ") { it.title },
          isVoiceInput = isVoice,
          isPlaceholderResponse = false,
        )

        if (prefs.aiAutoSpeak && !reply.isError) {
          speakAiText(reply.replyText)
        }
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        val msg = e.localizedMessage ?: "неизвестная ошибка"
        _aiMessages.value =
          _aiMessages.value +
            AiChatMessage(
              role = AiTurnRole.ASSISTANT,
              text = "Не удалось выполнить запрос: $msg",
              isError = true,
            )
        emitFeedback("Ошибка обработки запроса: $msg", isError = true)
      } finally {
        _aiProcessing.value = false
      }
    }
  }

  fun resolveAiConfirmation(messageId: String, approved: Boolean) {
    val msg = _aiMessages.value.firstOrNull { it.id == messageId } ?: return
    if (msg.confirmationResolved || _aiProcessing.value) return

    _aiMessages.value =
      _aiMessages.value.map { item ->
        if (item.id == messageId) {
          item.copy(
            confirmationResolved = true,
            needsConfirmation = false,
            actionPreviews =
              item.actionPreviews.map {
                it.copy(
                  status = if (approved) AiActionStatus.CONFIRMED else AiActionStatus.CANCELLED
                )
              },
          )
        } else item
      }

    viewModelScope.launch {
      _aiProcessing.value = true
      try {
        val contextSnapshot = buildAiContextSnapshot(preferences.value)
        val reply = aiRepo.resolveConfirmation(msg, approved, contextSnapshot)
        if (reply.updatedLastTaskId != null) {
          lastAiTaskId = reply.updatedLastTaskId
          lastAiTaskTitle = reply.updatedLastTaskTitle
        }
        if (reply.updatedLastNoteId != null) {
          lastAiNoteId = reply.updatedLastNoteId
          lastAiNoteTitle = reply.updatedLastNoteTitle
        }
        val followUp =
          AiChatMessage(
            role = AiTurnRole.ASSISTANT,
            text = reply.replyText,
            isError = reply.isError,
            actionPreviews = reply.actionPreviews,
          )
        _aiMessages.value = _aiMessages.value + followUp
        if (preferences.value.aiAutoSpeak && !reply.isError) {
          speakAiText(reply.replyText)
        }
      } finally {
        _aiProcessing.value = false
      }
    }
  }

  fun clearAiCommandHistory() {
    viewModelScope.launch {
      repo.clearAiCommandHistory()
      emitFeedback("История команд TaskFlow AI очищена")
    }
  }

  fun parseSmartFilter(smartList: SmartListEntity): SmartFilterConfig =
    SmartFilterSerializer.fromJson(smartList.filterJson)

  private fun emitFeedback(message: String, canUndo: Boolean = false, isError: Boolean = false) {
    _feedback.tryEmit(UiFeedback(message = message, canUndo = canUndo, isError = isError))
  }
}
