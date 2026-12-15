package com.barrier.app.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.barrier.app.data.BlockInfo
import com.barrier.app.data.BlockStore
import com.barrier.app.data.Presets
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.util.batteryPercent
import com.barrier.app.util.formatClock
import com.barrier.app.util.isCharging
import java.lang.ref.WeakReference

/**
 * Watches the foreground app. Blocks selected packages completely and
 * pushes the user out of YouTube Shorts while leaving normal videos alone.
 */
class BlockAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var overlay: BlockOverlay

    private var currentPkg: String? = null
    private var blockedPkg: String? = null
    private var launcherPkg: String? = null

    private var lastShortsCheck = 0L
    private var lastShortsTrigger = 0L
    private var lastPurgeAt = 0L

    /** Right after boot/connect we never show the menu over an old app. */
    private var startupGraceUntil = 0L

    private var shortsNotice: View? = null
    private var shortsNoticeHide: Runnable? = null
    private var lastNotifiedCount = -1

    private val wm by lazy {
        getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    private val audioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private var audioFocusRequest: AudioFocusRequest? = null

    private val focusListener = AudioManager.OnAudioFocusChangeListener { }

    private val labelCache = HashMap<String, String>()
    private val iconCache = HashMap<String, Drawable?>()

    private val ignoredPackages = setOf(
        "com.android.systemui",
        "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin"
    )

    private val periodic = object : Runnable {
        override fun run() {
            val battery = batteryPercent(this@BlockAccessibilityService)
            BlockStore.markServiceAlive(battery)
            BlockStore.noteBatteryState(battery, isCharging(this@BlockAccessibilityService))
            refreshNotification()

            if (!BlockStore.blockingEnabled.value) {
                if (::overlay.isInitialized && overlay.isShowing) hideBlock()
                hideShortsNotice()
                handler.postDelayed(this, 5_000)
                return
            }

            BlockStore.purgeExpired()
            val shown = blockedPkg
            if (shown != null && overlay.isShowing && !BlockEngine.isBlocked(shown)) {
                hideBlock()
            }
            // A schedule may start while the user is already inside an app:
            // window events will not fire, so re-check the foreground app too.
            val foreground = currentPkg
            if (foreground != null && foreground != packageName && foreground != launcherPkg) {
                val info = BlockEngine.blockInfo(foreground)
                if (info != null) {
                    if (SystemClock.elapsedRealtime() < startupGraceUntil) {
                        // Never resurrect the menu after the phone was powered off.
                        performGlobalAction(GLOBAL_ACTION_HOME)
                    } else if (blockedPkg != info.pkg || !overlay.isShowing) {
                        showBlock(info)
                    }
                } else if (overlay.isShowing && shown != null) {
                    hideBlock()
                }
            }
            handler.postDelayed(this, 5_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        BlockStore.init(this)
        if (!::overlay.isInitialized) overlay = BlockOverlay(this)
        launcherPkg = resolveLauncher()
        active = WeakReference(this)
        // New process after boot: give the launcher a moment, never restore
        // the blocking menu that was on screen when the phone was switched off.
        startupGraceUntil = SystemClock.elapsedRealtime() + 3_000
        val battery = batteryPercent(this)
        BlockStore.markServiceAlive(battery, force = true)
        BlockStore.noteBatteryState(battery, isCharging(this))
        lastNotifiedCount = -1
        refreshNotification()
        handler.removeCallbacks(periodic)
        handler.postDelayed(periodic, 2_000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        BlockStore.touchServiceAlive()

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handleForeground(pkg, event.className?.toString())
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (currentPkg == Presets.YOUTUBE) maybeCheckShorts()
            }
        }
    }

    private fun handleForeground(pkg: String, className: String?) {
        if (pkg in ignoredPackages || pkg.contains("inputmethod")) return

        if (pkg == packageName) {
            // The block overlay itself belongs to this package; only react to the real UI.
            if (className?.contains("MainActivity") == true) hideBlock()
            return
        }

        currentPkg = pkg

        if (pkg == launcherPkg) {
            // The menu stays on top for its 3 seconds even though HOME was sent.
            if (!(::overlay.isInitialized && overlay.isShowing)) hideShortsNotice()
            return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastPurgeAt > 1_000) {
            lastPurgeAt = now
            BlockStore.purgeExpired()
        }
        val info = BlockEngine.blockInfo(pkg)
        if (info != null) {
            if (SystemClock.elapsedRealtime() < startupGraceUntil) {
                // Silently leave a blocked app that auto-started after boot.
                performGlobalAction(GLOBAL_ACTION_HOME)
                return
            }
            showBlock(info)
            return
        }

        hideBlock()
        if (pkg == Presets.YOUTUBE) {
            maybeCheckShorts()
        } else {
            hideShortsNotice()
        }
    }

    private fun showBlock(info: BlockInfo) {
        if (blockedPkg == info.pkg && overlay.isShowing) return

        blockedPkg = info.pkg
        val label = labelFor(info.pkg)
        hideShortsNotice()

        // Leave the app immediately so it stops drawing and playing audio.
        // The overlay is drawn on top of the launcher right after that.
        performGlobalAction(GLOBAL_ACTION_HOME)
        silenceAudio()

        val title = "Доступ к «$label» закрыт"
        val subtitle: String
        val unlockLabel: String
        val confirmTitle: String
        val confirmMessage: String

        when (info.kind) {
            BlockInfo.Kind.MANUAL -> {
                val until = info.until
                subtitle = if (until == null) {
                    "Блокировка действует, пока вы её не отключите"
                } else {
                    "До ${formatClock(until)}"
                }
                unlockLabel = "Разблокировать"
                confirmTitle = "Снять блокировку?"
                confirmMessage =
                    "Доступ к «$label» снова откроется. Вы сможете заблокировать его снова в любой момент."
            }
            BlockInfo.Kind.SCHEDULE -> {
                val end = info.until?.let { formatClock(it) } ?: ""
                subtitle = "Расписание «${info.scheduleName ?: "Без названия"}» · до $end"
                unlockLabel = "Приостановить"
                confirmTitle = "Приостановить блокировку?"
                confirmMessage =
                    "Доступ к «$label» откроется до конца текущего окна расписания. В следующий раз расписание снова включится."
            }
        }

        overlay.show(
            title = title,
            subtitle = subtitle,
            until = info.until,
            unlockLabel = unlockLabel,
            confirmTitle = confirmTitle,
            confirmMessage = confirmMessage,
            icon = iconFor(info.pkg),
            onUnlock = { performUnlock(info) },
            onExit = {
                performGlobalAction(GLOBAL_ACTION_HOME)
                hideBlock()
            },
            onExpired = {
                releaseAudioFocus()
                BlockStore.purgeExpired()
                blockedPkg = null
            }
        )
    }

    private fun performUnlock(info: BlockInfo) {
        when (info.kind) {
            BlockInfo.Kind.MANUAL -> BlockStore.removeRule(info.pkg)
            BlockInfo.Kind.SCHEDULE -> {
                val until = info.until ?: (System.currentTimeMillis() + 60_000)
                info.scheduleId?.let { BlockStore.pauseSchedule(it, until) }
            }
        }
        hideBlock()
    }

    private fun hideBlock() {
        if (::overlay.isInitialized) overlay.hide()
        releaseAudioFocus()
        blockedPkg = null
    }

    /**
     * A blocked app must go silent at once. HOME pauses most players, and a
     * short exclusive audio focus request silences the rest (for example a
     * TikTok video that keeps playing in the background for a moment).
     */
    private fun silenceAudio() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            audioManager.requestAudioFocus(request)
            audioFocusRequest = request
        }
    }

    private fun releaseAudioFocus() {
        val request = audioFocusRequest ?: return
        audioFocusRequest = null
        runCatching { audioManager.abandonAudioFocusRequest(request) }
    }

    // ---------------------------------------------------------------- Shorts

    private fun maybeCheckShorts() {
        if (!BlockStore.blockingEnabled.value) return
        if (!BlockStore.shortsEnabled.value) return
        if (::overlay.isInitialized && overlay.isShowing) return

        val now = SystemClock.uptimeMillis()
        if (now - lastShortsCheck < 450) return
        lastShortsCheck = now

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != Presets.YOUTUBE) return

        if (isShorts(root)) {
            if (now - lastShortsTrigger < 2500) return
            lastShortsTrigger = now
            performGlobalAction(GLOBAL_ACTION_BACK)
            showShortsNotice()
        }
    }

    private fun isShorts(root: AccessibilityNodeInfo): Boolean {
        val aggressive = BlockStore.aggressiveShorts.value
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        val depths = ArrayDeque<Int>()
        queue.add(root)
        depths.add(0)
        var visited = 0

        while (queue.isNotEmpty() && visited < 600) {
            val node = queue.removeFirst()
            val depth = depths.removeFirst()
            visited++

            val id = node.viewIdResourceName?.substringAfterLast('/') ?: ""
            if (id.isNotEmpty()) {
                if (id in STRONG_SHORTS_IDS) return true
                if (aggressive && id.contains("reel") &&
                    (id.contains("player") || id.contains("watch") ||
                        id.contains("pager") || id.contains("recycler"))
                ) {
                    return true
                }
            }

            if (depth < 30) {
                for (i in 0 until node.childCount) {
                    val child = node.getChild(i) ?: continue
                    queue.add(child)
                    depths.add(depth + 1)
                }
            }
        }
        return false
    }

    private fun showShortsNotice() {
        hideShortsNotice()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(20), dp(13))
            background = GradientDrawable().apply {
                setColor(0xF2151D27.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0xFF2A3947.toInt())
            }
            elevation = dp(12).toFloat()
        }

        val accent = View(this).apply {
            setBackgroundColor(0xFFB6F36B.toInt())
        }
        card.addView(
            accent,
            LinearLayout.LayoutParams(dp(4), dp(38)).apply { rightMargin = dp(14) }
        )

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(TextView(this).apply {
            text = "Shorts заблокированы"
            setTextColor(0xFFF3F6F9.toInt())
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        column.addView(TextView(this).apply {
            text = "Длинные видео работают как обычно"
            setTextColor(0xFF93A1B0.toInt())
            textSize = 12f
            setPadding(0, dp(2), 0, 0)
        })
        card.addView(column)

        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(96)

        val added = runCatching { wm.addView(card, lp) }.isSuccess
        if (!added) return
        shortsNotice = card

        val hide = Runnable { hideShortsNotice() }
        shortsNoticeHide = hide
        handler.postDelayed(hide, 2400)
    }

    private fun hideShortsNotice() {
        shortsNoticeHide?.let { handler.removeCallbacks(it) }
        shortsNoticeHide = null
        shortsNotice?.let { runCatching { wm.removeView(it) } }
        shortsNotice = null
    }

    // --------------------------------------------------------------- helpers

    /** Keeps the ongoing notification in sync with the current block count. */
    private fun refreshNotification() {
        if (!BlockStore.blockingEnabled.value) {
            if (lastNotifiedCount != -1) {
                BarrierNotifications.cancelOngoing(this)
                lastNotifiedCount = -1
            }
            return
        }
        val count = BlockStore.activeBlockCount()
        if (count != lastNotifiedCount) {
            lastNotifiedCount = count
            BarrierNotifications.updateOngoing(this, count)
        }
    }

    private fun labelFor(pkg: String): String = labelCache.getOrPut(pkg) {
        runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }

    private fun iconFor(pkg: String): Drawable? = iconCache.getOrPut(pkg) {
        runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
    }

    private fun resolveLauncher(): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }.getOrNull()

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        active = null
        handler.removeCallbacksAndMessages(null)
        if (::overlay.isInitialized) overlay.hide()
        releaseAudioFocus()
        hideShortsNotice()
        BarrierNotifications.cancelOngoing(this)
        super.onDestroy()
    }

    companion object {
        /**
         * Weak reference used by the notification kill switch so the overlay
         * disappears immediately instead of waiting for the next tick.
         */
        @Volatile
        private var active: WeakReference<BlockAccessibilityService>? = null

        fun hideNow() {
            val service = active?.get() ?: return
            service.hideBlock()
            service.hideShortsNotice()
        }

        private val STRONG_SHORTS_IDS = setOf(
            "reel_watch_fragment_root",
            "reel_recycler",
            "reel_player_page_container",
            "reel_player_view",
            "reel_watch_player",
            "shorts_player",
            "reel_scrubber",
            "reel_action_bar",
            "reel_metapanel",
            "reel_time_bar",
            "reel_player_controls",
            "reel_watch_metapanel"
        )
    }
}
