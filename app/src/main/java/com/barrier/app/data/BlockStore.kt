package com.barrier.app.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.barrier.app.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Single source of truth for block rules. Lives in the app process, so the UI and
 * the accessibility service always see the same state.
 */
object BlockStore {
    private const val PREFS = "barrier_store_v1"
    private const val KEY_RULES = "rules"
    private const val KEY_CUSTOM = "custom_targets"
    private const val KEY_SCHEDULES = "schedules"
    private const val KEY_SHORTS = "shorts_enabled"
    private const val KEY_AGGRESSIVE = "aggressive_shorts"
    private const val KEY_PAUSED = "paused_schedules"
    private const val KEY_ENABLED = "blocking_enabled"
    private const val KEY_STARTED = "protection_started_at"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_BATTERY_PROMPT_DONE = "battery_prompt_done"
    private const val KEY_NOTIF_ASKED = "notifications_asked"
    private const val KEY_LAST_ALIVE = "service_last_alive"
    private const val KEY_LAST_BATTERY = "service_last_battery"
    private const val KEY_LOW_BATTERY = "battery_low_risk"
    private const val KEY_GUARD_BOOT = "boot_guard_boot_count"

    /** A heartbeat older than this means the accessibility service is not running. */
    private const val SERVICE_ALIVE_WINDOW_MS = 90_000L

    /** At or below this level, unplugged, the phone may die from an empty battery. */
    private const val DRAINED_BATTERY_PERCENT = 5

    /** Once the phone is above this level it is no longer considered drained. */
    private const val BATTERY_RECOVERED_PERCENT = 15

    /** Heartbeat writes are throttled so accessibility events stay cheap. */
    private const val ALIVE_WRITE_INTERVAL_MS = 10_000L
    private const val TOUCH_WRITE_INTERVAL_MS = 20_000L

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private var loaded = false
    private var lastAliveWrite = 0L
    private var lastTouchWrite = 0L

    val rules = MutableStateFlow<List<AppRule>>(emptyList())
    val customTargets = MutableStateFlow<List<CustomTarget>>(emptyList())
    val schedules = MutableStateFlow<List<Schedule>>(emptyList())
    val shortsEnabled = MutableStateFlow(true)
    val aggressiveShorts = MutableStateFlow(false)

    /** Master switch: when false nothing is blocked until the user turns it back on. */
    val blockingEnabled = MutableStateFlow(true)

    /** When the current protection session started (wall clock), 0 when not active. */
    val protectionStartedAt = MutableStateFlow(0L)

    /** Selected UI language, persisted by language code. */
    val language = MutableStateFlow(AppLanguage.RU)

