package com.barrier.app.blocking

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.barrier.app.data.BlockStore
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.util.isAccessibilityEnabled

/**
 * Small foreground service that keeps the app process (and the bound
 * accessibility service) alive and shows the ongoing protection notification.
 *
 * Android does not let an app re-enable an accessibility service silently, so
 * this service plus the boot receiver and the one-time battery exemption are
 * the strongest "set up once" support the platform allows. If the
 * accessibility service is disabled anyway, the watchdog tells the user.
 */
class BarrierKeepAliveService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var alertShown = false

    private val watchdog = object : Runnable {
        override fun run() {
            if (!BlockStore.isProtectionOn()) {
                stopSelf()
                return
            }
            val accessibilityOn = isAccessibilityEnabled(this@BarrierKeepAliveService)
            BarrierNotifications.updateOngoing(
                this@BarrierKeepAliveService,
                BlockStore.activeBlockCount(),
                accessibilityOn
            )
            if (!accessibilityOn && !alertShown) {
                alertShown = true
                BarrierNotifications.showServiceOff(this@BarrierKeepAliveService)
            } else if (accessibilityOn) {
                alertShown = false
            }
            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        BlockStore.init(this)
        BarrierNotifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!BlockStore.isProtectionOn()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = BarrierNotifications.buildOngoing(
            this,
            BlockStore.activeBlockCount(),
            isAccessibilityEnabled(this)
        )
        val started = runCatching {
            startForeground(BarrierNotifications.ID_ONGOING, notification)
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, WATCHDOG_INTERVAL_MS)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile
        private var running = false

        const val WATCHDOG_INTERVAL_MS = 15_000L

        fun start(context: Context) {
            if (running) return
            val app = context.applicationContext
            val intent = Intent(app, BarrierKeepAliveService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, BarrierKeepAliveService::class.java)) }
        }
    }
}
