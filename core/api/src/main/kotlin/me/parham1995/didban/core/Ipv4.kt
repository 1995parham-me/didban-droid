package me.parham1995.didban.core

/**
 * IPv4 addresses as unsigned 32-bit values in an [Int], and the private
 * ranges the app may talk to in cleartext. The app never resolves a name:
 * every address it uses is a literal, so these checks are the whole story.
 */
object Ipv4 {
    /** The node's own LAN, and its setup Wi-Fi. */
    const val LAN_ADDRESS = "10.81.0.1"
    const val SETUP_ADDRESS = "10.82.0.1"

    /** Parses a dotted quad, or null for anything else (names, IPv6, bad octets). */
    fun parse(text: String): Int? {
        val parts = text.trim().split('.')
        if (parts.size != 4) return null
        var value = 0
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || part.any { !it.isDigit() }) return null
            val octet = part.toInt()
            if (octet > 255) return null
            value = (value shl 8) or octet
        }
        return value
    }

    fun format(value: Int): String =
        "${value ushr 24 and 255}.${value ushr 16 and 255}.${value ushr 8 and 255}.${value and 255}"

    /** The netmask of a prefix length, 0 to 32. */
    fun mask(prefix: Int): Int {
        require(prefix in 0..32) { "prefix $prefix" }
        return if (prefix == 0) 0 else -1 shl (32 - prefix)
    }

    private fun within(
        value: Int,
        network: String,
        prefix: Int,
    ): Boolean = value and mask(prefix) == parse(network)!! and mask(prefix)

    /**
     * True for an address in 10/8, 172.16/12, 192.168/16 (RFC 1918) or the
     * loopback 127/8. These are the only hosts the client talks to.
     */
    fun isPrivate(host: String): Boolean {
        val value = parse(host) ?: return false
        return within(value, "10.0.0.0", 8) ||
            within(value, "172.16.0.0", 12) ||
            within(value, "192.168.0.0", 16) ||
            within(value, "127.0.0.0", 8)
    }
}

/** An IPv4 address on one of the phone's interfaces, with its prefix length. */
data class InterfaceAddress(
    val name: String,
    val address: String,
    val prefix: Int,
)

/** Which hosts discovery probes, from the phone's interfaces. */
object Subnets {
    /**
     * The widest subnet swept. A hotspot is a /24; on a wider network only the
     * /24 around the phone is probed, so a sweep stays at 253 requests.
     */
    const val NARROWEST_PREFIX = 24

    /**
     * Interface names that carry mobile data, a VPN or nothing useful. A
     * carrier's address is often in 10/8 too, and is never the node.
     */
    private val SKIPPED =
        listOf("lo", "rmnet", "ccmni", "tun", "dummy", "v4-", "clat", "ipsec", "ppp", "p2p", "aware", "nan")

    /** Names Android and the vendors give the hotspot (tethering) interface. */
    private val TETHER = listOf("swlan", "ap", "softap", "wlan1", "wlan2", "rndis", "ncm", "usb", "bt-pan")

    fun isTether(name: String): Boolean = TETHER.any { name.startsWith(it) }

    /**
     * The interfaces worth sweeping, hotspot first: a private IPv4 address
     * with a prefix of 16 to 30, on an interface that is not mobile data or a
     * VPN.
     */
    fun candidates(addresses: List<InterfaceAddress>): List<InterfaceAddress> =
        addresses
            .filter { a -> SKIPPED.none { a.name.startsWith(it) } }
            .filter { Ipv4.isPrivate(it.address) && !it.address.startsWith("127.") }
            .filter { it.prefix in 16..30 }
            .sortedByDescending { isTether(it.name) }

    /**
     * Every other host on the subnet of [own]/[prefix]: the network and
     * broadcast addresses and the phone itself are left out. A prefix wider
     * than [NARROWEST_PREFIX] is narrowed to it around [own].
     */
    fun hosts(
        own: String,
        prefix: Int,
    ): List<String> {
        val self = Ipv4.parse(own) ?: return emptyList()
        if (prefix !in 0..30) return emptyList()
        val effective = maxOf(prefix, NARROWEST_PREFIX)
        val mask = Ipv4.mask(effective)
        val network = self and mask
        val size = 1 shl (32 - effective)
        return (1 until size - 1)
            .map { network + it }
            .filter { it != self }
            .map(Ipv4::format)
    }
}
