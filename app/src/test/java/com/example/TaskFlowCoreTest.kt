package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiActionStatus
import com.example.ai.AiContextSnapshot
import com.example.ai.GeminiApiTaskAiRepository
import com.example.ai.TaskFlowToolExecutor
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.SmartFilterSerializer
import com.example.data.db.AiCommandHistoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskFlowDatabase
import com.example.data.db.TaskListEntity
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.TaskRepository
import com.example.data.sync.LocalOnlySyncEngine
import com.example.model.AppPreferences
import com.example.model.ColorSchemePreset
import com.example.model.DateFilterOption
import com.example.model.RecurrenceType
import com.example.model.SmartFilterConfig
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskFlowCoreTest {

  private lateinit var appContext: Context
  private lateinit var db: TaskFlowDatabase
  private lateinit var settingsRepo: SettingsRepository
  private lateinit var taskRepo: TaskRepository
  private lateinit var toolExecutor: TaskFlowToolExecutor

  @Before
  fun setup() {
    appContext = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(appContext, TaskFlowDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    settingsRepo = SettingsRepository(appContext)
    taskRepo = TaskRepository(appContext, db.dao(), settingsRepo, LocalOnlySyncEngine())
    toolExecutor = TaskFlowToolExecutor(db.dao(), taskRepo)
  }

  @After
  fun teardown() {
    db.close()
  }

  private fun defaultAiContext(
    confirmDestructive: Boolean = true,
    previewSimple: Boolean = false,
  ) =
    AiContextSnapshot(
      userName = "Алексей",
      activeTasksCount = 3,
      todayTasksCount = 1,
      overdueTasksCount = 0,
      notesCount = 1,
      listsCount = 2,
      projectsCount = 1,
      timezoneId = "Europe/Moscow",
      confirmDestructiveActions = confirmDestructive,
      previewSimpleCommands = previewSimple,
    )

  @Test
  fun directGeminiRepoResolvesUserKeyAndIgnoresPlaceholder() {
    val aiRepo = GeminiApiTaskAiRepository(db.dao(), taskRepo)
    assertEquals("", GeminiApiTaskAiRepository.resolveApiKey("MY_GEMINI_API_KEY"))
    assertEquals("", GeminiApiTaskAiRepository.resolveApiKey("   "))
    val dummyOldFormat = "AIza" + "DummyTestKey12345678901234"
    val dummyNewFormat = "AQ." + "DummyTestKey12345678901234"
    assertEquals(dummyOldFormat, GeminiApiTaskAiRepository.resolveApiKey("  $dummyOldFormat  "))
    val pastedCurl =
      """
      curl "https://generativelanguage.googleapis.com/v1beta/interactions" \
        -H 'Content-Type: application/json' \
        -H 'x-goog-api-key: $dummyNewFormat' \
        -X POST \
        -d '{"model": "gemini-4-hydrogen", "input": "Hi"}'
      """.trimIndent()
    assertEquals(
      dummyNewFormat,
      GeminiApiTaskAiRepository.resolveApiKey(pastedCurl),
    )
    assertTrue(aiRepo.isConfiguredForKey(dummyOldFormat))
    assertTrue(aiRepo.isConfiguredForKey(pastedCurl))
    assertFalse(aiRepo.isConfiguredForKey("MY_GEMINI_API_KEY"))
  }

  @Test
  fun roomMigration1To2PreservesAllUserData() = runTest {
    val dbName = "migration_test_v1_v2.db"
    appContext.deleteDatabase(dbName)

    // Create a genuine SQLite v1 database with TaskFlow v1 schema and user records
    val v1Helper =
      object : SQLiteOpenHelper(appContext, dbName, null, 1) {
        override fun onCreate(sqldb: SQLiteDatabase) {
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_lists` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `syncId` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `iconKey` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `isPinned` INTEGER NOT NULL,
              `isHidden` INTEGER NOT NULL,
              `notificationsEnabled` INTEGER NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              `syncStatus` TEXT NOT NULL
            )
            """.trimIndent()
          )
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `projects` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `syncId` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `description` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `deadlineEpochDay` INTEGER,
              `isPinned` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              `syncStatus` TEXT NOT NULL
            )
            """.trimIndent()
          )
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tags` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tasks` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `syncId` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `description` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `dueDateEpochDay` INTEGER,
              `dueTimeMinutes` INTEGER,
              `priority` TEXT NOT NULL,
              `listId` INTEGER,
              `projectId` INTEGER,
              `isCompleted` INTEGER NOT NULL,
              `completedAtMillis` INTEGER,
              `isPinned` INTEGER NOT NULL,
              `isFavorite` INTEGER NOT NULL,
              `isArchived` INTEGER NOT NULL,
              `isDeleted` INTEGER NOT NULL,
              `deletedAtMillis` INTEGER,
              `recurrenceType` TEXT NOT NULL,
              `recurrenceIntervalDays` INTEGER NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL,
              `updatedAtMillis` INTEGER NOT NULL,
              `syncStatus` TEXT NOT NULL
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_listId` ON `tasks` (`listId`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_projectId` ON `tasks` (`projectId`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_dueDateEpochDay` ON `tasks` (`dueDateEpochDay`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_isDeleted` ON `tasks` (`isDeleted`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_isArchived` ON `tasks` (`isArchived`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `subtasks` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER NOT NULL,
              `parentSubtaskId` INTEGER,
              `title` TEXT NOT NULL,
              `isCompleted` INTEGER NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_subtasks_taskId` ON `subtasks` (`taskId`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_subtasks_parentSubtaskId` ON `subtasks` (`parentSubtaskId`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_tag_cross_ref` (
              `taskId` INTEGER NOT NULL,
              `tagId` INTEGER NOT NULL,
              PRIMARY KEY(`taskId`, `tagId`),
              FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
              FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_task_tag_cross_ref_tagId` ON `task_tag_cross_ref` (`tagId`)")
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_task_tag_cross_ref_taskId` ON `task_tag_cross_ref` (`taskId`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `reminders` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER NOT NULL,
              `offsetMinutesBefore` INTEGER NOT NULL,
              `triggerAtMillis` INTEGER NOT NULL,
              `isEnabled` INTEGER NOT NULL,
              FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_taskId` ON `reminders` (`taskId`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `attachments` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER NOT NULL,
              `displayName` TEXT NOT NULL,
              `uriString` TEXT NOT NULL,
              `mimeType` TEXT NOT NULL,
              `addedAtMillis` INTEGER NOT NULL,
              FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_taskId` ON `attachments` (`taskId`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_history` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER NOT NULL,
              `actionType` TEXT NOT NULL,
              `details` TEXT NOT NULL,
              `timestampMillis` INTEGER NOT NULL,
              FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
          )
          sqldb.execSQL("CREATE INDEX IF NOT EXISTS `index_task_history_taskId` ON `task_history` (`taskId`)")
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `completion_logs` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER NOT NULL,
              `taskTitle` TEXT NOT NULL,
              `listId` INTEGER,
              `projectId` INTEGER,
              `priority` TEXT NOT NULL,
              `completedAtMillis` INTEGER NOT NULL,
              `completedEpochDay` INTEGER NOT NULL,
              `isDemo` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          sqldb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `smart_lists` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `name` TEXT NOT NULL,
              `iconKey` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `filterJson` TEXT NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )

          sqldb.execSQL(
            "INSERT INTO task_lists (id, syncId, name, iconKey, colorHex, isPinned, isHidden, notificationsEnabled, sortOrder, isDemo, createdAtMillis, updatedAtMillis, syncStatus) VALUES (1, 'l1', 'Мой список', 'work', 4283385573, 1, 0, 1, 0, 0, 1000, 1000, 'LOCAL_ONLY')"
          )
          sqldb.execSQL(
            "INSERT INTO projects (id, syncId, name, description, colorHex, deadlineEpochDay, isPinned, isArchived, sortOrder, isDemo, createdAtMillis, updatedAtMillis, syncStatus) VALUES (1, 'p1', 'Дом', 'Ремонт', 4279150057, 20500, 0, 0, 0, 0, 1000, 1000, 'LOCAL_ONLY')"
          )
          sqldb.execSQL(
            "INSERT INTO tasks (id, syncId, title, description, notes, dueDateEpochDay, dueTimeMinutes, priority, listId, projectId, isCompleted, completedAtMillis, isPinned, isFavorite, isArchived, isDeleted, deletedAtMillis, recurrenceType, recurrenceIntervalDays, sortOrder, isDemo, createdAtMillis, updatedAtMillis, syncStatus) VALUES (10, 't10', 'Старая задача v1', 'Описание', '', 20450, 540, 'HIGH', 1, 1, 0, NULL, 1, 1, 0, 0, NULL, 'NONE', 1, 0, 0, 1000, 1000, 'LOCAL_ONLY')"
          )
          sqldb.execSQL(
            "INSERT INTO completion_logs (id, taskId, taskTitle, listId, projectId, priority, completedAtMillis, completedEpochDay, isDemo) VALUES (1, 9, 'Завершена в v1', 1, 1, 'NORMAL', 900, 20440, 0)"
          )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      }
    v1Helper.writableDatabase.close()
    v1Helper.close()

    // Open with Room v2 + MIGRATION_1_2 and verify zero data loss
    val migratedDb =
      Room.databaseBuilder(appContext, TaskFlowDatabase::class.java, dbName)
        .addMigrations(TaskFlowDatabase.MIGRATION_1_2)
        .allowMainThreadQueries()
        .build()

    try {
      val migratedDao = migratedDb.dao()
      val lists = migratedDao.getAllListsOnce()
      val projects = migratedDao.getAllProjectsOnce()
      val tasks = migratedDao.getAllTasksOnce()
      val logs = migratedDao.getAllCompletionLogsOnce()

      assertEquals(1, lists.size)
      assertEquals("Мой список", lists.first().name)
      assertEquals(1, projects.size)
      assertEquals("Дом", projects.first().name)
      assertEquals(1, tasks.size)
      assertEquals("Старая задача v1", tasks.first().title)
      assertEquals(TaskPriority.HIGH, tasks.first().priority)
      assertEquals(1, logs.size)

      // Verify new v2 tables work seamlessly after migration
      val noteId = migratedDao.insertNote(NoteEntity(title = "Новая заметка в v2", content = "Текст"))
      assertTrue(noteId > 0L)
      assertEquals(1, migratedDao.getAllNotesOnce().size)
    } finally {
      migratedDb.close()
      appContext.deleteDatabase(dbName)
    }
  }

  @Test
  fun settingsRepositoryPreservesUserPreferences() = runTest {
    val dummySavedKey = "sample-saved-key-value"
    settingsRepo.updatePreferences {
      it.copy(
        userName = "Богдан",
        colorPreset = ColorSchemePreset.EMERALD_ZEN,
        aiAutoSpeak = false,
        geminiApiKey = dummySavedKey,
      )
    }
    val restored = settingsRepo.preferencesFlow.first()
    assertEquals("Богдан", restored.userName)
    assertEquals(ColorSchemePreset.EMERALD_ZEN, restored.colorPreset)
    assertFalse(restored.aiAutoSpeak)
    assertEquals(dummySavedKey, restored.geminiApiKey)
  }

  @Test
  fun backupExportAndValidationRoundTripWithNotesAndAiPrefs() = runTest {
    val dao = db.dao()
    val listId = dao.insertList(TaskListEntity(name = "Работа", iconKey = "work"))
    val taskId =
      dao.insertTask(
        TaskEntity(
          title = "Проверить бэкап",
          priority = TaskPriority.HIGH,
          listId = listId,
          dueDateEpochDay = 20000L,
        )
      )
    dao.insertSubtask(SubtaskEntity(taskId = taskId, title = "Подзадача 1"))
    dao.insertNote(NoteEntity(title = "Идея", content = "Отдельная заметка", isPinned = true))

    val json =
      BackupManager.exportToJson(
        dao,
        AppPreferences(userName = "Тест", aiSpeechRate = 1.2f, aiAutoSpeak = false),
      )
    val parsed = BackupManager.validateAndParse(json)

    assertTrue(parsed is BackupValidationResult.Valid)
    val valid = parsed as BackupValidationResult.Valid
    assertEquals(1, valid.preview.tasksCount)
    assertEquals(1, valid.preview.notesCount)
    assertEquals(1, valid.preview.listsCount)
    assertEquals("Тест", valid.preview.payload.preferences?.userName)
    assertEquals(false, valid.preview.payload.preferences?.aiAutoSpeak)
    assertEquals("Идея", valid.preview.payload.notes.first().title)
  }

  @Test
  fun aiCommandHistoryInsertsAndClears() = runTest {
    val dao = db.dao()
    dao.insertAiCommandHistory(
      AiCommandHistoryEntity(
        userInput = "Что на сегодня?",
        assistantReply = "На сегодня запланирована 1 задача.",
        isVoiceInput = true,
        isPlaceholderResponse = false,
      )
    )
    assertEquals(1, dao.getAllAiCommandHistoryOnce().size)
    dao.clearAllAiCommandHistory()
    assertEquals(0, dao.getAllAiCommandHistoryOnce().size)
  }

  @Test
  fun toolExecutorCreatesTaskInRoomSearchesByTagAndStagesDestructiveDelete() = runTest {
    val ctx = defaultAiContext(confirmDestructive = true)
    val createOutcome =
      toolExecutor.executeTool(
        toolName = "create_task",
        args =
          JsonObject(
            mapOf(
              "title" to JsonPrimitive("Оплатить интернет"),
              "due_date_iso" to JsonPrimitive("2026-12-20"),
              "due_time_hhmm" to JsonPrimitive("10:30"),
              "priority" to JsonPrimitive("HIGH"),
              "tag_names" to kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive("финансы"))),
            )
          ),
        context = ctx,
      )

    assertEquals("ok", createOutcome.responseJson["status"]?.jsonPrimitive?.content)
    assertNotNull(createOutcome.referencedTaskId)
    val createdTask = db.dao().getTaskById(createOutcome.referencedTaskId!!)!!
    assertEquals("Оплатить интернет", createdTask.title)
    assertEquals(TaskPriority.HIGH, createdTask.priority)
    assertEquals(630, createdTask.dueTimeMinutes)

    // Search by tag name
    val tagSearch =
      toolExecutor.executeTool(
        toolName = "search_tasks",
        args = JsonObject(mapOf("query" to JsonPrimitive("финанс"))),
        context = ctx,
      )
    assertEquals(1, tagSearch.responseJson["count"]?.jsonPrimitive?.int)

    // Clear due date keeps dueDateEpochDay null even if time is passed
    toolExecutor.executeTool(
      toolName = "update_task",
      args =
        JsonObject(
          mapOf(
            "task_id" to JsonPrimitive(createdTask.id),
            "clear_due_date" to JsonPrimitive(true),
            "due_time_hhmm" to JsonPrimitive("11:00"),
          )
        ),
      context = ctx,
    )
    assertNull(db.dao().getTaskById(createdTask.id)!!.dueDateEpochDay)

    // Delete with confirmation enabled must stage pendingAction and NOT delete yet
    val deleteStaged =
      toolExecutor.executeTool(
        toolName = "delete_task",
        args = JsonObject(mapOf("search_title" to JsonPrimitive("Оплатить интернет"))),
        context = ctx,
        bypassConfirmation = false,
      )
    assertEquals(
      "awaiting_confirmation",
      deleteStaged.responseJson["status"]?.jsonPrimitive?.content,
    )
    assertEquals(AiActionStatus.AWAITING_CONFIRMATION, deleteStaged.actionPreview?.status)
    assertNotNull(deleteStaged.pendingAction)
    assertFalse(db.dao().getTaskById(createdTask.id)!!.isDeleted)

    // Executing with bypassConfirmation = true must actually move task to trash
    val deleteConfirmed =
      toolExecutor.executeTool(
        toolName = "delete_task",
        args = JsonObject(mapOf("search_title" to JsonPrimitive("Оплатить интернет"))),
        context = ctx,
        bypassConfirmation = true,
      )
    assertEquals("ok", deleteConfirmed.responseJson["status"]?.jsonPrimitive?.content)
    assertTrue(db.dao().getTaskById(createdTask.id)!!.isDeleted)
  }

  @Test
  fun toolExecutorDetectsAmbiguousTaskAndConvertsNoteToTask() = runTest {
    val ctx = defaultAiContext(confirmDestructive = false)
    db.dao().insertTask(TaskEntity(title = "Отчёт по кварталу"))
    db.dao().insertTask(TaskEntity(title = "Отчёт по бюджету"))

    val ambiguous =
      toolExecutor.executeTool(
        toolName = "update_task",
        args =
          JsonObject(
            mapOf(
              "search_title" to JsonPrimitive("Отчёт"),
              "priority" to JsonPrimitive("CRITICAL"),
            )
          ),
        context = ctx,
      )
    assertEquals("ambiguous", ambiguous.responseJson["status"]?.jsonPrimitive?.content)

    val noteOutcome =
      toolExecutor.executeTool(
        toolName = "create_note",
        args =
          JsonObject(
            mapOf(
              "title" to JsonPrimitive("Список покупок"),
              "content" to JsonPrimitive("Молоко, хлеб, кофе"),
            )
          ),
        context = ctx,
      )
    val noteId = noteOutcome.referencedNoteId!!
    val convertOutcome =
      toolExecutor.executeTool(
        toolName = "convert_note_to_task",
        args = JsonObject(mapOf("note_id" to JsonPrimitive(noteId))),
        context = ctx,
      )
    assertEquals("ok", convertOutcome.responseJson["status"]?.jsonPrimitive?.content)
    assertNotNull(convertOutcome.referencedTaskId)
  }

  @Test
  fun isoDateParsingValidatesStrictCalendarDates() {
    val validEpoch = DateTimeUtils.parseIsoDateToEpochDay("2026-12-20")
    assertNotNull(validEpoch)
    assertEquals("2026-12-20", DateTimeUtils.epochDayToIsoDate(validEpoch!!))
    assertNull(DateTimeUtils.parseIsoDateToEpochDay("2026-02-30"))
    assertNull(DateTimeUtils.parseTimeHhMmToMinutes("25:99"))
    assertEquals(570, DateTimeUtils.parseTimeHhMmToMinutes("09:30"))
  }

  @Test
  fun backupRejectsMalformedOrForeignJson() {
    val bad = BackupManager.validateAndParse("""{"app":"OtherApp","schemaVersion":1}""")
    assertTrue(bad is BackupValidationResult.Invalid)
  }

  @Test
  fun recurrenceNextDateCalculationIsAccurate() {
    val base = 20400L
    assertEquals(base + 1, DateTimeUtils.nextRecurrenceEpochDay(base, RecurrenceType.DAILY, 1))
    assertEquals(base + 7, DateTimeUtils.nextRecurrenceEpochDay(base, RecurrenceType.WEEKLY, 1))
    assertEquals(base + 5, DateTimeUtils.nextRecurrenceEpochDay(base, RecurrenceType.CUSTOM, 5))
  }

  @Test
  fun smartFilterSerializationPreservesAllFields() {
    val original =
      SmartFilterConfig(
        query = "релиз",
        dateFilter = DateFilterOption.THIS_WEEK,
        priorities = setOf(TaskPriority.HIGH, TaskPriority.CRITICAL),
        onlyFavorites = true,
      )
    val restored = SmartFilterSerializer.fromJson(SmartFilterSerializer.toJson(original))
    assertEquals(original, restored)
  }
}
