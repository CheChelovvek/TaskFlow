package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiActionStatus
import com.example.ai.AiContextSnapshot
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
import com.example.model.DateFilterOption
import com.example.model.RecurrenceType
import com.example.model.SmartFilterConfig
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
  private lateinit var taskRepo: TaskRepository
  private lateinit var toolExecutor: TaskFlowToolExecutor

  @Before
  fun setup() {
    appContext = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(appContext, TaskFlowDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val settingsRepo = SettingsRepository(appContext)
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
  fun toolExecutorCreatesTaskInRoomAndStagesDestructiveDeleteConfirmation() = runTest {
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
            )
          ),
        context = ctx,
      )

    assertEquals("ok", createOutcome.responseJson["status"]?.jsonPrimitive?.content)
    assertNotNull(createOutcome.referencedTaskId)
    val createdTask = db.dao().getTaskById(createOutcome.referencedTaskId!!)
    assertNotNull(createdTask)
    assertEquals("Оплатить интернет", createdTask!!.title)
    assertEquals(TaskPriority.HIGH, createdTask.priority)
    assertEquals(630, createdTask.dueTimeMinutes)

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
