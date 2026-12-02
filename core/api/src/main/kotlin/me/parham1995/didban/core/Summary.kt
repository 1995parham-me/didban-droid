package me.parham1995.didban.core

import java.time.Duration
import java.time.Instant

/** One poll of the node: what the monitor and the status screen show. */
data class Snapshot(
    val host: String,
    val travel: TravelState,
    val tunnel: TunnelSnapshot?,
    val status: Status?,
) {
    /** The node's name, from /api/status, else its address. */
    val name: String get() = status?.host?.takeIf { it.isNotBlank() } ?: host

    fun portalOpen(now: Instant): Boolean = travel.portalEnd?.isAfter(now) == true
}

/** The text of the monitor's ongoing notification and its alerts. */
object Summary {
    /** `chopper · tunnel up · hy2-home 265 ms · 3 devices` */
    fun line(
        snapshot: Snapshot,
        now: Instant,
    ): String {
        val parts = mutableListOf(snapshot.name)
        parts += tunnelPart(snapshot, now)
        val tunnel = snapshot.tunnel
        if (tunnel != null && tunnel.up && !snapshot.portalOpen(now)) {
            val exit = tunnel.activeExit?.name ?: tunnel.exit
            val delay = tunnel.activeDelayMs
            if (exit.isNotBlank()) parts += if (delay != null) "$exit $delay ms" else exit
        }
        parts += devices(snapshot.travel.lanClients.size)
        return parts.joinToString(" · ")
    }

    private fun tunnelPart(
        snapshot: Snapshot,
        now: Instant,
    ): String {
        val end = snapshot.travel.portalEnd
        val tunnel = snapshot.tunnel
        return when {
            end != null && end.isAfter(now) -> "portal open ${countdown(Duration.between(now, end))}"
            tunnel == null -> "tunnel unknown"
            !tunnel.ok -> "tunnel down"
            tunnel.exitsDown -> "no exit answers"
            tunnel.failOpen -> "tunnel fail-open"
            else -> "tunnel up"
        }
    }

    fun devices(count: Int): String = if (count == 1) "1 device" else "$count devices"

    /** `4:05`, minutes and seconds; never negative. */
    fun countdown(left: Duration): String {
        val seconds = maxOf(left.seconds, 0)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }
}

/** Something the monitor raises an alert for. */
sealed interface Alert {
    data class TunnelDown(
        val node: String,
        val detail: String,
    ) : Alert

    data class PortalOpened(
        val node: String,
        val until: Instant,
    ) : Alert

    /** The node stopped answering after it had answered. */
    data class Lost(
        val host: String,
    ) : Alert
}

/**
 * Compares two polls and names what changed for the worse. A first poll
 * raises nothing, so starting the monitor does not alert about the past.
 */
object Alerts {
    fun between(
        before: Snapshot?,
        after: Snapshot?,
        now: Instant,
    ): List<Alert> {
        if (before == null) return emptyList()
        if (after == null) return listOf(Alert.Lost(before.host))
        val alerts = mutableListOf<Alert>()
        if (wasUp(before.tunnel) && !wasUp(after.tunnel)) {
            val detail =
                after.tunnel?.error?.takeIf { it.isNotBlank() }
                    ?: if (after.tunnel?.exitsDown == true) "no exit answers" else "tunnel down"
            alerts += Alert.TunnelDown(after.name, detail)
        }
        if (!before.portalOpen(now) && after.portalOpen(now)) {
            alerts += Alert.PortalOpened(after.name, after.travel.portalEnd!!)
        }
        return alerts
    }

    private fun wasUp(tunnel: TunnelSnapshot?): Boolean = tunnel?.up == true
}
