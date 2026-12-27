package com.barrier.app.blocking

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.barrier.app.data.BlockStore
import com.barrier.app.notify.BarrierNotifications

/**
 * Handles actions from notifications. It is declared with exported=false:
 * only this app (through its own PendingIntents) can send these broadcasts.
 */
class ControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISABLE_ALL) return

        BlockStore.init(context)
        BlockStore.disableAllBlocking()
        BlockAccessibilityService.hideNow()
        BarrierKeepAliveService.stop(context)
        BarrierNotifications.cancelOngoing(context)
        BarrierNotifications.cancelServiceOff(context)
        BarrierNotifications.showBlockingDisabledByUser(context)
    }

    companion object {
        const val ACTION_DISABLE_ALL = "com.barrier.app.action.DISABLE_ALL"

        fun pendingIntent(context: Context, action: String): PendingIntent {
            val intent = Intent(context, ControlReceiver::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context,
                action.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
