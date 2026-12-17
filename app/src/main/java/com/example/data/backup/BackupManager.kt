package com.example.data.backup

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
import com.example.model.AppFontFamily
import com.example.model.AppPreferences
import com.example.model.ColorSchemePreset
import com.example.model.CornerStyle
import com.example.model.DateFormatOption
import com.example.model.HistoryAction
import com.example.model.HomeViewMode
import com.example.model.HomeWidgetType
import com.example.model.NotificationSoundOption
import com.example.model.RecurrenceType
import com.example.model.SyncStatus
import com.example.model.TaskDisplayStyle
import com.example.model.TaskPriority
import com.example.model.TaskSortOrder
import com.example.model.ThemeMode
import com.example.model.TimeFormatOption
import com.example.model.UiDensity
import com.example.model.WeekStartDay
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
  val exportedAtMillis: Long,
  val lists: List<TaskListEntity>,
  val projects: List<ProjectEntity>,
  val tags: List<TagEntity>,
  val tasks: List<TaskEntity>,
  val subtasks: List<SubtaskEntity>,
  val taskTags: List<TaskTagCrossRef>,
  val reminders: List<ReminderEntity>,
  val attachments: List<AttachmentEntity>,
  val history: List<TaskHistoryEntity>,
  val completionLogs: List<CompletionLogEntity>,
  val smartLists: List<SmartListEntity>,
  val notes: List<NoteEntity> = emptyList(),
  val preferences: AppPreferences?,
)

data class BackupPreview(
  val exportedAtMillis: Long,
  val tasksCount: Int,
  val listsCount: Int,
  val projectsCount: Int,
  val tagsCount: Int,
  val smartListsCount: Int,
  val notesCount: Int = 0,
  val payload: BackupPayload,
)

sealed class BackupValidationResult {
  data class Valid(val preview: BackupPreview) : BackupValidationResult()
  data class Invalid(val reason: String) : BackupValidationResult()
}

object BackupManager {
  private const val SCHEMA_VERSION = 1
  private const val APP_ID = "TaskFlow"

