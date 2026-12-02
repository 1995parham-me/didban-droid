package me.parham1995.didban.data

import me.parham1995.didban.core.InterfaceAddress
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

/** The phone's IPv4 addresses, with their prefix lengths, from every interface that is up. */
object Interfaces {
    fun ipv4(): List<InterfaceAddress> =
        try {
            NetworkInterface
                .getNetworkInterfaces()
                ?.toList()
                .orEmpty()
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { nic ->
                    nic.interfaceAddresses
                        .filter { it.address is Inet4Address }
                        .mapNotNull { a ->
                            a.address.hostAddress?.let { InterfaceAddress(nic.name, it, a.networkPrefixLength.toInt()) }
                        }
                }
        } catch (_: SocketException) {
            emptyList()
        }
}
