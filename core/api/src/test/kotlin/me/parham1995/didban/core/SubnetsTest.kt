package me.parham1995.didban.core

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SubnetsTest {
    @Test
    fun `parse and format round trip, and reject what is not a dotted quad`() {
        assertThat(Ipv4.parse("192.168.43.1")?.let(Ipv4::format)).isEqualTo("192.168.43.1")
        assertThat(Ipv4.parse("255.255.255.255")?.let(Ipv4::format)).isEqualTo("255.255.255.255")
        assertThat(Ipv4.parse("256.1.1.1")).isNull()
        assertThat(Ipv4.parse("10.81.0")).isNull()
        assertThat(Ipv4.parse("chopper.lan")).isNull()
        assertThat(Ipv4.parse("fe80::1")).isNull()
        assertThat(Ipv4.parse("1.2.3.-4")).isNull()
    }

    @Test
    fun `only private and loopback addresses are allowed`() {
        assertThat(Ipv4.isPrivate("10.81.0.1")).isTrue()
        assertThat(Ipv4.isPrivate("10.82.0.1")).isTrue()
        assertThat(Ipv4.isPrivate("172.16.0.1")).isTrue()
        assertThat(Ipv4.isPrivate("172.31.255.254")).isTrue()
        assertThat(Ipv4.isPrivate("192.168.43.12")).isTrue()
        assertThat(Ipv4.isPrivate("127.0.0.1")).isTrue()

        assertThat(Ipv4.isPrivate("172.32.0.1")).isFalse()
        assertThat(Ipv4.isPrivate("192.169.0.1")).isFalse()
        assertThat(Ipv4.isPrivate("8.8.8.8")).isFalse()
        assertThat(Ipv4.isPrivate("100.64.0.1")).isFalse()
        assertThat(Ipv4.isPrivate("example.com")).isFalse()
    }

    @Test
    fun `a 24 has 253 other hosts, without the network, the broadcast and the phone`() {
        val hosts = Subnets.hosts("192.168.43.1", 24)

        assertThat(hosts).hasSize(253)
        assertThat(hosts.first()).isEqualTo("192.168.43.2")
        assertThat(hosts.last()).isEqualTo("192.168.43.254")
        assertThat(hosts).containsNoneOf("192.168.43.0", "192.168.43.1", "192.168.43.255")
    }

    @Test
    fun `a small subnet and the phone in the middle`() {
        assertThat(Subnets.hosts("172.20.10.1", 28))
            .containsExactlyElementsIn((2..14).map { "172.20.10.$it" })
            .inOrder()
        assertThat(Subnets.hosts("10.0.0.5", 30)).containsExactly("10.0.0.6")
    }

    @Test
    fun `a wide subnet is narrowed to the 24 around the phone`() {
        val hosts = Subnets.hosts("10.20.30.40", 16)

        assertThat(hosts).hasSize(253)
        assertThat(hosts.first()).isEqualTo("10.20.30.1")
        assertThat(hosts.last()).isEqualTo("10.20.30.254")
    }

    @Test
    fun `no hosts for a point to point link or a bad address`() {
        assertThat(Subnets.hosts("10.0.0.5", 31)).isEmpty()
        assertThat(Subnets.hosts("10.0.0.5", 32)).isEmpty()
        assertThat(Subnets.hosts("not-an-address", 24)).isEmpty()
    }

    @Test
    fun `the hotspot comes first, mobile data and public addresses are skipped`() {
        val candidates =
            Subnets.candidates(
                listOf(
                    InterfaceAddress("wlan0", "10.81.0.23", 24),
                    InterfaceAddress("rmnet_data2", "10.47.12.9", 27),
                    InterfaceAddress("swlan0", "192.168.43.1", 24),
                    InterfaceAddress("lo", "127.0.0.1", 8),
                    InterfaceAddress("tun0", "172.19.0.1", 30),
                    InterfaceAddress("eth0", "203.0.113.5", 24),
                    InterfaceAddress("wlan0", "10.81.0.23", 32),
                ),
            )

        assertThat(candidates.map { it.name to it.address })
            .containsExactly("swlan0" to "192.168.43.1", "wlan0" to "10.81.0.23")
            .inOrder()
    }
}