  suspend fun exportToJson(dao: TaskFlowDao, prefs: AppPreferences): String {
    val root = JSONObject().apply {
      put("app", APP_ID)
      put("schemaVersion", SCHEMA_VERSION)
      put("exportedAtMillis", System.currentTimeMillis())

      put("lists", JSONArray().apply {
        dao.getAllListsOnce().forEach { l ->
          put(JSONObject().apply {
            put("id", l.id)
            put("syncId", l.syncId)
            put("name", l.name)
            put("iconKey", l.iconKey)
            put("colorHex", l.colorHex)
            put("isPinned", l.isPinned)
            put("isHidden", l.isHidden)
            put("notificationsEnabled", l.notificationsEnabled)
            put("sortOrder", l.sortOrder)
            put("isDemo", l.isDemo)
            put("createdAtMillis", l.createdAtMillis)
            put("updatedAtMillis", l.updatedAtMillis)
          })
        }
      })

      put("projects", JSONArray().apply {
        dao.getAllProjectsOnce().forEach { p ->
          put(JSONObject().apply {
            put("id", p.id)
            put("syncId", p.syncId)
            put("name", p.name)
            put("description", p.description)
            put("colorHex", p.colorHex)
            put("deadlineEpochDay", p.deadlineEpochDay ?: JSONObject.NULL)
            put("isPinned", p.isPinned)
            put("isArchived", p.isArchived)
            put("sortOrder", p.sortOrder)
            put("isDemo", p.isDemo)
            put("createdAtMillis", p.createdAtMillis)
            put("updatedAtMillis", p.updatedAtMillis)
          })
        }
      })

      put("tags", JSONArray().apply {
        dao.getAllTagsOnce().forEach { t ->
          put(JSONObject().apply {
            put("id", t.id)
            put("name", t.name)
            put("colorHex", t.colorHex)
            put("isDemo", t.isDemo)
          })
        }
      })

      put("tasks", JSONArray().apply {
        dao.getAllTasksOnce().forEach { t ->
          put(JSONObject().apply {
            put("id", t.id)
            put("syncId", t.syncId)
            put("title", t.title)
            put("description", t.description)
            put("notes", t.notes)
            put("dueDateEpochDay", t.dueDateEpochDay ?: JSONObject.NULL)
            put("dueTimeMinutes", t.dueTimeMinutes ?: JSONObject.NULL)
            put("priority", t.priority.name)
            put("listId", t.listId ?: JSONObject.NULL)
            put("projectId", t.projectId ?: JSONObject.NULL)
            put("isCompleted", t.isCompleted)
            put("completedAtMillis", t.completedAtMillis ?: JSONObject.NULL)
            put("isPinned", t.isPinned)
            put("isFavorite", t.isFavorite)
            put("isArchived", t.isArchived)
            put("isDeleted", t.isDeleted)
            put("deletedAtMillis", t.deletedAtMillis ?: JSONObject.NULL)
            put("recurrenceType", t.recurrenceType.name)
            put("recurrenceIntervalDays", t.recurrenceIntervalDays)
            put("sortOrder", t.sortOrder)
            put("isDemo", t.isDemo)
            put("createdAtMillis", t.createdAtMillis)
            put("updatedAtMillis", t.updatedAtMillis)
          })
        }
      })

      put("subtasks", JSONArray().apply {
        dao.getAllSubtasksOnce().forEach { s ->
          put(JSONObject().apply {
            put("id", s.id)
            put("taskId", s.taskId)
            put("parentSubtaskId", s.parentSubtaskId ?: JSONObject.NULL)
            put("title", s.title)
            put("isCompleted", s.isCompleted)
            put("sortOrder", s.sortOrder)
          })
        }
      })

      put("taskTags", JSONArray().apply {
        dao.getAllTaskTagRefsOnce().forEach { ref ->
          put(JSONObject().apply {
            put("taskId", ref.taskId)
            put("tagId", ref.tagId)
          })
        }
      })

      put("reminders", JSONArray().apply {
        dao.getAllRemindersOnce().forEach { r ->
          put(JSONObject().apply {
            put("id", r.id)
            put("taskId", r.taskId)
            put("offsetMinutesBefore", r.offsetMinutesBefore)
            put("triggerAtMillis", r.triggerAtMillis)
            put("isEnabled", r.isEnabled)
          })
        }
      })

      put("attachments", JSONArray().apply {
        dao.getAllAttachmentsOnce().forEach { a ->
          put(JSONObject().apply {
            put("id", a.id)
            put("taskId", a.taskId)
            put("displayName", a.displayName)
            put("uriString", a.uriString)
            put("mimeType", a.mimeType)
            put("addedAtMillis", a.addedAtMillis)
          })
        }
      })

      put("history", JSONArray().apply {
        dao.getAllHistoryOnce().forEach { h ->
          put(JSONObject().apply {
            put("id", h.id)
            put("taskId", h.taskId)
            put("actionType", h.actionType.name)
            put("details", h.details)
            put("timestampMillis", h.timestampMillis)
          })
        }
      })

      put("completionLogs", JSONArray().apply {
        dao.getAllCompletionLogsOnce().forEach { c ->
          put(JSONObject().apply {
            put("id", c.id)
            put("taskId", c.taskId)
            put("taskTitle", c.taskTitle)
            put("listId", c.listId ?: JSONObject.NULL)
            put("projectId", c.projectId ?: JSONObject.NULL)
            put("priority", c.priority.name)
            put("completedAtMillis", c.completedAtMillis)
            put("completedEpochDay", c.completedEpochDay)
            put("isDemo", c.isDemo)
          })
        }
      })

      put("smartLists", JSONArray().apply {
        dao.getAllSmartListsOnce().forEach { sl ->
          put(JSONObject().apply {
            put("id", sl.id)
            put("name", sl.name)
            put("iconKey", sl.iconKey)
            put("colorHex", sl.colorHex)
            put("filterJson", sl.filterJson)
            put("createdAtMillis", sl.createdAtMillis)
          })
        }
      })

      put("notes", JSONArray().apply {
        dao.getAllNotesOnce().forEach { n ->
          put(JSONObject().apply {
            put("id", n.id)
            put("syncId", n.syncId)
            put("title", n.title)
            put("content", n.content)
            put("colorHex", n.colorHex)
            put("isPinned", n.isPinned)
            put("isFavorite", n.isFavorite)
            put("isDeleted", n.isDeleted)
            put("isDemo", n.isDemo)
            put("createdAtMillis", n.createdAtMillis)
            put("updatedAtMillis", n.updatedAtMillis)
          })
        }
      })

      put("preferences", encodePrefs(prefs))
    }
    return root.toString(2)
  }

