package com.example.data.repository

import android.content.Context
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.SmartFilterSerializer
import com.example.data.db.AiCommandHistoryEntity
import com.example.data.db.AttachmentEntity
import com.example.data.db.CompletionLogEntity
import com.example.data.db.NoteEntity
import com.example.data.db.ProjectEntity
import com.example.data.db.ReminderEntity
import com.example.data.db.SmartListEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskFlowDao
import com.example.data.db.TaskHistoryEntity
import com.example.data.db.TaskListEntity
import com.example.data.db.TaskTagCrossRef
import com.example.data.preferences.SettingsRepository
import com.example.data.sync.SyncEngine
import com.example.model.AppPreferences
import com.example.model.HistoryAction
import com.example.model.RecurrenceType
import com.example.model.SmartFilterConfig
import com.example.model.TaskPriority
import com.example.model.TaskWithDetails
import com.example.model.UndoableAction
import com.example.notifications.ReminderScheduler
import com.example.util.DateTimeUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

data class SubtaskDraft(
  val tempId: String,
  val existingId: Long = 0L,
  val parentTempId: String? = null,
  val title: String,
  val isCompleted: Boolean = false,
)

data class AttachmentDraft(
  val displayName: String,
  val uriString: String,
  val mimeType: String,
)

data class TaskSaveRequest(
  val existingId: Long? = null,
  val title: String,
  val description: String = "",
  val notes: String = "",
  val dueDateEpochDay: Long? = null,
  val dueTimeMinutes: Int? = null,
  val priority: TaskPriority = TaskPriority.NORMAL,
  val listId: Long? = null,
  val projectId: Long? = null,
  val isPinned: Boolean = false,
  val isFavorite: Boolean = false,
  val recurrenceType: RecurrenceType = RecurrenceType.NONE,
  val recurrenceIntervalDays: Int = 1,
  val tagIds: Set<Long> = emptySet(),
  val reminderOffsetsMinutes: List<Int> = emptyList(),
  val subtasks: List<SubtaskDraft> = emptyList(),
  val attachments: List<AttachmentDraft> = emptyList(),
)

