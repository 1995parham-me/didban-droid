package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Test
import java.time.Instant

class ModelsTest {
    @Test
    fun `a joined uplink with clients, saved networks and an open portal`() {
        val state = DidbanJson.decodeFromString(TravelState.serializer(), resource("travel.json"))

        assertThat(state.mode).isEqualTo(Modes.UPLINK)
        assertThat(state.signal).isEqualTo(72)
        assertThat(state.trustedUplink).isTrue()
        assertThat(state.uplink.connected).isTrue()
        assertThat(state.uplink.connection).isEqualTo("Phone")
        assertThat(state.uplink.address).isEqualTo("192.168.43.12")
        assertThat(state.uplink.gateway).isEqualTo("192.168.43.1")
        assertThat(state.clients).hasSize(3)
        assertThat(state.lanClients.map { it.ip }).containsExactly("10.81.0.12", "10.81.0.13")
        assertThat(state.clients[1].name).isEmpty()
        assertThat(state.saved.map { it.priority }).containsExactly(100, 10).inOrder()
        assertThat(state.saved[0].trusted).isTrue()
        assertThat(state.portalEnd).isEqualTo(Instant.parse("2026-12-02T17:57:07.481203917Z"))
    }

    @Test
    fun `Go nil slices, left out fields and the zero time`() {
        val state = DidbanJson.decodeFromString(TravelState.serializer(), resource("travel-searching.json"))

        assertThat(state.mode).isEqualTo(Modes.SEARCHING)
        assertThat(state.clients).isEmpty()
        assertThat(state.saved).isEmpty()
        assertThat(state.uplink.addresses).isEmpty()
        assertThat(state.uplink.connected).isFalse()
        assertThat(state.uplink.address).isEmpty()
        assertThat(state.portalUntil).isNull()
        assertThat(state.portalEnd).isNull()
        assertThat(parseTime(state.at)).isNull()
        assertThat(state.error).isEqualTo("nmcli: exit status 8")
    }

    @Test
    fun `a server without trusted_uplink still parses`() {
        val state = DidbanJson.decodeFromString(TravelState.serializer(), """{"mode":"setup","new_field":{"x":1}}""")

        assertThat(state.mode).isEqualTo(Modes.SETUP)
        assertThat(state.trustedUplink).isFalse()
    }

    @Test
    fun `the tunnel snapshot names its active exit and delay`() {
        val tunnel = DidbanJson.decodeFromString(TunnelSnapshot.serializer(), resource("tunnel.json"))

        assertThat(tunnel.ok).isTrue()
        assertThat(tunnel.up).isTrue()
        assertThat(tunnel.failOpen).isFalse()
        assertThat(tunnel.activeExit?.name).isEqualTo("hy2-home")
        assertThat(tunnel.activeDelayMs).isEqualTo(265)
        assertThat(tunnel.exits[2].delayMs).isNull()
        assertThat(tunnel.downBps).isEqualTo(120345.5)
    }

    @Test
    fun `no exit answering is not up, and a failed API is down`() {
        val silent =
            TunnelSnapshot(
                ok = true,
                exit = "hy2-home",
                exits = listOf(Exit("hy2-home", delayMs = 0, active = true), Exit("trojan-home")),
            )
        assertThat(silent.exitsDown).isTrue()
        assertThat(silent.up).isFalse()
        assertThat(silent.activeDelayMs).isNull()

        val failed = TunnelSnapshot(ok = false, error = "dial tcp 127.0.0.1:9099: connect: connection refused")
        assertThat(failed.exitsDown).isFalse()
        assertThat(failed.up).isFalse()

        assertThat(TunnelSnapshot(ok = true).up).isTrue()
        assertThat(TunnelSnapshot(ok = true, now = "direct").failOpen).isTrue()
    }

    @Test
    fun `the status gives the probe's temperature before the BMP180's`() {
        val status = DidbanJson.decodeFromString(Status.serializer(), resource("status.json"))

        assertThat(status.host).isEqualTo("chopper")
        assertThat(status.temperatureC).isEqualTo(21.5)
        assertThat(status.copy(reading = status.reading?.copy(probes = emptyList())).temperatureC).isEqualTo(24.5)
        assertThat(Status().temperatureC).isNull()
    }

    @Test
    fun `scan results, the portal window and the self-test result`() {
        val seen =
            DidbanJson.decodeFromString(
                ListSerializer(Seen.serializer()),
                """[{"ssid":"Phone","signal":81,"security":"WPA2","in_use":true},{"ssid":"Free","signal":30,"security":""}]""",
            )
        assertThat(seen.map { it.inUse }).containsExactly(true, false).inOrder()
        assertThat(seen[1].security).isEmpty()

        val window =
            DidbanJson.decodeFromString(
                PortalWindow.serializer(),
                """{"until":"2026-12-02T19:00:00.000000001+01:00"}""",
            )
        assertThat(window.end).isEqualTo(Instant.parse("2026-12-02T18:00:00.000000001Z"))

        val result = DidbanJson.decodeFromString(SelfTestResult.serializer(), """{"ok":false,"output":"FAIL  x\n"}""")
        assertThat(result.ok).isFalse()
        assertThat(result.output).isEqualTo("FAIL  x\n")
    }

    @Test
    fun `request bodies use the server's field names`() {
        assertThat(
            DidbanJson.encodeToString(SelfTestRequest.serializer(), SelfTestRequest(true)),
        ).isEqualTo("""{"fail_closed":true}""")
        assertThat(
            DidbanJson.encodeToString(AddNetworkRequest.serializer(), AddNetworkRequest("Cafe", "secret1234", 5)),
        ).isEqualTo("""{"ssid":"Cafe","psk":"secret1234","priority":5}""")
    }
}
