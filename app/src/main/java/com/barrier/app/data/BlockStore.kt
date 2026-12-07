package com.barrier.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for block rules. Lives in the app process, so the UI and
 * the accessibility service always see the same state.
 */
object BlockStore {
    private const val PREFS = "barrier_store_v1"
    private const val KEY_RULES = "rules"
    private const val KEY_SCHEDULES = "schedules"
    private const val KEY_SHORTS = "shorts_enabled"
    private const val KEY_AGGRESSIVE = "aggressive_shorts"
    private const val KEY_PAUSED = "paused_schedules"

    private lateinit var prefs: SharedPreferences
    private var loaded = false

    val rules = MutableStateFlow<List<AppRule>>(emptyList())
    val schedules = MutableStateFlow<List<Schedule>>(emptyList())
    val shortsEnabled = MutableStateFlow(true)
    val aggressiveShorts = MutableStateFlow(false)
    private val paused = MutableStateFlow<Map<String, Long>>(emptyMap())

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        rules.value = parseRules(prefs.getString(KEY_RULES, null))
        schedules.value = parseSchedules(prefs.getString(KEY_SCHEDULES, null))
        shortsEnabled.value = prefs.getBoolean(KEY_SHORTS, true)
        aggressiveShorts.value = prefs.getBoolean(KEY_AGGRESSIVE, false)
        paused.value = parsePaused(prefs.getString(KEY_PAUSED, null))
        loaded = true
    }

    @Synchronized
    fun setRule(pkg: String, until: Long?) {
        val now = System.currentTimeMillis()
        rules.value = rules.value.filterNot { it.pkg == pkg } + AppRule(pkg, until, now)
        saveRules()
    }

    @Synchronized
    fun removeRule(pkg: String) {
        val next = rules.value.filterNot { it.pkg == pkg }
        if (next.size != rules.value.size) {
            rules.value = next
            saveRules()
        }
    }

    @Synchronized
    fun addOrUpdateSchedule(schedule: Schedule) {
        val list = schedules.value.toMutableList()
        val index = list.indexOfFirst { it.id == schedule.id }
        if (index >= 0) list[index] = schedule else list.add(schedule)
        schedules.value = list
        saveSchedules()
    }

    @Synchronized
    fun deleteSchedule(id: String) {
        schedules.value = schedules.value.filterNot { it.id == id }
        paused.value = paused.value - id
        saveSchedules()
        savePaused()
    }

    @Synchronized
    fun setScheduleEnabled(id: String, enabled: Boolean) {
        schedules.value = schedules.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        saveSchedules()
    }

    @Synchronized
    fun setShortsEnabled(enabled: Boolean) {
        shortsEnabled.value = enabled
        prefs.edit().putBoolean(KEY_SHORTS, enabled).apply()
    }

    @Synchronized
    fun setAggressiveShorts(enabled: Boolean) {
        aggressiveShorts.value = enabled
        prefs.edit().putBoolean(KEY_AGGRESSIVE, enabled).apply()
    }

    @Synchronized
    fun pauseSchedule(id: String, until: Long) {
        paused.value = paused.value + (id to until)
        savePaused()
    }

    fun isSchedulePaused(id: String, now: Long = System.currentTimeMillis()): Boolean =
        (paused.value[id] ?: 0L) > now

    /** Drops expired manual rules and pauses. */
    @Synchronized
    fun purgeExpired(now: Long = System.currentTimeMillis()) {
        val activeRules = rules.value.filter { it.isActive(now) }
        if (activeRules.size != rules.value.size) {
            rules.value = activeRules
            saveRules()
        }
        val activePauses = paused.value.filterValues { it > now }
        if (activePauses.size != paused.value.size) {
            paused.value = activePauses
            savePaused()
        }
    }

    private fun saveRules() {
        val arr = JSONArray()
        rules.value.forEach { rule ->
            arr.put(JSONObject().apply {
                put("pkg", rule.pkg)
                if (rule.until == null) put("until", JSONObject.NULL) else put("until", rule.until)
                put("createdAt", rule.createdAt)
            })
        }
        prefs.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    private fun saveSchedules() {
        val arr = JSONArray()
        schedules.value.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SCHEDULES, arr.toString()).apply()
    }

    private fun savePaused() {
        val obj = JSONObject()
        paused.value.forEach { (id, until) -> obj.put(id, until) }
        prefs.edit().putString(KEY_PAUSED, obj.toString()).apply()
    }

    private fun parseRules(raw: String?): List<AppRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val until = if (o.isNull("until")) null else o.optLong("until")
                AppRule(pkg, until, o.optLong("createdAt"))
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSchedules(raw: String?): List<Schedule> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { Schedule.fromJson(it) }
            }
        }.getOrDefault(emptyList())
    }

    private fun parsePaused(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            obj.keys().asSequence().associateWith { obj.optLong(it) }
        }.getOrDefault(emptyMap())
    }
}