    private val paused = MutableStateFlow<Map<String, Long>>(emptyMap())

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        rules.value = parseRules(prefs.getString(KEY_RULES, null))
        customTargets.value = parseCustomTargets(prefs.getString(KEY_CUSTOM, null))
        schedules.value = parseSchedules(prefs.getString(KEY_SCHEDULES, null))
        shortsEnabled.value = prefs.getBoolean(KEY_SHORTS, true)
        aggressiveShorts.value = prefs.getBoolean(KEY_AGGRESSIVE, false)
        // Fresh installs start with protection off: the round button turns
        // everything on in one tap. Existing users keep their enabled state.
        blockingEnabled.value = prefs.getBoolean(KEY_ENABLED, false)
        language.value = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null))
            ?: AppLanguage.detect(Locale.getDefault())
        paused.value = parsePaused(prefs.getString(KEY_PAUSED, null))
        protectionStartedAt.value = prefs.getLong(KEY_STARTED, 0L)
        loaded = true
        if (blockingEnabled.value && protectionStartedAt.value <= 0L) {
            // Upgrade from a build without the timer: start from the oldest
            // active rule, or from now for a schedule-only setup.
            val now = System.currentTimeMillis()
            val oldest = rules.value
                .filter { it.isActive(now) }
                .minOfOrNull { it.createdAt }
                ?.takeIf { it > 0L }
            protectionStartedAt.value = oldest ?: now
            prefs.edit().putLong(KEY_STARTED, protectionStartedAt.value).apply()
        }
        normalizeProtectionClock()
    }

    @Synchronized
    fun setRule(pkg: String, until: Long?) {
        val now = System.currentTimeMillis()
        rules.value = rules.value.filterNot { it.pkg == pkg } + AppRule(pkg, until, now)
        saveRules()
        normalizeProtectionClock(now)
    }

    @Synchronized
    fun removeRule(pkg: String) {
        val next = rules.value.filterNot { it.pkg == pkg }
        if (next.size != rules.value.size) {
            rules.value = next
            saveRules()
            normalizeProtectionClock()
        }
    }

    /**
     * Permanently blocks every package in [packages] ("Пока я не отключу").
     * Existing rules keep their creation time so progress bars stay stable.
     */
    @Synchronized
    fun blockAll(packages: Collection<String>) {
        if (packages.isEmpty()) return
        val now = System.currentTimeMillis()
        val byPkg = LinkedHashMap<String, AppRule>()
        rules.value.forEach { byPkg[it.pkg] = it }
        packages.forEach { pkg ->
            val old = byPkg[pkg]
            byPkg[pkg] = AppRule(pkg, null, old?.createdAt ?: now)
        }
        rules.value = byPkg.values.toList()
        saveRules()
        normalizeProtectionClock(now)
    }

    /**
     * One tap on the round button: protection on and every package in the list
     * blocked until the user turns it off. The timer starts now.
     */
    @Synchronized
    fun enableAll(packages: Collection<String>) {
        val now = System.currentTimeMillis()
        blockingEnabled.value = true
        if (protectionStartedAt.value <= 0L) protectionStartedAt.value = now
        if (packages.isNotEmpty()) {
            val byPkg = LinkedHashMap<String, AppRule>()
            rules.value.forEach { byPkg[it.pkg] = it }
            packages.forEach { pkg ->
                val old = byPkg[pkg]
                byPkg[pkg] = AppRule(pkg, null, old?.createdAt ?: now)
            }
            rules.value = byPkg.values.toList()
            saveRules()
        }
        prefs.edit()
            .putBoolean(KEY_ENABLED, true)
            .putLong(KEY_STARTED, protectionStartedAt.value)
            .apply()
        normalizeProtectionClock(now)
    }

    /** True when the round button is "on": protection is enabled and has something to enforce. */
    @Synchronized
    fun isProtectionOn(now: Long = System.currentTimeMillis()): Boolean =
        blockingEnabled.value && (
            rules.value.any { it.isActive(now) } ||
                schedules.value.any { it.enabled }
            )

    /** Remembers an app picked via "Другое приложение" forever. */
    @Synchronized
    fun addCustomTarget(pkg: String, name: String) {
        if (pkg.isBlank()) return
        val current = customTargets.value
        val existing = current.firstOrNull { it.pkg == pkg }
        if (existing != null) {
            val clean = name.trim()
            if (clean.isNotEmpty() && clean != existing.name) {
                customTargets.value = current.map { if (it.pkg == pkg) it.copy(name = clean) else it }
                saveCustomTargets()
            }
            return
        }
        val label = name.trim().ifEmpty { pkg.substringAfterLast('.') }
        customTargets.value = current + CustomTarget(pkg, label, System.currentTimeMillis())
        saveCustomTargets()
    }

    @Synchronized
    fun addOrUpdateSchedule(schedule: Schedule) {
        val list = schedules.value.toMutableList()
        val index = list.indexOfFirst { it.id == schedule.id }
        if (index >= 0) list[index] = schedule else list.add(schedule)
        schedules.value = list
        saveSchedules()
        if (schedule.enabled) ensureBlockingEnabled()
        normalizeProtectionClock()
    }

    @Synchronized
    fun deleteSchedule(id: String) {
        schedules.value = schedules.value.filterNot { it.id == id }
        paused.value = paused.value - id
        saveSchedules()
        savePaused()
        normalizeProtectionClock()
    }

    @Synchronized
    fun setScheduleEnabled(id: String, enabled: Boolean) {
        schedules.value = schedules.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        saveSchedules()
        if (enabled) ensureBlockingEnabled()
        normalizeProtectionClock()
    }

    /** A schedule or a manual rule implies protection is enabled. */
    private fun ensureBlockingEnabled() {
        if (!blockingEnabled.value) {
            blockingEnabled.value = true
            prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        }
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
    fun setLanguage(language: AppLanguage) {
        this.language.value = language
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    // ------------------------------------------------------------ one-time setup

    fun batteryPromptDone(): Boolean =
        if (loaded) prefs.getBoolean(KEY_BATTERY_PROMPT_DONE, false) else true

    @Synchronized
    fun markBatteryPromptDone() {
        if (loaded) prefs.edit().putBoolean(KEY_BATTERY_PROMPT_DONE, true).apply()
    }

    fun notificationsAsked(): Boolean =
        if (loaded) prefs.getBoolean(KEY_NOTIF_ASKED, false) else true

    @Synchronized
    fun markNotificationsAsked() {
        if (loaded) prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply()
    }

    // ------------------------------------------------------------ master switch

    @Synchronized
    fun setBlockingEnabled(enabled: Boolean) {
        blockingEnabled.value = enabled
        if (enabled) {
            if (protectionStartedAt.value <= 0L) {
                protectionStartedAt.value = System.currentTimeMillis()
            }
        } else {
            protectionStartedAt.value = 0L
        }
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putLong(KEY_STARTED, protectionStartedAt.value)
            .apply()
        normalizeProtectionClock()
    }

    /**
     * One-tap kill switch: drops every rule, schedule and pause, turns the
     * master switch off and resets the elapsed timer. Custom apps stay in the
     * list forever.
     */
    @Synchronized
    fun disableAllBlocking() {
        rules.value = emptyList()
        schedules.value = emptyList()
        paused.value = emptyMap()
        blockingEnabled.value = false
        protectionStartedAt.value = 0L
        prefs.edit()
            .putString(KEY_RULES, "[]")
            .putString(KEY_SCHEDULES, "[]")
            .putString(KEY_PAUSED, "{}")
            .putBoolean(KEY_ENABLED, false)
            .putLong(KEY_STARTED, 0L)
            .putBoolean(KEY_LOW_BATTERY, false)
            .apply()
    }

    /** Keeps the timer consistent after any rule/schedule change. */
    private fun normalizeProtectionClock(now: Long = System.currentTimeMillis()) {
        if (!loaded) return
        val active = isProtectionOn(now)
        val start = protectionStartedAt.value
        if (active) {
            if (start <= 0L) {
                protectionStartedAt.value = now
                prefs.edit().putLong(KEY_STARTED, now).apply()
            }
        } else if (start != 0L) {
            protectionStartedAt.value = 0L
            prefs.edit().putLong(KEY_STARTED, 0L).apply()
        }
    }

    /** How many apps are blocked right now, counting manual rules and schedules. */
    fun activeBlockCount(now: Long = System.currentTimeMillis()): Int {
        if (!blockingEnabled.value) return 0
        val manual = rules.value.filter { it.isActive(now) }.map { it.pkg }
        val scheduled = schedules.value
            .filter { it.isActiveAt(now) && !isSchedulePaused(it.id, now) }
            .flatMap { it.packages }
        return (manual + scheduled).toSet().size
    }

    // -------------------------------------------------------------- heartbeat

    /** Called by the accessibility service while it runs; throttled internally. */
    @Synchronized
    fun markServiceAlive(batteryPercent: Int, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastAliveWrite < ALIVE_WRITE_INTERVAL_MS) return
        lastAliveWrite = now
        lastTouchWrite = now
        prefs.edit()
            .putLong(KEY_LAST_ALIVE, now)
            .putInt(KEY_LAST_BATTERY, batteryPercent)
            .apply()
    }

    /** Cheap heartbeat for accessibility events; keeps the last battery reading. */
    @Synchronized
    fun touchServiceAlive() {
        val now = System.currentTimeMillis()
        if (now - lastTouchWrite < TOUCH_WRITE_INTERVAL_MS) return
        lastTouchWrite = now
        prefs.edit().putLong(KEY_LAST_ALIVE, now).apply()
    }

    fun lastAliveAt(): Long = if (loaded) prefs.getLong(KEY_LAST_ALIVE, 0L) else 0L

    fun lastBatteryPercent(): Int = if (loaded) prefs.getInt(KEY_LAST_BATTERY, -1) else -1

    /**
     * Records the battery state while the service runs. If the phone gets to
     * 5% or less while unplugged, [batteryLowRisk] stays true until either the
     * boot guard consumed it or the phone charged back up, so a real full
     * discharge can be told apart from a normal power-off.
     */
    @Synchronized
    fun noteBatteryState(percent: Int, charging: Boolean) {
        val riskNow = !charging && percent in 0..DRAINED_BATTERY_PERCENT
        val current = prefs.getBoolean(KEY_LOW_BATTERY, false)
        if (riskNow && !current) {
            prefs.edit().putBoolean(KEY_LOW_BATTERY, true).apply()
            return
        }
        if (!riskNow && current && batteryGuardHandledThisBoot() &&
            (charging || percent >= BATTERY_RECOVERED_PERCENT)
        ) {
            prefs.edit().putBoolean(KEY_LOW_BATTERY, false).apply()
        }
    }

    fun batteryLowRisk(): Boolean =
        if (loaded) prefs.getBoolean(KEY_LOW_BATTERY, false) else false

    /** Called after the boot guard has inspected the drained flag. */
    @Synchronized
    fun markBootGuardHandled() {
        if (!loaded) return
        val boot = currentBootCount()
        if (boot >= 0) prefs.edit().putInt(KEY_GUARD_BOOT, boot).apply()
    }

    private fun batteryGuardHandledThisBoot(): Boolean {
        val boot = currentBootCount()
        return boot >= 0 && prefs.getInt(KEY_GUARD_BOOT, -1) == boot
    }

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(
            appContext.contentResolver,
            Settings.Global.BOOT_COUNT,
            -1
        )
    }.getOrDefault(-1)

    /** True only while the accessibility service is actually running. */
    fun isServiceAlive(now: Long = System.currentTimeMillis()): Boolean {
        val last = lastAliveAt()
        return last > 0 && now - last < SERVICE_ALIVE_WINDOW_MS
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
        normalizeProtectionClock(now)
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

    private fun saveCustomTargets() {
        val arr = JSONArray()
        customTargets.value.forEach { target ->
            arr.put(JSONObject().apply {
                put("pkg", target.pkg)
                put("name", target.name)
                put("addedAt", target.addedAt)
            })
        }
        prefs.edit().putString(KEY_CUSTOM, arr.toString()).apply()
    }

    private fun parseCustomTargets(raw: String?): List<CustomTarget> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pkg = o.optString("pkg").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = o.optString("name").takeIf { it.isNotBlank() }
                    ?: pkg.substringAfterLast('.')
                CustomTarget(pkg, name, o.optLong("addedAt"))
            }
        }.getOrDefault(emptyList())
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
