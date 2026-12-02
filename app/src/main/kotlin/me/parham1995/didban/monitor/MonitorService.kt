package me.parham1995.didban.monitor

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.parham1995.didban.DidbanApplication
import me.parham1995.didban.core.Alerts
import me.parham1995.didban.core.Snapshot
import me.parham1995.didban.core.Summary
import me.parham1995.didban.ui.describe
import java.time.Instant

/**
 * Polls the node every 30 s while monitoring is on, keeps the ongoing
 * notification current, and raises an alert when the tunnel goes down, the
 * portal window opens or the node stops answering.
 *
 * Its type is connectedDevice: it monitors a device on the network, and,
 * unlike dataSync, the type has no daily time limit on Android 15 and later.
 */
class MonitorService : LifecycleService() {
    private var loop: Job? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        ServiceCompat.startForeground(
            this,
            Notifications.ONGOING_ID,
            Notifications.ongoing(this, "Looking for the travel node"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        if (loop?.isActive != true) loop = lifecycleScope.launch { run() }
        return START_STICKY
    }

    private suspend fun run() {
        val app = application as DidbanApplication
        val manager = getSystemService(NotificationManager::class.java)
        var last: Snapshot? = null
        while (true) {
            val now = Instant.now()
            val snapshot =
                try {
                    app.repository.poll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    manager.notify(Notifications.ONGOING_ID, Notifications.ongoing(this, "Travel node: ${describe(e)}"))
                    null
                }
            if (snapshot != null) {
                manager.notify(Notifications.ONGOING_ID, Notifications.ongoing(this, Summary.line(snapshot, now)))
            }
            // A poll without an answer after one with it raises Lost once; the next one compares with nothing.
            Alerts.between(last, snapshot, now).forEach { Notifications.alert(this, it, now) }
            last = snapshot
            delay(INTERVAL_MS)
        }
    }

    companion object {
        const val INTERVAL_MS = 30_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, MonitorService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }
    }
}
