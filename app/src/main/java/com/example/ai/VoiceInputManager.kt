package com.example.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceInputState(
  val isListening: Boolean = false,
  val rmsLevel: Float = 0f,
  val partialTranscript: String = "",
  val finalTranscript: String? = null,
  val errorMessage: String? = null,
  val isRecognitionAvailable: Boolean = true,
)

class VoiceInputManager(private val context: Context) {
  private var speechRecognizer: SpeechRecognizer? = null

  private val _state =
    MutableStateFlow(
      VoiceInputState(isRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
  val state: StateFlow<VoiceInputState> = _state.asStateFlow()

  fun hasRecordPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  fun refreshAvailability(): Boolean {
    val available = SpeechRecognizer.isRecognitionAvailable(context)
    _state.value = _state.value.copy(isRecognitionAvailable = available)
    return available
  }

  fun startListening(languageTag: String = "ru-RU") {
    if (!hasRecordPermission()) {
      _state.value =
        _state.value.copy(
          isListening = false,
          errorMessage = "Необходимо разрешение на доступ к микрофону.",
        )
      return
    }
    if (!refreshAvailability()) {
      _state.value =
        _state.value.copy(
          isListening = false,
          errorMessage =
            "На устройстве не найдена служба распознавания речи. Вы можете ввести команду текстом.",
        )
      return
    }

    destroyRecognizer()
    val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
    speechRecognizer = recognizer
    recognizer.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
          _state.value =
            _state.value.copy(
              isListening = true,
              rmsLevel = 0.12f,
              partialTranscript = "",
              finalTranscript = null,
              errorMessage = null,
            )
        }

        override fun onBeginningOfSpeech() {
          _state.value = _state.value.copy(isListening = true, rmsLevel = 0.35f)
        }

        override fun onRmsChanged(rmsdB: Float) {
          // Typical SpeechRecognizer RMS dB range is roughly -2..10 dB.
          val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.06f, 1.0f)
          _state.value = _state.value.copy(rmsLevel = normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
          _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
        }

        override fun onError(error: Int) {
          val msg =
            when (error) {
              SpeechRecognizer.ERROR_AUDIO -> "Ошибка записи аудио с микрофона."
              SpeechRecognizer.ERROR_CLIENT -> "Распознавание остановлено."
              SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Нет разрешения на использование микрофона."
              SpeechRecognizer.ERROR_NETWORK,
              SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Нет соединения с сервисом распознавания речи. Попробуйте текстовый ввод."
              SpeechRecognizer.ERROR_NO_MATCH ->
                "Речь не распознана. Попробуйте сказать чётче или введите команду текстом."
              SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "Распознаватель занят. Повторите попытку через секунду."
              SpeechRecognizer.ERROR_SERVER -> "Ошибка сервиса распознавания речи."
              SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "Время ожидания речи истекло. Нажмите на микрофон ещё раз."
              else -> "Не удалось распознать речь (код $error)."
            }
          _state.value =
            _state.value.copy(
              isListening = false,
              rmsLevel = 0f,
              errorMessage = msg,
            )
        }

        override fun onResults(results: Bundle?) {
          val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
          val spoken = matches?.firstOrNull()?.trim().orEmpty()
          _state.value =
            _state.value.copy(
              isListening = false,
              rmsLevel = 0f,
              partialTranscript = spoken,
              finalTranscript = spoken.ifEmpty { null },
              errorMessage = if (spoken.isEmpty()) "Не удалось распознать текст речи." else null,
            )
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
          val partial = matches?.firstOrNull()?.trim().orEmpty()
          if (partial.isNotEmpty()) {
            _state.value = _state.value.copy(partialTranscript = partial)
          }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      }
    )

    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
      }

    _state.value =
      _state.value.copy(
        isListening = true,
        rmsLevel = 0.1f,
        partialTranscript = "",
        finalTranscript = null,
        errorMessage = null,
      )
    recognizer.startListening(intent)
  }

  fun stopListening() {
    speechRecognizer?.stopListening()
    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
  }

  fun cancelListening() {
    speechRecognizer?.cancel()
    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
  }

  fun clearError() {
    _state.value = _state.value.copy(errorMessage = null)
  }

  fun consumeFinalTranscript() {
    _state.value = _state.value.copy(finalTranscript = null)
  }

  private fun destroyRecognizer() {
    runCatching {
      speechRecognizer?.cancel()
      speechRecognizer?.destroy()
    }
    speechRecognizer = null
  }

  fun destroy() {
    destroyRecognizer()
  }
}
