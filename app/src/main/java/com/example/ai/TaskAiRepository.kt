package com.example.ai

import java.util.UUID

enum class AiTurnRole {
  USER,
  ASSISTANT,
}

enum class AiActionStatus {
  EXECUTED,
  AWAITING_CONFIRMATION,
  CONFIRMED,
  CANCELLED,
  FAILED,
}

data class AiActionPreview(
  val title: String,
  val details: String,
  val isDestructive: Boolean = false,
  val status: AiActionStatus = AiActionStatus.EXECUTED,
)

data class PendingToolAction(
  val toolName: String,
  val argsJson: String,
  val title: String,
  val details: String,
  val isDestructive: Boolean,
)

data class AiChatMessage(
  val id: String = UUID.randomUUID().toString(),
  val role: AiTurnRole,
  val text: String,
  val timestampMillis: Long = System.currentTimeMillis(),
  val isVoiceInput: Boolean = false,
  val isError: Boolean = false,
  val actionPreviews: List<AiActionPreview> = emptyList(),
  val pendingActions: List<PendingToolAction> = emptyList(),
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
  val lastTaskId: Long? = null,
  val lastTaskTitle: String? = null,
  val lastNoteId: Long? = null,
  val lastNoteTitle: String? = null,
  val userApiKey: String = "",
)

data class TaskAiReply(
  val replyText: String,
  val isError: Boolean = false,
  val actionPreviews: List<AiActionPreview> = emptyList(),
  val pendingActions: List<PendingToolAction> = emptyList(),
  val needsConfirmation: Boolean = false,
  val updatedLastTaskId: Long? = null,
  val updatedLastTaskTitle: String? = null,
  val updatedLastNoteId: Long? = null,
  val updatedLastNoteTitle: String? = null,
)

interface TaskAiRepository {
  val isAiConfigured: Boolean
  val statusNotice: String

  fun isConfiguredForKey(userApiKey: String?): Boolean = isAiConfigured

  suspend fun processPrompt(
    prompt: String,
    history: List<AiChatMessage>,
    context: AiContextSnapshot,
  ): TaskAiReply

  suspend fun resolveConfirmation(
    message: AiChatMessage,
    approved: Boolean,
    context: AiContextSnapshot,
  ): TaskAiReply
}
