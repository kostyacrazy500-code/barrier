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
import com.barrier.app.i18n.Strings

/**
 * Single place for every notification the app posts, localized through the
 * selected in-app language.
 *
 * The ongoing notification is the user-visible proof that protection is alive
 * (and the foreground-service notification), and its "turn off" action is the
 * one-tap kill switch.
 */
object BarrierNotifications {

    private const val CHANNEL_ONGOING = "barrier_protection"
    private const val CHANNEL_ALERTS = "barrier_alerts"

    const val ID_ONGOING = 101
    private const val ID_SERVICE_OFF = 102
    private const val ID_STATE_ALERT = 103

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val s = Strings.current

        val ongoing = NotificationChannel(
            CHANNEL_ONGOING,
            s.notifChannelOngoing,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = s.notifChannelOngoingDesc
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            s.notifChannelAlerts,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = s.notifChannelAlertsDesc
        }

        runCatching {
            manager.createNotificationChannel(ongoing)
            manager.createNotificationChannel(alerts)
        }
    }

    /** Builds the ongoing/FGS notification for the current protection state. */
    fun buildOngoing(context: Context, activeCount: Int, serviceOn: Boolean): Notification {
        ensureChannels(context)
        val s = Strings.current
        val title = if (serviceOn) s.notifOngoingTitle else s.notifOngoingTitleServiceOff
        val text = when {
            !serviceOn -> s.notifOngoingServiceOff
            activeCount > 0 -> s.notifOngoingActive(activeCount)
            else -> s.notifOngoingIdle
        }
        return base(context, CHANNEL_ONGOING)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(
                0,
                s.notifDisableAction,
                ControlReceiver.pendingIntent(context, ControlReceiver.ACTION_DISABLE_ALL)
            )
            .build()
    }

    fun updateOngoing(context: Context, activeCount: Int, serviceOn: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(ID_ONGOING, buildOngoing(context, activeCount, serviceOn)) }
        // Once the service is back, the "service off" alert is stale.
        if (serviceOn) cancelServiceOff(context)
    }

    fun cancelServiceOff(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(ID_SERVICE_OFF) }
    }

    /** Clears stale "blocking was turned off" notices once protection is back on. */
    fun cancelStateAlert(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(ID_STATE_ALERT) }
    }

    fun cancelOngoing(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(ID_ONGOING) }
    }

    /**
     * Shown after a reboot or when the watchdog notices that the accessibility
     * service is not running. Android does not allow an app to re-enable it
     * silently, so the notification is the honest way to ask the user.
     */
    fun showServiceOff(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val s = Strings.current
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle(s.notifServiceOffTitle)
            .setContentText(s.notifServiceOffText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(s.notifServiceOffText))
            .addAction(0, s.notifOpenAction, openAppIntent(context))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { manager.notify(ID_SERVICE_OFF, notification) }
    }

    /** Shown once after a full battery drain reset the blocking state. */
    fun showDrainedReset(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val s = Strings.current
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle(s.notifDrainedTitle)
            .setContentText(s.notifDrainedText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(s.notifDrainedText))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { manager.notify(ID_STATE_ALERT, notification) }
    }

    fun showBlockingDisabledByUser(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val s = Strings.current
        val notification = base(context, CHANNEL_ALERTS)
            .setContentTitle(s.notifDisabledByUserTitle)
            .setContentText(s.notifDisabledByUserText)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(ID_STATE_ALERT, notification) }
    }

    private fun base(context: Context, channel: String): NotificationCompat.Builder {
        ensureChannels(context)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentIntent(openAppIntent(context))
            .setCategory(Notification.CATEGORY_SERVICE)
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
