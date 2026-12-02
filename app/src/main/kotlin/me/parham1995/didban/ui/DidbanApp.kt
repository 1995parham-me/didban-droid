package me.parham1995.didban.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

private enum class Tab(
    val label: String,
    val icon: ImageVector,
) {
    STATUS("Status", Icons.Filled.Home),
    NETWORKS("Networks", Icons.AutoMirrored.Filled.List),
    ACTIONS("Actions", Icons.Filled.Build),
    SETTINGS("Settings", Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DidbanApp(
    askNotifications: () -> Unit,
    viewModel: MainViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable {
        mutableIntStateOf(if (state.prefs.hasToken) Tab.STATUS.ordinal else Tab.SETTINGS.ordinal)
    }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    val current = Tab.entries[tab]
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(state.snapshot?.name?.let { "Didban · $it" } ?: "Didban") })
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = t == current,
                        onClick = { tab = t.ordinal },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (current) {
            Tab.STATUS -> StatusScreen(state, viewModel, modifier)
            Tab.NETWORKS -> NetworksScreen(state, viewModel, modifier)
            Tab.ACTIONS -> ActionsScreen(state, viewModel, modifier)
            Tab.SETTINGS -> SettingsScreen(state, viewModel, askNotifications, modifier)
        }
    }
}
