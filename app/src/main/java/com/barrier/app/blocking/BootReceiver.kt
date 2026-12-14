package com.barrier.app.blocking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receives protected system broadcasts: boot finished and app update.
 * Both actions are sent only by the system.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> BootGuard.onBoot(context, checkDrain = true)
            Intent.ACTION_MY_PACKAGE_REPLACED -> BootGuard.onBoot(context, checkDrain = false)
        }
    }
}
