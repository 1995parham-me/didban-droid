package me.parham1995.didban.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.parham1995.didban.DidbanApplication
import me.parham1995.didban.core.ApiException
import me.parham1995.didban.core.DidbanClient
import me.parham1995.didban.core.Network
import me.parham1995.didban.core.Priorities
import me.parham1995.didban.core.Seen
import me.parham1995.didban.core.SelfTestResult
import me.parham1995.didban.core.Snapshot
import me.parham1995.didban.data.Prefs
import me.parham1995.didban.monitor.MonitorService

/** The self-test's progress. */
sealed interface SelfTestState {
    data object Idle : SelfTestState

    data class Running(
        val failClosed: Boolean,
    ) : SelfTestState

    data class Done(
        val result: SelfTestResult,
    ) : SelfTestState

    data class Failed(
        val message: String,
    ) : SelfTestState
}

data class UiState(
    val prefs: Prefs = Prefs(),
    val snapshot: Snapshot? = null,
    val error: String? = null,
    val forbidden: Boolean = false,
    val refreshing: Boolean = false,
    val scan: List<Seen>? = null,
    val scanning: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val selfTest: SelfTestState = SelfTestState.Idle,
)

class MainViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val app = application as DidbanApplication
    private val settings = app.settings
    private val repository = app.repository

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch { settings.prefs.collect { p -> _state.update { it.copy(prefs = p) } } }
    }

    /** One poll; a poll already under way is not started again. */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob =
            viewModelScope.launch {
                _state.update { it.copy(refreshing = true) }
                try {
                    val snapshot = repository.poll()
                    _state.update { it.copy(snapshot = snapshot, error = null, forbidden = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(error = describe(e), forbidden = isForbidden(e)) }
                } finally {
                    _state.update { it.copy(refreshing = false) }
                }
            }
    }

    /** Forgets the address and looks for the node again. */
    fun relocate() {
        refreshJob?.cancel()
        repository.forget()
        refresh()
    }

    fun scan() {
        viewModelScope.launch {
            _state.update { it.copy(scanning = true) }
            try {
                val seen = repository.client().scan()
                _state.update { it.copy(scan = seen.sortedByDescending { s -> s.signal }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(describe(e))
            } finally {
                _state.update { it.copy(scanning = false) }
            }
        }
    }

    fun addNetwork(
        ssid: String,
        psk: CharArray,
        priority: Int,
    ) = act("Added $ssid") {
        try {
            it.addNetwork(ssid, String(psk), priority)
        } finally {
            psk.fill('\u0000')
        }
    }

    fun connect(network: Network) = act("Joining ${network.ssid}") { it.connect(network.uuid) }

    fun raise(network: Network) {
        val saved =
            _state.value.snapshot
                ?.travel
                ?.saved ?: return
        val priority = Priorities.raise(saved, network) ?: return
        act(null) { it.setPriority(network.uuid, priority) }
    }

    fun lower(network: Network) {
        val saved =
            _state.value.snapshot
                ?.travel
                ?.saved ?: return
        val priority = Priorities.lower(saved, network) ?: return
        act(null) { it.setPriority(network.uuid, priority) }
    }

    fun forget(network: Network) = act("Forgot ${network.ssid}") { it.forget(network.uuid) }

    fun setTrusted(
        network: Network,
        trusted: Boolean,
    ) = act(if (trusted) "${network.ssid} is trusted" else "${network.ssid} is not trusted") {
        it.setTrusted(network.uuid, trusted)
    }

    fun openPortal(minutes: Int) = act("Portal window open for $minutes min") { it.openPortal(minutes) }

    fun endPortal() = act("Portal window closed") { it.endPortal() }

    fun runSelfTest(failClosed: Boolean) {
        if (_state.value.selfTest is SelfTestState.Running) return
        viewModelScope.launch {
            _state.update { it.copy(selfTest = SelfTestState.Running(failClosed)) }
            val next =
                try {
                    SelfTestState.Done(repository.client().selfTest(failClosed))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: ApiException.Busy) {
                    SelfTestState.Failed("A self-test is already running on the node. Wait for it, then try again.")
                } catch (e: Exception) {
                    SelfTestState.Failed(describe(e))
                }
            _state.update { it.copy(selfTest = next) }
        }
    }

    /** Seals [token] (and wipes it), then looks for the node with it. */
    fun saveToken(token: CharArray) {
        viewModelScope.launch {
            settings.setToken(token)
            say("Token saved")
            relocate()
        }
    }

    fun clearToken() {
        viewModelScope.launch {
            settings.clearToken()
            repository.forget()
            _state.update { it.copy(snapshot = null) }
            say("Token removed")
        }
    }

    fun setManualAddress(address: String) {
        viewModelScope.launch {
            settings.setManualAddress(address)
            say(if (address.isBlank()) "Manual address removed" else "Manual address saved")
            relocate()
        }
    }

    fun setMonitoring(on: Boolean) {
        viewModelScope.launch {
            settings.setMonitoring(on)
            val context = getApplication<Application>()
            if (on) MonitorService.start(context) else MonitorService.stop(context)
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun say(message: String) = _state.update { it.copy(message = message) }

    /** Runs one change on the node, then reads its state again. */
    private fun act(
        done: String?,
        block: suspend (DidbanClient) -> Unit,
    ) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                block(repository.client())
                done?.let(::say)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(describe(e))
            } finally {
                _state.update { it.copy(busy = false) }
            }
            refresh()
        }
    }
}
