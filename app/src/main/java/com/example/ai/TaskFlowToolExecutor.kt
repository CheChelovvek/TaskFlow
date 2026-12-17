package com.example.ai

import com.example.data.db.NoteEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskFlowDao
import com.example.data.repository.SubtaskDraft
import com.example.data.repository.TaskRepository
import com.example.data.repository.TaskSaveRequest
import com.example.model.RecurrenceType
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

data class ToolExecutionOutcome(
  val responseJson: JsonObject,
  val actionPreview: AiActionPreview? = null,
  val pendingAction: PendingToolAction? = null,
  val referencedTaskId: Long? = null,
  val referencedTaskTitle: String? = null,
  val referencedNoteId: Long? = null,
  val referencedNoteTitle: String? = null,
)

class TaskFlowToolExecutor(
  private val dao: TaskFlowDao,
  private val taskRepository: TaskRepository,
) {

  suspend fun executeTool(
    toolName: String,
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean = false,
  ): ToolExecutionOutcome {
    return when (toolName) {
      "get_workspace_overview" -> handleGetOverview(context)
      "search_tasks" -> handleSearchTasks(args, context)
      "create_task" -> handleCreateTask(args, context, bypassConfirmation)
      "update_task" -> handleUpdateTask(args, context, bypassConfirmation)
      "complete_task" -> handleCompleteTask(args, context, bypassConfirmation)
      "delete_task" -> handleDeleteTask(args, context, bypassConfirmation)
      "bulk_manage_tasks" -> handleBulkManageTasks(args, context, bypassConfirmation)
      "create_note" -> handleCreateNote(args, context, bypassConfirmation)
      "search_notes" -> handleSearchNotes(args)
      "update_note" -> handleUpdateNote(args, context, bypassConfirmation)
      "delete_note" -> handleDeleteNote(args, context, bypassConfirmation)
      "convert_note_to_task" -> handleConvertNoteToTask(args, context, bypassConfirmation)
      "create_list_or_project" -> handleCreateListOrProject(args, context, bypassConfirmation)
      else ->
        ToolExecutionOutcome(
          responseJson = errorJson("Неизвестная команда инструмента: $toolName")
        )
    }
  }

  private suspend fun handleGetOverview(context: AiContextSnapshot): ToolExecutionOutcome {
    val today = DateTimeUtils.currentEpochDay(context.timezoneId)
    val allTasks = dao.getAllTasksOnce().filter { !it.isDeleted && !it.isArchived }
    val lists = dao.getAllListsOnce()
    val projects = dao.getAllProjectsOnce()
    val tags = dao.getAllTagsOnce()
    val notes = dao.getAllNotesOnce().filter { !it.isDeleted }
    val logs = dao.getAllCompletionLogsOnce()

    val todayActive = allTasks.filter { !it.isCompleted && it.dueDateEpochDay == today }
    val overdue =
      allTasks.filter { !it.isCompleted && it.dueDateEpochDay != null && it.dueDateEpochDay < today }
    val upcoming =
      allTasks.filter {
        !it.isCompleted && it.dueDateEpochDay != null && it.dueDateEpochDay in (today + 1)..(today + 7)
      }
    val completedToday = logs.count { it.completedEpochDay == today }
    val completedWeek = logs.count { it.completedEpochDay in (today - 6)..today }

    val json =
      JsonObject(
        mapOf(
          "status" to JsonPrimitive("ok"),
          "todayIso" to JsonPrimitive(DateTimeUtils.epochDayToIsoDate(today)),
          "activeTotalCount" to JsonPrimitive(allTasks.count { !it.isCompleted }),
          "todayPendingTasks" to JsonArray(todayActive.take(15).map { taskSummaryJson(it) }),
          "overdueTasks" to JsonArray(overdue.take(15).map { taskSummaryJson(it) }),
          "upcoming7DaysTasks" to JsonArray(upcoming.take(15).map { taskSummaryJson(it) }),
          "completedTodayCount" to JsonPrimitive(completedToday),
          "completedLast7DaysCount" to JsonPrimitive(completedWeek),
          "notesCount" to JsonPrimitive(notes.size),
          "lists" to
            JsonArray(
              lists.map {
                JsonObject(mapOf("id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name)))
              }
            ),
          "projects" to
            JsonArray(
              projects.filter { !it.isArchived }.map {
                JsonObject(mapOf("id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name)))
              }
            ),
          "tags" to
            JsonArray(
              tags.map {
                JsonObject(mapOf("id" to JsonPrimitive(it.id), "name" to JsonPrimitive(it.name)))
              }
            ),
        )
      )
    return ToolExecutionOutcome(responseJson = json)
  }

  private suspend fun handleSearchTasks(
    args: JsonObject,
    context: AiContextSnapshot,
  ): ToolExecutionOutcome {
    val today = DateTimeUtils.currentEpochDay(context.timezoneId)
    val query = args.optStr("query")?.trim()?.lowercase().orEmpty()
    val listName = args.optStr("list_name")?.trim()?.lowercase()
    val projectName = args.optStr("project_name")?.trim()?.lowercase()
    val status = args.optStr("status")?.lowercase() ?: "active"
    val dateFilter = args.optStr("date_filter")?.lowercase() ?: "all"
    val priorityFilter = args.optStr("priority")?.uppercase()?.let { parsePriorityOrNull(it) }

    val listsById = dao.getAllListsOnce().associateBy { it.id }
    val projectsById = dao.getAllProjectsOnce().associateBy { it.id }
    val tagsById = dao.getAllTagsOnce().associateBy { it.id }
    val tagNamesByTaskId =
      dao.getAllTaskTagRefsOnce().groupBy({ it.taskId }, { tagsById[it.tagId]?.name?.lowercase().orEmpty() })

    val matches =
      dao.getAllTasksOnce().filter { task ->
        if (task.isDeleted || task.isArchived) return@filter false
        val statusOk =
          when (status) {
            "active" -> !task.isCompleted
            "completed" -> task.isCompleted
            else -> true
          }
        if (!statusOk) return@filter false
        if (priorityFilter != null && task.priority != priorityFilter) return@filter false
        if (listName != null && listsById[task.listId]?.name?.lowercase()?.contains(listName) != true) {
          return@filter false
        }
        if (projectName != null &&
          projectsById[task.projectId]?.name?.lowercase()?.contains(projectName) != true
        ) {
          return@filter false
        }
        val dateOk =
          when (dateFilter) {
            "today" -> task.dueDateEpochDay == today
            "tomorrow" -> task.dueDateEpochDay == today + 1
            "overdue" -> !task.isCompleted && task.dueDateEpochDay != null && task.dueDateEpochDay < today
            "upcoming" ->
              task.dueDateEpochDay != null && task.dueDateEpochDay in today..(today + 7)
            "no_date" -> task.dueDateEpochDay == null
            else -> true
          }
        if (!dateOk) return@filter false
        if (query.isNotEmpty()) {
          val taskTags = tagNamesByTaskId[task.id].orEmpty()
          val textOk =
            task.title.lowercase().contains(query) ||
              task.description.lowercase().contains(query) ||
              task.notes.lowercase().contains(query) ||
              taskTags.any { it.contains(query) }
          if (!textOk) return@filter false
        }
        true
      }

    val single = matches.singleOrNull()
    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "count" to JsonPrimitive(matches.size),
            "tasks" to
              JsonArray(
                matches.take(20).map { t ->
                  taskSummaryJson(t, listsById[t.listId]?.name, projectsById[t.projectId]?.name)
                }
              ),
          )
        ),
      referencedTaskId = single?.id,
      referencedTaskTitle = single?.title,
    )
  }

  private suspend fun handleCreateTask(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val title = args.optStr("title")?.trim().orEmpty()
    if (title.isEmpty()) {
      return ToolExecutionOutcome(errorJson("Не указано название задачи."))
    }

    val dueIso = args.optStr("due_date_iso")?.trim()
    val dueEpochDay =
      if (!dueIso.isNullOrBlank()) {
        DateTimeUtils.parseIsoDateToEpochDay(dueIso)
          ?: return ToolExecutionOutcome(errorJson("Некорректный формат даты '$dueIso'. Используйте YYYY-MM-DD."))
      } else null

    val timeStr = args.optStr("due_time_hhmm")?.trim()
    val dueMinutes =
      if (!timeStr.isNullOrBlank()) {
        DateTimeUtils.parseTimeHhMmToMinutes(timeStr)
          ?: return ToolExecutionOutcome(errorJson("Некорректный формат времени '$timeStr'. Используйте HH:MM."))
      } else null

    if (context.previewSimpleCommands && !bypassConfirmation) {
      val details = buildString {
        append("«$title»")
        if (dueIso != null) append(" · $dueIso")
        if (timeStr != null) append(" в $timeStr")
      }
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Ожидается подтверждение пользователя перед созданием задачи."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Создать задачу",
            details = details,
            isDestructive = false,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "create_task",
            argsJson = args.toString(),
            title = "Создать задачу",
            details = details,
            isDestructive = false,
          ),
      )
    }

    val listId = resolveListId(args.optStr("list_name"))
    val projectId = resolveProjectId(args.optStr("project_name"))
    val priority = parsePriorityOrNull(args.optStr("priority")) ?: TaskPriority.NORMAL
    val recurrence = parseRecurrenceOrNull(args.optStr("recurrence")) ?: RecurrenceType.NONE
    val description = args.optStr("description")?.trim().orEmpty()
    val notes = args.optStr("notes")?.trim().orEmpty()
    val isPinned = args.optBool("is_pinned") ?: false
    val isFavorite = args.optBool("is_favorite") ?: false

    val tagNames = args.optStrList("tag_names")
    val tagIds = resolveOrCreateTagIds(tagNames)

    val subtaskTitles = args.optStrList("subtasks")
    val subtasks =
      subtaskTitles.filter { it.isNotBlank() }.map { st ->
        SubtaskDraft(tempId = UUID.randomUUID().toString(), title = st.trim())
      }

    val reminderMin = args.optInt("reminder_minutes_before")
    val effectiveDueDay = dueEpochDay ?: if (dueMinutes != null) DateTimeUtils.currentEpochDay(context.timezoneId) else null
    val reminders =
      if (effectiveDueDay != null && reminderMin != null && reminderMin >= 0) listOf(reminderMin)
      else emptyList()

    val savedResult =
      taskRepository.saveTask(
        TaskSaveRequest(
          title = title,
          description = description,
          notes = notes,
          dueDateEpochDay = effectiveDueDay,
          dueTimeMinutes = if (effectiveDueDay != null) dueMinutes else null,
          priority = priority,
          listId = listId,
          projectId = projectId,
          isPinned = isPinned,
          isFavorite = isFavorite,
          recurrenceType = recurrence,
          tagIds = tagIds,
          reminderOffsetsMinutes = reminders,
          subtasks = subtasks,
        )
      )

    val createdId =
      savedResult.getOrElse {
        return ToolExecutionOutcome(errorJson(it.message ?: "Не удалось создать задачу."))
      }
    val verified =
      dao.getTaskById(createdId)
        ?: return ToolExecutionOutcome(errorJson("Не удалось подтвердить сохранение задачи в базе."))

    val details = buildString {
      append("«${verified.title}»")
      verified.dueDateEpochDay?.let { append(" · ${DateTimeUtils.epochDayToIsoDate(it)}") }
      verified.dueTimeMinutes?.let { append(" ${formatMinutes24(it)}") }
      if (verified.priority != TaskPriority.NORMAL) append(" · ${verified.priority.label}")
    }

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "task" to taskSummaryJson(verified),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Создана задача",
          details = details,
          status = AiActionStatus.EXECUTED,
        ),
      referencedTaskId = verified.id,
      referencedTaskTitle = verified.title,
    )
  }

  private suspend fun handleUpdateTask(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetTask(args, context)
    if (resolved is TaskLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is TaskLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val task = (resolved as TaskLookupResult.Found).task

    if (context.previewSimpleCommands && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Ожидается подтверждение изменения задачи «${task.title}»."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Изменить задачу",
            details = "«${task.title}»",
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "update_task",
            argsJson = args.toString(),
            title = "Изменить задачу",
            details = "«${task.title}»",
            isDestructive = false,
          ),
      )
    }

    val existingSubtasks =
      dao.getSubtasksForTask(task.id).map {
        SubtaskDraft(
          tempId = it.id.toString(),
          existingId = it.id,
          parentTempId = it.parentSubtaskId?.toString(),
          title = it.title,
          isCompleted = it.isCompleted,
        )
      }.toMutableList()

    val addSubtask = args.optStr("add_subtask_title")?.trim()
    if (!addSubtask.isNullOrEmpty()) {
      existingSubtasks.add(SubtaskDraft(tempId = UUID.randomUUID().toString(), title = addSubtask))
    }

    val existingTags = dao.getAllTaskTagRefsOnce().filter { it.taskId == task.id }.map { it.tagId }.toSet()
    val extraTagIds = resolveOrCreateTagIds(args.optStrList("add_tag_names"))
    val finalTagIds = existingTags + extraTagIds

    val existingReminders = dao.getRemindersForTask(task.id).map { it.offsetMinutesBefore }.toMutableList()
    val newReminderMin = args.optInt("reminder_minutes_before")
    if (newReminderMin != null && newReminderMin >= 0 && newReminderMin !in existingReminders) {
      existingReminders.add(newReminderMin)
    }

    val clearDueDate = args.optBool("clear_due_date") == true
    val clearDueTime = args.optBool("clear_due_time") == true
    val dueIso = args.optStr("due_date_iso")?.trim()
    val parsedDue =
      if (!dueIso.isNullOrBlank()) {
        DateTimeUtils.parseIsoDateToEpochDay(dueIso)
          ?: return ToolExecutionOutcome(errorJson("Некорректный формат даты '$dueIso'."))
      } else null
    val timeStr = args.optStr("due_time_hhmm")?.trim()
    val parsedTime =
      if (!timeStr.isNullOrBlank()) {
        DateTimeUtils.parseTimeHhMmToMinutes(timeStr)
          ?: return ToolExecutionOutcome(errorJson("Некорректный формат времени '$timeStr'."))
      } else null

    val finalDueDay =
      if (clearDueDate) {
        null
      } else {
        (parsedDue ?: task.dueDateEpochDay)
          ?: if (parsedTime != null) DateTimeUtils.currentEpochDay(context.timezoneId) else null
      }

    val finalDueTime =
      when {
        clearDueDate || clearDueTime -> null
        parsedTime != null -> parsedTime
        else -> task.dueTimeMinutes
      }

    val finalListId =
      args.optStr("list_name")?.let { resolveListId(it) } ?: task.listId
    val finalProjectId =
      args.optStr("project_name")?.let { resolveProjectId(it) } ?: task.projectId

    val saveRes =
      taskRepository.saveTask(
        TaskSaveRequest(
          existingId = task.id,
          title = args.optStr("new_title")?.trim()?.ifEmpty { null } ?: task.title,
          description = args.optStr("description")?.trim() ?: task.description,
          notes = args.optStr("notes")?.trim() ?: task.notes,
          dueDateEpochDay = finalDueDay,
          dueTimeMinutes = finalDueTime,
          priority = args.optStr("priority")?.let { parsePriorityOrNull(it) } ?: task.priority,
          listId = finalListId,
          projectId = finalProjectId,
          isPinned = args.optBool("is_pinned") ?: task.isPinned,
          isFavorite = args.optBool("is_favorite") ?: task.isFavorite,
          recurrenceType =
            args.optStr("recurrence")?.let { parseRecurrenceOrNull(it) } ?: task.recurrenceType,
          recurrenceIntervalDays = task.recurrenceIntervalDays,
          tagIds = finalTagIds,
          reminderOffsetsMinutes = existingReminders,
          subtasks = existingSubtasks,
        )
      )

    saveRes.onFailure {
      return ToolExecutionOutcome(errorJson(it.message ?: "Не удалось обновить задачу."))
    }

    val verified =
      dao.getTaskById(task.id)
        ?: return ToolExecutionOutcome(errorJson("Не удалось подтвердить обновление задачи."))

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "task" to taskSummaryJson(verified),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Задача обновлена",
          details = "«${verified.title}»",
          status = AiActionStatus.EXECUTED,
        ),
      referencedTaskId = verified.id,
      referencedTaskTitle = verified.title,
    )
  }

  private suspend fun handleCompleteTask(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetTask(args, context)
    if (resolved is TaskLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is TaskLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val task = (resolved as TaskLookupResult.Found).task
    val desiredCompleted = args.optBool("completed") ?: true

    if (context.previewSimpleCommands && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Ожидается подтверждение отметки задачи «${task.title}»."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = if (desiredCompleted) "Отметить выполненной" else "Вернуть в работу",
            details = "«${task.title}»",
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "complete_task",
            argsJson = args.toString(),
            title = if (desiredCompleted) "Отметить выполненной" else "Вернуть в работу",
            details = "«${task.title}»",
            isDestructive = false,
          ),
      )
    }

    if (task.isCompleted != desiredCompleted) {
      taskRepository.toggleTaskCompletion(task.id).onFailure {
        return ToolExecutionOutcome(errorJson(it.message ?: "Не удалось изменить статус задачи."))
      }
    }

    val verified = dao.getTaskById(task.id)
    val actionTitle = if (desiredCompleted) "Задача выполнена" else "Задача возвращена в работу"
    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "task" to (verified?.let { taskSummaryJson(it) } ?: JsonObject(emptyMap())),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = actionTitle,
          details = "«${task.title}»",
          status = AiActionStatus.EXECUTED,
        ),
      referencedTaskId = task.id,
      referencedTaskTitle = task.title,
    )
  }

  private suspend fun handleDeleteTask(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetTask(args, context)
    if (resolved is TaskLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is TaskLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val task = (resolved as TaskLookupResult.Found).task
    val permanent = args.optBool("permanent") == true

    if (context.confirmDestructiveActions && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to
                JsonPrimitive(
                  "Запросите у пользователя подтверждение: удалить задачу «${task.title}»" +
                    if (permanent) " навсегда" else " в корзину"
                ),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = if (permanent) "Удалить задачу навсегда" else "Удалить задачу в корзину",
            details = "«${task.title}»",
            isDestructive = true,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "delete_task",
            argsJson = args.toString(),
            title = if (permanent) "Удалить задачу навсегда" else "Удалить задачу в корзину",
            details = "«${task.title}»",
            isDestructive = true,
          ),
        referencedTaskId = task.id,
        referencedTaskTitle = task.title,
      )
    }

    if (permanent) {
      taskRepository.deletePermanently(task.id)
    } else {
      taskRepository.moveToTrash(task.id)
    }

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "deletedTitle" to JsonPrimitive(task.title),
            "permanent" to JsonPrimitive(permanent),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = if (permanent) "Задача удалена навсегда" else "Задача перемещена в корзину",
          details = "«${task.title}»",
          isDestructive = true,
          status = AiActionStatus.EXECUTED,
        ),
    )
  }

  private suspend fun handleBulkManageTasks(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val action = args.optStr("action")?.lowercase().orEmpty()
    if (action == "empty_trash") {
      val trashCount = dao.getAllTasksOnce().count { it.isDeleted }
      if (trashCount == 0) {
        return ToolExecutionOutcome(errorJson("Корзина уже пуста."))
      }
      if (context.confirmDestructiveActions && !bypassConfirmation) {
        return ToolExecutionOutcome(
          responseJson =
            JsonObject(
              mapOf(
                "status" to JsonPrimitive("awaiting_confirmation"),
                "message" to JsonPrimitive("Подтвердите очистку корзины ($trashCount задач)."),
              )
            ),
          actionPreview =
            AiActionPreview(
              title = "Очистить корзину",
              details = "Задач в корзине: $trashCount",
              isDestructive = true,
              status = AiActionStatus.AWAITING_CONFIRMATION,
            ),
          pendingAction =
            PendingToolAction(
              toolName = "bulk_manage_tasks",
              argsJson = args.toString(),
              title = "Очистить корзину",
              details = "Будет окончательно удалено задач: $trashCount",
              isDestructive = true,
            ),
        )
      }
      taskRepository.emptyTrash()
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(mapOf("status" to JsonPrimitive("ok"), "emptiedCount" to JsonPrimitive(trashCount))),
        actionPreview =
          AiActionPreview(
            title = "Корзина очищена",
            details = "Удалено задач: $trashCount",
            isDestructive = true,
            status = AiActionStatus.EXECUTED,
          ),
      )
    }

    val today = DateTimeUtils.currentEpochDay(context.timezoneId)
    val dateFilter = args.optStr("date_filter")?.lowercase() ?: "all"
    val statusFilter = args.optStr("status_filter")?.lowercase() ?: "active"
    val listId = args.optStr("list_name")?.let { resolveListId(it) }

    val matchingIds =
      dao.getAllTasksOnce()
        .filter { t ->
          if (t.isDeleted || t.isArchived) return@filter false
          if (listId != null && t.listId != listId) return@filter false
          val statusOk =
            when (statusFilter) {
              "active" -> !t.isCompleted
              "completed" -> t.isCompleted
              else -> true
            }
          if (!statusOk) return@filter false
          when (dateFilter) {
            "today" -> t.dueDateEpochDay == today
            "overdue" -> !t.isCompleted && t.dueDateEpochDay != null && t.dueDateEpochDay < today
            else -> true
          }
        }
        .map { it.id }
        .toSet()

    if (matchingIds.isEmpty()) {
      return ToolExecutionOutcome(errorJson("Не найдено подходящих задач для массовой операции."))
    }

    val isDestructive = action == "trash"
    val titleLabel =
      when (action) {
        "trash" -> "Удалить задачи в корзину (${matchingIds.size})"
        "complete" -> "Отметить выполненными (${matchingIds.size})"
        "reschedule" -> "Перенести срок задач (${matchingIds.size})"
        "set_priority" -> "Изменить приоритет задач (${matchingIds.size})"
        else -> return ToolExecutionOutcome(errorJson("Неподдерживаемое массовое действие: $action"))
      }

    if ((context.confirmDestructiveActions || context.previewSimpleCommands) && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Запросите подтверждение у пользователя: $titleLabel"),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = titleLabel,
            details = "Затронет задач: ${matchingIds.size}",
            isDestructive = isDestructive,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "bulk_manage_tasks",
            argsJson = args.toString(),
            title = titleLabel,
            details = "Затронет задач: ${matchingIds.size}",
            isDestructive = isDestructive,
          ),
      )
    }

    when (action) {
      "trash" -> taskRepository.bulkTrash(matchingIds)
      "complete" -> taskRepository.bulkComplete(matchingIds, true)
      "reschedule" -> {
        val newDay =
          args.optStr("new_due_date_iso")?.let { DateTimeUtils.parseIsoDateToEpochDay(it) }
        taskRepository.bulkReschedule(matchingIds, newDay)
      }
      "set_priority" -> {
        val prio = parsePriorityOrNull(args.optStr("new_priority")) ?: TaskPriority.HIGH
        taskRepository.bulkSetPriority(matchingIds, prio)
      }
    }

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "affectedCount" to JsonPrimitive(matchingIds.size),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = titleLabel,
          details = "Выполнено для ${matchingIds.size} задач",
          isDestructive = isDestructive,
          status = AiActionStatus.EXECUTED,
        ),
    )
  }

  private suspend fun handleCreateNote(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val content = args.optStr("content")?.trim().orEmpty()
    val title = args.optStr("title")?.trim().orEmpty()
    if (content.isEmpty() && title.isEmpty()) {
      return ToolExecutionOutcome(errorJson("Текст заметки пуст."))
    }

    if (context.previewSimpleCommands && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Подтвердите создание заметки."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Создать заметку",
            details = title.ifEmpty { content.take(60) },
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "create_note",
            argsJson = args.toString(),
            title = "Создать заметку",
            details = title.ifEmpty { content.take(60) },
            isDestructive = false,
          ),
      )
    }

    val noteId =
      taskRepository.saveNote(
        title = title,
        content = content.ifEmpty { title },
        isPinned = args.optBool("is_pinned") ?: false,
        isFavorite = args.optBool("is_favorite") ?: false,
      ).getOrElse {
        return ToolExecutionOutcome(errorJson(it.message ?: "Не удалось сохранить заметку."))
      }

    val verified =
      dao.getNoteById(noteId)
        ?: return ToolExecutionOutcome(errorJson("Не удалось подтвердить сохранение заметки."))

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "note" to noteSummaryJson(verified),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Создана заметка",
          details = "«${verified.title}»",
          status = AiActionStatus.EXECUTED,
        ),
      referencedNoteId = verified.id,
      referencedNoteTitle = verified.title,
    )
  }

  private suspend fun handleSearchNotes(args: JsonObject): ToolExecutionOutcome {
    val q = args.optStr("query")?.trim()?.lowercase().orEmpty()
    val notes =
      dao.getAllNotesOnce().filter { n ->
        !n.isDeleted &&
          (q.isEmpty() || n.title.lowercase().contains(q) || n.content.lowercase().contains(q))
      }
    val single = notes.singleOrNull()
    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "count" to JsonPrimitive(notes.size),
            "notes" to JsonArray(notes.take(20).map { noteSummaryJson(it) }),
          )
        ),
      referencedNoteId = single?.id,
      referencedNoteTitle = single?.title,
    )
  }

  private suspend fun handleUpdateNote(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetNote(args, context)
    if (resolved is NoteLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is NoteLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val note = (resolved as NoteLookupResult.Found).note

    if (context.previewSimpleCommands && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Подтвердите изменение заметки «${note.title}»."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Обновить заметку",
            details = "«${note.title}»",
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "update_note",
            argsJson = args.toString(),
            title = "Обновить заметку",
            details = "«${note.title}»",
            isDestructive = false,
          ),
      )
    }

    val appended = args.optStr("append_content")?.trim()
    val finalContent =
      when {
        args.optStr("new_content") != null -> args.optStr("new_content")!!.trim()
        !appended.isNullOrEmpty() ->
          if (note.content.isBlank()) appended else "${note.content}\n$appended"
        else -> note.content
      }
    val finalTitle = args.optStr("new_title")?.trim()?.ifEmpty { null } ?: note.title

    taskRepository.saveNote(
      id = note.id,
      title = finalTitle,
      content = finalContent,
      colorHex = note.colorHex,
      isPinned = args.optBool("is_pinned") ?: note.isPinned,
      isFavorite = args.optBool("is_favorite") ?: note.isFavorite,
    ).onFailure {
      return ToolExecutionOutcome(errorJson(it.message ?: "Ошибка обновления заметки."))
    }

    val verified = dao.getNoteById(note.id) ?: note
    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "verified" to JsonPrimitive(true),
            "note" to noteSummaryJson(verified),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Заметка обновлена",
          details = "«${verified.title}»",
          status = AiActionStatus.EXECUTED,
        ),
      referencedNoteId = verified.id,
      referencedNoteTitle = verified.title,
    )
  }

  private suspend fun handleDeleteNote(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetNote(args, context)
    if (resolved is NoteLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is NoteLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val note = (resolved as NoteLookupResult.Found).note

    if (context.confirmDestructiveActions && !bypassConfirmation) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Запросите подтверждение удаления заметки «${note.title}»."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Удалить заметку",
            details = "«${note.title}»",
            isDestructive = true,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "delete_note",
            argsJson = args.toString(),
            title = "Удалить заметку",
            details = "«${note.title}»",
            isDestructive = true,
          ),
        referencedNoteId = note.id,
        referencedNoteTitle = note.title,
      )
    }

    taskRepository.deleteNote(note.id)
    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "deletedTitle" to JsonPrimitive(note.title),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Заметка удалена",
          details = "«${note.title}»",
          isDestructive = true,
          status = AiActionStatus.EXECUTED,
        ),
    )
  }

  private suspend fun handleConvertNoteToTask(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val resolved = resolveTargetNote(args, context)
    if (resolved is NoteLookupResult.Error) return ToolExecutionOutcome(resolved.json)
    if (resolved is NoteLookupResult.Ambiguous) return ToolExecutionOutcome(resolved.json)
    val note = (resolved as NoteLookupResult.Found).note

    val dueEpoch = args.optStr("due_date_iso")?.let { DateTimeUtils.parseIsoDateToEpochDay(it) }
    val priority = parsePriorityOrNull(args.optStr("priority")) ?: TaskPriority.NORMAL
    val deleteSource = args.optBool("delete_source_note") == true

    if ((deleteSource && context.confirmDestructiveActions || context.previewSimpleCommands) &&
      !bypassConfirmation
    ) {
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Подтвердите преобразование заметки «${note.title}» в задачу."),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = "Преобразовать заметку в задачу",
            details = "«${note.title}»",
            isDestructive = deleteSource,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "convert_note_to_task",
            argsJson = args.toString(),
            title = "Преобразовать заметку в задачу",
            details = "«${note.title}»",
            isDestructive = deleteSource,
          ),
      )
    }

    val taskId =
      taskRepository.convertNoteToTask(note.id, dueEpoch, priority, deleteSource).getOrElse {
        return ToolExecutionOutcome(errorJson(it.message ?: "Не удалось преобразовать заметку."))
      }

    return ToolExecutionOutcome(
      responseJson =
        JsonObject(
          mapOf(
            "status" to JsonPrimitive("ok"),
            "createdTaskId" to JsonPrimitive(taskId),
            "title" to JsonPrimitive(note.title),
          )
        ),
      actionPreview =
        AiActionPreview(
          title = "Заметка преобразована в задачу",
          details = "«${note.title}»",
          status = AiActionStatus.EXECUTED,
        ),
      referencedTaskId = taskId,
      referencedTaskTitle = note.title,
    )
  }

  private suspend fun handleCreateListOrProject(
    args: JsonObject,
    context: AiContextSnapshot,
    bypassConfirmation: Boolean,
  ): ToolExecutionOutcome {
    val type = args.optStr("type")?.lowercase() ?: "list"
    val name = args.optStr("name")?.trim().orEmpty()
    if (name.isEmpty()) return ToolExecutionOutcome(errorJson("Укажите название."))

    if (context.previewSimpleCommands && !bypassConfirmation) {
      val label = if (type == "project") "Создать проект" else "Создать список"
      return ToolExecutionOutcome(
        responseJson =
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("awaiting_confirmation"),
              "message" to JsonPrimitive("Подтвердите создание: $name"),
            )
          ),
        actionPreview =
          AiActionPreview(
            title = label,
            details = name,
            status = AiActionStatus.AWAITING_CONFIRMATION,
          ),
        pendingAction =
          PendingToolAction(
            toolName = "create_list_or_project",
            argsJson = args.toString(),
            title = label,
            details = name,
            isDestructive = false,
          ),
      )
    }

    return if (type == "project") {
      val id =
        taskRepository.saveProject(
          name = name,
          description = args.optStr("description")?.trim().orEmpty(),
          colorHex = 0xFF0EA5E9,
          deadlineEpochDay = null,
          isPinned = false,
        )
      ToolExecutionOutcome(
        responseJson = JsonObject(mapOf("status" to JsonPrimitive("ok"), "projectId" to JsonPrimitive(id))),
        actionPreview = AiActionPreview("Создан проект", name, status = AiActionStatus.EXECUTED),
      )
    } else {
      val id =
        taskRepository.saveList(
          name = name,
          iconKey = "folder",
          colorHex = 0xFF4F46E5,
          isPinned = false,
          isHidden = false,
          notificationsEnabled = true,
        )
      ToolExecutionOutcome(
        responseJson = JsonObject(mapOf("status" to JsonPrimitive("ok"), "listId" to JsonPrimitive(id))),
        actionPreview = AiActionPreview("Создан список", name, status = AiActionStatus.EXECUTED),
      )
    }
  }

  private sealed interface TaskLookupResult {
    data class Found(val task: TaskEntity) : TaskLookupResult
    data class Ambiguous(val json: JsonObject) : TaskLookupResult
    data class Error(val json: JsonObject) : TaskLookupResult
  }

  private suspend fun resolveTargetTask(
    args: JsonObject,
    context: AiContextSnapshot,
  ): TaskLookupResult {
    val explicitId = args.optLong("task_id")
    val search = args.optStr("search_title")?.trim()?.lowercase()
    val allActive = dao.getAllTasksOnce().filter { !it.isDeleted && !it.isArchived }

    if (explicitId != null && explicitId > 0L) {
      val found = allActive.firstOrNull { it.id == explicitId }
        ?: return TaskLookupResult.Error(errorJson("Задача с ID $explicitId не найдена."))
      return TaskLookupResult.Found(found)
    }

    if (search.isNullOrBlank()) {
      val lastId = context.lastTaskId
      if (lastId != null) {
        val last = allActive.firstOrNull { it.id == lastId }
        if (last != null) return TaskLookupResult.Found(last)
      }
      return TaskLookupResult.Error(errorJson("Укажите название задачи или ID."))
    }

    val exact = allActive.filter { it.title.equals(search, ignoreCase = true) }
    if (exact.size == 1) return TaskLookupResult.Found(exact.first())

    val partial = allActive.filter { it.title.lowercase().contains(search) }
    return when {
      partial.isEmpty() ->
        TaskLookupResult.Error(errorJson("Не найдено активных задач по запросу «$search»."))
      partial.size == 1 -> TaskLookupResult.Found(partial.first())
      else ->
        TaskLookupResult.Ambiguous(
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("ambiguous"),
              "message" to JsonPrimitive("Найдено несколько задач. Уточните у пользователя, какая именно нужна."),
              "candidates" to JsonArray(partial.take(5).map { taskSummaryJson(it) }),
            )
          )
        )
    }
  }

  private sealed interface NoteLookupResult {
    data class Found(val note: NoteEntity) : NoteLookupResult
    data class Ambiguous(val json: JsonObject) : NoteLookupResult
    data class Error(val json: JsonObject) : NoteLookupResult
  }

  private suspend fun resolveTargetNote(
    args: JsonObject,
    context: AiContextSnapshot,
  ): NoteLookupResult {
    val explicitId = args.optLong("note_id")
    val search = args.optStr("search_title")?.trim()?.lowercase()
    val allNotes = dao.getAllNotesOnce().filter { !it.isDeleted }

    if (explicitId != null && explicitId > 0L) {
      val found = allNotes.firstOrNull { it.id == explicitId }
        ?: return NoteLookupResult.Error(errorJson("Заметка с ID $explicitId не найдена."))
      return NoteLookupResult.Found(found)
    }

    if (search.isNullOrBlank()) {
      val lastId = context.lastNoteId
      if (lastId != null) {
        val last = allNotes.firstOrNull { it.id == lastId }
        if (last != null) return NoteLookupResult.Found(last)
      }
      return NoteLookupResult.Error(errorJson("Укажите название заметки или ID."))
    }

    val exact = allNotes.filter { it.title.equals(search, ignoreCase = true) }
    if (exact.size == 1) return NoteLookupResult.Found(exact.first())

    val partial =
      allNotes.filter {
        it.title.lowercase().contains(search) || it.content.lowercase().contains(search)
      }
    return when {
      partial.isEmpty() ->
        NoteLookupResult.Error(errorJson("Заметка по запросу «$search» не найдена."))
      partial.size == 1 -> NoteLookupResult.Found(partial.first())
      else ->
        NoteLookupResult.Ambiguous(
          JsonObject(
            mapOf(
              "status" to JsonPrimitive("ambiguous"),
              "message" to JsonPrimitive("Найдено несколько заметок. Уточните у пользователя."),
              "candidates" to JsonArray(partial.take(5).map { noteSummaryJson(it) }),
            )
          )
        )
    }
  }

  private suspend fun resolveListId(name: String?): Long? {
    val clean = name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return dao.getAllListsOnce().firstOrNull { it.name.lowercase().contains(clean) }?.id
  }

  private suspend fun resolveProjectId(name: String?): Long? {
    val clean = name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return dao.getAllProjectsOnce().firstOrNull { !it.isArchived && it.name.lowercase().contains(clean) }?.id
  }

  private suspend fun resolveOrCreateTagIds(names: List<String>): Set<Long> {
    if (names.isEmpty()) return emptySet()
    val existing = dao.getAllTagsOnce()
    val result = mutableSetOf<Long>()
    names.forEach { raw ->
      val clean = raw.trim()
      if (clean.isNotEmpty()) {
        val found = existing.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (found != null) {
          result.add(found.id)
        } else {
          val newId = taskRepository.saveTag(name = clean, colorHex = 0xFF8B5CF6)
          if (newId > 0L) result.add(newId)
        }
      }
    }
    return result
  }

  private fun parsePriorityOrNull(raw: String?): TaskPriority? =
    when (raw?.trim()?.uppercase()) {
      "LOW", "НИЗКИЙ" -> TaskPriority.LOW
      "NORMAL", "ОБЫЧНЫЙ" -> TaskPriority.NORMAL
      "HIGH", "ВЫСОКИЙ" -> TaskPriority.HIGH
      "CRITICAL", "КРИТИЧЕСКИЙ", "СРОЧНЫЙ" -> TaskPriority.CRITICAL
      else -> null
    }

  private fun parseRecurrenceOrNull(raw: String?): RecurrenceType? =
    when (raw?.trim()?.uppercase()) {
      "NONE" -> RecurrenceType.NONE
      "DAILY" -> RecurrenceType.DAILY
      "WEEKLY" -> RecurrenceType.WEEKLY
      "MONTHLY" -> RecurrenceType.MONTHLY
      "YEARLY" -> RecurrenceType.YEARLY
      else -> null
    }

  private fun taskSummaryJson(
    t: TaskEntity,
    listName: String? = null,
    projectName: String? = null,
  ): JsonObject =
    JsonObject(
      buildMap {
        put("id", JsonPrimitive(t.id))
        put("title", JsonPrimitive(t.title))
        if (t.description.isNotBlank()) put("description", JsonPrimitive(t.description))
        t.dueDateEpochDay?.let { put("dueDateIso", JsonPrimitive(DateTimeUtils.epochDayToIsoDate(it))) }
        t.dueTimeMinutes?.let { put("dueTime", JsonPrimitive(formatMinutes24(it))) }
        put("priority", JsonPrimitive(t.priority.name))
        put("isCompleted", JsonPrimitive(t.isCompleted))
        put("isPinned", JsonPrimitive(t.isPinned))
        put("isFavorite", JsonPrimitive(t.isFavorite))
        listName?.let { put("listName", JsonPrimitive(it)) }
        projectName?.let { put("projectName", JsonPrimitive(it)) }
      }
    )

  private fun noteSummaryJson(n: NoteEntity): JsonObject =
    JsonObject(
      mapOf(
        "id" to JsonPrimitive(n.id),
        "title" to JsonPrimitive(n.title),
        "contentPreview" to JsonPrimitive(n.content.take(180)),
        "isPinned" to JsonPrimitive(n.isPinned),
        "isFavorite" to JsonPrimitive(n.isFavorite),
      )
    )

  private fun errorJson(message: String): JsonObject =
    JsonObject(
      mapOf(
        "status" to JsonPrimitive("error"),
        "error" to JsonPrimitive(message),
      )
    )

  private fun formatMinutes24(minutes: Int): String =
    String.format(java.util.Locale.US, "%02d:%02d", (minutes / 60).coerceIn(0, 23), (minutes % 60).coerceIn(0, 59))

  private fun JsonObject.optStr(key: String): String? =
    this[key]?.jsonPrimitive?.contentOrNull

  private fun JsonObject.optLong(key: String): Long? =
    this[key]?.jsonPrimitive?.longOrNull

  private fun JsonObject.optInt(key: String): Int? =
    this[key]?.jsonPrimitive?.longOrNull?.toInt()

  private fun JsonObject.optBool(key: String): Boolean? =
    this[key]?.jsonPrimitive?.booleanOrNull

  private fun JsonObject.optStrList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
}
