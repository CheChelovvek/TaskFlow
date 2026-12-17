package com.example.model

import com.example.data.db.AttachmentEntity
import com.example.data.db.ProjectEntity
import com.example.data.db.ReminderEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskHistoryEntity
import com.example.data.db.TaskListEntity

enum class TaskPriority(val label: String, val weight: Int, val colorHex: Long) {
  LOW("Низкий", 1, 0xFF64748B),
  NORMAL("Обычный", 2, 0xFF3B82F6),
  HIGH("Высокий", 3, 0xFFF59E0B),
  CRITICAL("Критический", 4, 0xFFEF4444),
}

enum class RecurrenceType(val label: String) {
  NONE("Без повторения"),
  DAILY("Ежедневно"),
  WEEKLY("Еженедельно"),
  MONTHLY("Ежемесячно"),
  YEARLY("Ежегодно"),
  CUSTOM("Свой интервал"),
}

enum class HistoryAction(val label: String) {
  CREATED("Создана"),
  EDITED("Изменена"),
  COMPLETED("Выполнена"),
  REOPENED("Возвращена в работу"),
  RESCHEDULED("Перенесена дата"),
  PRIORITY_CHANGED("Изменён приоритет"),
  MOVED_LIST("Перемещена в список"),
  ARCHIVED("Отправлена в архив"),
  UNARCHIVED("Восстановлена из архива"),
  TRASHED("Удалена в корзину"),
  RESTORED("Восстановлена из корзины"),
  DUPLICATED("Дублирована"),
  RECURRENCE_SPAWNED("Создан следующий повтор"),
}

enum class SyncStatus {
  LOCAL_ONLY,
  PENDING_SYNC,
  SYNCED,
}

enum class DateFilterOption(val label: String) {
  ALL("Любая дата"),
  TODAY("Сегодня"),
  TOMORROW("Завтра"),
  THIS_WEEK("Эта неделя"),
  OVERDUE("Просроченные"),
  NO_DATE("Без срока"),
}

enum class StatusFilterOption(val label: String) {
  ACTIVE("Активные"),
  COMPLETED("Выполненные"),
  ALL("Все"),
}

data class SmartFilterConfig(
  val query: String = "",
  val dateFilter: DateFilterOption = DateFilterOption.ALL,
  val statusFilter: StatusFilterOption = StatusFilterOption.ACTIVE,
  val priorities: Set<TaskPriority> = emptySet(),
  val listIds: Set<Long> = emptySet(),
  val projectIds: Set<Long> = emptySet(),
  val tagIds: Set<Long> = emptySet(),
  val onlyFavorites: Boolean = false,
  val onlyWithReminders: Boolean = false,
  val sortOrder: TaskSortOrder = TaskSortOrder.DUE_DATE,
)

data class TaskWithDetails(
  val task: TaskEntity,
  val subtasks: List<SubtaskEntity> = emptyList(),
  val tags: List<TagEntity> = emptyList(),
  val reminders: List<ReminderEntity> = emptyList(),
  val attachments: List<AttachmentEntity> = emptyList(),
  val list: TaskListEntity? = null,
  val project: ProjectEntity? = null,
  val history: List<TaskHistoryEntity> = emptyList(),
) {
  val subtaskTotal: Int
    get() = subtasks.size

  val subtaskDone: Int
    get() = subtasks.count { it.isCompleted }

  val subtaskProgress: Float
    get() = if (subtasks.isEmpty()) 0f else subtaskDone.toFloat() / subtasks.size.toFloat()
}

sealed class UndoableAction {
  data class CompleteTask(val taskId: Long, val previousCompleted: Boolean, val spawnedTaskId: Long?) :
    UndoableAction()

  data class TrashTask(val taskId: Long) : UndoableAction()

  data class RescheduleTask(val taskId: Long, val previousEpochDay: Long?, val previousTimeMinutes: Int?) :
    UndoableAction()

  data class ArchiveTask(val taskId: Long, val previousArchived: Boolean) : UndoableAction()
}
