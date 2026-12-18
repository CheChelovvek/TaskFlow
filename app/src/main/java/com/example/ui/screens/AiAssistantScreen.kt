package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ai.AiActionPreview
import com.example.ai.AiActionStatus
import com.example.ai.AiChatMessage
import com.example.ai.AiTurnRole
import com.example.ai.VoiceInputState
import com.example.model.AppPreferences
import com.example.ui.theme.LocalTaskFlowStyle
import kotlin.math.PI
import kotlin.math.sin

private val QuickSuggestions = listOf(
  "Что запланировано на сегодня?",
  "Создай задачу «Оплатить счета» на завтра в 10 утра",
  "Запиши заметку с идеей для нового проекта",
  "Удали выполненные задачи",
)

@Composable
fun AiAssistantScreen(
  prefs: AppPreferences,
  messages: List<AiChatMessage>,
  isProcessing: Boolean,
  draftInput: String,
  voiceState: VoiceInputState,
  isSpeaking: Boolean,
  isAiConfigured: Boolean,
  statusNotice: String,
  hasRecordPermission: () -> Boolean,
  onDraftChange: (String) -> Unit,
  onSubmitPrompt: (String) -> Unit,
  onStartListening: () -> Unit,
  onStopListening: () -> Unit,
  onClearVoiceError: () -> Unit,
  onSpeakText: (String) -> Unit,
  onStopSpeaking: () -> Unit,
  onNewConversation: () -> Unit,
  onResolveConfirmation: (String, Boolean) -> Unit,
  onOpenAiSettings: () -> Unit,
  onSaveGeminiApiKey: (String) -> Unit = {},
) {
  val style = LocalTaskFlowStyle.current
  val listState = rememberLazyListState()
  var permissionDeniedNotice by remember { mutableStateOf(false) }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        permissionDeniedNotice = false
        onStartListening()
      } else {
        permissionDeniedNotice = true
      }
    }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Header toolbar
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier.size(34.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                Brush.linearGradient(
                  listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                )
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
          )
        }
        Column {
          Text("TaskFlow AI", style = MaterialTheme.typography.titleMedium)
          Text(
            text = if (isAiConfigured) "Gemini API подключён" else "Требуется Gemini API ключ",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(verticalAlignment = Alignment.CenterVertically) {
        if (isSpeaking) {
          IconButton(
            onClick = onStopSpeaking,
            modifier = Modifier.testTag("ai_stop_speaking_btn"),
          ) {
            Icon(Icons.Rounded.Stop, contentDescription = "Остановить озвучивание")
          }
        }
        IconButton(
          onClick = onNewConversation,
          modifier = Modifier.testTag("ai_new_dialog_btn"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = "Новый диалог")
        }
        IconButton(
          onClick = onOpenAiSettings,
          modifier = Modifier.testTag("ai_settings_shortcut_btn"),
        ) {
          Icon(Icons.Rounded.Settings, contentDescription = "Настройки TaskFlow AI")
        }
      }
    }

    // Inline Gemini API key prompt when not configured
    if (!isAiConfigured) {
      var inlineKey by remember(prefs.geminiApiKey) { mutableStateOf(prefs.geminiApiKey) }
      var showKey by remember { mutableStateOf(false) }
      Surface(
        shape = RoundedCornerShape(style.mediumCorner),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = Modifier.testTag("ai_gemini_key_banner"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = statusNotice,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = inlineKey,
              onValueChange = { inlineKey = it },
              label = { Text("Gemini API Key (AIza... или AQ...)") },
              singleLine = true,
              visualTransformation =
                if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showKey = !showKey }) {
                  Icon(
                    imageVector =
                      if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (showKey) "Скрыть ключ" else "Показать ключ",
                  )
                }
              },
              modifier = Modifier.weight(1f).testTag("ai_inline_key_input"),
            )
            Button(
              onClick = { onSaveGeminiApiKey(inlineKey.trim()) },
              enabled = inlineKey.isNotBlank(),
              modifier = Modifier.testTag("ai_inline_save_key_btn"),
            ) {
              Text("Сохранить")
            }
          }
        }
      }
    }

    if (!prefs.aiEnabled) {
      Surface(
        shape = RoundedCornerShape(style.mediumCorner),
        color = MaterialTheme.colorScheme.errorContainer,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "TaskFlow AI сейчас отключён в настройках.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = onOpenAiSettings) { Text("Настроить") }
        }
      }
    }

    // Conversation / Empty intro area
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      if (messages.isEmpty()) {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item {
            Surface(
              shape = RoundedCornerShape(style.largeCorner),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Говорите или пишите на русском языке",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    "Нажмите на кнопку микрофона ниже или введите текст. Распознанную фразу можно отредактировать перед отправкой.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          item {
            Text(
              text = "Примеры запросов",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          items(QuickSuggestions) { suggestion ->
            AssistChip(
              onClick = { onSubmitPrompt(suggestion) },
              label = { Text(suggestion) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
            )
          }
        }
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(vertical = 6.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(messages, key = { it.id }) { msg ->
            ChatBubbleItem(
              message = msg,
              onSpeak = { onSpeakText(msg.text) },
              onConfirm = { approved -> onResolveConfirmation(msg.id, approved) },
            )
          }
        }
      }
    }

    // Voice errors / Permission notice
    AnimatedVisibility(visible = permissionDeniedNotice || voiceState.errorMessage != null) {
      Surface(
        shape = RoundedCornerShape(style.smallCorner),
        color = MaterialTheme.colorScheme.errorContainer,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                if (permissionDeniedNotice)
                  "Доступ к микрофону отклонён. Разрешите запись аудио в настройках или используйте текстовый ввод."
                else voiceState.errorMessage.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
            )
          }
          IconButton(
            onClick = {
              permissionDeniedNotice = false
              onClearVoiceError()
            }
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Закрыть сообщение")
          }
        }
      }
    }

    // Voice Waveform & Large Mic Trigger Stage
    Surface(
      shape = RoundedCornerShape(style.largeCorner),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AudioWaveformVisualizer(
          isListening = voiceState.isListening,
          isProcessing = isProcessing,
          isSpeaking = isSpeaking,
          rmsLevel = voiceState.rmsLevel,
          animationsEnabled = prefs.animationsEnabled,
          modifier = Modifier.fillMaxWidth().height(42.dp),
        )

        val stageLabel =
          when {
            voiceState.isListening ->
              voiceState.partialTranscript.ifBlank { "Слушаю вас... Говорите чётко" }
            isProcessing -> "Обрабатываю запрос..."
            isSpeaking -> "Озвучиваю ответ..."
            !voiceState.isRecognitionAvailable ->
              "Голосовой ввод недоступен на этом устройстве — используйте текст"
            else -> "Нажмите на микрофон для голосовой команды"
          }

        Text(
          text = stageLabel,
          style = MaterialTheme.typography.labelMedium,
          color =
            if (voiceState.isListening) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(
            onClick = {
              if (voiceState.isListening) {
                onStopListening()
              } else if (hasRecordPermission()) {
                onStartListening()
              } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            enabled = prefs.aiEnabled && !isProcessing,
            shape = CircleShape,
            color =
              if (voiceState.isListening) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.primary,
            contentColor =
              if (voiceState.isListening) MaterialTheme.colorScheme.onError
              else MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 4.dp,
            modifier = Modifier.size(60.dp).testTag("ai_mic_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (voiceState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription =
                  if (voiceState.isListening) "Остановить запись" else "Начать запись голоса",
                modifier = Modifier.size(28.dp),
              )
            }
          }
        }
      }
    }

    // Editable Transcript & Text Chat Input Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = draftInput,
        onValueChange = onDraftChange,
        placeholder = {
          Text(
            if (prefs.aiShowTranscriptBeforeSend) "Текст команды или правка речи..."
            else "Напишите команду ассистенту..."
          )
        },
        maxLines = 3,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions =
          KeyboardActions(
            onSend = {
              if (draftInput.isNotBlank()) onSubmitPrompt(draftInput)
            }
          ),
        modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
      )

      FilledTonalIconButton(
        onClick = { if (draftInput.isNotBlank()) onSubmitPrompt(draftInput) },
        enabled = draftInput.isNotBlank() && !isProcessing && prefs.aiEnabled,
        modifier = Modifier.testTag("ai_send_button"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Отправить команду")
      }
    }
  }
}

