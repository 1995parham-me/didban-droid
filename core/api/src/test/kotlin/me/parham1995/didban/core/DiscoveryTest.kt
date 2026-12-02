package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class DiscoveryTest {
    private val node = TravelState(mode = Modes.UPLINK)
    private val hotspot = listOf(InterfaceAddress("swlan0", "192.168.43.1", 24))

    @Test
    fun `a known address that answers wins without a sweep`() =
        runTest {
            val asked = ConcurrentLinkedQueue<String>()
            val discovery =
                Discovery({ host ->
                    asked += host
                    if (host == Ipv4.LAN_ADDRESS) Probe.Found(host, node) else Probe.Miss
                })

            val result = discovery.find(listOf("192.168.43.77", Ipv4.LAN_ADDRESS, Ipv4.SETUP_ADDRESS), hotspot)

            assertThat(result.found?.host).isEqualTo(Ipv4.LAN_ADDRESS)
            assertThat(asked).containsNoneIn(Subnets.hosts("192.168.43.1", 24) - "192.168.43.77")
        }

    @Test
    fun `the sweep finds the node on the hotspot`() =
        runTest {
            val discovery =
                Discovery({ host ->
                    delay(10)
                    if (host == "192.168.43.212") Probe.Found(host, node) else Probe.Miss
                })

            val result = discovery.find(listOf(Ipv4.LAN_ADDRESS, Ipv4.SETUP_ADDRESS), hotspot)

            assertThat(result.found?.host).isEqualTo("192.168.43.212")
            assertThat(result.found?.state?.mode).isEqualTo(Modes.UPLINK)
        }

    @Test
    fun `a 403 is reported when nothing answers with a state`() =
        runTest {
            val discovery =
                Discovery({ host -> if (host == "192.168.43.212") Probe.Forbidden(host) else Probe.Miss })

            val result = discovery.find(listOf(Ipv4.LAN_ADDRESS), hotspot)

            assertThat(result.found).isNull()
            assertThat(result.forbidden).isEqualTo("192.168.43.212")
            assertThat(result.probed).isEqualTo(1 + 253)
        }

    @Test
    fun `a public manual address is never probed`() =
        runTest {
            val asked = ConcurrentLinkedQueue<String>()
            val discovery =
                Discovery({ host ->
                    asked += host
                    Probe.Miss
                })

            discovery.find(listOf("8.8.8.8", "not-an-ip"), emptyList())

            assertThat(asked).isEmpty()
        }
}