  fun validateAndParse(rawJson: String): BackupValidationResult {
    if (rawJson.isBlank()) {
      return BackupValidationResult.Invalid("Файл пуст.")
    }
    return try {
      val root = JSONObject(rawJson)
      if (root.optString("app") != APP_ID) {
        return BackupValidationResult.Invalid("Этот файл не является резервной копией TaskFlow.")
      }
      val version = root.optInt("schemaVersion", -1)
      if (version != SCHEMA_VERSION) {
        return BackupValidationResult.Invalid("Неподдерживаемая версия схемы резервной копии: $version.")
      }
      val tasksArr = root.optJSONArray("tasks")
        ?: return BackupValidationResult.Invalid("В файле отсутствует обязательный раздел tasks.")
      val listsArr = root.optJSONArray("lists")
        ?: return BackupValidationResult.Invalid("В файле отсутствует обязательный раздел lists.")
      val projectsArr = root.optJSONArray("projects") ?: JSONArray()
      val tagsArr = root.optJSONArray("tags") ?: JSONArray()
      val subtasksArr = root.optJSONArray("subtasks") ?: JSONArray()
      val taskTagsArr = root.optJSONArray("taskTags") ?: JSONArray()
      val remindersArr = root.optJSONArray("reminders") ?: JSONArray()
      val attachmentsArr = root.optJSONArray("attachments") ?: JSONArray()
      val historyArr = root.optJSONArray("history") ?: JSONArray()
      val logsArr = root.optJSONArray("completionLogs") ?: JSONArray()
      val smartArr = root.optJSONArray("smartLists") ?: JSONArray()
      val notesArr = root.optJSONArray("notes") ?: JSONArray()

      val lists = buildList {
        for (i in 0 until listsArr.length()) {
          val o = listsArr.getJSONObject(i)
          val name = o.optString("name").trim()
          if (name.isEmpty()) return BackupValidationResult.Invalid("Обнаружен список без названия.")
          add(
            TaskListEntity(
              id = o.getLong("id"),
              syncId = o.optString("syncId", java.util.UUID.randomUUID().toString()),
              name = name,
              iconKey = o.optString("iconKey", "inbox"),
              colorHex = o.optLong("colorHex", 0xFF4F46E5),
              isPinned = o.optBoolean("isPinned", false),
              isHidden = o.optBoolean("isHidden", false),
              notificationsEnabled = o.optBoolean("notificationsEnabled", true),
              sortOrder = o.optInt("sortOrder", i),
              isDemo = o.optBoolean("isDemo", false),
              createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
              updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
              syncStatus = SyncStatus.LOCAL_ONLY,
            )
          )
        }
      }

      val projects = buildList {
        for (i in 0 until projectsArr.length()) {
          val o = projectsArr.getJSONObject(i)
          add(
            ProjectEntity(
              id = o.getLong("id"),
              syncId = o.optString("syncId", java.util.UUID.randomUUID().toString()),
              name = o.getString("name"),
              description = o.optString("description", ""),
              colorHex = o.optLong("colorHex", 0xFF0EA5E9),
              deadlineEpochDay = o.optNullableLong("deadlineEpochDay"),
              isPinned = o.optBoolean("isPinned", false),
              isArchived = o.optBoolean("isArchived", false),
              sortOrder = o.optInt("sortOrder", i),
              isDemo = o.optBoolean("isDemo", false),
              createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
              updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
              syncStatus = SyncStatus.LOCAL_ONLY,
            )
          )
        }
      }

      val tags = buildList {
        for (i in 0 until tagsArr.length()) {
          val o = tagsArr.getJSONObject(i)
          add(
            TagEntity(
              id = o.getLong("id"),
              name = o.getString("name"),
              colorHex = o.optLong("colorHex", 0xFF8B5CF6),
              isDemo = o.optBoolean("isDemo", false),
            )
          )
        }
      }

      val tasks = buildList {
        for (i in 0 until tasksArr.length()) {
          val o = tasksArr.getJSONObject(i)
          add(
            TaskEntity(
              id = o.getLong("id"),
              syncId = o.optString("syncId", java.util.UUID.randomUUID().toString()),
              title = o.getString("title"),
              description = o.optString("description", ""),
              notes = o.optString("notes", ""),
              dueDateEpochDay = o.optNullableLong("dueDateEpochDay"),
              dueTimeMinutes = o.optNullableInt("dueTimeMinutes"),
              priority =
                TaskPriority.entries.firstOrNull { it.name == o.optString("priority") }
                  ?: TaskPriority.NORMAL,
              listId = o.optNullableLong("listId"),
              projectId = o.optNullableLong("projectId"),
              isCompleted = o.optBoolean("isCompleted", false),
              completedAtMillis = o.optNullableLong("completedAtMillis"),
              isPinned = o.optBoolean("isPinned", false),
              isFavorite = o.optBoolean("isFavorite", false),
              isArchived = o.optBoolean("isArchived", false),
              isDeleted = o.optBoolean("isDeleted", false),
              deletedAtMillis = o.optNullableLong("deletedAtMillis"),
              recurrenceType =
                RecurrenceType.entries.firstOrNull { it.name == o.optString("recurrenceType") }
                  ?: RecurrenceType.NONE,
              recurrenceIntervalDays = o.optInt("recurrenceIntervalDays", 1).coerceAtLeast(1),
              sortOrder = o.optInt("sortOrder", i),
              isDemo = o.optBoolean("isDemo", false),
              createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
              updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
              syncStatus = SyncStatus.LOCAL_ONLY,
            )
          )
        }
      }

      val subtasks = buildList {
        for (i in 0 until subtasksArr.length()) {
          val o = subtasksArr.getJSONObject(i)
          add(
            SubtaskEntity(
              id = o.getLong("id"),
              taskId = o.getLong("taskId"),
              parentSubtaskId = o.optNullableLong("parentSubtaskId"),
              title = o.getString("title"),
              isCompleted = o.optBoolean("isCompleted", false),
              sortOrder = o.optInt("sortOrder", i),
            )
          )
        }
      }

      val taskTags = buildList {
        for (i in 0 until taskTagsArr.length()) {
          val o = taskTagsArr.getJSONObject(i)
          add(TaskTagCrossRef(taskId = o.getLong("taskId"), tagId = o.getLong("tagId")))
        }
      }

      val reminders = buildList {
        for (i in 0 until remindersArr.length()) {
          val o = remindersArr.getJSONObject(i)
          add(
            ReminderEntity(
              id = o.getLong("id"),
              taskId = o.getLong("taskId"),
              offsetMinutesBefore = o.optInt("offsetMinutesBefore", 15),
              triggerAtMillis = o.optLong("triggerAtMillis", 0L),
              isEnabled = o.optBoolean("isEnabled", true),
            )
          )
        }
      }

      val attachments = buildList {
        for (i in 0 until attachmentsArr.length()) {
          val o = attachmentsArr.getJSONObject(i)
          add(
            AttachmentEntity(
              id = o.getLong("id"),
              taskId = o.getLong("taskId"),
              displayName = o.getString("displayName"),
              uriString = o.getString("uriString"),
              mimeType = o.optString("mimeType", "*/*"),
              addedAtMillis = o.optLong("addedAtMillis", System.currentTimeMillis()),
            )
          )
        }
      }

      val history = buildList {
        for (i in 0 until historyArr.length()) {
          val o = historyArr.getJSONObject(i)
          add(
            TaskHistoryEntity(
              id = o.getLong("id"),
              taskId = o.getLong("taskId"),
              actionType =
                HistoryAction.entries.firstOrNull { it.name == o.optString("actionType") }
                  ?: HistoryAction.EDITED,
              details = o.optString("details", ""),
              timestampMillis = o.optLong("timestampMillis", System.currentTimeMillis()),
            )
          )
        }
      }

      val completionLogs = buildList {
        for (i in 0 until logsArr.length()) {
          val o = logsArr.getJSONObject(i)
          add(
            CompletionLogEntity(
              id = o.getLong("id"),
              taskId = o.getLong("taskId"),
              taskTitle = o.getString("taskTitle"),
              listId = o.optNullableLong("listId"),
              projectId = o.optNullableLong("projectId"),
              priority =
                TaskPriority.entries.firstOrNull { it.name == o.optString("priority") }
                  ?: TaskPriority.NORMAL,
              completedAtMillis = o.optLong("completedAtMillis", System.currentTimeMillis()),
              completedEpochDay = o.getLong("completedEpochDay"),
              isDemo = o.optBoolean("isDemo", false),
            )
          )
        }
      }

      val smartLists = buildList {
        for (i in 0 until smartArr.length()) {
          val o = smartArr.getJSONObject(i)
          add(
            SmartListEntity(
              id = o.getLong("id"),
              name = o.getString("name"),
              iconKey = o.optString("iconKey", "filter"),
              colorHex = o.optLong("colorHex", 0xFF0EA5E9),
              filterJson = o.getString("filterJson"),
              createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            )
          )
        }
      }

      val notes = buildList {
        for (i in 0 until notesArr.length()) {
          val o = notesArr.getJSONObject(i)
          add(
            NoteEntity(
              id = o.getLong("id"),
              syncId = o.optString("syncId", java.util.UUID.randomUUID().toString()),
              title = o.optString("title", "Заметка"),
              content = o.optString("content", ""),
              colorHex = o.optLong("colorHex", 0xFF4F46E5),
              isPinned = o.optBoolean("isPinned", false),
              isFavorite = o.optBoolean("isFavorite", false),
              isDeleted = o.optBoolean("isDeleted", false),
              isDemo = o.optBoolean("isDemo", false),
              createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
              updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
            )
          )
        }
      }

      val prefs = root.optJSONObject("preferences")?.let { decodePrefs(it) }
      val exportedAt = root.optLong("exportedAtMillis", System.currentTimeMillis())

      val payload =
        BackupPayload(
          exportedAtMillis = exportedAt,
          lists = lists,
          projects = projects,
          tags = tags,
          tasks = tasks,
          subtasks = subtasks,
          taskTags = taskTags,
          reminders = reminders,
          attachments = attachments,
          history = history,
          completionLogs = completionLogs,
          smartLists = smartLists,
          notes = notes,
          preferences = prefs,
        )

      BackupValidationResult.Valid(
        BackupPreview(
          exportedAtMillis = exportedAt,
          tasksCount = tasks.size,
          listsCount = lists.size,
          projectsCount = projects.size,
          tagsCount = tags.size,
          smartListsCount = smartLists.size,
          notesCount = notes.size,
          payload = payload,
        )
      )
    } catch (e: Exception) {
      BackupValidationResult.Invalid("Ошибка разбора JSON: ${e.message ?: "неверный формат"}")
    }
  }

