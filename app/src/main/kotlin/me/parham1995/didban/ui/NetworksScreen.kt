package me.parham1995.didban.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.parham1995.didban.core.Network
import me.parham1995.didban.core.Priorities
import me.parham1995.didban.core.Seen

@Composable
fun NetworksScreen(
    state: UiState,
    viewModel: MainViewModel,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { viewModel.refresh() }

    var forgetting by remember { mutableStateOf<Network?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }
    val saved =
        Priorities.ordered(
            state.snapshot
                ?.travel
                ?.saved
                .orEmpty(),
        )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        state.error?.let { item { ErrorCard(it, state.forbidden) } }

        item { Text("Saved networks", style = MaterialTheme.typography.titleMedium) }
        if (saved.isEmpty()) item { Text("None saved") }
        items(saved, key = { it.uuid }) { network ->
            SavedNetwork(
                network = network,
                first = network == saved.first(),
                last = network == saved.last(),
                enabled = !state.busy,
                onConnect = { viewModel.connect(network) },
                onRaise = { viewModel.raise(network) },
                onLower = { viewModel.lower(network) },
                onForget = { forgetting = network },
                onTrust = { viewModel.setTrusted(network, it) },
            )
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Networks in range", style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = { adding = "" }) { Text("Add hidden") }
                    Button(
                        onClick = viewModel::scan,
                        enabled = !state.scanning,
                    ) { Text(if (state.scanning) "Scanning…" else "Scan") }
                }
            }
        }
        if (state.scanning) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        val scan = state.scan
        if (scan != null && scan.isEmpty()) item { Text("Nothing in range") }
        items(scan.orEmpty(), key = { "seen-" + it.ssid + it.security }) { seen ->
            SeenNetwork(seen, onAdd = { adding = seen.ssid })
        }
    }

    forgetting?.let { network ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text("Forget ${network.ssid}?") },
            text = {
                Text(
                    "The node deletes the saved profile and its password. To join this network again, add it again.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.forget(network)
                    forgetting = null
                }) { Text("Forget") }
            },
            dismissButton = { TextButton(onClick = { forgetting = null }) { Text("Cancel") } },
        )
    }

    adding?.let { ssid ->
        AddNetworkDialog(
            ssid = ssid,
            onDismiss = { adding = null },
            onAdd = { s, psk, priority ->
                viewModel.addNetwork(s, psk, priority)
                adding = null
            },
        )
    }
}

@Composable
private fun SavedNetwork(
    network: Network,
    first: Boolean,
    last: Boolean,
    enabled: Boolean,
    onConnect: () -> Unit,
    onRaise: () -> Unit,
    onLower: () -> Unit,
    onForget: () -> Unit,
    onTrust: (Boolean) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        ListItem(
            supportingContent = {
                Column {
                    Text("Priority ${network.priority}" + if (network.active) " · joined" else "")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = network.trusted, onCheckedChange = onTrust, enabled = enabled)
                        Text("Trusted hotspot: its gateway (this phone) may use the API with the token")
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = onConnect, enabled = enabled && !network.active) { Text("Connect") }
                        IconButton(onClick = onRaise, enabled = enabled && !first) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Raise priority")
                        }
                        IconButton(onClick = onLower, enabled = enabled && !last) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Lower priority")
                        }
                        IconButton(onClick = onForget, enabled = enabled) {
                            Icon(Icons.Filled.Delete, contentDescription = "Forget")
                        }
                    }
                }
            },
        ) {
            Text(network.ssid.ifBlank { network.name }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SeenNetwork(
    seen: Seen,
    onAdd: () -> Unit,
) {
    ListItem(
        supportingContent = {
            Text("${seen.signal}% · ${seen.security.ifBlank { "open" }}" + if (seen.inUse) " · in use" else "")
        },
        trailingContent = {
            IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add ${seen.ssid}") }
        },
    ) {
        Text(seen.ssid.ifBlank { "(hidden)" })
    }
}

@Composable
private fun AddNetworkDialog(
    ssid: String,
    onDismiss: () -> Unit,
    onAdd: (String, CharArray, Int) -> Unit,
) {
    val name = rememberTextFieldState(ssid)
    val password = rememberTextFieldState()
    val priority = rememberTextFieldState("10")
    LaunchedEffect(ssid) { name.setTextAndPlaceCursorAtEnd(ssid) }
    val number = priority.text.toString().toIntOrNull()
    val valid = name.text.isNotBlank() && number != null && (password.text.isEmpty() || password.text.length in 8..63)

    AlertDialog(
        onDismissRequest = {
            password.clearText()
            onDismiss()
        },
        title = { Text("Add a network") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(state = name, label = { Text("SSID") }, lineLimits = TextFieldLineLimits.SingleLine)
                OutlinedSecureTextField(
                    state = password,
                    label = { Text("Password") },
                    supportingText = { Text("Empty for an open network; else 8 to 63 characters") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    state = priority,
                    label = { Text("Priority (higher is joined first)") },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val psk = password.toCharArray()
                    password.clearText()
                    onAdd(name.text.toString().trim(), psk, number ?: 0)
                },
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = {
                password.clearText()
                onDismiss()
            }) { Text("Cancel") }
        },
    )
}
