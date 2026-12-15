package com.barrier.app.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.barrier.app.R
import com.barrier.app.util.formatRemaining

/**
 * Full-screen "app is blocked" screen drawn as an accessibility overlay.
 *
 * The main action gets the user out of the app. Unlocking is deliberately a
 * small grey link. The whole screen disappears by itself after three seconds;
 * opening the confirmation dialog pauses that invisible timer.
 */
class BlockOverlay(private val service: AccessibilityService) {

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var root: FrameLayout? = null
    private var countdown: TextView? = null
    private var ticker: Runnable? = null
    private var autoHide: Runnable? = null
    private var autoExit: (() -> Unit)? = null
    private var onExpired: (() -> Unit)? = null

    val isShowing: Boolean get() = root != null

    fun show(
        title: String,
        subtitle: String,
        until: Long?,
        unlockLabel: String,
        confirmTitle: String,
        confirmMessage: String,
        icon: Drawable?,
        onUnlock: () -> Unit,
        onExit: () -> Unit,
        onExpired: () -> Unit
    ) {
        hide()
        this.onExpired = onExpired

        val rootView = FrameLayout(service).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF0B0F14.toInt(), 0xFF101B22.toInt(), 0xFF0A0D12.toInt())
            )
            isClickable = true
        }

        val statusBar = systemBarHeight("status_bar_height")
        val navBar = systemBarHeight("navigation_bar_height")

        val content = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(32), statusBar + dp(24), dp(32), dp(24))
        }
        rootView.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val iconWrap = FrameLayout(service).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF16202B.toInt())
                setStroke(dp(2), 0xFFB6F36B.toInt())
            }
        }
        val iconView = ImageView(service).apply {
            if (icon != null) setImageDrawable(icon) else setImageResource(R.drawable.ic_shield)
        }
        iconWrap.addView(
            iconView,
            FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER)
        )
        content.addView(
            iconWrap,
            LinearLayout.LayoutParams(dp(112), dp(112)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )

        val titleView = TextView(service).apply {
            text = title
            setTextColor(0xFFF3F6F9.toInt())
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.1f)
        }
        content.addView(
            titleView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(28) }
        )

        val subtitleView = TextView(service).apply {
            text = subtitle
            setTextColor(0xFF93A1B0.toInt())
            textSize = 15f
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.25f)
        }
        content.addView(
            subtitleView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        )

        val countdownView = TextView(service).apply {
            text = until?.let { formatRemaining(it - System.currentTimeMillis()) } ?: ""
            setTextColor(0xFFB6F36B.toInt())
            textSize = 42f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            if (until == null) visibility = View.GONE
        }
        content.addView(
            countdownView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(18) }
        )
        countdown = countdownView

        val bottom = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), 0, dp(24), dp(24) + navBar)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        rootView.addView(
            bottom,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        // Primary action: leave the blocked app. This is what almost everyone
        // needs when the menu appears, so it is big, bright and first.
        val primary = Button(service).apply {
            text = "Выйти из приложения"
            isAllCaps = false
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(0xFF10160A.toInt())
            background = ripple(0xFFB6F36B.toInt(), dp(18))
            backgroundTintList = null
            stateListAnimator = null
            gravity = Gravity.CENTER
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
        }
        bottom.addView(
            primary,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))
        )
        primary.setOnClickListener { onExit() }

        // Secondary action: small and grey on purpose. It only matters for the
        // rare case when the user really wants to unlock right now.
        val secondary = TextView(service).apply {
            text = unlockLabel
            setTextColor(0xFF7B8998.toInt())
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(10))
            isClickable = true
            setOnClickListener {
                pauseAutoHide()
                showConfirm(confirmTitle, confirmMessage, unlockLabel, onUnlock)
            }
        }
        bottom.addView(
            secondary,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val added = runCatching { wm.addView(rootView, lp) }.isSuccess
        if (!added) return
        root = rootView

        // Invisible three-second timer. The user does not see a countdown for
        // it and the menu simply goes away.
        autoExit = onExit
        scheduleAutoHide()

        if (until != null) {
            val target = until
            val runnable = object : Runnable {
                override fun run() {
                    val left = target - System.currentTimeMillis()
                    if (left <= 0) {
                        val callback = onExpired
                        hide()
                        callback.invoke()
                        return
                    }
                    countdownView.text = formatRemaining(left)
                    handler.postDelayed(this, 500)
                }
            }
            ticker = runnable
            handler.post(runnable)
        }
    }

    fun hide() {
        ticker?.let { handler.removeCallbacks(it) }
        ticker = null
        cancelAutoHide()
        countdown = null
        autoExit = null
        onExpired = null
        root?.let { view ->
            runCatching { wm.removeView(view) }
        }
        root = null
    }

    private fun scheduleAutoHide() {
        cancelAutoHide()
        val exit = autoExit ?: return
        val runnable = Runnable {
            autoHide = null
            if (root != null) exit()
        }
        autoHide = runnable
        handler.postDelayed(runnable, AUTO_HIDE_MS)
    }

    private fun pauseAutoHide() {
        cancelAutoHide()
    }

    private fun cancelAutoHide() {
        autoHide?.let { handler.removeCallbacks(it) }
        autoHide = null
    }

    private fun showConfirm(
        title: String,
        message: String,
        confirmLabel: String,
        onConfirm: () -> Unit
    ) {
        val rootView = root ?: return
        if (rootView.findViewWithTag<View>(CONFIRM_TAG) != null) return

        val dim = FrameLayout(service).apply {
            tag = CONFIRM_TAG
            setBackgroundColor(0xE6000000.toInt())
            isClickable = true
            setOnClickListener {
                rootView.removeView(this)
                resumeAfterDialog()
            }
        }
        rootView.addView(
            dim,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(0xFF161E28.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), 0xFF2A3947.toInt())
            }
            isClickable = true
            elevation = dp(20).toFloat()
        }

        val width = minOf(
            service.resources.displayMetrics.widthPixels - dp(56),
            dp(420)
        )
        dim.addView(
            card,
            FrameLayout.LayoutParams(
                width,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        card.addView(TextView(service).apply {
            text = title
            setTextColor(0xFFF3F6F9.toInt())
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })

        card.addView(TextView(service).apply {
            text = message
            setTextColor(0xFF93A1B0.toInt())
            textSize = 14f
            setLineSpacing(0f, 1.25f)
            setPadding(0, dp(10), 0, dp(22))
        })

        val row = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val cancel = TextView(service).apply {
            text = "Отмена"
            setTextColor(0xFF9AA8B7.toInt())
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            isClickable = true
            setOnClickListener {
                rootView.removeView(dim)
                resumeAfterDialog()
            }
        }
        row.addView(cancel)

        val confirm = TextView(service).apply {
            text = confirmLabel
            setTextColor(0xFFFF8A8A.toInt())
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(14), dp(10), dp(4), dp(10))
            isClickable = true
            setOnClickListener {
                rootView.removeView(dim)
                onConfirm()
            }
        }
        row.addView(confirm)

        card.addView(
            row,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
    }

    /** After closing the dialog the menu gets its three seconds again. */
    private fun resumeAfterDialog() {
        if (root == null || autoHide != null) return
        scheduleAutoHide()
    }

    private fun ripple(color: Int, radius: Int): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }
        return RippleDrawable(ColorStateList.valueOf(0x33101408), shape, null)
    }

    private fun dp(value: Int): Int =
        (value * service.resources.displayMetrics.density).toInt()

    private fun systemBarHeight(name: String): Int {
        val id = service.resources.getIdentifier(name, "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else 0
    }

    private companion object {
        const val CONFIRM_TAG = "barrier_confirm"
        const val AUTO_HIDE_MS = 3_000L
    }
}