  private fun encodePrefs(p: AppPreferences): JSONObject =
    JSONObject().apply {
      put("userName", p.userName)
      put("themeMode", p.themeMode.name)
      put("colorPreset", p.colorPreset.name)
      put("customPrimaryHex", p.customPrimaryHex)
      put("customSecondaryHex", p.customSecondaryHex)
      put("fontFamily", p.fontFamily.name)
      put("textScale", p.textScale.toDouble())
      put("uiDensity", p.uiDensity.name)
      put("cornerStyle", p.cornerStyle.name)
      put("animationsEnabled", p.animationsEnabled)
      put("taskDisplayStyle", p.taskDisplayStyle.name)
      put("homeViewMode", p.homeViewMode.name)
      put("homeWidgetOrder", JSONArray(p.homeWidgetOrder.map { it.name }))
      put("hiddenHomeWidgets", JSONArray(p.hiddenHomeWidgets.map { it.name }))
      put("defaultSortOrder", p.defaultSortOrder.name)
      put("dateFormat", p.dateFormat.name)
      put("timeFormat", p.timeFormat.name)
      put("weekStartDay", p.weekStartDay.name)
      put("timezoneId", p.timezoneId)
      put("notificationsEnabled", p.notificationsEnabled)
      put("quietModeEnabled", p.quietModeEnabled)
      put("quietHoursStart", p.quietHoursStart)
      put("quietHoursEnd", p.quietHoursEnd)
      put("defaultReminderMinutesBefore", p.defaultReminderMinutesBefore)
      put("notificationSound", p.notificationSound.name)
      put("showCompletedOnHome", p.showCompletedOnHome)
      put("showCalendarOverdueStrip", p.showCalendarOverdueStrip)
      put("showStreakWidget", p.showStreakWidget)
      put("aiEnabled", p.aiEnabled)
      put("aiLanguageTag", p.aiLanguageTag)
      put("aiVoiceName", p.aiVoiceName)
      put("aiSpeechRate", p.aiSpeechRate.toDouble())
      put("aiVolume", p.aiVolume.toDouble())
      put("aiAutoSpeak", p.aiAutoSpeak)
      put("aiShowTranscriptBeforeSend", p.aiShowTranscriptBeforeSend)
      put("aiPreviewSimpleCommands", p.aiPreviewSimpleCommands)
      put("aiConfirmDestructiveActions", p.aiConfirmDestructiveActions)
    }

