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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.barrier.app.data.BlockInfo
import com.barrier.app.data.BlockStore
import com.barrier.app.data.Presets
import com.barrier.app.i18n.Strings
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.util.batteryPercent
import com.barrier.app.util.formatClock
import com.barrier.app.util.isCharging
import java.lang.ref.WeakReference

/**
 * Watches the foreground app. Blocks selected packages completely and
 * pushes the user out of YouTube Shorts while leaving normal videos alone.
 *
 * The blocking card goes away by itself after three seconds and a per-package
 * dismissal flag guarantees that the periodic checks never bring it back on
 * their own. Only a fresh foreground entry (the user opens the app again)
 * re-arms the card.
 */
class BlockAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var overlay: BlockOverlay

    /** Last package reported by window events. */
    private var currentPkg: String? = null
    /** Package of the last real foreground window, used to detect fresh entries. */
    private var lastForeground: String? = null
    /** Package whose block card is currently expected on screen. */
    private var blockedPkg: String? = null
    private var launcherPkg: String? = null

    /** Packages whose card was auto-hidden/dismissed; never re-show by themselves. */
    private val dismissed = HashSet<String>()
    private val dismissedAt = HashMap<String, Long>()
    private var lastSilentExit = 0L

    private var lastShortsCheck = 0L
    private var lastShortsTrigger = 0L
    private var lastPurgeAt = 0L
    private var tickCount = 0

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
            handler.postDelayed(this, PERIODIC_MS)
            val nowWall = System.currentTimeMillis()

            // Heartbeat + battery guard (writes are throttled inside the store).
            val battery = batteryPercent(this@BlockAccessibilityService)
            BlockStore.markServiceAlive(battery)
            if (++tickCount % 4 == 0) {
                BlockStore.noteBatteryState(battery, isCharging(this@BlockAccessibilityService))
            }
            BlockStore.purgeExpired(nowWall)
            refreshNotification()

            if (!BlockStore.isProtectionOn(nowWall)) {
                if (::overlay.isInitialized && overlay.isShowing) hideBlock()
                hideShortsNotice()
                return
            }

            val shown = blockedPkg
            if (shown != null && overlay.isShowing && !BlockEngine.isBlocked(shown, nowWall)) {
                hideBlock()
            }
            // While the card is on screen it owns its own 3s lifetime.
            if (::overlay.isInitialized && overlay.isShowing) return

            // Inspect the real active window instead of a stale event value.
            val foreground = realForegroundPackage() ?: return
            if (foreground == packageName) return
            if (foreground in ignoredPackages || foreground.contains("inputmethod")) return

            if (SystemClock.elapsedRealtime() < startupGraceUntil) {
                if (foreground != launcherPkg && BlockEngine.isBlocked(foreground, nowWall)) {
                    // Never resurrect the menu after the phone was powered off.
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
                return
            }

            if (foreground == launcherPkg) {
                // Genuinely on the launcher: the next app opening is a fresh entry.
                dismissed.clear()
                dismissedAt.clear()
                return
            }

            val info = BlockEngine.blockInfo(foreground, nowWall)
            if (info == null) {
                // A non-blocked app is really in front: re-arm future entries.
                dismissed.clear()
                dismissedAt.clear()
                if (foreground == Presets.YOUTUBE) {
                    maybeCheckShorts()
                } else {
                    hideShortsNotice()
                }
                return
            }

            if (foreground in dismissed) {
                // The card for this visit was already dismissed. Never bring it
                // back by itself; just keep the blocked app closed silently.
                val nowElapsed = SystemClock.elapsedRealtime()
                if (nowElapsed - lastSilentExit > SILENT_EXIT_INTERVAL_MS) {
                    lastSilentExit = nowElapsed
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
                return
            }

            if (blockedPkg != info.pkg || !overlay.isShowing) {
                showBlock(info)
            }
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
        startupGraceUntil = SystemClock.elapsedRealtime() + STARTUP_GRACE_MS
        val battery = batteryPercent(this)
        BlockStore.markServiceAlive(battery, force = true)
        BlockStore.noteBatteryState(battery, isCharging(this))
        lastNotifiedCount = -1
        refreshNotification()
        ProtectionRuntime.sync(this)
        handler.removeCallbacks(periodic)
        handler.postDelayed(periodic, PERIODIC_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        BlockStore.touchServiceAlive()

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                handleForegroundEvent(pkg, event.className?.toString())
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (currentPkg == Presets.YOUTUBE || realForegroundPackage() == Presets.YOUTUBE) {
                    maybeCheckShorts()
                }
            }
        }
    }

    private fun handleForegroundEvent(pkg: String, className: String?) {
        if (pkg in ignoredPackages || pkg.contains("inputmethod")) return

        if (pkg == packageName) {
            // Our own UI (or the accessibility overlay window) is in front.
            if (className?.contains("MainActivity") == true) {
                lastForeground = pkg
                currentPkg = pkg
                if (::overlay.isInitialized && overlay.isShowing) hideBlock()
                hideShortsNotice()
            }
            return
        }

        val previous = lastForeground
        lastForeground = pkg
        currentPkg = pkg

        if (pkg == launcherPkg) {
            // The card stays on top for its 3 seconds even though HOME was sent.
            hideShortsNotice()
            return
        }

        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastPurgeAt > 500) {
            lastPurgeAt = nowElapsed
            BlockStore.purgeExpired(nowWall)
        }

        if (!BlockStore.isProtectionOn(nowWall)) {
            if (::overlay.isInitialized && overlay.isShowing) hideBlock()
            hideShortsNotice()
            return
        }

        // A fresh entry is a different foreground package than the previous
        // one. A short guard after a dismissal ignores stale events from the
        // app that was just closed.
        val isFreshEntry = pkg != previous
        if (isFreshEntry && pkg in dismissed) {
            val dismissedTime = dismissedAt[pkg] ?: 0L
            if (nowElapsed - dismissedTime >= REENTRY_GUARD_MS) {
                dismissed.remove(pkg)
                dismissedAt.remove(pkg)
            }
        }

        val info = BlockEngine.blockInfo(pkg, nowWall)
        if (info != null) {
            if (nowElapsed < startupGraceUntil) {
                // Silently leave a blocked app that auto-started after boot.
                performGlobalAction(GLOBAL_ACTION_HOME)
                return
            }
            if (pkg in dismissed) {
                if (!(::overlay.isInitialized && overlay.isShowing)) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
                return
            }
            showBlock(info)
            return
        }

        // Foreground is a normal, non-blocked app: re-arm all packages.
        dismissed.clear()
        dismissedAt.clear()
        if (::overlay.isInitialized && overlay.isShowing) hideBlock()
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
        val s = Strings.current
        hideShortsNotice()

        // Leave the app immediately so it stops drawing and playing audio.
        // The card is drawn on top of the launcher right after that.
        performGlobalAction(GLOBAL_ACTION_HOME)
        silenceAudio()

        val title = s.overlayTitle(label)
        val subtitle: String
        val unlockLabel: String
        val confirmTitle: String
        val confirmMessage: String

        when (info.kind) {
            BlockInfo.Kind.MANUAL -> {
                val until = info.until
                subtitle = if (until == null) {
                    s.overlayManualForever
                } else {
                    s.overlayUntil(formatClock(until))
                }
                unlockLabel = s.overlayUnlock
                confirmTitle = s.overlayConfirmUnlockTitle
                confirmMessage = s.confirmUnlockMessage(label)
            }
            BlockInfo.Kind.SCHEDULE -> {
                val end = info.until?.let { formatClock(it) } ?: ""
                val name = info.scheduleName?.takeIf { it.isNotBlank() }
                    ?: s.overlayScheduleDefault
                subtitle = s.overlaySchedule(name, end)
                unlockLabel = s.overlayPause
                confirmTitle = s.overlayConfirmPauseTitle
                confirmMessage = s.confirmPauseMessage(label)
            }
        }

        overlay.show(
            title = title,
            subtitle = subtitle,
            until = info.until,
            exitLabel = s.overlayExitApp,
            unlockLabel = unlockLabel,
            confirmTitle = confirmTitle,
            confirmMessage = confirmMessage,
            cancelLabel = s.cancel,
            icon = iconFor(info.pkg),
            onUnlock = {
                performUnlock(info)
                dismissPackage(info.pkg)
            },
            onExit = {
                // Called by the button and by the 3s auto-hide. Remember this
                // package so no periodic/fallback check ever re-shows the card.
                dismissPackage(info.pkg)
                performGlobalAction(GLOBAL_ACTION_HOME)
                hideBlock()
            },
            onExpired = {
                releaseAudioFocus()
                BlockStore.purgeExpired()
                blockedPkg = null
                ProtectionRuntime.sync(this@BlockAccessibilityService)
                refreshNotification()
            }
        )
        refreshNotification()
    }

    private fun dismissPackage(pkg: String) {
        dismissed += pkg
        dismissedAt[pkg] = SystemClock.elapsedRealtime()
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
        ProtectionRuntime.sync(this)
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

    // --------------------------------------------------------- foreground probe

    /**
     * Returns the package of the real foreground window. The overlay card is
     * NOT_FOCUSABLE, so it never becomes the active window; the app or
     * launcher underneath is still reported here.
     */
    private fun realForegroundPackage(): String? {
        val fromActiveRoot = runCatching {
            rootInActiveWindow?.packageName?.toString()
        }.getOrNull()
        if (!fromActiveRoot.isNullOrBlank()) return fromActiveRoot

        val fromWindows = runCatching {
            val list = windows
            val activeApp = list.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isActive
            } ?: list.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused
            }
            activeApp?.root?.packageName?.toString()
        }.getOrNull()
        if (!fromWindows.isNullOrBlank()) return fromWindows
        return currentPkg
    }

    // ---------------------------------------------------------------- Shorts

    private fun maybeCheckShorts() {
        if (!BlockStore.isProtectionOn()) return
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
        val s = Strings.current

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
            text = s.shortsBlockedNoticeTitle
            setTextColor(0xFFF2F5F8.toInt())
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        column.addView(TextView(this).apply {
            text = s.shortsBlockedNoticeSubtitle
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
        if (!BlockStore.isProtectionOn()) {
            if (lastNotifiedCount != -1) {
                BarrierNotifications.cancelOngoing(this)
                lastNotifiedCount = -1
            }
            return
        }
        val count = BlockStore.activeBlockCount()
        if (count != lastNotifiedCount) {
            lastNotifiedCount = count
            BarrierNotifications.updateOngoing(this, count, serviceOn = true)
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
        ProtectionRuntime.sync(this)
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

        private const val PERIODIC_MS = 1_500L
        private const val STARTUP_GRACE_MS = 3_000L
        private const val SILENT_EXIT_INTERVAL_MS = 1_500L
        private const val REENTRY_GUARD_MS = 900L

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
