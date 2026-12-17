package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskFlowDao {

  // --- Reactive Streams ---
  @Query("SELECT * FROM tasks ORDER BY sortOrder ASC, createdAtMillis DESC")
  fun observeAllTasks(): Flow<List<TaskEntity>>

  @Query("SELECT * FROM subtasks ORDER BY sortOrder ASC, id ASC")
  fun observeAllSubtasks(): Flow<List<SubtaskEntity>>

  @Query("SELECT * FROM task_lists ORDER BY isPinned DESC, sortOrder ASC, id ASC")
  fun observeAllLists(): Flow<List<TaskListEntity>>

  @Query("SELECT * FROM projects ORDER BY isPinned DESC, sortOrder ASC, id ASC")
  fun observeAllProjects(): Flow<List<ProjectEntity>>

  @Query("SELECT * FROM tags ORDER BY name ASC")
  fun observeAllTags(): Flow<List<TagEntity>>

  @Query("SELECT * FROM task_tag_cross_ref")
  fun observeAllTaskTagRefs(): Flow<List<TaskTagCrossRef>>

  @Query("SELECT * FROM reminders ORDER BY offsetMinutesBefore ASC")
  fun observeAllReminders(): Flow<List<ReminderEntity>>

  @Query("SELECT * FROM attachments ORDER BY addedAtMillis DESC")
  fun observeAllAttachments(): Flow<List<AttachmentEntity>>

  @Query("SELECT * FROM task_history ORDER BY timestampMillis DESC")
  fun observeAllHistory(): Flow<List<TaskHistoryEntity>>

  @Query("SELECT * FROM completion_logs ORDER BY completedAtMillis DESC")
  fun observeAllCompletionLogs(): Flow<List<CompletionLogEntity>>

  @Query("SELECT * FROM smart_lists ORDER BY createdAtMillis DESC")
  fun observeAllSmartLists(): Flow<List<SmartListEntity>>

  @Query("SELECT * FROM notes WHERE isDeleted = 0 ORDER BY isPinned DESC, updatedAtMillis DESC")
  fun observeActiveNotes(): Flow<List<NoteEntity>>

  @Query("SELECT * FROM ai_command_history ORDER BY timestampMillis DESC LIMIT 100")
  fun observeAiCommandHistory(): Flow<List<AiCommandHistoryEntity>>

  // --- One-shot snapshot reads (Backup / Boot / Sync) ---
  @Query("SELECT * FROM tasks")
  suspend fun getAllTasksOnce(): List<TaskEntity>

  @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
  suspend fun getTaskById(id: Long): TaskEntity?

  @Query("SELECT * FROM subtasks")
  suspend fun getAllSubtasksOnce(): List<SubtaskEntity>

  @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
  suspend fun getSubtasksForTask(taskId: Long): List<SubtaskEntity>

  @Query("SELECT * FROM task_lists")
  suspend fun getAllListsOnce(): List<TaskListEntity>

  @Query("SELECT * FROM task_lists WHERE id = :id LIMIT 1")
  suspend fun getListById(id: Long): TaskListEntity?

  @Query("SELECT * FROM projects")
  suspend fun getAllProjectsOnce(): List<ProjectEntity>

  @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
  suspend fun getProjectById(id: Long): ProjectEntity?

  @Query("SELECT * FROM tags")
  suspend fun getAllTagsOnce(): List<TagEntity>

  @Query("SELECT * FROM task_tag_cross_ref")
  suspend fun getAllTaskTagRefsOnce(): List<TaskTagCrossRef>

  @Query("SELECT * FROM reminders")
  suspend fun getAllRemindersOnce(): List<ReminderEntity>

  @Query("SELECT * FROM reminders WHERE taskId = :taskId")
  suspend fun getRemindersForTask(taskId: Long): List<ReminderEntity>

  @Query("SELECT * FROM attachments")
  suspend fun getAllAttachmentsOnce(): List<AttachmentEntity>

  @Query("SELECT * FROM attachments WHERE taskId = :taskId")
  suspend fun getAttachmentsForTask(taskId: Long): List<AttachmentEntity>

  @Query("SELECT * FROM task_history")
  suspend fun getAllHistoryOnce(): List<TaskHistoryEntity>

  @Query("SELECT * FROM completion_logs")
  suspend fun getAllCompletionLogsOnce(): List<CompletionLogEntity>

  @Query("SELECT * FROM smart_lists")
  suspend fun getAllSmartListsOnce(): List<SmartListEntity>

  @Query("SELECT * FROM notes")
  suspend fun getAllNotesOnce(): List<NoteEntity>

  @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
  suspend fun getNoteById(id: Long): NoteEntity?

  @Query("SELECT * FROM ai_command_history ORDER BY timestampMillis DESC")
  suspend fun getAllAiCommandHistoryOnce(): List<AiCommandHistoryEntity>

  // --- Mutations ---
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTask(task: TaskEntity): Long

  @Update
  suspend fun updateTask(task: TaskEntity)

  @Query("DELETE FROM tasks WHERE id = :id")
  suspend fun deleteTaskPermanently(id: Long)

  @Query("DELETE FROM tasks WHERE isDeleted = 1")
  suspend fun emptyTrash()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSubtask(subtask: SubtaskEntity): Long

  @Update
  suspend fun updateSubtask(subtask: SubtaskEntity)

  @Query("DELETE FROM subtasks WHERE id = :id OR parentSubtaskId = :id")
  suspend fun deleteSubtaskTree(id: Long)

  @Query("DELETE FROM subtasks WHERE taskId = :taskId")
  suspend fun deleteSubtasksForTask(taskId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertList(list: TaskListEntity): Long

  @Update
  suspend fun updateList(list: TaskListEntity)

  @Query("DELETE FROM task_lists WHERE id = :id")
  suspend fun deleteList(id: Long)

  @Query("UPDATE tasks SET listId = NULL WHERE listId = :listId")
  suspend fun clearListFromTasks(listId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertProject(project: ProjectEntity): Long

  @Update
  suspend fun updateProject(project: ProjectEntity)

  @Query("DELETE FROM projects WHERE id = :id")
  suspend fun deleteProject(id: Long)

  @Query("UPDATE tasks SET projectId = NULL WHERE projectId = :projectId")
  suspend fun clearProjectFromTasks(projectId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTag(tag: TagEntity): Long

  @Update
  suspend fun updateTag(tag: TagEntity)

  @Query("DELETE FROM tags WHERE id = :id")
  suspend fun deleteTag(id: Long)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTaskTagRef(ref: TaskTagCrossRef)

  @Query("DELETE FROM task_tag_cross_ref WHERE taskId = :taskId")
  suspend fun clearTagsForTask(taskId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReminder(reminder: ReminderEntity): Long

  @Query("DELETE FROM reminders WHERE taskId = :taskId")
  suspend fun clearRemindersForTask(taskId: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAttachment(attachment: AttachmentEntity): Long

  @Query("DELETE FROM attachments WHERE id = :id")
  suspend fun deleteAttachment(id: Long)

  @Insert
  suspend fun insertHistory(history: TaskHistoryEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCompletionLog(log: CompletionLogEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSmartList(smartList: SmartListEntity): Long

  @Query("DELETE FROM smart_lists WHERE id = :id")
  suspend fun deleteSmartList(id: Long)

  // --- Notes & AI Command History ---
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNote(note: NoteEntity): Long

  @Update
  suspend fun updateNote(note: NoteEntity)

  @Query("DELETE FROM notes WHERE id = :id")
  suspend fun deleteNotePermanently(id: Long)

  @Insert
  suspend fun insertAiCommandHistory(entry: AiCommandHistoryEntity): Long

  @Query("DELETE FROM ai_command_history")
  suspend fun clearAllAiCommandHistory()

  // --- Demo mode cleanup ---
  @Query("DELETE FROM tasks WHERE isDemo = 1")
  suspend fun deleteDemoTasks()

  @Query("DELETE FROM task_lists WHERE isDemo = 1")
  suspend fun deleteDemoLists()

  @Query("DELETE FROM projects WHERE isDemo = 1")
  suspend fun deleteDemoProjects()

  @Query("DELETE FROM tags WHERE isDemo = 1")
  suspend fun deleteDemoTags()

  @Query("DELETE FROM completion_logs WHERE isDemo = 1")
  suspend fun deleteDemoCompletionLogs()

  @Query("DELETE FROM notes WHERE isDemo = 1")
  suspend fun deleteDemoNotes()

  // --- Full Restore Transaction ---
  @Query("DELETE FROM task_tag_cross_ref")
  suspend fun clearAllTaskTags()

  @Query("DELETE FROM subtasks")
  suspend fun clearAllSubtasks()

  @Query("DELETE FROM reminders")
  suspend fun clearAllReminders()

  @Query("DELETE FROM attachments")
  suspend fun clearAllAttachments()

  @Query("DELETE FROM task_history")
  suspend fun clearAllHistory()

  @Query("DELETE FROM completion_logs")
  suspend fun clearAllCompletionLogs()

  @Query("DELETE FROM smart_lists")
  suspend fun clearAllSmartLists()

  @Query("DELETE FROM tasks")
  suspend fun clearAllTasks()

  @Query("DELETE FROM tags")
  suspend fun clearAllTags()

  @Query("DELETE FROM projects")
  suspend fun clearAllProjects()

  @Query("DELETE FROM task_lists")
  suspend fun clearAllLists()

  @Query("DELETE FROM notes")
  suspend fun clearAllNotes()

  @Transaction
  suspend fun replaceEntireDatabase(
    lists: List<TaskListEntity>,
    projects: List<ProjectEntity>,
    tags: List<TagEntity>,
    tasks: List<TaskEntity>,
    subtasks: List<SubtaskEntity>,
    taskTags: List<TaskTagCrossRef>,
    reminders: List<ReminderEntity>,
    attachments: List<AttachmentEntity>,
    history: List<TaskHistoryEntity>,
    completionLogs: List<CompletionLogEntity>,
    smartLists: List<SmartListEntity>,
    notes: List<NoteEntity> = emptyList(),
  ) {
    clearAllTaskTags()
    clearAllSubtasks()
    clearAllReminders()
    clearAllAttachments()
    clearAllHistory()
    clearAllCompletionLogs()
    clearAllSmartLists()
    clearAllTasks()
    clearAllTags()
    clearAllProjects()
    clearAllLists()
    clearAllNotes()

    lists.forEach { insertList(it) }
    projects.forEach { insertProject(it) }
    tags.forEach { insertTag(it) }
    tasks.forEach { insertTask(it) }
    subtasks.forEach { insertSubtask(it) }
    taskTags.forEach { insertTaskTagRef(it) }
    reminders.forEach { insertReminder(it) }
    attachments.forEach { insertAttachment(it) }
    history.forEach { insertHistory(it) }
    completionLogs.forEach { insertCompletionLog(it) }
    smartLists.forEach { insertSmartList(it) }
    notes.forEach { insertNote(it) }
  }
}
