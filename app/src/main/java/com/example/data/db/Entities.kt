package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.model.HistoryAction
import com.example.model.RecurrenceType
import com.example.model.SyncStatus
import com.example.model.TaskPriority
import java.util.UUID

class TaskFlowTypeConverters {
  @TypeConverter fun fromPriority(v: TaskPriority): String = v.name
  @TypeConverter fun toPriority(v: String): TaskPriority =
    TaskPriority.entries.firstOrNull { it.name == v } ?: TaskPriority.NORMAL

  @TypeConverter fun fromRecurrence(v: RecurrenceType): String = v.name
  @TypeConverter fun toRecurrence(v: String): RecurrenceType =
    RecurrenceType.entries.firstOrNull { it.name == v } ?: RecurrenceType.NONE

  @TypeConverter fun fromHistoryAction(v: HistoryAction): String = v.name
  @TypeConverter fun toHistoryAction(v: String): HistoryAction =
    HistoryAction.entries.firstOrNull { it.name == v } ?: HistoryAction.EDITED

  @TypeConverter fun fromSyncStatus(v: SyncStatus): String = v.name
  @TypeConverter fun toSyncStatus(v: String): SyncStatus =
    SyncStatus.entries.firstOrNull { it.name == v } ?: SyncStatus.LOCAL_ONLY
}

@Entity(tableName = "task_lists")
data class TaskListEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val syncId: String = UUID.randomUUID().toString(),
  val name: String,
  val iconKey: String = "inbox",
  val colorHex: Long = 0xFF4F46E5,
  val isPinned: Boolean = false,
  val isHidden: Boolean = false,
  val notificationsEnabled: Boolean = true,
  val sortOrder: Int = 0,
  val isDemo: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

@Entity(tableName = "projects")
data class ProjectEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val syncId: String = UUID.randomUUID().toString(),
  val name: String,
  val description: String = "",
  val colorHex: Long = 0xFF0EA5E9,
  val deadlineEpochDay: Long? = null,
  val isPinned: Boolean = false,
  val isArchived: Boolean = false,
  val sortOrder: Int = 0,
  val isDemo: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

@Entity(
  tableName = "tasks",
  indices = [
    Index("listId"),
    Index("projectId"),
    Index("dueDateEpochDay"),
    Index("isDeleted"),
    Index("isArchived"),
  ],
)
data class TaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val syncId: String = UUID.randomUUID().toString(),
  val title: String,
  val description: String = "",
  val notes: String = "",
  val dueDateEpochDay: Long? = null,
  val dueTimeMinutes: Int? = null,
  val priority: TaskPriority = TaskPriority.NORMAL,
  val listId: Long? = null,
  val projectId: Long? = null,
  val isCompleted: Boolean = false,
  val completedAtMillis: Long? = null,
  val isPinned: Boolean = false,
  val isFavorite: Boolean = false,
  val isArchived: Boolean = false,
  val isDeleted: Boolean = false,
  val deletedAtMillis: Long? = null,
  val recurrenceType: RecurrenceType = RecurrenceType.NONE,
  val recurrenceIntervalDays: Int = 1,
  val sortOrder: Int = 0,
  val isDemo: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

@Entity(
  tableName = "subtasks",
  foreignKeys = [
    ForeignKey(
      entity = TaskEntity::class,
      parentColumns = ["id"],
      childColumns = ["taskId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("taskId"), Index("parentSubtaskId")],
)
data class SubtaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val parentSubtaskId: Long? = null,
  val title: String,
  val isCompleted: Boolean = false,
  val sortOrder: Int = 0,
)

@Entity(tableName = "tags")
data class TagEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val colorHex: Long = 0xFF8B5CF6,
  val isDemo: Boolean = false,
)

@Entity(
  tableName = "task_tag_cross_ref",
  primaryKeys = ["taskId", "tagId"],
  foreignKeys = [
    ForeignKey(
      entity = TaskEntity::class,
      parentColumns = ["id"],
      childColumns = ["taskId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = TagEntity::class,
      parentColumns = ["id"],
      childColumns = ["tagId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index("tagId")],
)
data class TaskTagCrossRef(
  @ColumnInfo(index = true) val taskId: Long,
  val tagId: Long,
)

@Entity(
  tableName = "reminders",
  foreignKeys = [
    ForeignKey(
      entity = TaskEntity::class,
      parentColumns = ["id"],
      childColumns = ["taskId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("taskId")],
)
data class ReminderEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val offsetMinutesBefore: Int = 15,
  val triggerAtMillis: Long = 0L,
  val isEnabled: Boolean = true,
)

@Entity(
  tableName = "attachments",
  foreignKeys = [
    ForeignKey(
      entity = TaskEntity::class,
      parentColumns = ["id"],
      childColumns = ["taskId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("taskId")],
)
data class AttachmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val displayName: String,
  val uriString: String,
  val mimeType: String = "*/*",
  val addedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "task_history",
  foreignKeys = [
    ForeignKey(
      entity = TaskEntity::class,
      parentColumns = ["id"],
      childColumns = ["taskId"],
      onDelete = ForeignKey.CASCADE,
    )
  ],
  indices = [Index("taskId")],
)
data class TaskHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val actionType: HistoryAction,
  val details: String = "",
  val timestampMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "completion_logs")
data class CompletionLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val taskTitle: String,
  val listId: Long? = null,
  val projectId: Long? = null,
  val priority: TaskPriority = TaskPriority.NORMAL,
  val completedAtMillis: Long = System.currentTimeMillis(),
  val completedEpochDay: Long,
  val isDemo: Boolean = false,
)

@Entity(tableName = "smart_lists")
data class SmartListEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val iconKey: String = "filter",
  val colorHex: Long = 0xFF0EA5E9,
  val filterJson: String,
  val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notes", indices = [Index("isDeleted"), Index("isPinned")])
data class NoteEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val syncId: String = UUID.randomUUID().toString(),
  val title: String,
  val content: String,
  val colorHex: Long = 0xFF4F46E5,
  val isPinned: Boolean = false,
  val isFavorite: Boolean = false,
  val isDeleted: Boolean = false,
  val isDemo: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ai_command_history", indices = [Index("timestampMillis")])
data class AiCommandHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val userInput: String,
  val assistantReply: String,
  val executedActionsSummary: String = "",
  val isVoiceInput: Boolean = false,
  val isPlaceholderResponse: Boolean = false,
  val timestampMillis: Long = System.currentTimeMillis(),
)