class TaskRepository(
  private val context: Context,
  private val dao: TaskFlowDao,
  private val settingsRepository: SettingsRepository,
  private val syncEngine: SyncEngine,
) {

  val allLists: Flow<List<TaskListEntity>> = dao.observeAllLists()
  val allProjects: Flow<List<ProjectEntity>> = dao.observeAllProjects()
  val allTags: Flow<List<TagEntity>> = dao.observeAllTags()
  val allCompletionLogs: Flow<List<CompletionLogEntity>> = dao.observeAllCompletionLogs()
  val allSmartLists: Flow<List<SmartListEntity>> = dao.observeAllSmartLists()
  val allNotes: Flow<List<NoteEntity>> = dao.observeActiveNotes()
  val aiCommandHistory: Flow<List<AiCommandHistoryEntity>> = dao.observeAiCommandHistory()

  @Suppress("UNCHECKED_CAST")
  val allTasksWithDetails: Flow<List<TaskWithDetails>> =
    combine(
      dao.observeAllTasks(),
      dao.observeAllSubtasks(),
      dao.observeAllLists(),
      dao.observeAllProjects(),
      dao.observeAllTags(),
      dao.observeAllTaskTagRefs(),
      dao.observeAllReminders(),
      dao.observeAllAttachments(),
      dao.observeAllHistory(),
    ) { arr ->
      val tasks = arr[0] as List<TaskEntity>
      val subtasks = arr[1] as List<SubtaskEntity>
      val lists = (arr[2] as List<TaskListEntity>).associateBy { it.id }
      val projects = (arr[3] as List<ProjectEntity>).associateBy { it.id }
      val tagsById = (arr[4] as List<TagEntity>).associateBy { it.id }
      val tagRefs = arr[5] as List<TaskTagCrossRef>
      val reminders = arr[6] as List<ReminderEntity>
      val attachments = arr[7] as List<AttachmentEntity>
      val history = arr[8] as List<TaskHistoryEntity>

      val subtasksByTask = subtasks.groupBy { it.taskId }
      val tagsByTask = tagRefs.groupBy({ it.taskId }, { tagsById[it.tagId] })
      val remindersByTask = reminders.groupBy { it.taskId }
      val attachmentsByTask = attachments.groupBy { it.taskId }
      val historyByTask = history.groupBy { it.taskId }

      tasks.map { task ->
        TaskWithDetails(
          task = task,
          subtasks = subtasksByTask[task.id].orEmpty(),
          tags = tagsByTask[task.id]?.filterNotNull().orEmpty(),
          reminders = remindersByTask[task.id].orEmpty(),
          attachments = attachmentsByTask[task.id].orEmpty(),
          list = task.listId?.let { lists[it] },
          project = task.projectId?.let { projects[it] },
          history = historyByTask[task.id].orEmpty(),
        )
      }
    }

  suspend fun quickAddTask(
    title: String,
    dueDateEpochDay: Long? = null,
    listId: Long? = null,
    projectId: Long? = null,
    priority: TaskPriority = TaskPriority.NORMAL,
    isFavorite: Boolean = false,
  ): Result<Long> = runCatching {
    val cleanTitle = title.trim()
    require(cleanTitle.isNotEmpty()) { "Название задачи не может быть пустым" }
    val now = System.currentTimeMillis()
    val entity =
      TaskEntity(
        title = cleanTitle,
        dueDateEpochDay = dueDateEpochDay,
        listId = listId,
        projectId = projectId,
        priority = priority,
        isFavorite = isFavorite,
        createdAtMillis = now,
        updatedAtMillis = now,
      )
    val id = dao.insertTask(entity)
    dao.insertHistory(
      TaskHistoryEntity(
        taskId = id,
        actionType = HistoryAction.CREATED,
        details = "Быстрое создание: \"$cleanTitle\"",
        timestampMillis = now,
      )
    )
    syncEngine.markLocalMutation(1)
    id
  }

  suspend fun saveTask(request: TaskSaveRequest): Result<Long> = runCatching {
    val cleanTitle = request.title.trim()
    require(cleanTitle.isNotEmpty()) { "Введите название задачи" }
    val prefs = settingsRepository.preferencesFlow.first()
    val now = System.currentTimeMillis()
    val existing = request.existingId?.let { dao.getTaskById(it) }

    val entity =
      if (existing != null) {
        existing.copy(
          title = cleanTitle,
          description = request.description.trim(),
          notes = request.notes.trim(),
          dueDateEpochDay = request.dueDateEpochDay,
          dueTimeMinutes = if (request.dueDateEpochDay != null) request.dueTimeMinutes else null,
          priority = request.priority,
          listId = request.listId,
          projectId = request.projectId,
          isPinned = request.isPinned,
          isFavorite = request.isFavorite,
          recurrenceType = request.recurrenceType,
          recurrenceIntervalDays = request.recurrenceIntervalDays.coerceAtLeast(1),
          updatedAtMillis = now,
        )
      } else {
        TaskEntity(
          title = cleanTitle,
          description = request.description.trim(),
          notes = request.notes.trim(),
          dueDateEpochDay = request.dueDateEpochDay,
          dueTimeMinutes = if (request.dueDateEpochDay != null) request.dueTimeMinutes else null,
          priority = request.priority,
          listId = request.listId,
          projectId = request.projectId,
          isPinned = request.isPinned,
          isFavorite = request.isFavorite,
          recurrenceType = request.recurrenceType,
          recurrenceIntervalDays = request.recurrenceIntervalDays.coerceAtLeast(1),
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      }

    val taskId = dao.insertTask(entity)

    // History tracking for meaningful edits
    if (existing == null) {
      dao.insertHistory(
        TaskHistoryEntity(
          taskId = taskId,
          actionType = HistoryAction.CREATED,
          details = "Создана задача \"$cleanTitle\"",
          timestampMillis = now,
        )
      )
    } else {
      val changes = mutableListOf<String>()
      if (existing.priority != entity.priority) {
        dao.insertHistory(
          TaskHistoryEntity(
            taskId = taskId,
            actionType = HistoryAction.PRIORITY_CHANGED,
            details = "${existing.priority.label} → ${entity.priority.label}",
            timestampMillis = now,
          )
        )
      }
      if (existing.dueDateEpochDay != entity.dueDateEpochDay || existing.dueTimeMinutes != entity.dueTimeMinutes) {
        dao.insertHistory(
          TaskHistoryEntity(
            taskId = taskId,
            actionType = HistoryAction.RESCHEDULED,
            details = "Срок обновлён",
            timestampMillis = now,
          )
        )
      }
      if (existing.listId != entity.listId) {
        dao.insertHistory(
          TaskHistoryEntity(
            taskId = taskId,
            actionType = HistoryAction.MOVED_LIST,
            details = "Изменён список",
            timestampMillis = now,
          )
        )
      }
      if (existing.title != entity.title || existing.description != entity.description || existing.notes != entity.notes) {
        changes.add("текст/заметки")
      }
      if (changes.isNotEmpty() || existing.recurrenceType != entity.recurrenceType) {
        dao.insertHistory(
          TaskHistoryEntity(
            taskId = taskId,
            actionType = HistoryAction.EDITED,
            details = "Обновлены параметры задачи",
            timestampMillis = now,
          )
        )
      }
    }

    // Subtasks (supporting multi-level nesting via parentTempId)
    dao.deleteSubtasksForTask(taskId)
    val tempIdToRealId = mutableMapOf<String, Long>()
    val rootSubtasks = request.subtasks.filter { it.parentTempId == null }
    val childSubtasks = request.subtasks.filter { it.parentTempId != null }

    rootSubtasks.forEachIndexed { idx, draft ->
      if (draft.title.isNotBlank()) {
        val insertedId =
          dao.insertSubtask(
            SubtaskEntity(
              taskId = taskId,
              parentSubtaskId = null,
              title = draft.title.trim(),
              isCompleted = draft.isCompleted,
              sortOrder = idx,
            )
          )
        tempIdToRealId[draft.tempId] = insertedId
      }
    }
    childSubtasks.forEachIndexed { idx, draft ->
      if (draft.title.isNotBlank()) {
        val parentRealId = draft.parentTempId?.let { tempIdToRealId[it] }
        dao.insertSubtask(
          SubtaskEntity(
            taskId = taskId,
            parentSubtaskId = parentRealId,
            title = draft.title.trim(),
            isCompleted = draft.isCompleted,
            sortOrder = idx,
          )
        )
      }
    }

    // Tags
    dao.clearTagsForTask(taskId)
    request.tagIds.forEach { tagId ->
      dao.insertTaskTagRef(TaskTagCrossRef(taskId = taskId, tagId = tagId))
    }

    // Attachments
    val existingAttachments = dao.getAttachmentsForTask(taskId)
    val desiredUris = request.attachments.map { it.uriString }.toSet()
    existingAttachments.filter { it.uriString !in desiredUris }.forEach { dao.deleteAttachment(it.id) }
    val existingUris = existingAttachments.map { it.uriString }.toSet()
    request.attachments
      .filter { it.uriString !in existingUris }
      .forEach { att ->
        dao.insertAttachment(
          AttachmentEntity(
            taskId = taskId,
            displayName = att.displayName,
            uriString = att.uriString,
            mimeType = att.mimeType,
          )
        )
      }

    // Reminders
    dao.getRemindersForTask(taskId).forEach { ReminderScheduler.cancelReminder(context, it.id) }
    dao.clearRemindersForTask(taskId)
    val savedTask = entity.copy(id = taskId)
    if (request.dueDateEpochDay != null && request.reminderOffsetsMinutes.isNotEmpty()) {
      val baseMillis =
        DateTimeUtils.combineEpochDayAndMinutes(
          request.dueDateEpochDay,
          request.dueTimeMinutes,
          prefs.timezoneId,
        )
      request.reminderOffsetsMinutes.distinct().forEach { offset ->
        val triggerAt = baseMillis - (offset * 60_000L)
        val reminder =
          ReminderEntity(
            taskId = taskId,
            offsetMinutesBefore = offset,
            triggerAtMillis = triggerAt,
            isEnabled = true,
          )
        val rid = dao.insertReminder(reminder)
        ReminderScheduler.scheduleReminder(context, savedTask, reminder.copy(id = rid))
      }
    }

    syncEngine.markLocalMutation(1)
    taskId
  }

  suspend fun toggleTaskCompletion(taskId: Long): Result<UndoableAction.CompleteTask> = runCatching {
    val task = dao.getTaskById(taskId) ?: error("Задача не найдена")
    val prefs = settingsRepository.preferencesFlow.first()
    val now = System.currentTimeMillis()
    val newCompleted = !task.isCompleted
    var spawnedId: Long? = null

    val updated =
      task.copy(
        isCompleted = newCompleted,
        completedAtMillis = if (newCompleted) now else null,
        updatedAtMillis = now,
      )
    dao.updateTask(updated)

    if (newCompleted) {
      dao.getRemindersForTask(taskId).forEach { ReminderScheduler.cancelReminder(context, it.id) }
      dao.insertHistory(
        TaskHistoryEntity(
          taskId = taskId,
          actionType = HistoryAction.COMPLETED,
          details = "Задача отмечена выполненной",
          timestampMillis = now,
        )
      )
      // Immutable completion log preserves history even for recurring tasks!
      dao.insertCompletionLog(
        CompletionLogEntity(
          taskId = taskId,
          taskTitle = task.title,
          listId = task.listId,
          projectId = task.projectId,
          priority = task.priority,
          completedAtMillis = now,
          completedEpochDay = DateTimeUtils.millisToEpochDay(now, prefs.timezoneId),
          isDemo = task.isDemo,
        )
      )

      // Spawn next recurring instance automatically
      if (task.recurrenceType != RecurrenceType.NONE) {
        val baseDay = task.dueDateEpochDay ?: DateTimeUtils.currentEpochDay(prefs.timezoneId)
        val nextDay =
          DateTimeUtils.nextRecurrenceEpochDay(
            currentEpochDay = baseDay,
            recurrenceType = task.recurrenceType,
            intervalDays = task.recurrenceIntervalDays,
            timezoneId = prefs.timezoneId,
          )
        val nextTask =
          task.copy(
            id = 0L,
            syncId = java.util.UUID.randomUUID().toString(),
            dueDateEpochDay = nextDay,
            isCompleted = false,
            completedAtMillis = null,
            createdAtMillis = now,
            updatedAtMillis = now,
          )
        val newId = dao.insertTask(nextTask)
        spawnedId = newId

        // Copy subtasks (unchecked for the new cycle), tags, and reminders
        val oldSubs = dao.getSubtasksForTask(taskId)
        val idMap = mutableMapOf<Long, Long>()
        oldSubs.filter { it.parentSubtaskId == null }.forEach { sub ->
          val newSubId =
            dao.insertSubtask(sub.copy(id = 0L, taskId = newId, isCompleted = false))
          idMap[sub.id] = newSubId
        }
        oldSubs.filter { it.parentSubtaskId != null }.forEach { sub ->
          dao.insertSubtask(
            sub.copy(
              id = 0L,
              taskId = newId,
              parentSubtaskId = idMap[sub.parentSubtaskId],
              isCompleted = false,
            )
          )
        }
        dao.getAllTaskTagRefsOnce()
          .filter { it.taskId == taskId }
          .forEach { dao.insertTaskTagRef(TaskTagCrossRef(taskId = newId, tagId = it.tagId)) }

        val baseMillis =
          DateTimeUtils.combineEpochDayAndMinutes(nextDay, task.dueTimeMinutes, prefs.timezoneId)
        dao.getRemindersForTask(taskId).forEach { rem ->
          val nextTrigger = baseMillis - (rem.offsetMinutesBefore * 60_000L)
          val newRem = rem.copy(id = 0L, taskId = newId, triggerAtMillis = nextTrigger)
          val rid = dao.insertReminder(newRem)
          ReminderScheduler.scheduleReminder(context, nextTask.copy(id = newId), newRem.copy(id = rid))
        }

        dao.insertHistory(
          TaskHistoryEntity(
            taskId = newId,
            actionType = HistoryAction.RECURRENCE_SPAWNED,
            details = "Автоматически создана по расписанию (${task.recurrenceType.label})",
            timestampMillis = now,
          )
        )
      }
    } else {
      dao.insertHistory(
        TaskHistoryEntity(
          taskId = taskId,
          actionType = HistoryAction.REOPENED,
          details = "Задача возвращена в работу",
          timestampMillis = now,
        )
      )
    }

    syncEngine.markLocalMutation(1)
    UndoableAction.CompleteTask(
      taskId = taskId,
      previousCompleted = task.isCompleted,
      spawnedTaskId = spawnedId,
    )
  }

  suspend fun toggleSubtask(subtask: SubtaskEntity) {
    dao.updateSubtask(subtask.copy(isCompleted = !subtask.isCompleted))
    syncEngine.markLocalMutation(1)
  }

  suspend fun togglePin(taskId: Long) {
    val task = dao.getTaskById(taskId) ?: return
    dao.updateTask(task.copy(isPinned = !task.isPinned, updatedAtMillis = System.currentTimeMillis()))
  }

  suspend fun toggleFavorite(taskId: Long) {
    val task = dao.getTaskById(taskId) ?: return
    dao.updateTask(
      task.copy(isFavorite = !task.isFavorite, updatedAtMillis = System.currentTimeMillis())
    )
  }

  suspend fun rescheduleTask(
    taskId: Long,
    newEpochDay: Long?,
    newTimeMinutes: Int? = null,
  ): Result<UndoableAction.RescheduleTask> = runCatching {
    val task = dao.getTaskById(taskId) ?: error("Задача не найдена")
    val prefs = settingsRepository.preferencesFlow.first()
    val now = System.currentTimeMillis()
    val resolvedTime = newTimeMinutes ?: task.dueTimeMinutes
    dao.updateTask(
      task.copy(
        dueDateEpochDay = newEpochDay,
        dueTimeMinutes = if (newEpochDay != null) resolvedTime else null,
        updatedAtMillis = now,
      )
    )
    dao.insertHistory(
      TaskHistoryEntity(
        taskId = taskId,
        actionType = HistoryAction.RESCHEDULED,
        details =
          if (newEpochDay != null)
            "Новая дата: ${DateTimeUtils.formatEpochDay(newEpochDay, prefs.dateFormat, prefs.timezoneId, false)}"
          else "Срок снят",
        timestampMillis = now,
      )
    )
    if (newEpochDay != null) {
      val baseMillis =
        DateTimeUtils.combineEpochDayAndMinutes(newEpochDay, resolvedTime, prefs.timezoneId)
      dao.getRemindersForTask(taskId).forEach { rem ->
        val updatedRem = rem.copy(triggerAtMillis = baseMillis - (rem.offsetMinutesBefore * 60_000L))
        dao.insertReminder(updatedRem)
        ReminderScheduler.scheduleReminder(
          context,
          task.copy(dueDateEpochDay = newEpochDay, dueTimeMinutes = resolvedTime),
          updatedRem,
        )
      }
    }
    syncEngine.markLocalMutation(1)
    UndoableAction.RescheduleTask(taskId, task.dueDateEpochDay, task.dueTimeMinutes)
  }

  suspend fun archiveTask(taskId: Long, archive: Boolean): Result<UndoableAction.ArchiveTask> =
    runCatching {
      val task = dao.getTaskById(taskId) ?: error("Задача не найдена")
      val now = System.currentTimeMillis()
      dao.updateTask(task.copy(isArchived = archive, updatedAtMillis = now))
      dao.insertHistory(
        TaskHistoryEntity(
          taskId = taskId,
          actionType = if (archive) HistoryAction.ARCHIVED else HistoryAction.UNARCHIVED,
          details = if (archive) "Перемещена в архив" else "Возвращена из архива",
          timestampMillis = now,
        )
      )
      syncEngine.markLocalMutation(1)
      UndoableAction.ArchiveTask(taskId, task.isArchived)
    }

  suspend fun moveToTrash(taskId: Long): Result<UndoableAction.TrashTask> = runCatching {
    val task = dao.getTaskById(taskId) ?: error("Задача не найдена")
    val now = System.currentTimeMillis()
    dao.getRemindersForTask(taskId).forEach { ReminderScheduler.cancelReminder(context, it.id) }
    dao.updateTask(task.copy(isDeleted = true, deletedAtMillis = now, updatedAtMillis = now))
    dao.insertHistory(
      TaskHistoryEntity(
        taskId = taskId,
        actionType = HistoryAction.TRASHED,
        details = "Перемещена в корзину",
        timestampMillis = now,
      )
    )
    syncEngine.markLocalMutation(1)
    UndoableAction.TrashTask(taskId)
  }

  suspend fun restoreFromTrash(taskId: Long) {
    val task = dao.getTaskById(taskId) ?: return
    val now = System.currentTimeMillis()
    dao.updateTask(task.copy(isDeleted = false, deletedAtMillis = null, updatedAtMillis = now))
    dao.insertHistory(
      TaskHistoryEntity(
        taskId = taskId,
        actionType = HistoryAction.RESTORED,
        details = "Восстановлена из корзины",
        timestampMillis = now,
      )
    )
    syncEngine.markLocalMutation(1)
  }

  suspend fun deletePermanently(taskId: Long) {
    dao.getRemindersForTask(taskId).forEach { ReminderScheduler.cancelReminder(context, it.id) }
    dao.deleteTaskPermanently(taskId)
    syncEngine.markLocalMutation(1)
  }

  suspend fun emptyTrash() {
    dao.getAllTasksOnce()
      .filter { it.isDeleted }
      .forEach { task ->
        dao.getRemindersForTask(task.id).forEach { ReminderScheduler.cancelReminder(context, it.id) }
      }
    dao.emptyTrash()
    syncEngine.markLocalMutation(1)
  }

  suspend fun duplicateTask(taskId: Long): Result<Long> = runCatching {
    val source = dao.getTaskById(taskId) ?: error("Задача не найдена")
    val now = System.currentTimeMillis()
    val copyId =
      dao.insertTask(
        source.copy(
          id = 0L,
          syncId = java.util.UUID.randomUUID().toString(),
          title = "${source.title} (копия)",
          isCompleted = false,
          completedAtMillis = null,
          isDeleted = false,
          deletedAtMillis = null,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )
    val oldSubs = dao.getSubtasksForTask(taskId)
    val idMap = mutableMapOf<Long, Long>()
    oldSubs.filter { it.parentSubtaskId == null }.forEach { sub ->
      val newSubId = dao.insertSubtask(sub.copy(id = 0L, taskId = copyId))
      idMap[sub.id] = newSubId
    }
    oldSubs.filter { it.parentSubtaskId != null }.forEach { sub ->
      dao.insertSubtask(sub.copy(id = 0L, taskId = copyId, parentSubtaskId = idMap[sub.parentSubtaskId]))
    }
    dao.getAllTaskTagRefsOnce()
      .filter { it.taskId == taskId }
      .forEach { dao.insertTaskTagRef(TaskTagCrossRef(taskId = copyId, tagId = it.tagId)) }
    dao.insertHistory(
      TaskHistoryEntity(
        taskId = copyId,
        actionType = HistoryAction.DUPLICATED,
        details = "Дублирована из задачи #${source.id}",
        timestampMillis = now,
      )
    )
    syncEngine.markLocalMutation(1)
    copyId
  }

  suspend fun undoAction(action: UndoableAction) {
    when (action) {
      is UndoableAction.CompleteTask -> {
        val task = dao.getTaskById(action.taskId) ?: return
        dao.updateTask(
          task.copy(
            isCompleted = action.previousCompleted,
            completedAtMillis = if (action.previousCompleted) task.completedAtMillis else null,
            updatedAtMillis = System.currentTimeMillis(),
          )
        )
        action.spawnedTaskId?.let { dao.deleteTaskPermanently(it) }
      }
      is UndoableAction.TrashTask -> restoreFromTrash(action.taskId)
      is UndoableAction.RescheduleTask ->
        rescheduleTask(action.taskId, action.previousEpochDay, action.previousTimeMinutes)
      is UndoableAction.ArchiveTask -> archiveTask(action.taskId, action.previousArchived)
    }
  }

  // --- Bulk Selection Operations ---
  suspend fun bulkComplete(taskIds: Set<Long>, completed: Boolean) {
    val now = System.currentTimeMillis()
    val prefs = settingsRepository.preferencesFlow.first()
    val todayEpoch = DateTimeUtils.millisToEpochDay(now, prefs.timezoneId)
    taskIds.forEach { id ->
      val t = dao.getTaskById(id) ?: return@forEach
      dao.updateTask(
        t.copy(
          isCompleted = completed,
          completedAtMillis = if (completed) now else null,
          updatedAtMillis = now,
        )
      )
      if (completed && !t.isCompleted) {
        dao.insertCompletionLog(
          CompletionLogEntity(
            taskId = id,
            taskTitle = t.title,
            listId = t.listId,
            projectId = t.projectId,
            priority = t.priority,
            completedAtMillis = now,
            completedEpochDay = todayEpoch,
            isDemo = t.isDemo,
          )
        )
      }
    }
    syncEngine.markLocalMutation(taskIds.size)
  }

  suspend fun bulkSetPriority(taskIds: Set<Long>, priority: TaskPriority) {
    val now = System.currentTimeMillis()
    taskIds.forEach { id ->
      val t = dao.getTaskById(id) ?: return@forEach
      dao.updateTask(t.copy(priority = priority, updatedAtMillis = now))
    }
  }

  suspend fun bulkMoveToList(taskIds: Set<Long>, listId: Long?) {
    val now = System.currentTimeMillis()
    taskIds.forEach { id ->
      val t = dao.getTaskById(id) ?: return@forEach
      dao.updateTask(t.copy(listId = listId, updatedAtMillis = now))
    }
  }

  suspend fun bulkReschedule(taskIds: Set<Long>, epochDay: Long?) {
    taskIds.forEach { id -> rescheduleTask(id, epochDay) }
  }

  suspend fun bulkTrash(taskIds: Set<Long>) {
    taskIds.forEach { id -> moveToTrash(id) }
  }

  // --- Lists / Categories ---
  suspend fun saveList(
    id: Long? = null,
    name: String,
    iconKey: String,
    colorHex: Long,
    isPinned: Boolean,
    isHidden: Boolean,
    notificationsEnabled: Boolean,
  ): Long {
    val existing = id?.let { dao.getListById(it) }
    val count = dao.getAllListsOnce().size
    val entity =
      existing?.copy(
        name = name.trim(),
        iconKey = iconKey,
        colorHex = colorHex,
        isPinned = isPinned,
        isHidden = isHidden,
        notificationsEnabled = notificationsEnabled,
        updatedAtMillis = System.currentTimeMillis(),
      )
        ?: TaskListEntity(
          name = name.trim(),
          iconKey = iconKey,
          colorHex = colorHex,
          isPinned = isPinned,
          isHidden = isHidden,
          notificationsEnabled = notificationsEnabled,
          sortOrder = count,
        )
    return dao.insertList(entity)
  }

  suspend fun moveListOrder(listId: Long, delta: Int) {
    val lists = dao.getAllListsOnce().sortedBy { it.sortOrder }.toMutableList()
    val idx = lists.indexOfFirst { it.id == listId }
    val target = (idx + delta).coerceIn(0, lists.lastIndex)
    if (idx >= 0 && idx != target) {
      val item = lists.removeAt(idx)
      lists.add(target, item)
      lists.forEachIndexed { order, l -> dao.updateList(l.copy(sortOrder = order)) }
    }
  }

  suspend fun duplicateList(listId: Long) {
    val source = dao.getListById(listId) ?: return
    val newListId =
      dao.insertList(
        source.copy(
          id = 0L,
          syncId = java.util.UUID.randomUUID().toString(),
          name = "${source.name} (копия)",
          createdAtMillis = System.currentTimeMillis(),
        )
      )
    dao.getAllTasksOnce()
      .filter { it.listId == listId && !it.isDeleted }
      .forEach { t ->
        val newId =
          dao.insertTask(
            t.copy(
              id = 0L,
              syncId = java.util.UUID.randomUUID().toString(),
              listId = newListId,
              createdAtMillis = System.currentTimeMillis(),
            )
          )
        dao.getSubtasksForTask(t.id).forEach { s ->
          dao.insertSubtask(s.copy(id = 0L, taskId = newId, parentSubtaskId = null))
        }
      }
  }

  suspend fun deleteList(listId: Long) {
    dao.clearListFromTasks(listId)
    dao.deleteList(listId)
  }

  // --- Projects ---
  suspend fun saveProject(
    id: Long? = null,
    name: String,
    description: String,
    colorHex: Long,
    deadlineEpochDay: Long?,
    isPinned: Boolean,
    isArchived: Boolean = false,
  ): Long {
    val existing = id?.let { dao.getProjectById(it) }
    val count = dao.getAllProjectsOnce().size
    val entity =
      existing?.copy(
        name = name.trim(),
        description = description.trim(),
        colorHex = colorHex,
        deadlineEpochDay = deadlineEpochDay,
        isPinned = isPinned,
        isArchived = isArchived,
        updatedAtMillis = System.currentTimeMillis(),
      )
        ?: ProjectEntity(
          name = name.trim(),
          description = description.trim(),
          colorHex = colorHex,
          deadlineEpochDay = deadlineEpochDay,
          isPinned = isPinned,
          isArchived = isArchived,
          sortOrder = count,
        )
    return dao.insertProject(entity)
  }

  suspend fun duplicateProject(projectId: Long) {
    val source = dao.getProjectById(projectId) ?: return
    val newProjId =
      dao.insertProject(
        source.copy(
          id = 0L,
          syncId = java.util.UUID.randomUUID().toString(),
          name = "${source.name} (копия)",
          createdAtMillis = System.currentTimeMillis(),
        )
      )
    dao.getAllTasksOnce()
      .filter { it.projectId == projectId && !it.isDeleted }
      .forEach { t ->
        val newId =
          dao.insertTask(
            t.copy(
              id = 0L,
              syncId = java.util.UUID.randomUUID().toString(),
              projectId = newProjId,
              createdAtMillis = System.currentTimeMillis(),
            )
          )
        dao.getSubtasksForTask(t.id).forEach { s ->
          dao.insertSubtask(s.copy(id = 0L, taskId = newId, parentSubtaskId = null))
        }
      }
  }

  suspend fun deleteProject(projectId: Long) {
    dao.clearProjectFromTasks(projectId)
    dao.deleteProject(projectId)
  }

  // --- Tags & Smart Lists ---
  suspend fun saveTag(id: Long? = null, name: String, colorHex: Long): Long {
    val clean = name.trim()
    if (clean.isEmpty()) return -1L
    return dao.insertTag(TagEntity(id = id ?: 0L, name = clean, colorHex = colorHex))
  }

  suspend fun deleteTag(tagId: Long) = dao.deleteTag(tagId)

  suspend fun saveSmartList(
    name: String,
    iconKey: String,
    colorHex: Long,
    config: SmartFilterConfig,
  ): Long {
    return dao.insertSmartList(
      SmartListEntity(
        name = name.trim(),
        iconKey = iconKey,
        colorHex = colorHex,
        filterJson = SmartFilterSerializer.toJson(config),
      )
    )
  }

  suspend fun deleteSmartList(id: Long) = dao.deleteSmartList(id)

  // --- Backup Export & Import ---
  suspend fun exportBackupJson(): String {
    val prefs = settingsRepository.preferencesFlow.first()
    return BackupManager.exportToJson(dao, prefs)
  }

  fun validateBackupJson(rawJson: String): BackupValidationResult =
    BackupManager.validateAndParse(rawJson)

  suspend fun restoreBackup(payload: BackupPayload) {
    dao.getAllTasksOnce().forEach { task ->
      dao.getRemindersForTask(task.id).forEach { ReminderScheduler.cancelReminder(context, it.id) }
    }
    dao.replaceEntireDatabase(
      lists = payload.lists,
      projects = payload.projects,
      tags = payload.tags,
      tasks = payload.tasks,
      subtasks = payload.subtasks,
      taskTags = payload.taskTags,
      reminders = payload.reminders,
      attachments = payload.attachments,
      history = payload.history,
      completionLogs = payload.completionLogs,
      smartLists = payload.smartLists,
      notes = payload.notes,
    )
    payload.preferences?.let { settingsRepository.replaceAllFromBackup(it) }
    val tasksMap = payload.tasks.associateBy { it.id }
    payload.reminders.forEach { rem ->
      val task = tasksMap[rem.taskId] ?: return@forEach
      ReminderScheduler.scheduleReminder(context, task, rem)
    }
    syncEngine.markLocalMutation(0)
  }

  // --- Notes CRUD & Conversion ---
  suspend fun saveNote(
    id: Long? = null,
    title: String,
    content: String,
    colorHex: Long = 0xFF4F46E5,
    isPinned: Boolean = false,
    isFavorite: Boolean = false,
  ): Result<Long> = runCatching {
    val cleanContent = content.trim()
    val cleanTitle =
      title.trim().ifEmpty {
        cleanContent
          .lineSequence()
          .firstOrNull { it.isNotBlank() }
          ?.take(48)
          ?.trim()
          ?.ifEmpty { "Новая заметка" } ?: "Новая заметка"
      }
    require(cleanTitle.isNotEmpty() || cleanContent.isNotEmpty()) {
      "Заметка не может быть полностью пустой"
    }
    val now = System.currentTimeMillis()
    val existing = id?.let { dao.getNoteById(it) }
    val entity =
      existing?.copy(
        title = cleanTitle,
        content = cleanContent,
        colorHex = colorHex,
        isPinned = isPinned,
        isFavorite = isFavorite,
        updatedAtMillis = now,
      )
        ?: NoteEntity(
          title = cleanTitle,
          content = cleanContent,
          colorHex = colorHex,
          isPinned = isPinned,
          isFavorite = isFavorite,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
    val noteId = dao.insertNote(entity)
    syncEngine.markLocalMutation(1)
    noteId
  }

  suspend fun renameNote(noteId: Long, newTitle: String): Result<Unit> = runCatching {
    val existing = dao.getNoteById(noteId) ?: error("Заметка не найдена")
    val clean = newTitle.trim()
    require(clean.isNotEmpty()) { "Название заметки не может быть пустым" }
    dao.updateNote(existing.copy(title = clean, updatedAtMillis = System.currentTimeMillis()))
    syncEngine.markLocalMutation(1)
  }

  suspend fun toggleNotePin(noteId: Long) {
    val existing = dao.getNoteById(noteId) ?: return
    dao.updateNote(existing.copy(isPinned = !existing.isPinned, updatedAtMillis = System.currentTimeMillis()))
  }

  suspend fun toggleNoteFavorite(noteId: Long) {
    val existing = dao.getNoteById(noteId) ?: return
    dao.updateNote(
      existing.copy(isFavorite = !existing.isFavorite, updatedAtMillis = System.currentTimeMillis())
    )
  }

  suspend fun deleteNote(noteId: Long) {
    dao.deleteNotePermanently(noteId)
    syncEngine.markLocalMutation(1)
  }

  suspend fun convertNoteToTask(
    noteId: Long,
    dueDateEpochDay: Long? = null,
    priority: TaskPriority = TaskPriority.NORMAL,
    deleteSourceNote: Boolean = false,
  ): Result<Long> = runCatching {
    val note = dao.getNoteById(noteId) ?: error("Заметка не найдена")
    val taskId =
      saveTask(
        TaskSaveRequest(
          title = note.title,
          description = note.content,
          dueDateEpochDay = dueDateEpochDay,
          priority = priority,
        )
      ).getOrThrow()
    if (deleteSourceNote) {
      dao.deleteNotePermanently(noteId)
    }
    taskId
  }

  // --- AI Command History ---
  suspend fun recordAiCommand(
    userInput: String,
    assistantReply: String,
    executedActionsSummary: String = "",
    isVoiceInput: Boolean = false,
    isPlaceholderResponse: Boolean = false,
  ) {
    dao.insertAiCommandHistory(
      AiCommandHistoryEntity(
        userInput = userInput.trim(),
        assistantReply = assistantReply.trim(),
        executedActionsSummary = executedActionsSummary,
        isVoiceInput = isVoiceInput,
        isPlaceholderResponse = isPlaceholderResponse,
      )
    )
  }

  suspend fun clearAiCommandHistory() {
    dao.clearAllAiCommandHistory()
  }

  // --- Explicit Demo Mode (isolated via isDemo = true) ---
  suspend fun setDemoMode(enabled: Boolean) {
    if (enabled) {
      seedDemoWorkspace()
    } else {
      clearDemoWorkspace()
    }
    settingsRepository.updatePreferences { it.copy(demoModeActive = enabled) }
  }

  private suspend fun seedDemoWorkspace() {
    clearDemoWorkspace()
    val prefs = settingsRepository.preferencesFlow.first()
    val today = DateTimeUtils.currentEpochDay(prefs.timezoneId)
    val now = System.currentTimeMillis()

    val demoProjectId =
      dao.insertProject(
        ProjectEntity(
          name = "Запуск TaskFlow Mobile",
          description = "Демо-проект: план релиза, дизайн-ревью и тестирование",
          colorHex = 0xFF4F46E5,
          deadlineEpochDay = today + 10,
          isPinned = true,
          isDemo = true,
        )
      )
    val demoListId =
      dao.insertList(
        TaskListEntity(
          name = "Демо: Продукт",
          iconKey = "star",
          colorHex = 0xFF0EA5E9,
          isPinned = true,
          isDemo = true,
        )
      )
    val tagUrgent = dao.insertTag(TagEntity(name = "Срочно", colorHex = 0xFFEF4444, isDemo = true))
    val tagFocus = dao.insertTag(TagEntity(name = "Фокус", colorHex = 0xFF8B5CF6, isDemo = true))

    val t1 =
      dao.insertTask(
        TaskEntity(
          title = "Подготовить презентацию спринта",
          description = "Собрать ключевые метрики, скриншоты и план на следующий цикл",
          notes = "Уточнить время созвона с командой дизайна",
          dueDateEpochDay = today,
          dueTimeMinutes = 11 * 60,
          priority = TaskPriority.HIGH,
          listId = demoListId,
          projectId = demoProjectId,
          isPinned = true,
          isFavorite = true,
          isDemo = true,
        )
      )
    dao.insertSubtask(SubtaskEntity(taskId = t1, title = "Экспорт графиков статистики", isCompleted = true))
    dao.insertSubtask(SubtaskEntity(taskId = t1, title = "Проверить слайды на тёмной теме", isCompleted = false))
    dao.insertTaskTagRef(TaskTagCrossRef(t1, tagFocus))

    val t2 =
      dao.insertTask(
        TaskEntity(
          title = "Оплатить облачный хостинг",
          dueDateEpochDay = today - 1,
          dueTimeMinutes = 18 * 60,
          priority = TaskPriority.CRITICAL,
          listId = demoListId,
          isDemo = true,
        )
      )
    dao.insertTaskTagRef(TaskTagCrossRef(t2, tagUrgent))

    dao.insertTask(
      TaskEntity(
        title = "Утренняя зарядка и обзор плана дня",
        dueDateEpochDay = today,
        dueTimeMinutes = 8 * 60 + 30,
        priority = TaskPriority.NORMAL,
        recurrenceType = RecurrenceType.DAILY,
        listId = demoListId,
        isDemo = true,
      )
    )

    dao.insertTask(
      TaskEntity(
        title = "Провести ревью новой архитектуры синхронизации",
        dueDateEpochDay = today + 2,
        dueTimeMinutes = 15 * 60,
        priority = TaskPriority.HIGH,
        projectId = demoProjectId,
        listId = demoListId,
        isDemo = true,
      )
    )

    dao.insertNote(
      NoteEntity(
        title = "Идеи по развитию TaskFlow",
        content = "Добавить шаблоны повторяющихся отчётов и быстрый обзор планов на неделю.",
        colorHex = 0xFF0EA5E9,
        isPinned = true,
        isDemo = true,
      )
    )

    // Historical demo completion logs for realistic demo charts when Demo Mode is explicitly active
    for (daysAgo in 0..6) {
      val count = listOf(3, 2, 4, 1, 5, 2, 3)[daysAgo]
      repeat(count) { idx ->
        val day = today - daysAgo
        dao.insertCompletionLog(
          CompletionLogEntity(
            taskId = t1,
            taskTitle = "Демо-задача #${idx + 1}",
            listId = demoListId,
            projectId = demoProjectId,
            priority = if (idx % 2 == 0) TaskPriority.HIGH else TaskPriority.NORMAL,
            completedAtMillis = now - daysAgo * 86_400_000L,
            completedEpochDay = day,
            isDemo = true,
          )
        )
      }
    }
  }

  private suspend fun clearDemoWorkspace() {
    dao.deleteDemoTasks()
    dao.deleteDemoLists()
    dao.deleteDemoProjects()
    dao.deleteDemoTags()
    dao.deleteDemoCompletionLogs()
    dao.deleteDemoNotes()
  }
}