@Composable
private fun ChatBubbleItem(
  message: AiChatMessage,
  onSpeak: () -> Unit,
  onConfirm: (Boolean) -> Unit,
) {
  val style = LocalTaskFlowStyle.current
  val isUser = message.role == AiTurnRole.USER

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
  ) {
    Surface(
      modifier = Modifier.widthIn(max = 520.dp),
      shape = RoundedCornerShape(style.mediumCorner),
      color =
        when {
          isUser -> MaterialTheme.colorScheme.primaryContainer
          message.isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
          else -> MaterialTheme.colorScheme.surface
        },
      border =
        when {
          isUser -> null
          message.isError -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
          else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (isUser) "Вы" else "TaskFlow AI",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color =
                when {
                  isUser -> MaterialTheme.colorScheme.onPrimaryContainer
                  message.isError -> MaterialTheme.colorScheme.error
                  else -> MaterialTheme.colorScheme.primary
                },
            )
            if (message.isVoiceInput) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Голосовой ввод",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
            if (message.isError) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.errorContainer,
              ) {
                Text(
                  text = "Ошибка",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }

          if (!isUser) {
            IconButton(
              onClick = onSpeak,
              modifier = Modifier.testTag("ai_speak_msg_${message.id}"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Озвучить ответ",
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        Text(
          text = message.text,
          style = MaterialTheme.typography.bodyMedium,
          color =
            when {
              isUser -> MaterialTheme.colorScheme.onPrimaryContainer
              message.isError -> MaterialTheme.colorScheme.onErrorContainer
              else -> MaterialTheme.colorScheme.onSurface
            },
        )

        message.actionPreviews.forEach { preview ->
          ActionPreviewCard(preview)
        }

        if (message.needsConfirmation && !message.confirmationResolved) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onConfirm(true) },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor =
                    if (message.actionPreviews.any { it.isDestructive })
                      MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                ),
              modifier = Modifier.testTag("ai_confirm_btn"),
            ) {
              Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Подтвердить")
            }
            OutlinedButton(
              onClick = { onConfirm(false) },
              modifier = Modifier.testTag("ai_cancel_btn"),
            ) {
              Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Отмена")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ActionPreviewCard(preview: AiActionPreview) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      BorderStroke(
        1.dp,
        if (preview.isDestructive) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(preview.title, style = MaterialTheme.typography.labelLarge)
        val statusText =
          when (preview.status) {
            AiActionStatus.EXECUTED -> "Выполнено"
            AiActionStatus.AWAITING_CONFIRMATION -> "Ждёт подтверждения"
            AiActionStatus.CONFIRMED -> "Подтверждено"
            AiActionStatus.CANCELLED -> "Отменено"
            AiActionStatus.FAILED -> "Ошибка"
          }
        Text(
          text = statusText,
          style = MaterialTheme.typography.labelSmall,
          color =
            when (preview.status) {
              AiActionStatus.CANCELLED, AiActionStatus.FAILED -> MaterialTheme.colorScheme.error
              else -> MaterialTheme.colorScheme.primary
            },
        )
      }
      if (preview.details.isNotBlank()) {
        Text(
          text = preview.details,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun AudioWaveformVisualizer(
  isListening: Boolean,
  isProcessing: Boolean,
  isSpeaking: Boolean,
  rmsLevel: Float,
  animationsEnabled: Boolean,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary
  val idleColor = MaterialTheme.colorScheme.outlineVariant

  val smoothRms by
    animateFloatAsState(
      targetValue = if (isListening) rmsLevel.coerceIn(0.12f, 1.0f) else 0f,
      animationSpec = tween(durationMillis = 90),
      label = "rms_smooth",
    )

  val infinite = rememberInfiniteTransition(label = "wave_phase")
  val phase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "wave_angle",
    )

  Canvas(modifier = modifier) {
    val barCount = 24
    val spacing = size.width / (barCount * 2f)
    val barWidth = (size.width - spacing * (barCount - 1)) / barCount
    val centerY = size.height / 2f
    val active = isListening || isProcessing || isSpeaking

    for (i in 0 until barCount) {
      val normIndex = i.toFloat() / (barCount - 1)
      val envelope = sin(normIndex * PI).toFloat().coerceAtLeast(0.22f)
      val wave =
        if (!animationsEnabled && active) 0.55f
        else
          when {
            isListening -> {
              val ripple = (sin(phase + i * 0.55f) * 0.5f + 0.5f)
              (0.18f + smoothRms * 0.82f * (0.45f + 0.55f * ripple)) * envelope
            }
            isProcessing || isSpeaking -> {
              val ripple = (sin(phase * 1.4f + i * 0.45f) * 0.5f + 0.5f)
              (0.2f + 0.55f * ripple) * envelope
            }
            else -> 0.14f
          }

      val barHeight = (size.height * wave).coerceAtLeast(6.dp.toPx())
      val left = i * (barWidth + spacing)
      val color =
        when {
          isListening -> if (i % 2 == 0) primary else secondary
          isProcessing || isSpeaking -> secondary
          else -> idleColor
        }
      drawRoundRect(
        color = color,
        topLeft = Offset(left, centerY - barHeight / 2f),
        size = Size(barWidth, barHeight),
        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
      )
    }
  }
}
