package com.barrier.app.util

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** Whether the phone is currently connected to a charger. */
fun isCharging(context: Context): Boolean =
    context.getSystemService(BatteryManager::class.java)?.isCharging ?: false

/** Current battery percentage, or -1 when the system does not report it. */
fun batteryPercent(context: Context): Int {
    val manager = context.getSystemService(BatteryManager::class.java)
    val direct = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    if (direct in 0..100) return direct

    val intent = context.registerReceiver(
        null,
        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    ) ?: return -1
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return if (level >= 0 && scale > 0) level * 100 / scale else -1
}