  private fun decodePrefs(o: JSONObject): AppPreferences {
    val widgetOrderArr = o.optJSONArray("homeWidgetOrder")
    val widgetOrder =
      if (widgetOrderArr == null) HomeWidgetType.entries
      else {
        val list =
          (0 until widgetOrderArr.length()).mapNotNull { i ->
            HomeWidgetType.entries.firstOrNull { it.name == widgetOrderArr.optString(i) }
          }
        list + HomeWidgetType.entries.filter { it !in list }
      }
    val hiddenArr = o.optJSONArray("hiddenHomeWidgets")
    val hidden =
      if (hiddenArr == null) emptySet()
      else
        (0 until hiddenArr.length())
          .mapNotNull { i ->
            HomeWidgetType.entries.firstOrNull { it.name == hiddenArr.optString(i) }
          }
          .toSet()

    return AppPreferences(
      userName = o.optString("userName", "Пользователь"),
      themeMode = parseEnum(o.optString("themeMode"), ThemeMode.SYSTEM),
      colorPreset = parseEnum(o.optString("colorPreset"), ColorSchemePreset.INDIGO_FLOW),
      customPrimaryHex = o.optLong("customPrimaryHex", 0xFF4F46E5),
      customSecondaryHex = o.optLong("customSecondaryHex", 0xFF0EA5E9),
      fontFamily = parseEnum(o.optString("fontFamily"), AppFontFamily.PLUS_JAKARTA),
      textScale = o.optDouble("textScale", 1.0).toFloat().coerceIn(0.85f, 1.3f),
      uiDensity = parseEnum(o.optString("uiDensity"), UiDensity.STANDARD),
      cornerStyle = parseEnum(o.optString("cornerStyle"), CornerStyle.BALANCED),
      animationsEnabled = o.optBoolean("animationsEnabled", true),
      taskDisplayStyle = parseEnum(o.optString("taskDisplayStyle"), TaskDisplayStyle.CARDS),
      homeViewMode = parseEnum(o.optString("homeViewMode"), HomeViewMode.DETAILED),
      homeWidgetOrder = widgetOrder,
      hiddenHomeWidgets = hidden,
      defaultSortOrder = parseEnum(o.optString("defaultSortOrder"), TaskSortOrder.DUE_DATE),
      dateFormat = parseEnum(o.optString("dateFormat"), DateFormatOption.DD_MM_YYYY),
      timeFormat = parseEnum(o.optString("timeFormat"), TimeFormatOption.H24),
      weekStartDay = parseEnum(o.optString("weekStartDay"), WeekStartDay.MONDAY),
      timezoneId = o.optString("timezoneId", java.util.TimeZone.getDefault().id),
      notificationsEnabled = o.optBoolean("notificationsEnabled", true),
      quietModeEnabled = o.optBoolean("quietModeEnabled", false),
      quietHoursStart = o.optInt("quietHoursStart", 22),
      quietHoursEnd = o.optInt("quietHoursEnd", 8),
      defaultReminderMinutesBefore = o.optInt("defaultReminderMinutesBefore", 15),
      notificationSound =
        parseEnum(o.optString("notificationSound"), NotificationSoundOption.DEFAULT),
      showCompletedOnHome = o.optBoolean("showCompletedOnHome", true),
      showCalendarOverdueStrip = o.optBoolean("showCalendarOverdueStrip", true),
      showStreakWidget = o.optBoolean("showStreakWidget", true),
      aiEnabled = o.optBoolean("aiEnabled", true),
      aiLanguageTag = o.optString("aiLanguageTag", "ru-RU"),
      aiVoiceName = o.optString("aiVoiceName", ""),
      aiSpeechRate = o.optDouble("aiSpeechRate", 1.0).toFloat().coerceIn(0.6f, 1.6f),
      aiVolume = o.optDouble("aiVolume", 1.0).toFloat().coerceIn(0.1f, 1.0f),
      aiAutoSpeak = o.optBoolean("aiAutoSpeak", true),
      aiShowTranscriptBeforeSend = o.optBoolean("aiShowTranscriptBeforeSend", true),
      aiPreviewSimpleCommands = o.optBoolean("aiPreviewSimpleCommands", false),
      aiConfirmDestructiveActions = o.optBoolean("aiConfirmDestructiveActions", true),
    )
  }

  private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: fallback

  private fun JSONObject.optNullableLong(key: String): Long? =
    if (!has(key) || isNull(key)) null else optLong(key)

  private fun JSONObject.optNullableInt(key: String): Int? =
    if (!has(key) || isNull(key)) null else optInt(key)
}
