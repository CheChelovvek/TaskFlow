package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.db.TaskFlowDao
import com.example.data.repository.TaskRepository
import com.example.util.DateTimeUtils
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val TAG = "FirebaseTaskAiRepo"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_TOOL_ROUNDS = 5

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
  "unavailable",
  "overloaded",
  "high demand",
  "resource exhausted",
  "resource_exhausted",
  "quota",
  "rate limit",
  "too many requests",
  "deadline exceeded",
)

class FirebaseTaskAiRepository(
  context: Context,
  private val dao: TaskFlowDao,
  taskRepository: TaskRepository,
) : TaskAiRepository {

  private val appContext = context.applicationContext
  private val toolExecutor = TaskFlowToolExecutor(dao, taskRepository)
  private val aiService by lazy { Firebase.ai }

  override val isFirebaseConnected: Boolean
    get() = FirebaseApp.getApps(appContext).isNotEmpty() || FirebaseApp.initializeApp(appContext) != null

  override val statusNotice: String
    get() =
      if (isFirebaseConnected) {
        "TaskFlow AI подключён через Firebase AI Logic (Gemini) без локального API-ключа."
      } else {
        "Конфигурация Firebase (google-services.json) отсутствует в этой сборке APK. Соберите приложение с актуальным google-services.json."
      }

  private fun ensureFirebaseInitialized(): Boolean {
    if (FirebaseApp.getApps(appContext).isNotEmpty()) return true
    return FirebaseApp.initializeApp(appContext) != null
  }

  private val toolDeclarations: List<FunctionDeclaration> by lazy {
    listOf(
      FunctionDeclaration(
        name = "get_workspace_overview",
        description =
          "Получить сводку по текущему состоянию задач, заметок, списков, проектов, тегов и статистике выполнения на сегодня.",
        parameters = emptyMap(),
      ),
      FunctionDeclaration(
        name = "search_tasks",
        description =
          "Найти и отфильтровать задачи пользователя по названию, статусу, дате, приоритету, списку или проекту.",
        parameters =
          mapOf(
            "query" to Schema.string("Поисковый запрос по названию, описанию или заметкам задачи"),
            "status" to
              Schema.enumeration(
                listOf("active", "completed", "all"),
                "Статус задач: active (активные), completed (выполненные), all (все)",
              ),
            "date_filter" to
              Schema.enumeration(
                listOf("all", "today", "tomorrow", "overdue", "upcoming", "no_date"),
                "Фильтр по сроку",
              ),
            "priority" to
              Schema.enumeration(
                listOf("LOW", "NORMAL", "HIGH", "CRITICAL"),
                "Фильтр по приоритету",
              ),
            "list_name" to Schema.string("Название списка задач"),
            "project_name" to Schema.string("Название проекта"),
          ),
        optionalParameters =
          listOf("query", "status", "date_filter", "priority", "list_name", "project_name"),
      ),
      FunctionDeclaration(
        name = "create_task",
        description =
          "Создать новую задачу в TaskFlow. Не придумывай дату или время, если пользователь их не назвал.",
        parameters =
          mapOf(
            "title" to Schema.string("Краткое и понятное название задачи"),
            "description" to Schema.string("Дополнительное описание задачи"),
            "notes" to Schema.string("Внутренние пометки к задаче"),
            "due_date_iso" to
              Schema.string("Дата выполнения в формате YYYY-MM-DD (только если указана пользователем)"),
            "due_time_hhmm" to
              Schema.string("Время в формате HH:MM 24ч (только если указано пользователем)"),
            "priority" to
              Schema.enumeration(
                listOf("LOW", "NORMAL", "HIGH", "CRITICAL"),
                "Приоритет задачи",
              ),
            "list_name" to Schema.string("Название списка для добавления задачи"),
            "project_name" to Schema.string("Название проекта для привязки задачи"),
            "recurrence" to
              Schema.enumeration(
                listOf("NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"),
                "Правило повторения задачи",
              ),
            "tag_names" to Schema.array(Schema.string(), "Список тегов для задачи"),
            "subtasks" to Schema.array(Schema.string(), "Список подзадач"),
            "reminder_minutes_before" to
              Schema.integer("За сколько минут до срока напомнить (например, 0, 15, 60)"),
            "is_pinned" to Schema.boolean("Закрепить задачу сверху"),
            "is_favorite" to Schema.boolean("Добавить задачу в избранное"),
          ),
        optionalParameters =
          listOf(
            "description",
            "notes",
            "due_date_iso",
            "due_time_hhmm",
            "priority",
            "list_name",
            "project_name",
            "recurrence",
            "tag_names",
            "subtasks",
            "reminder_minutes_before",
            "is_pinned",
            "is_favorite",
          ),
      ),
      FunctionDeclaration(
        name = "update_task",
        description =
          "Изменить существующую задачу: название, дату, время, приоритет, список, проект, теги, закрепление, избранное, повторение или добавить подзадачу.",
        parameters =
          mapOf(
            "task_id" to Schema.integer("Точный ID задачи, если известен из контекста"),
            "search_title" to Schema.string("Название существующей задачи для поиска"),
            "new_title" to Schema.string("Новое название задачи"),
            "description" to Schema.string("Новое описание задачи"),
            "notes" to Schema.string("Новые заметки задачи"),
            "due_date_iso" to Schema.string("Новая дата в формате YYYY-MM-DD"),
            "due_time_hhmm" to Schema.string("Новое время в формате HH:MM"),
            "clear_due_date" to Schema.boolean("Очистить дату срока задачи"),
            "clear_due_time" to Schema.boolean("Очистить время задачи"),
            "priority" to
              Schema.enumeration(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Новый приоритет"),
            "list_name" to Schema.string("Перенести задачу в этот список"),
            "project_name" to Schema.string("Привязать задачу к этому проекту"),
            "recurrence" to
              Schema.enumeration(
                listOf("NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"),
                "Новое правило повторения",
              ),
            "add_subtask_title" to Schema.string("Добавить подзадачу с этим названием"),
            "add_tag_names" to Schema.array(Schema.string(), "Добавить теги к задаче"),
            "reminder_minutes_before" to Schema.integer("Добавить напоминание за N минут"),
            "is_pinned" to Schema.boolean("Закрепить или открепить"),
            "is_favorite" to Schema.boolean("Добавить или убрать из избранного"),
          ),
        optionalParameters =
          listOf(
            "task_id",
            "search_title",
            "new_title",
            "description",
            "notes",
            "due_date_iso",
            "due_time_hhmm",
            "clear_due_date",
            "clear_due_time",
            "priority",
            "list_name",
            "project_name",
            "recurrence",
            "add_subtask_title",
            "add_tag_names",
            "reminder_minutes_before",
            "is_pinned",
            "is_favorite",
          ),
      ),
      FunctionDeclaration(
        name = "complete_task",
        description = "Отметить задачу выполненной или вернуть её обратно в активные.",
        parameters =
          mapOf(
            "task_id" to Schema.integer("Точный ID задачи"),
            "search_title" to Schema.string("Название задачи"),
            "completed" to Schema.boolean("true — выполнить, false — вернуть в работу"),
          ),
        optionalParameters = listOf("task_id", "search_title", "completed"),
      ),
      FunctionDeclaration(
        name = "delete_task",
        description =
          "Удалить одну задачу (в корзину или навсегда). Если включено подтверждение опасных действий, инструмент запросит подтверждение у пользователя.",
        parameters =
          mapOf(
            "task_id" to Schema.integer("Точный ID задачи"),
            "search_title" to Schema.string("Название задачи"),
            "permanent" to Schema.boolean("Удалить навсегда без корзины (по умолчанию false)"),
          ),
        optionalParameters = listOf("task_id", "search_title", "permanent"),
      ),
      FunctionDeclaration(
        name = "bulk_manage_tasks",
        description =
          "Массовая операция над группой задач: удалить в корзину, завершить, перенести срок, изменить приоритет или очистить корзину.",
        parameters =
          mapOf(
            "action" to
              Schema.enumeration(
                listOf("trash", "complete", "reschedule", "set_priority", "empty_trash"),
                "Массовое действие",
              ),
            "date_filter" to
              Schema.enumeration(listOf("all", "today", "overdue"), "Фильтр по сроку задач"),
            "status_filter" to
              Schema.enumeration(listOf("active", "completed", "all"), "Фильтр по статусу задач"),
            "list_name" to Schema.string("Ограничить списком"),
            "new_due_date_iso" to Schema.string("Новая дата YYYY-MM-DD для действия reschedule"),
            "new_priority" to
              Schema.enumeration(
                listOf("LOW", "NORMAL", "HIGH", "CRITICAL"),
                "Новый приоритет для действия set_priority",
              ),
          ),
        optionalParameters =
          listOf("date_filter", "status_filter", "list_name", "new_due_date_iso", "new_priority"),
      ),
      FunctionDeclaration(
        name = "create_note",
        description = "Создать текстовую заметку в разделе Заметки.",
        parameters =
          mapOf(
            "title" to Schema.string("Короткий заголовок заметки"),
            "content" to Schema.string("Основной текст заметки"),
            "is_pinned" to Schema.boolean("Закрепить заметку"),
            "is_favorite" to Schema.boolean("Отметить избранной"),
          ),
        optionalParameters = listOf("title", "is_pinned", "is_favorite"),
      ),
      FunctionDeclaration(
        name = "search_notes",
        description = "Найти заметки по тексту или заголовку.",
        parameters = mapOf("query" to Schema.string("Поисковый запрос по заметкам")),
        optionalParameters = listOf("query"),
      ),
      FunctionDeclaration(
        name = "update_note",
        description = "Обновить заголовок, текст, закрепление или избранное существующей заметки.",
        parameters =
          mapOf(
            "note_id" to Schema.integer("Точный ID заметки"),
            "search_title" to Schema.string("Название или часть текста заметки"),
            "new_title" to Schema.string("Новый заголовок заметки"),
            "new_content" to Schema.string("Полностью новый текст заметки"),
            "append_content" to Schema.string("Дописать текст в конец существующей заметки"),
            "is_pinned" to Schema.boolean("Закрепить или открепить"),
            "is_favorite" to Schema.boolean("В избранное или убрать"),
          ),
        optionalParameters =
          listOf(
            "note_id",
            "search_title",
            "new_title",
            "new_content",
            "append_content",
            "is_pinned",
            "is_favorite",
          ),
      ),
      FunctionDeclaration(
        name = "delete_note",
        description = "Удалить заметку (с подтверждением, если включено в настройках).",
        parameters =
          mapOf(
            "note_id" to Schema.integer("Точный ID заметки"),
            "search_title" to Schema.string("Заголовок заметки"),
          ),
        optionalParameters = listOf("note_id", "search_title"),
      ),
      FunctionDeclaration(
        name = "convert_note_to_task",
        description = "Преобразовать существующую заметку в задачу.",
        parameters =
          mapOf(
            "note_id" to Schema.integer("ID заметки"),
            "search_title" to Schema.string("Название заметки"),
            "due_date_iso" to Schema.string("Дата срока задачи в формате YYYY-MM-DD"),
            "priority" to
              Schema.enumeration(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Приоритет задачи"),
            "delete_source_note" to Schema.boolean("Удалить исходную заметку после создания задачи"),
          ),
        optionalParameters =
          listOf("note_id", "search_title", "due_date_iso", "priority", "delete_source_note"),
      ),
      FunctionDeclaration(
        name = "create_list_or_project",
        description = "Создать новый список задач или новый проект.",
        parameters =
          mapOf(
            "type" to Schema.enumeration(listOf("list", "project"), "Что создать: list или project"),
            "name" to Schema.string("Название списка или проекта"),
            "description" to Schema.string("Краткое описание (для проекта)"),
          ),
        optionalParameters = listOf("description"),
      ),
    )
  }

  private suspend fun buildSystemInstruction(context: AiContextSnapshot): Content {
    val listsNames = dao.getAllListsOnce().joinToString(", ") { it.name }.ifBlank { "нет" }
    val projectNames =
      dao.getAllProjectsOnce().filter { !it.isArchived }.joinToString(", ") { it.name }.ifBlank { "нет" }
    val tagNames = dao.getAllTagsOnce().joinToString(", ") { it.name }.ifBlank { "нет" }
    val calendarCtx = DateTimeUtils.buildAiCalendarContext(context.timezoneId)

    val lastTaskInfo =
      if (context.lastTaskId != null && !context.lastTaskTitle.isNullOrBlank()) {
        "Последняя упомянутая задача: id=${context.lastTaskId}, «${context.lastTaskTitle}»."
      } else "Последней упомянутой задачи нет."

    val lastNoteInfo =
      if (context.lastNoteId != null && !context.lastNoteTitle.isNullOrBlank()) {
        "Последняя упомянутая заметка: id=${context.lastNoteId}, «${context.lastNoteTitle}»."
      } else "Последней упомянутой заметки нет."

    val promptText =
      """
      Ты — TaskFlow AI, встроенный интеллектуальный голосовой и текстовый помощник в Android-приложении TaskFlow для управления задачами и заметками.
      Всегда общайся с пользователем естественно, кратко, дружелюбно и исключительно на русском языке (если пользователь сам не просит другой язык).

      $calendarCtx

      Контекст рабочего пространства пользователя (${context.userName.ifBlank { "Пользователь" }}):
      - Активных задач: ${context.activeTasksCount}, на сегодня: ${context.todayTasksCount}, просроченных: ${context.overdueTasksCount}.
      - Заметок: ${context.notesCount}, списков: ${context.listsCount}, проектов: ${context.projectsCount}.
      - Доступные списки: $listsNames
      - Доступные проекты: $projectNames
      - Доступные теги: $tagNames
      - $lastTaskInfo
      - $lastNoteInfo

      Строгие правила работы с инструментами:
      1. НИКОГДА не выдумывай выполненные изменения — для любых действий или чтения данных обязательно вызывай соответствующий инструмент.
      2. Если пользователь просит добавить или изменить задачу/заметку, НО НЕ называет дату или время, НЕ подставляй их сам — оставь поля пустыми.
      3. Разговорные формулировки времени и дат ("завтра утром" = 09:00, "вечером" = 19:00, "в пятницу", "через два дня") переводи в точные значения YYYY-MM-DD и HH:MM по справочнику дней выше.
      4. Если инструмент вернул status="ambiguous" и список кандидатов, НЕ угадывай — вежливо перечисли найденные варианты и попроси пользователя уточнить, какой именно элемент имеется в виду.
      5. Если инструмент вернул status="awaiting_confirmation", объясни пользователю, какое действие подготовлено, и предложи нажать кнопку «Подтвердить» или «Отмена» прямо под твоим сообщением.
      6. Если пользователь ссылается на только что созданный или найденный объект ("перенеси её на завтра", "добавь к ней подзадачу", "преврати эту заметку в задачу"), используй ID последней упомянутой задачи/заметки из контекста.
      7. Отвечай лаконично и по делу (удобно для озвучивания голосом), без лишнего markdown-шума и звёздочек.
      """.trimIndent()

    return content { text(promptText) }
  }

  private fun createModel(
    modelName: String,
    thinkingLevel: ThinkingLevel,
    systemInstruction: Content,
  ): GenerativeModel =
    aiService.generativeModel(
      modelName = modelName,
      generationConfig =
        generationConfig {
          thinkingConfig = thinkingConfig {
            this.thinkingLevel = thinkingLevel
          }
        },
      systemInstruction = systemInstruction,
      tools = listOf(Tool.functionDeclarations(toolDeclarations)),
    )

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase()
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    systemInstruction: Content,
    block: suspend (GenerativeModel) -> T,
  ): T {
    val primary = createModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, systemInstruction)
    val fallback = createModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, systemInstruction)
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model $PRIMARY_MODEL_NAME timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model $PRIMARY_MODEL_NAME hit transient failure; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  override suspend fun processPrompt(
    prompt: String,
    history: List<AiChatMessage>,
    context: AiContextSnapshot,
  ): TaskAiReply {
    if (!ensureFirebaseInitialized()) {
      Log.e(TAG, "FirebaseApp is not initialized and could not be initialized from resources.")
      return TaskAiReply(
        replyText =
          "Firebase не инициализирован в этой сборке (отсутствуют параметры google-services.json). Пересоберите APK с файлом google-services.json и актуальным ключом подписи.",
        isError = true,
      )
    }
    return try {
      val systemInstruction = buildSystemInstruction(context)
      val mappedHistory =
        history
          .filter { !it.isError && it.text.isNotBlank() }
          .takeLast(12)
          .map { msg ->
            content(role = if (msg.role == AiTurnRole.USER) "user" else "model") {
              text(msg.text)
            }
          }

      val collectedPreviews = mutableListOf<AiActionPreview>()
      val collectedPending = mutableListOf<PendingToolAction>()
      var lastTaskId = context.lastTaskId
      var lastTaskTitle = context.lastTaskTitle
      var lastNoteId = context.lastNoteId
      var lastNoteTitle = context.lastNoteTitle

      val finalText =
        runWithFallback(systemInstruction) { model ->
          val chat = model.startChat(history = mappedHistory)
          var response = chat.sendMessage(prompt)
          var round = 0

          while (response.functionCalls.isNotEmpty() && round < MAX_TOOL_ROUNDS) {
            round++
            val calls = response.functionCalls
            val toolResponses = mutableListOf<Pair<String, JsonObject>>()

            for (call in calls) {
              val argsObj = JsonObject(call.args)
              val outcome = toolExecutor.executeTool(call.name, argsObj, context)
              outcome.actionPreview?.let { collectedPreviews.add(it) }
              outcome.pendingAction?.let { collectedPending.add(it) }
              if (outcome.referencedTaskId != null) {
                lastTaskId = outcome.referencedTaskId
                lastTaskTitle = outcome.referencedTaskTitle
              }
              if (outcome.referencedNoteId != null) {
                lastNoteId = outcome.referencedNoteId
                lastNoteTitle = outcome.referencedNoteTitle
              }
              toolResponses.add(call.name to outcome.responseJson)
            }

            response =
              chat.sendMessage(
                content("user") {
                  toolResponses.forEach { (fnName, fnJson) ->
                    part(FunctionResponsePart(fnName, fnJson))
                  }
                }
              )
          }

          response.text?.trim().orEmpty()
        }

      val resolvedReplyText =
        finalText.ifBlank {
          if (collectedPreviews.isNotEmpty()) {
            collectedPreviews.joinToString("\n") { "${it.title}: ${it.details}" }
          } else {
            return TaskAiReply(
              replyText = "Модель вернула пустой ответ. Попробуйте переформулировать запрос.",
              isError = true,
            )
          }
        }

      TaskAiReply(
        replyText = resolvedReplyText,
        isError = false,
        actionPreviews = collectedPreviews,
        pendingActions = collectedPending,
        needsConfirmation = collectedPending.isNotEmpty(),
        updatedLastTaskId = lastTaskId,
        updatedLastTaskTitle = lastTaskTitle,
        updatedLastNoteId = lastNoteId,
        updatedLastNoteTitle = lastNoteTitle,
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Gemini request timed out after primary and fallback attempts", e)
      TaskAiReply(
        replyText = "Превышено время ожидания ответа от Gemini. Проверьте интернет-соединение и попробуйте снова.",
        isError = true,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Firebase AI inference failed", e)
      TaskAiReply(
        replyText = mapReadableError(e),
        isError = true,
      )
    }
  }

  override suspend fun resolveConfirmation(
    message: AiChatMessage,
    approved: Boolean,
    context: AiContextSnapshot,
  ): TaskAiReply {
    if (!approved) {
      return TaskAiReply(
        replyText = "Хорошо, действие отменено. Никаких изменений не внесено.",
        actionPreviews =
          message.actionPreviews.map { it.copy(status = AiActionStatus.CANCELLED) },
      )
    }

    if (message.pendingActions.isEmpty()) {
      return TaskAiReply(
        replyText = "Нет ожидающих подтверждения действий.",
        isError = true,
      )
    }

    val resultingPreviews = mutableListOf<AiActionPreview>()
    val errors = mutableListOf<String>()
    var lastTaskId = context.lastTaskId
    var lastTaskTitle = context.lastTaskTitle
    var lastNoteId = context.lastNoteId
    var lastNoteTitle = context.lastNoteTitle

    for (pending in message.pendingActions) {
      try {
        val argsJson = Json.parseToJsonElement(pending.argsJson).jsonObject
        val outcome =
          toolExecutor.executeTool(
            toolName = pending.toolName,
            args = argsJson,
            context = context,
            bypassConfirmation = true,
          )
        val status = outcome.responseJson["status"]?.jsonPrimitive?.contentOrNull
        if (status == "error") {
          val err = outcome.responseJson["error"]?.jsonPrimitive?.contentOrNull ?: "Ошибка выполнения"
          errors.add(err)
          resultingPreviews.add(
            AiActionPreview(
              title = pending.title,
              details = err,
              isDestructive = pending.isDestructive,
              status = AiActionStatus.FAILED,
            )
          )
        } else {
          resultingPreviews.add(
            outcome.actionPreview ?: AiActionPreview(
              title = pending.title,
              details = pending.details,
              isDestructive = pending.isDestructive,
              status = AiActionStatus.EXECUTED,
            )
          )
          if (outcome.referencedTaskId != null) {
            lastTaskId = outcome.referencedTaskId
            lastTaskTitle = outcome.referencedTaskTitle
          }
          if (outcome.referencedNoteId != null) {
            lastNoteId = outcome.referencedNoteId
            lastNoteTitle = outcome.referencedNoteTitle
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed executing confirmed action ${pending.toolName}", e)
        val msg = e.localizedMessage ?: "Неизвестная ошибка"
        errors.add(msg)
        resultingPreviews.add(
          AiActionPreview(
            title = pending.title,
            details = msg,
            isDestructive = pending.isDestructive,
            status = AiActionStatus.FAILED,
          )
        )
      }
    }

    val summary =
      when {
        errors.isNotEmpty() && resultingPreviews.all { it.status == AiActionStatus.FAILED } ->
          "Не удалось выполнить действие: ${errors.joinToString("; ")}"
        errors.isNotEmpty() ->
          "Часть действий выполнена, но возникли ошибки: ${errors.joinToString("; ")}"
        else ->
          "Готово! Выполнено: ${resultingPreviews.joinToString(", ") { "${it.title} (${it.details})" }}."
      }

    return TaskAiReply(
      replyText = summary,
      isError = errors.isNotEmpty(),
      actionPreviews = resultingPreviews,
      updatedLastTaskId = lastTaskId,
      updatedLastTaskTitle = lastTaskTitle,
      updatedLastNoteId = lastNoteId,
      updatedLastNoteTitle = lastNoteTitle,
    )
  }

  private fun mapReadableError(e: Exception): String {
    val raw = e.localizedMessage ?: e.message.orEmpty()
    val lower = raw.lowercase()
    return when {
      "app check" in lower || "403" in lower ->
        "Ошибка проверки безопасности App Check (HTTP 403). Убедитесь, что устройство подключено к сети и приложение запущено с актуальной конфигурацией Firebase. ($raw)"
      e is QuotaExceededException || "429" in lower || "quota" in lower ->
        "Превышен лимит запросов к Gemini (HTTP 429). Подождите немного и повторите попытку."
      "network" in lower || "unable to resolve host" in lower || "connect" in lower ->
        "Нет подключения к интернету для обращения к Gemini. Проверьте сеть и попробуйте снова."
      raw.isNotBlank() ->
        "Не удалось получить ответ от Gemini: $raw"
      else ->
        "Не удалось выполнить запрос к Gemini. Попробуйте снова."
    }
  }
}
