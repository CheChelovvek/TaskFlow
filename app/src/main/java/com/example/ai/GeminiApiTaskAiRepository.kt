package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.example.data.db.TaskFlowDao
import com.example.data.repository.TaskRepository
import com.example.util.DateTimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiApiTaskAiRepo"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-2.5-flash"
private const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
private const val LEGACY_FALLBACK_MODEL = "gemini-2.0-flash"
private const val MAX_TOOL_ROUNDS = 5
private const val PLACEHOLDER_API_KEY = "MY_GEMINI_API_KEY"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

private class GeminiHttpException(
  val code: Int,
  val apiMessage: String,
) : Exception("HTTP $code: $apiMessage")

class GeminiApiTaskAiRepository(
  private val dao: TaskFlowDao,
  taskRepository: TaskRepository,
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .build(),
) : TaskAiRepository {

  private val toolExecutor = TaskFlowToolExecutor(dao, taskRepository)
  private val json = Json { ignoreUnknownKeys = true }

  override val isAiConfigured: Boolean
    get() = resolveApiKey(null).isNotBlank()

  override val statusNotice: String
    get() =
      if (isAiConfigured) {
        "TaskFlow AI подключён напрямую к Gemini API (без Firebase)."
      } else {
        "Укажите Gemini API ключ в настройках TaskFlow AI ниже, чтобы общаться с ассистентом."
      }

  override fun isConfiguredForKey(userApiKey: String?): Boolean = resolveApiKey(userApiKey).isNotBlank()

  companion object {
    private val EXTRACT_KEY_REGEX =
      Regex("""(?:AIza[0-9A-Za-z_-]{20,}|AQ\.[0-9A-Za-z._-]{20,})""")
    private val HEADER_KEY_REGEX =
      Regex("""x-goog-api-key:\s*['"]?([A-Za-z0-9._-]{16,})""")

    fun normalizeApiKey(raw: String?): String {
      val trimmed = raw?.trim().orEmpty()
      if (trimmed.isBlank() || trimmed == PLACEHOLDER_API_KEY) return ""
      EXTRACT_KEY_REGEX.find(trimmed)?.let { return it.value }
      HEADER_KEY_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
      val sanitized = trimmed.filter { it.code in 0x21..0x7E }
      return if (sanitized == PLACEHOLDER_API_KEY) "" else sanitized
    }

    fun resolveApiKey(userApiKey: String?): String {
      val userNormalized = normalizeApiKey(userApiKey)
      if (userNormalized.isNotBlank()) {
        return userNormalized
      }
      return normalizeApiKey(BuildConfig.GEMINI_API_KEY)
    }
  }

  private val functionDeclarationsJson: JsonArray by lazy {
    buildJsonArray {
      add(
        toolSchema(
          name = "get_workspace_overview",
          description =
            "Получить сводку по текущему состоянию задач, заметок, списков, проектов, тегов и статистике выполнения на сегодня.",
        )
      )
      add(
        toolSchema(
          name = "search_tasks",
          description =
            "Найти и отфильтровать задачи пользователя по названию, статусу, дате, приоритету, списку или проекту.",
          properties =
            mapOf(
              "query" to strProp("Поисковый запрос по названию, описанию, заметкам или тегу задачи"),
              "status" to enumProp(listOf("active", "completed", "all"), "Статус задач"),
              "date_filter" to
                enumProp(
                  listOf("all", "today", "tomorrow", "overdue", "upcoming", "no_date"),
                  "Фильтр по сроку",
                ),
              "priority" to enumProp(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Приоритет"),
              "list_name" to strProp("Название списка задач"),
              "project_name" to strProp("Название проекта"),
            ),
        )
      )
      add(
        toolSchema(
          name = "create_task",
          description =
            "Создать новую задачу в TaskFlow. Не придумывай дату или время, если пользователь их не назвал.",
          properties =
            mapOf(
              "title" to strProp("Краткое и понятное название задачи"),
              "description" to strProp("Дополнительное описание задачи"),
              "notes" to strProp("Внутренние пометки к задаче"),
              "due_date_iso" to strProp("Дата выполнения в формате YYYY-MM-DD (только если указана пользователем)"),
              "due_time_hhmm" to strProp("Время в формате HH:MM 24ч (только если указано пользователем)"),
              "priority" to enumProp(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Приоритет задачи"),
              "list_name" to strProp("Название списка для добавления задачи"),
              "project_name" to strProp("Название проекта для привязки задачи"),
              "recurrence" to enumProp(listOf("NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"), "Повторение"),
              "tag_names" to strArrayProp("Список тегов для задачи"),
              "subtasks" to strArrayProp("Список подзадач"),
              "reminder_minutes_before" to intProp("За сколько минут до срока напомнить"),
              "is_pinned" to boolProp("Закрепить задачу сверху"),
              "is_favorite" to boolProp("Добавить задачу в избранное"),
            ),
          required = listOf("title"),
        )
      )
      add(
        toolSchema(
          name = "update_task",
          description =
            "Изменить существующую задачу: название, дату, время, приоритет, список, проект, теги, закрепление, избранное, повторение или добавить подзадачу.",
          properties =
            mapOf(
              "task_id" to intProp("Точный ID задачи, если известен из контекста"),
              "search_title" to strProp("Название существующей задачи для поиска"),
              "new_title" to strProp("Новое название задачи"),
              "description" to strProp("Новое описание задачи"),
              "notes" to strProp("Новые заметки задачи"),
              "due_date_iso" to strProp("Новая дата в формате YYYY-MM-DD"),
              "due_time_hhmm" to strProp("Новое время в формате HH:MM"),
              "clear_due_date" to boolProp("Очистить дату срока задачи"),
              "clear_due_time" to boolProp("Очистить время задачи"),
              "priority" to enumProp(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Новый приоритет"),
              "list_name" to strProp("Перенести задачу в этот список"),
              "project_name" to strProp("Привязать задачу к этому проекту"),
              "recurrence" to enumProp(listOf("NONE", "DAILY", "WEEKLY", "MONTHLY", "YEARLY"), "Правило повторения"),
              "add_subtask_title" to strProp("Добавить подзадачу с этим названием"),
              "add_tag_names" to strArrayProp("Добавить теги к задаче"),
              "reminder_minutes_before" to intProp("Добавить напоминание за N минут"),
              "is_pinned" to boolProp("Закрепить или открепить"),
              "is_favorite" to boolProp("Добавить или убрать из избранного"),
            ),
        )
      )
      add(
        toolSchema(
          name = "complete_task",
          description = "Отметить задачу выполненной или вернуть её обратно в активные.",
          properties =
            mapOf(
              "task_id" to intProp("Точный ID задачи"),
              "search_title" to strProp("Название задачи"),
              "completed" to boolProp("true — выполнить, false — вернуть в работу"),
            ),
        )
      )
      add(
        toolSchema(
          name = "delete_task",
          description =
            "Удалить одну задачу (в корзину или навсегда). Если включено подтверждение опасных действий, инструмент запросит подтверждение у пользователя.",
          properties =
            mapOf(
              "task_id" to intProp("Точный ID задачи"),
              "search_title" to strProp("Название задачи"),
              "permanent" to boolProp("Удалить навсегда без корзины (по умолчанию false)"),
            ),
        )
      )
      add(
        toolSchema(
          name = "bulk_manage_tasks",
          description =
            "Массовая операция над группой задач: удалить в корзину, завершить, перенести срок, изменить приоритет или очистить корзину.",
          properties =
            mapOf(
              "action" to
                enumProp(
                  listOf("trash", "complete", "reschedule", "set_priority", "empty_trash"),
                  "Массовое действие",
                ),
              "date_filter" to enumProp(listOf("all", "today", "overdue"), "Фильтр по сроку задач"),
              "status_filter" to enumProp(listOf("active", "completed", "all"), "Фильтр по статусу задач"),
              "list_name" to strProp("Ограничить списком"),
              "new_due_date_iso" to strProp("Новая дата YYYY-MM-DD для действия reschedule"),
              "new_priority" to enumProp(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Новый приоритет"),
            ),
          required = listOf("action"),
        )
      )
      add(
        toolSchema(
          name = "create_note",
          description = "Создать текстовую заметку в разделе Заметки.",
          properties =
            mapOf(
              "title" to strProp("Короткий заголовок заметки"),
              "content" to strProp("Основной текст заметки"),
              "is_pinned" to boolProp("Закрепить заметку"),
              "is_favorite" to boolProp("Отметить избранной"),
            ),
          required = listOf("content"),
        )
      )
      add(
        toolSchema(
          name = "search_notes",
          description = "Найти заметки по тексту или заголовку.",
          properties = mapOf("query" to strProp("Поисковый запрос по заметкам")),
        )
      )
      add(
        toolSchema(
          name = "update_note",
          description = "Обновить заголовок, текст, закрепление или избранное существующей заметки.",
          properties =
            mapOf(
              "note_id" to intProp("Точный ID заметки"),
              "search_title" to strProp("Название или часть текста заметки"),
              "new_title" to strProp("Новый заголовок заметки"),
              "new_content" to strProp("Полностью новый текст заметки"),
              "append_content" to strProp("Дописать текст в конец существующей заметки"),
              "is_pinned" to boolProp("Закрепить или открепить"),
              "is_favorite" to boolProp("В избранное или убрать"),
            ),
        )
      )
      add(
        toolSchema(
          name = "delete_note",
          description = "Удалить заметку (с подтверждением, если включено в настройках).",
          properties =
            mapOf(
              "note_id" to intProp("Точный ID заметки"),
              "search_title" to strProp("Заголовок заметки"),
            ),
        )
      )
      add(
        toolSchema(
          name = "convert_note_to_task",
          description = "Преобразовать существующую заметку в задачу.",
          properties =
            mapOf(
              "note_id" to intProp("ID заметки"),
              "search_title" to strProp("Название заметки"),
              "due_date_iso" to strProp("Дата срока задачи в формате YYYY-MM-DD"),
              "priority" to enumProp(listOf("LOW", "NORMAL", "HIGH", "CRITICAL"), "Приоритет задачи"),
              "delete_source_note" to boolProp("Удалить исходную заметку после создания задачи"),
            ),
        )
      )
      add(
        toolSchema(
          name = "create_list_or_project",
          description = "Создать новый список задач или новый проект.",
          properties =
            mapOf(
              "type" to enumProp(listOf("list", "project"), "Что создать: list или project"),
              "name" to strProp("Название списка или проекта"),
              "description" to strProp("Краткое описание (для проекта)"),
            ),
          required = listOf("type", "name"),
        )
      )
    }
  }

  private fun toolSchema(
    name: String,
    description: String,
    properties: Map<String, JsonObject> = emptyMap(),
    required: List<String> = emptyList(),
  ): JsonObject = buildJsonObject {
    put("name", name)
    put("description", description)
    if (properties.isNotEmpty()) {
      put(
        "parameters",
        buildJsonObject {
          put("type", "OBJECT")
          put(
            "properties",
            buildJsonObject {
              properties.forEach { (k, v) -> put(k, v) }
            },
          )
          if (required.isNotEmpty()) {
            put(
              "required",
              buildJsonArray {
                required.forEach { add(JsonPrimitive(it)) }
              },
            )
          }
        },
      )
    }
  }

  private fun strProp(desc: String): JsonObject = buildJsonObject {
    put("type", "STRING")
    put("description", desc)
  }

  private fun intProp(desc: String): JsonObject = buildJsonObject {
    put("type", "INTEGER")
    put("description", desc)
  }

  private fun boolProp(desc: String): JsonObject = buildJsonObject {
    put("type", "BOOLEAN")
    put("description", desc)
  }

  private fun strArrayProp(desc: String): JsonObject = buildJsonObject {
    put("type", "ARRAY")
    put("description", desc)
    put("items", buildJsonObject { put("type", "STRING") })
  }

  private fun enumProp(values: List<String>, desc: String): JsonObject = buildJsonObject {
    put("type", "STRING")
    put("description", desc)
    put(
      "enum",
      buildJsonArray {
        values.forEach { add(JsonPrimitive(it)) }
      },
    )
  }

  private suspend fun buildSystemInstructionText(context: AiContextSnapshot): String {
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

    return """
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
  }

  private fun buildRequestBody(
    systemInstructionText: String,
    contents: List<JsonObject>,
  ): String {
    val body = buildJsonObject {
      put(
        "system_instruction",
        buildJsonObject {
          put(
            "parts",
            buildJsonArray {
              add(buildJsonObject { put("text", systemInstructionText) })
            },
          )
        },
      )
      put(
        "contents",
        buildJsonArray {
          contents.forEach { add(it) }
        },
      )
      put(
        "tools",
        buildJsonArray {
          add(buildJsonObject { put("function_declarations", functionDeclarationsJson) })
        },
      )
      put(
        "generation_config",
        buildJsonObject {
          put("temperature", 0.3)
        },
      )
    }
    return body.toString()
  }

  private suspend fun callGenerateContent(
    model: String,
    apiKey: String,
    requestBodyJson: String,
  ): JsonObject = withContext(Dispatchers.IO) {
    val url = "$GEMINI_API_BASE/$model:generateContent"
    val request =
      Request.Builder()
        .url(url)
        .addHeader("x-goog-api-key", apiKey)
        .addHeader("Content-Type", "application/json")
        .post(requestBodyJson.toRequestBody(JSON_MEDIA_TYPE))
        .build()

    client.newCall(request).execute().use { response ->
      val rawBody = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        val parsedErr =
          runCatching {
            json.parseToJsonElement(rawBody).jsonObject["error"]
              ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
          }.getOrNull()
        throw GeminiHttpException(response.code, parsedErr ?: rawBody.take(220))
      }
      json.parseToJsonElement(rawBody).jsonObject
    }
  }

  private fun isRetryableForFallback(e: Exception): Boolean {
    if (e is GeminiHttpException) {
      return e.code == 404 || e.code == 429 || e.code == 500 || e.code == 503 || e.code == 504
    }
    return false
  }

  private suspend fun executeWithModelFallback(
    apiKey: String,
    systemInstructionText: String,
    contents: List<JsonObject>,
  ): JsonObject {
    val body = buildRequestBody(systemInstructionText, contents)
    val models = listOf(PRIMARY_MODEL, FALLBACK_MODEL, LEGACY_FALLBACK_MODEL)
    var lastError: Exception? = null
    for ((index, model) in models.withIndex()) {
      currentCoroutineContext().ensureActive()
      try {
        return callGenerateContent(model, apiKey, body)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        if (!isRetryableForFallback(e) || index == models.lastIndex) {
          throw e
        }
        Log.w(TAG, "Model $model failed with retryable error (${e.message}), trying fallback")
      }
    }
    throw (lastError ?: IllegalStateException("No Gemini models available"))
  }

  override suspend fun processPrompt(
    prompt: String,
    history: List<AiChatMessage>,
    context: AiContextSnapshot,
  ): TaskAiReply {
    val apiKey = resolveApiKey(context.userApiKey)
    if (apiKey.isBlank()) {
      return TaskAiReply(
        replyText =
          "Не указан Gemini API ключ. Вставьте ваш ключ в настройках TaskFlow AI (иконка шестерёнки сверху или в разделе Настройки).",
        isError = true,
      )
    }

    return try {
      val systemInstruction = buildSystemInstructionText(context)
      val conversationContents = mutableListOf<JsonObject>()
      history
        .filter { !it.isError && it.text.isNotBlank() }
        .takeLast(12)
        .forEach { msg ->
          conversationContents.add(
            buildJsonObject {
              put("role", if (msg.role == AiTurnRole.USER) "user" else "model")
              put(
                "parts",
                buildJsonArray {
                  add(buildJsonObject { put("text", msg.text) })
                },
              )
            }
          )
        }
      conversationContents.add(
        buildJsonObject {
          put("role", "user")
          put(
            "parts",
            buildJsonArray {
              add(buildJsonObject { put("text", prompt) })
            },
          )
        }
      )

      val collectedPreviews = mutableListOf<AiActionPreview>()
      val collectedPending = mutableListOf<PendingToolAction>()
      var lastTaskId = context.lastTaskId
      var lastTaskTitle = context.lastTaskTitle
      var lastNoteId = context.lastNoteId
      var lastNoteTitle = context.lastNoteTitle

      var finalText = ""
      var round = 0
      while (round <= MAX_TOOL_ROUNDS) {
        val responseJson =
          executeWithModelFallback(apiKey, systemInstruction, conversationContents)

        val candidateContent =
          responseJson["candidates"]
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("content")
            ?.jsonObject
            ?: break

        val parts = candidateContent["parts"]?.jsonArray ?: JsonArray(emptyList())
        val functionCalls =
          parts.mapNotNull { el ->
            el.jsonObject["functionCall"]?.jsonObject
          }

        if (functionCalls.isEmpty() || round == MAX_TOOL_ROUNDS) {
          finalText =
            parts
              .filter { el -> el.jsonObject["thought"]?.jsonPrimitive?.booleanOrNull != true }
              .mapNotNull { el -> el.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
              .joinToString("\n")
              .trim()
          break
        }

        round++
        // Preserve raw model content (including any thoughtSignature on functionCall parts)
        val normalizedModelContent = buildJsonObject {
          put("role", "model")
          put("parts", parts)
        }
        conversationContents.add(normalizedModelContent)

        val responseParts = buildJsonArray {
          for (call in functionCalls) {
            val fnName = call["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val argsObj = call["args"]?.jsonObject ?: JsonObject(emptyMap())
            val outcome = toolExecutor.executeTool(fnName, argsObj, context)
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
            add(
              buildJsonObject {
                put(
                  "functionResponse",
                  buildJsonObject {
                    put("name", fnName)
                    put("response", outcome.responseJson)
                  },
                )
              }
            )
          }
        }

        conversationContents.add(
          buildJsonObject {
            put("role", "user")
            put("parts", responseParts)
          }
        )
      }

      val resolvedReplyText =
        finalText.ifBlank {
          if (collectedPreviews.isNotEmpty()) {
            collectedPreviews.joinToString("\n") { "${it.title}: ${it.details}" }
          } else {
            return TaskAiReply(
              replyText = "Gemini вернул пустой ответ. Попробуйте переформулировать запрос.",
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
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Direct Gemini API inference failed", e)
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
    if (e is GeminiHttpException) {
      val lower = e.apiMessage.lowercase()
      return when {
        e.code == 400 && ("api key" in lower || "api_key" in lower || "invalid" in lower) ->
          "Неверный Gemini API ключ. Проверьте ключ в настройках TaskFlow AI. (${e.apiMessage})"
        e.code == 401 || e.code == 403 ->
          "Доступ к Gemini API отклонён (HTTP ${e.code}). Проверьте права или корректность API-ключа в настройках. (${e.apiMessage})"
        e.code == 429 ->
          "Превышен лимит запросов Gemini API (HTTP 429). Подождите немного и попробуйте снова."
        e.code >= 500 ->
          "Временная ошибка сервера Gemini (HTTP ${e.code}). Повторите запрос через пару секунд."
        else ->
          "Ошибка Gemini API (HTTP ${e.code}): ${e.apiMessage}"
      }
    }
    if (e is IOException) {
      return "Не удалось связаться с Gemini API. Проверьте подключение к интернету и попробуйте снова."
    }
    val raw = e.localizedMessage ?: e.message.orEmpty()
    if ("x-goog-api-key" in raw.lowercase() || "unexpected char" in raw.lowercase()) {
      return "Некорректный формат Gemini API ключа (возможно, вставлен лишний текст или перенос строки). Откройте Настройки и вставьте только сам ключ."
    }
    return if (raw.isNotBlank()) "Ошибка при обращении к Gemini: $raw"
    else "Не удалось выполнить запрос к Gemini."
  }
}
