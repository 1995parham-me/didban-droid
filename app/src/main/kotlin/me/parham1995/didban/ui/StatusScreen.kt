package me.parham1995.didban.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import me.parham1995.didban.core.Modes
import me.parham1995.didban.core.Snapshot
import me.parham1995.didban.core.Summary
import java.time.Duration
import java.util.Locale

private const val REFRESH_MS = 5_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(
    state: UiState,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_MS)
            }
        }
    }

    // Only a pull shows the spinner; the poll every 5 s refreshes quietly.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(state.refreshing) { if (!state.refreshing) pulled = false }

    PullToRefreshBox(
        isRefreshing = pulled,
        onRefresh = {
            pulled = true
            viewModel.refresh()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            state.error?.let { error ->
                item {
                    Column {
                        ErrorCard(error, state.forbidden)
                        TextButton(onClick = viewModel::relocate) { Text("Look for the node again") }
                    }
                }
            }
            val snapshot = state.snapshot
            if (snapshot == null) {
                if (state.error == null) item { Text("Looking for the travel node…") }
            } else {
                item { TunnelSection(snapshot) }
                item { UplinkSection(snapshot) }
                item { PortalSection(snapshot) }
                item { NodeSection(snapshot) }
                item { DevicesSection(snapshot) }
            }
        }
    }
}

@Composable
private fun TunnelSection(snapshot: Snapshot) {
    val colors = LocalStatusColors.current
    val tunnel = snapshot.tunnel
    Section("Tunnel") {
        when {
            tunnel == null -> Text("No tunnel answer")
            else -> {
                val (word, good) =
                    when {
                        !tunnel.ok -> "Down" to false
                        tunnel.exitsDown -> "No exit answers" to false
                        tunnel.failOpen -> "Fail-open (direct)" to false
                        else -> "Up" to true
                    }
                Text(
                    word,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (good) colors.good else colors.bad,
                )
                val exit = tunnel.activeExit
                Field("Exit", exit?.name ?: tunnel.exit.ifBlank { "none" })
                exit?.type?.takeIf { it.isNotBlank() }?.let { Field("Protocol", it) }
                Field("Delay", tunnel.activeDelayMs?.let { "$it ms" } ?: "no answer")
                Field("Traffic", "↓ ${rate(tunnel.downBps)}  ↑ ${rate(tunnel.upBps)}")
                if (tunnel.error.isNotBlank()) {
                    Text(
                        tunnel.error,
                        color = colors.bad,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun UplinkSection(snapshot: Snapshot) {
    val travel = snapshot.travel
    val colors = LocalStatusColors.current
    Section("Uplink") {
        val mode =
            when (travel.mode) {
                Modes.UPLINK -> "Joined"
                Modes.SETUP -> "Setup Wi-Fi is up (${travel.setupAddress})"
                Modes.SEARCHING -> "Searching for a saved network"
                else -> travel.mode
            }
        Text(mode, style = MaterialTheme.typography.titleSmall)
        if (travel.mode == Modes.UPLINK) {
            Field("SSID", travel.uplink.connection)
            Text(
                "Signal ${travel.signal}%" + if (travel.weak) " (weak)" else "",
                color = if (travel.weak) colors.bad else MaterialTheme.colorScheme.onSurface,
            )
            Field("Address", travel.uplink.address.ifBlank { "none" })
            Field("Gateway", travel.uplink.gateway.ifBlank { "none" })
            Field("Trusted hotspot", if (travel.trustedUplink) "yes" else "no")
        }
        if (travel.error.isNotBlank()) {
            Text(
                travel.error,
                color = colors.bad,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PortalSection(snapshot: Snapshot) {
    val now by ticker()
    val end = snapshot.travel.portalEnd
    Section("Portal window") {
        if (end != null && end.isAfter(now)) {
            Text(
                "Open: the LAN goes straight out for ${Summary.countdown(Duration.between(now, end))}",
                color = LocalStatusColors.current.bad,
            )
        } else {
            Text("Closed: everything goes through the tunnel")
        }
    }
}

@Composable
private fun NodeSection(snapshot: Snapshot) {
    Section("Node") {
        Field("Address", snapshot.host)
        snapshot.status?.temperatureC?.let { Field("Temperature", String.format(Locale.ROOT, "%.1f °C", it)) }
        snapshot.status
            ?.version
            ?.takeIf { it.isNotBlank() }
            ?.let { Field("didban", it) }
        Field("LAN", snapshot.travel.lanAddress)
    }
}

@Composable
private fun DevicesSection(snapshot: Snapshot) {
    val clients = snapshot.travel.clients
    Section("Devices (${Summary.devices(snapshot.travel.lanClients.size)} on the LAN)") {
        if (clients.isEmpty()) Text("None")
        clients.forEach { c ->
            Field(c.name.ifBlank { c.mac }, if (c.network == "setup") "${c.ip} (setup)" else c.ip)
        }
    }
}

private fun rate(bytesPerSecond: Double): String =
    when {
        bytesPerSecond >= 1_000_000 -> String.format(Locale.ROOT, "%.1f MB/s", bytesPerSecond / 1_000_000)
        bytesPerSecond >= 1_000 -> String.format(Locale.ROOT, "%.0f kB/s", bytesPerSecond / 1_000)
        else -> String.format(Locale.ROOT, "%.0f B/s", bytesPerSecond)
    }
