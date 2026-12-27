package com.barrier.app.blocking

import android.content.Context
import com.barrier.app.data.BlockStore
import com.barrier.app.notify.BarrierNotifications
import com.barrier.app.util.isAccessibilityEnabled

/**
 * Runs after a normal reboot. Two things are decided here:
 *
 * 1. If the phone shut down because its battery was empty, the blocking is
 *    turned off. A deliberate power-off keeps the rules, so protection is
 *    still there after an ordinary restart.
 * 2. If protection is on, the keep-alive service and its ongoing notification
 *    are restored. If the accessibility service did not come back, the user
 *    gets a notification: Android does not allow an app to re-enable it
 *    silently.
 */
object BootGuard {

    fun onBoot(context: Context, checkDrain: Boolean) {
        BlockStore.init(context)

        // The flag is written while the phone is still alive and nearly empty,
        // so the service starting after boot cannot overwrite it first. An app
        // update reuses the same path, but it is not a reboot: never reset
        // blocking there just because the battery happens to be low.
        val drained = checkDrain && BlockStore.batteryLowRisk()

        if (drained) {
            val hadBlocking = BlockStore.blockingEnabled.value ||
                BlockStore.rules.value.isNotEmpty() ||
                BlockStore.schedules.value.isNotEmpty()
            BlockStore.disableAllBlocking()
            BlockAccessibilityService.hideNow()
            BarrierKeepAliveService.stop(context)
            BarrierNotifications.cancelOngoing(context)
            BarrierNotifications.cancelServiceOff(context)
            if (hadBlocking) BarrierNotifications.showDrainedReset(context)
        }

        BlockStore.markBootGuardHandled()

        if (!drained) {
            ProtectionRuntime.sync(context)
            if (BlockStore.isProtectionOn() && !isAccessibilityEnabled(context)) {
                BarrierNotifications.showServiceOff(context)
            }
        }
    }
}
