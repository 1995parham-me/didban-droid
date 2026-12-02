package me.parham1995.didban.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.parham1995.didban.core.DidbanClient
import me.parham1995.didban.core.LineKind
import me.parham1995.didban.core.SelfTestOutput
import me.parham1995.didban.core.Summary
import java.time.Duration

@Composable
fun ActionsScreen(
    state: UiState,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        PortalCard(state, viewModel)
        SelfTestCard(state, viewModel)
    }
}

@Composable
private fun PortalCard(
    state: UiState,
    viewModel: MainViewModel,
) {
    val now by ticker()
    val end = state.snapshot?.travel?.portalEnd
    val open = end != null && end.isAfter(now)
    var minutes by rememberSaveable { mutableIntStateOf(5) }
    val range = DidbanClient.PORTAL_MINUTES

    Section("Portal window") {
        Text(
            "For a hotel or café login page: for a few minutes the LAN goes straight out by the uplink, not through the tunnel.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (open) {
            Text(
                "Open, ${Summary.countdown(Duration.between(now, end))} left",
                color = LocalStatusColors.current.bad,
                fontWeight = FontWeight.Bold,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { minutes-- }, enabled = minutes > range.first) { Text("−") }
            Text("$minutes min", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { minutes++ }, enabled = minutes < range.last) { Text("+") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.openPortal(minutes) }, enabled = !state.busy) {
                Text(if (open) "Set to $minutes min" else "Open for $minutes min")
            }
            OutlinedButton(onClick = viewModel::endPortal, enabled = open && !state.busy) { Text("End now") }
        }
    }
}

@Composable
private fun SelfTestCard(
    state: UiState,
    viewModel: MainViewModel,
) {
    var confirmFailClosed by rememberSaveable { mutableStateOf(false) }
    val running = state.selfTest is SelfTestState.Running

    Section("Self-test") {
        Text(
            "Runs travel-selftest on the node: services, the exit, DNS, and no way around the tunnel. It takes up to two minutes.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { viewModel.runSelfTest(failClosed = false) }, enabled = !running) { Text("Run") }
            FilledTonalButton(onClick = { confirmFailClosed = true }, enabled = !running) { Text("Run fail-closed") }
        }
        when (val test = state.selfTest) {
            SelfTestState.Idle -> Unit
            is SelfTestState.Running -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (test.failClosed) "Running, with the fail-closed checks…" else "Running…")
            }
            is SelfTestState.Failed -> ErrorCard(test.message, forbidden = false)
            is SelfTestState.Done -> SelfTestOutputView(test.result.ok, test.result.output)
        }
    }

    if (confirmFailClosed) {
        AlertDialog(
            onDismissRequest = { confirmFailClosed = false },
            icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
            title = { Text("Stop the tunnel?") },
            text = {
                Text(
                    "The fail-closed checks stop the tunnel for a few seconds and check that nothing leaves the LAN. " +
                        "Every device on the node loses its connection for that time.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFailClosed = false
                    viewModel.runSelfTest(failClosed = true)
                }) { Text("Stop it and test") }
            },
            dismissButton = { TextButton(onClick = { confirmFailClosed = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SelfTestOutputView(
    ok: Boolean,
    output: String,
) {
    val colors = LocalStatusColors.current
    val lines = SelfTestOutput.parse(output)
    val (passed, failed) = SelfTestOutput.counts(lines)
    Text(
        if (ok) "All checks passed ($passed)" else "$failed failed, $passed passed",
        color = if (ok) colors.good else colors.bad,
        fontWeight = FontWeight.Bold,
    )
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        lines.forEach { line ->
            val color =
                when (line.kind) {
                    LineKind.PASS -> colors.good
                    LineKind.FAIL -> colors.bad
                    LineKind.INFO, LineKind.PLAIN -> Color.Unspecified
                    LineKind.HEADING -> MaterialTheme.colorScheme.primary
                }
            Text(
                line.text,
                color = color,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
                fontWeight =
                    if (line.kind == LineKind.HEADING ||
                        line.kind == LineKind.FAIL
                    ) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    },
                softWrap = false,
            )
        }
    }
}
