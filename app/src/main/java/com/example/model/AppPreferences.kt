package com.example.model

enum class ThemeMode(val label: String) {
  SYSTEM("Системная"),
  LIGHT("Светлая"),
  DARK("Тёмная"),
}

enum class ColorSchemePreset(
  val label: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val tertiaryHex: Long,
) {
  INDIGO_FLOW("Индиго", 0xFF4F46E5, 0xFF0EA5E9, 0xFF8B5CF6),
  EMERALD_ZEN("Изумруд", 0xFF059669, 0xFF14B8A6, 0xFF3B82F6),
  SUNSET_CORAL("Коралл", 0xFFE11D48, 0xFFF97316, 0xFFEC4899),
  MIDNIGHT_GOLD("Янтарь", 0xFFD97706, 0xFFF59E0B, 0xFF6366F1),
  OCEAN_CYAN("Океан", 0xFF0284C7, 0xFF06B6D4, 0xFF6366F1),
  CUSTOM("Свой цвет", 0xFF4F46E5, 0xFF0EA5E9, 0xFF8B5CF6),
}

enum class AppFontFamily(val label: String) {
  PLUS_JAKARTA("Plus Jakarta Sans"),
  INTER("Inter"),
  OUTFIT("Outfit"),
  JETBRAINS_MONO("JetBrains Mono"),
  PLAYFAIR("Playfair Display"),
  SYSTEM("Системный"),
}

enum class UiDensity(val label: String, val itemSpacingDp: Int, val cardPaddingDp: Int) {
  COMPACT("Компактный", 6, 10),
  STANDARD("Стандартный", 10, 14),
  COMFORTABLE("Просторный", 14, 18),
}

enum class CornerStyle(val label: String, val smallDp: Int, val mediumDp: Int, val largeDp: Int) {
  SHARP("Строгий", 6, 8, 12),
  BALANCED("Сбалансированный", 10, 16, 22),
  ROUNDED("Мягкий", 16, 24, 30),
}

enum class TaskDisplayStyle(val label: String) {
  COMPACT_LIST("Компактный список"),
  DETAILED_LIST("Подробный список"),
  CARDS("Карточки"),
}

enum class HomeViewMode(val label: String) {
  DETAILED("Подробный"),
  COMPACT("Компактный"),
}

enum class HomeWidgetType(val label: String) {
  PROGRESS_SUMMARY("Прогресс дня"),
  QUICK_ADD("Быстрое добавление"),
  OVERDUE_ALERT("Просроченные дела"),
  PINNED_IMPORTANT("Важные и закреплённые"),
  UPCOMING_TASKS("Ближайшие задачи"),
}

enum class TaskSortOrder(val label: String) {
  DUE_DATE("По сроку"),
  PRIORITY("По приоритету"),
  CREATED_AT("По дате создания"),
  ALPHABETICAL("По алфавиту"),
  MANUAL("Пользовательский порядок"),
}

enum class DateFormatOption(val label: String, val pattern: String) {
  DD_MM_YYYY("31.12.2026", "dd.MM.yyyy"),
  MM_DD_YYYY("12/31/2026", "MM/dd/yyyy"),
  ISO_YYYY_MM_DD("2026-12-31", "yyyy-MM-dd"),
}

enum class TimeFormatOption(val label: String, val is24Hour: Boolean) {
  H24("24 часа (14:30)", true),
  H12("12 часов (2:30 PM)", false),
}

enum class WeekStartDay(val label: String) {
  MONDAY("Понедельник"),
  SUNDAY("Воскресенье"),
}

enum class NotificationSoundOption(val label: String) {
  DEFAULT("Стандартный звук"),
  GENTLE_CHIME("Мягкий сигнал"),
  SILENT("Без звука"),
}

enum class NavDestination(val route: String, val label: String) {
  HOME("home", "Главная"),
  TODAY("today", "Сегодня"),
  UPCOMING("upcoming", "Предстоящие"),
  CALENDAR("calendar", "Календарь"),
  PROJECTS("projects", "Проекты"),
  LISTS("lists", "Списки"),
  FAVORITES("favorites", "Избранное"),
  SMART_LISTS("smart_lists", "Умные списки"),
  COMPLETED("completed", "Выполненные"),
  ARCHIVE("archive", "Архив"),
  TRASH("trash", "Корзина"),
  STATS("stats", "Статистика"),
  NOTES("notes", "Заметки"),
  AI_ASSISTANT("ai_assistant", "TaskFlow AI"),
  SETTINGS("settings", "Настройки"),
  SEARCH("search", "Поиск"),
}

data class AppPreferences(
  val userName: String = "Алексей",
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val colorPreset: ColorSchemePreset = ColorSchemePreset.INDIGO_FLOW,
  val customPrimaryHex: Long = 0xFF4F46E5,
  val customSecondaryHex: Long = 0xFF0EA5E9,
  val fontFamily: AppFontFamily = AppFontFamily.PLUS_JAKARTA,
  val textScale: Float = 1.0f,
  val uiDensity: UiDensity = UiDensity.STANDARD,
  val cornerStyle: CornerStyle = CornerStyle.BALANCED,
  val animationsEnabled: Boolean = true,
  val taskDisplayStyle: TaskDisplayStyle = TaskDisplayStyle.CARDS,
  val homeViewMode: HomeViewMode = HomeViewMode.DETAILED,
  val homeWidgetOrder: List<HomeWidgetType> = HomeWidgetType.entries,
  val hiddenHomeWidgets: Set<HomeWidgetType> = emptySet(),
  val defaultSortOrder: TaskSortOrder = TaskSortOrder.DUE_DATE,
  val dateFormat: DateFormatOption = DateFormatOption.DD_MM_YYYY,
  val timeFormat: TimeFormatOption = TimeFormatOption.H24,
  val weekStartDay: WeekStartDay = WeekStartDay.MONDAY,
  val timezoneId: String = java.util.TimeZone.getDefault().id,
  val notificationsEnabled: Boolean = true,
  val quietModeEnabled: Boolean = false,
  val quietUntilMillis: Long? = null,
  val quietHoursStart: Int = 22,
  val quietHoursEnd: Int = 8,
  val defaultReminderMinutesBefore: Int = 15,
  val notificationSound: NotificationSoundOption = NotificationSoundOption.DEFAULT,
  val showCompletedOnHome: Boolean = true,
  val showCalendarOverdueStrip: Boolean = true,
  val showStreakWidget: Boolean = true,
  val lastSelectedRoute: String = NavDestination.HOME.route,
  val sidebarExpanded: Boolean = true,
  val demoModeActive: Boolean = false,
  // TaskFlow AI preferences
  val aiEnabled: Boolean = true,
  val aiLanguageTag: String = "ru-RU",
  val aiVoiceName: String = "",
  val aiSpeechRate: Float = 1.0f,
  val aiVolume: Float = 1.0f,
  val aiAutoSpeak: Boolean = true,
  val aiShowTranscriptBeforeSend: Boolean = true,
  val aiPreviewSimpleCommands: Boolean = false,
  val aiConfirmDestructiveActions: Boolean = true,
  val geminiApiKey: String = "",
) {
  val effectivePrimaryHex: Long
    get() =
      if (colorPreset == ColorSchemePreset.CUSTOM) customPrimaryHex else colorPreset.primaryHex

  val effectiveSecondaryHex: Long
    get() =
      if (colorPreset == ColorSchemePreset.CUSTOM) customSecondaryHex else colorPreset.secondaryHex

  val effectiveTertiaryHex: Long
    get() = colorPreset.tertiaryHex
}
