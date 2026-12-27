package com.barrier.app.blocking

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.res.ColorStateList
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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.barrier.app.R
import com.barrier.app.util.formatRemaining

/**
 * Compact "app is blocked" card drawn as a non-modal accessibility overlay.
 *
 * The window is only as large as the card itself, is not focusable and is not
 * touch-modal, so the status bar, navigation bar, gestures, hardware keys and
 * every touch outside the card pass straight through to the phone. The card
 * disappears by itself after three seconds; opening the confirmation pauses
 * that invisible timer. Unlocking is confirmed inline inside the card.
 */
class BlockOverlay(private val service: AccessibilityService) {

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var root: LinearLayout? = null
    private var body: LinearLayout? = null
    private var confirm: LinearLayout? = null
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
        exitLabel: String,
        unlockLabel: String,
        confirmTitle: String,
        confirmMessage: String,
        cancelLabel: String,
        icon: Drawable?,
        onUnlock: () -> Unit,
        onExit: () -> Unit,
        onExpired: () -> Unit
    ) {
        hide()
        this.onExpired = onExpired

        val card = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1C2734.toInt(), 0xFF111821.toInt())
            ).apply {
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), 0xFF344252.toInt())
            }
            elevation = dp(16).toFloat()
        }

        val content = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Header: app icon + title + status line.
        val header = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val iconWrap = FrameLayout(service).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF1A2618.toInt())
                setStroke(dp(2), 0xFFB6F36B.toInt())
            }
        }
        val iconView = ImageView(service).apply {
            if (icon != null) setImageDrawable(icon) else setImageResource(R.drawable.ic_shield)
        }
        iconWrap.addView(
            iconView,
            FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER)
        )
        header.addView(iconWrap, LinearLayout.LayoutParams(dp(54), dp(54)))

        val textColumn = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        textColumn.addView(
            TextView(service).apply {
                text = title
                setTextColor(0xFFF2F5F8.toInt())
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                maxLines = 2
                setLineSpacing(0f, 1.1f)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        textColumn.addView(
            TextView(service).apply {
                text = subtitle
                setTextColor(0xFF93A1B0.toInt())
                textSize = 13f
                setLineSpacing(0f, 1.2f)
                setPadding(0, dp(3), 0, 0)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        header.addView(
            textColumn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        content.addView(
            header,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val countdownView = TextView(service).apply {
            setTextColor(0xFFB6F36B.toInt())
            textSize = 40f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        if (until != null) {
            countdownView.text = formatRemaining(until - System.currentTimeMillis())
            content.addView(
                countdownView,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        countdown = if (until != null) countdownView else null

        // Primary action: get out of the blocked app.
        val exitButton = TextView(service).apply {
            text = exitLabel
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(0xFF10160A.toInt())
            background = ripple(0xFFB6F36B.toInt(), dp(18))
            isClickable = true
            isFocusable = true
            setOnClickListener { onExit() }
        }
        content.addView(
            exitButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(54)
            ).apply { topMargin = dp(18) }
        )

        // Secondary action: small grey text; unlocking is confirmed inline.
        val unlock = TextView(service).apply {
            text = unlockLabel
            setTextColor(0xFF93A1B0.toInt())
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(6))
            isClickable = true
            setOnClickListener {
                pauseAutoHide()
                showConfirm(confirmTitle, confirmMessage, unlockLabel, cancelLabel, onUnlock)
            }
        }
        content.addView(
            unlock,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        card.addView(
            content,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        body = content

        val dm = service.resources.displayMetrics
        val width = minOf(dm.widthPixels - dp(32), dp(420)).coerceAtLeast(dp(240))
        val lp = WindowManager.LayoutParams(
            width,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val added = runCatching { wm.addView(card, lp) }.isSuccess
        if (!added) {
            body = null
            countdown = null
            this.onExpired = null
            return
        }
        root = card

        // Invisible three-second lifetime: the card simply goes away.
        autoExit = onExit
        scheduleAutoHide()

        if (until != null) {
            val target = until
            val runnable = object : Runnable {
                override fun run() {
                    val left = target - System.currentTimeMillis()
                    if (left <= 0) {
                        val callback = this@BlockOverlay.onExpired
                        hide()
                        callback?.invoke()
                        return
                    }
                    countdown?.text = formatRemaining(left)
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
        confirm = null
        body = null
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

    /** Replaces the card body with an inline confirmation (no fullscreen dim). */
    private fun showConfirm(
        title: String,
        message: String,
        confirmLabel: String,
        cancelLabel: String,
        onConfirm: () -> Unit
    ) {
        val card = root ?: return
        if (confirm != null) return
        pauseAutoHide()

        val view = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(6))
            isClickable = true
        }

        view.addView(TextView(service).apply {
            text = title
            setTextColor(0xFFF2F5F8.toInt())
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        view.addView(TextView(service).apply {
            text = message
            setTextColor(0xFF93A1B0.toInt())
            textSize = 14f
            setLineSpacing(0f, 1.25f)
            setPadding(0, dp(10), 0, dp(18))
        })

        val actions = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val cancelView = TextView(service).apply {
            text = cancelLabel
            setTextColor(0xFF9AA8B7.toInt())
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(16), dp(11), dp(16), dp(11))
            isClickable = true
            setOnClickListener { closeConfirm() }
        }
        actions.addView(
            cancelView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(6) }
        )

        val confirmView = TextView(service).apply {
            text = confirmLabel
            setTextColor(0xFF10160A.toInt())
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = ripple(0xFFFF9A8A.toInt(), dp(14))
            isClickable = true
            setOnClickListener { onConfirm() }
        }
        actions.addView(
            confirmView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        view.addView(
            actions,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        body?.visibility = View.GONE
        card.addView(
            view,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        confirm = view
    }

    /** Back from the inline confirmation: restore body and give it 3s again. */
    private fun closeConfirm() {
        val card = root ?: return
        val view = confirm ?: return
        confirm = null
        card.removeView(view)
        body?.visibility = View.VISIBLE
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

    private companion object {
        const val AUTO_HIDE_MS = 3_000L
    }
}
