package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppFontFamily
import com.example.model.AppPreferences
import com.example.model.ColorSchemePreset
import com.example.model.CornerStyle
import com.example.model.DateFormatOption
import com.example.model.HomeViewMode
import com.example.model.HomeWidgetType
import com.example.model.NavDestination
import com.example.model.NotificationSoundOption
import com.example.model.TaskDisplayStyle
import com.example.model.TaskSortOrder
import com.example.model.ThemeMode
import com.example.model.TimeFormatOption
import com.example.model.UiDensity
import com.example.model.WeekStartDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "taskflow_settings")

class SettingsRepository(private val context: Context) {

  private object Keys {
    val USER_NAME = stringPreferencesKey("user_name")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val COLOR_PRESET = stringPreferencesKey("color_preset")
    val CUSTOM_PRIMARY = longPreferencesKey("custom_primary_hex")
    val CUSTOM_SECONDARY = longPreferencesKey("custom_secondary_hex")
    val FONT_FAMILY = stringPreferencesKey("font_family")
    val TEXT_SCALE = floatPreferencesKey("text_scale")
    val UI_DENSITY = stringPreferencesKey("ui_density")
    val CORNER_STYLE = stringPreferencesKey("corner_style")
    val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
    val TASK_DISPLAY_STYLE = stringPreferencesKey("task_display_style")
    val HOME_VIEW_MODE = stringPreferencesKey("home_view_mode")
    val HOME_WIDGET_ORDER = stringPreferencesKey("home_widget_order")
    val HIDDEN_HOME_WIDGETS = stringPreferencesKey("hidden_home_widgets")
    val DEFAULT_SORT = stringPreferencesKey("default_sort")
    val DATE_FORMAT = stringPreferencesKey("date_format")
    val TIME_FORMAT = stringPreferencesKey("time_format")
    val WEEK_START = stringPreferencesKey("week_start")
    val TIMEZONE_ID = stringPreferencesKey("timezone_id")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val QUIET_MODE_ENABLED = booleanPreferencesKey("quiet_mode_enabled")
    val QUIET_UNTIL_MILLIS = longPreferencesKey("quiet_until_millis")
    val QUIET_HOURS_START = intPreferencesKey("quiet_hours_start")
    val QUIET_HOURS_END = intPreferencesKey("quiet_hours_end")
    val DEFAULT_REMINDER_MINUTES = intPreferencesKey("default_reminder_minutes")
    val NOTIFICATION_SOUND = stringPreferencesKey("notification_sound")
    val SHOW_COMPLETED_ON_HOME = booleanPreferencesKey("show_completed_on_home")
    val SHOW_CALENDAR_OVERDUE = booleanPreferencesKey("show_calendar_overdue")
    val SHOW_STREAK_WIDGET = booleanPreferencesKey("show_streak_widget")
    val LAST_SELECTED_ROUTE = stringPreferencesKey("last_selected_route")
    val SIDEBAR_EXPANDED = booleanPreferencesKey("sidebar_expanded")
    val DEMO_MODE_ACTIVE = booleanPreferencesKey("demo_mode_active")
    val AI_ENABLED = booleanPreferencesKey("ai_enabled")
    val AI_LANGUAGE_TAG = stringPreferencesKey("ai_language_tag")
    val AI_VOICE_NAME = stringPreferencesKey("ai_voice_name")
    val AI_SPEECH_RATE = floatPreferencesKey("ai_speech_rate")
    val AI_VOLUME = floatPreferencesKey("ai_volume")
    val AI_AUTO_SPEAK = booleanPreferencesKey("ai_auto_speak")
    val AI_SHOW_TRANSCRIPT = booleanPreferencesKey("ai_show_transcript_before_send")
    val AI_PREVIEW_SIMPLE = booleanPreferencesKey("ai_preview_simple_commands")
    val AI_CONFIRM_DESTRUCTIVE = booleanPreferencesKey("ai_confirm_destructive_actions")
    val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
  }

