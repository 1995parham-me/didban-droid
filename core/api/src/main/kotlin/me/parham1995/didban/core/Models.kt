package me.parham1995.didban.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * The JSON that didban's travel API writes, mirrored from its Go structs
 * (`internal/travel`, `internal/infra/nmcli`, `internal/tunnel`,
 * `internal/cmd/serve`). Every field has a default: Go writes a nil slice as
 * `null` and leaves `omitempty` fields out, and a newer server may add fields.
 */
val DidbanJson: Json =
    Json {
        ignoreUnknownKeys = true
        // A Go nil slice arrives as `null`; it means the same as an empty list.
        coerceInputValues = true
        encodeDefaults = true
    }

/** The modes of the uplink, `travel.Mode*` in Go. */
object Modes {
    const val UPLINK = "uplink"
    const val SETUP = "setup"
    const val SEARCHING = "searching"
}

/** A network interface's state, `nmcli.Device`. */
@Serializable
data class Device(
    val name: String = "",
    val state: String = "",
    val connection: String = "",
    val addresses: List<String> = emptyList(),
    val gateway: String = "",
) {
    /** NetworkManager has the device fully up: state 100. */
    val connected: Boolean get() = state.startsWith("100")

    /** The first address without its prefix length, or "". */
    val address: String get() = addresses.firstOrNull()?.substringBefore('/').orEmpty()
}

/** A saved Wi-Fi client profile, `nmcli.Network`. */
@Serializable
data class Network(
    val uuid: String = "",
    val name: String = "",
    val ssid: String = "",
    val priority: Int = 0,
    val active: Boolean = false,
    val trusted: Boolean = false,
)

/** One network a scan found, `nmcli.Seen`. */
@Serializable
data class Seen(
    val ssid: String = "",
    val signal: Int = 0,
    val security: String = "",
    @SerialName("in_use") val inUse: Boolean = false,
)

/** A device with a DHCP lease on the LAN or the setup network, `travel.Client`. */
@Serializable
data class Client(
    val network: String = "",
    val mac: String = "",
    val ip: String = "",
    val name: String = "",
    val expires: String = "",
)

/** GET /api/travel, `travel.State`. */
@Serializable
data class TravelState(
    val at: String = "",
    val mode: String = "",
    val signal: Int = 0,
    val weak: Boolean = false,
    val clients: List<Client> = emptyList(),
    val uplink: Device = Device(),
    val lan: Device = Device(),
    val saved: List<Network> = emptyList(),
    @SerialName("setup_connection") val setupConnection: String = "",
    @SerialName("setup_address") val setupAddress: String = "",
    @SerialName("lan_address") val lanAddress: String = "",
    @SerialName("portal_until") val portalUntil: String? = null,
    @SerialName("trusted_uplink") val trustedUplink: Boolean = false,
    val error: String = "",
) {
    /** When the portal window ends, or null while it is closed. */
    val portalEnd: Instant? get() = parseTime(portalUntil)

    /** The devices on the LAN, not on the setup network. */
    val lanClients: List<Client> get() = clients.filter { it.network != "setup" }
}

/** One exit of the tunnel, `tunnel.Exit`. */
@Serializable
data class Exit(
    val name: String = "",
    val type: String = "",
    @SerialName("delay_ms") val delayMs: Int? = null,
    val at: String? = null,
    val active: Boolean = false,
)

/** GET /api/tunnel, `tunnel.Snapshot`, without the open flows. */
@Serializable
data class TunnelSnapshot(
    val at: String = "",
    val ok: Boolean = false,
    val error: String = "",
    val selector: String = "",
    val now: String = "",
    val exit: String = "",
    val exits: List<Exit> = emptyList(),
    @SerialName("download_total") val downloadTotal: Long = 0,
    @SerialName("upload_total") val uploadTotal: Long = 0,
    @SerialName("down_bps") val downBps: Double = 0.0,
    @SerialName("up_bps") val upBps: Double = 0.0,
) {
    /** The exit traffic uses now, if the snapshot lists it. */
    val activeExit: Exit? get() = exits.firstOrNull { it.active } ?: exits.firstOrNull { it.name == exit }

    /** The active exit's last probe delay, when it answered. */
    val activeDelayMs: Int? get() = activeExit?.delayMs?.takeIf { it > 0 }

    /** The selector sends traffic straight out instead of through an exit. */
    val failOpen: Boolean get() = now == "direct" || exit == "direct"

    /** The API answers but no exit passed its last probe (Go's `ExitsDown`). */
    val exitsDown: Boolean get() = ok && exits.isNotEmpty() && exits.none { (it.delayMs ?: 0) > 0 }

    /** The tunnel carries traffic: the API answers and some exit answers. */
    val up: Boolean get() = ok && !exitsDown
}

/** One DS18B20 probe, `sensor.Probe`. */
@Serializable
data class TemperatureProbe(
    val id: String = "",
    val celsius: Double = 0.0,
)

/** The newest sensor poll, `sensor.Reading`, the parts the app shows. */
@Serializable
data class Reading(
    val at: String = "",
    @SerialName("temperature_c") val temperatureC: Double? = null,
    @SerialName("rtc_temperature_c") val rtcTemperatureC: Double? = null,
    val probes: List<TemperatureProbe> = emptyList(),
)

/** GET /api/status, the parts the app shows. */
@Serializable
data class Status(
    val host: String = "",
    val version: String = "",
    val started: String = "",
    val now: String = "",
    val timezone: String = "",
    val reading: Reading? = null,
    val tunnel: Boolean = false,
    val travel: Boolean = false,
) {
    /** The room probe's reading, else the BMP180's, as the node's screen picks it. */
    val temperatureC: Double?
        get() = reading?.probes?.firstOrNull()?.celsius ?: reading?.temperatureC
}

/** The answer to POST /api/travel/portal. */
@Serializable
data class PortalWindow(
    val until: String = "",
) {
    val end: Instant? get() = parseTime(until)
}

/** The answer to POST /api/travel/selftest. */
@Serializable
data class SelfTestResult(
    val ok: Boolean = false,
    val output: String = "",
)

@Serializable
internal data class AddNetworkRequest(
    val ssid: String,
    val psk: String,
    val priority: Int,
)

@Serializable
internal data class PriorityRequest(
    val priority: Int,
)

@Serializable
internal data class TrustRequest(
    val trusted: Boolean,
)

@Serializable
internal data class PortalRequest(
    val minutes: Int,
)

@Serializable
internal data class SelfTestRequest(
    @SerialName("fail_closed") val failClosed: Boolean,
)

/**
 * Reads a Go `time.Time` (RFC 3339, nanoseconds and an offset). The zero time
 * Go writes for "never" and anything unreadable are null.
 */
fun parseTime(value: String?): Instant? {
    if (value.isNullOrBlank()) return null
    val instant =
        try {
            OffsetDateTime.parse(value).toInstant()
        } catch (_: DateTimeParseException) {
            return null
        }
    return instant.takeIf { it.isAfter(GO_ZERO_TIME) }
}

private val GO_ZERO_TIME: Instant = Instant.parse("0001-01-01T00:00:00Z")
