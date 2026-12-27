package com.barrier.app.blocking

import android.content.Context
import com.barrier.app.data.BlockStore
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.util.isAccessibilityEnabled

/**
 * Keeps the foreground keep-alive service and the ongoing notification in
 * sync with the single round master button. Called from the UI, the
 * accessibility service, the boot receiver and notification actions.
 */
object ProtectionRuntime {

    fun isOn(now: Long = System.currentTimeMillis()): Boolean = BlockStore.isProtectionOn(now)

    fun sync(context: Context) {
        val app = context.applicationContext
        BlockStore.init(app)
        if (!isOn()) {
            BarrierKeepAliveService.stop(app)
            BarrierNotifications.cancelOngoing(app)
            BarrierNotifications.cancelServiceOff(app)
            return
        }
        BarrierKeepAliveService.start(app)
        BarrierNotifications.cancelStateAlert(app)
        BarrierNotifications.updateOngoing(
            app,
            BlockStore.activeBlockCount(),
            isAccessibilityEnabled(app)
        )
    }
}