  val preferencesFlow: Flow<AppPreferences> =
    context.dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(androidx.datastore.preferences.core.emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        val widgetOrderRaw = prefs[Keys.HOME_WIDGET_ORDER]
        val widgetOrder =
          if (widgetOrderRaw.isNullOrBlank()) {
            HomeWidgetType.entries
          } else {
            val parsed =
              widgetOrderRaw.split(",").mapNotNull { name ->
                HomeWidgetType.entries.firstOrNull { it.name == name }
              }
            val missing = HomeWidgetType.entries.filter { it !in parsed }
            parsed + missing
          }

        val hiddenRaw = prefs[Keys.HIDDEN_HOME_WIDGETS]
        val hiddenWidgets =
          if (hiddenRaw.isNullOrBlank()) {
            emptySet()
          } else {
            hiddenRaw.split(",").mapNotNull { name ->
              HomeWidgetType.entries.firstOrNull { it.name == name }
            }.toSet()
          }

        AppPreferences(
          userName = prefs[Keys.USER_NAME] ?: "Пользователь",
          themeMode = parseEnum(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
          colorPreset = parseEnum(prefs[Keys.COLOR_PRESET], ColorSchemePreset.INDIGO_FLOW),
          customPrimaryHex = prefs[Keys.CUSTOM_PRIMARY] ?: 0xFF4F46E5,
          customSecondaryHex = prefs[Keys.CUSTOM_SECONDARY] ?: 0xFF0EA5E9,
          fontFamily = parseEnum(prefs[Keys.FONT_FAMILY], AppFontFamily.PLUS_JAKARTA),
          textScale = (prefs[Keys.TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.3f),
          uiDensity = parseEnum(prefs[Keys.UI_DENSITY], UiDensity.STANDARD),
          cornerStyle = parseEnum(prefs[Keys.CORNER_STYLE], CornerStyle.BALANCED),
          animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
          taskDisplayStyle = parseEnum(prefs[Keys.TASK_DISPLAY_STYLE], TaskDisplayStyle.CARDS),
          homeViewMode = parseEnum(prefs[Keys.HOME_VIEW_MODE], HomeViewMode.DETAILED),
          homeWidgetOrder = widgetOrder,
          hiddenHomeWidgets = hiddenWidgets,
          defaultSortOrder = parseEnum(prefs[Keys.DEFAULT_SORT], TaskSortOrder.DUE_DATE),
          dateFormat = parseEnum(prefs[Keys.DATE_FORMAT], DateFormatOption.DD_MM_YYYY),
          timeFormat = parseEnum(prefs[Keys.TIME_FORMAT], TimeFormatOption.H24),
          weekStartDay = parseEnum(prefs[Keys.WEEK_START], WeekStartDay.MONDAY),
          timezoneId = prefs[Keys.TIMEZONE_ID] ?: java.util.TimeZone.getDefault().id,
          notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
          quietModeEnabled = prefs[Keys.QUIET_MODE_ENABLED] ?: false,
          quietUntilMillis = prefs[Keys.QUIET_UNTIL_MILLIS]?.takeIf { it > 0L },
          quietHoursStart = prefs[Keys.QUIET_HOURS_START] ?: 22,
          quietHoursEnd = prefs[Keys.QUIET_HOURS_END] ?: 8,
          defaultReminderMinutesBefore = prefs[Keys.DEFAULT_REMINDER_MINUTES] ?: 15,
          notificationSound =
            parseEnum(prefs[Keys.NOTIFICATION_SOUND], NotificationSoundOption.DEFAULT),
          showCompletedOnHome = prefs[Keys.SHOW_COMPLETED_ON_HOME] ?: true,
          showCalendarOverdueStrip = prefs[Keys.SHOW_CALENDAR_OVERDUE] ?: true,
          showStreakWidget = prefs[Keys.SHOW_STREAK_WIDGET] ?: true,
          lastSelectedRoute = prefs[Keys.LAST_SELECTED_ROUTE] ?: NavDestination.HOME.route,
          sidebarExpanded = prefs[Keys.SIDEBAR_EXPANDED] ?: true,
          demoModeActive = prefs[Keys.DEMO_MODE_ACTIVE] ?: false,
          aiEnabled = prefs[Keys.AI_ENABLED] ?: true,
          aiLanguageTag = prefs[Keys.AI_LANGUAGE_TAG] ?: "ru-RU",
          aiVoiceName = prefs[Keys.AI_VOICE_NAME] ?: "",
          aiSpeechRate = (prefs[Keys.AI_SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
          aiVolume = (prefs[Keys.AI_VOLUME] ?: 1.0f).coerceIn(0.1f, 1.0f),
          aiAutoSpeak = prefs[Keys.AI_AUTO_SPEAK] ?: true,
          aiShowTranscriptBeforeSend = prefs[Keys.AI_SHOW_TRANSCRIPT] ?: true,
          aiPreviewSimpleCommands = prefs[Keys.AI_PREVIEW_SIMPLE] ?: false,
          aiConfirmDestructiveActions = prefs[Keys.AI_CONFIRM_DESTRUCTIVE] ?: true,
          geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
        )
      }

  suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
    context.dataStore.edit { prefs ->
      val current = readFromPrefs(prefs)
      val next = transform(current)
      writeToPrefs(prefs, next)
    }
  }

  suspend fun resetToDefaults() {
    context.dataStore.edit { prefs ->
      val lastRoute = prefs[Keys.LAST_SELECTED_ROUTE] ?: NavDestination.HOME.route
      val demo = prefs[Keys.DEMO_MODE_ACTIVE] ?: false
      prefs.clear()
      prefs[Keys.LAST_SELECTED_ROUTE] = lastRoute
      prefs[Keys.DEMO_MODE_ACTIVE] = demo
    }
  }

  suspend fun replaceAllFromBackup(restored: AppPreferences) {
    context.dataStore.edit { prefs ->
      writeToPrefs(prefs, restored)
    }
  }

  private fun readFromPrefs(prefs: Preferences): AppPreferences {
    val widgetOrderRaw = prefs[Keys.HOME_WIDGET_ORDER]
    val widgetOrder =
      if (widgetOrderRaw.isNullOrBlank()) {
        HomeWidgetType.entries
      } else {
        val parsed =
          widgetOrderRaw.split(",").mapNotNull { name ->
            HomeWidgetType.entries.firstOrNull { it.name == name }
          }
        parsed + HomeWidgetType.entries.filter { it !in parsed }
      }

    val hiddenRaw = prefs[Keys.HIDDEN_HOME_WIDGETS]
    val hiddenWidgets =
      if (hiddenRaw.isNullOrBlank()) {
        emptySet()
      } else {
        hiddenRaw.split(",").mapNotNull { name ->
          HomeWidgetType.entries.firstOrNull { it.name == name }
        }.toSet()
      }

    return AppPreferences(
      userName = prefs[Keys.USER_NAME] ?: "Пользователь",
      themeMode = parseEnum(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
      colorPreset = parseEnum(prefs[Keys.COLOR_PRESET], ColorSchemePreset.INDIGO_FLOW),
      customPrimaryHex = prefs[Keys.CUSTOM_PRIMARY] ?: 0xFF4F46E5,
      customSecondaryHex = prefs[Keys.CUSTOM_SECONDARY] ?: 0xFF0EA5E9,
      fontFamily = parseEnum(prefs[Keys.FONT_FAMILY], AppFontFamily.PLUS_JAKARTA),
      textScale = (prefs[Keys.TEXT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.3f),
      uiDensity = parseEnum(prefs[Keys.UI_DENSITY], UiDensity.STANDARD),
      cornerStyle = parseEnum(prefs[Keys.CORNER_STYLE], CornerStyle.BALANCED),
      animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
      taskDisplayStyle = parseEnum(prefs[Keys.TASK_DISPLAY_STYLE], TaskDisplayStyle.CARDS),
      homeViewMode = parseEnum(prefs[Keys.HOME_VIEW_MODE], HomeViewMode.DETAILED),
      homeWidgetOrder = widgetOrder,
      hiddenHomeWidgets = hiddenWidgets,
      defaultSortOrder = parseEnum(prefs[Keys.DEFAULT_SORT], TaskSortOrder.DUE_DATE),
      dateFormat = parseEnum(prefs[Keys.DATE_FORMAT], DateFormatOption.DD_MM_YYYY),
      timeFormat = parseEnum(prefs[Keys.TIME_FORMAT], TimeFormatOption.H24),
      weekStartDay = parseEnum(prefs[Keys.WEEK_START], WeekStartDay.MONDAY),
      timezoneId = prefs[Keys.TIMEZONE_ID] ?: java.util.TimeZone.getDefault().id,
      notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
      quietModeEnabled = prefs[Keys.QUIET_MODE_ENABLED] ?: false,
      quietUntilMillis = prefs[Keys.QUIET_UNTIL_MILLIS]?.takeIf { it > 0L },
      quietHoursStart = prefs[Keys.QUIET_HOURS_START] ?: 22,
      quietHoursEnd = prefs[Keys.QUIET_HOURS_END] ?: 8,
      defaultReminderMinutesBefore = prefs[Keys.DEFAULT_REMINDER_MINUTES] ?: 15,
      notificationSound =
        parseEnum(prefs[Keys.NOTIFICATION_SOUND], NotificationSoundOption.DEFAULT),
      showCompletedOnHome = prefs[Keys.SHOW_COMPLETED_ON_HOME] ?: true,
      showCalendarOverdueStrip = prefs[Keys.SHOW_CALENDAR_OVERDUE] ?: true,
      showStreakWidget = prefs[Keys.SHOW_STREAK_WIDGET] ?: true,
      lastSelectedRoute = prefs[Keys.LAST_SELECTED_ROUTE] ?: NavDestination.HOME.route,
      sidebarExpanded = prefs[Keys.SIDEBAR_EXPANDED] ?: true,
      demoModeActive = prefs[Keys.DEMO_MODE_ACTIVE] ?: false,
      aiEnabled = prefs[Keys.AI_ENABLED] ?: true,
      aiLanguageTag = prefs[Keys.AI_LANGUAGE_TAG] ?: "ru-RU",
      aiVoiceName = prefs[Keys.AI_VOICE_NAME] ?: "",
      aiSpeechRate = (prefs[Keys.AI_SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
      aiVolume = (prefs[Keys.AI_VOLUME] ?: 1.0f).coerceIn(0.1f, 1.0f),
      aiAutoSpeak = prefs[Keys.AI_AUTO_SPEAK] ?: true,
      aiShowTranscriptBeforeSend = prefs[Keys.AI_SHOW_TRANSCRIPT] ?: true,
      aiPreviewSimpleCommands = prefs[Keys.AI_PREVIEW_SIMPLE] ?: false,
      aiConfirmDestructiveActions = prefs[Keys.AI_CONFIRM_DESTRUCTIVE] ?: true,
      geminiApiKey = prefs[Keys.GEMINI_API_KEY] ?: "",
    )
  }

  private fun writeToPrefs(
    prefs: androidx.datastore.preferences.core.MutablePreferences,
    value: AppPreferences,
  ) {
    prefs[Keys.USER_NAME] = value.userName
    prefs[Keys.THEME_MODE] = value.themeMode.name
    prefs[Keys.COLOR_PRESET] = value.colorPreset.name
    prefs[Keys.CUSTOM_PRIMARY] = value.customPrimaryHex
    prefs[Keys.CUSTOM_SECONDARY] = value.customSecondaryHex
    prefs[Keys.FONT_FAMILY] = value.fontFamily.name
    prefs[Keys.TEXT_SCALE] = value.textScale
    prefs[Keys.UI_DENSITY] = value.uiDensity.name
    prefs[Keys.CORNER_STYLE] = value.cornerStyle.name
    prefs[Keys.ANIMATIONS_ENABLED] = value.animationsEnabled
    prefs[Keys.TASK_DISPLAY_STYLE] = value.taskDisplayStyle.name
    prefs[Keys.HOME_VIEW_MODE] = value.homeViewMode.name
    prefs[Keys.HOME_WIDGET_ORDER] = value.homeWidgetOrder.joinToString(",") { it.name }
    prefs[Keys.HIDDEN_HOME_WIDGETS] = value.hiddenHomeWidgets.joinToString(",") { it.name }
    prefs[Keys.DEFAULT_SORT] = value.defaultSortOrder.name
    prefs[Keys.DATE_FORMAT] = value.dateFormat.name
    prefs[Keys.TIME_FORMAT] = value.timeFormat.name
    prefs[Keys.WEEK_START] = value.weekStartDay.name
    prefs[Keys.TIMEZONE_ID] = value.timezoneId
    prefs[Keys.NOTIFICATIONS_ENABLED] = value.notificationsEnabled
    prefs[Keys.QUIET_MODE_ENABLED] = value.quietModeEnabled
    prefs[Keys.QUIET_UNTIL_MILLIS] = value.quietUntilMillis ?: 0L
    prefs[Keys.QUIET_HOURS_START] = value.quietHoursStart
    prefs[Keys.QUIET_HOURS_END] = value.quietHoursEnd
    prefs[Keys.DEFAULT_REMINDER_MINUTES] = value.defaultReminderMinutesBefore
    prefs[Keys.NOTIFICATION_SOUND] = value.notificationSound.name
    prefs[Keys.SHOW_COMPLETED_ON_HOME] = value.showCompletedOnHome
    prefs[Keys.SHOW_CALENDAR_OVERDUE] = value.showCalendarOverdueStrip
    prefs[Keys.SHOW_STREAK_WIDGET] = value.showStreakWidget
    prefs[Keys.LAST_SELECTED_ROUTE] = value.lastSelectedRoute
    prefs[Keys.SIDEBAR_EXPANDED] = value.sidebarExpanded
    prefs[Keys.DEMO_MODE_ACTIVE] = value.demoModeActive
    prefs[Keys.AI_ENABLED] = value.aiEnabled
    prefs[Keys.AI_LANGUAGE_TAG] = value.aiLanguageTag
    prefs[Keys.AI_VOICE_NAME] = value.aiVoiceName
    prefs[Keys.AI_SPEECH_RATE] = value.aiSpeechRate
    prefs[Keys.AI_VOLUME] = value.aiVolume
    prefs[Keys.AI_AUTO_SPEAK] = value.aiAutoSpeak
    prefs[Keys.AI_SHOW_TRANSCRIPT] = value.aiShowTranscriptBeforeSend
    prefs[Keys.AI_PREVIEW_SIMPLE] = value.aiPreviewSimpleCommands
    prefs[Keys.AI_CONFIRM_DESTRUCTIVE] = value.aiConfirmDestructiveActions
    prefs[Keys.GEMINI_API_KEY] = value.geminiApiKey
  }

  private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
    if (raw == null) return fallback
    return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
  }
}
