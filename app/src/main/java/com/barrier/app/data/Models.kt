package com.barrier.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** A manual block. [until] == null means "until I turn it off". */
data class AppRule(
    val pkg: String,
    val until: Long?,
    val createdAt: Long
) {
    fun isActive(now: Long = System.currentTimeMillis()): Boolean =
        until == null || now < until
}

/** A recurring blocking window, for example Mon-Fri 09:00-18:00. */
data class Schedule(
    val id: String,
    val name: String,
    val days: Set<Int>,          // Calendar.MONDAY .. Calendar.SUNDAY
    val startMinute: Int,        // minutes from midnight
    val endMinute: Int,
    val packages: Set<String>,
    val enabled: Boolean = true
) {
    fun isActiveAt(now: Long): Boolean {
        if (!enabled || days.isEmpty() || packages.isEmpty()) return false
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val day = cal.get(Calendar.DAY_OF_WEEK)
        val minute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMinute <= endMinute) {
            day in days && minute >= startMinute && minute < endMinute
        } else {
            (day in days && minute >= startMinute) ||
                (previousDay(day) in days && minute < endMinute)
        }
    }

    /** Timestamp when the currently active window ends. */
    fun windowEnd(now: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val end = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, endMinute / 60)
            set(Calendar.MINUTE, endMinute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (startMinute <= endMinute) {
            if (end.timeInMillis <= now) end.add(Calendar.DAY_OF_YEAR, 1)
        } else if (nowMinute >= startMinute) {
            end.add(Calendar.DAY_OF_YEAR, 1)
        }
        return end.timeInMillis
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("days", JSONArray(days.toList()))
        put("start", startMinute)
        put("end", endMinute)
        put("packages", JSONArray(packages.toList()))
        put("enabled", enabled)
    }

    companion object {
        private fun previousDay(day: Int) =
            if (day == Calendar.SUNDAY) Calendar.SATURDAY else day - 1

        fun fromJson(o: JSONObject): Schedule? {
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
            val daysJson = o.optJSONArray("days") ?: JSONArray()
            val days = (0 until daysJson.length()).map { daysJson.optInt(it) }.toSet()
            val pkgJson = o.optJSONArray("packages") ?: JSONArray()
            val pkgs = (0 until pkgJson.length())
                .mapNotNull { pkgJson.optString(it).takeIf { p -> p.isNotBlank() } }
                .toSet()
            return Schedule(
                id = id,
                name = o.optString("name", "Расписание"),
                days = days,
                startMinute = o.optInt("start", 9 * 60),
                endMinute = o.optInt("end", 18 * 60),
                packages = pkgs,
                enabled = o.optBoolean("enabled", true)
            )
        }
    }
}

/**
 * An app added through "Другое приложение". It is stored forever so the user
 * never has to add the same app to the list again.
 */
data class CustomTarget(
    val pkg: String,
    val name: String,
    val addedAt: Long
)

/** What exactly is blocking an app right now. */
data class BlockInfo(
    val pkg: String,
    val kind: Kind,
    val until: Long?,
    val scheduleId: String? = null,
    val scheduleName: String? = null
) {
    enum class Kind { MANUAL, SCHEDULE }
}
