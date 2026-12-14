package com.barrier.app.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.barrier.app.MainActivity
import com.barrier.app.R
import com.barrier.app.blocking.ControlReceiver

/**
 * Single place for every notification the app posts.
 *
 * The ongoing notification is the user-visible proof that the accessibility
 * service is alive, and its "Выключить" action is the one-tap kill switch.
 */
object BarrierNotifications {

    private const val CHANNEL_ONGOING = "barrier_protection"
    private const val CHANNEL_ALERTS = "barrier_alerts"

    private const val ID_ONGOING = 101
    private const val ID_SERVICE_OFF = 102
    private const val ID_DRAINED = 103

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            "Состояние защиты",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Постоянное уведомление, пока защита работает"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            "Предупреждения защиты",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Служба отключилась или блокировка снята после разряда"
        }

        manager.createNotificationChannel(ongoing)
        manager.createNotificationChannel(alerts)
    }

    fun updateOngoing(context: Context, activeCount: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val text = if (activeCount == 0) {
            "Служба работает. Откройте приложение, чтобы выбрать приложения"
        } else {
            "Блокируются приложения: $activeCount"
        }
        val notification = base(context, CHANNEL_ONGOING)
            .setContentTitle("Барьер: защита включена")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(
                0,
                "Выключить",
                ControlReceiver.pendingIntent(context, ControlReceiver.ACTION_DISABLE_ALL)
            )
            .build()
        runCatching { manager.notify(ID_ONGOING, notification) }
    }

    fun cancelOngoing(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(ID_ONGOING) }
    }

    /**
     * Shown after a reboot when the accessibility service is not running.
     * Android does not allow an app to re-enable it silently, so the
     * notification is the honest way to ask the user to do it.
     */
    fun showServiceOff(context: Context, afterDrain: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val text = if (afterDrain) {
            "Телефон разрядился, служба выключилась. Нажмите, чтобы включить снова"
        } else {
            "Служба доступности не работает. Нажмите, чтобы включить снова"
        }
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle("Защита не работает")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { manager.notify(ID_SERVICE_OFF, notification) }
    }

    /** Shown once after a full battery drain reset the blocking state. */
    fun showDrainedReset(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val text = "Телефон полностью разрядился, поэтому блокировка снята. " +
            "Включите её снова, если она нужна."
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle("Блокировка выключена")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { manager.notify(ID_DRAINED, notification) }
    }

    fun showBlockingDisabledByUser(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val text = "Все блокировки сняты. Включить снова можно в приложении."
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle("Блокировка выключена")
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(ID_DRAINED, notification) }
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder {
        ensureChannels(context)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setCategory(Notification.CATEGORY_SERVICE)
    }
}
