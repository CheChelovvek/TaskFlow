package com.example.util

import com.example.model.DateFormatOption
import com.example.model.RecurrenceType
import com.example.model.TimeFormatOption
import com.example.model.WeekStartDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateTimeUtils {
  private val ruLocale = Locale("ru", "RU")
  private const val MILLIS_PER_DAY = 86_400_000L

  fun currentEpochDay(timezoneId: String = TimeZone.getDefault().id): Long {
    val cal = Calendar.getInstance(TimeZone.getTimeZone(timezoneId))
    return calendarToEpochDay(cal)
  }

  fun millisToEpochDay(millis: Long, timezoneId: String = TimeZone.getDefault().id): Long {
    val cal = Calendar.getInstance(TimeZone.getTimeZone(timezoneId)).apply { timeInMillis = millis }
    return calendarToEpochDay(cal)
  }

  fun calendarToEpochDay(cal: Calendar): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      clear()
      set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return utc.timeInMillis / MILLIS_PER_DAY
  }

  fun epochDayToCalendar(
    epochDay: Long,
    timezoneId: String = TimeZone.getDefault().id,
  ): Calendar {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = epochDay * MILLIS_PER_DAY
    }
    return Calendar.getInstance(TimeZone.getTimeZone(timezoneId)).apply {
      clear()
      set(
        utc.get(Calendar.YEAR),
        utc.get(Calendar.MONTH),
        utc.get(Calendar.DAY_OF_MONTH),
        0,
        0,
        0,
      )
      set(Calendar.MILLISECOND, 0)
    }
  }

  fun combineEpochDayAndMinutes(
    epochDay: Long,
    timeMinutes: Int?,
    timezoneId: String = TimeZone.getDefault().id,
  ): Long {
    val cal = epochDayToCalendar(epochDay, timezoneId)
    val mins = timeMinutes ?: (9 * 60)
    cal.set(Calendar.HOUR_OF_DAY, mins / 60)
    cal.set(Calendar.MINUTE, mins % 60)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  fun formatEpochDay(
    epochDay: Long,
    formatOption: DateFormatOption,
    timezoneId: String = TimeZone.getDefault().id,
    relativeLabels: Boolean = true,
  ): String {
    val today = currentEpochDay(timezoneId)
    if (relativeLabels) {
      when (epochDay) {
        today -> return "Сегодня"
        today + 1 -> return "Завтра"
        today - 1 -> return "Вчера"
      }
    }
    val cal = epochDayToCalendar(epochDay, timezoneId)
    val sdf = SimpleDateFormat(formatOption.pattern, ruLocale).apply {
      timeZone = TimeZone.getTimeZone(timezoneId)
    }
    return sdf.format(cal.time)
  }

  fun formatTimeMinutes(minutes: Int, timeFormat: TimeFormatOption): String {
    val h = (minutes / 60).coerceIn(0, 23)
    val m = (minutes % 60).coerceIn(0, 59)
    return if (timeFormat.is24Hour) {
      String.format(Locale.US, "%02d:%02d", h, m)
    } else {
      val period = if (h < 12) "AM" else "PM"
      val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
      }
      String.format(Locale.US, "%d:%02d %s", h12, m, period)
    }
  }

  fun formatTimestamp(
    millis: Long,
    dateFormat: DateFormatOption,
    timeFormat: TimeFormatOption,
    timezoneId: String = TimeZone.getDefault().id,
  ): String {
    val pattern = if (timeFormat.is24Hour) "${dateFormat.pattern} HH:mm" else "${dateFormat.pattern} h:mm a"
    val sdf = SimpleDateFormat(pattern, ruLocale).apply {
      timeZone = TimeZone.getTimeZone(timezoneId)
    }
    return sdf.format(Date(millis))
  }

  fun greetingForCurrentHour(timezoneId: String = TimeZone.getDefault().id): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone(timezoneId))
    return when (cal.get(Calendar.HOUR_OF_DAY)) {
      in 5..11 -> "Доброе утро"
      in 12..16 -> "Добрый день"
      in 17..22 -> "Добрый вечер"
      else -> "Доброй ночи"
    }
  }

  fun currentFullDateLabel(timezoneId: String = TimeZone.getDefault().id): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone(timezoneId))
    val sdf = SimpleDateFormat("EEEE, d MMMM", ruLocale).apply {
      timeZone = TimeZone.getTimeZone(timezoneId)
    }
    val raw = sdf.format(cal.time)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(ruLocale) else it.toString() }
  }

  fun monthYearTitle(year: Int, monthZeroBased: Int): String {
    val months = listOf(
      "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
      "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    return "${months[monthZeroBased.coerceIn(0, 11)]} $year"
  }

  fun weekdayHeaders(weekStartDay: WeekStartDay): List<String> =
    if (weekStartDay == WeekStartDay.MONDAY) {
      listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    } else {
      listOf("Вс", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")
    }

  fun startOfWeekEpochDay(
    epochDay: Long,
    weekStartDay: WeekStartDay,
    timezoneId: String = TimeZone.getDefault().id,
  ): Long {
    val cal = epochDayToCalendar(epochDay, timezoneId)
    val firstDayConst =
      if (weekStartDay == WeekStartDay.MONDAY) Calendar.MONDAY else Calendar.SUNDAY
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    val diff = (dow - firstDayConst + 7) % 7
    cal.add(Calendar.DAY_OF_MONTH, -diff)
    return calendarToEpochDay(cal)
  }

  fun nextRecurrenceEpochDay(
    currentEpochDay: Long,
    recurrenceType: RecurrenceType,
    intervalDays: Int,
    timezoneId: String = TimeZone.getDefault().id,
  ): Long {
    val cal = epochDayToCalendar(currentEpochDay, timezoneId)
    when (recurrenceType) {
      RecurrenceType.DAILY -> cal.add(Calendar.DAY_OF_MONTH, 1)
      RecurrenceType.WEEKLY -> cal.add(Calendar.DAY_OF_MONTH, 7)
      RecurrenceType.MONTHLY -> cal.add(Calendar.MONTH, 1)
      RecurrenceType.YEARLY -> cal.add(Calendar.YEAR, 1)
      RecurrenceType.CUSTOM -> cal.add(Calendar.DAY_OF_MONTH, intervalDays.coerceAtLeast(1))
      RecurrenceType.NONE -> Unit
    }
    return calendarToEpochDay(cal)
  }

  fun monthGridEpochDays(
    year: Int,
    monthZeroBased: Int,
    weekStartDay: WeekStartDay,
    timezoneId: String = TimeZone.getDefault().id,
  ): List<Pair<Long, Boolean>> {
    val cal = Calendar.getInstance(TimeZone.getTimeZone(timezoneId)).apply {
      clear()
      set(year, monthZeroBased, 1, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val firstDayConst =
      if (weekStartDay == WeekStartDay.MONDAY) Calendar.MONDAY else Calendar.SUNDAY
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    val leading = (dow - firstDayConst + 7) % 7
    cal.add(Calendar.DAY_OF_MONTH, -leading)

    val result = mutableListOf<Pair<Long, Boolean>>()
    repeat(42) {
      val inMonth = cal.get(Calendar.MONTH) == monthZeroBased && cal.get(Calendar.YEAR) == year
      result.add(calendarToEpochDay(cal) to inMonth)
      cal.add(Calendar.DAY_OF_MONTH, 1)
    }
    return result
  }

  fun shortDayLabel(epochDay: Long, timezoneId: String = TimeZone.getDefault().id): String {
    val cal = epochDayToCalendar(epochDay, timezoneId)
    val sdf = SimpleDateFormat("d MMM", ruLocale).apply {
      timeZone = TimeZone.getTimeZone(timezoneId)
    }
    return sdf.format(cal.time)
  }

  fun dayOfMonthNumber(epochDay: Long, timezoneId: String = TimeZone.getDefault().id): Int {
    val cal = epochDayToCalendar(epochDay, timezoneId)
    return cal.get(Calendar.DAY_OF_MONTH)
  }

  fun epochDayToIsoDate(epochDay: Long): String {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = epochDay * MILLIS_PER_DAY
    }
    return String.format(
      Locale.US,
      "%04d-%02d-%02d",
      utc.get(Calendar.YEAR),
      utc.get(Calendar.MONTH) + 1,
      utc.get(Calendar.DAY_OF_MONTH),
    )
  }

  fun parseIsoDateToEpochDay(isoDate: String): Long? {
    val match = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").matchEntire(isoDate.trim()) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    val day = match.groupValues[3].toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31) return null
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
      isLenient = false
      clear()
      set(year, month - 1, day, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return runCatching {
      cal.timeInMillis // triggers strict date validation (e.g. rejects Feb 30)
      cal.timeInMillis / MILLIS_PER_DAY
    }.getOrNull()
  }

  fun parseTimeHhMmToMinutes(timeStr: String): Int? {
    val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(timeStr.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
  }

  fun buildAiCalendarContext(timezoneId: String = TimeZone.getDefault().id): String {
    val tz = TimeZone.getTimeZone(timezoneId)
    val nowCal = Calendar.getInstance(tz)
    val todayEpoch = calendarToEpochDay(nowCal)
    val weekdayFmt = SimpleDateFormat("EEEE", ruLocale).apply { timeZone = tz }
    val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }

    val sb = StringBuilder()
    sb.appendLine("Текущая дата: ${epochDayToIsoDate(todayEpoch)} (${weekdayFmt.format(nowCal.time)})")
    sb.appendLine("Текущее время: ${timeFmt.format(nowCal.time)} (часовой пояс: $timezoneId)")
    sb.appendLine("Справочник ближайших дней:")
    for (offset in 0..13) {
      val dayEpoch = todayEpoch + offset
      val dayCal = epochDayToCalendar(dayEpoch, timezoneId)
      val prefix =
        when (offset) {
          0 -> "сегодня"
          1 -> "завтра"
          2 -> "послезавтра"
          else -> "+$offset дн."
        }
      sb.appendLine("  ${epochDayToIsoDate(dayEpoch)} = ${weekdayFmt.format(dayCal.time)} ($prefix)")
    }
    return sb.toString().trim()
  }
}
