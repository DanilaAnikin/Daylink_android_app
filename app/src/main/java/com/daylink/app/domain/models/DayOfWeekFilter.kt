package com.daylink.app.domain.models

import java.util.Calendar

/**
 * Day of week for filter scheduling.
 */
enum class DayOfWeekFilter {
    MONDAY,
    TUESDAY,
    WEDNESDAY,
    THURSDAY,
    FRIDAY,
    SATURDAY,
    SUNDAY;

    fun toDbString(): String = name.lowercase()

    companion object {
        fun fromDbString(value: String): DayOfWeekFilter {
            return values().first { it.name.equals(value, ignoreCase = true) }
        }

        fun fromCalendar(calendarDayOfWeek: Int): DayOfWeekFilter {
            return when (calendarDayOfWeek) {
                Calendar.MONDAY -> MONDAY
                Calendar.TUESDAY -> TUESDAY
                Calendar.WEDNESDAY -> WEDNESDAY
                Calendar.THURSDAY -> THURSDAY
                Calendar.FRIDAY -> FRIDAY
                Calendar.SATURDAY -> SATURDAY
                Calendar.SUNDAY -> SUNDAY
                else -> throw IllegalArgumentException("Invalid day of week: $calendarDayOfWeek")
            }
        }

        fun fromJavaTimeDayOfWeek(dayOfWeek: java.time.DayOfWeek): DayOfWeekFilter {
            return when (dayOfWeek) {
                java.time.DayOfWeek.MONDAY -> MONDAY
                java.time.DayOfWeek.TUESDAY -> TUESDAY
                java.time.DayOfWeek.WEDNESDAY -> WEDNESDAY
                java.time.DayOfWeek.THURSDAY -> THURSDAY
                java.time.DayOfWeek.FRIDAY -> FRIDAY
                java.time.DayOfWeek.SATURDAY -> SATURDAY
                java.time.DayOfWeek.SUNDAY -> SUNDAY
            }
        }
    }
}
