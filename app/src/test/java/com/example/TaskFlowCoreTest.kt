package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiContextSnapshot
import com.example.ai.PlaceholderTaskAiRepository
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.SmartFilterSerializer
import com.example.data.db.AiCommandHistoryEntity
import com.example.data.db.NoteEntity
import com.example.data.db.SubtaskEntity
import com.example.data.db.TaskEntity
import com.example.data.db.TaskFlowDatabase
import com.example.data.db.TaskListEntity
import com.example.model.AppPreferences
import com.example.model.DateFilterOption
import com.example.model.RecurrenceType
import com.example.model.SmartFilterConfig
import com.example.model.TaskPriority
import com.example.util.DateTimeUtils
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TaskFlowCoreTest {

  private lateinit var db: TaskFlowDatabase

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, TaskFlowDatabase::class.java)
      .allowMainThreadQueries()
      .build()
  }

  @After
  fun teardown() {
    db.close()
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
        assistantReply = "[Демо-пример • Требуется Firebase] Пример ответа",
        isVoiceInput = true,
        isPlaceholderResponse = true,
      )
    )
    assertEquals(1, dao.getAllAiCommandHistoryOnce().size)
    dao.clearAllAiCommandHistory()
    assertEquals(0, dao.getAllAiCommandHistoryOnce().size)
  }

  @Test
  fun placeholderAiRepositoryLabelsSamplesAndRespectsConfirmationSetting() = runTest {
    val repo = PlaceholderTaskAiRepository()
    assertFalse(repo.isFirebaseConnected)
    val reply =
      repo.processPrompt(
        prompt = "Удали все выполненные задачи",
        history = emptyList(),
        context =
          AiContextSnapshot(
            userName = "Алексей",
            activeTasksCount = 3,
            todayTasksCount = 1,
            overdueTasksCount = 0,
            notesCount = 2,
            listsCount = 4,
            projectsCount = 1,
            timezoneId = "Europe/Moscow",
            confirmDestructiveActions = true,
            previewSimpleCommands = false,
          ),
      )
    assertTrue(reply.isPlaceholderSample)
    assertTrue(reply.needsConfirmation)
    assertTrue(reply.replyText.contains("Требуется Firebase"))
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
