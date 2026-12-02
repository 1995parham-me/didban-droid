package me.parham1995.didban.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.parham1995.didban.BuildConfig
import me.parham1995.didban.core.DidbanClient
import me.parham1995.didban.core.Ipv4

@Composable
fun SettingsScreen(
    state: UiState,
    viewModel: MainViewModel,
    askNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.prefs
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section("Token") {
            Text(
                if (prefs.hasToken) {
                    "A token is saved, sealed with a key in the Android Keystore. Paste a new one to replace it."
                } else {
                    "Paste the node's API token. Parham keeps it in his password store."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            val token = rememberTextFieldState()
            OutlinedSecureTextField(
                state = token,
                label = { Text("Token") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false,
                    ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = token.text.isNotBlank(),
                    onClick = {
                        val chars = token.toCharArray()
                        token.clearText()
                        viewModel.saveToken(chars)
                    },
                ) { Text("Save") }
                OutlinedButton(onClick = viewModel::clearToken, enabled = prefs.hasToken) { Text("Remove") }
            }
        }

        Section("Address") {
            Text(
                "The app finds the node by itself: the last address that worked, then ${Ipv4.LAN_ADDRESS} (its LAN), " +
                    "${Ipv4.SETUP_ADDRESS} (its setup Wi-Fi), then every host on your hotspot. " +
                    "Set an address here only when that fails.",
                style = MaterialTheme.typography.bodyMedium,
            )
            val address = rememberTextFieldState(prefs.manualAddress)
            LaunchedEffect(prefs.manualAddress) {
                if (address.text.toString() !=
                    prefs.manualAddress
                ) {
                    address.setTextAndPlaceCursorAtEnd(prefs.manualAddress)
                }
            }
            val text = address.text.toString().trim()
            val valid = text.isEmpty() || Ipv4.isPrivate(text)
            OutlinedTextField(
                state = address,
                label = { Text("Manual address") },
                placeholder = { Text("192.168.43.212") },
                isError = !valid,
                supportingText = { if (!valid) Text("A private IPv4 address: 10.x, 172.16–31.x or 192.168.x") },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { viewModel.setManualAddress(text) },
                enabled = valid && text != prefs.manualAddress,
            ) { Text("Save") }
            Field("In use", state.snapshot?.host ?: "none")
            Field("Last that worked", prefs.lastAddress.ifBlank { "none" })
            Field("Port", DidbanClient.PORT.toString())
            OutlinedButton(onClick = viewModel::relocate) { Text("Look for the node again") }
        }

        Section("Monitoring") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Poll the node every 30 s, keep its state in a notification, and alert when the tunnel goes down or the portal opens.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = prefs.monitoring,
                    onCheckedChange = { on ->
                        if (on) askNotifications()
                        viewModel.setMonitoring(on)
                    },
                )
            }
        }

        Text(
            "Didban ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
