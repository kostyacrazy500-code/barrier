package com.barrier.app.util

import com.barrier.app.i18n.AppStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatClock(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

fun formatClock(minuteOfDay: Int): String =
    String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

/** 25:14 or 1:05:09, rounded up to the next second. */
fun formatRemaining(ms: Long): String {
    val total = ((ms.coerceAtLeast(0) + 999) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

/** Elapsed session clock shown inside the round button: 00:00:01. */
fun formatElapsedClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

fun daysLabel(days: Set<Int>, s: AppStrings): String {
    if (days.size == 7) return s.allDays
    val weekday = setOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY,
        Calendar.THURSDAY, Calendar.FRIDAY
    )
    val weekend = setOf(Calendar.SATURDAY, Calendar.SUNDAY)
    if (days == weekday) return s.weekdays
    if (days == weekend) return s.weekend
    val order = listOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY,
        Calendar.SATURDAY,
        Calendar.SUNDAY
    )
    return order.mapIndexedNotNull { index, day ->
        if (day in days) s.weekdayShort.getOrNull(index) else null
    }.joinToString(", ")
}
