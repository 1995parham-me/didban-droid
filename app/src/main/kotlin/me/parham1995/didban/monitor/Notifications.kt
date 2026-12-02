package me.parham1995.didban.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import me.parham1995.didban.MainActivity
import me.parham1995.didban.R
import me.parham1995.didban.core.Alert
import me.parham1995.didban.core.Summary
import java.time.Duration
import java.time.Instant

/** The monitor's two channels: the quiet ongoing line, and the alerts. */
object Notifications {
    const val ONGOING_CHANNEL = "monitor"
    const val ALERT_CHANNEL = "alerts"
    const val ONGOING_ID = 1
    private const val ALERT_ID = 2

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(ONGOING_CHANNEL, "Monitor", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "The travel node's state while monitoring is on"
                    setShowBadge(false)
                },
                NotificationChannel(ALERT_CHANNEL, "Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "The tunnel went down, the portal window opened, or the node stopped answering"
                },
            ),
        )
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun ongoing(
        context: Context,
        line: String,
    ): Notification =
        NotificationCompat
            .Builder(context, ONGOING_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(line)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
            .build()

    fun alertText(
        alert: Alert,
        now: Instant,
    ): Pair<String, String> =
        when (alert) {
            is Alert.TunnelDown -> "${alert.node}: tunnel down" to alert.detail
            is Alert.PortalOpened ->
                "${alert.node}: portal window open" to
                    "The LAN goes straight out for ${Summary.countdown(Duration.between(now, alert.until))}"
            is Alert.Lost -> "The travel node stopped answering" to "Last seen at ${alert.host}"
        }

    fun alert(
        context: Context,
        alert: Alert,
        now: Instant,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val (title, text) = alertText(alert, now)
        manager.notify(
            ALERT_ID,
            NotificationCompat
                .Builder(context, ALERT_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(openApp(context))
                .build(),
        )
    }
}
