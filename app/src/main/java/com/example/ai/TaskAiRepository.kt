package com.example.ai

import java.util.UUID

enum class AiTurnRole {
  USER,
  ASSISTANT,
}

enum class AiActionStatus {
  SAMPLE_PREVIEW,
  AWAITING_CONFIRMATION,
  CONFIRMED,
  CANCELLED,
}

data class AiActionPreview(
  val title: String,
  val details: String,
  val isDestructive: Boolean = false,
  val status: AiActionStatus = AiActionStatus.SAMPLE_PREVIEW,
)

data class AiChatMessage(
  val id: String = UUID.randomUUID().toString(),
  val role: AiTurnRole,
  val text: String,
  val timestampMillis: Long = System.currentTimeMillis(),
  val isVoiceInput: Boolean = false,
  val isPlaceholderSample: Boolean = false,
  val actionPreviews: List<AiActionPreview> = emptyList(),
  val needsConfirmation: Boolean = false,
  val confirmationResolved: Boolean = false,
)

data class AiContextSnapshot(
  val userName: String,
  val activeTasksCount: Int,
  val todayTasksCount: Int,
  val overdueTasksCount: Int,
  val notesCount: Int,
  val listsCount: Int,
  val projectsCount: Int,
  val timezoneId: String,
  val confirmDestructiveActions: Boolean,
  val previewSimpleCommands: Boolean,
)

data class TaskAiReply(
  val replyText: String,
  val isPlaceholderSample: Boolean,
  val actionPreviews: List<AiActionPreview> = emptyList(),
  val needsConfirmation: Boolean = false,
)

interface TaskAiRepository {
  val isFirebaseConnected: Boolean
  val statusNotice: String

  suspend fun processPrompt(
    prompt: String,
    history: List<AiChatMessage>,
    context: AiContextSnapshot,
  ): TaskAiReply

  suspend fun resolveConfirmation(
    message: AiChatMessage,
    approved: Boolean,
  ): TaskAiReply
}

/**
 * Placeholder implementation used when Firebase AI Logic is not enabled.
 * Returns clearly labeled sample responses without invoking Gemini or external REST endpoints.
 */
class PlaceholderTaskAiRepository : TaskAiRepository {
  override val isFirebaseConnected: Boolean = false

  override val statusNotice: String =
    "Для интеллектуального распознавания команд через Gemini в TaskFlow AI требуется подключить Firebase AI Logic. Сейчас ассистент работает в демонстрационном режиме с примерами ответов."

  override suspend fun processPrompt(
    prompt: String,
    history: List<AiChatMessage>,
    context: AiContextSnapshot,
  ): TaskAiReply {
    val lower = prompt.lowercase()
    val looksDestructive =
      listOf("удал", "очист", "корзин", "сотри").any { lower.contains(it) }
    val looksLikeNote =
      listOf("заметк", "иде", "запиши").any { lower.contains(it) }
    val looksLikeStats =
      listOf("план", "статистик", "сегодня", "просроч", "сколько").any { lower.contains(it) }

    return when {
      looksDestructive -> {
        TaskAiReply(
          replyText =
            "[Демо-пример • Требуется Firebase]\nВ активном режиме Gemini сначала запрашивает подтверждение перед удалением или очисткой. Сейчас реальные данные не изменены.",
          isPlaceholderSample = true,
          needsConfirmation = context.confirmDestructiveActions,
          actionPreviews =
            listOf(
              AiActionPreview(
                title = "Пример: Запрос подтверждения удаления",
                details = "Запрос: «${prompt.take(64)}»",
                isDestructive = true,
                status =
                  if (context.confirmDestructiveActions) AiActionStatus.AWAITING_CONFIRMATION
                  else AiActionStatus.SAMPLE_PREVIEW,
              )
            ),
        )
      }

      looksLikeNote -> {
        TaskAiReply(
          replyText =
            "[Демо-пример • Требуется Firebase]\nТак выглядит пример создания заметки через TaskFlow AI. Подключите Firebase AI Logic, чтобы ассистент автоматически сохранял диктовку в раздел «Заметки».",
          isPlaceholderSample = true,
          actionPreviews =
            listOf(
              AiActionPreview(
                title = "Пример: Новая заметка",
                details = "Текст сохранится в раздел «Заметки» (без смешивания с задачами).",
                status = AiActionStatus.SAMPLE_PREVIEW,
              )
            ),
        )
      }

      looksLikeStats -> {
        TaskAiReply(
          replyText =
            "[Демо-пример • Требуется Firebase]\nСейчас в вашем TaskFlow: на сегодня — ${context.todayTasksCount}, просрочено — ${context.overdueTasksCount}, всего активных задач — ${context.activeTasksCount}, заметок — ${context.notesCount}. После подключения Firebase AI Logic ассистент сможет детально разбирать расписание и управлять задачами.",
          isPlaceholderSample = true,
          actionPreviews =
            listOf(
              AiActionPreview(
                title = "Пример: Сводка по рабочему пространству",
                details = "Задач сегодня: ${context.todayTasksCount}, Заметок: ${context.notesCount}",
                status = AiActionStatus.SAMPLE_PREVIEW,
              )
            ),
        )
      }

      else -> {
        TaskAiReply(
          replyText =
            "[Демо-пример • Требуется Firebase]\nКоманда принята в демонстрационном режиме: «${prompt.take(80)}». Чтобы TaskFlow AI понимал естественную речь и выполнял действия через Gemini, включите Firebase AI Logic.",
          isPlaceholderSample = true,
          needsConfirmation = context.previewSimpleCommands,
          actionPreviews =
            listOf(
              AiActionPreview(
                title = "Пример команды TaskFlow AI",
                details = "Поддержка создания, переноса сроков, приоритетов и напоминаний работает после включения Firebase.",
                status =
                  if (context.previewSimpleCommands) AiActionStatus.AWAITING_CONFIRMATION
                  else AiActionStatus.SAMPLE_PREVIEW,
              )
            ),
        )
      }
    }
  }

  override suspend fun resolveConfirmation(
    message: AiChatMessage,
    approved: Boolean,
  ): TaskAiReply {
    val label = if (approved) "подтверждён в демо-режиме" else "отменён"
    return TaskAiReply(
      replyText =
        "[Демо-пример • Требуется Firebase]\nСценарий подтверждения $label. Для реального выполнения команд через Gemini подключите Firebase AI Logic.",
      isPlaceholderSample = true,
    )
  }
}
