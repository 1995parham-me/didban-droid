package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SummaryTest {
    private val now = Instant.parse("2026-12-02T17:52:07Z")
    private val travel =
        DidbanJson
            .decodeFromString(
                TravelState.serializer(),
                resource("travel.json"),
            ).copy(portalUntil = null)
    private val tunnel = DidbanJson.decodeFromString(TunnelSnapshot.serializer(), resource("tunnel.json"))
    private val status = DidbanJson.decodeFromString(Status.serializer(), resource("status.json"))
    private val up = Snapshot("192.168.43.212", travel, tunnel, status)

    @Test
    fun `the ongoing line names the node, the tunnel, the exit and the LAN devices`() {
        assertThat(Summary.line(up, now)).isEqualTo("chopper · tunnel up · hy2-home 265 ms · 2 devices")
    }

    @Test
    fun `the line says when the tunnel is down or the portal is open`() {
        val down = up.copy(tunnel = TunnelSnapshot(ok = false), status = null)
        assertThat(Summary.line(down, now)).isEqualTo("192.168.43.212 · tunnel down · 2 devices")

        val portal =
            up.copy(
                travel = travel.copy(portalUntil = "2026-12-02T18:56:12+01:00", clients = travel.clients.take(1)),
            )
        assertThat(Summary.line(portal, now)).isEqualTo("chopper · portal open 4:05 · 1 device")
    }

    @Test
    fun `the countdown never goes below zero`() {
        assertThat(Summary.countdown(Duration.ofSeconds(-3))).isEqualTo("0:00")
        assertThat(Summary.countdown(Duration.ofMinutes(15))).isEqualTo("15:00")
    }

    @Test
    fun `alerts fire on the change, not on the first poll`() {
        val down = up.copy(tunnel = TunnelSnapshot(ok = false, error = "connection refused"))
        val portal = up.copy(travel = travel.copy(portalUntil = "2026-12-02T18:57:07+01:00"))

        assertThat(Alerts.between(null, down, now)).isEmpty()
        assertThat(Alerts.between(up, up, now)).isEmpty()
        assertThat(Alerts.between(up, down, now)).containsExactly(Alert.TunnelDown("chopper", "connection refused"))
        assertThat(Alerts.between(down, down, now)).isEmpty()
        assertThat(Alerts.between(up, portal, now))
            .containsExactly(Alert.PortalOpened("chopper", Instant.parse("2026-12-02T17:57:07Z")))
        assertThat(Alerts.between(portal, portal, now)).isEmpty()
        assertThat(Alerts.between(up, null, now)).containsExactly(Alert.Lost("192.168.43.212"))
    }
}
