package com.example.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceOption(
  val id: String,
  val displayName: String,
  val localeTag: String,
)

class VoiceOutputManager(context: Context) {
  private var tts: TextToSpeech? = null
  private var isReady = false

  private val _isSpeaking = MutableStateFlow(false)
  val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

  private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
  val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

  init {
    tts =
      TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
          isReady = true
          tts?.language = Locale("ru", "RU")
          refreshVoices()
          tts?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
              override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
              }

              override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
              }

              @Deprecated("Deprecated in Java")
              override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
              }

              override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
              }
            }
          )
        }
      }
  }

  fun refreshVoices() {
    if (!isReady) return
    val list =
      runCatching {
        tts?.voices
          ?.filter { it.locale.language == "ru" || it.locale.language == "en" }
          ?.sortedWith(
            compareByDescending<android.speech.tts.Voice> { it.locale.language == "ru" }
              .thenBy { it.name }
          )
          ?.take(12)
          ?.mapIndexed { idx, voice ->
            val langLabel = if (voice.locale.language == "ru") "RU" else "EN"
            val quality = if (voice.isNetworkConnectionRequired) "Онлайн" else "Локальный"
            VoiceOption(
              id = voice.name,
              displayName = "Голос ${idx + 1} ($langLabel · $quality)",
              localeTag = voice.locale.toLanguageTag(),
            )
          }
          .orEmpty()
      }.getOrDefault(emptyList())
    _availableVoices.value = list
  }

  fun speak(
    text: String,
    languageTag: String = "ru-RU",
    voiceName: String = "",
    speechRate: Float = 1.0f,
    volume: Float = 1.0f,
  ) {
    if (!isReady || text.isBlank()) return
    val engine = tts ?: return
    val cleanText =
      text
        .replace("[Демо-пример • Требуется Firebase]", "")
        .replace("**", "")
        .trim()
        .take(900)
    if (cleanText.isEmpty()) return

    val locale = Locale.forLanguageTag(languageTag)
    engine.language = locale
    if (voiceName.isNotBlank()) {
      engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
    }
    engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))
    val params =
      Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1.0f))
      }
    val utteranceId = UUID.randomUUID().toString()
    _isSpeaking.value = true
    engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
  }

  fun stop() {
    runCatching { tts?.stop() }
    _isSpeaking.value = false
  }

  fun shutdown() {
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
    isReady = false
    _isSpeaking.value = false
  }
}
